package com.limelight.shell.ui

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Coloured triangles a [MeshPainter] draws: x, y of each vertex, its colour (ARGB), three of [indices] to a triangle. */
internal interface Mesh {
    val vertices: FloatArray
    val colors: IntArray
    val indices: ShortArray
    val vertexCount: Int
    val indexCount: Int
}

/**
 * The three contour lines of a settings heading (owner, 2026-12-30, "5C"; prototype `build/nastaveni-1/heads.js`): they close round the icon and
 * the name like contours round an island and run out to the right. A line is a filled shape whose width changes along the way. Numbers in stage
 * pixels on a canvas [HEIGHT] high that begins [LEFT] before the heading; one mesh, no layer, no blur, nothing allocated while it moves.
 */
internal class ContourShape : Mesh {
    override var vertices = FloatArray(0)
        private set
    override var colors = IntArray(0)
        private set
    override var indices = ShortArray(0)
        private set
    override var vertexCount = 0
        private set
    override var indexCount = 0
        private set

    private var width = 0f
    private var end = 0f
    private var to = 0f
    private var px = FloatArray(0)
    private var py = FloatArray(0)
    private var pw = FloatArray(0)

    /** The strength along the way, of a line and of the ground under it: where, how much. */
    private val stopAt = FloatArray(STOPS)
    private val stopLine = FloatArray(STOPS)
    private val groundAt = FloatArray(STOPS + 1)
    private val ground = FloatArray(STOPS + 1)

    /** What of the lines the name takes away: a coverage for each stage pixel of a box [maskWidth] wide from [maskAt] on; null: nothing yet. */
    var mask: FloatArray? = null
        private set
    private var maskAt = 0f
    private var maskWidth = 0

    fun mask(coverage: FloatArray?, from: Float, wide: Int) {
        mask = coverage
        maskAt = from
        maskWidth = wide
    }

    /** A heading [wide] stage px across whose name ends at [nameEnd] of it. */
    fun size(wide: Float, nameEnd: Float) {
        val w = wide + LEFT
        val e = LEFT + nameEnd
        if (w == width && e == end) return
        width = w
        end = e
        to = w - 26f
        val l = max(1f, to - e)
        val gain = (l * .55f).coerceIn(16f, 90f)
        var n = 0
        fun stop(x: Float, k: Float) {
            stopAt[n] = max(if (n == 0) 0f else stopAt[n - 1], x)
            stopLine[n++] = k
        }
        stop(0f, .5f)
        stop(ICON + 20f, .48f)
        for (i in 0..8) stop(mix(e - 14f, e + gain, i / 8f), mix(.48f, 1f, softer(i / 8f)))
        stop(e + max(gain, l * .58f), 1f)
        stop(to, 0f)
        for (i in 0 until STOPS - 1) { groundAt[i] = stopAt[i]; ground[i] = stopLine[i] * stopLine[i] }
        val m = stopAt[STOPS - 2]
        groundAt[STOPS - 1] = mix(m, to, .45f)
        ground[STOPS - 1] = .12f
        groundAt[STOPS] = mix(m, to, .65f)
        ground[STOPS] = 0f
        val most = LINES.maxOf(::points)
        px = FloatArray(most); py = FloatArray(most); pw = FloatArray(most)
        vertexCount = LINES.sumOf(::points) * 2 * ACROSS
        vertices = FloatArray(vertexCount * 2)
        // Android before 12 wants as many colours as there are coordinates
        colors = IntArray(vertexCount * 2)
        indexCount = LINES.sumOf { points(it) - 1 } * 2 * (ACROSS - 1) * 6
        indices = ShortArray(indexCount)
        var at = 0
        var v = 0
        for (line in LINES) repeat(2) {
            val count = points(line)
            for (p in 0 until count - 1) for (a in 0 until ACROSS - 1) {
                val q = v + p * ACROSS + a
                indices[at++] = q.toShort(); indices[at++] = (q + 1).toShort(); indices[at++] = (q + ACROSS).toShort()
                indices[at++] = (q + 1).toShort(); indices[at++] = (q + ACROSS + 1).toShort(); indices[at++] = (q + ACROSS).toShort()
            }
            v += count * ACROSS
        }
    }

    private fun steps(from: Float, to: Float): Int = max(4, ceil((to - from) / STEP).toInt())
    private fun points(line: Int): Int = steps(ICON, begins(line)) + 1 + ARC - 1 + steps(ICON, to) + 1

    /**
     * The lines at [time] seconds, alive by [life] (0: at rest, in [quiet]; 1: each in its own of [lines]), [age] seconds after the focus came in (a swell
     * runs along them once), shown up to [shown] of the way from the left. [ground]: the page's colour under them. [unit]: pixels of a stage pixel;
     * [x], [y]: the canvas' corner in pixels.
     */
    fun build(time: Float, life: Float, age: Float, shown: Float, lines: IntArray, quiet: Int, page: Int, unit: Float, x: Float, y: Float) {
        val live = soft(life)
        val swell = if (age > 6f) 0f else exp(-age / 1.1f) * live
        var v = 0
        for (line in LINES) {
            val n = place(line, time, swell, age * 520f)
            if (shown < 1f) {
                val edge = width * softer(shown) * 1.15f
                for (i in 0 until n) pw[i] *= soft((edge - px[i]) / (width * .15f))
            }
            val rest = (if (line == 1) .62f else .46f) * (1f - live)
            val lit = live * if (line == 1) 1f else .92f
            val whole = lit + rest * (1f - lit)
            v = strip(n, v, 4f, page, .4f, groundAt, ground, unit, x, y)
            v = strip(n, v, 0f, blend(quiet, lines[line], if (whole <= 0f) 0f else lit / whole), whole, stopAt, stopLine, unit, x, y)
        }
    }

    /** One line's shape, [more] wider than it is: solid in the middle, half a pixel soft on both sides. */
    private fun strip(n: Int, from: Int, more: Float, color: Int, alpha: Float, at: FloatArray, strength: FloatArray, unit: Float, x: Float, y: Float): Int {
        var v = from
        val rgb = color and 0xFFFFFF
        var s = 0
        for (i in 0 until n) {
            val a = max(0, i - 1)
            val b = min(n - 1, i + 1)
            val dx = px[b] - px[a]
            val dy = py[b] - py[a]
            val length = sqrt(dx * dx + dy * dy).let { if (it == 0f) 1f else it }
            val w = pw[i]
            val wide = w + if (w > .05f) more * min(1f, w) else 0f
            val half = wide * unit / 2f
            val core = max(0f, half - .5f)
            // Narrower than a pixel: as much fainter instead
            val thin = min(1f, half * 2f)
            // The way goes back once, round the icon, so the stop is looked for from where the last one was, both ways
            while (s > 0 && px[i] < at[s]) s--
            while (s < at.size - 2 && px[i] > at[s + 1]) s++
            val span = at[s + 1] - at[s]
            val k = if (px[i] >= at[at.size - 1]) strength[strength.size - 1] else mix(strength[s], strength[s + 1], if (span <= 0f) 1f else ((px[i] - at[s]) / span).coerceIn(0f, 1f))
            val c = (((alpha * k * thin * (1f - taken(px[i], py[i]))).coerceIn(0f, 1f) * 255f + .5f).toInt() shl 24) or rgb
            val nx = -dy / length
            val ny = dx / length
            val cx = x + px[i] * unit
            val cy = y + py[i] * unit
            v = vertex(v, cx - nx * (half + .5f), cy - ny * (half + .5f), rgb)
            v = vertex(v, cx - nx * core, cy - ny * core, c)
            v = vertex(v, cx + nx * core, cy + ny * core, c)
            v = vertex(v, cx + nx * (half + .5f), cy + ny * (half + .5f), rgb)
        }
        return v
    }

    private fun vertex(v: Int, x: Float, y: Float, color: Int): Int {
        vertices[v * 2] = x
        vertices[v * 2 + 1] = y
        colors[v] = color
        return v + 1
    }

    private fun taken(x: Float, y: Float): Float {
        val coverage = mask ?: return 0f
        val fx = x - maskAt
        val fy = y
        val ix = fx.toInt()
        val iy = fy.toInt()
        if (fx < 0f || fy < 0f || ix >= maskWidth - 1 || iy >= HEIGHT.toInt() - 1) return 0f
        val top = mix(coverage[iy * maskWidth + ix], coverage[iy * maskWidth + ix + 1], fx - ix)
        val low = mix(coverage[(iy + 1) * maskWidth + ix], coverage[(iy + 1) * maskWidth + ix + 1], fx - ix)
        return mix(top, low, fy - iy)
    }

    /**
     * Line [i] into the point buffers. The icon is the summit: the outer line comes from below it, goes round and swings high over the name; the other two come
     * from above it, go round and run under the name. So the island is open: a summit, a saddle, a long hill, and no two sides are parallel.
     */
    private fun place(i: Int, t: Float, swell: Float, crest: Float): Int {
        val side = if (i == 0) -1f else 1f
        val ring = RING[i]
        val begins = begins(i)
        val e = end
        val l = max(1f, to - e)
        val join = (l * .8f).coerceIn(26f, 116f)
        var n = 0
        val back = steps(ICON, begins)
        for (j in back downTo 0) {
            val x = mix(ICON, begins, j / back.toFloat())
            put(n++, x, CENTRE - side * (ring - 3.4f * soft((x - ICON) / 60f) * if (i == 0) .5f else 1f), wide(i, x) * .82f * softer((begins - x) / (begins - ICON)))
        }
        for (a in 1 until ARC) {
            val q = a / ARC.toFloat() * PI.toFloat()
            val r = ring + 1.1f * sin(q * 2f + i * 1.6f + t * .3f) * sin(q)
            put(n++, ICON - r * sin(q), CENTRE - side * r * cos(q), wide(i, 40f * q) * .82f)
        }
        val run = steps(ICON, to)
        for (j in 0..run) {
            val x = mix(ICON, to, j / run.toFloat())
            val q = softer((x - e + JOINS[i]) / join)
            val push = if (swell < .001f) 0f else ((x - crest) / 95f).let { exp(-it * it) } * swell
            val own = CENTRE + side * beside(i, min(x, e + 40f), t, if (x <= e + 40f) push else 0f)
            val y = if (q <= 0f) own else mix(own, tail(i, x, t, push, .3f + .7f * soft((x - e - join * .6f) / min(230f, max(60f, l)))), q)
            val half = mix(e, to, .45f)
            put(n++, x, y, wide(i, x) * mix(.82f, 1f, q) * if (x > e) 1f - .55f * soft((x - half) / (to - half)) else 1f)
        }
        return n
    }

    private fun put(n: Int, x: Float, y: Float, w: Float) { px[n] = x; py[n] = y; pw[n] = w }

    /** How far from the centre line [i] runs beside the summit and along the name. */
    private fun beside(i: Int, x: Float, t: Float, push: Float): Float {
        val foot = ICON + 26f
        val u = ((x - foot) / max(40f, end - foot)).coerceIn(0f, 1f)
        val wave = soft((x - ICON) / 60f) * (.9f * sin(x / 57f + i * 1.9f - t * .42f) + push * 1.2f)
        return when (i) {
            0 -> mix(RING[0], 14.8f, soft((x - ICON) / 82f)) + 14f * hill(u.pow(1.25f)) + wave
            1 -> mix(RING[1], 12.4f, soft((x - ICON) / 62f)) + 1.5f * sin(PI.toFloat() * u * 2.2f) * u + .7f * wave
            else -> mix(RING[2], 15.6f, soft((x - ICON) / 78f)) + 8.4f * hill(u.pow(.72f)) + wave
        }
    }

    private fun hill(u: Float): Float = sin(PI.toFloat() * u).let { it * it }

    /** How line [i] runs behind the name, [open] of the way apart from the others. */
    private fun tail(i: Int, x: Float, t: Float, push: Float, open: Float): Float {
        val s = x - (end - 10f)
        val k = i - 1
        return CENTRE + k * 9.5f * open + soft(s / 120f) * (4.2f * sin(s / 88f - t * .5f + k * .55f) + 2.2f * sin(s / 47f + t * .33f + k * 1.25f)) + push * (k * 3f - 3.4f)
    }

    /** The width of line [i] at [x]: finer than a stroke's, the middle one leads, never the same for long. */
    private fun wide(i: Int, x: Float): Float = (if (i == 1) 1.85f else 1.35f) * (.84f + .16f * sin(x / 61f + i * 2.1f))

    private fun begins(line: Int): Float = ICON + when (line) { 0 -> 62f; 1 -> 44f; else -> 56f }

    companion object {
        /** The canvas: its height, its middle (the heading's), how far before the heading it begins, the icon's middle on it. */
        const val HEIGHT = 76f
        const val CENTRE = HEIGHT / 2f
        const val LEFT = 18f
        const val ICON = LEFT + 18f

        /** The moment of the still picture (a TV, reduced motion, Battery Saver). */
        const val STILL = 3.2f

        private const val STEP = 4f
        private const val ARC = 20
        private const val ACROSS = 4
        private const val STOPS = 13
        private val RING = floatArrayOf(29.4f, 21.4f, 25.2f)
        private val JOINS = floatArrayOf(30f, 6f, 18f)

        /** The order they are drawn in: the middle one last. */
        private val LINES = intArrayOf(0, 2, 1)

        fun soft(q: Float): Float = q.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        fun softer(q: Float): Float = q.coerceIn(0f, 1f).let { it * it * it * (it * (it * 6f - 15f) + 10f) }
        private fun mix(a: Float, b: Float, q: Float): Float = a + (b - a) * q

        private fun blend(a: Int, b: Int, q: Float): Int {
            fun part(shift: Int) = mix((a ushr shift and 0xFF).toFloat(), (b ushr shift and 0xFF).toFloat(), q).toInt() shl shift
            return part(16) or part(8) or part(0)
        }

        /**
         * What letters with the coverage [alpha] ([wide] × [high], 0 to 1) take of a line near them: all of it on them, softly less around ([near] and [far], the
         * blurs' deviations).
         */
        fun around(alpha: FloatArray, wide: Int, high: Int, near: Float = 2f, far: Float = 4.5f): FloatArray {
            val a = blurred(alpha, wide, high, near)
            val b = blurred(alpha, wide, high, far)
            return FloatArray(alpha.size) { 1f - (1f - a[it].coerceIn(0f, 1f)) * (1f - b[it].coerceIn(0f, 1f)) }
        }

        private fun blurred(from: FloatArray, wide: Int, high: Int, deviation: Float): FloatArray {
            val radius = ceil(deviation * 3f).toInt()
            val weights = FloatArray(2 * radius + 1) { exp(-(it - radius) * (it - radius) / (2f * deviation * deviation)) }.let { w -> val sum = w.sum(); FloatArray(w.size) { w[it] / sum } }
            val across = FloatArray(from.size)
            val out = FloatArray(from.size)
            for (y in 0 until high) for (x in 0 until wide) {
                var sum = 0f
                for (d in -radius..radius) if (x + d in 0 until wide) sum += from[y * wide + x + d] * weights[d + radius]
                across[y * wide + x] = sum
            }
            for (y in 0 until high) for (x in 0 until wide) {
                var sum = 0f
                for (d in -radius..radius) if (y + d in 0 until high) sum += across[(y + d) * wide + x] * weights[d + radius]
                out[y * wide + x] = sum
            }
            return out
        }
    }
}
