package app.blik.core.network

import com.squareup.moshi.JsonClass
import kotlinx.serialization.Serializable

@Serializable
@JsonClass(generateAdapter = true)
data class RequestOtpRequest(
    val phone: String,
    val installId: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class RequestOtpResponse(
    val sent: Boolean,
    val retryAfterSeconds: Int = 30,
    val ttlSeconds: Int = 300,
)

@Serializable
@JsonClass(generateAdapter = true)
data class VerifyOtpRequest(
    val phone: String,
    val code: String,
    val installId: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class VerifyOtpResponse(
    val verified: Boolean,
    val accessToken: String,
    val refreshToken: String,
    val sessionId: String,
    val accountExists: Boolean,
)

@Serializable
@JsonClass(generateAdapter = true)
data class LookupPhoneRequest(val phone: String)

@Serializable
@JsonClass(generateAdapter = true)
data class LookupPhoneResponse(val exists: Boolean)

@Serializable
@JsonClass(generateAdapter = true)
data class RegisterRequest(
    val phone: String,
    val nickname: String,
    val bID: String,
    val avatarUrl: String? = null,
    val identityKey: String,
    val signedPreKey: String,
    val oneTimePreKeys: List<String>,
)

@Serializable
@JsonClass(generateAdapter = true)
data class UserDto(
    val id: String,
    val bID: String,
    val nickname: String,
    val avatarUrl: String? = null,
    val identityKey: String? = null,
    val ghostMode: Boolean = false,
    val allowPhoneSearch: Boolean = false,
    val isOnline: Boolean = false,
    val memberSinceEpochMs: Long = 0L,
)

@Serializable
@JsonClass(generateAdapter = true)
data class RegisterResponse(
    val user: UserDto,
    val accessToken: String,
    val refreshToken: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class RefreshRequest(val refreshToken: String)

@Serializable
@JsonClass(generateAdapter = true)
data class RefreshResponse(
    val accessToken: String,
    val refreshToken: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class PatchMeRequest(
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val ghostMode: Boolean? = null,
    val allowPhoneSearch: Boolean? = null,
)

@Serializable
@JsonClass(generateAdapter = true)
data class ChatDto(
    val id: String,
    val peerId: String,
    val peerBid: String,
    val peerName: String,
    val peerAvatarUrl: String? = null,
    val isSystemChannel: Boolean = false,
    val isVerified: Boolean = false,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val lastMessagePreview: String = "",
    val lastMessageAtEpochMs: Long = 0L,
)

@Serializable
@JsonClass(generateAdapter = true)
data class CreateChatRequest(val recipientId: String)

@Serializable
@JsonClass(generateAdapter = true)
data class MessageEnvelopeDto(
    val id: String,
    val chatId: String = "",
    val senderId: String,
    val recipientId: String,
    val ciphertext: String,
    val ratchetHeader: String,
    val contentType: String = "text",
    val mediaId: String? = null,
    val expiresAt: String? = null,
    val viewOnce: Boolean = false,
    val createdAt: String,
    val state: String = "pending",
    val replyToId: String? = null,
    val blinkedByMe: Boolean = false,
    val blinkCount: Int = 0,
)

@Serializable
@JsonClass(generateAdapter = true)
data class SendMessageRequest(val envelope: MessageEnvelopeDto)

@Serializable
@JsonClass(generateAdapter = true)
data class UpdateMessageStateRequest(val state: String)

@Serializable
@JsonClass(generateAdapter = true)
data class PresignMediaRequest(
    val mimeType: String,
    val size: Long,
    val purpose: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class PresignMediaResponse(
    val mediaId: String,
    val uploadUrl: String,
    val downloadUrl: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class InitiateCallRequest(
    val calleeId: String,
    val type: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class InitiateCallResponse(
    val callId: String,
    val roomName: String,
    val roomToken: String,
    val livekitUrl: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class DeviceSessionDto(
    val id: String,
    val deviceName: String,
    val platform: String,
    val lastActiveEpochMs: Long,
    val isCurrent: Boolean = false,
)

@Serializable
@JsonClass(generateAdapter = true)
data class StickerPackDto(
    val id: String,
    val title: String,
    val count: Int,
)

@Serializable
@JsonClass(generateAdapter = true)
data class GifResultDto(
    val id: String,
    val title: String,
    val previewUrl: String,
    val mp4Url: String,
)

@Serializable
@JsonClass(generateAdapter = true)
data class MomentDto(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorBid: String,
    val mediaId: String? = null,
    val caption: String,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
)

@Serializable
@JsonClass(generateAdapter = true)
data class CreateMomentRequest(
    val mediaId: String? = null,
    val caption: String,
)

@Serializable
data class WsEventDto(
    val type: String,
    val chatId: String? = null,
    val messageId: String? = null,
    val senderId: String? = null,
    val bID: String? = null,
    val available: Boolean? = null,
    val state: String? = null,
    val callId: String? = null,
    val callType: String? = null,
    val roomName: String? = null,
    val roomToken: String? = null,
    val payload: String? = null,
    val timestampEpochMs: Long = System.currentTimeMillis(),
)
