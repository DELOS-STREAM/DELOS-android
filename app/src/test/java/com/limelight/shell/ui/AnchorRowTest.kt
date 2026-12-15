package com.limelight.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AnchorRowTest {
    @Test fun `every step past the start glides the focused item to the anchor`() {
        // Items 546 px apart, the row scrolled so item 0 rests at the anchor: each step scrolls by one item, from the very first
        val offsets = mapOf(0 to 0, 1 to 546, 2 to 1092, 3 to 1638, 4 to 2184)
        assertEquals(AnchorRow.Step.Glide(546f), AnchorRow.step(1, offsetOf = offsets::get))
        assertEquals(AnchorRow.Step.Glide(2184f), AnchorRow.step(4, offsetOf = offsets::get))
    }

    @Test fun `stepping back glides the row back`() {
        val offsets = mapOf(2 to -546, 3 to 0, 4 to 546)
        assertEquals(AnchorRow.Step.Glide(-546f), AnchorRow.step(2, offsetOf = offsets::get))
    }

    @Test fun `an item at the anchor stays`() {
        assertEquals(AnchorRow.Step.Stay, AnchorRow.step(3, offsetOf = mapOf(3 to 0)::get))
    }

    @Test fun `an item not laid out is jumped to`() {
        assertEquals(AnchorRow.Step.Jump, AnchorRow.step(9, offsetOf = mapOf(0 to 0, 1 to 546)::get))
    }

    @Test fun `a step during a glide adds only what the glide does not already cover`() {
        // Halfway to item 1 (300 px still to go), the next press aims at item 2, 846 px away now
        assertEquals(AnchorRow.Step.Glide(546f), AnchorRow.step(2, remaining = 300f, offsetOf = mapOf(2 to 846)::get))
        // The glide already heads for the item: nothing to add
        assertEquals(AnchorRow.Step.Stay, AnchorRow.step(1, remaining = 546f, offsetOf = mapOf(1 to 546)::get))
    }

    @Test fun `near the end the glide aims at the row's end, not past it`() {
        // The row can scroll 200 px more: a cover 900 px out glides only to the end
        assertEquals(AnchorRow.Step.Glide(200f), AnchorRow.step(5, forward = 200f, offsetOf = mapOf(5 to 900)::get))
        // Already heading for the end: the next cover adds nothing
        assertEquals(AnchorRow.Step.Stay, AnchorRow.step(6, remaining = 200f, forward = 200f, offsetOf = mapOf(6 to 1446)::get))
        // At the start the row never aims before its first item
        assertEquals(AnchorRow.Step.Glide(-120f), AnchorRow.step(0, back = 120f, offsetOf = mapOf(0 to -500)::get))
    }

    @Test fun `holding the D-pad glides on without stopping and lands exactly on the anchor`() {
        val row = FakeRow(gap = 546f, items = 12, end = 11 * 546f - 900f)
        val driver = ListScrollDriver(1f)
        var focused = 0
        var stoppedBetween = false
        var hitEnd = false
        // Eight presses 100 ms apart (a held D-pad's repeat), frames of 16 ms, then the row comes to rest
        for (frame in 0 until 200) {
            if (frame % 6 == 0 && frame / 6 < 8) {
                focused++
                val step = AnchorRow.step(focused, driver.remaining, row.back(), row.forward(), row::offsetOf)
                if (step is AnchorRow.Step.Glide) driver.retarget(step.delta)
            }
            if (!driver.active) {
                if (frame in 1 until 48) stoppedBetween = true
                continue
            }
            val asked = driver.step(.016f)
            if (abs(row.scrollBy(asked) - asked) > ListScrollDriver.REST_PX) hitEnd = true
        }
        assertTrue("the glide never stops between held steps", !stoppedBetween)
        assertTrue("the glide never runs into the row's end", !hitEnd)
        assertEquals(8, focused)
        // A lazy row reports whole-pixel offsets: the glide lands within half a pixel, on the same pixel as the anchor
        assertEquals(8 * 546f, row.position, .5f)
        assertEquals(0, row.offsetOf(focused))
    }

    @Test fun `at the end of the row the glide lands on the end`() {
        val row = FakeRow(gap = 546f, items = 6, end = 5 * 546f - 900f)
        val driver = ListScrollDriver(1f)
        for (i in 1..5) {
            val step = AnchorRow.step(i, driver.remaining, row.back(), row.forward(), row::offsetOf)
            if (step is AnchorRow.Step.Glide) driver.retarget(step.delta)
            repeat(6) { if (driver.active) row.scrollBy(driver.step(.016f)) }
        }
        var hitEnd = false
        while (driver.active) {
            val asked = driver.step(.016f)
            if (abs(row.scrollBy(asked) - asked) > ListScrollDriver.REST_PX) hitEnd = true
        }
        assertTrue(!hitEnd)
        assertEquals(row.end, row.position, .01f)
    }

    @Test fun `a long press waits for its step, then opens at once where the cover will rest`() {
        // The step is not taken yet, or taken but not laid out: wait
        assertEquals(null, AnchorRow.menuRest(asked = false, laidOut = false, restAtLayout = 0f, restNow = 0f, frames = 0))
        assertEquals(null, AnchorRow.menuRest(asked = true, laidOut = false, restAtLayout = 0f, restNow = 546f, frames = 5))
        // Laid out mid-glide: open now, moved back by what the row glided on from that layout, not by what is left at this moment
        assertEquals(400f, AnchorRow.menuRest(asked = true, laidOut = true, restAtLayout = 400f, restNow = 380f, frames = 1))
        // Nothing glides (the cover was already at the anchor, reduced motion, the pointer's focus): where it is, after the row's layouts
        assertEquals(null, AnchorRow.menuRest(asked = true, laidOut = false, restAtLayout = 0f, restNow = 0f, frames = 1))
        assertEquals(0f, AnchorRow.menuRest(asked = false, laidOut = false, restAtLayout = 0f, restNow = 0f, frames = AnchorRow.MENU_FRAMES))
    }

    @Test fun `the menu's place is where the long-pressed cover lands`() {
        val row = FakeRow(gap = 546f, items = 12, end = 11 * 546f - 900f)
        val driver = ListScrollDriver(1f)
        // The cover three items on is long-pressed: its step starts the glide; a few frames on, a layout records where it is drawn
        val step = AnchorRow.step(3, driver.remaining, row.back(), row.forward(), row::offsetOf) as AnchorRow.Step.Glide
        driver.retarget(step.delta)
        repeat(5) { row.scrollBy(driver.step(.016f)) }
        val drawnAt = 3 * 546f - row.position
        val rest = AnchorRow.menuRest(asked = true, laidOut = true, restAtLayout = driver.remaining, restNow = driver.remaining, frames = 5)!!
        val menuAt = drawnAt - rest
        while (driver.active) row.scrollBy(driver.step(.016f))
        assertEquals(3 * 546f - row.position, menuAt, .5f)
        assertEquals(0f, menuAt, .5f)
    }

    /** A row of [items] spaced [gap] apart that scrolls from 0 to [end]; item offsets from the anchor at [position]. */
    private class FakeRow(val gap: Float, val items: Int, val end: Float) {
        var position = 0f

        fun offsetOf(i: Int): Int? = if (i in 0 until items) Math.round(i * gap - position) else null
        fun back() = position
        fun forward() = end - position

        fun scrollBy(delta: Float): Float {
            val next = (position + delta).coerceIn(0f, end)
            val moved = next - position
            position = next
            return moved
        }
    }
}
