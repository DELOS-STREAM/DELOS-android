package com.limelight.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DustBudgetTest {
    private val budget = DustBudget(12_000).apply { begin() }

    private fun fly(frames: Int, behind: (Int) -> Boolean) = List(frames) { budget.frame(behind(it)); budget.count }

    @Test fun aDeviceThatKeepsUpHasThemAll() {
        // Now and then a frame is late anywhere
        assertTrue(fly(2_000) { it % 20 == 0 }.all { it == 12_000 })
    }

    @Test fun theFirstFramesOfAFlightTellNothing() {
        fly(30) { true }
        assertTrue(fly(500) { false }.all { it == 12_000 })
    }

    @Test fun aSlowDeviceLosesThemInSmallStepsAndNoMoreThanItMust() {
        // It keeps up with 6000
        var counts = listOf(12_000)
        repeat(1_500) { budget.frame(budget.count > 6_000); counts = counts + budget.count }
        assertTrue("never a visible jump", counts.zipWithNext().all { (a, b) -> b <= a && a - b <= 200 })
        assertTrue("${counts.last()}", counts.last() in 4_000..6_000)
    }

    @Test fun aQuarterAlwaysStays() {
        assertEquals(3_000, fly(3_000) { true }.last())
    }

    @Test fun theNextFlightTriesOneStepMoreAgain() {
        fly(3_000) { true }
        budget.begin()
        assertEquals("not all at once", 4_500, fly(200) { false }.last(), 100)
        repeat(6) { budget.begin() }
        assertEquals("busy only for a while", 12_000, budget.count)
    }

    private fun assertEquals(message: String, expected: Int, actual: Int, near: Int) = assertTrue("$message: $actual", actual in expected - near..expected + near)
}
