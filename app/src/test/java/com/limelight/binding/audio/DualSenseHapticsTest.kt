package com.limelight.binding.audio

import android.media.AudioTrack
import org.junit.Assert.*
import org.junit.Test
import org.mockito.ArgumentMatchers.*
import org.mockito.Mockito.*

class DualSenseHapticsTest {
    private fun output(track: AudioTrack): DualSenseHaptics =
        DualSenseHaptics::class.java.getDeclaredConstructor(AudioTrack::class.java).apply { isAccessible = true }.newInstance(track)

    @Test fun `native writes only requested frames even after a larger console buffer`() {
        val track = mock(AudioTrack::class.java)
        val writes = mutableListOf<ShortArray>()
        `when`(track.write(any(ShortArray::class.java), eq(0), anyInt(), eq(AudioTrack.WRITE_NON_BLOCKING))).thenAnswer { call ->
            val samples = call.getArgument<ShortArray>(0)
            val count = call.getArgument<Int>(2)
            writes.add(samples.copyOf(count))
            count
        }
        val haptics = output(track)
        haptics.play(byteArrayOf(0x40, 0x1f, 0x20, 0xe0.toByte()))
        haptics.playNative(byteArrayOf(1, 0, 0xff.toByte(), 0xff.toByte()), 1)
        assertEquals(2, writes.size)
        assertEquals(32, writes[0].size)
        assertEquals(8000, writes[0][30].toInt())
        assertEquals(-8160, writes[0][31].toInt())
        assertArrayEquals(shortArrayOf(0, 0, 1, -1), writes[1])
    }

    @Test fun `empty units never write and close stops and releases the audio track`() {
        val track = mock(AudioTrack::class.java)
        val haptics = output(track)
        haptics.play(byteArrayOf())
        haptics.play(byteArrayOf(1, 2, 3))
        haptics.playNative(byteArrayOf(), 0)
        haptics.playNative(byteArrayOf(), -1)
        verifyNoInteractions(track)
        haptics.close()
        verify(track).stop()
        verify(track).release()
    }
}
