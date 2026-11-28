package app.blik.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoProviderTest {
    @Test
    fun encryptDecryptRoundTripAndRatchetForwardSecrecy() {
        val store = InMemorySecureTokenStore()
        val crypto = BlikSignalCryptoProvider(store)
        val bundle = crypto.ensureIdentityKeys()
        assertEquals(100, bundle.oneTimePreKeysBase64.size)

        val env1 = crypto.encryptMessage("peer_1", "Hello Blik E2EE")
        val env2 = crypto.encryptMessage("peer_1", "Hello Blik E2EE")
        assertNotEquals(env1.ciphertextBase64, env2.ciphertextBase64)
        assertEquals(0, env1.counter)
        assertEquals(1, env2.counter)

        val plain1 = crypto.decryptMessage("peer_1", env1)
        val plain2 = crypto.decryptMessage("peer_1", env2)
        assertEquals("Hello Blik E2EE", plain1)
        assertEquals("Hello Blik E2EE", plain2)
    }

    @Test
    fun encryptDecryptMediaBlob() {
        val crypto = BlikSignalCryptoProvider(InMemorySecureTokenStore())
        val raw = "sensitive-media-payload".toByteArray()
        val blob = crypto.encryptMediaBytes(raw)
        assertTrue(blob.encryptedBytes.isNotEmpty())
        val decrypted = crypto.decryptMediaBytes(blob.encryptedBytes, blob.fileKeyBase64, blob.ivBase64)
        assertArrayEquals(raw, decrypted)
    }
}
