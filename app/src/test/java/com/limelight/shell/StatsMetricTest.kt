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
}
