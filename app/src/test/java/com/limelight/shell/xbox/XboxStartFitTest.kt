package com.limelight.shell.xbox

import com.limelight.shell.ui.CircleRowLayout
import com.limelight.shell.ui.PILL_HEIGHT
import com.limelight.shell.xbox.XboxStartFit.Part
import com.limelight.shell.xbox.XboxStartFit.Parts
import com.limelight.shell.xbox.XboxStartFit.Room
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The XBOX side's column over content areas from the Odin's down to the lowest stage's. */
class XboxStartFitTest {
    private val parts = Parts(heading = 105f, greeting = 54f, below = 95f, beside = 106f, line = 56f)
    private fun choose(area: Float, width: Float = 1720f, count: Int = 4) = XboxStartFit.choose(parts, Room(area, width), count)

    private fun height(fit: XboxStartFit.Fit, part: Part): Float {
        val row = if (fit.beside) maxOf(fit.circle, parts.beside) else fit.circle + CircleRowLayout.labelGap(fit.circle) + parts.below
        return fit.top + (if (fit.sub) parts.heading else parts.greeting) + row + fit.card.height + maxOf(parts.line, PILL_HEIGHT) + fit.gaps.getValue(part).sum()
    }

    @Test fun everyLayoutThatDoesNotScrollFitsWhateverHasTheFocus() {
        for (area in 380..1200) {
            val fit = choose(area.toFloat())
            if (!fit.scroll) for (part in Part.entries) assertTrue("$area $part", height(fit, part) <= area + 1f)
        }
    }

    @Test fun lessRoomNeverGivesMore() {
        val fits = (1200 downTo 300).map { choose(it.toFloat()) }
        fits.zipWithNext { more, less ->
            // Labels beside the circles leave the height to a circle that may be as large again
            if (more.beside == less.beside) assertTrue(less.circle <= more.circle)
            assertTrue(less.card.height <= more.card.height)
            assertTrue(!more.beside || less.beside)
            assertTrue(more.sub || !less.sub)
            assertTrue(!more.scroll || less.scroll)
        }
        assertFalse(fits.first().beside)
        assertTrue(fits.last().scroll)
    }

    @Test fun theFocusedPartHasTheWiderGaps() {
        val fit = choose(792f)
        fun gap(part: Part, i: Int) = fit.gaps.getValue(part)[i]
        assertTrue(gap(Part.CARD, 1) > gap(Part.ROW, 1))
        assertTrue(gap(Part.CARD, 2) > gap(Part.ROW, 2))
        assertTrue(gap(Part.PILL, 2) > gap(Part.ROW, 2))
        assertTrue(Part.entries.all { gap(it, 0) >= XboxStartFit.FLOOR })
    }

    @Test fun manyConsolesStandCloserBeforeTheRowScrolls() {
        assertEquals(XboxStartFit.ITEM, XboxStartFit.item(4, XboxStartFit.CIRCLE, 1720f), 0f)
        assertEquals(XboxStartFit.ITEM_SMALL, XboxStartFit.item(8, XboxStartFit.CIRCLE, 1720f), 0f)
    }

    @Test fun labelsBesideTheCirclesComeCloserOnlyWhereThatStopsTheScrolling() {
        val texts = listOf(150f, 200f, 150f, 180f)
        val items = texts.sumOf { (112f + CircleRowLayout.labelGap(112f) + it).toDouble() }.toFloat()
        val most = CircleRowLayout.GAP.gap
        assertEquals(most, XboxStartFit.besideGap(texts, 112f, items + 3 * most + 50f), .01f)
        assertEquals(50f, XboxStartFit.besideGap(texts, 112f, items + 150f), .01f)
        assertEquals("it scrolls anyway", most, XboxStartFit.besideGap(texts, 112f, items), .01f)
    }

    @Test fun theEntriesAreSideBySideWhileEachStaysWide() {
        val wide = XboxEntryFit.options(2, 1720f)
        assertEquals(XboxEntryFit.Look.TALL, wide.first().look)
        assertFalse(wide.first().stacked)
        val narrow = XboxEntryFit.options(2, 800f)
        assertTrue(narrow.all { it.stacked })
        for (width in 500..2000 step 20) for (count in 1..2) for (fit in XboxEntryFit.options(count, width.toFloat())) {
            val row = if (fit.stacked) fit.width else count * fit.width + (count - 1) * fit.gap
            assertTrue("$width $count", row <= width + .5f || count == 1 && fit.width <= width)
        }
        assertNotNull(XboxEntryFit.options(1, 400f).firstOrNull())
    }
}
