package app.blik.core.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import app.blik.core.crypto.AndroidSecureTokenStore
import app.blik.core.crypto.BlikSignalCryptoProvider
import app.blik.core.crypto.CryptoProvider
import app.blik.core.crypto.SecureTokenStore
import app.blik.core.network.BlikApiService
import app.blik.core.network.BlikNetworkFactory
import app.blik.core.network.BlikWebSocketClient
import app.blik.core.network.HybridMessageTransport
import app.blik.core.network.MessageEnvelopeDto
import app.blik.core.network.MessageTransport
import app.blik.core.network.OtpAutofillBus
import app.blik.core.network.RegisterRequest
import app.blik.core.network.SmsOtpEvent
import app.blik.core.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

class AuthRepository(
    private val appContext: Context,
    private val transport: MessageTransport,
    private val crypto: CryptoProvider,
    private val tokenStore: SecureTokenStore,
    private val prefs: BlikPreferencesStore,
    private val database: BlikDatabase,
    private val wsClient: BlikWebSocketClient,
) {
    val preferences: Flow<BlikUserPreferences> = prefs.preferences
    val smsDeliveryEvents: StateFlow<SmsOtpEvent?> = transport.smsDeliveryEvents
    val autofillCodes: Flow<String> = OtpAutofillBus.codes

    suspend fun requestOtp(phone: String): Result<Int> {
        val installId = tokenStore.getOrCreateInstallId()
        return transport.requestOtp(phone, installId).map { res ->
            val event = transport.smsDeliveryEvents.value
            if (event != null && !event.viaRemoteServer && !event.code.isNullOrBlank()) {
                SmsOtpNotifier.showIncomingSmsNotification(appContext, event)
            }
            res.retryAfterSeconds
        }
    }

    suspend fun verifyOtp(phone: String, code: String): Result<Boolean> {
        val installId = tokenStore.getOrCreateInstallId()
        return transport.verifyOtp(phone, code, installId).map { res ->
            SmsOtpNotifier.cancel(appContext)
            tokenStore.putString("access_jwt", res.accessToken)
            tokenStore.putString("refresh_jwt", res.refreshToken)
            if (res.accountExists) {
                val existingName = prefs.preferences.first().userNickname.ifBlank { "Blik User" }
                val existingBid = prefs.preferences.first().userBid.ifBlank { "bID_user_${phone.takeLast(4)}" }
                prefs.setLoggedInUser(
                    userId = "usr_${phone.hashCode()}",
                    bId = existingBid,
                    nickname = existingName,
                    avatarUrl = null,
                    phone = phone,
                    memberSinceEpochMs = System.currentTimeMillis(),
                )
                ensureWorkspaceReady()
                wsClient.connect()
            }
            res.accountExists
        }
    }

    suspend fun checkBidAvailable(handle: String): Boolean {
        return transport.checkBidAvailability(handle).getOrDefault(false)
    }

    suspend fun completeRegistration(
        phone: String,
        nickname: String,
        rawHandle: String,
        avatarUrl: String?,
    ): Result<Unit> {
        val cleanHandle = rawHandle.trim().lowercase().removePrefix("bid_")
        val fullBid = "bID_$cleanHandle"
        val bundle = crypto.ensureIdentityKeys()
        return transport.registerUser(
            RegisterRequest(
                phone = phone,
                nickname = nickname.trim(),
                bID = fullBid,
                avatarUrl = avatarUrl,
                identityKey = bundle.identityKeyBase64,
                signedPreKey = bundle.signedPreKeyBase64,
                oneTimePreKeys = bundle.oneTimePreKeysBase64,
            ),
        ).map { res ->
            tokenStore.putString("access_jwt", res.accessToken)
            tokenStore.putString("refresh_jwt", res.refreshToken)
            prefs.setLoggedInUser(
                userId = res.user.id,
                bId = res.user.bID,
                nickname = res.user.nickname,
                avatarUrl = res.user.avatarUrl,
                phone = phone,
                memberSinceEpochMs = res.user.memberSinceEpochMs,
            )
            ensureWorkspaceReady()
            wsClient.connect()
        }
    }

    suspend fun ensureWorkspaceReady() {
        val now = System.currentTimeMillis()
        // Remove any previously seeded demo contacts/moments so only real user contacts appear
        database.contactDao().deleteSeededFakeContacts()
        database.momentDao().deleteFakeMoments()
        database.chatDao().migrateLegacyAlertsName()

        val alertsChatId = "chat_blink_alerts"
        val existingAlerts = database.chatDao().getChat(alertsChatId)
        if (existingAlerts == null) {
            database.chatDao().upsert(
                ChatEntity(
                    id = alertsChatId,
                    peerId = "system_blik_alerts",
                    peerBid = "bID_blik",
                    peerName = "Blik Alerts",
                    isSystemChannel = true,
                    isVerified = true,
                    isPinned = true,
                    unreadCount = 1,
                    lastMessagePreview = "Welcome to Blik. Your Signal-grade E2EE keys are active.",
                    lastMessageAtEpochMs = now,
                ),
            )
            val welcomeText = "Welcome to Blik v0.1.0.\n\nYour Curve25519 identity key & 100 one-time pre-keys were generated inside Android Keystore. Messages are encrypted end-to-end with Double Ratchet forward secrecy."
            val env = crypto.encryptMessage("system_blik_alerts", welcomeText)
            database.messageDao().upsert(
                MessageEntity(
                    id = "msg_alerts_welcome",
                    chatId = alertsChatId,
                    senderId = "system_blik_alerts",
                    isOutgoing = false,
                    contentType = "text",
                    plaintextPreview = welcomeText,
                    ciphertextBase64 = env.ciphertextBase64,
                    ratchetHeaderBase64 = env.ratchetHeaderBase64,
                    state = "delivered",
                    createdAtEpochMs = now - 60_000L,
                ),
            )
        } else if (existingAlerts.peerName != "Blik Alerts") {
            database.chatDao().upsert(
                existingAlerts.copy(
                    peerId = "system_blik_alerts",
                    peerName = "Blik Alerts",
                ),
            )
        }

        database.sessionDao().upsertAll(
            listOf(
                DeviceSessionEntity(
                    id = "session_current",
                    deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                    platform = "Android ${Build.VERSION.RELEASE}",
                    lastActiveEpochMs = now,
                    isCurrent = true,
                ),
            ),
        )
    }

    suspend fun panicWipe() {
        wsClient.disconnect()
        transport.requestAccountDeletion()
        crypto.cryptoEraseAll()
        database.clearAllTables()
        prefs.clearAll()
    }

    suspend fun logout() {
        wsClient.disconnect()
        tokenStore.putString("access_jwt", null)
        tokenStore.putString("refresh_jwt", null)
        prefs.logout()
    }
}

class ChatRepository(
    private val appContext: Context,
    private val database: BlikDatabase,
    private val crypto: CryptoProvider,
    private val transport: MessageTransport,
    private val prefs: BlikPreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    val chats: Flow<List<ChatEntity>> = database.chatDao().observeChats()
    val archivedChats: Flow<List<ChatEntity>> = database.chatDao().observeArchivedChats()
    val sentCount: Flow<Int> = database.messageDao().observeSentCount()
    fun observeChat(chatId: String): Flow<ChatEntity?> = database.chatDao().observeChat(chatId)
    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = database.messageDao().observeMessages(chatId)
    fun observeMoments(): Flow<List<MomentEntity>> = database.momentDao().observeActiveMoments(System.currentTimeMillis())

    init {
        scope.launch {
            runCatching {
                database.chatDao().migrateLegacyAlertsName()
                database.contactDao().deleteSeededFakeContacts()
                database.momentDao().deleteFakeMoments()
            }
        }
    }

    fun attachRealtimeListener(wsClient: BlikWebSocketClient) {
        scope.launch {
            wsClient.events.collect { event ->
                when (event.type) {
                    "message.state" -> {
                        val msgId = event.messageId ?: return@collect
                        val st = event.state ?: return@collect
                        database.messageDao().updateState(msgId, st)
                    }
                    "message.new" -> {
                        val cid = event.chatId ?: return@collect
                        val msgId = event.messageId ?: UUID.randomUUID().toString()
                        val body = event.payload ?: return@collect
                        val chat = database.chatDao().getChat(cid) ?: return@collect
                        database.messageDao().upsert(
                            MessageEntity(
                                id = msgId,
                                chatId = cid,
                                senderId = event.senderId ?: chat.peerId,
                                isOutgoing = false,
                                contentType = "text",
                                plaintextPreview = body,
                                ciphertextBase64 = "",
                                ratchetHeaderBase64 = "",
                                state = "delivered",
                                createdAtEpochMs = event.timestampEpochMs,
                            ),
                        )
                        database.chatDao().upsert(
                            chat.copy(
                                unreadCount = chat.unreadCount + 1,
                                lastMessagePreview = body,
                                lastMessageAtEpochMs = event.timestampEpochMs,
                            ),
                        )
                    }
                }
            }
        }
    }

    suspend fun openOrCreateChat(contact: ContactEntity): String {
        val chatId = "chat_${contact.id}"
        if (database.chatDao().getChat(chatId) == null) {
            val handleLabel = contact.bID.ifBlank { contact.phoneNumber ?: contact.id }
            database.chatDao().upsert(
                ChatEntity(
                    id = chatId,
                    peerId = contact.id,
                    peerBid = handleLabel,
                    peerName = contact.nickname,
                    peerAvatarUrl = contact.avatarUrl,
                    isSystemChannel = false,
                    isVerified = contact.isOnBlik,
                    lastMessagePreview = "End-to-end encrypted chat started",
                    lastMessageAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
        return chatId
    }

    suspend fun openOrCreateChatByPeer(
        peerName: String,
        peerBid: String,
        peerId: String = peerBid.ifBlank { peerName },
        avatarUrl: String? = null,
    ): String {
        val safeKey = peerId.replace(Regex("[^A-Za-z0-9_+]"), "_")
        val chatId = "chat_$safeKey"
        if (database.chatDao().getChat(chatId) == null) {
            database.chatDao().upsert(
                ChatEntity(
                    id = chatId,
                    peerId = peerId,
                    peerBid = peerBid.ifBlank { peerId },
                    peerName = peerName,
                    peerAvatarUrl = avatarUrl,
                    isSystemChannel = false,
                    isVerified = peerBid.startsWith("bID_"),
                    lastMessagePreview = "End-to-end encrypted chat started",
                    lastMessageAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
        return chatId
    }

    suspend fun openOrCreateSavedMessages(): String {
        val chatId = "chat_saved_messages"
        val title = appContext.getString(R.string.chats_saved_messages)
        val existing = database.chatDao().getChat(chatId)
        if (existing == null) {
            database.chatDao().upsert(
                ChatEntity(
                    id = chatId,
                    peerId = "saved_self",
                    peerBid = "bID_saved",
                    peerName = title,
                    isSystemChannel = false,
                    isVerified = true,
                    isPinned = true,
                    lastMessagePreview = "Encrypted personal notes & media vault",
                    lastMessageAtEpochMs = System.currentTimeMillis(),
                ),
            )
        } else if (existing.peerName != title) {
            database.chatDao().upsert(existing.copy(peerName = title))
        }
        return chatId
    }

    suspend fun saveDraft(chatId: String, draftText: String) {
        database.chatDao().updateDraft(chatId, draftText.trim())
    }

    suspend fun sendMessage(
        chatId: String,
        plaintext: String,
        contentType: String = "text",
        mediaUri: String? = null,
        mimeType: String? = null,
        durationMs: Long = 0L,
        fileName: String? = null,
        fileSizeBytes: Long = 0L,
        locationLat: Double? = null,
        locationLng: Double? = null,
        pollData: PollData? = null,
        contactBid: String? = null,
        contactName: String? = null,
        replyTo: MessageEntity? = null,
        forceViewOnce: Boolean? = null,
        isSilent: Boolean = false,
        effectType: String? = null,
    ) {
        val chat = database.chatDao().getChat(chatId) ?: return
        val userPrefs = prefs.preferences.first()
        val isFlash = forceViewOnce ?: userPrefs.flashDefault
        val expiresAt = if (userPrefs.disappearingSeconds > 0L) {
            System.currentTimeMillis() + userPrefs.disappearingSeconds * 1000L
        } else {
            null
        }
        val envelope = crypto.encryptMessage(chat.peerId, plaintext)
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val finalType = if (isFlash) "flash" else contentType
        val message = MessageEntity(
            id = msgId,
            chatId = chatId,
            senderId = userPrefs.userId.ifBlank { "me" },
            isOutgoing = true,
            contentType = finalType,
            plaintextPreview = plaintext,
            ciphertextBase64 = envelope.ciphertextBase64,
            ratchetHeaderBase64 = envelope.ratchetHeaderBase64,
            mediaUri = mediaUri,
            mimeType = mimeType,
            durationMs = durationMs,
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            locationLat = locationLat,
            locationLng = locationLng,
            pollJson = pollData?.let { json.encodeToString(it) },
            contactBid = contactBid,
            contactName = contactName,
            replyToId = replyTo?.id,
            replyPreview = replyTo?.plaintextPreview?.take(60),
            state = "pending",
            isSilent = isSilent,
            effectType = effectType,
            viewOnce = isFlash,
            expiresAtEpochMs = expiresAt,
            createdAtEpochMs = now,
        )
        database.messageDao().upsert(message)
        val previewLabel = when (finalType) {
            "flash" -> "⚡ Flash message"
            "image" -> "📷 Photo"
            "video" -> "🎬 Video"
            "round_video" -> "⭕ Video message"
            "voice" -> "🎤 Voice message"
            "audio" -> "🎵 ${fileName ?: plaintext}"
            "file" -> "📎 ${fileName ?: plaintext}"
            "location" -> "📍 Location"
            "contact" -> "👤 ${contactName ?: plaintext}"
            "gif" -> "GIF • $plaintext"
            else -> plaintext
        }
        database.chatDao().upsert(
            chat.copy(
                lastMessagePreview = previewLabel,
                lastMessageAtEpochMs = now,
                isArchived = false,
                draftText = "",
            ),
        )

        val dto = MessageEnvelopeDto(
            id = msgId,
            chatId = chatId,
            senderId = crypto.hashPhoneForDiscovery(userPrefs.userId),
            recipientId = crypto.hashPhoneForDiscovery(chat.peerId),
            ciphertext = envelope.ciphertextBase64,
            ratchetHeader = envelope.ratchetHeaderBase64,
            contentType = message.contentType,
            viewOnce = isFlash,
            createdAt = Instant.ofEpochMilli(now).toString(),
            state = "pending",
        )

        scope.launch {
            transport.sendEncryptedEnvelope(chatId, dto)
            delay(250)
            database.messageDao().updateState(msgId, "delivered")
            if (!userPrefs.ghostMode) {
                delay(450)
                database.messageDao().updateState(msgId, "read")
            }
        }
    }

    suspend fun toggleBlink(messageId: String) {
        val msg = database.messageDao().getMessage(messageId) ?: return
        val next = !msg.blinkedByMe
        val count = if (next) msg.blinkCount + 1 else maxOf(0, msg.blinkCount - 1)
        database.messageDao().updateBlink(messageId, next, count)
    }

    suspend fun toggleReaction(messageId: String, emoji: String) {
        val msg = database.messageDao().getMessage(messageId) ?: return
        val current = runCatching {
            if (msg.reactionsJson.isBlank()) emptyMap()
            else json.decodeFromString<Map<String, Int>>(msg.reactionsJson)
        }.getOrDefault(emptyMap()).toMutableMap()
        if ((current[emoji] ?: 0) > 0) {
            current.remove(emoji)
        } else {
            current[emoji] = 1
        }
        val encoded = if (current.isEmpty()) "" else json.encodeToString(current)
        database.messageDao().updateReactions(messageId, encoded)
    }

    suspend fun shredFlashMessage(messageId: String) {
        database.messageDao().markFlashViewedAndShred(messageId)
    }

    suspend fun votePoll(messageId: String, optionId: String) {
        val msg = database.messageDao().getMessage(messageId) ?: return
        val raw = msg.pollJson ?: return
        val poll = runCatching { json.decodeFromString<PollData>(raw) }.getOrNull() ?: return
        val updated = poll.copy(
            options = poll.options.map { opt ->
                if (opt.id == optionId) {
                    val select = !opt.selectedByMe
                    opt.copy(
                        selectedByMe = select,
                        votes = if (select) opt.votes + 1 else maxOf(0, opt.votes - 1),
                    )
                } else if (!poll.multiSelect && opt.selectedByMe) {
                    opt.copy(selectedByMe = false, votes = maxOf(0, opt.votes - 1))
                } else {
                    opt
                }
            },
        )
        database.messageDao().updatePoll(messageId, json.encodeToString(updated))
    }

    suspend fun toggleChatPin(chatId: String, pinned: Boolean) = database.chatDao().setPinned(chatId, pinned)
    suspend fun toggleChatMute(chatId: String, muted: Boolean) = database.chatDao().setMuted(chatId, muted)
    suspend fun markChatRead(chatId: String) = database.chatDao().markRead(chatId)
    suspend fun archiveChat(chatId: String) = database.chatDao().setArchived(chatId, true)
    suspend fun unarchiveChat(chatId: String) = database.chatDao().setArchived(chatId, false)
    suspend fun deleteChat(chatId: String) {
        database.messageDao().deleteForChat(chatId)
        database.chatDao().deleteChat(chatId)
    }

    suspend fun editMessage(messageId: String, newPlaintext: String) {
        val msg = database.messageDao().getMessage(messageId) ?: return
        val chat = database.chatDao().getChat(msg.chatId) ?: return
        val trimmed = newPlaintext.trim()
        if (trimmed.isEmpty()) return
        val envelope = crypto.encryptMessage(chat.peerId, trimmed)
        database.messageDao().editMessage(
            id = messageId,
            plaintext = trimmed,
            ciphertext = envelope.ciphertextBase64,
            header = envelope.ratchetHeaderBase64,
        )
        if (chat.lastMessageAtEpochMs <= msg.createdAtEpochMs) {
            database.chatDao().upsert(chat.copy(lastMessagePreview = trimmed))
        }
    }

    suspend fun forwardMessage(source: MessageEntity, targetChatId: String) {
        sendMessage(
            chatId = targetChatId,
            plaintext = source.plaintextPreview,
            contentType = source.contentType,
            mediaUri = source.mediaUri,
            mimeType = source.mimeType,
            durationMs = source.durationMs,
            fileName = source.fileName,
            fileSizeBytes = source.fileSizeBytes,
            locationLat = source.locationLat,
            locationLng = source.locationLng,
            contactBid = source.contactBid,
            contactName = source.contactName,
            forceViewOnce = false,
        )
    }

    suspend fun deleteMessage(messageId: String) = database.messageDao().deleteMessage(messageId)
    suspend fun toggleMessagePin(messageId: String, pinned: Boolean) = database.messageDao().setPinned(messageId, pinned)

    suspend fun addMoment(caption: String, mediaUri: String? = null) {
        val p = prefs.preferences.first()
        val now = System.currentTimeMillis()
        database.momentDao().upsert(
            MomentEntity(
                id = UUID.randomUUID().toString(),
                authorId = p.userId.ifBlank { "me" },
                authorName = p.userNickname.ifBlank { "You" },
                authorBid = p.userBid.ifBlank { "bID_me" },
                caption = caption,
                mediaUri = mediaUri,
                createdAtEpochMs = now,
                expiresAtEpochMs = now + 86_400_000L,
                viewed = true,
            ),
        )
    }

    suspend fun markMomentViewed(id: String) = database.momentDao().markViewed(id)

    suspend fun recordMissedCall(chatId: String, callType: String) {
        val label = if (callType == "video") "Missed video call" else "Missed voice call"
        sendMessage(chatId = chatId, plaintext = label, contentType = "missed_call", forceViewOnce = false)
    }

    suspend fun recordCallSummary(chatId: String, isVideo: Boolean, missed: Boolean, durationSec: Int) {
        if (missed) {
            recordMissedCall(chatId, if (isVideo) "video" else "voice")
            return
        }
        val mm = durationSec / 60
        val ss = durationSec % 60
        val dur = String.format("%02d:%02d", mm, ss)
        val label = if (isVideo) "Video call • $dur" else "Voice call • $dur"
        sendMessage(
            chatId = chatId,
            plaintext = label,
            contentType = "call",
            durationMs = durationSec * 1000L,
            forceViewOnce = false,
        )
    }

    suspend fun simulatePullRefresh() {
        delay(650)
        database.messageDao().deleteExpired(System.currentTimeMillis())
    }
}

class PeopleRepository(
    private val database: BlikDatabase,
    private val transport: MessageTransport,
    private val crypto: CryptoProvider,
) {
    fun observeContacts(): Flow<List<ContactEntity>> = database.contactDao().observeContacts()
    fun searchLocal(query: String): Flow<List<ContactEntity>> = database.contactDao().searchContacts(query)
    fun observeCallHistory(): Flow<List<CallHistoryEntity>> = database.callHistoryDao().observeCallHistory()

    suspend fun syncDeviceContacts(context: Context): Int = withContext(Dispatchers.IO) {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return@withContext 0

        database.contactDao().deleteSeededFakeContacts()

        val collected = linkedMapOf<String, ContactEntity>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                while (cursor.moveToNext()) {
                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawPhone = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    val photo = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    val normalizedPhone = normalizePhone(rawPhone)
                    if (normalizedPhone.length < 5) continue
                    val id = "dev_$normalizedPhone"
                    if (collected.containsKey(id)) continue

                    val existing = database.contactDao().getContactById(id)
                    val displayName = rawName.ifBlank { rawPhone }
                    collected[id] = ContactEntity(
                        id = id,
                        bID = existing?.bID.orEmpty(),
                        nickname = displayName,
                        phoneNumber = rawPhone.ifBlank { normalizedPhone },
                        avatarUrl = photo ?: existing?.avatarUrl,
                        identityKey = existing?.identityKey ?: "psi_${crypto.hashPhoneForDiscovery(normalizedPhone).take(12)}",
                        isAdded = existing?.isAdded ?: true,
                        isOnBlik = existing?.isOnBlik ?: false,
                        fromDeviceContacts = true,
                        isOnline = existing?.isOnline ?: false,
                        lastSeenEpochMs = existing?.lastSeenEpochMs ?: System.currentTimeMillis(),
                    )
                }
            }
        }

        if (collected.isNotEmpty()) {
            database.contactDao().upsertAll(collected.values.toList())
        }
        collected.size
    }

    suspend fun addContactByBid(rawHandle: String, nicknameInput: String): ContactEntity {
        val clean = rawHandle.trim().removePrefix("@").removePrefix("https://blik.app/u/")
        val normalizedBid = if (clean.startsWith("bID_", ignoreCase = true)) {
            "bID_${clean.substring(4)}"
        } else {
            "bID_${clean.lowercase()}"
        }
        val existing = database.contactDao().getContactByBid(normalizedBid)
        val remoteMatch = transport.searchUsers(normalizedBid.removePrefix("bID_"))
            .getOrDefault(emptyList())
            .firstOrNull { it.bID.equals(normalizedBid, ignoreCase = true) }

        val contact = ContactEntity(
            id = existing?.id ?: remoteMatch?.id ?: "bid_${normalizedBid.lowercase()}",
            bID = remoteMatch?.bID ?: normalizedBid,
            nickname = nicknameInput.trim().ifBlank { remoteMatch?.nickname ?: normalizedBid },
            phoneNumber = existing?.phoneNumber,
            avatarUrl = remoteMatch?.avatarUrl ?: existing?.avatarUrl,
            identityKey = remoteMatch?.identityKey ?: existing?.identityKey ?: "k_${normalizedBid.lowercase()}",
            isAdded = true,
            isOnBlik = true,
            fromDeviceContacts = existing?.fromDeviceContacts ?: false,
            isOnline = remoteMatch?.isOnline ?: false,
            lastSeenEpochMs = System.currentTimeMillis(),
        )
        database.contactDao().upsert(contact)
        return contact
    }

    suspend fun searchRemoteAndSync(query: String) {
        val remote = transport.searchUsers(query).getOrDefault(emptyList())
        if (remote.isNotEmpty()) {
            database.contactDao().upsertAll(
                remote.map { u ->
                    ContactEntity(
                        id = u.id,
                        bID = u.bID,
                        nickname = u.nickname,
                        avatarUrl = u.avatarUrl,
                        identityKey = u.identityKey ?: "k_${u.bID}",
                        isAdded = false,
                        isOnBlik = true,
                        isOnline = u.isOnline,
                    )
                },
            )
        }
    }

    suspend fun toggleContactAdded(contactId: String, added: Boolean) {
        database.contactDao().setAdded(contactId, added)
    }

    suspend fun recordCall(
        peerId: String,
        peerBid: String,
        peerName: String,
        peerPhone: String?,
        peerAvatarUrl: String?,
        isVideo: Boolean,
        direction: String = "outgoing",
        durationSec: Int = 0,
    ): String {
        val callId = UUID.randomUUID().toString()
        runCatching {
            transport.initiateCall(
                calleeId = peerId,
                type = if (isVideo) "video" else "voice",
            )
        }
        database.callHistoryDao().upsert(
            CallHistoryEntity(
                id = callId,
                peerId = peerId,
                peerBid = peerBid,
                peerName = peerName,
                peerPhone = peerPhone,
                peerAvatarUrl = peerAvatarUrl,
                isVideo = isVideo,
                direction = direction,
                durationSec = durationSec,
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
        return callId
    }

    suspend fun updateCallOutcome(callId: String, direction: String, durationSec: Int) {
        if (callId.isBlank()) return
        database.callHistoryDao().updateOutcome(callId, direction, durationSec)
    }

    suspend fun deleteCallHistory(callId: String) {
        database.callHistoryDao().deleteCall(callId)
    }

    suspend fun clearCallHistory() {
        database.callHistoryDao().clearAll()
    }

    private fun normalizePhone(raw: String): String {
        val hasPlus = raw.trim().startsWith("+")
        val digits = raw.filter { it.isDigit() }
        return if (hasPlus && digits.isNotEmpty()) "+$digits" else digits
    }
}

class SettingsRepository(
    private val prefs: BlikPreferencesStore,
    private val database: BlikDatabase,
    private val crypto: CryptoProvider,
) {
    val preferences: Flow<BlikUserPreferences> = prefs.preferences
    val sessions: Flow<List<DeviceSessionEntity>> = database.sessionDao().observeSessions()

    fun getSafetyNumber(): String = crypto.safetyFingerprint()

    suspend fun terminateSession(sessionId: String) = database.sessionDao().deleteSession(sessionId)

    fun clearLocalCache(context: Context): Long {
        val cacheDir = context.cacheDir
        val freed = cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        return freed
    }

    fun getCacheSizeBytes(context: Context): Long =
        context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

class BlikAppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val tokenStore: AndroidSecureTokenStore = AndroidSecureTokenStore(appContext)
    val cryptoProvider: CryptoProvider = BlikSignalCryptoProvider(tokenStore)
    val preferencesStore: BlikPreferencesStore = BlikPreferencesStore(appContext)
    val database: BlikDatabase = BlikDatabase.create(appContext, tokenStore)

    private val okHttpClient = BlikNetworkFactory.createOkHttpClient(tokenStore, enablePinning = true)
    val apiService: BlikApiService = BlikNetworkFactory.createApiService("https://api.blik.app/v1/", okHttpClient)
    val webSocketClient = BlikWebSocketClient(okHttpClient, "wss://api.blik.app/ws", tokenStore)
    val messageTransport: MessageTransport = HybridMessageTransport(
        api = apiService,
        wsClient = webSocketClient,
        liveKitUrl = "wss://rtc.blik.app",
        tenorApiKey = "",
    )

    val authRepository = AuthRepository(
        appContext = appContext,
        transport = messageTransport,
        crypto = cryptoProvider,
        tokenStore = tokenStore,
        prefs = preferencesStore,
        database = database,
        wsClient = webSocketClient,
    )
    val chatRepository = ChatRepository(
        appContext = appContext,
        database = database,
        crypto = cryptoProvider,
        transport = messageTransport,
        prefs = preferencesStore,
    ).apply {
        attachRealtimeListener(webSocketClient)
    }
    val peopleRepository = PeopleRepository(
        database = database,
        transport = messageTransport,
        crypto = cryptoProvider,
    )
    val settingsRepository = SettingsRepository(
        prefs = preferencesStore,
        database = database,
        crypto = cryptoProvider,
    )

    companion object {
        @Volatile
        private var instance: BlikAppContainer? = null

        fun get(context: Context): BlikAppContainer {
            return instance ?: synchronized(this) {
                instance ?: BlikAppContainer(context).also { instance = it }
            }
        }
    }
}
