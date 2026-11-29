package com.limelight.shell.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CueHapticsTest {
    private val deviceCues = mutableListOf<Cue>()
    private val padA = mutableListOf<Buzz>()
    private val padB = mutableListOf<Buzz>()
    private var pads = listOf(Rumbler { padA += it }, Rumbler { padB += it })
    private val haptics = CueHaptics(device = { deviceCues += it }, controllers = { pads })

    @Test fun `a cue buzzes the device and every controller`() {
        haptics.play(Cue.SELECT)
        assertEquals(listOf(Cue.SELECT), deviceCues)
        assertEquals(1, padA.size)
        assertEquals(1, padB.size)
        assertArrayEquals(longArrayOf(0, 70), padA[0].timings)
        assertArrayEquals(intArrayOf(0, CueHaptics.FULL), padB[0].amplitudes)
    }

    @Test fun `no controller still buzzes the device`() {
        pads = emptyList()
        haptics.play(Cue.MOVE)
        assertEquals(listOf(Cue.MOVE), deviceCues)
    }

    @Test fun `haptics off buzz nothing`() {
        haptics.enabled = false
        Cue.entries.forEach { haptics.play(it) }
        assertTrue(deviceCues.isEmpty())
        assertTrue(padA.isEmpty())
    }

    @Test fun `announcements buzz nothing anywhere`() {
        CueHaptics.NO_HAPTICS.forEach { haptics.play(it) }
        assertTrue(deviceCues.isEmpty())
        assertTrue(padA.isEmpty())
        assertTrue(padB.isEmpty())
    }

    @Test fun `every cue that buzzes has a controller pulse`() {
        Cue.entries.filter { it !in CueHaptics.NO_HAPTICS }.forEach { cue ->
            val buzz = CueHaptics.buzzFor(cue)
            assertNotNull("$cue", buzz)
            assertEquals(buzz!!.timings.size, buzz.amplitudes.size)
        }
    }

    @Test fun `an error is a double pulse`() {
        assertArrayEquals(longArrayOf(0, 60, 80, 60), CueHaptics.buzzFor(Cue.ERROR)!!.timings)
    }
}
