package com.example

import app.blik.core.crypto.BlikSignalCryptoProvider
import app.blik.core.crypto.InMemorySecureTokenStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlikValidationTests {
    private val reserved = setOf("admin", "blik", "support", "help", "system")

    private fun isValidBid(raw: String): Boolean {
        val norm = raw.lowercase().removePrefix("bid_")
        if (norm.length !in 4..20) return false
        if (norm in reserved) return false
        return norm.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }
    }

    @Test
    fun bidValidationEnforcesFormatAndReservedWords() {
        assertTrue(isValidBid("tested_123"))
        assertTrue(isValidBid("bID_journalist_01"))
        assertFalse(isValidBid("abc"))
        assertFalse(isValidBid("admin"))
        assertFalse(isValidBid("blik"))
        assertFalse(isValidBid("bad-handle!"))
    }

    @Test
    fun phonePsiHashIsDeterministicAndNonReversible() {
        val crypto = BlikSignalCryptoProvider(InMemorySecureTokenStore())
        val h1 = crypto.hashPhoneForDiscovery("+79991234567")
        val h2 = crypto.hashPhoneForDiscovery("+79991234567")
        assertEquals(h1, h2)
        assertFalse(h1.contains("7999"))
    }

    @Test
    fun messageEnvelopeRoundTripSerialization() {
        val env = app.blik.core.network.MessageEnvelopeDto(
            id = "msg-1",
            chatId = "chat-1",
            senderId = "u1",
            recipientId = "u2",
            ciphertext = "c29tZUNpcGhlcg==",
            ratchetHeader = "cjE6MDphYmM=",
            contentType = "flash",
            viewOnce = true,
            createdAt = "2026-11-28T00:00:00Z",
            state = "pending",
        )
        val json = kotlinx.serialization.json.Json.encodeToString(
            app.blik.core.network.MessageEnvelopeDto.serializer(),
            env,
        )
        val decoded = kotlinx.serialization.json.Json.decodeFromString(
            app.blik.core.network.MessageEnvelopeDto.serializer(),
            json,
        )
        assertEquals(env.id, decoded.id)
        assertEquals("flash", decoded.contentType)
        assertTrue(decoded.viewOnce)
    }

    @Test
    fun otpCodeValidationAcceptsOnlySixDigits() {
        val isOtpValid: (String) -> Boolean = { it.length == 6 && it.all(Char::isDigit) }
        assertTrue(isOtpValid("042819"))
        assertFalse(isOtpValid("12345"))
        assertFalse(isOtpValid("12345a"))
    }
}
