package com.limelight.xbox

import com.limelight.online.accountHttp
import okhttp3.Request
import java.time.Instant

/**
 * Asks for the plan's play time in the cloud (parts/catalog.md 3.6), for the test screen: the answer is a protocol buffer whose layout is only
 * known from a description. Its times are read by that, and its shape is told as well, in case it differs. Nothing personal is in the lines:
 * texts appear by their length, long numbers not at all.
 */
internal class XboxPlayTimeProbe(private val tokens: XboxTokens, private val log: XboxLog,
                                 private val get: (url: String, headers: Map<String, String>) -> Pair<Int, ByteArray> = ::fetch) {
    fun lines(market: String): List<String> {
        val headers = mapOf("Authorization" to tokens.store().authorization, "Accept" to "application/x-protobuf", "Calling-App-Name" to "Play Xbox",
            "Calling-App-Version" to "1.0", "MS-CV" to "${java.util.UUID.randomUUID().toString().replace("-", "").take(22)}.0")
        val lines = ArrayList<String>()
        // A country the service does not know is refused with 400
        for (country in listOf(market, "US").distinct()) {
            val (status, body) = try {
                get("$URL?market=$country&offering=${XboxOffering.CLOUD.id}", headers)
            } catch (e: java.io.IOException) {
                throw XboxException(if (Thread.currentThread().isInterrupted) XboxFailure.CANCELLED else XboxFailure.NO_NETWORK, "play time")
            }
            if (status == 200) {
                lines += "HTTP 200, ${body.size} bytes"
                lines += read(body)
                break
            }
            lines += "HTTP $status, code ${errorCode(body.decodeToString()) ?: "none"}"
            if (status != 400) break
        }
        return lines.onEach { log.line("play time: $it") }
    }

    companion object {
        private const val URL = "https://contentaccess.exp.xboxservices.com/all/v1"
        private const val DEPTH = 6
        private val KINDS = mapOf(2 to "monthly plan", 3 to "bought", 4 to "with advertisements")
        private val RESETS = mapOf(1L to "never", 2L to "daily", 3L to "weekly", 4L to "monthly")

        private fun fetch(url: String, headers: Map<String, String>): Pair<Int, ByteArray> =
            accountHttp.newCall(Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()).execute().use { it.code to it.body.bytes() }

        /** One field: its [number] with a varint, or the bytes of a text or a message inside. */
        class Field(val number: Int, val value: Long?, val bytes: ByteArray?)

        /** The fields of a message; null when [data] is none. */
        fun fields(data: ByteArray): List<Field>? {
            var at = 0
            fun varint(): Long? {
                var value = 0L
                for (shift in 0 until 70 step 7) {
                    val b = data.getOrNull(at++)?.toLong() ?: return null
                    if (shift < 64) value = value or ((b and 0x7F) shl shift)
                    if (b and 0x80 == 0L) return value
                }
                return null
            }
            val found = ArrayList<Field>()
            while (at < data.size) {
                val key = varint() ?: return null
                val number = (key ushr 3).toInt()
                if (number !in 1..100_000) return null
                val size = when ((key and 7).toInt()) {
                    0 -> { found += Field(number, varint() ?: return null, null); continue }
                    1 -> 8L
                    2 -> varint() ?: return null
                    5 -> 4L
                    else -> return null
                }
                if (size < 0 || size > data.size - at) return null
                found += Field(number, null, data.copyOfRange(at, at + size.toInt()))
                at += size.toInt()
            }
            return found
        }

        fun read(body: ByteArray): List<String> {
            val root = fields(body) ?: return listOf("the answer is no protocol buffer")
            val times = root.filter { it.number == 3 }.mapNotNull { it.bytes?.let(::fields) }
                .flatMap { entry -> entry.filter { it.number == 2 }.mapNotNull { it.bytes?.let(::fields) } }
                .flatMap { data -> data.mapNotNull { f -> KINDS[f.number]?.let { kind -> f.bytes?.let(::fields)?.let { kind to it } } } }
                .map { (kind, time) -> "$kind: ${time(time)}" }
            return times.ifEmpty { listOf("no play time where the description has it") } + "Shape: ${shape(root)}"
        }

        private fun time(fields: List<Field>): String {
            fun number(n: Int) = fields.firstOrNull { it.number == n }?.value
            val program = fields.firstOrNull { it.number == 1 }?.run { value?.toString() ?: XboxLog.code(bytes?.decodeToString()) }
            val updated = number(3)?.let { if (it in 1..99_999_999_999) Instant.ofEpochSecond(it).toString() else "$it" }
            return "program ${program ?: "none"}, ${minutes(number(2))} left of ${minutes(number(4))}, reset ${number(5)?.let { RESETS[it] ?: "$it" } ?: "not stated"}, updated ${updated ?: "not stated"}"
        }

        private fun minutes(seconds: Long?) = when (seconds) {
            null -> "not stated"
            -1L -> "unlimited"
            else -> "${seconds / 60} min"
        }

        /** Field numbers with their plain numbers; what is inside another one in brackets, a text by its length. */
        private fun shape(fields: List<Field>, depth: Int = 0): String = fields.joinToString(" ", "{", "}") { f ->
            "${f.number}=" + when {
                f.value != null -> if (f.value in -1..99_999_999_999) "${f.value}" else "(long)"
                else -> f.bytes!!.takeIf { it.isNotEmpty() && depth < DEPTH }?.let(::fields)?.let { shape(it, depth + 1) } ?: "(${f.bytes.size} bytes)"
            }
        }
    }
}
