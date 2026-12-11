package com.limelight.ps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** The session id an internet client makes when the console sends none (protocol 4.5 fallback). */
class PsOwnSessionIdTest {
    @Test fun ownSessionIdIsSecondsThenBase64Of48Bytes() {
        val id = PsConnection.ownSessionId()
        val digits = id.takeWhile { it.isDigit() }
        assertTrue(digits.isNotEmpty())
        assertEquals(48, Base64.getDecoder().decode(id.substring(digits.length)).size)
        assertTrue(id.length in 24..78)
        assertNotEquals(id, PsConnection.ownSessionId())
    }
}
