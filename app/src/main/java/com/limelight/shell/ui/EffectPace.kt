package com.limelight.shell.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * The frames in which effects draw (owner, 2026-12-25): what the player moves runs at the display's own rate, what only decorates (the game
 * background's tilt and fade, animated backgrounds, pulses, sweeps, bobbing glyphs) at most about 60 times a second. One pace for all of them:
 * effects that each skipped frames of their own would take turns, and the window would still be drawn in every frame.
 *
 * Only whole frames of the display are skipped, so the steps are even: 60 of 120 Hz, 72 of 144, 55 of 165, 45 of 90, all of 60.
 */
internal class EffectPace {
    private var last = Long.MIN_VALUE
    private var drawn = Long.MIN_VALUE

    /** Whether effects draw in the frame of [frameNanos]; the same answer for everyone who asks about one frame. */
    fun draws(frameNanos: Long): Boolean {
        if (frameNanos != last) {
            last = frameNanos
            // The clock went back or this is the first frame: draw
            if (drawn == Long.MIN_VALUE || frameNanos < drawn || frameNanos - drawn >= STEP_NANOS) drawn = frameNanos
        }
        return drawn == frameNanos
    }

    companion object {
        /** Between two frames of 72 Hz and of 90 Hz: 144 Hz draws every second frame, 60 Hz every one. */
        const val STEP_NANOS = 13_000_000L

        /** The interface's own: every window's frames come from the main thread's one clock. */
        val shared = EffectPace()
    }
}

/** This running animation's value as an effect draws it ([EffectPace]); the animation itself while not [active]. */
@Composable
internal fun State<Float>.atEffectPace(active: Boolean = true): State<Float> {
    if (!active) return this
    val source = this
    val shown = remember(source) { mutableFloatStateOf(source.value) }
    LaunchedEffect(source) {
        while (true) withFrameNanos { now -> if (EffectPace.shared.draws(now)) shown.floatValue = source.value }
    }
    return shown
}
