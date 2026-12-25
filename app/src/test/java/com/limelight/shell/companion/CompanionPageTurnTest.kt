package com.limelight.shell.companion

import androidx.compose.runtime.Composable
import com.limelight.shell.data.Playtime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What turns the companion's page: every frame of a turn takes one from the main display (issue #329). */
class CompanionPageTurnTest {
    private fun game(key: String) = GamePage(
        CompanionGame(
            key, key, running = false, otherRunning = null, logo = null, year = null, studio = null, rating = null, summary = null,
            genres = emptyList(), completionSeconds = null, hdr = null, playtime = Playtime.NONE, onAction = {},
        ),
    )

    private class Other(override val key: String) : CompanionPage {
        override val priority = 0
        @Composable override fun Content() = Unit
    }

    @Test fun theNextGameDoesNotTurnThePageAndEveryOtherPageDoes() {
        assertNotEquals(game("a").key, game("b").key)
        assertEquals(CompanionPageTurn.keyOf(game("a")), CompanionPageTurn.keyOf(game("b")))
        val others = listOf(Other("clock"), Other("help/one"), Other("help/two"), game("a"))
        assertEquals(others.size, others.map(CompanionPageTurn::keyOf).toSet().size)
    }

    @Test fun thePageLightsUpInFewStepsAndIsWholeAtTheEnd() {
        val steps = (1..CompanionLight.STEPS).map(CompanionLight::at)
        assertEquals(steps.sorted(), steps)
        assertTrue(steps.first() > CompanionLight.FROM)
        assertEquals(1f, steps.last(), 0f)
        assertTrue("quick, and at most 30 frames a second", CompanionLight.STEPS * CompanionLight.STEP_MS <= 150 && CompanionLight.STEP_MS >= 33)
    }
}
