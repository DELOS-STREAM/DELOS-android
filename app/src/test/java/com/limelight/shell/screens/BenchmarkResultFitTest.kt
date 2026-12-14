package com.limelight.shell.screens

import com.limelight.shell.screens.BenchmarkResultFit.Cells
import com.limelight.shell.screens.BenchmarkResultFit.Layout
import com.limelight.shell.screens.BenchmarkResultFit.Need
import com.limelight.shell.ui.Compact
import com.limelight.shell.ui.FocusSpacing
import com.limelight.shell.ui.PILL_HEIGHT
import com.limelight.shell.ui.ScreenFooter
import com.limelight.shell.ui.ScreenHeader
import com.limelight.shell.ui.contentArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkResultFitTest {
    /** The widest column contents in English at interface size 1, as on the device (a one-line cell "On the edge 16.3 ms"). */
    private val cells = Cells(sizeColumn = 170f, oneCell = 232f, bothCell = 294f)

    /**
     * The slide's needs as the app lays it out at interface size 1, measured on the AYN Odin's 16:9 preview (1920 × 1080 at 320 dpi,
     * 2026-12-14): the heading 215.8 (Unbounded's title box is 89 px in Compose, 69 in the prototype), the one-line table 415, the E1
     * table 510, heat 26.4, Run again 76; the frame rate row 755 wide, the switch 272.
     */
    private fun measured(layout: Layout, width: Float): Need {
        val fit = BenchmarkResultFit.build(layout, cells, width)!!
        val head = 215.8f
        val floors = BenchmarkResultFit.FLOOR_HEAD + BenchmarkResultFit.FLOOR_FOOT
        return when (layout) {
            Layout.E1 -> Need(fit, 1340f, head + 510f + 22f + 26.4f + 76f + floors)
            Layout.W -> Need(fit, 755f + 96f + 1340f, maxOf(head + 56f + 76f, 510f + 22f + 26.4f))
            Layout.A1, Layout.A2 -> Need(fit, maxOf(755f + 53f + 272f, fit.tableWidth), head + 415f + 76f + floors)
            Layout.A3 -> Need(fit, maxOf(755f, fit.tableWidth), head + 415f + 22f + 26.4f + 76f + floors)
        }
    }

    /** The slide's area on a stage [width] × [height] at interface size 1: the content area less the page dots. */
    private fun choose(width: Float, height: Float, needs: (Layout, Float) -> Need = ::measured): Need {
        val area = contentArea(height, 1f, 0f, 0f, ScreenHeader.EDGE, ScreenFooter.PAGE_HINT_BAR, FocusSpacing.PILL.reach(PILL_HEIGHT))
        val w = width - 2f * Compact.SIDE
        return BenchmarkResultFit.choose(Layout.entries.asSequence().map { needs(it, w) }, w, area.height - BenchmarkResultFit.SLIDE_TOP)
    }

    @Test
    fun sixteenByNineShowsA1WithTheSwitchInTheHeading() {
        // The Odin's 16:9 sweep fell back to A3 and squeezed Run again to a line: A1 fits its 766.6 px slide with 6 px to spare
        val need = choose(1920f, 1080f)
        assertEquals(Layout.A1, need.fit.layout)
        assertTrue(need.height <= 766.6f)
        val (above, below) = BenchmarkResultFit.gaps(need.height, 766.6f)
        assertTrue(above >= BenchmarkResultFit.FLOOR_HEAD && below >= BenchmarkResultFit.FLOOR_FOOT)
    }

    @Test
    fun theOtherShapesTakeTheirLayout() {
        assertEquals(Layout.A1, choose(1920f, 1200f).fit.layout)
        assertEquals(Layout.E1, choose(1860f, 1395f).fit.layout)
        assertEquals(Layout.A3, choose(1116f, 1116f).fit.layout)
        assertEquals(Layout.A2, choose(1240f, 1080f).fit.layout)
        assertEquals(Layout.W, choose(2400f, 1080f).fit.layout)
    }

    @Test
    fun whenNothingFitsTheLayoutReachingLeastPastTheAreaIsShownNotTheNarrowest() {
        // 10 px taller everywhere: A1 runs 4 px past the slide instead of A3 running 52 px past it (and being squeezed)
        val tight = choose(1920f, 1080f) { layout, width -> measured(layout, width).let { it.copy(height = it.height + 10f) } }
        assertEquals(Layout.A1, tight.fit.layout)
        // The 20:9 preview's stage (2233 × 1005): W is 51 px too wide on each side, every stacked layout at least 68 px too tall
        assertEquals(Layout.W, choose(2233f, 1005f).fit.layout)
    }

    @Test
    fun narrowColumnsShareTheAreaAndNeverGoUnderTheWidestCell() {
        // Thor's lower screen: (1096 - 56 - 200) / 3
        assertEquals(280f, BenchmarkResultFit.build(Layout.A2, cells, 1096f)!!.column, 0f)
        assertEquals(cells.oneCell + BenchmarkResultFit.COLUMN_AIR, BenchmarkResultFit.build(Layout.A3, cells, 700f)!!.column, 0f)
    }

    @Test
    fun aCellWiderThanE1sColumnsSkipsTheLayoutsWithFixedColumns() {
        // A long translation: the SDR / HDR line no longer fits E1's 320 px columns, the one-line cells still do
        val long = cells.copy(bothCell = 310f)
        assertNull(BenchmarkResultFit.build(Layout.E1, long, 1716f))
        assertNull(BenchmarkResultFit.build(Layout.W, long, 1716f))
        assertEquals(Layout.A1, BenchmarkResultFit.build(Layout.A1, long, 1716f)!!.layout)
    }

    @Test
    fun theFreeHeightIsSharedEquallyAboveTheFloors() {
        val (above, below) = BenchmarkResultFit.gaps(740f, 800f)
        assertEquals(above, below, .001f)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD + BenchmarkResultFit.FLOOR_FOOT + 60f, above + below, .001f)
        // Little room: the gap above Run again keeps its focus clearance, the heading's gap takes the rest
        val tight = BenchmarkResultFit.gaps(798f, 800f)
        assertEquals(BenchmarkResultFit.FLOOR_FOOT, tight.second, 0f)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD + 2f, tight.first, .001f)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD to BenchmarkResultFit.FLOOR_FOOT, BenchmarkResultFit.gaps(900f, 800f))
    }
}
