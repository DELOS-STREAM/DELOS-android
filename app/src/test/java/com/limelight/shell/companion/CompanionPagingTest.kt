package com.limelight.shell.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lists and the keyboard of the stream state never scroll: the grid's pages, its columns, the key rows of each width and the bounded echo. */
class CompanionPagingTest {
    // ---- Pages of a grid ----

    @Test fun everythingThatFitsIsOnePageOfAsManyRowsAsItNeeds() {
        // The Thor's More page: 15 items in 3 columns are 5 rows of 112 with 18 between, 632 of the 696 there are
        assertEquals(GridPlan(rows = 5, perPage = 15, pages = 1), GridPaging.plan(height = 696f, rowHeight = 112f, gap = 18f, columns = 3, count = 15))
        // Few entries take few rows (they grow), and a row fits to the pixel
        assertEquals(GridPlan(2, 6, 1), GridPaging.plan(696f, 112f, 18f, 3, 5))
        assertEquals(GridPlan(3, 9, 1), GridPaging.plan(372f, 112f, 18f, 3, 9))
        assertEquals(GridPlan(2, 6, 2), GridPaging.plan(371f, 112f, 18f, 3, 9))
    }

    @Test fun aLongListIsPagedWithEveryEntryOnce() {
        // The lowest panel: 516 holds 4 rows
        for (count in listOf(13, 15, 24, 30, 31)) {
            val plan = GridPaging.plan(516f, 112f, 18f, 3, count)
            assertEquals(4, plan.rows)
            assertTrue(plan.pages > 1)
            assertEquals((0 until count).toList(), (0 until plan.pages).flatMap { plan.range(it, count) })
            assertTrue("no empty page of $count", (0 until plan.pages).none { plan.range(it, count).isEmpty() })
        }
    }

    @Test fun aRoomTooLowForARowStillShowsOne() {
        assertEquals(GridPlan(rows = 1, perPage = 3, pages = 4), GridPaging.plan(height = 70f, rowHeight = 112f, gap = 18f, columns = 3, count = 10))
        assertEquals(GridPlan(1, 2, 1), GridPaging.plan(516f, 112f, 18f, 2, 0))
    }

    @Test fun aLabelThatNeedsMoreRoomTakesAColumnAway() {
        assertEquals(3, GridPaging.columns(3) { true })
        assertEquals(2, GridPaging.columns(3) { it <= 2 })
        assertEquals("one column is the last there is", 1, GridPaging.columns(3) { false })
        assertEquals(2, GridPaging.plan(516f, 112f, 18f, 2, 15).columns)
    }

    // ---- Keyboard rows ----

    private val stageWidths = listOf(1099f, 1488f, 1191f, 1051f, 1082f, 1116f)

    @Test fun everyPanelOfTheFiveHasTenColumnsAndEveryKeyIsAtLeastATarget() {
        for (width in stageWidths) {
            val inner = width - 2 * CompanionFit.MARGIN
            assertEquals("$width", 10, KeyRows.columnsFor(inner))
            for (symbols in listOf(false, true)) assertKeysAtLeastATarget(inner, KeyRows.rows(symbols, 10), "$width symbols $symbols")
        }
    }

    @Test fun aNarrowPanelGetsRowsOfEightWithKeysStillAtLeastATarget() {
        // From the width eight 64 px keys and their gaps need (568) up to where ten columns take over
        for (inner in listOf(568f, 640f, 700f, 780f)) {
            val columns = KeyRows.columnsFor(inner)
            assertEquals("$inner", 8, columns)
            for (symbols in listOf(false, true)) assertKeysAtLeastATarget(inner, KeyRows.rows(symbols, columns), "$inner symbols $symbols")
        }
    }

    @Test fun theNarrowRowsHaveEveryCharacterAndEveryActionOnce() {
        for (symbols in listOf(false, true)) {
            val rows = KeyRows.rows(symbols, 8)
            val cells = rows.flatten()
            val kinds = cells.filterIsInstance<Cell.Action>().map { it.kind }
            assertEquals(setOf(Kind.SHIFT, Kind.SYMBOLS, Kind.SPACE, Kind.BACKSPACE, Kind.ENTER, Kind.LEFT, Kind.RIGHT), kinds.toSet())
            assertEquals(kinds.size, kinds.toSet().size)
            val chars = cells.filterIsInstance<Cell.Char>().map { it.c }
            assertEquals(chars.size, chars.toSet().size)
            if (!symbols) assertTrue(chars.containsAll("1234567890qwertyuiopasdfghjklzxcvbnm,.".toList()))
            // Every row is at most eight units wide
            rows.forEach { row -> assertTrue("$row", row.sumOf { it.weight.toDouble() } <= 8.0 + 1e-6) }
        }
    }

    @Test fun theLettersPageKeepsTheFiveFamiliarRows() {
        val rows = KeyRows.rows(false, 10)
        assertEquals(5, rows.size)
        assertEquals("1234567890", rows[0].filterIsInstance<Cell.Char>().joinToString("") { it.c.toString() })
        assertEquals("qwertyuiop", rows[1].filterIsInstance<Cell.Char>().joinToString("") { it.c.toString() })
    }

    private fun assertKeysAtLeastATarget(width: Float, rows: List<List<Cell>>, label: String) {
        for (row in rows) {
            val units = row.sumOf { it.weight.toDouble() }.toFloat()
            val unit = (width - (row.size - 1) * KeyRows.GAP) / units
            for (cell in row) if (cell !is Cell.Gap) assertTrue("$label: ${cell.weight} x $unit", cell.weight * unit >= MIN_TARGET)
        }
    }

    // ---- The echo ----

    private val count: (Int) -> String = { "$it characters entered" }

    @Test fun anEmptyEchoShowsTheHintOrItsShortFormOrNothing() {
        val hint = "Tap the keys: they go to the PC."
        val short = "Tap the keys."
        assertEquals(EchoView(hint, true), EchoFit.view("", hint, short, 600f, FakeMetrics, count))
        assertEquals(EchoView(short, true), EchoFit.view("", hint, short, 300f, FakeMetrics, count))
        assertEquals(EchoView("", true), EchoFit.view("", hint, short, 100f, FakeMetrics, count))
    }

    @Test fun whatWasTypedShowsWhenItFitsOneLineElseItsCount() {
        assertEquals(EchoView("hello", false), EchoFit.view("hello", "h", "h", 400f, FakeMetrics, count))
        val long = "x".repeat(40)
        val view = EchoFit.view(long, "h", "h", 400f, FakeMetrics, count)
        assertEquals(EchoView("40 characters entered", false), view)
        assertFalse(view.placeholder)
        // The echo never holds more than the recorder keeps
        assertTrue(TypedEcho().typed('a').value.length <= TypedEcho.MAX)
    }
}
