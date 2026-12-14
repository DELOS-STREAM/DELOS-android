package com.limelight.shell.screens

import com.limelight.shell.screens.BenchmarkResultFit.Blocks
import com.limelight.shell.screens.BenchmarkResultFit.Layout
import com.limelight.shell.screens.BenchmarkResultFit.Size
import com.limelight.shell.ui.Compact
import com.limelight.shell.ui.FocusSpacing
import com.limelight.shell.ui.PILL_HEIGHT
import com.limelight.shell.ui.ScreenFooter
import com.limelight.shell.ui.ScreenHeader
import com.limelight.shell.ui.contentArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkResultFitTest {
    /** The blocks as the prototype measures them at interface size 1 (build/bench-fit-proto/NOTES.md: E1 1340 × 964, A1 1340 × 819, A3 952 × 868). */
    private val hdr = Blocks(
        title = Size(560f, 66f), note = Size(680f, 29f), tabs = Size(716f, 66f), rangeSwitch = Size(271f, 66f), bothTable = 514f, oneTable = 418f,
        heat = Size(230f, 27f), pill = Size(250f, 76f), sizeColumn = 170f, oneCell = 210f, bothCell = 275f,
    )

    /** The slide's area on a stage [width] × [height] at interface size 1: the content area less the page dots. */
    private fun pick(blocks: Blocks, width: Float, height: Float): BenchmarkResultFit.Fit {
        val area = contentArea(height, 1f, 0f, 0f, ScreenHeader.EDGE, ScreenFooter.PAGE_HINT_BAR, FocusSpacing.PILL.reach(PILL_HEIGHT))
        return BenchmarkResultFit.pick(blocks, width - 2f * Compact.SIDE, area.height - BenchmarkResultFit.SLIDE_TOP)
    }

    @Test
    fun everyShapeGetsTheFirstLayoutThatFitsWithFullGaps() {
        assertEquals(Layout.A1, pick(hdr, 1920f, 1080f).layout)
        // 16:10 had 0 px to spare for the full table; the 64 px gap from the top edge takes it to A1 (owner's 64 / 56 rule, 2026-12-14)
        assertEquals(Layout.A1, pick(hdr, 1920f, 1200f).layout)
        assertEquals(Layout.E1, pick(hdr, 1860f, 1395f).layout)
        assertEquals(Layout.A3, pick(hdr, 1116f, 1116f).layout)
        assertEquals(Layout.A2, pick(hdr, 1240f, 1080f).layout)
        assertEquals(Layout.W, pick(hdr, 2400f, 1080f).layout)
    }

    @Test
    fun narrowColumnsShareTheAreaUpToE1sWidthAndFitIt() {
        // Thor's lower screen: (1096 - 56 - 200) / 3
        val thor = pick(hdr, 1240f, 1080f)
        assertEquals(280f, thor.column, 0f)
        assertTrue(thor.tableWidth <= 1240f - 2f * Compact.SIDE)
        // 1:1: the columns stay wider than the widest cell with its air
        assertTrue(pick(hdr, 1116f, 1116f).column >= hdr.oneCell + BenchmarkResultFit.COLUMN_AIR)
    }

    @Test
    fun aCellWiderThanE1sColumnsSkipsTheFullTable() {
        // A long translation: the SDR / HDR line no longer fits E1's 320 px columns, the one-line cells still do
        assertEquals(Layout.A1, pick(hdr.copy(bothCell = 310f), 1860f, 1395f).layout)
    }

    @Test
    fun withoutHdrTheHeadingHasNoSwitchSoTheSquareTakesA2() {
        val sdr = hdr.copy(rangeSwitch = null, bothTable = null, bothCell = hdr.oneCell)
        assertEquals(Layout.A2, pick(sdr, 1116f, 1116f).layout)
        assertEquals(Layout.A1, pick(sdr, 1920f, 1080f).layout)
    }

    @Test
    fun whenNothingFitsTheNarrowestLayoutTakesItsFloors() {
        val fit = BenchmarkResultFit.pick(hdr, 900f, 500f)
        assertEquals(Layout.A3, fit.layout)
        // Its columns never narrow below the widest cell: the table is wider than the area
        assertEquals(hdr.oneCell + BenchmarkResultFit.COLUMN_AIR, fit.column, 0f)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD to BenchmarkResultFit.FLOOR_FOOT, BenchmarkResultFit.gaps(fit, 500f))
    }

    @Test
    fun theFreeHeightIsSharedEquallyAboveTheFloors() {
        val fit = BenchmarkResultFit.pick(hdr, 1776f, 800f)
        val free = 800f - fit.height
        val (above, below) = BenchmarkResultFit.gaps(fit, 800f)
        assertEquals(above, below, .001f)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD + BenchmarkResultFit.FLOOR_FOOT + free, above + below, .001f)
        // Little room: the gap above Run again keeps its focus clearance, the heading's gap takes the rest
        val tight = BenchmarkResultFit.gaps(fit, fit.height + 2f)
        assertEquals(BenchmarkResultFit.FLOOR_FOOT, tight.second, 0f)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD + 2f, tight.first, .001f)
    }
}
