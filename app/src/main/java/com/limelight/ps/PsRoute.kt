package com.limelight.ps

import com.limelight.shell.platform.Context
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * How a session reaches the console: on the local network ([PsLanRoute]) or, on Android, over the internet through PSN
 * (ps/remote, docs/research/ps-remote-play-internet.md). PsConnection runs the same steps on both; a route only says how the
 * console is woken and reached, and the internet route reports its numbered steps.
 */
interface PsRoute : AutoCloseable {
    /** The console's address for ctrl, Senkusha and the stream. */
    val address: InetAddress
    /** The target the session is made for (the registration's). */
    val target: PsTarget
    /** How many times ctrl is opened before giving up. */
    val ctrlTries: Int
    /** Whether the console may send its session id only after [openData] (spec 9.11). */
    val lateSessionId: Boolean

    /** Prepares the route (the internet route makes its PSN session, holes and registration here). Blocking. */
    fun open()
    /** Wakes or prepares the console, then gives the ctrl session for [codec] (not opened yet). */
    fun ctrl(codec: PsCodec): PsCtrl
    /** After a ctrl try failed, before the next one. */
    fun ctrlFailed()
    /** Every ctrl message the console sends. */
    fun onCtrlMessage(type: Int, payload: ByteArray)
    /** The socket Senkusha and the stream use, already connected to the console; null for their own sockets. */
    fun openData(): DatagramSocket?
    /** Right before the stream starts. */
    fun beforeStream()
    /** The failure detail for the result screen, or null for the usual stage. */
    fun failedStage(e: Exception): String?
}

/** The local network: wake by UDP, ctrl over TCP 9295, retried 2 s apart while a console in rest mode wakes. */
internal class PsLanRoute(override val address: InetAddress, private val console: PsRegisteredConsole, override val ctrlTries: Int) : PsRoute {
    override val target: PsTarget get() = console.target
    override val lateSessionId: Boolean get() = false

    override fun ctrl(codec: PsCodec): PsCtrl {
        try { PsDiscovery.wake(address, console.target.ps5, console.registKey) }
        catch (e: Exception) { PsLog.w(TAG, "wake ${address.hostAddress}", e) }
        return PsCtrl(address, PORT, console, codec)
    }

    override fun open() = Unit
    override fun ctrlFailed() = Thread.sleep(RETRY_MS)
    override fun onCtrlMessage(type: Int, payload: ByteArray) = Unit
    override fun openData(): DatagramSocket? = null
    override fun beforeStream() = Unit
    override fun failedStage(e: Exception): String? = null
    override fun close() = Unit

    companion object {
        private const val TAG = "PsConnection"
        private const val PORT = 9295
        private const val RETRY_MS = 2000L
    }
}

/**
 * The internet route, when the platform has one: Android registers it at start (ps/remote); DELOS for Linux has none. Given the
 * console, a callback for the loader line of each step and one for a notice, it makes the route (not opened yet), or returns null
 * when internet play cannot be tried (no PSN sign-in; the notice says so).
 */
object PsRoutes {
    @Volatile var internet: ((Context, com.limelight.shell.ps.PsConsole, (String) -> Unit, (String) -> Unit) -> PsRoute?)? = null
}

/**
 * The console's session id as ctrl delivers it. Over the internet ([internet]) the console answers ctrl with LOGIN and may send
 * SESSION_ID only once the data hole exists (field test 2026-12-11, spec 9.11): a successful LOGIN can shorten the first wait.
 */
internal class PsSessionIdWait(private val internet: Boolean, private val afterLoginMs: Long = AFTER_LOGIN_MS) {
    private val lock = Object()
    @Volatile var sessionId: String? = null
        private set
    private var loggedInAtNs = 0L

    /** Every ctrl message. */
    fun onMessage(type: Int, payload: ByteArray) {
        if (type == PsCtrl.SESSION_ID) synchronized(lock) { sessionId = PsCtrl.sessionId(payload); lock.notifyAll() }
        if (internet && type == PsCtrl.LOGIN && payload.firstOrNull()?.toInt() == 0) synchronized(lock) { loggedInAtNs = System.nanoTime(); lock.notifyAll() }
    }

    /** Waits up to [ms] for the id; with [shortenOnLogin], at most [afterLoginMs] after a successful LOGIN. */
    fun await(ms: Long, shortenOnLogin: Boolean): String? {
        val until = System.nanoTime() + ms * 1_000_000L
        synchronized(lock) {
            while (sessionId == null) {
                val deadline = if (shortenOnLogin && loggedInAtNs != 0L) minOf(until, loggedInAtNs + afterLoginMs * 1_000_000L) else until
                val left = (deadline - System.nanoTime()) / 1_000_000L
                if (left <= 0) break
                lock.wait(left)
            }
            return sessionId
        }
    }

    companion object {
        const val AFTER_LOGIN_MS = 2_000L

        /** A client-made session id (protocol 4.5 fallback): decimal monotonic seconds, then base64 of 48 random bytes. */
        fun ownSessionId(rng: java.security.SecureRandom = java.security.SecureRandom()): String =
            (System.nanoTime() / 1_000_000_000L).toString() + java.util.Base64.getEncoder().encodeToString(ByteArray(48).also(rng::nextBytes))
    }
}
