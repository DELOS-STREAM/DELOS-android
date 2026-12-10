package com.limelight.shell

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsMetricTest {
    @Test fun eightSectionsAndPinsExposeEveryReadingExactlyOnce() {
        val pages = statsPages(1000, 12) { it.slots * 10 }
        assertEquals(8, pages.size)
        val visible = StatsMetric.pins + pages.flatMap { it.second }
        assertEquals(33, visible.size)
        assertEquals(StatsMetric.entries.toSet(), visible.toSet())
    }

    @Test fun narrowerViewportSplitsPagesWithoutReorderingOrLosingReadings() {
        val pages = statsPages(148, 8) { it.slots * 10 }
        assertEquals(listOf(StatsMetric.RECEIVED, StatsMetric.DECODED), pages.first().second)
        assertEquals(StatsMetric.pages.flatten(), pages.flatMap { it.second })
        for ((section, metrics) in pages) {
            assertEquals(true, StatsMetric.pages[section].containsAll(metrics))
            assertEquals(true, metrics.sumOf { it.slots * 10 } + (metrics.size - 1) * 8 <= 148)
        }
    }

    @Test fun nullAndInvalidValuesAreNotMeasuredZero() {
        assertEquals("—", statsNumber(null, 1, 999, " ms", Locale.US))
        assertEquals("—", statsNumber(Double.NaN, 1, 999, " ms", Locale.US))
        assertEquals("—", statsNumber(-1, 1, 999, " ms", Locale.US))
        assertEquals("0.0 ms", statsNumber(0, 1, 999, " ms", Locale.US))
    }

    @Test fun decimalsUseTheLocaleAndOverflowStaysWithinTheRttSlot() {
        assertEquals("10,2 ms", statsNumber(10.2, 1, 999, " ms", Locale.GERMANY))
        val capped = statsNumber(1200, 1, 999, " ms", Locale.US)
        assertEquals("≥999 ms", capped)
        assertEquals(true, capped.length <= StatsMetric.RTT.slots)
    }

    @Test fun decoderNamesFitTheirSlot() {
        assertEquals("qti.av1", statsDecoderName("c2.qti.av1.decoder"))
        assertEquals("exynos.hevc", statsDecoderName("OMX.Exynos.hevc.dec".replace("Exynos", "exynos")))
    }

    @Test fun readingsUseThePrototypeFormatsAndDashesForWhatWasNotMeasured() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try { formats() } finally { Locale.setDefault(previous) }
    }

    private fun formats() {
        val s = StreamStats(1920, 1080, 120f, 120f, 119.6f, "HEVC", true, "c2.qti.hevc.decoder.low_latency", null, -1f, 3, 1, 1.4f, 0f,
            -1f, -1f, -1f, 150000f, gameFps = 60f, shownFps = 120f)
        s.measurements = StreamMeasurements(120f, 1.414f, .79f, .29f, 10.44f, -1f, 148.2f, .53f, 120f, targetKbps = 200000)
        val v = statsValues(s, "On", "Off", null)
        assertEquals("120 fps", v[StatsMetric.DRAWN.ordinal])
        assertEquals("—", v[StatsMetric.LOW.ordinal])
        assertEquals("0.53 ms", v[StatsMetric.JITTER.ordinal])
        assertEquals("1.41 ms", v[StatsMetric.DECODE.ordinal])
        // The client's 10.44 ms plus half the 3 ms round trip; the PC reports no processing time here
        assertEquals("11.9 ms", v[StatsMetric.TOTAL.ordinal])
        assertEquals("—", v[StatsMetric.HOST.ordinal])
        assertEquals("—", v[StatsMetric.LOSS.ordinal])
        assertEquals("200 Mb/s", v[StatsMetric.TARGET.ordinal])
        assertEquals("148.2 Mb/s", v[StatsMetric.RECEIVE_RATE.ordinal])
        assertEquals("60 / 120 fps", v[StatsMetric.GAME_SHOWN.ordinal])
        assertEquals("qti.hevc", v[StatsMetric.DECODER.ordinal])
        assertEquals("—", v[StatsMetric.ENCRYPTION.ordinal])
        for (metric in StatsMetric.entries) assertEquals(metric.name, true, v[metric.ordinal].length <= metric.slots)
    }

    @Test fun readingsAStreamCannotHaveAreLeftOutAndTheirEmptyPageWithThem() {
        // A PC stream without the output stage, DELOS Tide, PyroWave or a host processing report
        val pc = StreamStats(1920, 1080, 60f, 60f, 60f, "AV1", false, "c2.qti.av1.decoder", null, 0f, 3, 1, 1.4f, 0f,
            -1f, -1f, -1f, 150000f)
        val hidden = StatsMetric.entries.filterNot { statsApplicable(it, pc, encrypted = false) }.toSet()
        assertEquals(setOf(StatsMetric.HOST, StatsMetric.UPSCALE, StatsMetric.GENERATION, StatsMetric.PYROWAVE, StatsMetric.COLOUR,
            StatsMetric.SHARPEN, StatsMetric.REPAIRS, StatsMetric.KEYFRAME_WAITS, StatsMetric.GAME_SHOWN, StatsMetric.ENCRYPTION), hidden)
        val pages = statsPages(10_000, 12, 4, { it !in hidden }) { it.slots * 10 }
        assertEquals(StatsMetric.pages.flatten().filterNot { it in hidden }, pages.flatMap { it.second })
        // The generation page and the console page have nothing left; the others keep their section, so their tags stay right
        assertEquals(listOf(0, 1, 2, 4, 6, 7), pages.map { it.first }.distinct())

        // The same stream from a PlayStation with DELOS Tide: the console's figures and Tide's readings come back
        val ps = StreamStats(1920, 1080, 120f, 60f, 120f, "HEVC", true, "c2.qti.hevc.decoder", null, 0f, 3, 1, 1.4f, 0f,
            2f, 4f, 3f, 150000f, gameFps = 60f, shownFps = 120f).apply { console = ConsoleStats(30000, 0, 0, 0) }
        for (metric in listOf(StatsMetric.HOST, StatsMetric.GENERATION, StatsMetric.GAME_SHOWN, StatsMetric.REPAIRS, StatsMetric.KEYFRAME_WAITS))
            assertEquals(metric.name, true, statsApplicable(metric, ps, encrypted = true))
    }

    @Test fun aPageHoldsAtMostTheAllowedNumberOfReadingsAndLosesNone() {
        val pages = statsPages(10_000, 12, 4) { it.slots * 10 }
        assertEquals(true, pages.all { it.second.size <= 4 })
        assertEquals(StatsMetric.pages.flatten(), pages.flatMap { it.second })
        assertEquals(listOf(StatsMetric.RECEIVED, StatsMetric.DECODED, StatsMetric.LOW, StatsMetric.JITTER), pages.first().second)
    }
}
