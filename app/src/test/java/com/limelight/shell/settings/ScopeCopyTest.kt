package com.limelight.shell.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.limelight.R
import com.limelight.profiles.ProfilesManager
import com.limelight.ps.PsPrefs
import com.limelight.shadows.ShadowGameManager
import com.limelight.shadows.ShadowMoonBridge
import com.limelight.shell.Screen
import com.limelight.shell.ShellState
import com.limelight.shell.data.ProfileStore
import com.limelight.shell.screens.SettingsItem
import com.limelight.shell.screens.SettingsScopes
import com.limelight.shell.screens.settingsItem
import com.limelight.shell.side.PlatformSide
import com.limelight.shell.side.PlatformSide.PC
import com.limelight.shell.side.PlatformSide.PLAYSTATION
import com.limelight.shell.side.PlatformSide.XBOX
import com.limelight.shell.ui.RowValue
import com.limelight.xbox.XboxPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Use for … too" reaches only the platforms that offer the same value, and its Undo puts everything back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], shadows = [ShadowMoonBridge::class, ShadowGameManager::class])
class ScopeCopyTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val res = context.resources
    private lateinit var profiles: ProfileStore
    private lateinit var copy: ScopeCopy
    private val all = PlatformSide.entries

    @Before fun setUp() {
        ProfilesManager::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        ProfilesManager.getInstance().load(context)
        profiles = ProfileStore(context)
        profiles.create("One", 0)
        copy = ScopeCopy.of(context, profiles, res, null, all)
    }

    @After fun tearDown() {
        copy.close()
        profiles.streamProfiles.close()
    }

    private fun ps(ps5: Boolean = true): SharedPreferences = PsPrefs.prefs(context, ps5)
    private val xbox get() = XboxPrefs.prefs(context)

    @Test fun aValueGoesWhereItIsOfferedAndAnotherOneIsHeld() {
        assertEquals(listOf(PLAYSTATION, XBOX), copy.targets("seekbar_deadzone", PC, 20))
        val undo = copy.copy("seekbar_deadzone", PC, 20)
        assertEquals(listOf(20, 20, 20), listOf(ps(), ps(false), xbox).map { it.getInt("seekbar_deadzone", 0) })
        assertEquals("nobody holds another one now", emptyList<PlatformSide>(), copy.targets("seekbar_deadzone", PC, 20))
        assertEquals(listOf(PLAYSTATION, XBOX), copy.offering("seekbar_deadzone", PC, 20))
        undo()
        assertEquals(listOf(false, false, false), listOf(ps(), ps(false), xbox).map { it.contains("seekbar_deadzone") })
        // 120 pictures a second only a PC knows
        assertEquals(emptyList<PlatformSide>(), copy.offering("list_fps", PC, "120"))
        assertEquals(listOf(PC, XBOX), copy.offering("list_fps", PLAYSTATION, "30"))
        assertEquals("a pacing the consoles do not have", emptyList<PlatformSide>(), copy.offering("frame_pacing", PC, "warp"))
    }

    @Test fun aSliderStaysInTheOthersRange() {
        assertEquals("an XBOX ends at 30 Mbps, a PlayStation at 50", listOf(PLAYSTATION), copy.offering("seekbar_bitrate_kbps", PC, 45_000))
        assertEquals(emptyList<PlatformSide>(), copy.offering("seekbar_bitrate_kbps", PC, 90_000))
        ps().edit().putBoolean(PsPrefs.UNLOCK_BITRATE, true).commit()
        assertEquals(listOf(PLAYSTATION), copy.offering("seekbar_bitrate_kbps", PC, 90_000))
    }

    @Test fun aRowMayHaveAnotherKeyAndAnotherNameOfTheValueThere() {
        copy.copy("list_resolution", PLAYSTATION, "1280x720")
        assertEquals("720", xbox.getString(XboxPrefs.SIZE, null))
        copy.copy(XboxPrefs.SIZE, XBOX, "1080")
        assertEquals("1920x1080", ps().getString("list_resolution", null))
        assertEquals("Auto exists only on an XBOX", emptyList<PlatformSide>(), copy.offering(XboxPrefs.SIZE, XBOX, XboxPrefs.AUTO))
        copy.copy("checkbox_sound_on_device", PC, false)
        assertEquals(false, ps(false).getBoolean(PsPrefs.SOUND_ON_DEVICE, true))
        // A PS4 has no HDR to turn on; its file stays as it is
        val before = ps(false).all["checkbox_enable_hdr"]
        copy.copy("checkbox_enable_hdr", PC, ps().all["checkbox_enable_hdr"] != true)
        assertEquals(before, ps(false).all["checkbox_enable_hdr"])
    }

    @Test fun aCopyToThePcIsPutBackWhole() {
        val before = HashMap(profiles.settings().all)
        val undo = copy.copy("video_format", PLAYSTATION, "neverh265")
        assertEquals("neverh265", profiles.settings().getString("video_format", null))
        undo()
        assertEquals(before, HashMap(profiles.settings().all))
    }

    private fun scopes(side: PlatformSide, vararg items: SettingsItem, values: Map<String, *> = emptyMap<String, Any>(), shown: List<PlatformSide> = all, shell: ShellState = ShellState(Screen.Start)) =
        SettingsScopes(res, shell, side, items.toList(), values, profiles, copy, shown)

    private fun toggle(key: String, on: Boolean = true) = settingsItem(res, key, "", "Name", "Help", RowValue.Toggle(on) {})

    @Test fun theBadgeAndTheSentenceSayWhoseValueItIs() {
        val rumble = toggle("checkbox_enable_rumble")
        val clicks = toggle("ui_haptics")
        val entry = SettingsItem("page:rumble", SettingsTab.CONTROLS, "", "", "Rumble", "", RowValue.Action {})
        val scopes = scopes(XBOX, rumble, clicks)
        assertEquals(listOf(false), scopes.badges(rumble.key).map { it.global })
        assertEquals(listOf(true), scopes.badges(clicks.key).map { it.global })
        assertEquals("a page with both", listOf(false, true), scopes.badges(entry.key).map { it.global })
        assertEquals("Applies to PC, PlayStation and XBOX.", scopes.line(clicks)!!.text)
        assertEquals("Applies only to XBOX. PC and PlayStation have their own values.", scopes.line(rumble)!!.text)
        assertEquals("Some of it applies only to XBOX, some to every platform.", scopes.line(entry)!!.text)
        assertTrue(res.getString(R.string.settings_scope_nowhere_else) in scopes(PC, toggle("checkbox_use_virtual_display")).line(toggle("checkbox_use_virtual_display"))!!.text)
        val version = settingsItem(res, "about_version", "", "Version", "", RowValue.Info("1"))
        assertEquals("The same for PC, PlayStation and XBOX.", scopes.line(version)!!.text)
        assertEquals("an app with one platform says nothing", emptyList<Any>(), scopes(PC, rumble, shown = listOf(PC)).badges(rumble.key))
        assertNull(scopes.line(null))
    }

    @Test fun holdingARowOffersItsValueToTheOthersWithUndo() {
        val shell = ShellState(Screen.Start)
        val key = "checkbox_flip_face_buttons"
        val row = toggle(key)
        val scopes = scopes(PC, row, values = mapOf(key to true), shell = shell)
        assertNotNull("the help says how", scopes.line(row)!!.hold)
        val more = scopes.more(row)!!()
        assertEquals("Use for PlayStation and XBOX too", more.action!!.label)
        more.action!!.run()
        assertTrue(xbox.getBoolean(key, false) && ps().getBoolean(key, false))
        assertEquals("Name: On for PlayStation and XBOX too", shell.toast!!.text)
        assertEquals("PlayStation and XBOX have the same value", scopes.more(row)!!().note)
        assertNull(scopes.line(row)!!.hold)
        shell.runToastAction()
        assertEquals(false, xbox.getBoolean(key, false))
        // A shared row and one that opens something hold nothing to give
        assertNull(scopes.more(toggle("ui_sounds")))
        assertNull(scopes.more(settingsItem(res, "devices_pair", "", "", "", RowValue.Action {})))
    }
}
