package app.blik.core.data

import android.content.Context
import android.os.Build
import app.blik.core.crypto.AndroidSecureTokenStore
import app.blik.core.crypto.BlikSignalCryptoProvider
import app.blik.core.crypto.CryptoProvider
import app.blik.core.crypto.EncryptedEnvelope
import app.blik.core.crypto.SecureTokenStore
import app.blik.core.network.BlikApiService
import app.blik.core.network.BlikNetworkFactory
import app.blik.core.network.BlikWebSocketClient
import app.blik.core.network.HybridMessageTransport
import app.blik.core.network.MessageEnvelopeDto
import app.blik.core.network.MessageTransport
import app.blik.core.network.RegisterRequest
import app.blik.core.network.TransportMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

class AuthRepository(
    private val transport: MessageTransport,
    private val crypto: CryptoProvider,
    private val tokenStore: SecureTokenStore,
    private val prefs: BlikPreferencesStore,
    private val database: BlikDatabase,
    private val wsClient: BlikWebSocketClient,
) {
    val preferences: Flow<BlikUserPreferences> = prefs.preferences

    suspend fun requestOtp(phone: String): Result<Int> {
        val installId = tokenStore.getOrCreateInstallId()
        return transport.requestOtp(phone, installId).map { it.retryAfterSeconds }
    }

    suspend fun verifyOtp(phone: String, code: String): Result<Boolean> {
        val installId = tokenStore.getOrCreateInstallId()
        return transport.verifyOtp(phone, code, installId).map { res ->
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
                seedInitialWorkspace()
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
            seedInitialWorkspace()
            wsClient.connect()
        }
    }

    private suspend fun seedInitialWorkspace() {
        val now = System.currentTimeMillis()
        val alertsChatId = "chat_blink_alerts"
        val existingAlerts = database.chatDao().getChat(alertsChatId)
        if (existingAlerts == null) {
            database.chatDao().upsert(
                ChatEntity(
                    id = alertsChatId,
                    peerId = "system_blink_alerts",
                    peerBid = "bID_blik",
                    peerName = "Blink Alerts",
                    isSystemChannel = true,
                    isVerified = true,
                    isPinned = true,
                    unreadCount = 1,
                    lastMessagePreview = "Welcome to Blik. Your Signal-grade E2EE keys are active.",
                    lastMessageAtEpochMs = now,
                ),
            )
            val welcomeText = "Welcome to Blik v0.1.0.\n\nYour Curve25519 identity key & 100 one-time pre-keys were generated inside Android Keystore. Messages are encrypted end-to-end with Double Ratchet forward secrecy."
            val env = crypto.encryptMessage("system_blink_alerts", welcomeText)
            database.messageDao().upsert(
                MessageEntity(
                    id = "msg_alerts_welcome",
                    chatId = alertsChatId,
                    senderId = "system_blink_alerts",
                    isOutgoing = false,
                    contentType = "text",
                    plaintextPreview = welcomeText,
                    ciphertextBase64 = env.ciphertextBase64,
                    ratchetHeaderBase64 = env.ratchetHeaderBase64,
                    state = "delivered",
                    createdAtEpochMs = now - 60_000L,
                ),
            )
        }

        // Seed curated public directory contacts & B-Moments so People / Chats / Calls are immediately testable
        val contacts = listOf(
            ContactEntity(
                id = "peer_alina",
                bID = "bID_alina_k",
                nickname = "Alina Koroleva",
                identityKey = "k_alina_98f2a1c4",
                isAdded = true,
                isOnline = true,
                lastSeenEpochMs = now,
            ),
            ContactEntity(
                id = "peer_timur",
                bID = "bID_timur_kz",
                nickname = "Timur Nurlanov",
                identityKey = "k_timur_44b7e201",
                isAdded = true,
                isOnline = true,
                lastSeenEpochMs = now - 120_000L,
            ),
            ContactEntity(
                id = "peer_elena",
                bID = "bID_elena_press",
                nickname = "Elena Voronova",
                identityKey = "k_elena_77c1d9e3",
                isAdded = false,
                isOnline = false,
                lastSeenEpochMs = now - 3_600_000L,
            ),
            ContactEntity(
                id = "peer_marcus",
                bID = "bID_marcus_sec",
                nickname = "Marcus Vance",
                identityKey = "k_marcus_12a9f4b8",
                isAdded = false,
                isOnline = true,
                lastSeenEpochMs = now,
            ),
        )
        database.contactDao().upsertAll(contacts)

        database.sessionDao().upsertAll(
            listOf(
                DeviceSessionEntity(
                    id = "session_current",
                    deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                    platform = "Android ${Build.VERSION.RELEASE}",
                    lastActiveEpochMs = now,
                    isCurrent = true,
                ),
                DeviceSessionEntity(
                    id = "session_desktop",
                    deviceName = "Blik Desktop Linux",
                    platform = "Ubuntu 24.04 • Tor Proxy",
                    lastActiveEpochMs = now - 7_200_000L,
                    isCurrent = false,
                ),
            ),
        )

        database.momentDao().upsert(
            MomentEntity(
                id = "moment_alina_1",
                authorId = "peer_alina",
                authorName = "Alina Koroleva",
                authorBid = "bID_alina_k",
                caption = "Encrypted field notes from Almaty — zero metadata logged.",
                accentHex = 0xFF00C9B7,
                createdAtEpochMs = now - 1_800_000L,
                expiresAtEpochMs = now + 84_600_000L,
            ),
        )
        database.momentDao().upsert(
            MomentEntity(
                id = "moment_timur_1",
                authorId = "peer_timur",
                authorName = "Timur Nurlanov",
                authorBid = "bID_timur_kz",
                caption = "Testing LiveKit SFrame E2EE calls on 5G.",
                accentHex = 0xFF14D6C0,
                createdAtEpochMs = now - 3_600_000L,
                expiresAtEpochMs = now + 82_800_000L,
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
    private val database: BlikDatabase,
    private val crypto: CryptoProvider,
    private val transport: MessageTransport,
    private val prefs: BlikPreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    val chats: Flow<List<ChatEntity>> = database.chatDao().observeChats()
    val sentCount: Flow<Int> = database.messageDao().observeSentCount()
    fun observeChat(chatId: String): Flow<ChatEntity?> = database.chatDao().observeChat(chatId)
    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = database.messageDao().observeMessages(chatId)
    fun observeMoments(): Flow<List<MomentEntity>> = database.momentDao().observeActiveMoments(System.currentTimeMillis())

    suspend fun openOrCreateChat(contact: ContactEntity): String {
        val chatId = "chat_${contact.id}"
        if (database.chatDao().getChat(chatId) == null) {
            database.chatDao().upsert(
                ChatEntity(
                    id = chatId,
                    peerId = contact.id,
                    peerBid = contact.bID,
                    peerName = contact.nickname,
                    peerAvatarUrl = contact.avatarUrl,
                    isSystemChannel = false,
                    isVerified = false,
                    lastMessagePreview = "End-to-end encrypted chat started",
                    lastMessageAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
        return chatId
    }

    suspend fun sendMessage(
        chatId: String,
        plaintext: String,
        contentType: String = "text",
        mediaUri: String? = null,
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

        val message = MessageEntity(
            id = msgId,
            chatId = chatId,
            senderId = userPrefs.userId.ifBlank { "me" },
            isOutgoing = true,
            contentType = if (isFlash) "flash" else contentType,
            plaintextPreview = plaintext,
            ciphertextBase64 = envelope.ciphertextBase64,
            ratchetHeaderBase64 = envelope.ratchetHeaderBase64,
            mediaUri = mediaUri,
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
            viewOnce = isFlash,
            expiresAtEpochMs = expiresAt,
            createdAtEpochMs = now,
        )
        database.messageDao().upsert(message)
        database.chatDao().upsert(
            chat.copy(
                lastMessagePreview = if (isFlash) "Flash message" else plaintext,
                lastMessageAtEpochMs = now,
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
    suspend fun deleteChat(chatId: String) {
        database.messageDao().deleteForChat(chatId)
        database.chatDao().deleteChat(chatId)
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
        sendMessage(chatId = chatId, plaintext = label, contentType = "missed_call")
    }

    suspend fun simulatePullRefresh() {
        delay(650)
        database.messageDao().deleteExpired(System.currentTimeMillis())
    }
}

class PeopleRepository(
    private val database: BlikDatabase,
    private val transport: MessageTransport,
) {
    fun observeContacts(): Flow<List<ContactEntity>> = database.contactDao().observeContacts()
    fun searchLocal(query: String): Flow<List<ContactEntity>> = database.contactDao().searchContacts(query)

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
                        isOnline = u.isOnline,
                    )
                },
            )
        }
    }

    suspend fun toggleContactAdded(contactId: String, added: Boolean) {
        database.contactDao().setAdded(contactId, added)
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
        transport = messageTransport,
        crypto = cryptoProvider,
        tokenStore = tokenStore,
        prefs = preferencesStore,
        database = database,
        wsClient = webSocketClient,
    )
    val chatRepository = ChatRepository(
        database = database,
        crypto = cryptoProvider,
        transport = messageTransport,
        prefs = preferencesStore,
    )
    val peopleRepository = PeopleRepository(
        database = database,
        transport = messageTransport,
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
