package com.limelight.binding.video

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamStatsMeasurementTest {
    @Test fun receiveRateUsesVideoBytesAndJitterUsesCompleteFrameSpacing() {
        val window = StreamReceiveWindow()
        window.record(100_000, 10_000)
        window.record(110_000, 10_000)
        window.record(122_000, 10_000)
        val sample = window.drain(1000)
        assertEquals(.24f, sample.rateMbps(), .001f)
        assertEquals(1f, sample.jitterMs(), .001f)
        assertEquals(-1f, window.drain(1000).rateMbps(), 0f)
    }

    @Test fun framesShownAtTheirRequestedTimestampStillCountAsPresented() {
        // A frame released for a future vsync is reported at exactly that time: it was shown, so the trace and timings keep it
        val frames = AbFrames()
        frames.drain(0)
        frames.onReleased(10_000, 11_000_000, 12_000_000, 13_000_000, 14_000_000)
        frames.onPresented(10_000, 14_000_000)
        assertEquals(4f, frames.drain(100_000_000)!!.completeToPresent.avgMs, .001f)
        frames.onReleased(100_000, 101_000_000, 102_000_000, 103_000_000, 104_000_000)
        frames.onPresented(100_000, 106_000_000)
        frames.onReleased(116_000, 117_000_000, 118_000_000, 119_000_000, 120_000_000)
        frames.onPresented(116_000, 122_000_000)
        assertEquals(6f, frames.drain(200_000_000)!!.completeToPresent.avgMs, .001f)
        assertArrayEquals(floatArrayOf(92f, 16f), frames.presentIntervals(), .001f)
    }
}
