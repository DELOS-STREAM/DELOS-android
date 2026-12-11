package com.limelight.ps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetAddress
import java.util.Base64
import kotlin.concurrent.thread

/** The LAN route and the session id wait that internet play shares with it (PsRoute.kt). */
@RunWith(RobolectricTestRunner::class)
class PsRouteTest {
    private val sessionPayload = byteArrayOf(0x4A) + "ABCDEFGHIJKLMNOPQRSTUVWXYZ".toByteArray()

    @Test fun sessionIdArrivingDuringTheWaitIsReturned() {
        val w = PsSessionIdWait(internet = false)
        thread { Thread.sleep(50); w.onMessage(PsCtrl.SESSION_ID, sessionPayload) }
        assertEquals("ABCDEFGHIJKLMNOPQRSTUVWXYZ", w.await(5_000, shortenOnLogin = true))
        // Already there: no wait
        assertEquals("ABCDEFGHIJKLMNOPQRSTUVWXYZ", w.await(5_000, shortenOnLogin = false))
    }

    @Test fun noSessionIdTimesOut() {
        val w = PsSessionIdWait(internet = false)
        w.onMessage(PsCtrl.LOGIN, byteArrayOf(0))
        val t = System.nanoTime()
        assertNull(w.await(150, shortenOnLogin = true))
        assertTrue((System.nanoTime() - t) / 1_000_000 >= 140)
    }

    @Test fun aSuccessfulInternetLoginShortensOnlyTheFirstWait() {
        val w = PsSessionIdWait(internet = true, afterLoginMs = 100)
        w.onMessage(PsCtrl.LOGIN, byteArrayOf(0))
        var t = System.nanoTime()
        assertNull(w.await(10_000, shortenOnLogin = true))
        assertTrue((System.nanoTime() - t) / 1_000_000 < 2_000)
        t = System.nanoTime()
        assertNull(w.await(200, shortenOnLogin = false))
        assertTrue((System.nanoTime() - t) / 1_000_000 >= 190)
    }

    @Test fun aFailedLoginOrAnotherMessageDoesNotShorten() {
        val w = PsSessionIdWait(internet = true, afterLoginMs = 10)
        w.onMessage(PsCtrl.LOGIN, byteArrayOf(1))
        w.onMessage(PsCtrl.LOGIN, ByteArray(0))
        w.onMessage(PsCtrl.HEARTBEAT_REQ, ByteArray(0))
        val t = System.nanoTime()
        assertNull(w.await(150, shortenOnLogin = true))
        assertTrue((System.nanoTime() - t) / 1_000_000 >= 140)
    }

    @Test fun ownSessionIdIsSecondsThenBase64Of48Bytes() {
        val id = PsSessionIdWait.ownSessionId()
        val digits = id.takeWhile { it.isDigit() }
        assertTrue(digits.isNotEmpty())
        assertEquals(48, Base64.getDecoder().decode(id.substring(digits.length)).size)
        assertTrue(id.length in 24..78)
        assertNotEquals(id, PsSessionIdWait.ownSessionId())
    }

    @Test fun theLanRouteIsTheTcpPathWithItsRetries() {
        val console = PsRegisteredConsole(PsTarget.PS5_1, "0123abcd".toByteArray(), ByteArray(16), ByteArray(6), null, null)
        val r = PsLanRoute(InetAddress.getLoopbackAddress(), console, ctrlTries = 4)
        r.open()
        assertEquals(4, r.ctrlTries)
        assertEquals(PsTarget.PS5_1, r.target)
        assertFalse(r.lateSessionId)
        assertNull(r.openData())
        assertNull(r.failedStage(Exception("x")))
        r.ctrl(PsCodec.HEVC).close()
        r.onCtrlMessage(PsCtrl.SESSION_ID, sessionPayload)
        r.beforeStream()
        r.close()
    }
}
