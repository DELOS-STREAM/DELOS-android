package com.limelight.shell.screens

import com.limelight.shell.ui.CircleRowLayout
import com.limelight.shell.ui.StageMetrics
import com.limelight.shell.ui.StagePlanner
import com.limelight.shell.ui.StageShape
import com.limelight.shell.ui.compactScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The start screen's L10 chain (owner, 2026-12-15, prototype `build/audit-protos/start`, variant B): today's column where it fits, else
 * the labels beside 176 px circles, then 144 px ones with floor gaps, then the notice beside the pill, and a scrolling column only as
 * the last resort. Both sides' parts are combined, so one layout serves the PC and the PlayStation side (#179). The parts are modelled
 * from the bundled Figtree's advance widths (fontTools, em per word; a space is .247 em, SemiBold .242) and the line heights the screen
 * draws with: Figtree 1.2 em, the notice and the note 1.4 em, Unbounded 1.24 em.
 */
class StartFitTest {
    /** Every text of both sides per language: words in em, one array per paragraph. */
    private val words: Map<String, Map<String, List<FloatArray>>> = mapOf(
        "en" to mapOf(
                "pcSub" to listOf(floatArrayOf(3.451f, 1.482f, 1.3f, 0.958f, 1.847f, 1.346f)),
                "psSub" to listOf(floatArrayOf(3.451f, 1.482f, 5.085f, 0.958f, 1.847f, 1.346f)),
                "online" to listOf(floatArrayOf(2.89f, 0.254f, 3.269f)),
                "asleep" to listOf(floatArrayOf(3.046f, 0.254f, 2.791f, 1.149f)),
                "pairNew" to listOf(floatArrayOf(1.731f, 0.524f, 1.93f, 1.317f)),
                "pairMeta" to listOf(floatArrayOf(4.474f, 2.868f, 0.918f, 4.09f)),
                "pcPill" to listOf(floatArrayOf(1.317f, 3.678f)),
                "pcNotice" to listOf(floatArrayOf(3.19f, 0.698f, 0.51f, 2.025f, 5.721f, 1.692f, 1.287f, 4.466f, 2.96f, 2.138f, 2.002f, 1.526f, 1.974f, 1.138f, 4.747f), floatArrayOf(2.663f, 1.664f, 1.287f, 3.224f, 1.952f, 3.488f)),
                "psPair" to listOf(floatArrayOf(1.884f, 3.523f)),
                "psPairMeta" to listOf(floatArrayOf(1.768f, 0.254f, 3.527f, 1.835f)),
                "psMeta" to listOf(floatArrayOf(2.791f, 0.254f, 1.768f)),
                "psPill" to listOf(floatArrayOf(5.224f, 3.678f)),
                "psNotice" to listOf(floatArrayOf(4.318f, 5.075f, 1.9f, 1.732f, 3.952f, 1.952f, 0.918f, 4.206f, 1.112f, 2.278f, 4.818f, 6.631f, 5.745f, 0.698f, 0.51f, 4.563f, 4.542f, 0.918f, 4.542f, 0.949f, 2.278f, 4.818f, 6.423f, 1.578f)),
                "status" to listOf(floatArrayOf(3.573f, 1.847f, 1.318f, 0.254f, 4.071f, 1.832f, 0.61f, 1.138f, 0.79f, 5.085f, 3.611f))),
            "cs" to mapOf(
                "pcSub" to listOf(floatArrayOf(2.689f, 1.526f, 1.068f, 3.145f, 2.656f, 1.991f)),
                "psSub" to listOf(floatArrayOf(2.689f, 5.311f, 1.068f, 3.145f, 2.656f, 1.991f)),
                "online" to listOf(floatArrayOf(2.89f, 0.254f, 3.621f)),
                "asleep" to listOf(floatArrayOf(1.437f, 0.254f, 3.471f, 1.012f)),
                "pairNew" to listOf(floatArrayOf(4.13f, 2.24f, 1.317f)),
                "pairMeta" to listOf(floatArrayOf(4.474f, 2.868f, 2.27f, 4.09f)),
                "pcPill" to listOf(floatArrayOf(4.588f, 1.317f)),
                "pcNotice" to listOf(floatArrayOf(3.19f, 0.815f, 4.385f, 0.51f, 3.975f, 3.635f, 1.509f, 5.488f, 1.442f, 0.491f, 2.583f, 1.526f, 4.658f, 1.068f, 5.305f), floatArrayOf(2.157f, 1.037f, 2.691f, 0.466f, 3.321f, 3.488f)),
                "psPair" to listOf(floatArrayOf(2.716f, 3.211f)),
                "psPairMeta" to listOf(floatArrayOf(1.768f, 0.254f, 3.527f, 1.835f)),
                "psMeta" to listOf(floatArrayOf(4.799f, 0.254f, 1.768f)),
                "psPill" to listOf(floatArrayOf(4.588f, 5.224f)),
                "psNotice" to listOf(floatArrayOf(4.793f, 4.432f, 3.843f, 2.11f, 3.52f, 1.012f, 5.158f, 2.278f, 4.818f, 6.423f, 1.3f, 0.501f, 1.894f, 4.636f, 5.728f, 0.815f, 5.562f, 4.152f, 3.404f, 2.27f, 4.152f, 3.404f, 5.158f, 2.278f, 4.818f, 6.423f, 1.578f)),
                "status" to listOf(floatArrayOf(1.599f, 1.941f, 3.534f, 3.64f, 0.254f, 4.2f, 3.62f, 0.501f, 0.52f, 4.494f, 5.085f))),
            "de" to mapOf(
                "pcSub" to listOf(floatArrayOf(2.793f, 1.69f, 1.526f, 1.437f, 1.983f, 1.144f, 3.159f, 2.508f)),
                "psSub" to listOf(floatArrayOf(2.793f, 1.364f, 5.311f, 1.437f, 1.47f, 1.144f, 3.159f, 2.508f)),
                "online" to listOf(floatArrayOf(2.89f, 0.254f, 4.08f)),
                "asleep" to listOf(floatArrayOf(1.122f, 5.835f, 0.254f, 1.94f, 3.867f)),
                "pairNew" to listOf(floatArrayOf(3.004f, 1.317f, 3.643f)),
                "pairMeta" to listOf(floatArrayOf(4.474f, 2.868f, 2.05f, 4.09f)),
                "pcPill" to listOf(floatArrayOf(7.853f)),
                "pcNotice" to listOf(floatArrayOf(3.19f, 1.076f, 1.882f, 2.031f, 8.341f, 1.9f, 4.341f, 1.658f, 3.307f, 1.658f, 3.319f, 1.526f, 4.602f, 1.437f, 4.747f), floatArrayOf(3.013f, 2.028f, 1.144f, 1.461f, 3.19f, 3.197f)),
                "psPair" to listOf(floatArrayOf(3.623f, 5.083f)),
                "psPairMeta" to listOf(floatArrayOf(1.768f, 0.254f, 3.527f, 1.835f)),
                "psMeta" to listOf(floatArrayOf(4.697f, 0.254f, 1.768f)),
                "psPill" to listOf(floatArrayOf(11.76f)),
                "psNotice" to listOf(floatArrayOf(4.634f, 7.739f, 2.483f, 1.461f, 2.278f, 4.818f, 6.423f, 4.796f, 1.702f, 2.267f, 1.658f, 2.278f, 4.818f, 6.423f, 5.235f, 5.728f, 1.076f, 1.882f, 5.932f, 2.725f, 2.05f, 2.725f, 1.658f, 2.278f, 4.818f, 6.423f, 1.578f)),
                "status" to listOf(floatArrayOf(3.307f, 2.028f, 1.562f, 3.573f, 1.534f, 0.254f, 4.071f, 5.113f, 0.79f, 1.69f, 11.521f))),
            "fr" to mapOf(
                "pcSub" to listOf(floatArrayOf(3.255f, 0.766f, 1.3f, 1.362f, 2.668f, 2.499f)),
                "psSub" to listOf(floatArrayOf(3.255f, 0.73f, 5.085f, 1.362f, 3.398f, 2.499f)),
                "online" to listOf(floatArrayOf(1.15f, 2.143f, 0.254f, 1.427f, 2.948f)),
                "asleep" to listOf(floatArrayOf(1.15f, 2.284f, 0.254f, 1.012f, 3.169f)),
                "pairNew" to listOf(floatArrayOf(3.921f, 1.128f, 3.89f, 1.317f)),
                "pairMeta" to listOf(floatArrayOf(4.474f, 2.868f, 1.138f, 4.09f)),
                "pcPill" to listOf(floatArrayOf(4.158f, 1.156f, 1.317f)),
                "pcNotice" to listOf(floatArrayOf(3.19f, 1.39f, 1.662f, 1.692f, 1.922f, 0.924f, 2.275f, 3.029f, 2.067f, 3.973f, 1.598f, 1.848f, 2.979f, 1.516f, 1.526f, 2.655f, 1.362f, 4.747f), floatArrayOf(2.503f, 1.132f, 2.291f, 2.117f, 3.19f, 0.298f)),
                "psPair" to listOf(floatArrayOf(3.434f, 1.679f, 3.523f)),
                "psPairMeta" to listOf(floatArrayOf(1.768f, 0.254f, 3.527f, 1.835f)),
                "psMeta" to listOf(floatArrayOf(4.055f, 0.254f, 1.768f)),
                "psPill" to listOf(floatArrayOf(5.194f, 5.224f)),
                "psNotice" to listOf(floatArrayOf(5.11f, 7.011f, 1.696f, 4.063f, 1.578f, 2.129f, 0.79f, 3.025f, 0.509f, 2.278f, 4.818f, 6.423f, 0.79f, 4.781f, 1.439f, 1.74f, 0.551f, 5.085f, 0.551f, 1.39f, 1.662f, 3.381f, 3.863f, 1.138f, 1.662f, 3.381f, 5.756f, 1.132f, 2.278f, 4.818f, 6.423f, 1.578f)),
                "status" to listOf(floatArrayOf(1.619f, 1.439f, 3.534f, 4.327f, 0.254f, 4.465f, 0.509f, 3.065f, 2.12f, 5.063f, 5.085f)))
    )

    /** The PC and console names the sides show (SemiBold em): GAMING-PC, STUDIO, PS5-842. */
    private val names = listOf(5.838f, 3.646f, 4.006f)

    /** The lines [paragraphs] take at [size] px in [width] px, broken between words; a word wider than the line takes one of its own. */
    private fun lines(paragraphs: List<FloatArray>, size: Float, width: Float, semi: Boolean = false): Int {
        val space = if (semi) .242f else .247f
        var count = 0
        for (words in paragraphs) {
            count++
            var line = -1f
            for (word in words) {
                val next = if (line < 0f) word else line + space + word
                if (line >= 0f && next * size > width) { count++; line = word } else line = next
            }
        }
        return count
    }

    private fun stage(widthPx: Float, heightPx: Float, dpi: Float, textScale: Float): StageMetrics {
        val plan = StagePlanner.plan(widthPx / (dpi / 160f), heightPx / (dpi / 160f))
        return StageMetrics(plan.dpPerPx, textScale, plan.stageWidth, plan.stageHeight, plan.shape)
    }

    /** The audit's shapes (StagePlanner): 16:9, 3:2 (1634 × 1089), 16:10, 20:9, 4:3 at 369 dpi, 1:1 and Thor's lower screen (compact). */
    private val shapes = listOf(
        "16:9" to floatArrayOf(1920f, 1080f, 320f), "3:2" to floatArrayOf(2160f, 1440f, 492f), "16:10" to floatArrayOf(1920f, 1200f, 320f),
        "20:9" to floatArrayOf(2400f, 1080f, 360f), "4:3" to floatArrayOf(1440f, 1080f, 369f), "1:1" to floatArrayOf(720f, 720f, 255f),
        "thor" to floatArrayOf(1240f, 1080f, 420f),
    )
    private val sizes = listOf(1f, 1.2f, 1.3f)

    /** Both sides' parts on [stage] in [lang], as StartColumn measures them (the taller side's each). */
    private fun parts(lang: String, stage: StageMetrics): Pair<StartFit.Parts, StartFit.Stage> {
        val w = words.getValue(lang)
        val s = stage.textScale
        val compact = stage.shape == StageShape.COMPACT
        val width = stage.stageWidth - 144f - (if (compact) 96f else 0f)
        val subWidth = if (compact) minOf(1000f, stage.stageWidth - 144f) else 1000f
        val heading = (if (compact) 42f else 44f) * 1.24f * s + (if (compact) 10f else 14f) +
            maxOf(lines(w.getValue("pcSub"), 26f * s, subWidth), lines(w.getValue("psSub"), 26f * s, subWidth)) * 26f * 1.4f * s
        val status = lines(w.getValue("status"), 20f * s, stage.stageWidth - 144f - 26f) * 20f * 1.4f * s
        // label, meta, whether the meta has the online dot (12 px and 8 apart)
        val items = listOf(
            Triple(listOf(floatArrayOf(names[0])), w.getValue("online"), true), Triple(listOf(floatArrayOf(names[1])), w.getValue("asleep"), false),
            Triple(w.getValue("pairNew"), w.getValue("pairMeta"), false), Triple(listOf(floatArrayOf(names[2])), w.getValue("psMeta"), false),
            Triple(w.getValue("psPair"), w.getValue("psPairMeta"), false),
        )
        val label = 26f * 1.2f * s
        val meta = 20f * 1.2f * s
        val below = items.maxOf { (l, m, dot) ->
            if (compact) label + 8f + 2f * meta
            else minOf(2, lines(l, 26f * s, 220f, semi = true)) * label + 8f + 2f * meta
        }
        val beside = items.maxOf { (l, m, dot) ->
            minOf(2, lines(l, 26f * s, 300f, semi = true)) * label + 8f + minOf(2, lines(m, 20f * s, 300f - if (dot) 20f else 0f)) * meta
        }
        val noticeLine = 18f * 1.4f * s
        val notice = maxOf(lines(w.getValue("pcNotice"), 18f * s, minOf(1200f, width)), lines(w.getValue("psNotice"), 18f * s, minOf(1200f, width))) * noticeLine
        val pill = maxOf(w.getValue("pcPill")[0].sum() + .242f * (w.getValue("pcPill")[0].size - 1), w.getValue("psPill")[0].sum() + .242f * (w.getValue("psPill")[0].size - 1))
        val noticeWidth = StartFit.noticeWidth(width, 80f + 32f * s + 14f + pill * 26f * s)
        val noticeBeside = maxOf(lines(w.getValue("pcNotice"), 18f * s, noticeWidth), lines(w.getValue("psNotice"), 18f * s, noticeWidth)) * noticeLine
        val area = SettingsLayout.area(stage).height
        val inset = if (compact) StartBlock.compactInset(stage) else 0f
        return StartFit.Parts(heading, status, below, beside, notice, noticeBeside) to StartFit.Stage(compact, stage.compactScale, area, inset)
    }

    private fun choose(lang: String, shape: String, s: Float): StartFit.Fit {
        val (wd, ht, dpi) = shapes.toMap().getValue(shape).let { Triple(it[0], it[1], it[2]) }
        val (p, st) = parts(lang, stage(wd, ht, dpi, s))
        return StartFit.choose(p, st)
    }

    @Test
    fun englishAndCzechSixteenByNineAtFullSizeKeepTodaysColumn() {
        // 16:9 at 100 % stays the screen it is (the user's rule 7)
        for (lang in listOf("en", "cs")) assertEquals(lang, StartFit.Layout.TODAY, choose(lang, "16:9", 1f).layout)
    }

    @Test
    fun theOwnersSizesOnFullSizeStagesPutTheLabelsBesideTheCircles() {
        // Fable's audit P1 #1: 16:9 and 3:2 at 120 / 130 % overflowed by 56–99 px; one step (B1) fits them in every language
        for (shape in listOf("16:9", "3:2", "20:9")) for (s in listOf(1.2f, 1.3f)) for (lang in words.keys) {
            val fit = choose(lang, shape, s)
            assertEquals("$lang $shape $s", StartFit.Layout.BESIDE, fit.layout)
            assertEquals("$lang $shape $s", StartFit.MID_CIRCLE, fit.side, .001f)
        }
    }

    @Test
    fun aChosenLayoutFitsItsRegion() {
        // Every layout but the last resort stands inside the content area (compact: under the switch), so nothing reaches the bars
        for ((shape, _) in shapes) for (s in sizes) for (lang in words.keys) {
            val (wd, ht, dpi) = shapes.toMap().getValue(shape).let { Triple(it[0], it[1], it[2]) }
            val (p, st) = parts(lang, stage(wd, ht, dpi, s))
            val fit = StartFit.choose(p, st)
            when (fit.layout) {
                StartFit.Layout.TODAY -> assertTrue("$lang $shape $s", StartFit.todayFits(p, st))
                StartFit.Layout.SCROLL -> {}
                else -> assertTrue("$lang $shape $s: ${fit.height} of ${StartFit.region(st)}", fit.height <= StartFit.region(st) + .5f)
            }
        }
    }

    @Test
    fun onlyACompactStageAtALargerSizeScrolls() {
        // The owner accepted the scroll as the last resort on Thor's lower screen at 120–130 % and on 1:1 at 130 %
        for ((shape, _) in shapes) for (s in sizes) for (lang in words.keys) {
            val fit = choose(lang, shape, s)
            if (fit.layout == StartFit.Layout.SCROLL) assertTrue("$lang $shape $s", shape in listOf("thor", "1:1") && s >= 1.2f)
        }
        for (lang in words.keys) for (shape in listOf("4:3", "1:1", "thor")) assertTrue("$lang $shape", choose(lang, shape, 1f).layout != StartFit.Layout.SCROLL)
    }

    /** The width of a label and its status line beside their circle (one line each, the column at most [CircleRowLayout.BESIDE_TEXT]). */
    private fun besideText(label: List<FloatArray>, meta: List<FloatArray>, dot: Boolean, s: Float): Float {
        fun width(words: FloatArray, size: Float, space: Float) = (words.sum() + space * (words.size - 1)) * size
        val l = label.maxOf { width(it, 26f * s, .242f) }
        val m = meta.maxOf { width(it, 20f * s, .247f) } + if (dot) 20f else 0f
        return minOf(CircleRowLayout.BESIDE_TEXT, maxOf(l, m))
    }

    @Test
    fun theBesideRowStaysInsideTheContentsSides() {
        // Odin, 2026-12-15: four PCs beside their labels on 16:9 at 120 % ran from x ≈ 15 past the right edge, the first ring touching the
        // screen's edge. The row keeps the content's sides (72 px): centred inside them while it fits, else it scrolls from them with its
        // cut ends fading at the stage's edges, the focused circle and its ring always clear of the fade and inside the content
        val pcs = listOf(names[0] to "online", names[1] to "asleep", 3.773f to "online", 6.798f to "asleep") // + LAPTOP, LIVING-ROOM
        for (shape in listOf("16:9", "3:2", "20:9")) for (s in listOf(1.2f, 1.3f)) for (count in listOf(2, 4)) for (lang in words.keys) {
            val case = "$lang $shape $s $count PCs"
            val (wd, ht, dpi) = shapes.toMap().getValue(shape).let { Triple(it[0], it[1], it[2]) }
            val st = stage(wd, ht, dpi, s)
            val fit = choose(lang, shape, s)
            assertTrue(case, fit.beside)
            val w = words.getValue(lang)
            val texts = pcs.take(count).map { (name, meta) -> besideText(listOf(floatArrayOf(name)), w.getValue(meta), meta == "online", s) } +
                besideText(w.getValue("pairNew"), w.getValue("pairMeta"), false, s)
            val sizes = texts.map { fit.side + CircleRowLayout.labelGap(fit.side) + it }
            val gap = CircleRowLayout.GAP.gap
            val pad = CircleRowLayout.besidePad(st.safe.left, st.safe.right)
            val width = st.stageWidth
            val left = 72f + st.safe.left
            val right = width - 72f - st.safe.right
            val reach = CircleRowLayout.LOOK.reach(fit.side)
            val content = sizes.sum() + gap * (sizes.size - 1)
            // ScrollRow: centred while the row and its pads fit the stage
            if (content + 2f * pad <= width) {
                assertTrue("$case: ${(width - content) / 2f}", (width - content) / 2f >= left - .5f)
                continue
            }
            // Scrolling: the focus walks right from the first item; each step scrolls just so far that the focused item stays
            // FOCUS_MARGIN from the cut end (rememberMarginBringIntoView), never past the row's end pad
            val max = content + 2f * pad - width
            var offset = 0f
            var x = pad
            for ((i, size) in sizes.withIndex()) {
                offset = minOf(max, maxOf(offset, x + size + CircleRowLayout.FOCUS_MARGIN - width))
                val start = x - offset
                val end = start + size
                // The focused item stands inside the content's sides; its circle's ring stays clear of the fades
                assertTrue("$case item $i: $start", start >= left - .5f)
                assertTrue("$case item $i: $end", end <= right + .5f)
                assertTrue("$case item $i ring: ${start - reach}", start - reach >= (if (offset > 0f) CircleRowLayout.EDGE else 0f) - .5f)
                x += size + gap
            }
            // At the end the last item rests at the content's right side
            assertEquals(case, right, x - gap - offset, .5f)
        }
    }

    @Test
    fun theStepsShrinkTheCircleAndTheGapsInOrder() {
        // Each step is lower than the one before, so the chain only moves on when it must
        val (p, st) = parts("cs", stage(1240f, 1080f, 420f, 1.2f))
        val heights = listOf(StartFit.Layout.BESIDE, StartFit.Layout.BESIDE_SMALL).map { StartFit.fit(it, p, st).height }
        assertTrue(heights.toString(), heights[1] < heights[0])
        assertEquals(StartFit.SMALL_CIRCLE * st.compactScale, StartFit.fit(StartFit.Layout.BESIDE_NOTICE, p, st).side, .001f)
    }
}
