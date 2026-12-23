package com.limelight.shell.companion

import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import org.junit.Assert.assertFalse
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.Color
import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the page of Home's focused game shows: the facts, the room of the description, the size of the name, the buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CompanionGamePageTest {
    private val width = PAGE_WIDTH - 2f * GameFit.PAD_X
    private val metrics = SizedMetrics(GameFit.FACT)

    @Test fun theFactsLoseTheGenresThenTheStudioAndNeverTheYear() {
        assertEquals(listOf("2025", "Nova", "Action", "HDR"), GameFit.facts("2025", "Nova", listOf("Action"), "HDR", 100f, width, metrics))
        val studio = "The Extraordinarily Long Studio Name"
        assertEquals(listOf("2025", studio, "HDR"), GameFit.facts("2025", studio, listOf("Role-playing", "Simulation"), "HDR", 100f, 1150f, metrics))
        assertEquals(listOf("2025", "HDR"), GameFit.facts("2025", studio, listOf("Role-playing"), "HDR", 100f, 400f, metrics))
        assertEquals(emptyList<String>(), GameFit.facts(null, null, emptyList(), null, 0f, width, metrics))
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

    @Test fun theDescriptionGetsTheRoomThatIsLeftAndThePageAlwaysFits() {
        val buttons = 150f + CompanionCanvas.GAP
        for (page in listOf(LOW_PAGE, THOR_PAGE)) for (title in listOf(124f, 200f, 2 * 96 * 1.05f)) for (notice in listOf(true, false)) {
            val (progress, lines) = GameFit.room(page - buttons, title, facts = true, notice = notice, progress = true)
            val line = GameFit.TEXT * GameFit.TEXT_LINE
            var used = GameFit.PAD_TOP + GameFit.PAD_BOTTOM + title + GameFit.FACT_HEIGHT + GameFit.GAP
            if (notice) used += line + GameFit.GAP
            if (progress) used += GameFit.PROGRESS_HEIGHT + GameFit.GAP
            if (lines > 0) used += lines * line + GameFit.GAP
            assertTrue("$used of ${page - buttons}", used <= page - buttons)
            if (page == THOR_PAGE) assertTrue("$progress $lines", progress && lines >= 3)
        }
    }

    @Test fun aLogoDrawnInBlackIsNotShownOnBlack() {
        fun logo(color: Int) = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.asImageBitmap()
        assertTrue(LogoLight.readable(logo(Color.WHITE)))
        assertTrue(LogoLight.readable(logo(Color.RED)))
        assertFalse(LogoLight.readable(logo(Color.rgb(20, 20, 20))))
        assertFalse(LogoLight.readable(logo(Color.TRANSPARENT)))
    }

    @Test fun theButtonsFollowTheSessionStateAndTheFirstIsThePrimaryOne() {
        assertEquals(listOf(ShellButton.START, ShellButton.GAME_SETTINGS), shellButtons(running = false, otherRunning = false))
        assertEquals(listOf(ShellButton.RESUME, ShellButton.GAME_SETTINGS), shellButtons(running = true, otherRunning = false))
        assertEquals(listOf(ShellButton.RESUME_OTHER, ShellButton.QUIT_AND_START, ShellButton.GAME_SETTINGS), shellButtons(running = false, otherRunning = true))
    }
}
