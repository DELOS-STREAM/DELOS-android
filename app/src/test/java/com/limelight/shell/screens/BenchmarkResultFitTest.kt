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

/**
 * The layout of the benchmark result for the sizes the app measures, read off the AYN Odin's previews (2026-12-14, interface size 1,
 * English): the one-line cell "On the edge 16.3 ms" is 240 px, its SDR / HDR line 302 (so E1's 320 px columns, with their 22 px of
 * air, never hold it); the heading 216 (Unbounded's title box is about 20 px taller in Compose than in the prototype); A3 needs 796.2
 * (on the 1:1 preview, its gaps at their floors, Run again ended 796.2 under the slide's top); C2's groups are 124.4 and 125.4 px. The
 * areas are the 64 / 56 content area (2026-12-14): the slide is the stage height less 241.4 and the 78 px of page dots.
 */
class BenchmarkResultFitTest {
    private val cells = Cells(sizeColumn = 170f, oneCell = 240f, bothCell = 302f)
    private val head = 216f
    private val oneTable = 402.4f
    private val heat = 26.4f
    private val pill = 76f
    private val groups = listOf(124.4f, 125.4f, 125.4f, 125.4f)
    private val floors = BenchmarkResultFit.FLOOR_HEAD + BenchmarkResultFit.FLOOR_FOOT

    private fun measured(fit: BenchmarkResultFit.Fit): Need = when (fit.layout) {
        Layout.E1, Layout.W -> error("E1 and W do not build with these cells")
        Layout.A1, Layout.A2 -> Need(fit, maxOf(755f + 53f + 272f, fit.tableWidth), head + oneTable + pill + floors)
        Layout.A3 -> Need(fit, maxOf(755f, fit.tableWidth), head + oneTable + 22f + heat + pill + floors)
        Layout.C2 -> {
            val body = BenchmarkResultFit.minBody(groups)
            Need(fit, maxOf(755f, fit.tableWidth), head + 16f + 58f + 1f + body + 16f + 22f + heat + pill + floors, give = body - groups[0])
        }
    }

    /** The slide's area on a stage [width] × [height] at interface size 1: the content area less the page dots. */
    private fun area(width: Float, height: Float): Pair<Float, Float> {
        val area = contentArea(height, 1f, 0f, 0f, ScreenHeader.EDGE, ScreenFooter.PAGE_HINT_BAR, FocusSpacing.PILL.reach(PILL_HEIGHT))
        return (width - 2f * Compact.SIDE) to (area.height - BenchmarkResultFit.SLIDE_TOP)
    }

    private fun choose(width: Float, height: Float, taller: Float = 0f): Need {
        val (w, h) = area(width, height)
        val needs = Layout.entries.asSequence().mapNotNull { BenchmarkResultFit.build(it, cells, w) }.map { measured(it).let { n -> n.copy(height = n.height + taller) } }
        return BenchmarkResultFit.choose(needs, w, h)
    }

    @Test
    fun sixteenByNineAndTallerShapesShowA1() {
        // The 16:9 sweep fell back to A3 and squeezed Run again to a line: A1 (747.8) fits its 760.6 px slide
        assertEquals(Layout.A1, choose(1920f, 1080f).fit.layout)
        assertEquals(Layout.A1, choose(1920f, 1200f).fit.layout)
        assertEquals(Layout.A1, choose(1860f, 1395f).fit.layout)
    }

    @Test
    fun theSquareKeepsA3ReachingIntoItsSideMargins() {
        // 1116 × 1116: nothing fits the 972 px width; A3's height (796.2) just fits the 796.6 px slide, so it stays (as the owner approved
        // on the Odin)
        val need = choose(1116f, 1116f)
        assertEquals(Layout.A3, need.fit.layout)
        assertTrue(need.width > 972f)
    }

    @Test
    fun thorsLowerScreenScrollsC2WithOneWholeGroupAndAPeek() {
        // The Odin's Thor preview, 1240 × 1080 at 420 dpi: a 1099 × 957 stage, its slide 955 × 637.6. A3 needs 796.2; C2 needs 649.2
        // with its least body and gives up 11.5 of the 40 px peek
        val (_, height) = area(1099f, 957f)
        val need = choose(1099f, 957f)
        assertEquals(Layout.C2, need.fit.layout)
        val body = BenchmarkResultFit.body(groups, BenchmarkResultFit.minBody(groups) + height - need.height)
        assertEquals(groups[0] + 28.5f, body, .1f)
        // It fills the slide with both gaps at their floors
        val (above, below) = BenchmarkResultFit.gaps(need.height - BenchmarkResultFit.minBody(groups) + body, height)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD, above, .1f)
        assertEquals(BenchmarkResultFit.FLOOR_FOOT, below, .1f)
    }

    @Test
    fun twentyByNineScrollsC2OnlyBecauseA1OverflowsToo() {
        // The Odin's 20:9 preview, 2400 × 1080 at 400 dpi: a 2233 × 1005 stage, its slide 2089 × 685.6; A1 needs 747.8
        val (_, height) = area(2233f, 1005f)
        val need = choose(2233f, 1005f)
        assertEquals(Layout.C2, need.fit.layout)
        assertTrue(need.width <= 2089f && need.height <= height)
        // Its body: the first group and 60 % of the second; the rest goes to the gaps
        val body = BenchmarkResultFit.body(groups, BenchmarkResultFit.minBody(groups) + height - need.height)
        assertEquals(groups[0] + BenchmarkResultFit.PEEK_MAX * groups[1], body, .01f)
        // A 20:9 stage tall enough for A1 keeps A1
        assertEquals(Layout.A1, choose(2400f, 1080f).fit.layout)
    }

    @Test
    fun aSixteenByNineTooShortForA1TakesC2NotASqueezedA3() {
        assertEquals(Layout.C2, choose(1920f, 1080f, taller = 20f).fit.layout)
    }

    @Test
    fun whenNeitherA3NorC2FitsTheLeastOverflowingIsShown() {
        val needs = Layout.entries.asSequence().mapNotNull { BenchmarkResultFit.build(it, cells, 900f) }.map(::measured)
        // C2 reaches 609.2 - 400 below once its body gives up the peek, less than any other
        assertEquals(Layout.C2, BenchmarkResultFit.choose(needs, 900f, 400f).fit.layout)
    }

    @Test
    fun columnsShareTheAreaAndNeverGoUnderTheWidestCell() {
        assertNull(BenchmarkResultFit.build(Layout.E1, cells, 1716f))
        assertNull(BenchmarkResultFit.build(Layout.W, cells, 2256f))
        assertEquals(280f, BenchmarkResultFit.build(Layout.A2, cells, 1096f)!!.column, 0f)
        assertEquals(cells.oneCell + BenchmarkResultFit.COLUMN_AIR, BenchmarkResultFit.build(Layout.A3, cells, 700f)!!.column, 0f)
        // C2 has no size column and E1's two-line cells
        val c2 = BenchmarkResultFit.build(Layout.C2, cells, 955f)!!
        assertEquals(0f, c2.first, 0f)
        assertEquals(cells.bothCell!! + BenchmarkResultFit.COLUMN_AIR, c2.column, 0f)
        // Without HDR, C2's cells are one line
        assertEquals(299f, BenchmarkResultFit.build(Layout.C2, cells.copy(bothCell = null), 955f)!!.column, 0f)
    }

    @Test
    fun c2sBodyShowsWholeGroupsAndAPeekOfTheNext() {
        // All of them when they fit
        assertEquals(groups.sum(), BenchmarkResultFit.body(groups, 600f), .01f)
        // Two whole groups and 60 % of the third at most
        assertEquals(249.8f + .6f * 125.4f, BenchmarkResultFit.body(groups, 340f), .01f)
        // A peek under 40 px gives way to one more whole group less and a larger peek of the next
        assertEquals(124.4f + .6f * 125.4f, BenchmarkResultFit.body(groups, 269.8f), .01f)
        // Never less than the first group
        assertEquals(124.4f, BenchmarkResultFit.body(groups, 90f), .01f)
    }

    @Test
    fun aFocusedGroupScrollsClearOfTheFades() {
        // Body 200 high at offset 0: the third group (249.8..375.2) scrolls up until 48 px of fade lie below it
        assertEquals(375.2f + BenchmarkResultFit.FADE_BOTTOM - 200f, BenchmarkResultFit.scrollTo(249.8f, 125.4f, 0f, 200f, 300.6f), .01f)
        // Back to the first group: the top fade is gone at the very top
        assertEquals(0f, BenchmarkResultFit.scrollTo(0f, 124.4f, 200f, 200f, 300.6f), 0f)
        // A group already clear stays
        assertEquals(100f, BenchmarkResultFit.scrollTo(170f, 60f, 100f, 200f, 300.6f), 0f)
    }

    @Test
    fun theFreeHeightIsSharedEquallyAboveTheFloors() {
        val (above, below) = BenchmarkResultFit.gaps(740f, 800f)
        assertEquals(above, below, .001f)
        assertEquals(floors + 60f, above + below, .001f)
        val tight = BenchmarkResultFit.gaps(798f, 800f)
        assertEquals(BenchmarkResultFit.FLOOR_FOOT, tight.second, 0f)
        assertEquals(BenchmarkResultFit.FLOOR_HEAD + 2f, tight.first, .001f)
    }
}
