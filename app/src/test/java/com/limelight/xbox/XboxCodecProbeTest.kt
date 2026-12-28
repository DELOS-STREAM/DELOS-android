package com.limelight.xbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The codec test: what a stream says of itself, and a series that is honest about refusals and stops when it should. */
class XboxCodecProbeTest {
    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // Parameter sets of x264, x265 and SVT-AV1 for 2560 × 1440
    private val hevcHdr = "420101022000000300900000030000030096a001402005a1365959a49395e02d424402410000030001000003003c08"
    private val hevcSdr = "420101016000000300900000030000030096a001402005a165959a4932bc05a020000003002000000781"
    private val high10 = "676e0033a6cd9402800b5b016a02020480000003008000003c078c18cb"
    private val main = "674d4033da00a002d6c044000003000400000301e23c60ca80"
    private val av1 = "08020000629753ff67c6af9d09100904"

    @Test fun theHeaderTellsSizeBitsAndColours() {
        assertEquals(XboxStreamHeader(XboxCodecs.H265, 2, 150, 2560, 1440, 10, 9, 16), XboxCodecs.header(XboxCodecs.H265, bytes(hevcHdr)))
        assertEquals(XboxStreamHeader(XboxCodecs.H265, 1, 150, 2560, 1440, 8), XboxCodecs.header(XboxCodecs.H265, bytes(hevcSdr)))
        assertEquals(XboxStreamHeader(XboxCodecs.H264, 110, 51, 2560, 1440, 10, 1, 1), XboxCodecs.header(XboxCodecs.H264, bytes(high10)))
        assertEquals(XboxStreamHeader(XboxCodecs.H264, 77, 51, 2560, 1440, 8), XboxCodecs.header(XboxCodecs.H264, bytes(main)))
        val oneElement = XboxCodecs.header(XboxCodecs.AV1, bytes("18$av1"))!!
        assertEquals(listOf(2560, 1440, 10, 9, 16), oneElement.run { listOf(width, height, bitDepth, primaries, transfer) })
        assertTrue(oneElement.hdr)
        assertFalse(XboxCodecs.header(XboxCodecs.H264, bytes(high10))!!.hdr)
    }

    @Test fun theHeaderIsFoundAmongOthersAndNothingElseIsTakenForIt() {
        fun sized(hex: String) = "%04x".format(hex.length / 2) + hex
        assertEquals(16, XboxCodecs.header(XboxCodecs.H265, bytes("6001" + sized("40010c01") + sized(hevcHdr) + sized("4401c172")))!!.transfer)
        assertEquals(110, XboxCodecs.header(XboxCodecs.H264, bytes("78" + sized(high10) + sized("68ce3c80")))!!.profile)
        // Sizes before every element, a delimiter first
        assertEquals(10, XboxCodecs.header(XboxCodecs.AV1, bytes("08" + "0110" + "%02x".format(av1.length / 2) + av1 + "033201ff"))!!.bitDepth)
        assertNull("the rest of an element that began before", XboxCodecs.header(XboxCodecs.AV1, bytes("90$av1")))
        assertNull(XboxCodecs.header(XboxCodecs.H264, bytes("7c8588")))
        for ((codec, hex) in listOf(XboxCodecs.H265 to hevcHdr, XboxCodecs.H264 to high10, XboxCodecs.AV1 to "18$av1")) {
            for (size in 0..8) assertNull("$codec cut after $size", XboxCodecs.header(codec, bytes(hex).copyOf(size)))
        }
    }

    private val clock = FakeClock()
    private val service = FakeService(clock)
    private val lines = ArrayList<String>()
    private val log = XboxLog { lines += it }
    private val store = FakeStore()
    /** What the console sends for an offer: payload type and header. */
    private var sends: (XboxOfferProfile) -> Pair<Int, String>? = { 127 to main }
    private var offered: XboxOfferProfile? = null
    private val requests = ArrayList<XboxTransportRequest>()
    private val transports = ArrayList<FakeTransport>()

    private fun probe(variants: List<XboxCodecVariant> = XboxCodecVariant.entries.filter { !it.declared }): XboxCodecProbe.Outcome {
        val signIn = XboxSignIn(service, clock, log)
        val tokens = XboxTokens(service, clock, store, log)
        tokens.signIn(signIn.await(signIn.start()))
        val factory = XboxTransportFactory { request, media, events ->
            requests += request
            offered = request.settings.offer
            FakeTransport(clock, request, media, events).also { t ->
                transports += t
                t.onCandidate = {
                    it.connect()
                    sends(request.settings.offer)?.let { (type, header) -> repeat(5) { n -> clock.after(500L + n) { events(XboxEvent.Packet(type, n == 4, bytes(header))) } } }
                }
            }
        }
        val light = XboxFirstLight(service, tokens, store, factory, clock, log) { "00000000-0000-4000-8000-000000000000" }
        return XboxCodecProbe(light, clock, log).run(light.consoles().single(), variants, "cs-CZ", 60, object : XboxCodecProbe.Listener {
            override fun variant(variant: XboxCodecVariant, seconds: Long, results: List<XboxCodecResult>) { assertEquals(variants.indexOf(variant), results.size) }
        })
    }

    private fun answer(formats: String) = FakeService.ok(json("exchangeResponse" to json("sdp" to FakeService.answerSdp(video = "m=video 9 UDP/TLS/RTP/SAVPF 96")
        .replace("a=rtpmap:127 H264/90000", formats)).toString()))

    @Test fun aCodecCountsOnlyWhenItsPacketsCome() {
        service.override = { r, _ ->
            when {
                r.step != "answer" -> null
                offered == XboxOfferProfile.HEVC_ONLY || offered == XboxOfferProfile.HEVC_FIRST -> answer("a=rtpmap:96 H265/90000")
                offered == XboxOfferProfile.AV1_ONLY -> answer("a=rtpmap:100 VP9/90000")
                else -> null
            }
        }
        sends = { when (it) { XboxOfferProfile.HEVC_ONLY -> 96 to hevcHdr; XboxOfferProfile.HEVC_FIRST -> null; else -> 127 to main } }
        val outcome = probe()
        assertNull(outcome.stopped)
        assertEquals(listOf(
            "HEVC only: accepted. HEVC Main10, 2560 × 1440, 10 bit, HDR yes",
            "HEVC, else H.264: connected, but no picture",
            "AV1 only: refused (video_refused)",
            "AV1, else H.264: refused. The console sent this instead: H.264 Main, 2560 × 1440, 8 bit, HDR no",
            "H.264 High 10 and High, else Main: refused. The console sent this instead: H.264 Main, 2560 × 1440, 8 bit, HDR no",
        ), outcome.results.map { it.line() })
        assertEquals("every session is ended", 5, service.count("session end"))
        assertEquals("with a pause before the next", 4, clock.sleeps.count { it == XboxCodecProbe.PAUSE_MS })
        assertTrue(lines.any { "Packets by payload type: 96 H265 5" in it })
        val offer = requests.first().videoSection
        assertTrue(offer, "a=rtpmap:96 H265/90000" in offer && "a=fmtp:97 apt=96" in offer && "H264" !in offer)
    }

    /** The second round says before and with the stream what DELOS takes, where every other stream says what it always did. */
    @Test fun theSecondRoundDeclaresHevcAndALargerDisplay() {
        val capabilities = ArrayList<String>()
        for (variants in listOf(XboxCodecVariant.SECOND_ROUND, listOf(XboxCodecVariant.HEVC_FIRST))) {
            service.requests.clear()
            transports.clear()
            probe(variants)
            val info = service.requests.last { it.step == "session start" }.headers.getValue("X-MS-Device-Info")
            assertEquals(variants.first().declared, "\"widthInPixels\":3840,\"heightInPixels\":2160" in info)
            capabilities += transports.last { t -> t.texts.any { "clientdevicecapabilities" in it.second } }.texts.map { it.second }.first { "clientdevicecapabilities" in it }
                .let { parseObject(it)!!.text("content")!! }
        }
        assertEquals(listOf("{\"supportsHevc\":true}", "{}"), capabilities)
    }

    @Test fun whatTheConsoleSaysIsLoggedWithoutFreeText() {
        val o = json("version" to 3, "on" to true, "state" to "Ready", "title" to "A game of the player", "inner" to json("list" to listOf(1, 2)))
        assertEquals("{version 3, on true, state Ready, title (text), inner {list [2]}}", XboxLog.fields(o))
    }

    @Test fun theSeriesStopsAtTheFirstProblemThatIsNotAboutTheOffer() {
        for ((step, status, code) in listOf(Triple("offer", 429, "TooManyRequests"), Triple("session start", 400, "AgentCommandError"), Triple("session start", 429, "X"))) {
            service.requests.clear()
            service.override = { r, _ -> if (r.step == step) FakeService.error(status, code) else null }
            val outcome = probe()
            assertEquals("$step $status", 1, outcome.results.size)
            assertTrue("$step $status", outcome.stopped != null)
            assertEquals("nothing is tried twice", 1, service.count("session start"))
            assertNull(store.pendingSession)
        }
    }
}
