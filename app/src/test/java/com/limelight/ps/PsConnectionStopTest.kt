package com.limelight.ps

import androidx.test.core.app.ApplicationProvider
import com.limelight.nvstream.NvConnectionListener
import com.limelight.nvstream.av.audio.AudioRenderer
import com.limelight.nvstream.av.video.VideoDecoderRenderer
import com.limelight.nvstream.jni.MoonBridge
import com.limelight.preferences.PreferenceConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** A PlayStation stream that is left while it is being set up, and what the interface may ask of a running one. No console is needed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], shadows = [com.limelight.shadows.ShadowMoonBridge::class])
class PsConnectionStopTest {
    private val connection = PsConnection(ApplicationProvider.getApplicationContext(), "no-console", PreferenceConfiguration())
    private val calls = CopyOnWriteArrayList<String>()
    private val settingUp = CountDownLatch(1)
    private val goOn = CountDownLatch(1)

    private val decoder = object : VideoDecoderRenderer() {
        override fun setup(format: Int, width: Int, height: Int, redrawRate: Int): Int {
            settingUp.countDown()
            goOn.await(WAIT_S, TimeUnit.SECONDS)
            calls += "setup"
            return 0
        }
        override fun start() { calls += "start" }
        override fun stop() { calls += "stop" }
        override fun cleanup() { calls += "cleanup" }
        override fun submitDecodeUnit(data: ByteArray?, length: Int, type: Int, frame: Int, frameType: Int, latency: Char, receivedUs: Long, completeUs: Long) = MoonBridge.DR_OK
        override fun getCapabilities() = 0
        override fun setHdrMode(enabled: Boolean, hdrMetadata: ByteArray?) {}
    }

    private val listener = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(NvConnectionListener::class.java)) { _, method, _ ->
        calls += method.name
        when (method.returnType) { Boolean::class.javaPrimitiveType -> false; else -> null }
    } as NvConnectionListener

    private fun field(name: String) = PsConnection::class.java.getDeclaredField(name).apply { isAccessible = true }

    @Test fun aStreamLeftWhileItsDecoderIsSetUpLeavesNoDecoderBehind() {
        connection.start(mock(AudioRenderer::class.java), decoder, listener)
        val streamListener = PsConnection::class.java.getDeclaredMethod("streamListener", PsStreamRequest::class.java, Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(connection, PsStreamRequest(), false) as PsStreamListener
        val arrives = thread { streamListener.onStreamInfo(1280, 720, byteArrayOf(0, 0, 0, 1, 0x40, 1), null) }
        assertTrue(settingUp.await(WAIT_S, TimeUnit.SECONDS))
        val leaves = thread { connection.stop() }
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_S)
        while (field("running").getBoolean(connection) && System.nanoTime() < until) Thread.sleep(1)
        goOn.countDown()
        arrives.join(WAIT_S * 1000)
        leaves.join(WAIT_S * 1000)
        assertEquals("$calls", 1, calls.count { it == "cleanup" })
        assertEquals("nothing is started after the decoder was given back: $calls", "cleanup", calls.last { it in setOf("setup", "start", "stop", "cleanup") })
        assertFalse("nobody is told of a stream that was left: $calls", "connectionStarted" in calls)
        assertTrue("a feeder runs on", Thread.getAllStackTraces().keys.none { it.name == "ps-video-feeder" && it.isAlive })
    }

    /** Android ends a TCP write on the interface's thread with an exception, and the console never heard of the change. */
    @Test fun mutingTellsTheConsoleOffTheCallersThreadAndInOrder() {
        val nonce = ByteArray(16) { (it * 3).toByte() }
        val console = PsRegisteredConsole(PsTarget.PS5_1, "0a0b0c0d".toByteArray(), ByteArray(16) { it.toByte() }, ByteArray(6), "PS5", 2)
        val written = LinkedBlockingQueue<Pair<Thread, ByteArray>>()
        val ctrl = PsCtrl(object : PsCtrlTransport {
            override val hostHeader = "console"
            override fun sessionInit(request: ByteArray) = PsHttpResponse(200, mapOf("rp-nonce" to Base64.getEncoder().encodeToString(nonce)), ByteArray(0))
            override fun openCtrl(request: ByteArray) = PsHttpResponse(200, emptyMap(), ByteArray(0))
            override fun write(message: ByteArray) { written += Thread.currentThread() to message }
            override fun read(): ByteArray? = null
            override fun close() {}
        }, console, PsCodec.HEVC).apply { open() }
        val counter = PsCtrl::class.java.getDeclaredField("localCounter").apply { isAccessible = true }.getLong(ctrl)
        field("ctrl").set(connection, ctrl)
        field("microphone").set(connection, PsMicrophone(open = { _, _ -> null }) {})

        repeat(CHANGES) { connection.setMicrophoneMuted(it % 2 == 0) }

        val crypt = RpCrypt.session(PsTarget.PS5_1, nonce, console.morning)
        val states = List(CHANGES) { n ->
            val (thread, message) = written.poll(WAIT_S, TimeUnit.SECONDS) ?: error("change $n was not told")
            assertNotSame(Thread.currentThread(), thread)
            assertEquals(PsCtrl.MIC_TOGGLE, ByteBuffer.wrap(message, 4, 2).short.toInt())
            crypt.decrypt(counter + n, message.copyOfRange(8, message.size))[2].toInt()
        }
        assertEquals("the last change stands: $states", 1, states.last())
        assertFalse(connection.microphoneMuted)
    }

    private companion object {
        const val WAIT_S = 10L
        const val CHANGES = 20
    }
}
