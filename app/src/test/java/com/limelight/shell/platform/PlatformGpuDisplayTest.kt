package com.limelight.shell.platform

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class PlatformGpuDisplayTest {
    private fun mode(width: Int, height: Int, hz: Float): Display.Mode = mock(Display.Mode::class.java).also {
        `when`(it.physicalWidth).thenReturn(width)
        `when`(it.physicalHeight).thenReturn(height)
        `when`(it.refreshRate).thenReturn(hz)
    }

    private fun gpuDisplay(current: Display.Mode, vararg supported: Display.Mode) = platformGpuDisplay(
        mock(Context::class.java).also { context ->
            val display = mock(Display::class.java)
            `when`(display.mode).thenReturn(current)
            `when`(display.supportedModes).thenReturn(arrayOf(*supported))
            val manager = mock(DisplayManager::class.java)
            `when`(manager.getDisplay(Display.DEFAULT_DISPLAY)).thenReturn(display)
            `when`(context.getSystemService(DisplayManager::class.java)).thenReturn(manager)
        })!!

    /** An HONOR phone with its resolution scaled down (#338): the current size is not among the supported ones. */
    @Test fun aScaledDisplayKeepsItsOwnRate() {
        val display = gpuDisplay(mode(900, 1998, 60f), mode(1200, 2664, 60f), mode(1200, 2664, 120f), mode(1200, 2664, 90f))
        assertEquals(listOf(1998, 900, 60f), listOf(display.width, display.height, display.refreshHz))
    }

    @Test fun otherwiseTheHighestRateOfTheCurrentSize() {
        val display = gpuDisplay(mode(1080, 2400, 60f), mode(1080, 2400, 60f), mode(1080, 2400, 120f), mode(720, 1600, 144f))
        assertEquals(120f, display.refreshHz)
    }
}
