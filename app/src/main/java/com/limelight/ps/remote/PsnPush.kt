package com.limelight.ps.remote

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.limelight.ps.PsException
import com.limelight.ps.PsLog
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

/** One push notification (9.4): its `dataType` and the whole JSON. */
class PsnNotification(val dataType: String, val json: JsonObject) {
    /** The value at a JSON pointer such as `/body/data/customData1`, as text; null when absent. */
    fun text(pointer: String): String? = at(pointer)?.takeIf { it.isJsonPrimitive }?.asString

    fun at(pointer: String): JsonElement? {
        var e: JsonElement = json
        for (part in pointer.trim('/').split('/')) {
            e = when {
                e.isJsonObject -> e.asJsonObject.get(part) ?: return null
                e.isJsonArray -> part.toIntOrNull()?.let { i -> e.asJsonArray.takeIf { i < it.size() }?.get(i) } ?: return null
                else -> return null
            }
        }
        return e
    }

    companion object {
        const val SESSION_CREATED = "psn:sessionManager:sys:remotePlaySession:created"
        const val MEMBER_CREATED = "psn:sessionManager:sys:rps:members:created"
        const val CUSTOM_DATA1 = "psn:sessionManager:sys:rps:customData1:updated"
        const val SESSION_MESSAGE = "psn:sessionManager:sys:rps:sessionMessage:created"
        const val MEMBER_DELETED = "psn:sessionManager:sys:rps:members:deleted"
        const val SESSION_DELETED = "psn:sessionManager:sys:remotePlaySession:deleted"

        fun parse(text: String): PsnNotification? = runCatching {
            val o = JsonParser.parseString(text).asJsonObject
            PsnNotification(o.get("dataType").asString, o)
        }.getOrNull()
    }
}

/**
 * The notifications queue behind the push WebSocket (9.4 step 5) and the signalling over it (9.6): steps wait for the kinds they
 * need; console OFFERs and ACCEPTs get their RESULT as they arrive, re-sends included, and re-sends are not handed out twice.
 * [sendMessage] sends a session message through PSN.
 */
open class PsnNotifications(private val sendMessage: (PsnSessionMessage) -> Unit) : PsnSignal {
    private val lock = Object()
    private val queue = ArrayList<PsnNotification>()
    private val messages = ArrayList<PsnSessionMessage>()
    private val seen = HashSet<String>()
    @Volatile private var failure: String? = null
    @Volatile private var logged = 0

    fun deliver(text: String) {
        val n = PsnNotification.parse(text) ?: return
        // Kinds only (no ids, no bodies), bounded: which notifications came is what a failed wait needs (rule K5)
        if (logged++ < LOG_LINES) PsLog.i(TAG, "notification ${n.dataType.substringAfter("sys:")}")
        if (n.dataType == PsnNotification.SESSION_MESSAGE) {
            val m = n.text("/body/data/sessionMessage/payload")?.let(PsnSessionMessage::parse) ?: return
            if (m.action == PsnSessionMessage.OFFER || m.action == PsnSessionMessage.ACCEPT) {
                runCatching { sendMessage(PsnSessionMessage(PsnSessionMessage.RESULT, m.reqId)) }.onFailure { PsLog.w(TAG, "RESULT", it) }
                if (!seen.add("${m.action}/${m.reqId}/${m.sid}")) return
            }
            synchronized(lock) { messages += m; lock.notifyAll() }
            return
        }
        synchronized(lock) { queue += n; lock.notifyAll() }
    }

    /** The push connection failed: every waiting step fails too. */
    fun fail(reason: String) = synchronized(lock) { failure = reason; lock.notifyAll() }

    /** A new push connection is being made: an earlier one's failure no longer counts. */
    fun reset() = synchronized(lock) { failure = null }

    private fun <T> take(list: MutableList<T>, timeoutMs: Long, what: String, wanted: (T) -> Boolean): T = synchronized(lock) {
        val until = System.currentTimeMillis() + timeoutMs
        while (true) {
            val i = list.indexOfFirst(wanted)
            if (i >= 0) return list.removeAt(i)
            failure?.let { throw PsException("PSN push: $it") }
            val left = until - System.currentTimeMillis()
            if (left <= 0) {
                PsLog.i(TAG, "waited ${timeoutMs / 1000} s for $what; queued: ${queue.map { it.dataType.substringAfter("sys:") }}")
                throw PsException("PSN: no $what in time")
            }
            lock.wait(left)
        }
        @Suppress("UNREACHABLE_CODE") throw IllegalStateException()
    }

    /** The first notification of [dataType] that [wanted] accepts, taken out of the queue. */
    fun await(dataType: String, timeoutMs: Long, what: String, wanted: (PsnNotification) -> Boolean = { true }): PsnNotification =
        take(queue, timeoutMs, what) { it.dataType == dataType && wanted(it) }

    override fun send(message: PsnSessionMessage) = sendMessage(message)

    override fun await(timeoutMs: Long, what: String, wanted: (PsnSessionMessage) -> Boolean): PsnSessionMessage = take(messages, timeoutMs, what, wanted)

    companion object {
        private const val TAG = "PsnPush"
        private const val LOG_LINES = 40
    }
}

/** The push WebSocket (9.4 step 2): every frame goes to [notifications]. */
class PsnPush(private val notifications: PsnNotifications) : AutoCloseable {
    @Volatile private var socket: WebSocket? = null
    private val opened = Object()
    @Volatile private var open = false

    /** Opens `wss://[fqdn]/np/pushNotification` and waits for the handshake. */
    fun connect(fqdn: String, token: String, client: OkHttpClient = DEFAULT_CLIENT, url: String = "wss://$fqdn/np/pushNotification") {
        val request = Request.Builder().url(url)
            .header("Authorization", "Bearer $token")
            .header("Sec-WebSocket-Protocol", "np-pushpacket")
            .header("User-Agent", "WebSocket++/0.8.2")
            .header("X-PSN-APP-TYPE", "REMOTE_PLAY")
            .header("X-PSN-APP-VER", "RemotePlay/1.0")
            .header("X-PSN-KEEP-ALIVE-STATUS-TYPE", "3")
            .header("X-PSN-OS-VER", "Windows/10.0")
            .header("X-PSN-PROTOCOL-VERSION", "2.1")
            .header("X-PSN-RECONNECTION", "false")
            .build()
        var error: String? = null
        notifications.reset()
        open = false
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                PsLog.i(TAG, "push open (HTTP ${response.code}, protocol ${response.header("Sec-WebSocket-Protocol")})")
                synchronized(opened) { open = true; opened.notifyAll() }
            }
            override fun onMessage(webSocket: WebSocket, text: String) = notifications.deliver(text)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = notifications.deliver(bytes.utf8())
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (webSocket === socket) notifications.fail("closed ($code)") }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                PsLog.w(TAG, "push failure (HTTP ${response?.code})", t)
                synchronized(opened) { error = listOfNotNull(response?.code?.let { "HTTP $it" }, t.javaClass.simpleName, t.message).joinToString(" "); opened.notifyAll() }
                if (webSocket === socket) notifications.fail(t.message ?: "failure")
            }
        })
        synchronized(opened) {
            val until = System.currentTimeMillis() + OPEN_MS
            while (!open && error == null) {
                val left = until - System.currentTimeMillis()
                if (left <= 0) break
                opened.wait(left)
            }
        }
        if (!open) { close(); throw PsException("PSN push: ${error ?: "no answer in ${OPEN_MS / 1000} s"}") }
    }

    override fun close() { runCatching { socket?.close(1000, null) }; socket = null }

    companion object {
        private const val TAG = "PsnPush"
        private const val OPEN_MS = 20_000L
        /**
         * No WebSocket pings: OkHttp fails the socket as soon as one pong is late, and PSN's push server answers late on a mobile
         * link (first field test, 4G: "didn't receive pong within 10000ms"). The socket lives only while a session is set up and
         * left; the server keeps it alive itself (X-PSN-KEEP-ALIVE-STATUS-TYPE).
         */
        val DEFAULT_CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder().readTimeout(0, TimeUnit.SECONDS).build()
        }
    }
}
