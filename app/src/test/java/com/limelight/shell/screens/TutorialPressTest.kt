package com.limelight.shell.screens

import com.limelight.shell.platform.KeyEvent
import com.limelight.shell.platform.ShellKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tutorial's presses and Back: the PlayStation buttons lesson's taps and holds, which lesson takes Back, and where Back goes. */
class TutorialPressTest {
    private val start = 10_000L

    @Test
    fun `Select held past the hold time is Create, not the touchpad`() {
        val press = PsButtonsPresses()
        press.down(select = true, start)
        press.up(select = true, start + 800, canceled = false)
        assertEquals(setOf(PsStandIn.CREATE), press.tried)
    }

    @Test
    fun `a held Select is Create while it is still down`() {
        val press = PsButtonsPresses()
        press.down(select = true, start)
        press.tick(start + TUTORIAL_HOLD_MS - 1)
        assertEquals(emptySet<PsStandIn>(), press.tried)
        press.tick(start + TUTORIAL_HOLD_MS)
        assertEquals(setOf(PsStandIn.CREATE), press.tried)
        press.up(select = true, start + 900, canceled = false)
        assertEquals("letting go of a hold is no touchpad tap", setOf(PsStandIn.CREATE), press.tried)
    }

    @Test
    fun `Select tapped is the touchpad`() {
        val press = PsButtonsPresses()
        press.down(select = true, start)
        press.down(select = true, start + 100) // a repeat
        press.up(select = true, start + TUTORIAL_HOLD_MS - 1, canceled = false)
        assertEquals(setOf(PsStandIn.TOUCHPAD), press.tried)
    }

    @Test
    fun `Back held is the PS button and no page Back, a tap of Back is the page's`() {
        val press = PsButtonsPresses()
        press.down(select = false, start)
        press.tick(start + TUTORIAL_HOLD_MS)
        assertEquals(setOf(PsStandIn.PS), press.tried)
        assertFalse(press.up(select = false, start + 700, canceled = false))

        val tap = PsButtonsPresses()
        tap.down(select = false, start)
        assertTrue(tap.up(select = false, start + 120, canceled = false))
        assertEquals(emptySet<PsStandIn>(), tap.tried)
    }

    @Test
    fun `a canceled press is nothing`() {
        val press = PsButtonsPresses()
        press.down(select = true, start)
        press.up(select = true, start + 800, canceled = true)
        press.down(select = false, start)
        assertFalse(press.up(select = false, start + 100, canceled = true))
        assertEquals(emptySet<PsStandIn>(), press.tried)
    }

    @Test
    fun `the lesson is done with all three stand-ins`() {
        val press = PsButtonsPresses()
        press.down(select = true, start); press.up(select = true, start + 100, canceled = false)
        press.down(select = true, start + 1000); press.up(select = true, start + 1600, canceled = false)
        assertFalse(press.done)
        press.down(select = false, start + 2000); press.up(select = false, start + 2600, canceled = false)
        assertTrue(press.done)
    }

    @Test
    fun `the PlayStation lesson takes the device's Back and Guide, B's Back goes back everywhere`() {
        assertTrue(lessonTakesBack(Lesson.PS_BUTTONS, ShellKeys.KEYCODE_BACK, 0))
        assertTrue(lessonTakesBack(Lesson.PS_BUTTONS, ShellKeys.KEYCODE_BUTTON_MODE, 0))
        assertTrue(lessonTakesBack(Lesson.HOLD_GUIDE, ShellKeys.KEYCODE_BACK, 0))
        for (lesson in listOf(Lesson.STREAM, Lesson.HOLD_GUIDE, Lesson.PS_BUTTONS)) {
            assertFalse(lessonTakesBack(lesson, ShellKeys.KEYCODE_BACK, KeyEvent.FLAG_FALLBACK))
        }
        assertFalse(lessonTakesBack(Lesson.MOVE, ShellKeys.KEYCODE_BACK, 0))
        assertFalse(lessonTakesBack(null, ShellKeys.KEYCODE_BACK, 0))
    }

    private fun list(replay: Boolean) = pages(touch = false, replay = replay, tv = false, menuButtons = emptySet(), playStation = true, playStationPad = false)

    @Test
    fun `Back from a chapter's first lesson skips the chapter card`() {
        val list = list(replay = false)
        val ps = list.indexOf(Page.Learn(Lesson.PS_BUTTONS))
        assertEquals(Page.Learn(Lesson.LEAVE), list[backTarget(list, ps, replay = false)!!])
        val move = list.indexOf(Page.Learn(Lesson.MOVE))
        assertEquals(Page.Input, list[backTarget(list, move, replay = false)!!])
        // From a chapter card, the lesson before it
        val card = list.indexOf(Page.Opening(Chapter.PLAYSTATION))
        assertEquals(Page.Learn(Lesson.LEAVE), list[backTarget(list, card, replay = false)!!])
    }

    @Test
    fun `Back from the first page goes nowhere in the tutorial`() {
        assertNull(backTarget(list(replay = false), 0, replay = false))
        val replay = list(replay = true)
        assertNull(backTarget(replay, replay.indexOf(Page.Input), replay = true))
        assertEquals(Page.Input, replay[backTarget(replay, replay.indexOf(Page.Learn(Lesson.MOVE)), replay = true)!!])
    }

    @Test
    fun `a PlayStation pad gets no lesson on a handheld's stand-ins`() {
        val pad = pages(touch = false, replay = false, tv = false, menuButtons = emptySet(), playStation = true, playStationPad = true)
        assertFalse(Page.Learn(Lesson.PS_BUTTONS) in pad)
        assertFalse(Page.Opening(Chapter.PLAYSTATION) in pad)
        assertTrue(Page.Learn(Lesson.PS_BUTTONS) in list(replay = false))
    }
}
