package com.limelight.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The contour lines round a settings heading: they stay on their canvas, give way to the letters and rest where nothing is alive. */
class ContourShapeTest {
    private val quiet = 0xFF808080.toInt()
    private val lines = intArrayOf(0xFF0000FF.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt())

    private fun shape(wide: Float = 800f, end: Float = 250f) = ContourShape().apply { size(wide, end) }

    private fun ContourShape.build(time: Float = 1f, life: Float = 1f, age: Float = 9f, shown: Float = 1f, unit: Float = 1f) =
        build(time, life, age, shown, lines, quiet, 0xFF000000.toInt(), unit, 0f, 0f)

    private fun ContourShape.seen() = (0 until vertexCount).filter { colors[it] ushr 24 > 0 }

    @Test fun theLinesStayOnTheirCanvasWhereverTheyMove() {
        for ((wide, end) in listOf(420f to 130f, 420f to 380f, 1100f to 300f)) for (step in 0..60) {
            val s = shape(wide, end).apply { build(time = step * .7f, age = step * .05f) }
            for (v in s.seen()) {
                assertTrue("$wide $end ${s.vertices[v * 2]}", s.vertices[v * 2] in 0f..wide + ContourShape.LEFT)
                assertTrue("$wide $end at $step: ${s.vertices[v * 2 + 1]}", s.vertices[v * 2 + 1] in 0f..ContourShape.HEIGHT)
            }
        }
    }

    @Test fun aRestingHeadingIsQuietAndALiveOneWearsItsColours() {
        val s = shape()
        s.build(life = 0f)
        assertEquals(setOf(0x808080, 0), s.seen().map { s.colors[it] and 0xFFFFFF }.toSet())
        s.build(life = 1f)
        assertEquals(lines.map { it and 0xFFFFFF }.toSet() + 0, s.seen().map { s.colors[it] and 0xFFFFFF }.toSet())
    }

    @Test fun theLinesComeInFromTheLeftAndLeaveTheLettersFree() {
        val s = shape()
        s.build(shown = .4f)
        val half = s.seen().maxOf { s.vertices[it * 2] }
        s.build(shown = 1f)
        assertTrue(half < s.seen().maxOf { s.vertices[it * 2] })
        // A name whose picture covers a box: nothing of a line is left in it
        val wide = 200
        val high = ContourShape.HEIGHT.toInt()
        s.mask(FloatArray(wide * high) { 1f }, 60f, wide)
        s.build()
        assertEquals(emptyList<Int>(), s.seen().filter { s.vertices[it * 2] in 62f..256f && s.vertices[it * 2 + 1] in 2f..72f })
    }

    @Test fun aFrameUsesTheBuffersItHas() {
        val s = shape()
        s.build()
        val (vertices, colors) = s.vertices to s.colors
        s.size(800f, 250f)
        s.build(time = 2f)
        assertSame(vertices, s.vertices)
        assertSame(colors, s.colors)
        assertTrue(s.indices.all { it in 0 until s.vertexCount })
    }

    @Test fun theLettersPictureFadesAroundThem() {
        val wide = 60
        val high = 40
        val around = ContourShape.around(FloatArray(wide * high) { if (it % wide in 20..40 && it / wide in 10..30) 1f else 0f }, wide, high)
        assertTrue(around[20 * wide + 30] > .95f)
        assertTrue(around[20 * wide + 44] in .05f..around[20 * wide + 41])
        assertTrue(around[20 * wide + 58] < .02f)
    }
}
