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

    @Test
    fun systemAlertsChannelUsesBlikAlertsNaming() {
        val alerts = app.blik.core.data.ChatEntity(
            id = "chat_blik_alerts",
            peerId = "system_blik_alerts",
            peerBid = "bID_blik",
            peerName = "Blik Alerts",
            peerAvatarUrl = null,
            isSystemChannel = true,
            isVerified = true,
            isPinned = true,
            isMuted = false,
            isArchived = false,
            unreadCount = 0,
            lastMessagePreview = "Welcome",
            lastMessageAtEpochMs = 0L,
        )
        assertEquals("Blik Alerts", alerts.peerName)
        assertFalse(alerts.peerName.contains("Blink Alerts"))
        assertTrue(alerts.isVerified)
        assertTrue(alerts.isSystemChannel)
    }

    @Test
    fun otpGeneratorProducesCryptographicallyRandomSixDigits() {
        val codes = (1..20).map { app.blik.core.network.OtpGenerator.generateSixDigits() }
        codes.forEach { code ->
            assertEquals(6, code.length)
            assertTrue(code.all(Char::isDigit))
        }
        assertTrue(codes.toSet().size > 1)
    }

    @Test
    fun richTextParserSplitsBoldItalicCodeAndSpoilers() {
        val segments = app.blik.feature.chats.parseRichSegments(
            "Hello *world* _priv_ `key123` ||secret||",
        )
        assertEquals(8, segments.size)
        assertEquals(app.blik.feature.chats.RichSpanType.BOLD, segments[1].type)
        assertEquals("world", segments[1].text)
        assertEquals(app.blik.feature.chats.RichSpanType.ITALIC, segments[3].type)
        assertEquals("priv", segments[3].text)
        assertEquals(app.blik.feature.chats.RichSpanType.CODE, segments[5].type)
        assertEquals("key123", segments[5].text)
        assertEquals(app.blik.feature.chats.RichSpanType.SPOILER, segments[7].type)
        assertEquals("secret", segments[7].text)
    }

    @Test
    fun qrExtractorParsesBlikUrlsAndHandles() {
        assertEquals(
            "bID_alice",
            app.blik.feature.people.extractBidFromQr("https://blik.app/u/bID_alice"),
        )
        assertEquals(
            "bID_bob_01",
            app.blik.feature.people.extractBidFromQr("blik://u/bob_01"),
        )
        assertEquals(
            "bID_charlie",
            app.blik.feature.people.extractBidFromQr("@charlie"),
        )
        assertEquals(null, app.blik.feature.people.extractBidFromQr("bad"))
    }
}
