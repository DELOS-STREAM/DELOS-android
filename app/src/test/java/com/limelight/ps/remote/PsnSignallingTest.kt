package com.limelight.ps.remote

import com.google.gson.JsonParser
import com.limelight.ps.PsException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

/** PSN bodies, session messages and the notification queue (spec 9.2-9.6). */
@RunWith(RobolectricTestRunner::class)
class PsnSignallingTest {
    @Test fun sessionMessagesRoundTripAndSonysMissingValueIsRepaired() {
        val m = PsnSessionMessage(PsnSessionMessage.OFFER, 3, sid = 77, peerSid = 88, natType = 2,
            candidates = listOf(PsCandidate(PsCandidate.Type.STUN, "203.0.113.4", 6000)), localHashedId = Base64.getEncoder().encodeToString(ByteArray(20) { 5 }),
            accountId = "123456")
        val payload = PsnSessionMessage.payload(m)
        assertTrue(payload.startsWith("ver=1.0, type=text, body={"))
        val o = JsonParser.parseString(payload.substringAfter("body=")).asJsonObject
        val req = o.getAsJsonObject("connRequest")
        assertEquals(Base64.getEncoder().encodeToString(ByteArray(16)), req.get("skey").asString)
        assertEquals("REMOTE_PLAY", req.getAsJsonObject("localPeerAddr").get("platform").asString)
        assertEquals("123456", req.getAsJsonObject("localPeerAddr").get("accountId").asString)
        assertEquals("", req.get("defaultRouteMacAddr").asString)
        val back = PsnSessionMessage.parse(payload)!!
        assertEquals(m.copy(accountId = ""), back)
        assertArrayEquals(ByteArray(20) { 5 }, back.hashedId)
        // RESULT has an empty connRequest
        assertEquals("{}", JsonParser.parseString(PsnSessionMessage(PsnSessionMessage.RESULT, 3).json()).asJsonObject.get("connRequest").toString())
        // Sony's invalid JSON
        val sony = "ver=1.0, type=text, body={\"action\":\"OFFER\",\"reqId\":1,\"error\":0,\"connRequest\":{\"sid\":5,\"localPeerAddr\":,\"candidate\":[]}}"
        assertEquals(5, PsnSessionMessage.parse(sony)!!.sid)
        assertEquals("{\"a\":{},\"localPeerAddr\":{\"x\":1}}", PsnSessionMessage.repair("{\"a\":{},\"localPeerAddr\":{\"x\":1}}"))
        assertNull(PsnSessionMessage.parse("no body"))
    }

    @Test fun psnBodies() {
        val create = JsonParser.parseString(PsnApi.createSessionBody("uuid-1")).asJsonObject
        val member = create.getAsJsonArray("remotePlaySessions")[0].asJsonObject.getAsJsonArray("members")[0].asJsonObject
        assertEquals("me", member.get("accountId").asString)
        assertEquals("uuid-1", member.getAsJsonArray("pushContexts")[0].asJsonObject.get("pushContextId").asString)

        val start = JsonParser.parseString(PsnApi.startBody("ABCDEF", "9223372036854775807", "sess", ByteArray(16) { 1 }, ByteArray(16) { 2 })).asJsonObject
        val detail = start.getAsJsonObject("commandDetail")
        assertEquals("remotePlay", detail.get("commandType").asString)
        assertEquals("abcdef", detail.get("duid").asString)
        assertEquals("SQS", detail.get("messageDestination").asString)
        assertEquals("PS5", detail.get("platform").asString)
        val initial = detail.getAsJsonObject("parameters").get("initialParams").asString
        assertTrue(initial.contains("\"accountId\":9223372036854775807,"))
        val params = JsonParser.parseString(initial).asJsonObject
        assertEquals("sess", params.get("sessionId").asString)
        assertEquals("Windows", params.get("clientType").asString)
        assertEquals(0, params.get("roomId").asInt)
        assertArrayEquals(ByteArray(16) { 1 }, Base64.getDecoder().decode(params.get("data1").asString))

        val msg = JsonParser.parseString(PsnApi.messageBody("42", "DUID", PsnSessionMessage(PsnSessionMessage.RESULT, 1))).asJsonObject
        assertEquals("remote_play:1", msg.get("channel").asString)
        val to = msg.getAsJsonArray("to")[0].asJsonObject
        assertEquals("42", to.get("accountId").asString)
        assertEquals("duid", to.get("deviceUniqueId").asString)
        assertEquals("PS5", to.get("platform").asString)
        assertTrue(msg.get("payload").asString.startsWith("ver=1.0, type=text, body="))
    }

    @Test fun psnAnswers() {
        val number = JsonParser.parseString("{\"remotePlaySessions\":[{\"sessionId\":\"s-1\",\"members\":[{\"accountId\":1234567890123}]}]}")
        assertEquals("s-1" to "1234567890123", PsnApi.parseSession(number))
        val text = JsonParser.parseString("{\"remotePlaySessions\":[{\"sessionId\":\"s-2\",\"members\":[{\"accountId\":\"99\"}]}]}")
        assertEquals("s-2" to "99", PsnApi.parseSession(text))
        assertNull(PsnApi.parseSession(JsonParser.parseString("{}")))

        val consoles = PsnApi.parseConsoles(JsonParser.parseString("{\"clients\":[{\"duid\":\"AA\",\"device\":{\"name\":\"PS5-123\",\"enabledFeatures\":[\"remotePlay\"]}}," +
            "{\"duid\":\"BB\",\"device\":{\"name\":\"Salon\",\"enabledFeatures\":[]}}]}"))
        assertEquals(listOf(PsnConsole("aa", "PS5-123", true), PsnConsole("bb", "Salon", false)), consoles)
        assertEquals("aa", PsRemoteSession.match(consoles, listOf("ps5-123"))!!.duid)
        assertEquals("aa", PsRemoteSession.match(consoles, listOf("Other"))!!.duid) // the only one with Remote Play
        assertNull(PsRemoteSession.match(consoles + PsnConsole("cc", "Two", true), listOf("Other")))

        val inner = Base64.getEncoder().encodeToString(ByteArray(20) { it.toByte() })
        val custom = Base64.getEncoder().encodeToString(inner.toByteArray())
        assertArrayEquals(ByteArray(16) { it.toByte() }, PsnApi.customData1(custom))
        assertNull(PsnApi.customData1("!!"))
    }

    @Test fun tokens() {
        val duid = PsnAuth.newDuid(ByteArray(16) { 0xAB.toByte() })
        assertEquals(48, duid.length)
        assertEquals("0000000700410080" + "ab".repeat(16), duid)
        val t = PsnAuth.parse("{\"access_token\":\"A\",\"refresh_token\":\"R\",\"expires_in\":3600}", duid, 1_000L)
        assertEquals(PsnTokens("A", "R", 3_601_000L, duid), t)
        assertTrue(t.fresh(nowMs = 1_000L))
        assertTrue(!t.fresh(nowMs = 3_601_000L - PsnTokens.REFRESH_MARGIN_MS))
        // A refresh answer without a refresh token keeps the old one
        assertEquals("R", PsnAuth.parse("{\"access_token\":\"B\",\"expires_in\":10}", duid, 0L, previousRefresh = "R").refresh)
        try { PsnAuth.parse("{\"access_token\":\"B\"}", duid, 0L); fail() } catch (_: PsException) {}
    }

    private fun notification(type: String, data: String) = "{\"dataType\":\"$type\",\"body\":{\"data\":$data}}"

    private fun messageNote(m: PsnSessionMessage) = notification(PsnNotification.SESSION_MESSAGE,
        "{\"sessionMessage\":{\"payload\":${com.google.gson.JsonPrimitive(PsnSessionMessage.payload(m))}}}")

    @Test fun notificationsAreQueuedAndOffersAcknowledgedOnce() {
        val sent = ArrayList<PsnSessionMessage>()
        val n = PsnNotifications { sent += it }
        n.deliver(notification(PsnNotification.CUSTOM_DATA1, "{\"customData1\":\"abc\"}"))
        n.deliver(notification(PsnNotification.MEMBER_CREATED, "{\"members\":[{\"deviceUniqueId\":\"ME\"}]}"))
        n.deliver(notification(PsnNotification.MEMBER_CREATED, "{\"members\":[{\"deviceUniqueId\":\"CONSOLE\"}]}"))
        n.deliver("not json")
        assertEquals("CONSOLE", n.await(PsnNotification.MEMBER_CREATED, 100, "console") { it.text("/body/data/members/0/deviceUniqueId") == "CONSOLE" }
            .text("/body/data/members/0/deviceUniqueId"))
        assertEquals("abc", n.await(PsnNotification.CUSTOM_DATA1, 100, "cd1").text("/body/data/customData1"))
        assertNotNull(n.await(PsnNotification.MEMBER_CREATED, 100, "member"))
        try { n.await(PsnNotification.MEMBER_CREATED, 50, "member"); fail() } catch (e: PsException) { assertTrue(e.message!!.contains("member")) }

        val offer = PsnSessionMessage(PsnSessionMessage.OFFER, 4, sid = 9)
        n.deliver(messageNote(offer))
        n.deliver(messageNote(offer)) // re-sent: acknowledged again, handed out once
        n.deliver(messageNote(PsnSessionMessage(PsnSessionMessage.RESULT, 1)))
        assertEquals(listOf(PsnSessionMessage(PsnSessionMessage.RESULT, 4), PsnSessionMessage(PsnSessionMessage.RESULT, 4)), sent)
        assertEquals(9, n.await(1000, "offer") { it.action == PsnSessionMessage.OFFER }.sid)
        assertEquals(1, n.await(1000, "result") { it.action == PsnSessionMessage.RESULT }.reqId)
        try { n.await(50, "offer") { it.action == PsnSessionMessage.OFFER }; fail() } catch (_: PsException) {}
        n.fail("closed")
        try { n.await(5000, "anything") { true }; fail() } catch (e: PsException) { assertTrue(e.message!!.contains("closed")) }
    }
}
