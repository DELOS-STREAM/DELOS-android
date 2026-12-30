package com.limelight.shell.settings

import android.content.Context
import androidx.compose.runtime.saveable.SaverScope
import androidx.test.core.app.ApplicationProvider
import com.limelight.R
import com.limelight.shadows.ShadowGameManager
import com.limelight.shadows.ShadowMoonBridge
import com.limelight.shell.Screen
import com.limelight.shell.ShellState
import com.limelight.shell.ps.PsSettingsTab
import com.limelight.shell.screens.PagedRows
import com.limelight.shell.screens.pageLine
import com.limelight.shell.screens.pageWay
import com.limelight.shell.ui.RowValue
import com.limelight.shell.xbox.XboxSettingsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Controls and its subpages: every setting has one place, the search opens it there and B leads back to its entry. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], shadows = [ShadowMoonBridge::class, ShadowGameManager::class])
class ControlsPagesTest {
    private val res = ApplicationProvider.getApplicationContext<Context>().resources
    private fun page(id: String) = ControlsPages.PC.first { it.id == id }

    private fun rows(all: List<String>, page: SettingsPage?, open: Boolean) =
        PagedRows(all, { it }, ControlsPages.PC, page, open, { one, _ -> one.entry }, { SettingsPage.ADVANCED })

    @Test fun everyControlOfTheCatalogStandsOnExactlyOnePage() {
        val keys = ControlsPages.PC.flatMap { it.keys }
        assertEquals(keys.size, keys.toSet().size)
        val catalog = SettingsCatalog(ApplicationProvider.getApplicationContext()).visible.filter { it.tab == SettingsTab.CONTROLS }.map { it.row }
        assertEquals(emptyList<String>(), catalog - keys.toSet())
        assertEquals(ControlsPages.CONSOLE.flatMap { it.keys }, PsSettingsTab.CONTROLLER.sections.flatMap { it.keys })
        val xbox = XboxSettingsTab.CONTROLS
        assertEquals(xbox.sections.flatMap { it.keys }, xbox.pages.flatMap { it.keys })
        assertFalse("ps_dualsense_usb" in xbox.pages.flatMap { it.keys })
    }

    @Test fun aSearchResultOpensItsPageAndItsAdvancedRows() {
        val place = SettingsPlace()
        for (page in ControlsPages.PC) for (key in page.keys) {
            place.reveal(key, ControlsPages.PC)
            assertEquals(key, page, place.page)
            assertTrue("$key is walked to", key in rows(ControlsPages.PC.flatMap { it.keys }, place.page, place.advanced).shown)
        }
        // An entry itself and a row of another tab: no page
        place.reveal(page(ControlsPages.MOUSE).entry, ControlsPages.PC)
        assertNull(place.page)
        place.reveal("list_fps", ControlsPages.PC)
        assertNull(place.page)
        assertFalse(place.advanced)
    }

    @Test fun theSearchSaysTheWayToARow() {
        assertEquals("Gyroscope", pageWay(res, ControlsPages.PC, "seekbar_gyro_smoothing"))
        assertEquals("Gyroscope · Advanced", pageWay(res, ControlsPages.PC, "checkbox_gamepad_motion_other_pads"))
        assertNull(pageWay(res, ControlsPages.PC, "list_fps"))
    }

    @Test fun backClosesAPageOnItsEntryBeforeItLeavesTheScreen() {
        val state = ShellState(Screen.Settings)
        val place = state.settingsPlace
        place.open(page(ControlsPages.KEYBOARD))
        place.advanced = true
        // What the screen registers while a page is open (PageBack)
        state.onPageBack = {
            state.settingsFocus = place.close()
            state.onPageBack = null
        }
        assertTrue(state.back())
        assertEquals(Screen.Settings, state.screen)
        assertEquals(page(ControlsPages.KEYBOARD).entry, state.settingsFocus)
        assertTrue(state.settingsFocus in rows(page(ControlsPages.KEYBOARD).keys, place.page, place.advanced).shown)
        assertFalse(place.advanced)
        state.back()
        assertEquals(Screen.Home, state.screen)
    }

    @Test fun settingsOpenedAnewStartsAtTheEntriesAndItsSearchKeepsThePage() {
        val state = ShellState(Screen.Settings)
        state.settingsPlace.open(page(ControlsPages.MOUSE))
        state.navigate(Screen.SettingsSearch)
        state.back()
        assertEquals(page(ControlsPages.MOUSE), state.settingsPlace.page)
        state.navigate(Screen.Home)
        state.navigate(Screen.Settings)
        assertNull(state.settingsPlace.page)
    }

    @Test fun onlyPagesWithARowAreListedAndTheAdvancedRowsWaitForTheirSwitch() {
        val all = listOf("seekbar_deadzone", "checkbox_usb_bind_all", "ui_haptics")
        assertEquals(listOf("page:gamepad", "page:rumble"), rows(all, null, false).shown)
        val gamepad = page(ControlsPages.GAMEPAD)
        assertEquals(listOf("seekbar_deadzone", SettingsPage.ADVANCED), rows(all, gamepad, false).shown)
        assertEquals(listOf("seekbar_deadzone", SettingsPage.ADVANCED, "checkbox_usb_bind_all"), rows(all, gamepad, true).shown)
        assertEquals("no switch over nothing", listOf("ui_haptics"), rows(all, page(ControlsPages.RUMBLE), true).shown)
    }

    @Test fun aPlaceComesBackAfterTheScreenIsMadeAnew() {
        val saver = SettingsPlace.saver(ControlsPages.PC)
        val place = SettingsPlace().apply { reveal("checkbox_force_qwerty", ControlsPages.PC) }
        val back = saver.restore(with(saver) { SaverScope { true }.save(place) }!!)!!
        assertEquals(page(ControlsPages.KEYBOARD), back.page)
        assertTrue(back.advanced)
        assertNull(saver.restore(with(saver) { SaverScope { true }.save(SettingsPlace()) }!!)!!.page)
    }

    @Test fun anEntrySaysItsMainValuesAndLeavesOutWhatTheDeviceDoesNotHave() {
        fun choice(label: String) = RowValue.Choice(label, {})
        val on = RowValue.Toggle(true) {}
        val values = mapOf("checkbox_enable_rumble" to on, "list_rumble_feel" to choice("Original"), "list_device_vibration" to choice("Off"))
        assertEquals("Gamepad: original · device: off", pageLine(res, page(ControlsPages.RUMBLE), values::get))
        assertEquals("Gamepad: original", pageLine(res, page(ControlsPages.RUMBLE), (values - "list_device_vibration")::get))
        assertEquals("Select + Start", pageLine(res, page(ControlsPages.MENU)) { null })
        assertEquals("Select + Start " + res.getString(R.string.settings_page_line_menu_swipe), pageLine(res, page(ControlsPages.MENU), mapOf("ui_stream_menu_swipe" to on)::get))
        assertEquals("", pageLine(res, page(ControlsPages.GYROSCOPE)) { null })
    }
}
