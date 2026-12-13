package com.limelight.binding.input.razer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RazerHapticsTest {
    private fun bytes(vararg values: Int): ByteArray = ByteArray(RazerHaptics.REPORT_SIZE).also { out ->
        values.forEachIndexed { i, v -> out[i] = v.toByte() }
    }

    // rumblebridge frames.stream_frame(128, 128, 30, 10, 35), the frame that vibrated the XL on the Mac and the Odin
    private val on = bytes(0x02, 0x13, 0x00, 0x01, 0x0e, 0x3d, 0x7c, 0x53, 0xe2, 0x9f, 0x14, 0xf8, 0xa2, 0xfa, 0x37, 0xd1, 0xbe, 0x8d, 0xf4, 0x60)
    private val off = bytes(0x02, 0x13, 0x00, 0x01, 0x0e, 0x3d, 0x01, 0x18, 0x08, 0xc0, 0x46, 0x02, 0x32, 0x00, 0xa0, 0x05, 0x00, 0x28, 0x01, 0x40)

    @Test
    fun mediumRumbleMatchesTheFrameThatVibratedTheXl() {
        assertArrayEquals(on, RazerHaptics.report(128, 128))
    }

    @Test
    fun silentFrameMatchesTheStopFrameThatWasTested() {
        assertArrayEquals(off, RazerHaptics.silentReport())
    }

    @Test
    fun oneMotorShakesBothChannels() {
        // Only the heavy motor: both channels at full strength, the heavy frequency on both
        assertArrayEquals(bytes(0x02, 0x13, 0x00, 0x01, 0x0e, 0x3d, 0xfc, 0x57, 0xe2, 0xbf, 0x15, 0xf8, 0xa3, 0xf8, 0xaf, 0xc5, 0x7e, 0x2b, 0xf1, 0x40),
            RazerHaptics.report(255, 0))
        // Only the light motor: both channels at full strength, the light frequency on both
        assertArrayEquals(bytes(0x02, 0x13, 0x00, 0x01, 0x0e, 0x3d, 0xfd, 0x1f, 0xe8, 0xff, 0x47, 0xfa, 0x33, 0xfa, 0x3f, 0xd1, 0xfe, 0x8f, 0xf4, 0x60),
            RazerHaptics.report(0, 255))
    }

    @Test
    fun everyReportIsAFullFrameReportAndNothingElse() {
        for (left in 0..255 step 17) for (right in 0..255 step 17) {
            val report = RazerHaptics.report(left, right)
            assertEquals(64, report.size)
            assertEquals(0x02, report[0].toInt())
            assertEquals(0x13, report[1].toInt())
            assertEquals(0x0e, report[4].toInt())
            // 117 bits after the 5-byte header: the frame ends in byte 19, the rest stays zero
            for (i in 20 until 64) assertEquals(0, report[i].toInt())
        }
    }

    @Test
    fun hostStrengthMapsToSixBitAmplitude() {
        assertEquals(0, RazerHaptics.amplitude(0))
        assertEquals(255, RazerHaptics.amplitude(0xFFFF.toShort()))
        assertEquals(128, RazerHaptics.amplitude((128 * 257).toShort()))
        assertEquals(63, RazerHaptics.frameAmplitude(255))
        assertEquals(31, RazerHaptics.frameAmplitude(128))
        // Below one step of the pad's 6-bit amplitude nothing would play: it counts as silence
        assertFalse(RazerHaptics.audible(4, 4))
        assertTrue(RazerHaptics.audible(5, 0))
    }

    @Test
    fun kishiIdsAndHapticsInterfaces() {
        assertTrue(RazerHaptics.isKishi(0x1532, 0x0724))
        assertTrue(RazerHaptics.isKishi(0x1532, 0x0728))
        assertTrue(RazerHaptics.isKishi(0x1532, 0x0729))
        assertFalse(RazerHaptics.isKishi(0x1532, 0x0a00))
        assertFalse(RazerHaptics.isKishi(0x054c, 0x0729))
        assertEquals(4, RazerHaptics.hapticsInterface(0x0724))
        assertEquals(4, RazerHaptics.hapticsInterface(0x0729))
        assertEquals(2, RazerHaptics.hapticsInterface(0x0728))
    }

    @Test
    fun echoIsInputReportOneWithTheFrameCommand() {
        val echo = on.copyOf().also { it[0] = 0x01 }
        assertTrue(RazerHaptics.isEcho(echo, 64))
        assertFalse(RazerHaptics.isEcho(on, 64))
        assertFalse(RazerHaptics.isEcho(echo, 4))
    }

    private val tick = RazerPair(63, 35).let { RazerHaptics.report(arrayOf(it, it), arrayOf(it, it)) }

    @Test
    fun aMoveTicksAndAConfirmationClicksFirmlyTheSameOnBothGrips() {
        // CueHaptics' move (50 ms) and confirmation (70 ms) at full strength: one frame each, both grips alike at ~131 Hz;
        // the tick fills the first two keyframes, the firm click adds a fading third and a ~59 Hz body as a second band
        assertEquals(listOf(RazerClick(0, tick)), RazerHaptics.clicks(longArrayOf(0, 50), intArrayOf(0, 255), true))
        val click = RazerPair(63, 35)
        val body = RazerPair(63, 10)
        val firm = arrayOf(arrayOf(click, click, RazerPair(31, 35)), arrayOf(body, body))
        assertEquals(listOf(RazerClick(0, RazerHaptics.report(firm, firm))),
            RazerHaptics.clicks(longArrayOf(0, 70), intArrayOf(0, 255), true))
    }

    @Test
    fun anErrorTicksTwiceAtTheStartOfEachPulse() {
        val clicks = RazerHaptics.clicks(longArrayOf(0, 60, 80, 60), intArrayOf(0, 255, 0, 255), true)
        assertEquals(listOf(RazerClick(0, tick), RazerClick(140, tick)), clicks)
    }

    @Test
    fun aPulseTooWeakToMoveTheActuatorDoesNotClick() {
        assertTrue(RazerHaptics.clicks(longArrayOf(0, 50), intArrayOf(0, 0), true).isEmpty())
        assertTrue(RazerHaptics.clicks(longArrayOf(0, 50), intArrayOf(0, 2), false).isEmpty())
    }

    @Test
    fun aKishiWithoutSensaGetsOneFrameOfRumbleOnBothGrips() {
        // The V3 Pro's actuators are not measured: the shortest pulse of the proven frame shape, the heavy frequency on both
        assertEquals(listOf(RazerClick(0, RazerHaptics.report(255, 0))),
            RazerHaptics.clicks(longArrayOf(0, 70), intArrayOf(0, 255), false))
    }
}
