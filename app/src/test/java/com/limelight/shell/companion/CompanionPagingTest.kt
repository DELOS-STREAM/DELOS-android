package com.limelight.shell.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lists of the stream state never scroll: the grid's pages and its columns. */
class CompanionPagingTest {
    // ---- Pages of a grid ----

    @Test fun everythingThatFitsIsOnePageWithoutAPager() {
        // 4 rows of 64 with 8 between need 280; 8 entries in 2 columns are 4 rows
        val plan = GridPaging.plan(height = 280f, rowHeight = 64f, gap = 8f, columns = 2, count = 8)
        assertEquals(GridPlan(rows = 4, perPage = 8, pages = 1, pager = false), plan)
    }

    @Test fun aLongListTakesTheLastRowForThePagerAndSplitsTheRestIntoPages() {
        // 30 keys in 2 columns need 15 rows; 280 holds 4, so 3 rows stay for the entries and the fourth is the pager
        val plan = GridPaging.plan(height = 280f, rowHeight = 64f, gap = 8f, columns = 2, count = 30)
        assertEquals(GridPlan(rows = 3, perPage = 6, pages = 5, pager = true), plan)
        // The pages together cover every entry exactly once
        assertEquals(30, (0 until plan.pages).sumOf { page -> (30 - page * plan.perPage).coerceAtMost(plan.perPage) })
    }

    @Test fun aRoomTooSmallForAnythingStillGivesOneRowAPage() {
        val plan = GridPaging.plan(height = 70f, rowHeight = 64f, gap = 8f, columns = 3, count = 10)
        assertEquals(1, plan.rows)
        assertEquals(3, plan.perPage)
        assertEquals(4, plan.pages)
        assertTrue(plan.pager)
    }

    @Test fun theLastRowIsShortWhenTheEntriesDoNotFillIt() {
        val plan = GridPaging.plan(height = 400f, rowHeight = 64f, gap = 8f, columns = 2, count = 5)
        assertEquals(GridPlan(rows = 3, perPage = 5, pages = 1, pager = false), plan)
        assertEquals(GridPlan(1, 1, 1, false), GridPaging.plan(400f, 64f, 8f, 2, 0))
    }

    @Test fun everyPanelHoldsTwoRowsOfAPageAndThePager() {
        // The sheets give a list's grid at least GRID_MIN; with the pager that is still two rows of entries... never fewer than a row
        for ((name, p) in panels()) {
            val card = CompanionFit.cardHeight(p) * DEFAULT_SCALE - 2 * CompanionFit.cardPadding(p)
            val room = card - 64f - CompanionFit.gap(p)
            val plan = GridPaging.plan(room, 64f, 8f, 2, 30)
            assertTrue("$name: $plan", plan.rows >= 1 && plan.perPage >= 2)
        }
    }

    // ---- Columns ----

    @Test fun theWidestLabelDecidesHowManyColumnsFit() {
        // chrome 48: a label of 200 needs 248 per column
        assertEquals(3, GridPaging.columns(listOf(200f, 120f), width = 800f, gap = 8f, chrome = 48f, max = 3))
        assertEquals(2, GridPaging.columns(listOf(300f), width = 800f, gap = 8f, chrome = 48f, max = 3))
        assertEquals(1, GridPaging.columns(listOf(760f), width = 800f, gap = 8f, chrome = 48f, max = 3))
        assertEquals(2, GridPaging.columns(listOf(100f), width = 800f, gap = 8f, chrome = 48f, max = 2))
        assertEquals(3, GridPaging.columns(emptyList(), width = 800f, gap = 8f, chrome = 48f, max = 3))
    }
}
