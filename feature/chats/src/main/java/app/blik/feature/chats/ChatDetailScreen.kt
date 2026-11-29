package app.blik.feature.chats

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.blik.core.crypto.SecurityIntegrity
import app.blik.core.data.MessageEntity
import app.blik.core.data.PollData
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.BlikWallpapers
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import app.blik.core.ui.theme.LocalBlikColors
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    chatId: String,
    viewModel: ChatsViewModel,
    onBack: () -> Unit,
    onStartCall: (peerName: String, peerBid: String, isVideo: Boolean) -> Unit,
    onOpenChat: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val blikColors = LocalBlikColors.current

    BackHandler(onBack = onBack)

    val chat by viewModel.observeChat(chatId).collectAsStateWithLifecycle(initialValue = null)
    val messages by viewModel.observeMessages(chatId).collectAsStateWithLifecycle(initialValue = emptyList())
    val allChats by viewModel.chats.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val gifs by viewModel.gifResults.collectAsStateWithLifecycle()
    val scheduledSends by viewModel.scheduledSends.collectAsStateWithLifecycle()
    val cloudError by viewModel.cloudError.collectAsStateWithLifecycle()
    val chatScheduled = remember(scheduledSends, chatId) { scheduledSends.filter { it.chatId == chatId } }
    val isRu = prefs.language.code == "ru"

    DisposableEffect(chatId) {
        viewModel.startChatMessagesSync(chatId)
        onDispose { viewModel.stopChatMessagesSync(chatId) }
    }

    LaunchedEffect(cloudError) {
        if (!cloudError.isNullOrBlank()) {
            Toast.makeText(context, cloudError, Toast.LENGTH_SHORT).show()
            viewModel.clearCloudError()
        }
    }

    DisposableEffect(prefs.screenSecurityEnabled) {
        SecurityIntegrity.setFlagSecure(activity, prefs.screenSecurityEnabled)
        onDispose { SecurityIntegrity.setFlagSecure(activity, false) }
    }

    var inputText by remember(chatId) { mutableStateOf("") }
    var draftLoadedForChat by remember { mutableStateOf<String?>(null) }
    var replyTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var editingTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var forwardTarget by remember { mutableStateOf<MessageEntity?>(null) }

    var showAttachSheet by remember { mutableStateOf(false) }
    var attachInitialTab by remember { mutableStateOf(AttachSheetTab.MENU) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showEmojiStrip by remember { mutableStateOf(false) }
    var emojiPanelTab by remember { mutableIntStateOf(0) } // 0=emoji, 1=stickers, 2=games
    var stickerPackIdx by remember { mutableIntStateOf(0) }
    var flashArmActive by remember { mutableStateOf(false) }
    var showSendOptionsMenu by remember { mutableStateOf(false) }
    var confettiTrigger by remember { mutableIntStateOf(0) }

    // Load saved draft once when chat opens
    LaunchedEffect(chatId, chat?.id) {
        val loaded = chat ?: return@LaunchedEffect
        if (draftLoadedForChat != chatId) {
            draftLoadedForChat = chatId
            if (inputText.isEmpty() && loaded.draftText.isNotBlank()) {
                inputText = loaded.draftText
            }
        }
    }

    // Auto-save draft with debounce
    LaunchedEffect(chatId, inputText, editingTarget) {
        if (editingTarget == null && draftLoadedForChat == chatId) {
            delay(280L)
            viewModel.saveDraft(chatId, inputText)
        }
    }

    DisposableEffect(chatId) {
        onDispose {
            if (editingTarget == null) {
                viewModel.saveDraft(chatId, inputText)
            }
        }
    }

    var activeFlashMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var fullScreenPhotoMsg by remember { mutableStateOf<MessageEntity?>(null) }
    var fullScreenVideoMsg by remember { mutableStateOf<MessageEntity?>(null) }
    var showChatInfoSheet by remember { mutableStateOf(false) }

    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchMatchIndex by remember { mutableIntStateOf(0) }

    var isRecordingVoice by remember { mutableStateOf(false) }
    var voiceRecordElapsedMs by remember { mutableLongStateOf(0L) }
    val voiceAmplitudes = remember { mutableStateListOf<Float>() }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            voiceAmplitudes.clear()
            val start = System.currentTimeMillis()
            while (isRecordingVoice) {
                voiceRecordElapsedMs = System.currentTimeMillis() - start
                voiceAmplitudes.add(viewModel.getVoiceAmplitudeNormalized())
                if (voiceAmplitudes.size > 28) voiceAmplitudes.removeAt(0)
                delay(90L)
            }
        } else {
            voiceRecordElapsedMs = 0L
            voiceAmplitudes.clear()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            isRecordingVoice = viewModel.startVoiceRecording(context)
        }
    }

    val listState = rememberLazyListState()
    val showScrollToBottom by remember {
        derivedStateOf { listState.canScrollForward && messages.size > 4 }
    }

    LaunchedEffect(chatId, messages.size) {
        if (messages.isNotEmpty() && !showSearchBar) {
            listState.animateScrollToItem(messages.lastIndex)
        }
        viewModel.markRead(chatId)
    }

    val searchMatches = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else messages.mapIndexedNotNull { idx, m ->
            if (m.plaintextPreview.contains(searchQuery, ignoreCase = true) ||
                (m.fileName?.contains(searchQuery, ignoreCase = true) == true)
            ) idx else null
        }
    }

    LaunchedEffect(searchMatches, searchMatchIndex) {
        if (searchMatches.isNotEmpty()) {
            val safeIdx = searchMatchIndex.coerceIn(0, searchMatches.lastIndex)
            listState.animateScrollToItem(searchMatches[safeIdx])
        }
    }

    val pinnedMessage = remember(messages) { messages.lastOrNull { it.isPinned } }
    val wallpaper = BlikWallpapers.byId(prefs.wallpaperId)
    val bgColors = if (blikColors.isDark) wallpaper.darkColors else wallpaper.lightColors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(bgColors))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 2.dp,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(BlikRadius.md))
                            .clickable { showChatInfoSheet = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BlikAvatar(
                            name = chat?.peerName ?: "Blik",
                            avatarUrl = chat?.peerAvatarUrl,
                            size = 42.dp,
                            isSystemChannel = chat?.isSystemChannel == true,
                            isVerified = chat?.isVerified == true,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = chat?.peerName ?: "Chat",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = BlikPalette.TurquoisePrimary,
                                    modifier = Modifier.size(11.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = chat?.peerBid ?: "bID_...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        },
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = "Search messages",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (chat?.isSystemChannel != true) {
                        IconButton(
                            onClick = {
                                onStartCall(chat?.peerName ?: "Peer", chat?.peerBid ?: "bID_peer", false)
                            },
                            modifier = Modifier.testTag("voice_call_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Call,
                                contentDescription = "Voice Call",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = {
                                onStartCall(chat?.peerName ?: "Peer", chat?.peerBid ?: "bID_peer", true)
                            },
                            modifier = Modifier.testTag("video_call_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Videocam,
                                contentDescription = "Video Call",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }
        }

        // In-Chat Search Bar
        AnimatedVisibility(visible = showSearchBar) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            searchMatchIndex = 0
                        },
                        placeholder = { Text(stringResource(R.string.chats_search_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(BlikRadius.pill),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            cursorColor = BlikPalette.TurquoisePrimary,
                        ),
                    )
                    if (searchMatches.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${searchMatchIndex + 1}/${searchMatches.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BlikPalette.TurquoisePrimary,
                        )
                        IconButton(
                            onClick = {
                                searchMatchIndex = if (searchMatchIndex > 0) searchMatchIndex - 1 else searchMatches.lastIndex
                            },
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Previous",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = {
                                searchMatchIndex = if (searchMatchIndex < searchMatches.lastIndex) searchMatchIndex + 1 else 0
                            },
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Next",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            showSearchBar = false
                            searchQuery = ""
                        },
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close search",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Pinned Message Banner
        AnimatedVisibility(visible = pinnedMessage != null) {
            pinnedMessage?.let { pinned ->
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val idx = messages.indexOfFirst { it.id == pinned.id }
                            if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PushPin, contentDescription = null, tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pinned message", style = MaterialTheme.typography.labelSmall, color = BlikPalette.TurquoisePrimary)
                            Text(
                                text = pinned.plaintextPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { viewModel.pinMessage(pinned.id, false) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Unpin",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Messages List + Confetti + Scroll-to-Bottom FAB
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(messages, key = { _, m -> m.id }) { idx, msg ->
                    val showDayDivider = remember(msg.id, idx) {
                        if (idx == 0) true
                        else !isSameCalendarDay(messages[idx - 1].createdAtEpochMs, msg.createdAtEpochMs)
                    }
                    if (showDayDivider) {
                        DayDividerPill(epochMs = msg.createdAtEpochMs)
                        Spacer(Modifier.height(6.dp))
                    }

                    val isSearchMatch = searchQuery.isNotBlank() &&
                        (msg.plaintextPreview.contains(searchQuery, ignoreCase = true) ||
                            (msg.fileName?.contains(searchQuery, ignoreCase = true) == true))

                    MessageBubbleRow(
                        msg = msg,
                        highlighted = isSearchMatch,
                        onDoubleTapBlink = {
                            viewModel.toggleBlink(msg.id)
                            ChatSoundPlayer.playReaction(prefs)
                            confettiTrigger++
                        },
                        onToggleReaction = { emoji ->
                            viewModel.toggleReaction(msg.id, emoji)
                            ChatSoundPlayer.playReaction(prefs)
                            if (emoji == "🎉") confettiTrigger++
                        },
                        onTriggerConfetti = { confettiTrigger++ },
                        onOpenFlash = { activeFlashMessage = msg },
                        onOpenPhoto = { fullScreenPhotoMsg = msg },
                        onOpenVideo = { fullScreenVideoMsg = msg },
                        onOpenFile = {
                            if (!MediaStorageHelper.openWithSystem(context, msg.mediaUri, msg.mimeType)) {
                                Toast.makeText(context, "Unable to open file", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenLocation = {
                            val lat = msg.locationLat ?: 43.2389
                            val lng = msg.locationLng ?: 76.8897
                            val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng(Blik Location)"))
                            runCatching { context.startActivity(mapIntent) }
                        },
                        onOpenContact = {
                            val cName = msg.contactName ?: return@MessageBubbleRow
                            val cBid = msg.contactBid ?: cName
                            scope.launch {
                                val targetChatId = viewModel.openOrCreateChatByPeer(cName, cBid)
                                onOpenChat(targetChatId)
                            }
                        },
                        onJumpToReply = { replyId ->
                            val replyIdx = messages.indexOfFirst { it.id == replyId }
                            if (replyIdx >= 0) scope.launch { listState.animateScrollToItem(replyIdx) }
                        },
                        onVotePoll = { optId -> viewModel.votePoll(msg.id, optId) },
                        onReply = {
                            editingTarget = null
                            replyTarget = msg
                        },
                        onEdit = {
                            replyTarget = null
                            editingTarget = msg
                            inputText = msg.plaintextPreview
                        },
                        onForward = { forwardTarget = msg },
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Message", msg.plaintextPreview))
                            Toast.makeText(context, R.string.profile_copied, Toast.LENGTH_SHORT).show()
                        },
                        onPin = { viewModel.pinMessage(msg.id, !msg.isPinned) },
                        onDelete = { viewModel.deleteMessage(msg.id) },
                        onCallBack = {
                            onStartCall(chat?.peerName ?: "Peer", chat?.peerBid ?: "bID_peer", false)
                        },
                    )
                }
            }

            ConfettiBurstOverlay(triggerKey = confettiTrigger)

            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToBottom,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        if (messages.isNotEmpty()) {
                            scope.launch { listState.animateScrollToItem(messages.lastIndex) }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = BlikPalette.TurquoisePrimary,
                    shape = CircleShape,
                    modifier = Modifier.testTag("scroll_to_bottom_fab"),
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Scroll to bottom")
                }
            }
        }

        // Scheduled Delayed Messages Banner
        AnimatedVisibility(visible = chatScheduled.isNotEmpty()) {
            Surface(
                color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                contentColor = BlikPalette.TurquoisePrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        chatScheduled.firstOrNull()?.let { viewModel.cancelScheduledSend(it.id) }
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.chats_scheduled_banner, chatScheduled.size),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = BlikPalette.TurquoisePrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel scheduled", tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Reply or Edit Bar
        AnimatedVisibility(visible = replyTarget != null || editingTarget != null) {
            val activeTarget = editingTarget ?: replyTarget
            activeTarget?.let { target ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(30.dp)
                                .background(BlikPalette.TurquoisePrimary, RoundedCornerShape(2.dp)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (editingTarget != null) "Editing message" else "Replying to",
                                style = MaterialTheme.typography.labelSmall,
                                color = BlikPalette.TurquoisePrimary,
                            )
                            Text(
                                text = target.plaintextPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                if (editingTarget != null) {
                                    editingTarget = null
                                    inputText = ""
                                } else {
                                    replyTarget = null
                                }
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Cancel",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // 3-Tab Emoji / Stickers / Games Panel
        AnimatedVisibility(visible = showEmojiStrip) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val tabs = listOf(
                            0 to stringResource(R.string.chats_tab_emoji),
                            1 to stringResource(R.string.chats_tab_stickers),
                            2 to stringResource(R.string.chats_tab_games),
                        )
                        tabs.forEach { (idx, label) ->
                            val selected = emojiPanelTab == idx
                            Surface(
                                modifier = Modifier.clickable { emojiPanelTab = idx },
                                shape = RoundedCornerShape(BlikRadius.pill),
                                color = if (selected) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    when (emojiPanelTab) {
                        0 -> {
                            val emojis = listOf("😊", "😂", "🩵", "🔥", "👍", "🔒", "⚡", "👻", "🎉", "🙏", "🥳", "🚀", "💎", "👀", "🤝", "💯")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(emojis) { em ->
                                    Text(
                                        text = em,
                                        fontSize = 24.sp,
                                        modifier = Modifier.clickable { inputText += em },
                                    )
                                }
                            }
                        }
                        1 -> {
                            val pack = BuiltInStickerPacks.packs[stickerPackIdx]
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(BuiltInStickerPacks.packs.indices.toList()) { idx ->
                                    val p = BuiltInStickerPacks.packs[idx]
                                    Surface(
                                        modifier = Modifier.clickable { stickerPackIdx = idx },
                                        shape = RoundedCornerShape(BlikRadius.pill),
                                        color = if (idx == stickerPackIdx) BlikPalette.TurquoisePrimary.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            text = p.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (idx == stickerPackIdx) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(pack.stickers) { sticker ->
                                    Text(
                                        text = sticker,
                                        fontSize = 30.sp,
                                        modifier = Modifier.clickable {
                                            viewModel.sendSticker(chatId, sticker)
                                            ChatSoundPlayer.playSend(prefs)
                                        },
                                    )
                                }
                            }
                        }
                        else -> {
                            val games = listOf(
                                Triple("dice", "🎲", stringResource(R.string.chats_game_dice)),
                                Triple("coin", "🪙", stringResource(R.string.chats_game_coin)),
                                Triple("ball", "🎱", stringResource(R.string.chats_game_ball)),
                                Triple("darts", "🎯", stringResource(R.string.chats_game_darts)),
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(games, key = { it.first }) { (type, icon, label) ->
                                    Surface(
                                        modifier = Modifier
                                            .testTag("game_btn_$type")
                                            .blikSpringClickable {
                                                viewModel.sendGameRoll(chatId, type, isRu)
                                                ChatSoundPlayer.playSend(prefs)
                                                showEmojiStrip = false
                                            },
                                        shape = RoundedCornerShape(BlikRadius.md),
                                        color = BlikPalette.TurquoisePrimary.copy(alpha = 0.16f),
                                        contentColor = BlikPalette.TurquoisePrimary,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(icon, fontSize = 18.sp)
                                            Spacer(Modifier.width(6.dp))
                                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Read-only channel banner OR Recording Bar OR Interactive Input Bar
        if (chat?.isSystemChannel == true) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    Text(
                        text = stringResource(R.string.chats_readonly_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BlikPalette.TurquoisePrimary,
                        modifier = Modifier
                            .padding(vertical = 16.dp, horizontal = 20.dp)
                            .testTag("readonly_channel_banner"),
                    )
                }
            }
        } else if (isRecordingVoice) {
            VoiceRecordingBar(
                elapsedMs = voiceRecordElapsedMs,
                amplitudes = voiceAmplitudes,
                onCancel = {
                    viewModel.stopAndSendVoice(chatId, send = false)
                    isRecordingVoice = false
                },
                onSend = {
                    viewModel.stopAndSendVoice(chatId, send = true)
                    ChatSoundPlayer.playSend(prefs)
                    isRecordingVoice = false
                },
            )
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // "+" Attach (tap = sheet, long-press = toggle Flash view-once)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (flashArmActive) BlikPalette.TurquoisePrimary
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            .testTag("attach_button")
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        attachInitialTab = AttachSheetTab.MENU
                                        showAttachSheet = true
                                    },
                                    onLongPress = {
                                        flashArmActive = !flashArmActive
                                        Toast.makeText(
                                            context,
                                            if (flashArmActive) "Flash view-once armed" else "Flash mode off",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (flashArmActive) Icons.Rounded.FlashOn else Icons.Rounded.Add,
                            contentDescription = "Attach",
                            tint = if (flashArmActive) Color.Black else MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                        placeholder = {
                            Text(
                                if (flashArmActive) "Flash message (view-once)..."
                                else stringResource(R.string.chats_message_hint),
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { showEmojiStrip = !showEmojiStrip }) {
                                Icon(
                                    Icons.Rounded.EmojiEmotions,
                                    contentDescription = "Emoji",
                                    tint = if (showEmojiStrip) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        shape = RoundedCornerShape(BlikRadius.pill),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )

                    Spacer(Modifier.width(6.dp))

                    AnimatedContent(
                        targetState = inputText.isNotBlank(),
                        transitionSpec = { (fadeIn() + scaleIn()) togetherWith fadeOut() },
                        label = "sendMicMorph",
                    ) { hasText ->
                        if (hasText) {
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(BlikPalette.TurquoisePrimary)
                                        .testTag("send_message_button")
                                        .combinedClickable(
                                            onClick = {
                                                val edit = editingTarget
                                                if (edit != null) {
                                                    viewModel.editMessage(edit.id, inputText)
                                                    editingTarget = null
                                                } else {
                                                    val hasConfetti = inputText.contains("🎉")
                                                    viewModel.sendText(
                                                        chatId = chatId,
                                                        text = inputText,
                                                        replyTo = replyTarget,
                                                        flash = flashArmActive,
                                                        effectType = if (hasConfetti) "confetti" else null,
                                                    )
                                                    if (hasConfetti) confettiTrigger++
                                                    ChatSoundPlayer.playSend(prefs)
                                                    replyTarget = null
                                                    flashArmActive = false
                                                }
                                                inputText = ""
                                                viewModel.saveDraft(chatId, "")
                                            },
                                            onLongClick = {
                                                if (editingTarget == null) {
                                                    showSendOptionsMenu = true
                                                }
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (editingTarget != null) Icons.Rounded.Done else Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send",
                                        tint = Color.Black,
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSendOptionsMenu,
                                    onDismissRequest = { showSendOptionsMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.chats_send_silent)) },
                                        leadingIcon = { Icon(Icons.Rounded.NotificationsOff, contentDescription = null) },
                                        onClick = {
                                            viewModel.sendText(chatId, inputText, replyTarget, isSilent = true)
                                            inputText = ""
                                            replyTarget = null
                                            viewModel.saveDraft(chatId, "")
                                            showSendOptionsMenu = false
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.chats_send_flash)) },
                                        leadingIcon = { Icon(Icons.Rounded.FlashOn, contentDescription = null, tint = BlikPalette.TurquoisePrimary) },
                                        onClick = {
                                            viewModel.sendText(chatId, inputText, replyTarget, flash = true)
                                            ChatSoundPlayer.playSend(prefs)
                                            inputText = ""
                                            replyTarget = null
                                            viewModel.saveDraft(chatId, "")
                                            showSendOptionsMenu = false
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.chats_send_delay_10s)) },
                                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                                        onClick = {
                                            viewModel.scheduleTextSend(chatId, inputText, 10_000L, replyTarget)
                                            inputText = ""
                                            replyTarget = null
                                            showSendOptionsMenu = false
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.chats_send_delay_1m)) },
                                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                                        onClick = {
                                            viewModel.scheduleTextSend(chatId, inputText, 60_000L, replyTarget)
                                            inputText = ""
                                            replyTarget = null
                                            showSendOptionsMenu = false
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.chats_send_confetti)) },
                                        leadingIcon = { Icon(Icons.Rounded.Celebration, contentDescription = null, tint = BlikPalette.TurquoisePrimary) },
                                        onClick = {
                                            viewModel.sendText(chatId, inputText, replyTarget, effectType = "confetti")
                                            ChatSoundPlayer.playSend(prefs)
                                            confettiTrigger++
                                            inputText = ""
                                            replyTarget = null
                                            viewModel.saveDraft(chatId, "")
                                            showSendOptionsMenu = false
                                        },
                                    )
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .testTag("round_video_quick_button")
                                        .blikSpringClickable {
                                            attachInitialTab = AttachSheetTab.ROUND_VIDEO
                                            showAttachSheet = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RadioButtonChecked,
                                        contentDescription = stringResource(R.string.chats_attach_round_video),
                                        tint = BlikPalette.TurquoisePrimary,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(BlikPalette.TurquoisePrimary.copy(alpha = 0.16f))
                                        .testTag("voice_record_button")
                                        .blikSpringClickable {
                                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                                PackageManager.PERMISSION_GRANTED
                                            if (ok) {
                                                isRecordingVoice = viewModel.startVoiceRecording(context)
                                            } else {
                                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = "Record Voice",
                                        tint = BlikPalette.TurquoisePrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet) {
        AttachBottomSheet(
            contacts = contacts,
            gifs = gifs,
            initialTab = attachInitialTab,
            onSearchGifs = viewModel::searchGifs,
            onPickMedia = { uris ->
                viewModel.sendPickedMedia(chatId, context, uris, flashArmActive)
                flashArmActive = false
            },
            onPickAudio = { uri -> viewModel.sendPickedAudio(chatId, context, uri) },
            onPhotoCaptured = { file, isFlash ->
                viewModel.sendCapturedPhoto(chatId, file, isFlash || flashArmActive)
                flashArmActive = false
            },
            onVideoRecorded = { file, dur, isRound, isFlash ->
                viewModel.sendRecordedVideo(chatId, file, dur, isRound, isFlash || flashArmActive)
                flashArmActive = false
            },
            onStartVoiceRecord = {
                val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (ok) isRecordingVoice = viewModel.startVoiceRecording(context)
                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onSendSticker = { viewModel.sendSticker(chatId, it) },
            onSendGif = { viewModel.sendGif(chatId, it) },
            onSendLocation = { lat, lng -> viewModel.sendLocation(chatId, lat, lng) },
            onOpenPollCreator = { showPollDialog = true },
            onSendContact = { viewModel.sendContact(chatId, it) },
            onPickFile = { uri -> viewModel.sendPickedFile(chatId, context, uri) },
            onDismiss = { showAttachSheet = false },
        )
    }

    if (showPollDialog) {
        PollCreatorDialog(
            onDismiss = { showPollDialog = false },
            onCreate = { q, opts, multi ->
                viewModel.sendPoll(chatId, q, opts, multi)
                showPollDialog = false
            },
        )
    }

    activeFlashMessage?.let { flashMsg ->
        FlashMessageViewerDialog(
            message = flashMsg,
            onShredAndClose = {
                viewModel.shredFlashMessage(flashMsg.id)
                activeFlashMessage = null
            },
        )
    }

    fullScreenPhotoMsg?.let { photoMsg ->
        FullScreenPhotoViewerDialog(msg = photoMsg, onDismiss = { fullScreenPhotoMsg = null })
    }

    fullScreenVideoMsg?.let { videoMsg ->
        FullScreenVideoPlayerDialog(msg = videoMsg, onDismiss = { fullScreenVideoMsg = null })
    }

    if (showChatInfoSheet && chat != null) {
        ChatInfoBottomSheet(
            chat = chat!!,
            messages = messages,
            safetyFingerprint = remember { viewModel.getSafetyNumber() },
            onTogglePin = { viewModel.pinChat(chat!!.id, !chat!!.isPinned) },
            onToggleMute = { viewModel.muteChat(chat!!.id, !chat!!.isMuted) },
            onOpenMediaMsg = { m ->
                showChatInfoSheet = false
                if (m.contentType == "image") fullScreenPhotoMsg = m
                else fullScreenVideoMsg = m
            },
            onDismiss = { showChatInfoSheet = false },
        )
    }

    forwardTarget?.let { src ->
        ForwardMessageDialog(
            chats = allChats,
            onSelectChat = { targetChat ->
                viewModel.forwardMessage(src, targetChat.id)
                forwardTarget = null
                Toast.makeText(context, "Forwarded to ${targetChat.peerName}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { forwardTarget = null },
        )
    }
}

@Composable
private fun VoiceRecordingBar(
    elapsedMs: Long,
    amplitudes: List<Float>,
    onCancel: () -> Unit,
    onSend: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Delete, contentDescription = "Cancel recording", tint = BlikPalette.DangerRed)
            }
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(BlikPalette.DangerRed),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = MediaStorageHelper.formatDuration(elapsedMs),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(10.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val slots = 20
                for (i in 0 until slots) {
                    val v = amplitudes.getOrElse(amplitudes.size - slots + i) { 0.14f }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((24f * v).dp.coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(2.dp))
                            .background(BlikPalette.TurquoisePrimary),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(BlikPalette.TurquoisePrimary)
                    .blikSpringClickable(onClick = onSend),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send voice", tint = Color.Black)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleRow(
    msg: MessageEntity,
    highlighted: Boolean,
    onDoubleTapBlink: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onTriggerConfetti: () -> Unit,
    onOpenFlash: () -> Unit,
    onOpenPhoto: () -> Unit,
    onOpenVideo: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenContact: () -> Unit,
    onJumpToReply: (String) -> Unit,
    onVotePoll: (String) -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onForward: () -> Unit,
    onCopy: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    onCallBack: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val blikColors = LocalBlikColors.current
    var showMenu by remember { mutableStateOf(false) }

    val maxDragPx = with(density) { 64.dp.toPx() }
    val triggerThresholdPx = with(density) { 42.dp.toPx() }
    val swipeOffset = remember(msg.id) { Animatable(0f) }
    var triggeredSwipeHaptic by remember(msg.id) { mutableStateOf(false) }

    val timeLabel = remember(msg.createdAtEpochMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.createdAtEpochMs))
    }
    val reactionsMap = remember(msg.reactionsJson) {
        if (msg.reactionsJson.isBlank()) emptyMap()
        else runCatching { Json.decodeFromString<Map<String, Int>>(msg.reactionsJson) }.getOrDefault(emptyMap())
    }

    val bubbleColor = when {
        highlighted -> BlikPalette.TurquoiseDeep
        msg.isOutgoing -> blikColors.outgoingBubble
        else -> blikColors.incomingBubble
    }
    val textColor = if (msg.isOutgoing || highlighted) blikColors.onOutgoingBubble else blikColors.onIncomingBubble
    val metaColor = if (msg.isOutgoing || highlighted) blikColors.outgoingMeta else blikColors.incomingMeta
    val replyBg = if (msg.isOutgoing) blikColors.outgoingReplyBg else blikColors.incomingReplyBg

    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (msg.isOutgoing) 18.dp else 4.dp,
        bottomEnd = if (msg.isOutgoing) 4.dp else 18.dp,
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    val next = if (msg.isOutgoing) {
                        (swipeOffset.value + delta).coerceIn(-maxDragPx, 0f)
                    } else {
                        (swipeOffset.value + delta).coerceIn(0f, maxDragPx)
                    }
                    if (!triggeredSwipeHaptic && abs(next) >= triggerThresholdPx) {
                        triggeredSwipeHaptic = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    scope.launch { swipeOffset.snapTo(next) }
                },
                onDragStopped = {
                    if (abs(swipeOffset.value) >= triggerThresholdPx) {
                        onReply()
                    }
                    triggeredSwipeHaptic = false
                    scope.launch { swipeOffset.animateTo(0f, tween(180)) }
                },
            ),
        contentAlignment = if (msg.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        if (abs(swipeOffset.value) > 8f) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Reply,
                contentDescription = null,
                tint = BlikPalette.TurquoisePrimary,
                modifier = Modifier
                    .align(if (msg.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 10.dp)
                    .size(20.dp),
            )
        }

        Column(
            horizontalAlignment = if (msg.isOutgoing) Alignment.End else Alignment.Start,
            modifier = Modifier.offset { IntOffset(swipeOffset.value.roundToInt(), 0) },
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 304.dp)
                    .testTag("message_bubble_${msg.id}")
                    .combinedClickable(
                        onClick = {
                            when (msg.contentType) {
                                "flash" -> if (!msg.viewed) onOpenFlash()
                                "image" -> onOpenPhoto()
                                "video" -> onOpenVideo()
                                "file" -> onOpenFile()
                                "location" -> onOpenLocation()
                                "contact" -> onOpenContact()
                                "game" -> if (msg.effectType == "confetti") onTriggerConfetti()
                                else -> if (msg.effectType == "confetti") onTriggerConfetti()
                            }
                        },
                        onDoubleClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDoubleTapBlink()
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showMenu = true
                        },
                    ),
                shape = bubbleShape,
                color = bubbleColor,
                contentColor = textColor,
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (!msg.replyPreview.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = replyBg,
                            contentColor = textColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { msg.replyToId?.let(onJumpToReply) },
                        ) {
                            Text(
                                text = msg.replyPreview ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    when (msg.contentType) {
                        "sticker" -> Text(msg.plaintextPreview, fontSize = 52.sp)
                        "image" -> ImageMessageContent(msg = msg, textColor = textColor, onOpenFullScreen = onOpenPhoto)
                        "video" -> VideoMessageContent(msg = msg, textColor = textColor, onOpenPlayer = onOpenVideo)
                        "round_video" -> RoundVideoBubbleContent(msg = msg, onFallbackOpen = onOpenVideo)
                        "voice" -> VoiceBubbleContent(msg = msg, textColor = textColor, metaColor = metaColor)
                        "audio" -> AudioTrackBubbleContent(msg = msg, textColor = textColor, metaColor = metaColor)
                        "file" -> FileBubbleContent(msg = msg, textColor = textColor, metaColor = metaColor, onOpen = onOpenFile)
                        "gif" -> GifBubbleContent(msg = msg)

                        "flash" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.FlashOn, contentDescription = "Flash", tint = BlikPalette.TurquoisePrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (msg.viewed) "Flash viewed & shredded" else "Tap to view Flash (5s)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = textColor,
                                )
                            }
                        }

                        "location" -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable(onClick = onOpenLocation),
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(msg.plaintextPreview, style = MaterialTheme.typography.bodyMedium, color = textColor)
                            }
                        }

                        "contact" -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable(onClick = onOpenContact),
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = msg.contactName ?: "Contact",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = textColor,
                                    )
                                    Text(
                                        text = msg.contactBid ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BlikPalette.TurquoisePrimary,
                                    )
                                }
                            }
                        }

                        "poll" -> {
                            val poll = remember(msg.pollJson) {
                                msg.pollJson?.let { runCatching { Json.decodeFromString<PollData>(it) }.getOrNull() }
                            }
                            if (poll != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = poll.question,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = textColor,
                                    )
                                    poll.options.forEach { opt ->
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onVotePoll(opt.id) },
                                            shape = RoundedCornerShape(BlikRadius.sm),
                                            color = if (opt.selectedByMe) BlikPalette.TurquoisePrimary.copy(alpha = 0.28f)
                                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(opt.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                                Text("${opt.votes}", style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "call", "missed_call" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = null,
                                    tint = if (msg.contentType == "missed_call") BlikPalette.DangerRed else BlikPalette.TurquoisePrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(msg.plaintextPreview, style = MaterialTheme.typography.bodyMedium, color = textColor)
                                if (msg.contentType == "missed_call") {
                                    Spacer(Modifier.width(6.dp))
                                    TextButton(onClick = onCallBack) {
                                        Text("Call back", color = BlikPalette.TurquoisePrimary)
                                    }
                                }
                            }
                        }

                        else -> RichMessageText(
                            text = msg.plaintextPreview,
                            textColor = textColor,
                            onDoubleTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDoubleTapBlink()
                            },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showMenu = true
                            },
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (msg.effectType == "confetti") {
                            Text(
                                text = "🎉",
                                fontSize = 11.sp,
                                modifier = Modifier.clickable(onClick = onTriggerConfetti),
                            )
                        }
                        if (msg.isSilent) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = stringResource(R.string.chats_silent_label),
                                tint = metaColor,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        if (msg.isEdited) {
                            Text(
                                text = stringResource(R.string.chats_edited),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontStyle = FontStyle.Italic),
                                color = metaColor,
                            )
                        }
                        if (msg.expiresAtEpochMs != null) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = "Disappearing",
                                tint = metaColor,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = metaColor,
                        )
                        if (msg.isOutgoing) {
                            Icon(
                                imageVector = if (msg.state == "sent" || msg.state == "pending") Icons.Rounded.Done else Icons.Rounded.DoneAll,
                                contentDescription = msg.state,
                                tint = if (msg.state == "read") BlikPalette.TurquoiseActive else metaColor,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            if (msg.blinkCount > 0 || reactionsMap.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (msg.blinkCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(BlikRadius.pill),
                            color = BlikPalette.TurquoisePrimary.copy(alpha = 0.18f),
                            contentColor = BlikPalette.TurquoisePrimary,
                            modifier = Modifier.clickable(onClick = onDoubleTapBlink),
                        ) {
                            Text(
                                text = "⚡ ${msg.blinkCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BlikPalette.TurquoisePrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    reactionsMap.forEach { (emoji, count) ->
                        Surface(
                            shape = RoundedCornerShape(BlikRadius.pill),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.clickable { onToggleReaction(emoji) },
                        ) {
                            Text(
                                text = "$emoji $count",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("🩵", "👍", "🔥", "❤️", "😂", "😮", "🎉").forEach { em ->
                        Text(
                            text = em,
                            fontSize = 22.sp,
                            modifier = Modifier.clickable {
                                onToggleReaction(em)
                                showMenu = false
                            },
                        )
                    }
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Blink ⚡") }, onClick = { onDoubleTapBlink(); showMenu = false })
                DropdownMenuItem(
                    text = { Text("Reply") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
                    onClick = { onReply(); showMenu = false },
                )
                if (msg.isOutgoing && msg.contentType == "text") {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { onEdit(); showMenu = false },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Forward") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null) },
                    onClick = { onForward(); showMenu = false },
                )
                DropdownMenuItem(
                    text = { Text("Copy") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    onClick = { onCopy(); showMenu = false },
                )
                DropdownMenuItem(
                    text = { Text(if (msg.isPinned) "Unpin" else "Pin") },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                    onClick = { onPin(); showMenu = false },
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = BlikPalette.DangerRed) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = BlikPalette.DangerRed) },
                    onClick = { onDelete(); showMenu = false },
                )
            }
        }
    }
}

private fun isSameCalendarDay(epochA: Long, epochB: Long): Boolean {
    val calA = Calendar.getInstance().apply { timeInMillis = epochA }
    val calB = Calendar.getInstance().apply { timeInMillis = epochB }
    return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
        calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}

@Composable
private fun DayDividerPill(epochMs: Long) {
    val label = remember(epochMs) {
        val now = System.currentTimeMillis()
        when {
            isSameCalendarDay(epochMs, now) -> if (Locale.getDefault().language == "ru") "Сегодня" else "Today"
            isSameCalendarDay(epochMs, now - 86_400_000L) -> if (Locale.getDefault().language == "ru") "Вчера" else "Yesterday"
            else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMs))
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(BlikRadius.pill),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun FlashMessageViewerDialog(
    message: MessageEntity,
    onShredAndClose: () -> Unit,
) {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(message.id) {
        progress.animateTo(0f, tween(5000))
        onShredAndClose()
    }

    Dialog(
        onDismissRequest = onShredAndClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .clickable(onClick = onShredAndClose)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!message.mediaUri.isNullOrBlank()) {
                AsyncImage(
                    model = message.mediaUri,
                    contentDescription = "Flash Media",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp)
                    .size(52.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = BlikPalette.TurquoisePrimary,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.value,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Text(
                    text = "${(progress.value * 5f).toInt() + 1}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (message.mediaUri.isNullOrBlank()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.FlashOn, contentDescription = null, tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = message.plaintextPreview,
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "View-once Flash • Self-destructs on close",
                        color = BlikPalette.MutedGray,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
