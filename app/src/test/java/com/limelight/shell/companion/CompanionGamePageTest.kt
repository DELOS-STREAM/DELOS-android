package com.limelight.shell.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the page of Home's focused game shows: the chips and their count, the size of the name, the buttons. */
class CompanionGamePageTest {
    private val chipMetrics = SizedMetrics(32)
    private val genres10 = listOf("Action", "Adventure", "Role-playing", "Strategy", "Simulation", "Puzzle", "Platformer", "Racing", "Sport", "Arcade")
    private val width = PAGE_WIDTH - 48f

    private fun chips(hdr: String?, genres: List<String>, time: String?) = GameFit.chips(hdr, genres, time, width, chipMetrics) { "+$it genres" }

    @Test fun whatFitsIsShownWithoutACountHdrFirstAndTheTimeLast() {
        assertEquals(listOf("HDR", "Action", "Roguelike", "19 Hours"), chips("HDR", listOf("Action", "Roguelike"), "19 Hours"))
        assertEquals(listOf("Action"), chips(null, listOf("Action"), null))
        assertEquals(emptyList<String>(), chips(null, emptyList(), null))
    }

    @Test fun tenGenresAreCountedInOneRowAndNeverPushTheTimeOut() {
        for (time in listOf("19 Hours", "100\u00bd hodin hlavní příběh")) {
            val row = chips("HDR", genres10, time)
            assertEquals("HDR", row.first())
            assertEquals(time, row.last())
            val named = row.filter { it in genres10 }
            assertEquals(genres10.take(named.size), named)
            assertEquals("+${genres10.size - named.size} genres", row[row.size - 2])
            val used = row.sumOf { (chipMetrics.width(it) + 2 * GameFit.CHIP_PADDING).toDouble() } + GameFit.CHIP_GAP * (row.size - 1)
            assertTrue("$row: $used", used <= width)
        }
    }

    @Test fun aNameIsAsLargeAsTwoLinesAllowAndThePageHoldsItOnTheLowestPanel() {
        for ((sizes, line) in listOf(GameFit.NAME_SIZES to 1.05f, GameFit.LOADER_SIZES to 1.05f)) {
            val highest = 2 * sizes.first() * line
            for (name in listOf("Asterfall", "Hades II", "The Legend of Zelda: Breath of the Wild", "The Remarkably Extended Chronicles of an Improbable Journey")) {
                val (size, lines) = GameFit.name(name, sizes, width) { SizedMetrics(it, display = true) }
                assertTrue("$name at $size", size in sizes && size * lines * line <= highest + .5f)
                assertTrue("$name is whole at $size", SizedMetrics(size, display = true).lines(name, width) <= lines)
            }
        }
        assertEquals(96 to 1, GameFit.name("Asterfall", GameFit.NAME_SIZES, width) { SizedMetrics(it, display = true) })
    }

    @Test fun theGamePageFitsTheLowestPanel() {
        // Two lines of the largest name, the chips, three lines of summary, the gaps, the space over the buttons and the buttons
        val used = 2 * 96 * 1.05f + 28f + 68f + 28f + 3 * 36 * 1.4f + 10f + CompanionCanvas.GAP + 150f
        assertTrue("$used of $LOW_PAGE", used <= LOW_PAGE)
    }

    @Test fun theButtonsFollowTheSessionStateAndTheFirstIsThePrimaryOne() {
        assertEquals(listOf(ShellButton.START, ShellButton.GAME_SETTINGS), shellButtons(running = false, otherRunning = false))
        assertEquals(listOf(ShellButton.RESUME, ShellButton.GAME_SETTINGS), shellButtons(running = true, otherRunning = false))
        assertEquals(listOf(ShellButton.RESUME_OTHER, ShellButton.QUIT_AND_START, ShellButton.GAME_SETTINGS), shellButtons(running = false, otherRunning = true))
    }
}
