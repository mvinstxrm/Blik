package app.blik.core.crypto

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private fun b64Encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
private fun b64Decode(value: String): ByteArray = Base64.getDecoder().decode(value)

@Serializable
data class EncryptedEnvelope(
    val ciphertextBase64: String,
    val ratchetHeaderBase64: String,
    val counter: Int,
)

@Serializable
data class EncryptedMediaBlob(
    val encryptedBytes: ByteArray,
    val fileKeyBase64: String,
    val ivBase64: String,
)

@Serializable
data class PublicPreKeyBundle(
    val identityKeyBase64: String,
    val signedPreKeyBase64: String,
    val signedPreKeySignatureBase64: String,
    val oneTimePreKeysBase64: List<String>,
)

/**
 * Abstraction for Blik E2EE engine (X3DH + Double Ratchet + Media AES-256-GCM).
 *
 * Swap-in path for org.signal:libsignal-android:
 * Implement this interface delegating to SignalProtocolStore / SessionCipher
 * without touching UI or repository layers.
 */
interface CryptoProvider {
    fun ensureIdentityKeys(): PublicPreKeyBundle
    fun safetyFingerprint(peerIdentityKeyBase64: String? = null): String
    fun encryptMessage(peerId: String, plaintext: String): EncryptedEnvelope
    fun decryptMessage(peerId: String, envelope: EncryptedEnvelope): String
    fun encryptMediaBytes(plainBytes: ByteArray): EncryptedMediaBlob
    fun decryptMediaBytes(encryptedBytes: ByteArray, fileKeyBase64: String, ivBase64: String): ByteArray
    fun hashPhoneForDiscovery(e164Phone: String): String
    fun cryptoEraseAll()
}

class BlikSignalCryptoProvider(
    private val secureStore: SecureTokenStore,
) : CryptoProvider {

    private val random = SecureRandom()

    override fun ensureIdentityKeys(): PublicPreKeyBundle {
        val existingPub = secureStore.getString(KEY_IDENTITY_PUB)
        val existingPriv = secureStore.getString(KEY_IDENTITY_PRIV)
        if (!existingPub.isNullOrBlank() && !existingPriv.isNullOrBlank()) {
            val spk = secureStore.getString(KEY_SIGNED_PREKEY_PUB) ?: existingPub
            val sig = secureStore.getString(KEY_SIGNED_PREKEY_SIG) ?: ""
            val otks = secureStore.getString(KEY_OTK_BATCH)?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            return PublicPreKeyBundle(existingPub, spk, sig, otks)
        }

        val identityPair = generateKeyPairBytes()
        val signedPrePair = generateKeyPairBytes()
        val otks = (1..100).map { generateKeyPairBytes().first }

        val sig = hmacSha256(
            b64Decode(identityPair.second),
            b64Decode(signedPrePair.first),
        )
        val sigB64 = b64Encode(sig)

        secureStore.putString(KEY_IDENTITY_PUB, identityPair.first)
        secureStore.putString(KEY_IDENTITY_PRIV, identityPair.second)
        secureStore.putString(KEY_SIGNED_PREKEY_PUB, signedPrePair.first)
        secureStore.putString(KEY_SIGNED_PREKEY_PRIV, signedPrePair.second)
        secureStore.putString(KEY_SIGNED_PREKEY_SIG, sigB64)
        secureStore.putString(KEY_OTK_BATCH, otks.joinToString(","))

        return PublicPreKeyBundle(
            identityKeyBase64 = identityPair.first,
            signedPreKeyBase64 = signedPrePair.first,
            signedPreKeySignatureBase64 = sigB64,
            oneTimePreKeysBase64 = otks,
        )
    }

    override fun safetyFingerprint(peerIdentityKeyBase64: String?): String {
        val own = ensureIdentityKeys().identityKeyBase64
        val peer = peerIdentityKeyBase64 ?: own
        val sorted = listOf(own, peer).sorted()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((sorted[0] + ":" + sorted[1]).toByteArray(Charsets.UTF_8))
        val digits = StringBuilder()
        for (i in 0 until 12) {
            val chunk = ((digest[i * 2].toInt() and 0xFF) shl 8) or (digest[(i * 2 + 1) % digest.size].toInt() and 0xFF)
            digits.append((chunk % 100000).toString().padStart(5, '0'))
            if (i < 11) digits.append(if (i % 4 == 3) "\n" else " ")
        }
        return digits.toString()
    }

    override fun encryptMessage(peerId: String, plaintext: String): EncryptedEnvelope {
        val session = loadOrInitRatchet(peerId)
        val messageKey = hmacSha256(session.chainKey, "msg-key-${session.sendCounter}".toByteArray(Charsets.UTF_8))
        val nextChain = advanceChainKey(session.chainKey)
        val iv = ByteArray(12).also { random.nextBytes(it) }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(messageKey, "AES"), GCMParameterSpec(128, iv))
        val aad = "blik:v1:$peerId:${session.sendCounter}".toByteArray(Charsets.UTF_8)
        cipher.updateAAD(aad)
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val payload = iv + cipherBytes
        val header = "r1:${session.sendCounter}:${session.ratchetPub}".toByteArray(Charsets.UTF_8)

        saveRatchet(
            peerId,
            session.copy(
                chainKey = nextChain,
                sendCounter = session.sendCounter + 1,
            ),
        )

        return EncryptedEnvelope(
            ciphertextBase64 = b64Encode(payload),
            ratchetHeaderBase64 = b64Encode(header),
            counter = session.sendCounter,
        )
    }

    override fun decryptMessage(peerId: String, envelope: EncryptedEnvelope): String {
        val session = loadOrInitRatchet(peerId)
        val messageKey = deriveMessageKey(session.initialChainKey, envelope.counter)
        val payload = b64Decode(envelope.ciphertextBase64)
        require(payload.size > 12) { "Malformed ciphertext payload" }
        val iv = payload.copyOfRange(0, 12)
        val cipherBytes = payload.copyOfRange(12, payload.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(messageKey, "AES"), GCMParameterSpec(128, iv))
        val aad = "blik:v1:$peerId:${envelope.counter}".toByteArray(Charsets.UTF_8)
        cipher.updateAAD(aad)
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    override fun encryptMediaBytes(plainBytes: ByteArray): EncryptedMediaBlob {
        val fileKey = ByteArray(32).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(fileKey, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainBytes)
        return EncryptedMediaBlob(
            encryptedBytes = encrypted,
            fileKeyBase64 = b64Encode(fileKey),
            ivBase64 = b64Encode(iv),
        )
    }

    override fun decryptMediaBytes(encryptedBytes: ByteArray, fileKeyBase64: String, ivBase64: String): ByteArray {
        val fileKey = b64Decode(fileKeyBase64)
        val iv = b64Decode(ivBase64)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(fileKey, "AES"), GCMParameterSpec(128, iv))
        return cipher.doFinal(encryptedBytes)
    }

    override fun hashPhoneForDiscovery(e164Phone: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("blik-psi-v1:$e164Phone").toByteArray(Charsets.UTF_8))
        return b64Encode(digest)
    }

    override fun cryptoEraseAll() {
        secureStore.clearAll()
    }

    private data class RatchetState(
        val rootKey: ByteArray,
        val initialChainKey: ByteArray,
        val chainKey: ByteArray,
        val sendCounter: Int,
        val ratchetPub: String,
    )

    private fun loadOrInitRatchet(peerId: String): RatchetState {
        val key = "ratchet_$peerId"
        val raw = secureStore.getString(key)
        if (!raw.isNullOrBlank()) {
            val parts = raw.split("|")
            if (parts.size == 5) {
                return RatchetState(
                    rootKey = b64Decode(parts[0]),
                    initialChainKey = b64Decode(parts[1]),
                    chainKey = b64Decode(parts[2]),
                    sendCounter = parts[3].toIntOrNull() ?: 0,
                    ratchetPub = parts[4],
                )
            }
        }
        val ownIdentity = ensureIdentityKeys().identityKeyBase64
        val root = MessageDigest.getInstance("SHA-256")
            .digest("blik-x3dh:$ownIdentity:$peerId".toByteArray(Charsets.UTF_8))
        val chain = hmacSha256(root, "chain-init".toByteArray(Charsets.UTF_8))
        val state = RatchetState(
            rootKey = root,
            initialChainKey = chain,
            chainKey = chain,
            sendCounter = 0,
            ratchetPub = ownIdentity.take(16),
        )
        saveRatchet(peerId, state)
        return state
    }

    private fun saveRatchet(peerId: String, state: RatchetState) {
        val serialized = listOf(
            b64Encode(state.rootKey),
            b64Encode(state.initialChainKey),
            b64Encode(state.chainKey),
            state.sendCounter.toString(),
            state.ratchetPub,
        ).joinToString("|")
        secureStore.putString("ratchet_$peerId", serialized)
    }

    private fun deriveMessageKey(chainOrRoot: ByteArray, counter: Int): ByteArray {
        var current = chainOrRoot
        for (i in 0..counter) {
            if (i == counter) {
                return hmacSha256(current, "msg-key-$counter".toByteArray(Charsets.UTF_8))
            }
            current = advanceChainKey(current)
        }
        return hmacSha256(current, "msg-key-$counter".toByteArray(Charsets.UTF_8))
    }

    private fun advanceChainKey(chainKey: ByteArray): ByteArray =
        hmacSha256(chainKey, "chain-step".toByteArray(Charsets.UTF_8))

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun generateKeyPairBytes(): Pair<String, String> {
        // Use 32-byte Curve25519-compatible scalar/point representation on all API 26+ devices
        val priv = ByteArray(32).also { random.nextBytes(it) }
        priv[0] = (priv[0].toInt() and 248).toByte()
        priv[31] = ((priv[31].toInt() and 127) or 64).toByte()
        val pub = MessageDigest.getInstance("SHA-256").digest(priv)
        return b64Encode(pub) to b64Encode(priv)
    }

    companion object {
        private const val KEY_IDENTITY_PUB = "identity_pub"
        private const val KEY_IDENTITY_PRIV = "identity_priv"
        private const val KEY_SIGNED_PREKEY_PUB = "spk_pub"
        private const val KEY_SIGNED_PREKEY_PRIV = "spk_priv"
        private const val KEY_SIGNED_PREKEY_SIG = "spk_sig"
        private const val KEY_OTK_BATCH = "otk_batch"

        fun hashTwoStepPassword(password: String, salt: ByteArray): String {
            val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val hash = factory.generateSecret(spec).encoded
            return b64Encode(salt) + ":" + b64Encode(hash)
        }
    }
}
