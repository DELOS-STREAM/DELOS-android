package com.limelight.binding.input.driver

import com.limelight.nvstream.input.ControllerPacket as Host
import com.limelight.nvstream.jni.MoonBridge
import com.limelight.shadows.ShadowMoonBridge
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** A wired Switch Pro controller driven by DELOS itself, as the pad's own protocol has it (dekuNukem's Nintendo_Switch_Reverse_Engineering). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], shadows = [ShadowMoonBridge::class])
class SwitchProControllerTest {
    private class State(val buttons: Int, val axes: List<Float>)
    private val states = LinkedBlockingQueue<State>()
    private val motion = LinkedBlockingQueue<Pair<Byte, List<Float>>>()
    private val known = LinkedBlockingQueue<String>()
    private val listener = object : UsbDriverListener {
        override fun reportControllerState(id: Int, buttons: Int, lx: Float, ly: Float, rx: Float, ry: Float, lt: Float, rt: Float) { states += State(buttons, listOf(lx, ly, rx, ry, lt, rt)) }
        override fun reportControllerMotion(id: Int, type: Byte, x: Float, y: Float, z: Float) { motion += type to listOf(x, y, z) }
        override fun deviceAdded(controller: AbstractController) { known += "added" }
        override fun deviceRemoved(controller: AbstractController) { known += "removed" }
    }
    /** Whether the pad says it was calibrated by its player. */
    private var calibrated = false
    /** Whether the pad gives its calibration at all: some copies of it do not. */
    private var measured = true

    private fun answer(said: ByteArray): ByteArray? = when (said[0].toInt() and 0xff) {
        0x80 -> byteArrayOf(0x81.toByte(), said[1]) + ByteArray(62)
        0x01 -> if (!measured && said[10].toInt() == 0x10) null else ByteArray(64).also { reply ->
            reply[0] = 0x21
            reply[14] = said[10]
            if (said[10].toInt() == 0x10) {
                val address = (said[11].toInt() and 0xff) or ((said[12].toInt() and 0xff) shl 8)
                // Every stick's rest is 0x800; it goes 0x600 to each side, 0x400 when its player calibrated it
                val way = if (address in 0x8000..0x8fff) 0x400 else 0x600
                val (far, rest) = pair(way, way) to pair(0x800, 0x800)
                when (address) {
                    0x8010, 0x801B -> if (calibrated) { reply[20] = 0xB2.toByte(); reply[21] = 0xA1.toByte() }
                    0x603D, 0x8012 -> (far + rest + far).copyInto(reply, 20)
                    else -> (rest + far + far).copyInto(reply, 20)
                }
            }
        }
        else -> null
    }

    /** Two 12-bit values in three bytes. */
    private fun pair(x: Int, y: Int) = byteArrayOf(x.toByte(), ((x shr 8) or ((y and 0xf) shl 4)).toByte(), (y shr 4).toByte())

    private val usb = FakeUsb(0x057e, 0x2009, answer = ::answer)
    private val pad = ProConController(usb.device, usb.connection, 1, listener)

    @After fun unplug() { usb.unplugged = true; pad.stop() }

    private fun report(b3: Int = 0, b4: Int = 0, b5: Int = 0, left: ByteArray = pair(0x800, 0x800), right: ByteArray = pair(0x800, 0x800), motion: ByteBuffer.() -> Unit = {}): State {
        val report = ByteArray(64)
        report[0] = 0x30; report[3] = b3.toByte(); report[4] = b4.toByte(); report[5] = b5.toByte()
        left.copyInto(report, 6); right.copyInto(report, 9)
        ByteBuffer.wrap(report).order(ByteOrder.LITTLE_ENDIAN).motion()
        usb.reports += report
        return checkNotNull(states.poll(5, TimeUnit.SECONDS)) { "no state" }
    }

    private fun start() {
        assertTrue(pad.start())
        assertEquals("added", known.poll(10, TimeUnit.SECONDS))
    }

    @Test fun itsButtonsSitWhereAnXboxPadsDo() {
        start()
        // Nintendo's B is at the bottom, where a game expects A
        mapOf(0x04 to Host.A_FLAG, 0x08 to Host.B_FLAG, 0x01 to Host.X_FLAG, 0x02 to Host.Y_FLAG, 0x40 to Host.RB_FLAG).forEach { (bit, button) -> assertEquals(button, report(b3 = bit).buttons) }
        mapOf(0x01 to Host.BACK_FLAG, 0x02 to Host.PLAY_FLAG, 0x04 to Host.RS_CLK_FLAG, 0x08 to Host.LS_CLK_FLAG, 0x10 to Host.SPECIAL_BUTTON_FLAG, 0x20 to Host.MISC_FLAG)
            .forEach { (bit, button) -> assertEquals(button, report(b4 = bit).buttons) }
        mapOf(0x01 to Host.DOWN_FLAG, 0x02 to Host.UP_FLAG, 0x04 to Host.RIGHT_FLAG, 0x08 to Host.LEFT_FLAG, 0x40 to Host.LB_FLAG).forEach { (bit, button) -> assertEquals(button, report(b5 = bit).buttons) }
        val both = report(b3 = 0x80, b5 = 0x80)
        assertEquals(0, both.buttons)
        listOf(0f, 0f, 0f, 0f, 1f, 1f).forEachIndexed { i, v -> assertEquals("axis $i", v, both.axes[i], 0.01f) }
        // It sends the full reports and its gyroscope only when told to
        val told = usb.written.filter { it[0].toInt() == 1 }.associate { it[10].toInt() to it[11].toInt() }
        assertEquals(listOf(0x30, 1, 1, 2), listOf(0x03, 0x40, 0x48, 0x30).map(told::get))
    }

    private fun sticksReach(way: Int) {
        // Up is a stick's greater number on the pad and the smaller one for Android
        val far = report(left = pair(0x800 + way, 0x800 + way - 1), right = pair(0x800 - way, 0x800 - way))
        listOf(1f, -1f, -1f, 1f).forEachIndexed { i, v -> assertEquals("axis $i", v, far.axes[i], 0.01f) }
        report(left = pair(0x800 - way, 0x800 - way), right = pair(0x800 + way, 0x800 + way - 1))
        val half = report(left = pair(0x800 + way / 2, 0x800), right = pair(0x800, 0x800 + way / 2))
        listOf(0.5f, 0f, 0f, -0.5f).forEachIndexed { i, v -> assertEquals("axis $i", v, half.axes[i], 0.01f) }
    }

    @Test fun itsSticksGoToTheEdgeAsTheFactoryMeasuredThem() { start(); sticksReach(0x600) }

    @Test fun itsSticksGoToTheEdgeAsItsPlayerCalibratedThem() { calibrated = true; start(); sticksReach(0x400) }

    @Test fun aCopyThatKnowsNoCalibrationStillPlays() {
        measured = false
        start()
        sticksReach(0x780)
    }

    @Test fun itsMotionArrivesInTheUnitsOfAGame() {
        start()
        report { putShort(37, 4096); putShort(39, -4096); putShort(43, 160); putShort(45, -320); putShort(47, 16) }
        val got = List(2) { motion.poll(5, TimeUnit.SECONDS)!! }.toMap()
        assertEquals(listOf(20f, 1f, -10f), got[MoonBridge.LI_MOTION_TYPE_GYRO])
        assertEquals(listOf(1f, -1f, 0f), got[MoonBridge.LI_MOTION_TYPE_ACCEL])
    }

    @Test fun aRumbleEndsWithTheNeutralFrame() {
        start()
        usb.written.clear()
        pad.rumble(0xffff.toShort(), 0xffff.toShort())
        pad.rumble(0, 0)
        val (on, off) = List(2) { usb.written.poll(5, TimeUnit.SECONDS)!! }
        assertEquals(0x10, on[0].toInt())
        assertTrue("both halves shake", on[5] != off[5] && on[9] != off[9] && on[7] != off[7])
        assertArrayEquals(byteArrayOf(0, 1, 0, 0x40, 0, 1, 0, 0x40), off.copyOfRange(2, 10))
    }

    @Test fun pulledOutItLeaves() {
        start()
        usb.unplugged = true
        assertEquals("removed", known.poll(5, TimeUnit.SECONDS))
        verify(usb.connection).close()
    }

    @Test fun aPadThatDoesNotAnswerIsNoController() {
        val mute = FakeUsb(0x057e, 0x2009)
        mute.unplugged = true
        val silent = ProConController(mute.device, mute.connection, 2, listener)
        assertTrue(silent.start())
        assertEquals("removed", known.poll(10, TimeUnit.SECONDS))
        assertTrue("it never was one", known.isEmpty())
    }
}
