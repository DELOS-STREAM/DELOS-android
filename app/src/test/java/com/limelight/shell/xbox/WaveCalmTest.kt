package com.limelight.shell.xbox

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveCalmTest {
    private val calm = WaveCalm()
    private val title = Rect(400f, 100f, 1500f, 200f)
    private val list = Rect(100f, 300f, 900f, 900f)

    /** The zones that count, with their share. */
    private fun zones() = calm.shares.indices.filter { calm.shares[it] > 0f }
        .associate { Rect(calm.boxes[4 * it], calm.boxes[4 * it + 1], calm.boxes[4 * it + 2], calm.boxes[4 * it + 3]) to calm.shares[it] }

    @Test fun aZoneComesInHalfASecond() {
        calm.show(listOf(title), atOnce = false)
        assertTrue(zones().isEmpty())
        calm.advance(.25f)
        assertEquals(mapOf(title to .5f), zones())
        assertFalse(calm.settled)
        calm.advance(.25f)
        assertEquals(mapOf(title to 1f), zones())
        assertTrue(calm.settled)
    }

    @Test fun onAChangeTheOldZonesGoWhileTheNewOnesCome() {
        calm.show(listOf(title), atOnce = true)
        calm.show(listOf(list), atOnce = false)
        calm.advance(.25f)
        assertEquals(mapOf(title to .5f, list to .5f), zones())
        calm.advance(.25f)
        assertEquals(mapOf(list to 1f), zones())
        assertTrue(calm.settled)
    }

    @Test fun aZoneThatHardlyMovedStays() {
        calm.show(listOf(title), atOnce = true)
        calm.show(listOf(title.translate(1.5f, -1f)), atOnce = false)
        assertEquals(mapOf(title to 1f), zones())
        assertTrue(calm.settled)
        // Back while it was going: it comes back from where it was
        calm.show(emptyList(), atOnce = false)
        calm.advance(.25f)
        calm.show(listOf(title), atOnce = false)
        calm.advance(.25f)
        assertEquals(mapOf(title to 1f), zones())
    }

    @Test fun aStillPictureHasOnlyTheNewZonesAtOnce() {
        calm.show(listOf(title), atOnce = true)
        calm.show(listOf(list), atOnce = true)
        assertEquals(mapOf(list to 1f), zones())
    }

    @Test fun theProgramTakesFourteenZones() {
        calm.show(List(20) { Rect(it * 50f, 0f, it * 50f + 40f, 40f) }, atOnce = true)
        assertEquals(XboxWave.ZONES, zones().size)
    }

    @Test fun textsOfOneGroupAreOneZoneInStagePixels() {
        val state = XboxWaveState
        state.texts.clear()
        state.texts[1] = "labels" to Rect(110f, 200f, 200f, 250f)
        state.texts[2] = "labels" to Rect(400f, 205f, 500f, 260f)
        state.texts[3] = Any() to Rect(130f, 60f, 330f, 100f)
        val zones = state.zones(Offset(10f, 0f), k = .5f)
        state.texts.clear()
        assertEquals(2, zones.size)
        assertEquals("top to bottom", Rect(240f, 120f, 648f, 204f), zones[0])
        assertEquals(Rect(192f, 396f, 984f, 528f), zones[1])
    }
}
