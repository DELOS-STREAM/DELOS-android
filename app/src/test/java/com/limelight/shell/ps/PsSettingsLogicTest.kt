package com.limelight.shell.ps

import com.limelight.R
import org.junit.Assert.*
import org.junit.Test

class PsSettingsLogicTest {
    @Test fun `PS4 and PS5 share console stream choices and exclude PC-only formats`() {
        assertEquals(setOf("640x360", "1280x720", "1920x1080"), PsSettingsLogic.allowed["list_resolution"])
        assertEquals(setOf("30", "60"), PsSettingsLogic.allowed["list_fps"])
        assertEquals(setOf("neverh265", "forceh265"), PsSettingsLogic.allowed["video_format"])
        assertNull(PsSettingsLogic.allowed["frame_pacing"])
    }

    @Test fun `console specific help replaces every PC description that needs it`() {
        assertEquals(mapOf(
            "list_resolution" to R.string.ps_help_list_resolution,
            "list_fps" to R.string.ps_help_list_fps,
            "video_format" to R.string.ps_help_video_format,
            "checkbox_enable_hdr" to R.string.ps_help_checkbox_enable_hdr,
        ), PsSettingsLogic.help)
    }

    @Test fun `bitrate defaults and bounds follow the unlock switch`() {
        assertEquals(2000, PsSettingsLogic.bitrate(null, false))
        assertEquals(2000, PsSettingsLogic.bitrate("bad", true))
        assertEquals(2000, PsSettingsLogic.bitrate(-1, false))
        assertEquals(50000, PsSettingsLogic.bitrate(200000, false))
        assertEquals(200000, PsSettingsLogic.bitrate(Int.MAX_VALUE, true))
        assertEquals(30000, PsSettingsLogic.bitrate(30000L, false))
        assertEquals(50000, PsSettingsLogic.maxBitrate(false))
        assertEquals(200000, PsSettingsLogic.maxBitrate(true))
        assertEquals(50000, PsSettingsLogic.relockedBitrate(200000, false))
        assertEquals(200000, PsSettingsLogic.relockedBitrate(200000, true))
        assertEquals(30000, PsSettingsLogic.relockedBitrate(30000, false))
        assertEquals(0, PsSettingsLogic.relockedBitrate(0, false))
    }

    @Test fun `gyro rows clamp corrupt values but retain axis specific defaults`() {
        assertEquals(100, PsSettingsLogic.gyro(null, 100))
        assertEquals(180, PsSettingsLogic.gyro("bad", 180))
        assertEquals(25, PsSettingsLogic.gyro(Int.MIN_VALUE, 100))
        assertEquals(300, PsSettingsLogic.gyro(Int.MAX_VALUE, 180))
        assertEquals(150, PsSettingsLogic.gyro(150, 100))
    }

    @Test fun `unknown choice selects first and both navigation directions wrap`() {
        val options = listOf("few", "normal", "many")
        assertEquals(0, PsSettingsLogic.choiceIndex(options, "unknown"))
        assertEquals(1, PsSettingsLogic.choiceIndex(options, "normal"))
        assertEquals(2, PsSettingsLogic.nextChoice(0, -1, 3))
        assertEquals(0, PsSettingsLogic.nextChoice(2, 1, 3))
        assertEquals(1, PsSettingsLogic.nextChoice(0, 1, 3))
    }
}
