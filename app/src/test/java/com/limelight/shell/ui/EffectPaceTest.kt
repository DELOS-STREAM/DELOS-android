package com.limelight.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToLong

/** Effects draw at most about 60 times a second and in even steps of the display's own frames (owner, 2026-12-25). */
class EffectPaceTest {
    /** The gaps, in frames, between the frames that effects draw in one second at [hz]. */
    private fun gaps(hz: Double): List<Int> {
        val pace = EffectPace()
        val start = 5_000_000_000L
        val drawn = (0 until hz.toInt()).filter { pace.draws(start + (it * 1e9 / hz).roundToLong()) }
        return drawn.zipWithNext { a, b -> b - a }
    }

    @Test fun everyDisplayGetsEvenStepsOfAboutSixty() {
        for ((hz, step) in listOf(48.0 to 1, 60.0 to 1, 59.94 to 1, 72.0 to 1, 90.0 to 2, 120.0 to 2, 119.88 to 2, 144.0 to 2, 165.0 to 3, 240.0 to 4)) {
            val gaps = gaps(hz)
            assertTrue("$hz Hz drew nothing", gaps.isNotEmpty())
            assertEquals("$hz Hz", setOf(step), gaps.toSet())
            assertTrue("$hz Hz: ${hz / step} a second", hz / step <= 72.0)
        }
    }

    @Test fun allEffectsOfOneFrameDrawTogetherAndAClockThatGoesBackDoesNotStopThem() {
        val pace = EffectPace()
        val frame = 8_333_333L
        repeat(9) { i ->
            val first = pace.draws(i * frame)
            assertEquals("whoever asks later about frame $i", first, pace.draws(i * frame))
        }
        assertTrue(pace.draws(0L))
    }
}
