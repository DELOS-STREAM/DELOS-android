package com.limelight.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The loading circle in a line of text and its change into the value; the order of a list that sorts itself. */
class OrbitTest {
    private fun look(age: Float?, silent: Boolean = false, calm: Boolean = false, now: Long = 0) = Orbit.look(now, age, silent, calm)

    @Test fun itTurnsEvenlyAndAllCirclesInStep() {
        assertEquals(Orbit.REST, look(null).angle, 0f)
        assertEquals(Orbit.REST + 90, look(null, now = 450).angle, .01f)
        assertEquals("one clock", look(null, now = 700).angle, look(null, now = 700 + 5 * Orbit.PERIOD_MS).angle, .01f)
        assertEquals(Orbit.Look(Orbit.REST, 1f, 1f, 1f, 0f), look(null, calm = true, now = 700))
    }

    @Test fun theCircleIsGoneBeforeTheValueIsWhole() {
        for (silent in listOf(false, true)) for (calm in listOf(false, true)) {
            assertEquals("$silent $calm", 0f, look(0f, silent, calm).text, 0f)
            look(Orbit.DONE_MS.toFloat(), silent, calm).run { assertEquals("$silent $calm", listOf(0f, 0f, 1f), listOf(ring, dot, text)) }
            // Two shapes at half strength would read as one garbled one
            for (age in 0..Orbit.DONE_MS step 4) look(age.toFloat(), silent, calm).run { assertTrue("$silent $calm at $age", minOf(ring, text) < .3f) }
        }
        assertTrue("without an answer the dot goes first", look(100f, silent = true).run { dot < .2f && ring == 1f && scale == 1f })
        assertEquals(.6f, look(200f).scale, .001f)
        assertEquals("nothing moves", 1f, look(150f, calm = true).scale, 0f)
    }

    @Test fun theMostRowsGlideTogether() {
        assertEquals(setOf(0, 1, 2, 3), steadyRows(listOf(0, 1, 2, 3)))
        assertEquals("one went up past three", setOf(0, 1, 2, 4), steadyRows(listOf(0, 3, 1, 2, 4)))
        assertEquals(1, steadyRows(listOf(3, 2, 1, 0)).size)
        assertEquals(emptySet<Int>(), steadyRows(emptyList()))
        assertEquals("the focused one went up past three: they fade, it stands", setOf(0, 4), steadyRows(listOf(0, 4, 1, 2, 3), focused = 1))
        assertEquals(setOf(0, 1, 2, 4), steadyRows(listOf(0, 3, 1, 2, 4), focused = 2))
    }
}
