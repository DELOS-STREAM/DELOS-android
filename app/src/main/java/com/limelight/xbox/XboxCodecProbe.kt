package com.limelight.xbox

/** One offer of the codec test: [wanted] is what it is about, the rest of [offer] is only there to be fallen back on. */
internal enum class XboxCodecVariant(val label: String, val offer: XboxOfferProfile, val wanted: String, val declared: Boolean = false) {
    DECLARED_HEVC_FIRST("HEVC declared, else H.264", XboxOfferProfile.HEVC_FIRST, XboxCodecs.H265, declared = true),
    DECLARED_HEVC_ONLY("HEVC declared, HEVC only", XboxOfferProfile.HEVC_ONLY, XboxCodecs.H265, declared = true),
    HEVC_ONLY("HEVC only", XboxOfferProfile.HEVC_ONLY, XboxCodecs.H265),
    HEVC_FIRST("HEVC, else H.264", XboxOfferProfile.HEVC_FIRST, XboxCodecs.H265),
    AV1_ONLY("AV1 only", XboxOfferProfile.AV1_ONLY, XboxCodecs.AV1),
    AV1_FIRST("AV1, else H.264", XboxOfferProfile.AV1_FIRST, XboxCodecs.AV1),
    H264_HIGH("H.264 High 10 and High, else Main", XboxOfferProfile.H264_HIGH, XboxCodecs.H264);

    val settings get() = XboxStreamSettings(offer = offer, seconds = SECONDS, probe = true, declared = declared)

    companion object {
        const val SECONDS = 10
        /** The first round, on 2026-12-28: the offer alone gets nothing but H.264 Main 8 bit. The second one declares the support as well. */
        val SECOND_ROUND = entries.filter { it.declared }
    }
}

/** What one variant showed. A codec counts as accepted only when packets of it came: a name in the answer proves nothing. */
internal class XboxCodecResult(val variant: XboxCodecVariant, val report: XboxReport) {
    private val packets = report.packets!!
    private val header = packets.header

    /** H.264 is what the console always sends: a higher profile is what this variant asks for. */
    private val came = packets.codec == variant.wanted && (variant.wanted != XboxCodecs.H264 || (header?.profile ?: 0) >= 100)

    /** Whether the way to the next variant is open; otherwise why the whole test has to stop. */
    val stop: String? = report.failure?.let { e ->
        val aboutTheOffer = e.step == "offer" || e.step == "answer"
        when {
            e.status == 401 || e.status == 403 || e.status == 429 -> "${e.failure.sentence} (HTTP ${e.status})"
            aboutTheOffer && e.failure in OFFER_REFUSED -> null
            e.failure == XboxFailure.ENDED_BY_SERVICE && e.code != "KickByNewSession" || e.failure in CONNECTION -> null
            else -> e.failure.sentence
        }
    }

    /** One plain line for the screen. */
    fun line(): String = "${variant.label}: " + when {
        came -> "accepted. ${stream()}"
        packets.codec != null -> "refused. The console sent this instead: ${stream()}"
        report.failure?.let { it.step == "offer" || it.step == "answer" } == true -> "refused (${report.failure!!.let { it.code ?: it.failure.name }})"
        report.failure != null -> "not finished (${report.failure!!.failure.sentence})"
        else -> "connected, but no picture"
    }

    private fun stream() = listOfNotNull(name(packets.codec!!), header?.let { "${it.width} × ${it.height}" }, header?.let { "${it.bitDepth} bit" },
        header?.let { "HDR ${if (it.hdr) "yes" else "no"}" } ?: "header not seen, so size, bits and HDR are unknown").joinToString(", ")

    private fun name(codec: String) = when (codec) {
        XboxCodecs.H264 -> "H.264" + when (header?.profile) { null -> ""; 77 -> " Main"; 100 -> " High"; 110 -> " High 10"; 66 -> " Baseline"; else -> " profile ${header.profile}" }
        XboxCodecs.H265 -> "HEVC" + when (header?.profile) { null -> ""; 1 -> " Main"; 2 -> " Main10"; else -> " profile ${header.profile}" }
        else -> codec
    }

    private companion object {
        val OFFER_REFUSED = setOf(XboxFailure.REFUSED, XboxFailure.UNREADABLE, XboxFailure.TIMED_OUT)
        val CONNECTION = setOf(XboxFailure.NO_PATH, XboxFailure.NOT_SECURED, XboxFailure.CONNECTION_LOST)
    }
}

/**
 * Asks the console which codecs it sends: one short session per [XboxCodecVariant], each ended before the next, with a pause between them. Only
 * offers of the normal handshake; nothing is tried twice. The series stops at the first problem that is not about the offer. Blocking.
 */
internal class XboxCodecProbe(private val light: XboxFirstLight, private val clock: XboxClock, private val log: XboxLog) {
    interface Listener {
        fun variant(variant: XboxCodecVariant, seconds: Long, results: List<XboxCodecResult>)
    }

    class Outcome(val results: List<XboxCodecResult>, val seconds: Long, val stopped: String?)

    fun run(console: XboxConsole, variants: List<XboxCodecVariant>, locale: String, timezoneOffsetMinutes: Int, listener: Listener): Outcome {
        val results = ArrayList<XboxCodecResult>()
        val startedAt = clock.now()
        fun seconds() = (clock.now() - startedAt) / 1000
        var stopped: String? = null
        for (variant in variants) {
            try {
                if (results.isNotEmpty()) clock.sleep(PAUSE_MS)
            } catch (e: XboxException) {
                stopped = e.failure.sentence
                break
            }
            listener.variant(variant, seconds(), results.toList())
            val report = light.run(console, "codecs ${variant.name}", variant.settings, locale, timezoneOffsetMinutes, object : XboxRun.Listener {
                override fun stage(stage: XboxStage) {}
                override fun second(second: XboxSecond) {}
            })
            val result = XboxCodecResult(variant, report)
            results += result
            log.line("codecs: ${result.line()}")
            stopped = result.stop
            if (stopped != null) break
        }
        stopped?.let { log.line("codecs: the test stopped: $it") }
        log.line("codecs: ${results.size} of ${variants.size} variants in ${seconds()} s")
        return Outcome(results, seconds(), stopped)
    }

    companion object {
        /** So that the service does not take the sessions for a flood, and the console is done with the last one. */
        const val PAUSE_MS = 10_000L
    }
}
