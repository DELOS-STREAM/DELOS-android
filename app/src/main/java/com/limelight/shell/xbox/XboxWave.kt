package com.limelight.shell.xbox

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * "Esíčko", the background of the XBOX side (owner, 2026-12-27; prototype `xbox-proto/scenes.js`, its `NOTES.md` explains every number):
 * one large wave of wide, filled ribbons nested side by side crosses the picture. Each ribbon has its own green, is brightest at its
 * leading edge and fades at its ends; a white line runs along some leading edges, thick and glowing in the bends; thin lines run ahead.
 * An original drawing from formulas, not a copy of the console's.
 *
 * It is laid out in 1920 × 1080 units fitted to the stage; the widths of lines and glows stay stage px, so the program is drawn on a canvas
 * scaled to stage px. The time never starts over and its motions have no common period: there is no loop and no seam. In the zones around
 * texts that have no surface of their own the wave is calmer ([WaveCalm]).
 */
internal object XboxWave {
    /** How often the moving wave is drawn, at most: the PlayStation background's pace. */
    const val FRAME_NANOS = 31_000_000L

    /** Seconds added to the clock: the first picture. */
    const val START = 40f

    /** The clock's second of the one picture a TV and reduced motion show. */
    const val STILL = 140f

    /** The zones the program takes at most. */
    const val ZONES = 14

    /** What does not change from frame to frame: the uniforms by name. */
    val SHAPE: Map<String, FloatArray> = mapOf(
        // origin x, y, the axis in degrees (rising to the right), how far the whole wave rises and sinks across it
        "uPlace" to floatArrayOf(930f, 640f, -27f, 60f),
        // amplitude and length (wave length / 2π) of the large bend and of the small one that makes it irregular
        "uBend" to floatArrayOf(172f, 285f, 26f, 126f),
        // the bends' phases, how fast they travel along the wave (rad/s), the brightness of the fills
        "uPhase" to floatArrayOf(2.2f, .7f, .036f, 1.15f),
        // a ribbon's width, the filled ribbons, how many ribbons a second pass, the thin lines ahead of them
        "uRibbon" to floatArrayOf(84f, 6f, .05f, 2f),
        // where the first ribbon lives along the axis, how much further along each newer one does, the length of the ends' fade
        "uEnds" to floatArrayOf(-900f, 1600f, 220f, 460f),
        // the strength of the white line and its glow
        "uEdge" to floatArrayOf(1.15f),
        // a calm zone: the falloff around it (px), the light the wave keeps in it, the share of that its white lines keep
        "uFade" to floatArrayOf(92f),
        "uKeep" to floatArrayOf(.42f),
        "uLine" to floatArrayOf(.3f),
    )

    private class Greens(base: Long, deep: Long, mid: Long, leaf: Long, lime: Long) {
        val uniforms = mapOf("cBase" to rgb(base), "cDeep" to rgb(deep), "cMid" to rgb(mid), "cLeaf" to rgb(leaf), "cLime" to rgb(lime), "cEdge" to floatArrayOf(1f, 1f, 1f))

        private fun rgb(color: Long) = Color(color).let { floatArrayOf(it.red, it.green, it.blue) }
    }

    private val dark = Greens(0xFF020902, 0xFF0A4F0A, 0xFF107C10, 0xFF4F9A12, 0xFF8CC00A)
    private val light = Greens(0xFFF3F6F1, 0xFF93C27A, 0xFFABD386, 0xFFC4E39A, 0xFFDBF08A)

    /** The colours of the [darkTheme] or the light theme: the uniforms by name. */
    fun colours(darkTheme: Boolean): Map<String, FloatArray> = (if (darkTheme) dark else light).uniforms

    /** What stands where the wave cannot be drawn, or not yet. */
    fun base(darkTheme: Boolean): Color = colours(darkTheme).getValue("cBase").let { Color(it[0], it[1], it[2]) }

    /**
     * The program (AGSL on Android 13+, SkSL on the desktop). `step01` is smoothstep written out, because the edges are often given from high
     * to low, which the built-in one leaves undefined.
     */
    const val PROGRAM = """
uniform float2 size;
uniform float time;
uniform float light;
uniform float3 cBase; uniform float3 cDeep; uniform float3 cMid; uniform float3 cLeaf; uniform float3 cLime; uniform float3 cEdge;
uniform float4 uPlace; uniform float4 uBend; uniform float4 uPhase; uniform float4 uRibbon; uniform float4 uEnds;
uniform float uEdge; uniform float uFade; uniform float uKeep; uniform float uLine;
uniform float4 zone[14];
uniform float zoneOn[14];

float step01(float from, float to, float v) { v = clamp((v - from) / (to - from), 0.0, 1.0); return v * v * (3.0 - 2.0 * v); }
float edgeAt(float m, float w) { return w * (m + 0.13 * sin(1.7 * m)); }
float3 tint(float k) {
    float q = fract(k * 0.3819 + 0.21) * 4.0;
    float3 a = mix(cMid, cLime, step01(0.6, 1.0, q));
    a = mix(a, cDeep, step01(1.6, 2.0, q));
    a = mix(a, cLeaf, step01(2.6, 3.0, q));
    return mix(a, cMid, step01(3.6, 4.0, q));
}
half4 main(float2 px) {
    float2 fit = float2(1920.0, 1080.0) / size;
    float2 p = px * fit;
    float clear = 1.0;
    for (int i = 0; i < 14; i++) {
        if (zoneOn[i] > 0.0) {
            float2 c = (zone[i].xy + zone[i].zw) * 0.5;
            float2 h = (zone[i].zw - zone[i].xy) * 0.5;
            float r = min(h.x, h.y);
            float2 q = abs(px - c) - h + r;
            float o = max(length(max(q, float2(0.0))) - r, 0.0) / uFade;
            clear *= 1.0 - zoneOn[i] * exp(-o * o);
        }
    }
    float calm = 1.0 - clear;
    float lit = mix(1.0, uKeep, calm);
    float lines = lit * mix(1.0, uLine, calm);

    // The point in the wave's own axes: along it (a) and across it towards the leading side (b)
    float an = radians(uPlace.z);
    float2 dir = float2(cos(an), sin(an));
    float2 nor = float2(dir.y, -dir.x);
    float2 from0 = p - uPlace.xy;
    float a = dot(from0, dir);
    float b = dot(from0, nor);
    // The curve, its slope and its bend
    float x1 = a / uBend.y + uPhase.x - time * uPhase.z;
    float x2 = a / uBend.w + uPhase.y - time * uPhase.z * 1.37;
    float g = uBend.x * sin(x1) + uBend.z * sin(x2) + uPlace.w * (0.66 * sin(time * 0.041) + 0.34 * sin(time * 0.025 + 1.3));
    float g1 = uBend.x / uBend.y * cos(x1) + uBend.z / uBend.w * cos(x2);
    float g2 = -uBend.x / (uBend.y * uBend.y) * sin(x1) - uBend.z / (uBend.w * uBend.w) * sin(x2);
    float u = b - g;
    float2 gr = (nor - dir * g1) * fit;
    float toPx = 1.0 / max(length(gr), 0.2);
    float bend = clamp(abs(g2) / pow(1.0 + g1 * g1, 1.5) * 430.0, 0.0, 1.0);

    float turn = time * uRibbon.z;
    float fr = fract(turn);
    float first = floor(turn);
    float3 rib = float3(0.0);
    float cov = 0.0;
    float white = 0.0;
    float halo = 0.0;
    for (int i = 0; i < 12; i++) {
        float fi = float(i);
        if (fi <= uRibbon.y + uRibbon.w) {
            // m counts ribbons: 0 is the wave's front, negative behind it, positive ahead of it (a line only); k keeps its colour as it slides
            float m = uRibbon.w - fi + fr;
            float k = first + fi;
            float s = edgeAt(m, uRibbon.x);
            float prev = edgeAt(m - 1.0, uRibbon.x);
            float d = (u - s) * toPx;
            float db = (u - prev) * toPx;
            float ageF = step01(1.0, -0.2, m);
            float ageB = step01(-uRibbon.y, -uRibbon.y + 2.6, m);
            float start = uEnds.x + uEnds.z * m;
            float end = uEnds.y + uEnds.z * m;
            float wake = step01(start, start + uEnds.w, a) * step01(end, end - uEnds.w, a);
            float x = clamp((u - prev) / max(s - prev, 1.0), 0.0, 1.0);
            float body = step01(0.75, -0.75, d) * step01(-0.75, 0.75, db);
            float shade = mix(0.4, 1.0, pow(x, 1.3)) * (0.8 + 0.2 * step01(0.86, 1.0, x));
            float breath = 0.82 + 0.18 * sin(a / 430.0 + time * 0.05 + k * 1.9);
            float shown = body * wake * ageF * ageB;
            rib += tint(k) * (shown * shade * breath);
            cov += shown;
            // The lit edge comes and goes along the curve and with time, thick in the bends
            float glint = 0.5 + 0.5 * sin(a / (300.0 + 40.0 * sin(k)) - time * 0.11 + k * 2.3);
            float slow = sin(time * 0.037 + k * 1.31);
            float on = step01(0.1, 0.75, glint) * (0.62 + 0.38 * slow * slow);
            float lw = step01(start - 220.0, start + 160.0, a) * step01(end + 120.0, end - uEnds.w, a) * ageB * step01(uRibbon.w + 0.3, uRibbon.w - 0.7, m);
            float far = step01(-4.4, -1.6, m);
            on *= mix(0.25, 1.0, far);
            lw *= mix(0.35, 1.0, far);
            float thick = mix(0.55, 2.7, bend * on) * mix(0.8, 1.0, ageF);
            float lineA = lw * (0.2 + 0.8 * on);
            white += step01(thick * 0.5 + 0.7, max(thick * 0.5 - 0.5, 0.0), abs(d)) * lineA;
            float side = d < 0.0 ? mix(16.0, 26.0, bend) : mix(7.0, 13.0, bend);
            halo += exp(-abs(d) / side) * lineA * on * mix(0.12, 0.62, bend);
        }
    }
    float3 col = cBase;
    if (light < 0.5) {
        col = col * (1.0 - cov * 0.85) + rib * uPhase.w * lit;
        col += (cEdge * white * min(1.0, uEdge * 1.1) + mix(cLime, cEdge, 0.55) * halo * uEdge * 0.7) * lines;
    } else {
        float mean = dot(rib, float3(0.333));
        float amt = clamp(mean / 0.8, 0.0, 1.0);
        float3 ink = cov > 0.001 ? rib / max(mean, 0.001) * dot(mix(cMid, cLeaf, 0.5), float3(0.333)) : cBase;
        col = mix(col, clamp(ink, 0.0, 1.0), clamp(amt * 1.6, 0.0, 1.0) * mix(1.0, 0.55, calm));
        col = mix(col, cEdge, clamp(white * uEdge, 0.0, 1.0));
        col -= float3(0.16, 0.07, 0.16) * halo * 0.5 * min(uEdge, 1.0) * (1.0 - white) * lines;
    }
    float dither = fract(sin(dot(px, float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    return half4(half3(clamp(col + dither / 255.0, 0.0, 1.0)), 1.0);
}"""
}

/**
 * The zones in which the wave is calm, so that texts straight on it read: one box per group of texts, in stage px. On a change of the
 * layout the old zones fade out and the new ones in; the ribbons keep their shape and colour, so no plate shows behind a text.
 */
internal class WaveCalm {
    private class Zone(val box: Rect, var on: Float, var kept: Boolean)

    private var zones = emptyList<Zone>()

    /** For the program: the zones' edges (left, top, right, bottom) and how much each one counts. */
    val boxes = FloatArray(4 * XboxWave.ZONES)
    val shares = FloatArray(XboxWave.ZONES)

    /** Whether zones still come or go. */
    val settled: Boolean get() = zones.all { it.kept && it.on >= 1f }

    /** The zones are [boxes] from now on; [atOnce]: a still picture, which cannot fade. */
    fun show(boxes: List<Rect>, atOnce: Boolean) {
        val next = zones.filterTo(ArrayList()) { it.on > 0f }
        next.forEach { it.kept = false }
        for (box in boxes) next.firstOrNull { it.box.near(box) }?.let { it.kept = true } ?: next.add(Zone(box, 0f, true))
        if (atOnce) {
            next.removeAll { !it.kept }
            next.forEach { it.on = 1f }
        }
        zones = next.takeLast(XboxWave.ZONES)
        write()
    }

    /** [seconds] later. */
    fun advance(seconds: Float) {
        if (settled) return
        val step = seconds / SWAP_SECONDS
        zones.forEach { it.on += ((if (it.kept) 1f else 0f) - it.on).coerceIn(-step, step) }
        zones = zones.filter { it.kept || it.on > 0f }
        write()
    }

    private fun write() {
        shares.fill(0f)
        zones.forEachIndexed { i, zone ->
            boxes[4 * i] = zone.box.left
            boxes[4 * i + 1] = zone.box.top
            boxes[4 * i + 2] = zone.box.right
            boxes[4 * i + 3] = zone.box.bottom
            shares[i] = zone.on * zone.on * (3f - 2f * zone.on)
        }
    }

    private fun Rect.near(other: Rect) = abs(left - other.left) < 2f && abs(top - other.top) < 2f && abs(right - other.right) < 2f && abs(bottom - other.bottom) < 2f

    private companion object {
        /** How long a zone takes to come or go. */
        const val SWAP_SECONDS = .5f
    }
}

/**
 * One picture of [XboxWave.PROGRAM] worked out on the CPU, for a device that cannot run it (before Android 13): the same formulas line for
 * line, so a change there is a change here ([render] is compared with the program in `XboxWaveSceneTest`).
 */
internal class XboxWavePicture(
    private val width: Float, private val height: Float, clock: Float, private val dark: Boolean, private val calm: WaveCalm,
) {
    private val time = clock + XboxWave.START
    private val place = XboxWave.SHAPE.getValue("uPlace")
    private val bends = XboxWave.SHAPE.getValue("uBend")
    private val phase = XboxWave.SHAPE.getValue("uPhase")
    private val ribbon = XboxWave.SHAPE.getValue("uRibbon")
    private val ends = XboxWave.SHAPE.getValue("uEnds")
    private val edge = XboxWave.SHAPE.getValue("uEdge")[0]
    private val fade = XboxWave.SHAPE.getValue("uFade")[0]
    private val keep = XboxWave.SHAPE.getValue("uKeep")[0]
    private val line = XboxWave.SHAPE.getValue("uLine")[0]
    private val colours = XboxWave.colours(dark)
    private val base = colours.getValue("cBase")
    private val mid = colours.getValue("cMid")
    private val leaf = colours.getValue("cLeaf")
    private val lime = colours.getValue("cLime")
    private val deep = colours.getValue("cDeep")

    private val fitX = 1920f / width
    private val fitY = 1080f / height
    private val dirX = cos(place[2] * PI.toFloat() / 180f)
    private val dirY = sin(place[2] * PI.toFloat() / 180f)
    private val lift = place[3] * (.66f * sin(time * .041f) + .34f * sin(time * .025f + 1.3f))
    private val ribbons = Array((ribbon[1] + ribbon[3]).toInt() + 1) { Ribbon(it) }

    /** What one ribbon has the same everywhere. */
    private inner class Ribbon(i: Int) {
        val m = ribbon[3] - i + (time * ribbon[2]).let { it - floor(it) }
        val k = floor(time * ribbon[2]) + i
        val s = edgeAt(m)
        val prev = edgeAt(m - 1f)
        val ageF = step01(1f, -.2f, m)
        val ageB = step01(-ribbon[1], -ribbon[1] + 2.6f, m)
        val start = ends[0] + ends[2] * m
        val end = ends[1] + ends[2] * m
        val glint = 300f + 40f * sin(k)
        val far = step01(-4.4f, -1.6f, m)
        val on = sin(time * .037f + k * 1.31f).let { .62f + .38f * it * it } * mix(.25f, 1f, far)
        val lineShare = ageB * step01(ribbon[3] + .3f, ribbon[3] - .7f, m) * mix(.35f, 1f, far)
        val tint = FloatArray(3) { c ->
            val q = (k * .3819f + .21f).let { it - floor(it) } * 4f
            var a = mix(mid[c], lime[c], step01(.6f, 1f, q))
            a = mix(a, deep[c], step01(1.6f, 2f, q))
            a = mix(a, leaf[c], step01(2.6f, 3f, q))
            mix(a, mid[c], step01(3.6f, 4f, q))
        }
    }

    private fun edgeAt(m: Float) = ribbon[0] * (m + .13f * sin(1.7f * m))

    /** The picture in [columns] × [rows] pixels (ARGB), worked out on every thread the calling dispatcher has. */
    suspend fun render(columns: Int, rows: Int): IntArray {
        val pixels = IntArray(columns * rows)
        val scale = width / columns
        val parts = Runtime.getRuntime().availableProcessors()
        coroutineScope {
            for (part in 0 until parts) launch {
                for (y in part until rows step parts) {
                    ensureActive()
                    for (x in 0 until columns) pixels[y * columns + x] = pixel((x + .5f) * scale, (y + .5f) * scale)
                }
            }
        }
        return pixels
    }

    private fun calmAt(px: Float, py: Float): Float {
        var clear = 1f
        for (i in 0 until XboxWave.ZONES) {
            val share = calm.shares[i]
            if (share <= 0f) continue
            val left = calm.boxes[4 * i]
            val top = calm.boxes[4 * i + 1]
            val halfW = (calm.boxes[4 * i + 2] - left) * .5f
            val halfH = (calm.boxes[4 * i + 3] - top) * .5f
            val r = min(halfW, halfH)
            val qx = max(abs(px - left - halfW) - halfW + r, 0f)
            val qy = max(abs(py - top - halfH) - halfH + r, 0f)
            val o = max(sqrt(qx * qx + qy * qy) - r, 0f) / fade
            clear *= 1f - share * exp(-o * o)
        }
        return 1f - clear
    }

    private fun pixel(px: Float, py: Float): Int {
        val calmed = calmAt(px, py)
        val lit = mix(1f, keep, calmed)
        val lines = lit * mix(1f, line, calmed)
        val x0 = px * fitX - place[0]
        val y0 = py * fitY - place[1]
        val a = x0 * dirX + y0 * dirY
        val b = x0 * dirY - y0 * dirX
        val x1 = a / bends[1] + phase[0] - time * phase[2]
        val x2 = a / bends[3] + phase[1] - time * phase[2] * 1.37f
        val g1 = bends[0] / bends[1] * cos(x1) + bends[2] / bends[3] * cos(x2)
        val g2 = -bends[0] / (bends[1] * bends[1]) * sin(x1) - bends[2] / (bends[3] * bends[3]) * sin(x2)
        val u = b - (bends[0] * sin(x1) + bends[2] * sin(x2) + lift)
        val grX = (dirY - dirX * g1) * fitX
        val grY = (-dirX - dirY * g1) * fitY
        val toPx = 1f / max(sqrt(grX * grX + grY * grY), .2f)
        val bend = (abs(g2) / (1f + g1 * g1).pow(1.5f) * 430f).coerceIn(0f, 1f)
        var red = 0f
        var green = 0f
        var blue = 0f
        var cov = 0f
        var white = 0f
        var halo = 0f
        for (r in ribbons) {
            val d = (u - r.s) * toPx
            val db = (u - r.prev) * toPx
            val body = step01(.75f, -.75f, d) * step01(-.75f, .75f, db)
            if (body > 0f) {
                val shown = body * step01(r.start, r.start + ends[3], a) * step01(r.end, r.end - ends[3], a) * r.ageF * r.ageB
                val x = ((u - r.prev) / max(r.s - r.prev, 1f)).coerceIn(0f, 1f)
                val shade = mix(.4f, 1f, x.pow(1.3f)) * (.8f + .2f * step01(.86f, 1f, x))
                val al = shown * shade * (.82f + .18f * sin(a / 430f + time * .05f + r.k * 1.9f))
                red += r.tint[0] * al
                green += r.tint[1] * al
                blue += r.tint[2] * al
                cov += shown
            }
            // Further away than this the edge's glow is under a thousandth
            if (abs(d) > 180f) continue
            val lw = step01(r.start - 220f, r.start + 160f, a) * step01(r.end + 120f, r.end - ends[3], a) * r.lineShare
            if (lw <= 0f) continue
            val on = step01(.1f, .75f, .5f + .5f * sin(a / r.glint - time * .11f + r.k * 2.3f)) * r.on
            val thick = mix(.55f, 2.7f, bend * on) * mix(.8f, 1f, r.ageF)
            val lineA = lw * (.2f + .8f * on)
            white += step01(thick * .5f + .7f, max(thick * .5f - .5f, 0f), abs(d)) * lineA
            val side = if (d < 0f) mix(16f, 26f, bend) else mix(7f, 13f, bend)
            halo += exp(-abs(d) / side) * lineA * on * mix(.12f, .62f, bend)
        }
        val dither = (sin(px * 12.9898f + py * 78.233f) * 43758.547f).let { it - floor(it) } - .5f
        if (dark) {
            val under = 1f - cov * .85f
            val glow = halo * edge * .7f
            val ink = white * min(1f, edge * 1.1f)
            return argb(
                base[0] * under + red * phase[3] * lit + (ink + mix(lime[0], 1f, .55f) * glow) * lines,
                base[1] * under + green * phase[3] * lit + (ink + mix(lime[1], 1f, .55f) * glow) * lines,
                base[2] * under + blue * phase[3] * lit + (ink + mix(lime[2], 1f, .55f) * glow) * lines, dither,
            )
        }
        val mean = (red + green + blue) * .333f
        val share = ((mean / .8f).coerceIn(0f, 1f) * 1.6f).coerceIn(0f, 1f) * mix(1f, .55f, calmed)
        val body = (mix(mid[0], leaf[0], .5f) + mix(mid[1], leaf[1], .5f) + mix(mid[2], leaf[2], .5f)) * .333f
        val shadow = halo * .5f * min(edge, 1f) * (1f - white) * lines
        fun channel(c: Int, own: Float, drop: Float): Float {
            val ink = if (cov > .001f) (own / max(mean, .001f) * body).coerceIn(0f, 1f) else base[c]
            return mix(mix(base[c], ink, share), 1f, (white * edge).coerceIn(0f, 1f)) - drop * shadow
        }
        return argb(channel(0, red, .16f), channel(1, green, .07f), channel(2, blue, .16f), dither)
    }

    private fun argb(r: Float, g: Float, b: Float, dither: Float): Int {
        fun byte(v: Float) = (v * 255f + dither + .5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
    }

    private companion object {
        fun mix(from: Float, to: Float, share: Float) = from + (to - from) * share

        fun step01(from: Float, to: Float, value: Float): Float {
            val v = ((value - from) / (to - from)).coerceIn(0f, 1f)
            return v * v * (3f - 2f * v)
        }
    }
}
