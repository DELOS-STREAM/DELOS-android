package com.limelight.shell.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The liquid focus border ([Mercury]): its outline, its drops' reach, its light, and that nothing of it ever jumps. */
class MercuryTest {
    private class Border(val name: String, val width: Float, val height: Float, val corner: Float, val band: Float, val drops: Float)

    private val borders = listOf(
        Border("circle", 220f, 220f, 110f, 5f, 1f),
        Border("cover", 310f, 460f, 32f, 5f, .95f),
        Border("pill", 300f, 84f, 42f, 4f, .93f),
        Border("row", 1500f, 96f, 25f, 3f, Mercury.ROW),
        Border("widest row", 1880f, 260f, 25f, 3f, Mercury.ROW),
        Border("key", 66f, 60f, 8f, 4f, .5f),
        Border("menu row", 420f, 61f, 27f, 3f, .5f),
        Border("almost nothing", 3f, 2f, 40f, 4f, 1f),
    )

    private val accent = 0xFFF0B429.toInt()
    private val light = 0xFFFFFFFF.toInt()
    private val dark = 0xFF000000.toInt()

    private fun MercuryShape.show(border: Border, motion: MercuryMotion, unit: Float = 1f, alpha: Float = 1f) {
        outline(border.width, border.height, border.corner)
        motion.place(length)
        build(motion, border.band, border.drops, unit, 0f, 0f, alpha, accent, light, dark)
    }

    @Test
    fun theOutlineIsClosedAndEvenRoundItsCorners() {
        for (b in borders) {
            val shape = MercuryShape()
            shape.outline(b.width, b.height, b.corner)
            val r = b.corner.coerceIn(1f, maxOf(1f, minOf(b.width, b.height) / 2f))
            val step = shape.length / shape.points
            for (i in 0 until shape.points) {
                val j = (i + 1) % shape.points
                val far = hypot(shape.pointX(j) - shape.pointX(i), shape.pointY(j) - shape.pointY(i))
                assertTrue("${b.name}: $far between two points $step apart", far <= step * 1.01f + .01f)
                assertEquals("${b.name}: a normal's length", 1f, hypot(shape.normalX(i), shape.normalY(i)), .001f)
                val turn = hypot(shape.normalX(j) - shape.normalX(i), shape.normalY(j) - shape.normalY(i))
                assertTrue("${b.name}: the normal turns by $turn at once", turn <= step / r * 1.01f + .001f)
            }
        }
        val circle = MercuryShape().apply { outline(200f, 200f, 100f) }
        assertEquals((200 * PI).toFloat(), circle.length, .01f)
        for (i in 0 until circle.points) assertEquals(100f, hypot(circle.pointX(i) - 100f, circle.pointY(i) - 100f), .01f)
    }

    @Test
    fun noDropReachesFartherThanItsShareOfAWholeOne() {
        for (b in borders) {
            val motion = MercuryMotion().apply { arrive(.12f) }
            val shape = MercuryShape()
            var highest = 0f
            repeat(60 * 40) {
                shape.outline(b.width, b.height, b.corner)
                motion.advance(1 / 60f, shape.length)
                if (it % 7 == 0) {
                    shape.show(b, motion)
                    for (i in 0 until shape.points) highest = maxOf(highest, shape.rise(i))
                }
            }
            val past = highest + Mercury.FILM * b.band - b.band / 2f
            assertTrue("${b.name}: $past past the border", past <= Mercury.past(b.band, b.drops) + .001f)
            // and they are there: a border of a film alone would be no waves
            assertTrue("${b.name}: only $highest high", highest >= .6f * Mercury.DROP * b.drops * MercuryMotion.scale(shape.length))
        }
    }

    @Test
    fun theLightStaysOnTheMetalAndOutsideItIsOnlyTheAccentsGlow() {
        for (b in borders) {
            val motion = MercuryMotion().apply { arrive(0f) }
            val shape = MercuryShape()
            shape.outline(b.width, b.height, b.corner)
            repeat(200) { motion.advance(1 / 60f, shape.length) }
            shape.show(b, motion, unit = 2f)
            var lit = 0
            for (v in 0 until shape.vertexCount) {
                val p = (v / MercuryShape.ACROSS) % shape.points
                val x = shape.vertices[2 * v] / 2f
                val y = shape.vertices[2 * v + 1] / 2f
                val off = (x - shape.pointX(p)) * shape.normalX(p) + (y - shape.pointY(p)) * shape.normalY(p)
                val metal = off >= -b.band / 2f && off <= b.band * Mercury.FILM + shape.rise(p)
                val opaque = shape.colors[v] ushr 24 == 255
                assertEquals("${b.name}: metal at $off is solid, all else is not", metal, opaque)
                if (!metal) assertEquals("${b.name}: only the accent glows at $off", accent and 0xFFFFFF, shape.colors[v] and 0xFFFFFF)
                else if (shape.colors[v] != accent) lit++
            }
            if (b.width > 60f) assertTrue("${b.name}: nothing shines", lit > 0)
        }
    }

    @Test
    fun aBorderThatMovesAndChangesItsSizeNeverJumps() {
        // A pill's border glides to a wide row and on to a circle, as in one host, with every number of drops between
        val motion = MercuryMotion().apply { arrive(.3f) }
        var length = 560f
        repeat(300) { motion.advance(1 / 60f, length) }
        motion.place(length)
        fun drops() = (0 until motion.drops).map { motion.at[it] / length to motion.height[it] }
        var before = drops()
        val counts = mutableSetOf(before.size)
        for (frame in 0 until 300) {
            length = when { frame < 30 -> 560f + 3000f * frame / 30f; frame < 150 -> 3560f; frame < 180 -> 3560f - 3280f * (frame - 150) / 30f; else -> 280f }
            motion.advance(1 / 60f, length)
            motion.place(length)
            val now = drops()
            counts += now.size
            // Each drop was there a frame ago, about as high and close by on the outline; one that comes or goes does it from and to nothing
            fun missing(of: List<Pair<Float, Float>>, among: List<Pair<Float, Float>>) = of.filter { (at, height) ->
                height > 1f && among.none { (a, h) -> abs(h - height) < 1f && abs(a - at).let { minOf(it, 1f - it) } < .1f }
            }
            assertTrue("frame $frame: from nowhere ${missing(now, before)}", missing(now, before).isEmpty())
            assertTrue("frame $frame: gone at once ${missing(before, now)}", missing(before, now).isEmpty())
            before = now
        }
        assertTrue("$counts", counts.min() == Mercury.LEAST_DROPS && counts.max() >= 10)
    }

    @Test
    fun anotherBorderTakesTheDropsOverWhereTheyAre() {
        val card = MercuryMotion().apply { arrive(.5f) }
        repeat(100) { card.advance(1 / 60f, 1500f) }
        val flight = MercuryMotion().apply { arrive(0f); takeOver(card) }
        card.place(1500f)
        flight.place(1500f)
        assertEquals(card.drops, flight.drops)
        for (i in 0 until card.drops) {
            assertEquals(card.at[i], flight.at[i], 0f)
            assertEquals(card.height[i], flight.height[i], 0f)
        }
    }

    @Test
    fun theDropsStartWhereTheFocusComesFrom() {
        val shape = MercuryShape().apply { outline(300f, 100f, 50f) }
        val hit = shape.nearest(900f, 50f)
        val motion = MercuryMotion().apply { repeat(500) { advance(1 / 60f, 700f) }; arrive(hit); advance(0f, 700f) }
        shape.show(Border("", 300f, 100f, 50f, 4f, 1f), motion)
        val top = (0 until shape.points).maxBy { shape.rise(it) }
        assertTrue("at ${shape.pointX(top)}", shape.pointX(top) > 290f)
    }

    @Test
    fun theClockRunsOnlyWhileABorderIsDrawn() {
        val clock = FocusClock()
        assertFalse(clock.running)
        clock.seen()
        assertTrue(clock.running)
        for (i in 1L..20L) {
            assertTrue(clock.tick(i * 16_000_000L))
            clock.seen()
        }
        var left = 0
        while (clock.tick(1_000_000_000L + left)) left++
        assertTrue("$left frames after the last border", left <= 4)
        assertFalse(clock.running)
        clock.seen()
        assertTrue(clock.running && clock.tick(2_000_000_000L))
    }

    @Test
    fun bordersAreStillWithReducedMotionOnATvAndInBatterySaver() {
        assertTrue(focusBordersMove(reduced = false, tv = false, saver = false))
        assertFalse(focusBordersMove(reduced = true, tv = false, saver = false))
        assertFalse(focusBordersMove(reduced = false, tv = true, saver = false))
        assertFalse(focusBordersMove(reduced = false, tv = false, saver = true))
    }

    @Test
    fun aBorderUnderAnotherLevelIsCovered() {
        var layer = false
        var picker = false
        val page = FocusWaves(FocusClock()) { false }.under { layer }
        val over = page.under { picker }
        assertFalse(page.covered() || over.covered())
        picker = true
        assertTrue(!page.covered() && over.covered())
        picker = false
        layer = true
        assertTrue(page.covered() && over.covered())
    }
}
