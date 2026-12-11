package com.limelight.ps.remote

import com.limelight.ps.PsLog
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.SecureRandom

/** STUN Binding (RFC 5389) from a hole's own socket, and the NAT's port allocation (9.7 steps 2 and 3). */
object PsStun {
    private const val MAGIC = 0x2112A442
    private const val BINDING_REQUEST = 0x0001
    private const val BINDING_RESPONSE = 0x0101
    private const val MAPPED_ADDRESS = 0x0001
    private const val XOR_MAPPED_ADDRESS = 0x0020
    private const val TAG = "PsStun"
    private val rng = SecureRandom()

    /** The public servers, in the order the reference tries them (9.7). */
    val SERVERS = listOf(
        "stun.moonlight-stream.org" to 3478,
        "stun.l.google.com" to 19302, "stun1.l.google.com" to 19302, "stun2.l.google.com" to 19302,
        "stun3.l.google.com" to 19302, "stun4.l.google.com" to 19302,
    )

    fun request(transaction: ByteArray): ByteArray =
        ByteBuffer.allocate(20).putShort(BINDING_REQUEST.toShort()).putShort(0).putInt(MAGIC).put(transaction).array()

    /** The mapped IPv4 address of a Binding success response for [transaction], or null. */
    fun parse(packet: ByteArray, length: Int, transaction: ByteArray): InetSocketAddress? {
        if (length < 20) return null
        val b = ByteBuffer.wrap(packet, 0, length)
        if (b.short.toInt() and 0xFFFF != BINDING_RESPONSE) return null
        val size = b.short.toInt() and 0xFFFF
        if (b.int != MAGIC) return null
        val id = ByteArray(12).also { b.get(it) }
        if (!id.contentEquals(transaction) || 20 + size > length) return null
        var mapped: InetSocketAddress? = null
        while (b.remaining() >= 4) {
            val type = b.short.toInt() and 0xFFFF
            val len = b.short.toInt() and 0xFFFF
            if (len > b.remaining()) break
            val value = ByteArray(len).also { b.get(it) }
            b.position(b.position() + ((4 - len % 4) % 4).coerceAtMost(b.remaining()))
            if (len < 8 || value[1].toInt() != 0x01) continue // IPv4 only
            val port = ((value[2].toInt() and 0xFF) shl 8) or (value[3].toInt() and 0xFF)
            val ip = value.copyOfRange(4, 8)
            when (type) {
                XOR_MAPPED_ADDRESS -> {
                    val cookie = ByteBuffer.allocate(4).putInt(MAGIC).array()
                    val x = ByteArray(4) { (ip[it].toInt() xor cookie[it].toInt()).toByte() }
                    return InetSocketAddress(InetAddress.getByAddress(x), port xor (MAGIC ushr 16))
                }
                MAPPED_ADDRESS -> if (mapped == null) mapped = InetSocketAddress(InetAddress.getByAddress(ip), port)
            }
        }
        return mapped
    }

    /** One Binding from [socket] (unconnected) to [server]; null after [timeoutMs] or on any error. */
    fun query(socket: DatagramSocket, server: InetSocketAddress, timeoutMs: Int = 5000): InetSocketAddress? = try {
        val transaction = ByteArray(12).also { rng.nextBytes(it) }
        val out = request(transaction)
        socket.send(DatagramPacket(out, out.size, server))
        val buf = ByteArray(1500)
        val until = System.currentTimeMillis() + timeoutMs
        var found: InetSocketAddress? = null
        while (found == null) {
            val left = until - System.currentTimeMillis()
            if (left <= 0) break
            socket.soTimeout = left.toInt()
            val p = DatagramPacket(buf, buf.size)
            try { socket.receive(p) } catch (_: SocketTimeoutException) { break }
            found = parse(p.data, p.length, transaction)
        }
        found
    } catch (e: java.io.IOException) {
        PsLog.i(TAG, "STUN: ${e.message}")
        null
    }

    /** Resolves the servers (IPv4 only), skipping those that do not resolve. */
    fun resolve(servers: List<Pair<String, Int>> = SERVERS): List<InetSocketAddress> = servers.mapNotNull { (host, port) ->
        runCatching { InetAddress.getAllByName(host).firstOrNull { it is Inet4Address }?.let { InetSocketAddress(it, port) } }.getOrNull()
    }

    /**
     * The port step of the NAT from the mapped ports of several servers seen from one socket (9.7 step 3): 0 when they are equal
     * (endpoint-independent), the step when it is constant, null when the steps differ (random allocation, not handled).
     */
    fun increment(ports: List<Int>): Int? {
        if (ports.size < 2) return 0
        val steps = ports.zipWithNext { a, b -> b - a }
        return if (steps.all { it == steps[0] }) steps[0] else null
    }

    /** The first answer from [servers]; with [allocation], asks up to four of them and works out the increment too. */
    fun discover(socket: DatagramSocket, servers: List<InetSocketAddress>, allocation: Boolean, timeoutMs: Int = 5000): Pair<InetSocketAddress, Int?>? {
        val mapped = ArrayList<InetSocketAddress>()
        for (s in servers) {
            query(socket, s, timeoutMs)?.let { mapped += it }
            if (mapped.isNotEmpty() && (!allocation || mapped.size >= 4)) break
        }
        if (mapped.isEmpty()) return null
        val inc = if (allocation) increment(mapped.map { it.port }) else 0
        PsLog.i(TAG, "mapped ports ${mapped.map { it.port }}, increment $inc")
        return mapped.last() to inc
    }
}
