package app.blik.feature.chats

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.blik.core.data.AuthRepository
import app.blik.core.data.BlikPreferencesStore
import app.blik.core.data.BlikUserPreferences
import app.blik.core.data.ChatEntity
import app.blik.core.data.ChatRepository
import app.blik.core.data.ContactEntity
import app.blik.core.data.MessageEntity
import app.blik.core.data.MomentEntity
import app.blik.core.data.PeopleRepository
import app.blik.core.data.PollData
import app.blik.core.data.PollOption
import app.blik.core.data.SettingsRepository
import app.blik.core.network.GifResultDto
import app.blik.core.network.MessageTransport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class StickerPackUi(
    val id: String,
    val title: String,
    val stickers: List<String>,
)

object BuiltInStickerPacks {
    val packs: List<StickerPackUi> = listOf(
        StickerPackUi("pack_1", "Blik Mascot", listOf("🫧", "🩵", "⚡", "🛡️", "🔐", "👀", "✨", "🌊", "🚀", "🎯", "💎", "🔥")),
        StickerPackUi("pack_2", "Ghost Ops", listOf("👻", "🕶️", "🥷", "🕵️", "🌑", "🛸", "📡", "🗝️", "🔒", "🧬", "🛰️", "⚡")),
        StickerPackUi("pack_3", "Signals", listOf("✅", "💬", "📢", "🔔", "🔕", "⏳", "💣", "🧨", "🛑", "🚨", "📍", "🏁")),
        StickerPackUi("pack_4", "Reactions", listOf("👍", "❤️", "😂", "😮", "😢", "👏", "🙌", "🤯", "🥳", "🫡", "🤝", "💯")),
        StickerPackUi("pack_5", "Cyber", listOf("🤖", "💻", "🖥️", "⌨️", "🖱️", "📲", "🔋", "💾", "📀", "🔌", "📶", "🧪")),
        StickerPackUi("pack_6", "Travel", listOf("✈️", "🚆", "🚕", "🗺️", "🧭", "🏔️", "🏙️", "🌃", "🌉", "🏕️", "⛽", "🧳")),
        StickerPackUi("pack_7", "Coffee", listOf("☕", "🍵", "🧋", "🥐", "🍩", "🍕", "🌮", "🍜", "🍣", "🍎", "🥑", "🍫")),
        StickerPackUi("pack_8", "Weather", listOf("☀️", "🌙", "⭐", "⚡", "❄️", "🌧️", "🌈", "🌪️", "☁️", "🌊", "🔥", "🌸")),
    )
}

class ChatsViewModel(
    private val chatRepository: ChatRepository,
    private val peopleRepository: PeopleRepository,
    private val prefsStore: BlikPreferencesStore,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val transport: MessageTransport,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _panicCountdown = MutableStateFlow<Int?>(null)
    val panicCountdown: StateFlow<Int?> = _panicCountdown.asStateFlow()

    private val _gifResults = MutableStateFlow<List<GifResultDto>>(emptyList())
    val gifResults: StateFlow<List<GifResultDto>> = _gifResults.asStateFlow()

    val prefs: StateFlow<BlikUserPreferences> = prefsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        BlikUserPreferences(),
    )

    val chats: StateFlow<List<ChatEntity>> = combine(
        chatRepository.chats,
        _searchQuery,
    ) { all, q ->
        if (q.isBlank()) all
        else all.filter {
            it.peerName.contains(q, ignoreCase = true) ||
                it.peerBid.contains(q, ignoreCase = true) ||
                it.lastMessagePreview.contains(q, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val moments: StateFlow<List<MomentEntity>> = chatRepository.observeMoments().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val contacts: StateFlow<List<ContactEntity>> = peopleRepository.observeContacts().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    private var panicJob: Job? = null
    private var recorder: MediaRecorder? = null
    private var currentVoiceFile: File? = null
    private var recordStartEpochMs: Long = 0L

    init {
        searchGifs("")
    }

    fun onSearchChanged(q: String) {
        _searchQuery.value = q
    }

    fun pullToRefresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        viewModelScope.launch {
            chatRepository.simulatePullRefresh()
            _isRefreshing.value = false
        }
    }

    fun triggerPanicTripleTap(onWiped: () -> Unit) {
        if (panicJob?.isActive == true) return
        panicJob = viewModelScope.launch {
            for (sec in 3 downTo 1) {
                _panicCountdown.value = sec
                delay(1000L)
            }
            _panicCountdown.value = null
            authRepository.panicWipe()
            onWiped()
        }
    }

    fun cancelPanicCountdown() {
        panicJob?.cancel()
        _panicCountdown.value = null
    }

    fun observeChat(chatId: String): Flow<ChatEntity?> = chatRepository.observeChat(chatId)
    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = chatRepository.observeMessages(chatId)
    fun getSafetyNumber(): String = settingsRepository.getSafetyNumber()

    fun sendText(chatId: String, text: String, replyTo: MessageEntity? = null, flash: Boolean = false) {
        if (text.isBlank()) return
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = text.trim(),
                contentType = if (flash) "flash" else "text",
                replyTo = replyTo,
                forceViewOnce = if (flash) true else null,
            )
        }
    }

    fun sendSticker(chatId: String, sticker: String) {
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = sticker,
                contentType = "sticker",
            )
        }
    }

    fun sendGif(chatId: String, gif: GifResultDto) {
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = gif.title,
                contentType = "gif",
                mediaUri = gif.mp4Url,
            )
        }
    }

    fun sendMedia(chatId: String, uri: String, isRoundVideo: Boolean = false, flash: Boolean = false) {
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = when {
                    flash -> "Flash Photo"
                    isRoundVideo -> "Round Video Message"
                    else -> "Encrypted Photo/Video"
                },
                contentType = when {
                    flash -> "flash"
                    isRoundVideo -> "round_video"
                    else -> "video"
                },
                mediaUri = uri,
                forceViewOnce = flash,
            )
        }
    }

    fun sendFile(chatId: String, uri: String, fileName: String, sizeBytes: Long) {
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = fileName,
                contentType = "file",
                mediaUri = uri,
                fileName = fileName,
                fileSizeBytes = sizeBytes,
            )
        }
    }

    fun sendLocation(chatId: String, lat: Double, lng: Double) {
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = "Location: %.4f, %.4f".format(lat, lng),
                contentType = "location",
                locationLat = lat,
                locationLng = lng,
            )
        }
    }

    fun sendPoll(chatId: String, question: String, options: List<String>, multiSelect: Boolean) {
        val poll = PollData(
            question = question.trim(),
            multiSelect = multiSelect,
            options = options.filter { it.isNotBlank() }.mapIndexed { idx, label ->
                PollOption(id = "opt_$idx", text = label.trim())
            },
        )
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = "Poll: ${poll.question}",
                contentType = "poll",
                pollData = poll,
            )
        }
    }

    fun sendContact(chatId: String, contact: ContactEntity) {
        viewModelScope.launch {
            chatRepository.sendMessage(
                chatId = chatId,
                plaintext = "${contact.nickname} (${contact.bID})",
                contentType = "contact",
                contactBid = contact.bID,
                contactName = contact.nickname,
            )
        }
    }

    fun startVoiceRecording(context: Context): Boolean {
        return runCatching {
            val dir = File(context.filesDir, "voice").apply { mkdirs() }
            val out = File(dir, "voice_${UUID.randomUUID()}.m4a")
            currentVoiceFile = out
            recordStartEpochMs = System.currentTimeMillis()
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(32_000)
            mr.setAudioChannels(1)
            mr.setOutputFile(out.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            true
        }.getOrDefault(false)
    }

    fun stopAndSendVoice(chatId: String, send: Boolean) {
        val file = currentVoiceFile
        val duration = (System.currentTimeMillis() - recordStartEpochMs).coerceAtLeast(1000L)
        runCatching {
            recorder?.stop()
        }
        runCatching {
            recorder?.release()
        }
        recorder = null
        currentVoiceFile = null
        if (send && file != null && file.exists()) {
            viewModelScope.launch {
                chatRepository.sendMessage(
                    chatId = chatId,
                    plaintext = "Voice message (${duration / 1000}s)",
                    contentType = "voice",
                    mediaUri = file.toURI().toString(),
                    durationMs = duration,
                )
            }
        } else {
            file?.delete()
        }
    }

    fun toggleBlink(messageId: String) {
        viewModelScope.launch { chatRepository.toggleBlink(messageId) }
    }

    fun shredFlashMessage(messageId: String) {
        viewModelScope.launch { chatRepository.shredFlashMessage(messageId) }
    }

    fun votePoll(messageId: String, optionId: String) {
        viewModelScope.launch { chatRepository.votePoll(messageId, optionId) }
    }

    fun pinChat(chatId: String, pinned: Boolean) = viewModelScope.launch { chatRepository.toggleChatPin(chatId, pinned) }
    fun muteChat(chatId: String, muted: Boolean) = viewModelScope.launch { chatRepository.toggleChatMute(chatId, muted) }
    fun markRead(chatId: String) = viewModelScope.launch { chatRepository.markChatRead(chatId) }
    fun archiveChat(chatId: String) = viewModelScope.launch { chatRepository.archiveChat(chatId) }
    fun deleteChat(chatId: String) = viewModelScope.launch { chatRepository.deleteChat(chatId) }

    fun pinMessage(id: String, pinned: Boolean) = viewModelScope.launch { chatRepository.toggleMessagePin(id, pinned) }
    fun deleteMessage(id: String) = viewModelScope.launch { chatRepository.deleteMessage(id) }

    fun addMoment(caption: String, mediaUri: String? = null) {
        if (caption.isBlank() && mediaUri == null) return
        viewModelScope.launch { chatRepository.addMoment(caption.trim(), mediaUri) }
    }

    fun markMomentViewed(id: String) = viewModelScope.launch { chatRepository.markMomentViewed(id) }

    fun recordMissedCall(chatId: String, type: String) = viewModelScope.launch {
        chatRepository.recordMissedCall(chatId, type)
    }

    fun searchGifs(query: String) {
        viewModelScope.launch {
            _gifResults.value = transport.searchGifs(query).getOrDefault(emptyList())
        }
    }
}
