package com.limelight.shell.side

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * How much of each side's background shows while the start screen changes sides. The backgrounds lie over each other in the sides' order and
 * only the topmost one ever fades, over an opaque one: two half-transparent pictures over each other would show the dark base between them.
 * The first side has no layer of its own to fade: it lies under all of them.
 */
internal class SideFades(active: PlatformSide) {
    private val fades = PlatformSide.entries.map { Animatable(if (it == active) 1f else 0f) }

    /** The opacity of [side]'s background while no finger moves the pages. */
    fun alpha(side: PlatformSide): Float = if (side == PlatformSide.PC) 1f else fades[side.ordinal].value

    /** Whether an opaque background of a side further right hides [side]'s. */
    fun covered(side: PlatformSide): Boolean = (side.ordinal + 1 until fades.size).any { fades[it].value >= 1f }

    /** Turns to [active] in [millis]; a turn that begins meanwhile goes on from what shows. */
    suspend fun turnTo(active: PlatformSide, millis: Int) = coroutineScope {
        val own = fades[active.ordinal]
        // Under an opaque background it is there at once, and that one fades out over it
        if (millis == 0 || active == PlatformSide.PC || covered(active)) own.snapTo(1f)
        val lower = fades.subList(0, active.ordinal)
        for (upper in fades.subList(active.ordinal + 1, fades.size)) if (upper.value > 0f) launch { upper.fade(0f, millis) }
        if (own.value < 1f) own.fade(1f, millis)
        lower.forEach { it.snapTo(0f) }
    }

    private suspend fun Animatable<Float, *>.fade(target: Float, millis: Int) { if (millis == 0) snapTo(target) else animateTo(target, tween(millis)) }

    companion object {
        /** The opacity of the background of page [page] while a finger holds the pages at [position]. */
        fun swiped(page: Int, position: Float): Float = if (page == 0) 1f else (position - (page - 1)).coerceIn(0f, 1f)
    }
}

/** The backgrounds' [SideFades], turning to [active] in [millis] whenever it changes. */
@Composable
internal fun rememberSideFades(active: PlatformSide, millis: Int): SideFades {
    val fades = remember { SideFades(active) }
    LaunchedEffect(active) { fades.turnTo(active, millis) }
    return fades
}
