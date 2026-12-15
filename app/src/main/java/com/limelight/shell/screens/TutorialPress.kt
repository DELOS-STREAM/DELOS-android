package com.limelight.shell.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.limelight.shell.platform.KeyEvent
import com.limelight.shell.platform.ShellKeys

/** How long a press must last to be a hold, as the stream times Back and Guide (GuideTapHold.HOLD_MS) and a handheld's Select (PsConnection). */
internal const val TUTORIAL_HOLD_MS = 500L

/**
 * Whether [lesson] takes the device's Back button or Guide ([keyCode]) as what it teaches; else Back is the page's Back. B's Back never
 * is: Android hands an unused B on as a Back key marked as a fallback ([flags]), and B only ever goes back a page.
 */
internal fun lessonTakesBack(lesson: Lesson?, keyCode: Int, flags: Int): Boolean {
    if (keyCode != ShellKeys.KEYCODE_BACK && keyCode != ShellKeys.KEYCODE_BUTTON_MODE) return false
    if (flags and KeyEvent.FLAG_FALLBACK != 0) return false
    return lesson == Lesson.STREAM || lesson == Lesson.HOLD_GUIDE || lesson == Lesson.PS_BUTTONS
}

/**
 * The page one Back goes to from [index] in [list], or null where Back leaves the tutorial or does nothing (the first page). A chapter
 * card is no stop going backwards: it moves on to its first lesson by itself, so Back from that lesson would come straight back.
 */
internal fun backTarget(list: List<Page>, index: Int, replay: Boolean): Int? {
    val first = if (replay) 1 else 0
    var to = index - 1
    if (to > first && list[to] is Page.Opening) to--
    return to.takeIf { it >= first }
}

/** What a handheld's buttons stand in for on a PlayStation stream: Select tapped, Select held, Back or Guide held. */
internal enum class PsStandIn { TOUCHPAD, CREATE, PS }

/**
 * The PlayStation buttons lesson's presses, timed as the stream times them: Select is the touchpad on a tap and Create from
 * [TUTORIAL_HOLD_MS] on (PsConnection.handheldSelect), Back and Guide the PS button from it on (GuideTapHold). A hold counts while the
 * button is still down ([tick]), as the console gets it. Times are uptime milliseconds.
 */
@Stable
internal class PsButtonsPresses {
    /** The stand-ins tried so far; the lesson is [done] with all of them. */
    var tried by mutableStateOf(emptySet<PsStandIn>())
        private set

    /** When Select and Back (or Guide) went down; 0 while up. */
    var selectSince by mutableLongStateOf(0L)
        private set
    var backSince by mutableLongStateOf(0L)
        private set

    val done: Boolean get() = tried.size == PsStandIn.entries.size

    /** Select ([select]) or Back went down at [at]; a held button's repeats change nothing. */
    fun down(select: Boolean, at: Long) {
        if (select) { if (selectSince == 0L) selectSince = at }
        else if (backSince == 0L) backSince = at
    }

    /**
     * Select ([select]) or Back came up at [at]. Returns whether it was a tap of Back, which is the caller's (the page's Back); a
     * [canceled] press is nothing.
     */
    fun up(select: Boolean, at: Long, canceled: Boolean): Boolean {
        val since = if (select) selectSince else backSince
        if (select) selectSince = 0L else backSince = 0L
        if (since == 0L || canceled) return false
        val held = at - since >= TUTORIAL_HOLD_MS
        when {
            held -> tried += if (select) PsStandIn.CREATE else PsStandIn.PS
            select -> tried += PsStandIn.TOUCHPAD
        }
        return !select && !held
    }

    /** A frame at [now]: a press held long enough is Create or PS already, before it is let go. */
    fun tick(now: Long) {
        if (selectSince != 0L && now - selectSince >= TUTORIAL_HOLD_MS) tried += PsStandIn.CREATE
        if (backSince != 0L && now - backSince >= TUTORIAL_HOLD_MS) tried += PsStandIn.PS
    }
}
