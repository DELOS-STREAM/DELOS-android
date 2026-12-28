package com.limelight.xbox

/** What a video stream says of itself in its parameter set or sequence header. The colours are the code points of ITU-T H.273; 2: not stated. */
internal data class XboxStreamHeader(
    val codec: String, val profile: Int, val level: Int, val width: Int, val height: Int, val bitDepth: Int,
    val primaries: Int = UNSTATED, val transfer: Int = UNSTATED,
) {
    /** PQ (SMPTE ST 2084) or HLG. */
    val hdr: Boolean get() = transfer == PQ || transfer == HLG

    override fun toString() = "$codec profile $profile level $level, $width × $height, $bitDepth bit, primaries $primaries, transfer $transfer"

    companion object {
        const val UNSTATED = 2
        const val PQ = 16
        const val HLG = 18
    }
}

/**
 * Finds the header in the first bytes of RTP payloads of H.264 (RFC 6184; ITU-T H.264 7.3.2.1, E.1.1), H.265 (RFC 7798; ITU-T H.265 7.3.2.2,
 * E.2.1) and AV1 (AOM's RTP payload format; AV1 5.5.1). Null when a payload holds none, or not all of it.
 */
internal object XboxCodecs {
    const val H264 = "H264"
    const val H265 = "H265"
    const val AV1 = "AV1"

    fun header(codec: String, payload: ByteArray): XboxStreamHeader? = try {
        when (codec) {
            H264 -> h264(payload)
            H265 -> h265(payload)
            AV1 -> av1(payload)
            else -> null
        }
    } catch (_: IndexOutOfBoundsException) {
        null
    }

    private fun ByteArray.u8(at: Int) = this[at].toInt() and 0xFF
    private fun ByteArray.u16(at: Int) = u8(at) shl 8 or u8(at + 1)

    /** The units of an aggregation packet from [from] on, each behind its 16 bit size. */
    private fun aggregated(payload: ByteArray, from: Int): List<ByteArray> = buildList {
        var at = from
        while (at + 2 <= payload.size) {
            val end = at + 2 + payload.u16(at)
            if (end > payload.size) break
            add(payload.copyOfRange(at + 2, end))
            at = end
        }
    }

    private class Bits(private val data: ByteArray) {
        private var at = 0
        val left: Int get() = data.size * 8 - at
        fun bit(): Int = (data[at shr 3].toInt() shr (7 - (at and 7)) and 1).also { at++ }
        fun flag() = bit() == 1
        fun bits(count: Int): Int { var value = 0; repeat(count) { value = value shl 1 or bit() }; return value }
        fun skip(count: Int) { at += count }
        fun ue(): Int {
            var zeros = 0
            while (!flag()) if (++zeros > 31) throw IndexOutOfBoundsException()
            return (1 shl zeros) - 1 + bits(zeros)
        }
        fun se(): Int = ue().let { if (it and 1 == 1) (it + 1) / 2 else -it / 2 }
    }

    /** The bits of a NAL unit after its header, without the emulation prevention bytes. */
    private fun unit(nal: ByteArray, header: Int): Bits {
        val out = java.io.ByteArrayOutputStream(nal.size)
        var zeros = 0
        for (i in header until nal.size) {
            val value = nal.u8(i)
            if (zeros >= 2 && value == 3) { zeros = 0; continue }
            zeros = if (value == 0) zeros + 1 else 0
            out.write(value)
        }
        return Bits(out.toByteArray())
    }

    /** The start of the usability information, as far as the colours: primaries and transfer. The same in H.264 and H.265. */
    private fun colours(b: Bits): Pair<Int, Int> {
        if (b.flag() && b.bits(8) == 255) b.skip(32) // aspect ratio
        if (b.flag()) b.skip(1) // overscan
        if (!b.flag()) return XboxStreamHeader.UNSTATED to XboxStreamHeader.UNSTATED
        b.skip(4) // video format, full range
        return if (b.flag()) b.bits(8) to b.bits(8) else XboxStreamHeader.UNSTATED to XboxStreamHeader.UNSTATED
    }

    // ---- H.264 ----

    private fun h264(payload: ByteArray): XboxStreamHeader? = when (payload.u8(0) and 0x1F) {
        7 -> h264Sps(payload)
        24 -> aggregated(payload, 1).firstOrNull { it.isNotEmpty() && it.u8(0) and 0x1F == 7 }?.let(::h264Sps)
        else -> null
    }

    private val H264_WITH_CHROMA = setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)

    private fun h264Sps(nal: ByteArray): XboxStreamHeader {
        val b = unit(nal, 1)
        val profile = b.bits(8)
        b.skip(8)
        val level = b.bits(8)
        b.ue()
        var chroma = 1
        var depth = 8
        if (profile in H264_WITH_CHROMA) {
            chroma = b.ue()
            if (chroma == 3) b.skip(1)
            depth = 8 + b.ue()
            b.ue()
            b.skip(1)
            if (b.flag()) for (i in 0 until if (chroma == 3) 12 else 8) if (b.flag()) h264ScalingList(b, if (i < 6) 16 else 64)
        }
        b.ue()
        when (b.ue()) { // picture order count type
            0 -> b.ue()
            1 -> { b.skip(1); b.se(); b.se(); repeat(b.ue()) { b.se() } }
        }
        b.ue()
        b.skip(1)
        val wide = (b.ue() + 1) * 16
        val units = b.ue() + 1
        val fields = if (b.flag()) 1 else 2.also { b.skip(1) }
        b.skip(1)
        var width = wide
        var height = units * 16 * fields
        if (b.flag()) {
            val x = if (chroma == 1 || chroma == 2) 2 else 1
            val y = (if (chroma == 1) 2 else 1) * fields
            width -= x * (b.ue() + b.ue())
            height -= y * (b.ue() + b.ue())
        }
        val (primaries, transfer) = if (b.flag()) colours(b) else XboxStreamHeader.UNSTATED to XboxStreamHeader.UNSTATED
        return XboxStreamHeader(H264, profile, level, width, height, depth, primaries, transfer)
    }

    private fun h264ScalingList(b: Bits, size: Int) {
        var last = 8
        var next = 8
        repeat(size) {
            if (next != 0) next = last + b.se() and 0xFF
            if (next != 0) last = next
        }
    }

    // ---- H.265 ----

    private fun h265(payload: ByteArray): XboxStreamHeader? = when (payload.u8(0) shr 1 and 0x3F) {
        33 -> h265Sps(payload)
        48 -> aggregated(payload, 2).firstOrNull { it.isNotEmpty() && it.u8(0) shr 1 and 0x3F == 33 }?.let(::h265Sps)
        else -> null
    }

    private fun h265Sps(nal: ByteArray): XboxStreamHeader {
        val b = unit(nal, 2)
        b.skip(4)
        val layers = b.bits(3) // less one
        b.skip(1 + 3)
        val profile = b.bits(5)
        b.skip(32 + 48)
        val level = b.bits(8)
        val present = List(layers) { b.flag() to b.flag() }
        if (layers > 0) b.skip(2 * (8 - layers))
        present.forEach { (hasProfile, hasLevel) -> b.skip((if (hasProfile) 88 else 0) + if (hasLevel) 8 else 0) }
        b.ue()
        val chroma = b.ue()
        if (chroma == 3) b.skip(1)
        var width = b.ue()
        var height = b.ue()
        if (b.flag()) {
            width -= (if (chroma == 1 || chroma == 2) 2 else 1) * (b.ue() + b.ue())
            height -= (if (chroma == 1) 2 else 1) * (b.ue() + b.ue())
        }
        val depth = 8 + b.ue()
        b.ue()
        val orderBits = b.ue() + 4
        repeat(if (b.flag()) layers + 1 else 1) { b.ue(); b.ue(); b.ue() }
        repeat(6) { b.ue() }
        if (b.flag() && b.flag()) h265ScalingLists(b)
        b.skip(2)
        if (b.flag()) { b.skip(8); b.ue(); b.ue(); b.skip(1) }
        h265ReferenceSets(b)
        if (b.flag()) repeat(b.ue()) { b.skip(orderBits + 1) }
        b.skip(2)
        val (primaries, transfer) = if (b.flag()) colours(b) else XboxStreamHeader.UNSTATED to XboxStreamHeader.UNSTATED
        return XboxStreamHeader(H265, profile, level, width, height, depth, primaries, transfer)
    }

    private fun h265ScalingLists(b: Bits) {
        for (size in 0..3) for (matrix in 0 until 6 step if (size == 3) 3 else 1) {
            if (!b.flag()) { b.ue(); continue }
            if (size > 1) b.se()
            repeat(minOf(64, 1 shl (4 + 2 * size))) { b.se() }
        }
    }

    private fun h265ReferenceSets(b: Bits) {
        var pictures = 0 // of the set before
        for (i in 0 until b.ue()) {
            if (i > 0 && b.flag()) {
                b.skip(1)
                b.ue()
                // A picture stays when it is used, or when it says so itself
                pictures = (0..pictures).count { b.flag() || b.flag() }
            } else {
                pictures = b.ue() + b.ue()
                repeat(pictures) { b.ue(); b.skip(1) }
            }
        }
    }

    // ---- AV1 ----

    private fun av1(payload: ByteArray): XboxStreamHeader? {
        val counted = payload.u8(0) shr 4 and 3 // elements, the last without its size; 0: every one has it
        var at = 1
        var index = 0
        var continued = payload.u8(0) and 0x80 != 0
        while (at < payload.size) {
            index++
            var end = payload.size
            if (counted == 0 || index < counted) {
                val (size, next) = leb128(payload, at)
                at = next
                end = at + size
            }
            // One cut off by the end of what was kept is of no use, but the header stands at the start
            if (!continued) av1Unit(payload.copyOfRange(at, minOf(end, payload.size)))?.let { return it }
            continued = false
            if (index == counted) break
            at = end
        }
        return null
    }

    private fun leb128(data: ByteArray, from: Int): Pair<Int, Int> {
        var value = 0
        for (i in 0 until 5) {
            val byte = data.u8(from + i)
            value = value or (byte and 0x7F shl 7 * i)
            if (byte and 0x80 == 0) return value to from + i + 1
        }
        throw IndexOutOfBoundsException()
    }

    private fun av1Unit(unit: ByteArray): XboxStreamHeader? {
        if (unit.isEmpty() || unit.u8(0) shr 3 and 0xF != 1) return null
        var at = if (unit.u8(0) and 4 != 0) 2 else 1
        if (unit.u8(0) and 2 != 0) at = leb128(unit, at).second
        val b = Bits(unit.copyOfRange(at, unit.size))
        val profile = b.bits(3)
        b.skip(1)
        val reduced = b.flag()
        var level = 0
        if (reduced) level = b.bits(5) else {
            var delayBits = 0
            if (b.flag()) {
                b.skip(64)
                if (b.flag()) b.ue()
                if (b.flag()) { delayBits = b.bits(5) + 1; b.skip(32 + 5 + 5) }
            }
            val display = b.flag()
            for (i in 0..b.bits(5)) {
                b.skip(12)
                val own = b.bits(5)
                if (i == 0) level = own
                if (own > 7) b.skip(1)
                if (delayBits > 0 && b.flag()) b.skip(2 * delayBits + 1)
                if (display && b.flag()) b.skip(4)
            }
        }
        val widthBits = b.bits(4) + 1
        val heightBits = b.bits(4) + 1
        val width = b.bits(widthBits) + 1
        val height = b.bits(heightBits) + 1
        if (!reduced && b.flag()) b.skip(7)
        b.skip(3)
        if (!reduced) {
            b.skip(4)
            val order = b.flag()
            if (order) b.skip(2)
            val screenContent = if (b.flag()) 2 else b.bit()
            if (screenContent > 0 && !b.flag()) b.skip(1)
            if (order) b.skip(3)
        }
        b.skip(3)
        val high = b.flag()
        val depth = if (!high) 8 else if (profile == 2 && b.flag()) 12 else 10
        if (profile != 1) b.skip(1)
        val (primaries, transfer) = if (b.flag()) b.bits(8) to b.bits(8) else XboxStreamHeader.UNSTATED to XboxStreamHeader.UNSTATED
        return XboxStreamHeader(AV1, profile, level, width, height, depth, primaries, transfer)
    }
}

/** What came by payload type, and the first header of each codec. Fed with every packet that is no sound. */
internal class XboxPacketCounts(offer: XboxOfferProfile) {
    /** Payload type → codec, "rtx" for repeated packets. The console sends with the numbers of the offer. */
    private val names = offer.formats.flatMap { f -> listOfNotNull(f.payload to f.codec, f.retransmission?.let { it to RTX }) }.toMap()
    private val counts = sortedMapOf<Int, Int>()
    private val ends = HashMap<String, Int>()
    private val headers = LinkedHashMap<String, XboxStreamHeader>()

    fun add(packet: XboxEvent.Packet) {
        counts[packet.type] = (counts[packet.type] ?: 0) + 1
        val codec = names[packet.type]?.takeIf { it != RTX } ?: return
        if (packet.marker) ends[codec] = (ends[codec] ?: 0) + 1
        XboxCodecs.header(codec, packet.head)?.let { headers[codec] = it }
    }

    /** The codec most packets came in; null when none did. */
    val codec: String? get() = counts.entries.filter { (type, _) -> names[type].let { it != null && it != RTX } }.groupBy({ names.getValue(it.key) }, { it.value })
        .maxByOrNull { it.value.sum() }?.key

    /** The newest header of [codec]. */
    val header: XboxStreamHeader? get() = codec?.let(headers::get)
    /** Pictures whose last packet came. */
    val pictures: Int get() = codec?.let(ends::get) ?: 0

    fun line(): String = "Packets by payload type: " +
        counts.entries.joinToString(", ") { (type, n) -> "$type ${names[type] ?: "unknown"} $n" }.ifEmpty { "none" } +
        headers.values.joinToString("") { "; $it" }

    private companion object { const val RTX = "rtx" }
}
