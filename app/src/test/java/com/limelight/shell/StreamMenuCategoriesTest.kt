package com.limelight.shell

import android.content.Context
import androidx.compose.ui.focus.FocusRequester
import androidx.test.core.app.ApplicationProvider
import com.limelight.shell.ui.FocusedListNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "en")
class StreamMenuCategoriesTest {
    private fun host(
        console: Boolean,
        keyboard: Boolean = !console,
        mouse: Boolean = true,
        microphone: Boolean = console,
        aiming: Boolean = console,
        sensitivity: Boolean = console,
        smoothing: Boolean = true,
    ): StreamMenuHost = Proxy.newProxyInstance(
        StreamMenuHost::class.java.classLoader, arrayOf(StreamMenuHost::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getPlayStation" -> console
            "getKeyboardAndMouse" -> keyboard
            "getAllowChangeMouseMode" -> mouse
            "getMicrophoneAvailable" -> microphone
            "getGyroAimMode" -> if (aiming) "aim" else null
            "getGyroAimAvailable" -> sensitivity
            "getGyroSmoothingAvailable" -> smoothing
            else -> if (method.returnType == Boolean::class.javaPrimitiveType) false else null
        }
    } as StreamMenuHost

    private val pc = listOf(
        MoreMenuSection(MoreSection.INPUT, listOf(MoreRow.KEYS, MoreRow.MOUSE, MenuKey.ONSCREEN_CONTROLS,
            MoreRow.OSC_OPACITY, MoreRow.ANDROID_KEYBOARD, MenuKey.TOUCH_SENSITIVITY)),
        MoreMenuSection(MoreSection.CONTROLLER, listOf(MoreRow.RUMBLE, MoreRow.RUMBLE_INTENSITY, MoreRow.GYRO)),
        MoreMenuSection(MoreSection.DISPLAY, listOf(MenuKey.ZOOM, MenuKey.SCREEN_BRIGHTNESS)),
        MoreMenuSection(MoreSection.PC, listOf(MenuKey.SEND_CLIPBOARD, MenuKey.GET_CLIPBOARD, MoreRow.COMMANDS, MenuKey.TASK_MANAGER)),
    )
    private val console = listOf(
        MoreMenuSection(MoreSection.CONSOLE, listOf(MoreRow.CREATE, MoreRow.MICROPHONE)),
        MoreMenuSection(MoreSection.CONTROLLER, listOf(MoreRow.RUMBLE, MoreRow.RUMBLE_INTENSITY,
            MoreRow.GYRO_AIM, MoreRow.GYRO_AIM_H, MoreRow.GYRO_AIM_V, MoreRow.GYRO)),
        MoreMenuSection(MoreSection.DISPLAY, listOf(MenuKey.ZOOM, MoreRow.VIDEO_SCALE_MODE)),
        MoreMenuSection(MoreSection.INPUT, listOf(MenuKey.ONSCREEN_CONTROLS, MoreRow.OSC_OPACITY, MenuKey.TOUCH_SENSITIVITY)),
    )

    @Test fun pcHasTheApprovedSectionsAndStableRowOrder() {
        assertEquals(pc, moreMenuSections(host(false)))
        assertEquals(pc.flatMap { it.rows }, pageFocusKeys(host(false), MenuPage.MORE, false))
    }

    @Test fun consoleHasTheApprovedSectionsAndStableRowOrder() {
        assertEquals(console, moreMenuSections(host(true)))
        assertEquals(console.flatMap { it.rows }, pageFocusKeys(host(true), MenuPage.MORE, false))
    }

    @Test fun pcAvailabilityStillHidesMouseAndSmoothingIndependently() {
        val sections = moreMenuSections(host(false, mouse = false, smoothing = false))
        assertEquals(pc.map { group -> group.copy(rows = group.rows - setOf(MoreRow.MOUSE, MoreRow.GYRO)) }, sections)
        assertEquals(MoreRow.KEYS, sections.first().rows.first())
    }

    @Test fun losingKeyboardCapabilityHidesItsRowsAndTheEmptyPcSection() {
        val sections = moreMenuSections(host(false, keyboard = false))
        assertEquals(listOf(MoreSection.INPUT, MoreSection.CONTROLLER, MoreSection.DISPLAY), sections.map { it.section })
        assertEquals(listOf(MenuKey.ONSCREEN_CONTROLS, MoreRow.OSC_OPACITY, MenuKey.TOUCH_SENSITIVITY), sections.first().rows)
        assertEquals(sections.flatMap { it.rows }, pageFocusKeys(host(false, keyboard = false), MenuPage.MORE, false))
    }

    @Test fun consoleAvailabilityHidesMicrophoneAimingAndSensorsWithoutRemovingOtherRows() {
        val sections = moreMenuSections(host(true, microphone = false, aiming = false, sensitivity = false, smoothing = false))
        val hidden = setOf(MoreRow.MICROPHONE, MoreRow.GYRO_AIM, MoreRow.GYRO_AIM_H, MoreRow.GYRO_AIM_V, MoreRow.GYRO)
        assertEquals(console.map { group -> group.copy(rows = group.rows - hidden) }, sections)
        assertEquals(MoreRow.CREATE, sections.first().rows.first())
    }

    @Test fun aimingModeStaysVisibleWhileItsSensitivityRowsAreUnavailable() {
        val rows = moreMenuSections(host(true, sensitivity = false)).flatMap { it.rows }
        assertTrue(MoreRow.GYRO_AIM in rows)
        assertFalse(MoreRow.GYRO_AIM_H in rows)
        assertFalse(MoreRow.GYRO_AIM_V in rows)
    }

    @Test fun everyEmptySectionLosesItsHeadingAndFilteringPreservesOrder() {
        for (groups in listOf(pc, console)) {
            val isConsole = groups == console
            assertTrue(moreMenuSections(isConsole, emptySet()).isEmpty())
            for (group in groups) {
                assertEquals(listOf(group), moreMenuSections(isConsole, group.rows.reversed().toSet()))
                val others = groups.filter { it.section != group.section }
                assertEquals(others, moreMenuSections(isConsole, others.flatMap { it.rows }.toSet()))
            }
        }
    }

    @Test fun orderedFocusSkipsEveryHeaderInBothDirectionsAndStopsAtTheEnds() {
        val res = ApplicationProvider.getApplicationContext<Context>().resources
        for (isConsole in listOf(false, true)) {
            val groups = if (isConsole) console else pc
            val keys = pageFocusKeys(host(isConsole), MenuPage.MORE, false)!!
            val navigation = FocusedListNavigation<String>()
            navigation.allowUpExit = false
            navigation.update(keys)
            assertEquals(keys.size, keys.toSet().size)
            for (group in groups) assertFalse(res.getString(group.section.title) in navigation.keys)
            for ((before, after) in keys.zipWithNext()) {
                assertSame(navigation.requester(after), navigation.neighbour(before, 1))
                assertSame(navigation.requester(before), navigation.neighbour(after, -1))
            }
            assertSame(FocusRequester.Cancel, navigation.neighbour(keys.first(), -1))
            assertSame(FocusRequester.Cancel, navigation.neighbour(keys.last(), 1))
        }
    }

    @Test fun existingSubpagesStillReturnDirectlyToTheirRows() {
        val keys = pageFocusKeys(host(false), MenuPage.MORE, false)!!
        for (page in listOf(MenuPage.KEYS, MenuPage.MOUSE, MenuPage.COMMANDS, MenuPage.RUMBLE)) {
            val exit = pageAfterBack(page)!!
            assertEquals(MenuPage.MORE, exit.page)
            assertTrue(exit.focusRow in keys)
        }
    }
}
