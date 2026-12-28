package com.limelight.xbox

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.limelight.ps.PsPrefs
import com.limelight.shell.ps.PsSettingsTab
import com.limelight.shell.xbox.XboxSettingsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class XboxPrefsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val prefs get() = XboxPrefs.prefs(context)

    @Test fun aNewFileHoldsWhatAConsoleStreams() {
        assertEquals(listOf("auto", "1920x1080", "60", "neverh265"), listOf(XboxPrefs.SIZE, "list_resolution", "list_fps", "video_format").map { prefs.getString(it, null) })
        assertFalse(prefs.getBoolean("checkbox_enable_hdr", true))
        assertTrue(prefs.getBoolean("checkbox_vibrate_fallback", false))
        assertEquals("nothing is asked of the console, and the bitrate follows the network",
            XboxStreamSettings(bitsPerSecond = 30_000_000, automaticBitrate = true, visibleLossOnly = true), XboxStreamSettings.of(prefs, metered = false))
    }

    @Test fun everyStreamSettingReachesTheStream() {
        XboxPrefs.setSize(prefs, "1440")
        assertEquals("2560x1440", prefs.getString("list_resolution", null))
        assertEquals(XboxWantedPicture(2560, 1440, 60, "1440"), XboxStreamSettings.of(prefs, false).picture)
        XboxPrefs.setSize(prefs, "720")
        prefs.edit().putString("list_fps", "30").putBoolean(PsPrefs.AUTO_BITRATE, false).putInt("seekbar_bitrate_kbps", 45_000)
            .putBoolean(PsPrefs.VISIBLE_LOSS, false).putBoolean(PsPrefs.KEYFRAME_ON_LOSS, true).putString(PsPrefs.VIDEO_QUEUE, "many").commit()
        assertEquals(XboxStreamSettings(bitsPerSecond = 45_000_000, automaticBitrate = false, visibleLossOnly = false, keyframeAtGap = true, videoQueue = 8,
            picture = XboxWantedPicture(1280, 720, 30, "720")), XboxStreamSettings.of(prefs, false))
        prefs.edit().putBoolean(PsPrefs.AUTO_BITRATE, true).commit()
        assertEquals("automatic goes no higher than the size needs", 10_000_000, XboxStreamSettings.of(prefs, false).bitsPerSecond)
        XboxPrefs.setSize(prefs, "auto")
        assertEquals("only the rate is limited", XboxWantedPicture(2560, 1440, 30, "Auto"), XboxStreamSettings.of(prefs, false).picture)
    }

    @Test fun aMeteredNetworkHasItsOwnBitrate() {
        fun bitrate(metered: Boolean) = XboxStreamSettings.of(prefs, metered).let { it.bitsPerSecond to it.automaticBitrate }
        prefs.edit().putBoolean(PsPrefs.AUTO_BITRATE, false).putInt("seekbar_bitrate_kbps", 45_000).putInt(PsPrefs.METERED_BITRATE, 7_000).commit()
        assertEquals(7_000_000 to true, bitrate(true))
        prefs.edit().putBoolean(PsPrefs.METERED_AUTO_BITRATE, false).commit()
        assertEquals(7_000_000 to false, bitrate(true))
        assertEquals(45_000_000 to false, bitrate(false))
    }

    @Test fun theAudioBufferKeepsItsTimeWhateverAFrameLasts() {
        assertEquals(listOf(1 to 4, 2 to 5, 3 to 6), listOf("low", "normal", "high").map { prefs.edit().putString(PsPrefs.AUDIO_BUFFER, it).commit(); XboxPrefs.audioBuffer(prefs, 20) })
        assertEquals(6 to 12, XboxPrefs.audioBuffer(prefs, 10))
    }

    @Test fun aPacingAConsoleCannotHaveGoesBackToTheDefault() {
        XboxPrefs.prefs(context).edit().putString("frame_pacing", "phase-lock").commit()
        assertFalse(XboxPrefs.prefs(context).contains("frame_pacing"))
        XboxPrefs.prefs(context).edit().putString("frame_pacing", "balanced").commit()
        assertEquals("balanced", XboxPrefs.prefs(context).getString("frame_pacing", null))
    }

    @Test fun everyClassicRowIsASettingOfTheApp() {
        val known = Regex("android:key=\"([^\"]+)\"").findAll(File("src/main/res/xml/preferences.xml").readText()).map { it.groupValues[1] }.toSet()
        val rows = com.limelight.shell.xbox.XboxSettingsTab.entries.flatMap { tab -> tab.sections.flatMap { it.keys } }
        assertEquals(rows.size, rows.toSet().size)
        for (key in rows) if (!key.startsWith("xbox_") && !key.startsWith("ps_") && key != "gpu_benchmark_run" && key != "ui_edge_blur") assertTrue(key, key in known)
    }

    @Test fun theRowsAreThePlayStationsWithoutWhatAnXboxCannotDo() {
        fun rows(tab: PsSettingsTab) = tab.sections.flatMap { it.keys }
        for (tab in XboxSettingsTab.entries) {
            val like = tab.like ?: continue
            val own = tab.sections.flatMap { it.keys }
            assertEquals("$tab has only its own rows beside them", emptyList<String>(), own.filter { !it.startsWith("xbox_") && it !in rows(like) })
            assertEquals("$tab misses a row without a reason", emptyList<String>(), rows(like).filter { it !in own && it !in XboxSettingsTab.KIND.hidden })
        }
        assertEquals("the account comes last", XboxSettingsTab.ACCOUNT, XboxSettingsTab.entries.last())
        assertEquals(PsSettingsTab.entries.toSet(), XboxSettingsTab.entries.mapNotNull { it.like }.toSet())
    }

    @Test fun aTabWithoutARowOnThisDeviceIsLeftOut() {
        assertEquals(XboxSettingsTab.entries.toList(), XboxSettingsTab.visible(emptySet()))
        val ambient = com.limelight.binding.video.AmbientSettings.KEYS.toSet() + "ui_edge_blur"
        assertEquals(XboxSettingsTab.entries - XboxSettingsTab.APPEARANCE, XboxSettingsTab.visible(ambient))
    }

    @Test fun aRowComesBackToItsTab() {
        assertEquals(com.limelight.shell.Screen.XboxSettings("PICTURE", "gpu_benchmark_run"), XboxSettingsTab.KIND.settings(PsSettingsTab.PICTURE.name, "gpu_benchmark_run"))
    }
}
