package app.blik.feature.chats

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import app.blik.core.crypto.SecurityIntegrity
import app.blik.core.data.MessageEntity
import app.blik.core.data.PollData
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.BlikWallpapers
import app.blik.core.ui.components.QrCodeCard
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import app.blik.core.ui.theme.LocalBlikColors
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatDetailScreen(
    chatId: String,
    viewModel: ChatsViewModel,
    onBack: () -> Unit,
    onStartCall: (peerName: String, peerBid: String, isVideo: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val blikColors = LocalBlikColors.current

    BackHandler(onBack = onBack)

    val chat by viewModel.observeChat(chatId).collectAsStateWithLifecycle(initialValue = null)
    val messages by viewModel.observeMessages(chatId).collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val gifs by viewModel.gifResults.collectAsStateWithLifecycle()

    DisposableEffect(prefs.screenSecurityEnabled) {
        SecurityIntegrity.setFlagSecure(activity, prefs.screenSecurityEnabled)
        onDispose { SecurityIntegrity.setFlagSecure(activity, false) }
    }

    var inputText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showEmojiStrip by remember { mutableStateOf(false) }
    var flashArmActive by remember { mutableStateOf(false) }
    var activeFlashMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var showSafetySheet by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            isRecordingVoice = viewModel.startVoiceRecording(context)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(chatId, messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
        viewModel.markRead(chatId)
    }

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
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                BlikAvatar(
                    name = chat?.peerName ?: "Blik",
                    avatarUrl = chat?.peerAvatarUrl,
                    size = 42.dp,
                    isSystemChannel = chat?.isSystemChannel == true,
                    isVerified = chat?.isVerified == true,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chat?.peerName ?: "Chat",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = chat?.peerBid ?: "bID_...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showSafetySheet = true }) {
                    Icon(Icons.Rounded.Lock, contentDescription = "E2EE Safety Number", tint = BlikPalette.TurquoisePrimary)
                }
                if (chat?.isSystemChannel != true) {
                    IconButton(
                        onClick = {
                            onStartCall(chat?.peerName ?: "Peer", chat?.peerBid ?: "bID_peer", false)
                        },
                        modifier = Modifier.testTag("voice_call_button"),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Voice Call")
                    }
                    IconButton(
                        onClick = {
                            onStartCall(chat?.peerName ?: "Peer", chat?.peerBid ?: "bID_peer", true)
                        },
                        modifier = Modifier.testTag("video_call_button"),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video Call")
                    }
                }
            }
        }

        // Messages list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubbleRow(
                    msg = msg,
                    onDoubleTapBlink = { viewModel.toggleBlink(msg.id) },
                    onOpenFlash = { activeFlashMessage = msg },
                    onVotePoll = { optId -> viewModel.votePoll(msg.id, optId) },
                    onReply = { replyTarget = msg },
                    onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Message", msg.plaintextPreview))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    },
                    onPin = { viewModel.pinMessage(msg.id, !msg.isPinned) },
                    onDelete = { viewModel.deleteMessage(msg.id) },
                    onCallBack = {
                        onStartCall(chat?.peerName ?: "Peer", chat?.peerBid ?: "bID_peer", false)
                    },
                )
            }
        }

        // Reply bar
        AnimatedVisibility(visible = replyTarget != null) {
            replyTarget?.let { target ->
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(28.dp)
                                .background(BlikPalette.TurquoisePrimary, RoundedCornerShape(2.dp)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = target.plaintextPreview,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel reply", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Inline emoji bar
        AnimatedVisibility(visible = showEmojiStrip) {
            val emojis = listOf("😊", "😂", "🩵", "🔥", "👍", "🔒", "⚡", "👻", "🎉", "🙏")
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    emojis.forEach { em ->
                        Text(
                            text = em,
                            fontSize = 22.sp,
                            modifier = Modifier.clickable { inputText += em },
                        )
                    }
                }
            }
        }

        // Read-only channel banner OR interactive input bar
        if (chat?.isSystemChannel == true) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Text(
                    text = stringResource(R.string.chats_readonly_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BlikPalette.TurquoisePrimary,
                    modifier = Modifier
                        .padding(vertical = 16.dp, horizontal = 20.dp)
                        .testTag("readonly_channel_banner"),
                )
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // "+" Attach (tap = sheet, long-press = toggle Flash message!)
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
                                    onTap = { showAttachSheet = true },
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

                    Spacer(Modifier.width(8.dp))

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                        placeholder = {
                            Text(
                                if (isRecordingVoice) "Recording voice (AAC 32kbps)..."
                                else if (flashArmActive) "Flash message (view-once)..."
                                else stringResource(R.string.chats_message_hint),
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { showEmojiStrip = !showEmojiStrip }) {
                                Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Emoji")
                            }
                        },
                        shape = RoundedCornerShape(BlikRadius.pill),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                    )

                    Spacer(Modifier.width(8.dp))

                    // Morphing Mic / Send button
                    AnimatedContent(
                        targetState = inputText.isNotBlank(),
                        transitionSpec = { (fadeIn() + scaleIn()) togetherWith fadeOut() },
                        label = "sendMicMorph",
                    ) { hasText ->
                        if (hasText) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(BlikPalette.TurquoisePrimary)
                                    .testTag("send_message_button")
                                    .blikSpringClickable {
                                        viewModel.sendText(chatId, inputText, replyTarget, flash = flashArmActive)
                                        inputText = ""
                                        replyTarget = null
                                        flashArmActive = false
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send",
                                    tint = Color.Black,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(if (isRecordingVoice) BlikPalette.DangerRed else BlikPalette.TurquoisePrimary.copy(alpha = 0.16f))
                                    .testTag("voice_record_button")
                                    .blikSpringClickable {
                                        if (isRecordingVoice) {
                                            viewModel.stopAndSendVoice(chatId, send = true)
                                            isRecordingVoice = false
                                        } else {
                                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                                PackageManager.PERMISSION_GRANTED
                                            if (ok) {
                                                isRecordingVoice = viewModel.startVoiceRecording(context)
                                            } else {
                                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isRecordingVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = "Record Voice",
                                    tint = if (isRecordingVoice) Color.White else BlikPalette.TurquoisePrimary,
                                )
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
            onSearchGifs = viewModel::searchGifs,
            onPickMedia = { uris ->
                uris.forEach { viewModel.sendMedia(chatId, it.toString()) }
            },
            onSendCameraCapture = { isFlash, isRound ->
                viewModel.sendMedia(chatId, "camera_capture", isRoundVideo = isRound, flash = isFlash)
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
            onPickFile = { uri, name, size -> viewModel.sendFile(chatId, uri.toString(), name, size) },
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

    if (showSafetySheet) {
        val fp = remember { viewModel.getSafetyNumber() }
        AlertDialog(
            onDismissRequest = { showSafetySheet = false },
            title = { Text("End-to-End Encrypted") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    QrCodeCard(content = fp, size = 150.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(fp, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showSafetySheet = false }) { Text("Done", color = BlikPalette.TurquoisePrimary) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    msg: MessageEntity,
    onDoubleTapBlink: () -> Unit,
    onOpenFlash: () -> Unit,
    onVotePoll: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    onCallBack: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val blikColors = LocalBlikColors.current
    var showMenu by remember { mutableStateOf(false) }

    val timeLabel = remember(msg.createdAtEpochMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.createdAtEpochMs))
    }

    val bubbleColor = if (msg.isOutgoing) blikColors.outgoingBubble else blikColors.incomingBubble
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (msg.isOutgoing) 18.dp else 4.dp,
        bottomEnd = if (msg.isOutgoing) 4.dp else 18.dp,
    )

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (msg.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column(horizontalAlignment = if (msg.isOutgoing) Alignment.End else Alignment.Start) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .testTag("message_bubble_${msg.id}")
                    .combinedClickable(
                        onClick = {
                            if (msg.contentType == "flash" && !msg.viewed) onOpenFlash()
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
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (!msg.replyPreview.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = msg.replyPreview ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    when (msg.contentType) {
                        "sticker" -> Text(msg.plaintextPreview, fontSize = 52.sp)

                        "flash" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.FlashOn,
                                    contentDescription = "Flash",
                                    tint = BlikPalette.TurquoisePrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (msg.viewed) "Flash viewed & shredded" else "Tap to view Flash (5s)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }

                        "voice" -> VoiceBubbleContent(uri = msg.mediaUri, durationMs = msg.durationMs)

                        "round_video" -> {
                            Box(
                                modifier = Modifier
                                    .size(160.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0A2422))
                                    .border(2.dp, BlikPalette.TurquoisePrimary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Round Video", tint = Color.White, modifier = Modifier.size(44.dp))
                            }
                        }

                        "location" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(msg.plaintextPreview, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        "file" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(msg.fileName ?: "File", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                    Text("${msg.fileSizeBytes / 1024} KB • AES-256-GCM", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        "contact" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(msg.contactName ?: "Contact", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                    Text(msg.contactBid ?: "", style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                }
                            }
                        }

                        "poll" -> {
                            val poll = remember(msg.pollJson) {
                                msg.pollJson?.let { runCatching { Json.decodeFromString<PollData>(it) }.getOrNull() }
                            }
                            if (poll != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(poll.question, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                                    poll.options.forEach { opt ->
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onVotePoll(opt.id) },
                                            shape = RoundedCornerShape(BlikRadius.sm),
                                            color = if (opt.selectedByMe) BlikPalette.TurquoisePrimary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(opt.text, style = MaterialTheme.typography.bodySmall)
                                                Text("${opt.votes}", style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "missed_call" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(msg.plaintextPreview, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = onCallBack) {
                                    Text("Call back", color = BlikPalette.TurquoisePrimary)
                                }
                            }
                        }

                        else -> Text(msg.plaintextPreview, style = MaterialTheme.typography.bodyLarge)
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (msg.expiresAtEpochMs != null) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = "Disappearing",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (msg.isOutgoing) {
                            Icon(
                                imageVector = if (msg.state == "sent" || msg.state == "pending") Icons.Rounded.Done else Icons.Rounded.DoneAll,
                                contentDescription = msg.state,
                                tint = if (msg.state == "read") BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            if (msg.blinkCount > 0) {
                Surface(
                    shape = RoundedCornerShape(BlikRadius.pill),
                    color = BlikPalette.TurquoisePrimary.copy(alpha = 0.18f),
                    modifier = Modifier.padding(top = 3.dp),
                ) {
                    Text(
                        text = "⚡ ${msg.blinkCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BlikPalette.TurquoisePrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }

            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                DropdownMenuItem(text = { Text("Blink ⚡") }, onClick = { onDoubleTapBlink(); showMenu = false })
                DropdownMenuItem(text = { Text("Reply") }, onClick = { onReply(); showMenu = false })
                DropdownMenuItem(text = { Text("Copy") }, onClick = { onCopy(); showMenu = false })
                DropdownMenuItem(text = { Text(if (msg.isPinned) "Unpin" else "Pin") }, onClick = { onPin(); showMenu = false })
                DropdownMenuItem(text = { Text("Delete", color = BlikPalette.DangerRed) }, onClick = { onDelete(); showMenu = false })
            }
        }
    }
}

@Composable
private fun VoiceBubbleContent(uri: String?, durationMs: Long) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1.0f) }

    val player = remember(uri) {
        if (uri != null) {
            runCatching {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(uri))
                    prepare()
                }
            }.getOrNull()
        } else {
            null
        }
    }

    DisposableEffect(player) {
        onDispose { player?.release() }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = {
                player?.let {
                    if (playing) {
                        it.pause()
                        playing = false
                    } else {
                        it.setPlaybackSpeed(speed)
                        it.play()
                        playing = true
                    }
                }
            },
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "Play voice",
                tint = BlikPalette.TurquoisePrimary,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text("${(durationMs / 1000).coerceAtLeast(1)}s", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.width(10.dp))
        Surface(
            modifier = Modifier.clickable {
                speed = when (speed) {
                    1.0f -> 1.5f
                    1.5f -> 2.0f
                    else -> 1.0f
                }
                player?.setPlaybackSpeed(speed)
            },
            shape = RoundedCornerShape(BlikRadius.pill),
            color = BlikPalette.TurquoisePrimary.copy(alpha = 0.18f),
        ) {
            Text(
                text = "${speed}x",
                style = MaterialTheme.typography.bodySmall,
                color = BlikPalette.TurquoisePrimary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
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
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(onClick = onShredAndClose)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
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
