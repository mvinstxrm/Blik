package app.blik.core.data

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = Firebase.auth.currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object BlikBidUtils {
    private val reservedHandles = setOf("admin", "blik", "support", "help", "system")

    fun normalizeHandleOnly(raw: String): String {
        val stripped = raw.trim()
            .removePrefix("https://blik.app/u/")
            .removePrefix("http://blik.app/u/")
            .removePrefix("blik://u/")
            .removePrefix("@")
        val lower = stripped.lowercase()
        val bare = if (lower.startsWith("bid_")) lower.removePrefix("bid_") else lower
        return bare.filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20)
    }

    fun formatFullBid(handleOnly: String): String = "bID_${handleOnly.lowercase()}"

    fun isValidHandleOnly(handleOnly: String): Boolean {
        if (handleOnly.length !in 4..20) return false
        if (handleOnly in reservedHandles) return false
        return handleOnly.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }
    }

    fun deterministicPairId(uidA: String, uidB: String): String {
        return if (uidA <= uidB) "${uidA}__${uidB}" else "${uidB}__${uidA}"
    }

    fun sortedParticipants(uidA: String, uidB: String): List<String> {
        return if (uidA <= uidB) listOf(uidA, uidB) else listOf(uidB, uidA)
    }

    fun remoteAvatarOrNull(url: String?): String? {
        val trimmed = url?.trim()?.take(500).orEmpty()
        if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) return trimmed
        return null
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bID: String = "",
    val bIDLower: String = "",
    val nickname: String = "",
    val email: String? = null,
    val status: String = "",
    val avatarUrl: String? = null,
    val identityKey: String = "",
    val online: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreBidEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bID: String = "",
    val bIDLower: String = "",
    val nickname: String = "",
    val status: String = "",
    val avatarUrl: String? = null,
    val identityKey: String = "",
    val online: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreFriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val participantUids: List<String> = emptyList(),
    val fromBid: String = "",
    val fromNickname: String = "",
    val fromIdentityKey: String = "",
    val toBid: String = "",
    val toNickname: String = "",
    val toIdentityKey: String = "",
    val status: String = "pending", // pending | accepted | declined
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreChat(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val p1Uid: String = "",
    val p1Bid: String = "",
    val p1Name: String = "",
    val p2Uid: String = "",
    val p2Bid: String = "",
    val p2Name: String = "",
    val lastMessagePreview: String = "",
    val lastSenderUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderUid: String = "",
    val senderBid: String = "",
    val participantUids: List<String> = emptyList(),
    val contentType: String = "text",
    val plaintextPreview: String = "",
    val ciphertextBase64: String = "",
    val ratchetHeaderBase64: String = "",
    val replyToId: String? = null,
    val replyPreview: String? = null,
    val pollJson: String? = null,
    val contactBid: String? = null,
    val contactName: String? = null,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val effectType: String? = null,
    val mediaUri: String? = null,
    val reactionsJson: String = "",
    val blinkCount: Long = 0L,
    val state: String = "sent",
    val viewOnce: Boolean = false,
    val viewed: Boolean = false,
    val silent: Boolean = false,
    val edited: Boolean = false,
    val pinned: Boolean = false,
    val expiresAtEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreCallSignal(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val calleeUid: String = "",
    val participantUids: List<String> = emptyList(),
    val callerBid: String = "",
    val callerName: String = "",
    val calleeBid: String = "",
    val calleeName: String = "",
    val chatId: String = "",
    val video: Boolean = false,
    val status: String = "ringing", // ringing | accepted | ended | missed | declined
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
