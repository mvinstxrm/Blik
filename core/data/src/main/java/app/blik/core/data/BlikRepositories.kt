package app.blik.core.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import app.blik.core.crypto.AndroidSecureTokenStore
import app.blik.core.crypto.BlikSignalCryptoProvider
import app.blik.core.crypto.CryptoProvider
import app.blik.core.crypto.SecureTokenStore
import app.blik.core.network.BlikApiService
import app.blik.core.network.BlikNetworkFactory
import app.blik.core.network.BlikWebSocketClient
import app.blik.core.network.HybridMessageTransport
import app.blik.core.network.MessageTransport
import app.blik.core.ui.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class AuthRepository(
    private val appContext: Context,
    private val crypto: CryptoProvider,
    private val tokenStore: SecureTokenStore,
    private val prefs: BlikPreferencesStore,
    private val database: BlikDatabase,
    private val firestoreRepo: FirestoreMessengerRepository,
    private val firebaseAuth: FirebaseAuth,
    private val onBeforeSignOut: () -> Unit,
) {
    val preferences: Flow<BlikUserPreferences> = prefs.preferences
    val authState: Flow<FirebaseUser?> = firebaseAuth.authStateFlow()

    suspend fun syncOrCheckRemoteProfile(uid: String): Result<FirestoreUserProfile?> {
        return firestoreRepo.fetchOwnProfile(uid).map { profile ->
            if (profile != null) {
                prefs.setLoggedInUser(
                    userId = profile.userId,
                    bId = profile.bID,
                    nickname = profile.nickname,
                    avatarUrl = profile.avatarUrl,
                    phone = profile.email.orEmpty(),
                    memberSinceEpochMs = profile.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                )
                if (profile.status.isNotBlank()) {
                    prefs.updateProfile(status = profile.status)
                }
                ensureWorkspaceReady()
                firestoreRepo.updateProfile(online = true)
            }
            profile
        }
    }

    suspend fun checkBidAvailable(handle: String): Boolean {
        return firestoreRepo.isBidAvailable(handle).getOrDefault(false)
    }

    suspend fun claimProfileAndBid(
        nickname: String,
        rawHandle: String,
        email: String?,
        avatarUrl: String?,
    ): Result<FirestoreUserProfile> {
        val bundle = crypto.ensureIdentityKeys()
        return firestoreRepo.claimProfileAndBid(
            nickname = nickname,
            rawHandle = rawHandle,
            email = email,
            avatarUrl = avatarUrl,
            identityKey = bundle.identityKeyBase64,
        ).onSuccess { profile ->
            prefs.setLoggedInUser(
                userId = profile.userId,
                bId = profile.bID,
                nickname = profile.nickname,
                avatarUrl = avatarUrl ?: profile.avatarUrl,
                phone = profile.email.orEmpty(),
                memberSinceEpochMs = profile.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            )
            ensureWorkspaceReady()
        }
    }

    suspend fun updateProfileRemote(
        nickname: String? = null,
        status: String? = null,
        avatarUrl: String? = null,
    ) {
        prefs.updateProfile(
            nickname = nickname?.trim()?.take(32),
            avatarUrl = avatarUrl,
            status = status?.trim()?.take(48),
        )
        if (firebaseAuth.currentUser != null) {
            firestoreRepo.updateProfile(
                nickname = nickname,
                status = status,
                avatarUrl = avatarUrl,
            )
        }
    }

    suspend fun ensureWorkspaceReady() {
        val now = System.currentTimeMillis()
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
            val welcomeText = "Welcome to Blik.\n\nYour Curve25519 identity key & 100 one-time pre-keys are active inside Android Keystore. Add friends by their bID to chat in real time across devices."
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
                    deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                    platform = "Android ${android.os.Build.VERSION.RELEASE}",
                    lastActiveEpochMs = now,
                    isCurrent = true,
                ),
            ),
        )
    }

    suspend fun panicWipe(credentialManager: CredentialManager? = null) {
        withContext(NonCancellable) {
            onBeforeSignOut()
            val currentUser = firebaseAuth.currentUser
            val p = runCatching { prefs.preferences.first() }.getOrNull()
            if (currentUser != null) {
                val bidLower = BlikBidUtils.normalizeHandleOnly(p?.userBid.orEmpty())
                runCatching { firestoreRepo.deleteUserAccountData(currentUser.uid, bidLower) }
            }
            if (credentialManager != null) {
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
            }
            firebaseAuth.signOut()
            crypto.cryptoEraseAll()
            database.clearAllTables()
            prefs.clearAll()
        }
    }

    suspend fun logout(credentialManager: CredentialManager? = null) {
        withContext(NonCancellable) {
            onBeforeSignOut()
            if (firebaseAuth.currentUser != null) {
                runCatching { firestoreRepo.updateProfile(online = false) }
            }
            if (credentialManager != null) {
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
            }
            firebaseAuth.signOut()
            tokenStore.putString("access_jwt", null)
            tokenStore.putString("refresh_jwt", null)
            prefs.logout()
        }
    }
}

class ChatRepository(
    private val appContext: Context,
    private val database: BlikDatabase,
    private val crypto: CryptoProvider,
    private val prefs: BlikPreferencesStore,
    private val firestoreRepo: FirestoreMessengerRepository,
    private val firebaseAuth: FirebaseAuth,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private var chatsSyncJob: Job? = null
    private var activeChatSyncJob: Job? = null
    @Volatile
    private var activeOpenChatId: String? = null

    private val _cloudError = MutableStateFlow<String?>(null)
    val cloudError: StateFlow<String?> = _cloudError.asStateFlow()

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

    fun clearCloudError() {
        _cloudError.value = null
    }

    fun startCloudSync(uid: String) {
        if (uid.isBlank()) return
        chatsSyncJob?.cancel()
        chatsSyncJob = scope.launch {
            firestoreRepo.observeChats(uid)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _cloudError.value = error.localizedMessage ?: "Failed to sync chats"
                }
                .collect { remoteChats ->
                    remoteChats.forEach { fc ->
                        val p1IsMe = fc.p1Uid == uid
                        val peerUid = if (p1IsMe) fc.p2Uid else fc.p1Uid
                        val peerBid = if (p1IsMe) fc.p2Bid else fc.p1Bid
                        val peerName = if (p1IsMe) fc.p2Name else fc.p1Name
                        val remoteUpdatedMs = fc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        val existing = database.chatDao().getChat(fc.id)

                        val unread = if (existing == null) {
                            if (fc.lastSenderUid.isNotBlank() && fc.lastSenderUid != uid && activeOpenChatId != fc.id) 1 else 0
                        } else {
                            val hasNewIncoming = fc.lastSenderUid.isNotBlank() &&
                                fc.lastSenderUid != uid &&
                                activeOpenChatId != fc.id &&
                                remoteUpdatedMs > existing.lastMessageAtEpochMs
                            if (hasNewIncoming) existing.unreadCount + 1 else existing.unreadCount
                        }

                        database.chatDao().upsert(
                            ChatEntity(
                                id = fc.id,
                                peerId = peerUid,
                                peerBid = peerBid,
                                peerName = peerName,
                                peerAvatarUrl = existing?.peerAvatarUrl,
                                isSystemChannel = false,
                                isVerified = true,
                                isPinned = existing?.isPinned ?: false,
                                isMuted = existing?.isMuted ?: false,
                                isArchived = existing?.isArchived ?: false,
                                unreadCount = unread,
                                lastMessagePreview = fc.lastMessagePreview,
                                lastMessageAtEpochMs = maxOf(existing?.lastMessageAtEpochMs ?: 0L, remoteUpdatedMs),
                                draftText = existing?.draftText.orEmpty(),
                            ),
                        )
                    }
                }
        }
    }

    fun startChatMessagesSync(chatId: String, uid: String) {
        activeOpenChatId = chatId
        scope.launch {
            database.chatDao().markRead(chatId)
        }
        if (!isRemoteSharedChat(chatId) || uid.isBlank()) return
        activeChatSyncJob?.cancel()
        activeChatSyncJob = scope.launch {
            firestoreRepo.observeMessages(chatId, uid)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _cloudError.value = error.localizedMessage ?: "Failed to sync messages"
                }
                .collect { remoteMessages ->
                    val ghostMode = runCatching { prefs.preferences.first().ghostMode }.getOrDefault(false)
                    remoteMessages.forEach { fm ->
                        val localExisting = database.messageDao().getMessage(fm.id)
                        val createdMs = fm.createdAt?.toDate()?.time ?: localExisting?.createdAtEpochMs ?: System.currentTimeMillis()
                        val entity = MessageEntity(
                            id = fm.id,
                            chatId = fm.chatId.ifBlank { chatId },
                            senderId = fm.senderUid,
                            isOutgoing = fm.senderUid == uid,
                            contentType = fm.contentType,
                            plaintextPreview = fm.plaintextPreview,
                            ciphertextBase64 = fm.ciphertextBase64,
                            ratchetHeaderBase64 = fm.ratchetHeaderBase64,
                            mediaUri = fm.mediaUri ?: localExisting?.mediaUri,
                            durationMs = localExisting?.durationMs ?: 0L,
                            fileName = localExisting?.fileName,
                            fileSizeBytes = localExisting?.fileSizeBytes ?: 0L,
                            locationLat = fm.locationLat,
                            locationLng = fm.locationLng,
                            pollJson = fm.pollJson,
                            contactBid = fm.contactBid,
                            contactName = fm.contactName,
                            replyToId = fm.replyToId,
                            replyPreview = fm.replyPreview,
                            state = fm.state,
                            isPinned = fm.pinned,
                            blinkedByMe = localExisting?.blinkedByMe ?: false,
                            blinkCount = fm.blinkCount.toInt(),
                            reactionsJson = fm.reactionsJson,
                            isSilent = fm.silent,
                            effectType = fm.effectType,
                            viewOnce = fm.viewOnce,
                            viewed = fm.viewed,
                            isEdited = fm.edited,
                            expiresAtEpochMs = fm.expiresAtEpochMs,
                            createdAtEpochMs = createdMs,
                        )
                        database.messageDao().upsert(entity)

                        if (fm.senderUid != uid && fm.state == "sent") {
                            val targetState = if (ghostMode) "delivered" else "read"
                            firestoreRepo.updateMessageInteraction(
                                chatId = chatId,
                                messageId = fm.id,
                                fields = mapOf("state" to targetState),
                            )
                        }
                    }
                }
        }
    }

    fun stopActiveChatMessagesSync(chatId: String) {
        if (activeOpenChatId == chatId) {
            activeOpenChatId = null
            activeChatSyncJob?.cancel()
            activeChatSyncJob = null
        }
    }

    fun stopCloudSync() {
        chatsSyncJob?.cancel()
        chatsSyncJob = null
        activeChatSyncJob?.cancel()
        activeChatSyncJob = null
        activeOpenChatId = null
    }

    private fun isRemoteSharedChat(chatId: String): Boolean {
        return chatId.contains("__") && chatId != "chat_blink_alerts" && chatId != "chat_saved_messages"
    }

    suspend fun openOrCreateChat(contact: ContactEntity): String {
        val myUid = firebaseAuth.currentUser?.uid
        val isRealRemotePeer = !myUid.isNullOrBlank() &&
            contact.id.isNotBlank() &&
            contact.id != myUid &&
            !contact.id.startsWith("dev_") &&
            !contact.id.startsWith("bid_") &&
            !contact.id.startsWith("bID_")

        if (isRealRemotePeer && myUid != null) {
            val userPrefs = prefs.preferences.first()
            val remoteChatId = firestoreRepo.ensureSharedChat(
                myBid = userPrefs.userBid,
                myName = userPrefs.userNickname,
                peerUid = contact.id,
                peerBid = contact.bID,
                peerName = contact.nickname,
            ).getOrElse { BlikBidUtils.deterministicPairId(myUid, contact.id) }

            val existing = database.chatDao().getChat(remoteChatId)
            if (existing == null) {
                database.chatDao().upsert(
                    ChatEntity(
                        id = remoteChatId,
                        peerId = contact.id,
                        peerBid = contact.bID,
                        peerName = contact.nickname,
                        peerAvatarUrl = contact.avatarUrl,
                        isSystemChannel = false,
                        isVerified = true,
                        lastMessagePreview = "End-to-end encrypted chat started",
                        lastMessageAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
            return remoteChatId
        }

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
        val myUid = firebaseAuth.currentUser?.uid
        val resolvedPeerEntry = if (
            !myUid.isNullOrBlank() &&
            (peerId.startsWith("bid_", true) || peerId.startsWith("bID_") || peerId == peerBid) &&
            peerBid.isNotBlank()
        ) {
            firestoreRepo.lookupUserByBid(peerBid).getOrNull()
        } else {
            null
        }
        val effectivePeerUid = resolvedPeerEntry?.userId ?: peerId
        val effectivePeerName = resolvedPeerEntry?.nickname ?: peerName
        val effectivePeerBid = resolvedPeerEntry?.bID ?: peerBid

        val isRealRemotePeer = !myUid.isNullOrBlank() &&
            effectivePeerUid.isNotBlank() &&
            effectivePeerUid != myUid &&
            !effectivePeerUid.startsWith("dev_") &&
            !effectivePeerUid.startsWith("bid_") &&
            !effectivePeerUid.startsWith("bID_")

        if (isRealRemotePeer && myUid != null) {
            val userPrefs = prefs.preferences.first()
            val remoteChatId = firestoreRepo.ensureSharedChat(
                myBid = userPrefs.userBid,
                myName = userPrefs.userNickname,
                peerUid = effectivePeerUid,
                peerBid = effectivePeerBid,
                peerName = effectivePeerName,
            ).getOrElse { BlikBidUtils.deterministicPairId(myUid, effectivePeerUid) }

            if (database.chatDao().getChat(remoteChatId) == null) {
                database.chatDao().upsert(
                    ChatEntity(
                        id = remoteChatId,
                        peerId = effectivePeerUid,
                        peerBid = effectivePeerBid.ifBlank { effectivePeerUid },
                        peerName = effectivePeerName,
                        peerAvatarUrl = avatarUrl ?: resolvedPeerEntry?.avatarUrl,
                        isSystemChannel = false,
                        isVerified = true,
                        lastMessagePreview = "End-to-end encrypted chat started",
                        lastMessageAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
            return remoteChatId
        }

        val safeKey = effectivePeerUid.replace(Regex("[^A-Za-z0-9_+]"), "_")
        val chatId = "chat_$safeKey"
        if (database.chatDao().getChat(chatId) == null) {
            database.chatDao().upsert(
                ChatEntity(
                    id = chatId,
                    peerId = effectivePeerUid,
                    peerBid = effectivePeerBid.ifBlank { effectivePeerUid },
                    peerName = effectivePeerName,
                    peerAvatarUrl = avatarUrl,
                    isSystemChannel = false,
                    isVerified = effectivePeerBid.startsWith("bID_"),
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
        val myUid = firebaseAuth.currentUser?.uid ?: userPrefs.userId.ifBlank { "me" }
        val isRemote = isRemoteSharedChat(chatId) && firebaseAuth.currentUser != null

        val finalType = if (isFlash) "flash" else contentType
        val encodedPoll = pollData?.let { json.encodeToString(it) }
        val replySnippet = replyTo?.plaintextPreview?.take(60)
        val message = MessageEntity(
            id = msgId,
            chatId = chatId,
            senderId = myUid,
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
            pollJson = encodedPoll,
            contactBid = contactBid,
            contactName = contactName,
            replyToId = replyTo?.id,
            replyPreview = replySnippet,
            state = if (isRemote) "pending" else "delivered",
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

        if (isRemote) {
            val participants = BlikBidUtils.sortedParticipants(myUid, chat.peerId)
            firestoreRepo.sendMessage(
                chatId = chatId,
                messageId = msgId,
                participantUids = participants,
                senderBid = userPrefs.userBid,
                previewLabel = previewLabel,
                contentType = finalType,
                plaintextPreview = plaintext,
                ciphertextBase64 = envelope.ciphertextBase64,
                ratchetHeaderBase64 = envelope.ratchetHeaderBase64,
                replyToId = replyTo?.id,
                replyPreview = replySnippet,
                pollJson = encodedPoll,
                contactBid = contactBid,
                contactName = contactName,
                locationLat = locationLat,
                locationLng = locationLng,
                effectType = effectType,
                mediaUri = mediaUri,
                viewOnce = isFlash,
                silent = isSilent,
                expiresAtEpochMs = expiresAt,
            ).onSuccess {
                database.messageDao().updateState(msgId, "sent")
            }.onFailure { err ->
                _cloudError.value = err.localizedMessage ?: "Failed to send message"
            }
        }
    }

    suspend fun toggleBlink(messageId: String) {
        val msg = database.messageDao().getMessage(messageId) ?: return
        val next = !msg.blinkedByMe
        val count = if (next) msg.blinkCount + 1 else maxOf(0, msg.blinkCount - 1)
        database.messageDao().updateBlink(messageId, next, count)
        if (isRemoteSharedChat(msg.chatId) && firebaseAuth.currentUser != null) {
            firestoreRepo.updateMessageInteraction(
                chatId = msg.chatId,
                messageId = messageId,
                fields = mapOf("blinkCount" to count.toLong()),
            )
        }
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
        if (isRemoteSharedChat(msg.chatId) && firebaseAuth.currentUser != null) {
            firestoreRepo.updateMessageInteraction(
                chatId = msg.chatId,
                messageId = messageId,
                fields = mapOf("reactionsJson" to encoded),
            )
        }
    }

    suspend fun shredFlashMessage(messageId: String) {
        val msg = database.messageDao().getMessage(messageId)
        database.messageDao().markFlashViewedAndShred(messageId)
        if (msg != null && isRemoteSharedChat(msg.chatId) && firebaseAuth.currentUser != null) {
            firestoreRepo.updateMessageInteraction(
                chatId = msg.chatId,
                messageId = messageId,
                fields = mapOf(
                    "viewed" to true,
                    "plaintextPreview" to "",
                    "ciphertextBase64" to "",
                ),
            )
        }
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
        val updatedJson = json.encodeToString(updated)
        database.messageDao().updatePoll(messageId, updatedJson)
        if (isRemoteSharedChat(msg.chatId) && firebaseAuth.currentUser != null) {
            firestoreRepo.updateMessageInteraction(
                chatId = msg.chatId,
                messageId = messageId,
                fields = mapOf("pollJson" to updatedJson),
            )
        }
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
        if (isRemoteSharedChat(msg.chatId) && firebaseAuth.currentUser?.uid == msg.senderId) {
            firestoreRepo.updateMessageInteraction(
                chatId = msg.chatId,
                messageId = messageId,
                fields = mapOf(
                    "plaintextPreview" to trimmed,
                    "ciphertextBase64" to envelope.ciphertextBase64,
                    "ratchetHeaderBase64" to envelope.ratchetHeaderBase64,
                    "edited" to true,
                ),
            )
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

    suspend fun deleteMessage(messageId: String) {
        val msg = database.messageDao().getMessage(messageId)
        database.messageDao().deleteMessage(messageId)
        if (msg != null && isRemoteSharedChat(msg.chatId) && firebaseAuth.currentUser != null) {
            firestoreRepo.deleteRemoteMessage(msg.chatId, messageId)
        }
    }

    suspend fun toggleMessagePin(messageId: String, pinned: Boolean) {
        val msg = database.messageDao().getMessage(messageId)
        database.messageDao().setPinned(messageId, pinned)
        if (msg != null && isRemoteSharedChat(msg.chatId) && firebaseAuth.currentUser != null) {
            firestoreRepo.updateMessageInteraction(
                chatId = msg.chatId,
                messageId = messageId,
                fields = mapOf("pinned" to pinned),
            )
        }
    }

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
        delay(400)
        database.messageDao().deleteExpired(System.currentTimeMillis())
    }
}

class PeopleRepository(
    private val database: BlikDatabase,
    private val crypto: CryptoProvider,
    private val prefs: BlikPreferencesStore,
    private val firestoreRepo: FirestoreMessengerRepository,
    private val firebaseAuth: FirebaseAuth,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null

    private val _friendRequests = MutableStateFlow<List<FirestoreFriendRequest>>(emptyList())
    val friendRequests: StateFlow<List<FirestoreFriendRequest>> = _friendRequests.asStateFlow()

    private val _incomingCalls = MutableStateFlow<List<FirestoreCallSignal>>(emptyList())
    val incomingCalls: StateFlow<List<FirestoreCallSignal>> = _incomingCalls.asStateFlow()

    fun observeContacts(): Flow<List<ContactEntity>> = database.contactDao().observeContacts()
    fun searchLocal(query: String): Flow<List<ContactEntity>> = database.contactDao().searchContacts(query)
    fun observeCallHistory(): Flow<List<CallHistoryEntity>> = database.callHistoryDao().observeCallHistory()

    fun startCloudSync(uid: String) {
        if (uid.isBlank()) return
        syncJob?.cancel()
        syncJob = scope.launch {
            launch {
                firestoreRepo.observeFriendRequests(uid)
                    .catch { error ->
                        if (error is CancellationException) throw error
                    }
                    .collect { requests ->
                        _friendRequests.value = requests
                        requests.filter { it.status == "accepted" }.forEach { req ->
                            val iAmSender = req.fromUid == uid
                            val peerUid = if (iAmSender) req.toUid else req.fromUid
                            val peerBid = if (iAmSender) req.toBid else req.fromBid
                            val peerName = if (iAmSender) req.toNickname else req.fromNickname
                            val peerKey = if (iAmSender) req.toIdentityKey else req.fromIdentityKey
                            val existing = database.contactDao().getContactById(peerUid)
                            database.contactDao().upsert(
                                ContactEntity(
                                    id = peerUid,
                                    bID = peerBid,
                                    nickname = existing?.nickname?.takeIf { it.isNotBlank() && !it.startsWith("bID_") } ?: peerName,
                                    phoneNumber = existing?.phoneNumber,
                                    avatarUrl = existing?.avatarUrl,
                                    identityKey = peerKey.ifBlank { existing?.identityKey ?: "k_$peerBid" },
                                    isAdded = true,
                                    isOnBlik = true,
                                    fromDeviceContacts = existing?.fromDeviceContacts ?: false,
                                    isOnline = true,
                                    lastSeenEpochMs = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
            }
            launch {
                firestoreRepo.observeIncomingCalls(uid)
                    .catch { error ->
                        if (error is CancellationException) throw error
                    }
                    .collect { signals ->
                        _incomingCalls.value = signals
                    }
            }
        }
    }

    fun stopCloudSync() {
        syncJob?.cancel()
        syncJob = null
        _friendRequests.value = emptyList()
        _incomingCalls.value = emptyList()
    }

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

    suspend fun lookupUserByBid(rawQuery: String): Result<FirestoreBidEntry?> {
        return firestoreRepo.lookupUserByBid(rawQuery)
    }

    suspend fun saveFoundUserAsContact(entry: FirestoreBidEntry, nicknameOverride: String = ""): ContactEntity {
        val existing = database.contactDao().getContactById(entry.userId)
        val contact = ContactEntity(
            id = entry.userId,
            bID = entry.bID,
            nickname = nicknameOverride.trim().ifBlank { entry.nickname },
            phoneNumber = existing?.phoneNumber,
            avatarUrl = entry.avatarUrl ?: existing?.avatarUrl,
            identityKey = entry.identityKey.ifBlank { "k_${entry.bID}" },
            isAdded = true,
            isOnBlik = true,
            fromDeviceContacts = existing?.fromDeviceContacts ?: false,
            isOnline = entry.online,
            lastSeenEpochMs = System.currentTimeMillis(),
        )
        database.contactDao().upsert(contact)
        return contact
    }

    suspend fun sendFriendRequest(target: FirestoreBidEntry): Result<String> {
        val userPrefs = prefs.preferences.first()
        val myKeys = crypto.ensureIdentityKeys()
        return firestoreRepo.sendFriendRequest(
            myBid = userPrefs.userBid,
            myNickname = userPrefs.userNickname,
            myIdentityKey = myKeys.identityKeyBase64,
            target = target,
        )
    }

    suspend fun respondToFriendRequest(request: FirestoreFriendRequest, accept: Boolean): Result<String?> {
        val userPrefs = prefs.preferences.first()
        val myKeys = crypto.ensureIdentityKeys()
        val result = firestoreRepo.respondToFriendRequest(
            request = request,
            accept = accept,
            myBid = userPrefs.userBid,
            myNickname = userPrefs.userNickname,
            myIdentityKey = myKeys.identityKeyBase64,
        )
        if (accept && result.isSuccess) {
            val peerContact = ContactEntity(
                id = request.fromUid,
                bID = request.fromBid,
                nickname = request.fromNickname,
                identityKey = request.fromIdentityKey,
                isAdded = true,
                isOnBlik = true,
                isOnline = true,
                lastSeenEpochMs = System.currentTimeMillis(),
            )
            database.contactDao().upsert(peerContact)
            val chatId = result.getOrNull()
            if (!chatId.isNullOrBlank() && database.chatDao().getChat(chatId) == null) {
                database.chatDao().upsert(
                    ChatEntity(
                        id = chatId,
                        peerId = request.fromUid,
                        peerBid = request.fromBid,
                        peerName = request.fromNickname,
                        isSystemChannel = false,
                        isVerified = true,
                        lastMessagePreview = "End-to-end encrypted chat started",
                        lastMessageAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
        return result
    }

    suspend fun cancelOrRemoveFriend(requestId: String): Result<Unit> {
        return firestoreRepo.cancelOrRemoveFriend(requestId)
    }

    suspend fun addContactByBid(rawHandle: String, nicknameInput: String): Result<ContactEntity> {
        val myUid = firebaseAuth.currentUser?.uid
        return firestoreRepo.lookupUserByBid(rawHandle).mapCatching { found ->
            val target = found ?: throw IllegalStateException("User not found for this bID")
            if (target.userId == myUid) {
                throw IllegalStateException("You cannot add yourself")
            }
            val contact = saveFoundUserAsContact(target, nicknameInput)
            sendFriendRequest(target)
            contact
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
        chatId: String = "",
    ): String {
        val callId = UUID.randomUUID().toString()
        val myUid = firebaseAuth.currentUser?.uid
        val resolvedPeerUid = if (
            !myUid.isNullOrBlank() &&
            (peerId.isBlank() || peerId.startsWith("bid_", true) || peerId.startsWith("bID_")) &&
            peerBid.isNotBlank()
        ) {
            firestoreRepo.lookupUserByBid(peerBid).getOrNull()?.userId ?: peerId
        } else {
            peerId
        }

        if (!myUid.isNullOrBlank() &&
            resolvedPeerUid.isNotBlank() &&
            resolvedPeerUid != myUid &&
            !resolvedPeerUid.startsWith("dev_") &&
            !resolvedPeerUid.startsWith("bid_")
        ) {
            val userPrefs = prefs.preferences.first()
            val deterministicChat = chatId.ifBlank { BlikBidUtils.deterministicPairId(myUid, resolvedPeerUid) }
            runCatching {
                firestoreRepo.createCallSignal(
                    callId = callId,
                    calleeUid = resolvedPeerUid,
                    callerBid = userPrefs.userBid,
                    callerName = userPrefs.userNickname,
                    calleeBid = peerBid,
                    calleeName = peerName,
                    chatId = deterministicChat,
                    video = isVideo,
                )
            }
        }

        database.callHistoryDao().upsert(
            CallHistoryEntity(
                id = callId,
                peerId = resolvedPeerUid,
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
        if (firebaseAuth.currentUser != null) {
            val remoteStatus = if (direction == "missed") "missed" else "ended"
            runCatching {
                firestoreRepo.updateCallSignal(callId, remoteStatus, durationSec)
            }
        }
    }

    suspend fun updateCallSignalStatus(callId: String, status: String, durationSec: Int = 0) {
        if (callId.isBlank() || firebaseAuth.currentUser == null) return
        firestoreRepo.updateCallSignal(callId, status, durationSec)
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

class BlikAppContainer(
    context: Context,
    val firestoreDatabaseId: String,
) {
    val appContext: Context = context.applicationContext
    val tokenStore: AndroidSecureTokenStore = AndroidSecureTokenStore(appContext)
    val cryptoProvider: CryptoProvider = BlikSignalCryptoProvider(tokenStore)
    val preferencesStore: BlikPreferencesStore = BlikPreferencesStore(appContext)
    val database: BlikDatabase = BlikDatabase.create(appContext, tokenStore)

    val firebaseAuth: FirebaseAuth = Firebase.auth
    val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(firestoreDatabaseId)
    val firestoreRepo = FirestoreMessengerRepository(firestore, firebaseAuth)

    private val okHttpClient = BlikNetworkFactory.createOkHttpClient(tokenStore, enablePinning = true)
    val apiService: BlikApiService = BlikNetworkFactory.createApiService("https://api.blik.app/v1/", okHttpClient)
    val webSocketClient = BlikWebSocketClient(okHttpClient, "wss://api.blik.app/ws", tokenStore)
    val messageTransport: MessageTransport = HybridMessageTransport(
        api = apiService,
        wsClient = webSocketClient,
        liveKitUrl = "wss://rtc.blik.app",
        tenorApiKey = "",
    )

    val chatRepository = ChatRepository(
        appContext = appContext,
        database = database,
        crypto = cryptoProvider,
        prefs = preferencesStore,
        firestoreRepo = firestoreRepo,
        firebaseAuth = firebaseAuth,
    )
    val peopleRepository = PeopleRepository(
        database = database,
        crypto = cryptoProvider,
        prefs = preferencesStore,
        firestoreRepo = firestoreRepo,
        firebaseAuth = firebaseAuth,
    )
    val authRepository = AuthRepository(
        appContext = appContext,
        crypto = cryptoProvider,
        tokenStore = tokenStore,
        prefs = preferencesStore,
        database = database,
        firestoreRepo = firestoreRepo,
        firebaseAuth = firebaseAuth,
        onBeforeSignOut = {
            chatRepository.stopCloudSync()
            peopleRepository.stopCloudSync()
        },
    )
    val settingsRepository = SettingsRepository(
        prefs = preferencesStore,
        database = database,
        crypto = cryptoProvider,
    )

    companion object {
        @Volatile
        private var instance: BlikAppContainer? = null

        fun init(context: Context, firestoreDatabaseId: String): BlikAppContainer {
            return instance ?: synchronized(this) {
                instance ?: BlikAppContainer(context.applicationContext, firestoreDatabaseId).also {
                    instance = it
                }
            }
        }

        fun get(context: Context, firestoreDatabaseId: String): BlikAppContainer =
            init(context, firestoreDatabaseId)

        fun getOrNull(): BlikAppContainer? = instance
    }
}
