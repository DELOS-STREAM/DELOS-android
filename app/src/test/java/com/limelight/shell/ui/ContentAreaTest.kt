package com.limelight.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentAreaTest {
    @Test
    fun theShellsBarsLeaveTheRulesGapAtInterfaceScaleOne() {
        val area = contentArea(1080f, 1f, 0f, 0f, ScreenHeader.STATUS_BAR, ScreenFooter.HINT_BAR)
        // 104 + 48 below the top, 92 + 48 above the bottom (docs/DESIGN_SYSTEM.md L1)
        assertEquals(152f, area.top, 0f)
        assertEquals(140f, area.bottom, 0f)
        assertEquals(788f, area.height, 0f)
    }

    @Test
    fun aLargerInterfaceScaleAndACutoutPushTheLimitsInward() {
        val area = contentArea(1080f, 1.3f, 30f, 20f, ScreenHeader.STATUS_BAR, ScreenFooter.HINT_BAR)
        assertEquals(30f + 104f * 1.3f + 48f, area.top, .001f)
        assertEquals(20f + 92f * 1.3f + 48f, area.bottom, .001f)
    }

    @Test
    fun aPagesOwnHintBarCountsItsLiftAndTheFocusReachComesOnTop() {
        // The tutorial and the benchmark: no status bar, their hint bar 24 above the edge; the benchmark's pill rings reach 7 px
        val area = contentArea(1080f, 1f, 0f, 0f, ScreenHeader.EDGE, ScreenFooter.PAGE_HINT_BAR, reach = 7f)
        assertEquals(48f + 7f, area.top, 0f)
        assertEquals(24f + 92f + 48f + 7f, area.bottom, 0f)
    }

    @Test
    fun aBlockFitsOnlyWithItsFullGaps() {
        val area = contentArea(722f, 1f, 0f, 0f, ScreenHeader.STATUS_BAR, ScreenFooter.HINT_BAR)
        assertTrue(area.fits(area.height))
        assertFalse(area.fits(area.height + 1f))
    }
}
