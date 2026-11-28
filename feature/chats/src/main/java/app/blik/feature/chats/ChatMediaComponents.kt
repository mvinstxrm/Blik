package app.blik.feature.chats

import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.blik.core.data.ChatEntity
import app.blik.core.data.MessageEntity
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.QrCodeCard
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun ImageMessageContent(
    msg: MessageEntity,
    textColor: Color,
    onOpenFullScreen: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!msg.mediaUri.isNullOrBlank()) {
            AsyncImage(
                model = msg.mediaUri,
                contentDescription = msg.fileName ?: "Photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 240.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable(onClick = onOpenFullScreen),
            )
        }
        val caption = msg.plaintextPreview
        if (caption.isNotBlank() && caption != msg.fileName && caption != "Photo") {
            Text(caption, style = MaterialTheme.typography.bodyMedium, color = textColor)
        }
    }
}

@Composable
internal fun VideoMessageContent(
    msg: MessageEntity,
    textColor: Color,
    onOpenPlayer: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A1615))
                .clickable(onClick = onOpenPlayer),
            contentAlignment = Alignment.Center,
        ) {
            if (!msg.mediaUri.isNullOrBlank()) {
                AsyncImage(
                    model = msg.mediaUri,
                    contentDescription = msg.fileName ?: "Video",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f)),
            )
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(BlikPalette.TurquoisePrimary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Video", tint = Color.Black, modifier = Modifier.size(30.dp))
            }
            Surface(
                shape = RoundedCornerShape(BlikRadius.pill),
                color = Color.Black.copy(alpha = 0.65f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = MediaStorageHelper.formatDuration(msg.durationMs.coerceAtLeast(1000L)),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        val caption = msg.plaintextPreview
        if (caption.isNotBlank() && caption != msg.fileName && !caption.startsWith("Video")) {
            Text(caption, style = MaterialTheme.typography.bodyMedium, color = textColor)
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun RoundVideoBubbleContent(
    msg: MessageEntity,
    onFallbackOpen: () -> Unit,
) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val player = remember(msg.mediaUri) {
        val uri = msg.mediaUri
        if (!uri.isNullOrBlank()) {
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
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    playing = false
                    progress = 0f
                    player?.seekTo(0)
                    player?.pause()
                }
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            player?.release()
        }
    }

    LaunchedEffect(playing, player) {
        while (playing && player != null) {
            val dur = player.duration.coerceAtLeast(1L)
            progress = (player.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            delay(80L)
        }
    }

    Box(
        modifier = Modifier
            .size(196.dp)
            .clickable {
                if (player == null) {
                    onFallbackOpen()
                } else if (playing) {
                    player.pause()
                    playing = false
                } else {
                    player.play()
                    playing = true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A2422))
                .border(1.5.dp, BlikPalette.TurquoisePrimary.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (player != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            this.player = player
                        }
                    },
                    update = { view -> view.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!playing) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Video Note", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Surface(
                shape = RoundedCornerShape(BlikRadius.pill),
                color = Color.Black.copy(alpha = 0.6f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
            ) {
                Text(
                    text = MediaStorageHelper.formatDuration(msg.durationMs.coerceAtLeast(1000L)),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        if (playing) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawArc(
                    color = BlikPalette.TurquoisePrimary,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
internal fun VoiceBubbleContent(
    msg: MessageEntity,
    textColor: Color,
    metaColor: Color,
) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var progress by remember { mutableFloatStateOf(0f) }
    var positionMs by remember { mutableLongStateOf(0L) }

    val player = remember(msg.mediaUri) {
        val uri = msg.mediaUri
        if (!uri.isNullOrBlank()) {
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
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    playing = false
                    progress = 0f
                    positionMs = 0L
                    player?.seekTo(0)
                    player?.pause()
                }
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            player?.release()
        }
    }

    LaunchedEffect(playing, player) {
        while (playing && player != null) {
            val dur = player.duration.coerceAtLeast(msg.durationMs.coerceAtLeast(1000L))
            positionMs = player.currentPosition.coerceAtLeast(0L)
            progress = (positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            delay(80L)
        }
    }

    val bars = remember(msg.id) {
        val seed = abs(msg.id.hashCode())
        List(22) { idx ->
            0.25f + (((seed shr (idx % 12)) + idx * 7) % 75) / 100f
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.width(230.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(BlikPalette.TurquoisePrimary)
                .clickable {
                    player?.let {
                        if (playing) {
                            it.pause()
                            playing = false
                        } else {
                            it.setPlaybackSpeed(speed)
                            it.play()
                            playing = true
                        }
                    } ?: Toast.makeText(context, "Audio file unavailable", Toast.LENGTH_SHORT).show()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "Play voice",
                tint = Color.Black,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bars.forEachIndexed { idx, h ->
                    val filled = (idx / bars.size.toFloat()) <= progress
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((20f * h).dp.coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (filled || playing && idx == 0) BlikPalette.TurquoisePrimary
                                else metaColor.copy(alpha = 0.45f),
                            ),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val displayMs = if (playing) positionMs else msg.durationMs.coerceAtLeast(1000L)
                Text(
                    text = MediaStorageHelper.formatDuration(displayMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor,
                )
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
                    color = BlikPalette.TurquoisePrimary.copy(alpha = 0.22f),
                    contentColor = BlikPalette.TurquoisePrimary,
                ) {
                    Text(
                        text = "${speed}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = BlikPalette.TurquoisePrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AudioTrackBubbleContent(
    msg: MessageEntity,
    textColor: Color,
    metaColor: Color,
) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember(msg.durationMs) { mutableLongStateOf(msg.durationMs.coerceAtLeast(1000L)) }

    val player = remember(msg.mediaUri) {
        val uri = msg.mediaUri
        if (!uri.isNullOrBlank()) {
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
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    player?.duration?.takeIf { it > 0L }?.let { totalDurationMs = it }
                } else if (playbackState == Player.STATE_ENDED) {
                    playing = false
                    progress = 0f
                    positionMs = 0L
                    player?.seekTo(0)
                    player?.pause()
                }
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            player?.release()
        }
    }

    LaunchedEffect(playing, player) {
        while (playing && player != null) {
            val dur = player.duration.takeIf { it > 0L } ?: totalDurationMs
            totalDurationMs = dur
            positionMs = player.currentPosition.coerceAtLeast(0L)
            progress = (positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            delay(150L)
        }
    }

    Column(modifier = Modifier.width(240.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(BlikPalette.TurquoisePrimary)
                    .clickable {
                        player?.let {
                            if (playing) {
                                it.pause()
                                playing = false
                            } else {
                                it.play()
                                playing = true
                            }
                        } ?: MediaStorageHelper.openWithSystem(context, msg.mediaUri, msg.mimeType)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.MusicNote,
                    contentDescription = "Play track",
                    tint = Color.Black,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = msg.fileName ?: msg.plaintextPreview,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${MediaStorageHelper.formatDuration(if (playing) positionMs else totalDurationMs)} • ${MediaStorageHelper.formatBytes(msg.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = metaColor,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Slider(
            value = progress,
            onValueChange = { frac ->
                progress = frac
                val seekTarget = (frac * totalDurationMs).toLong()
                positionMs = seekTarget
                player?.seekTo(seekTarget)
            },
            colors = SliderDefaults.colors(
                thumbColor = BlikPalette.TurquoisePrimary,
                activeTrackColor = BlikPalette.TurquoisePrimary,
                inactiveTrackColor = metaColor.copy(alpha = 0.3f),
            ),
            modifier = Modifier.height(22.dp),
        )
    }
}

@Composable
internal fun FileBubbleContent(
    msg: MessageEntity,
    textColor: Color,
    metaColor: Color,
    onOpen: () -> Unit,
) {
    val ext = (msg.fileName ?: msg.plaintextPreview).substringAfterLast('.', "FILE").uppercase().take(4)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(vertical = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BlikPalette.TurquoisePrimary.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(18.dp))
                Text(ext, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = BlikPalette.TurquoisePrimary)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = msg.fileName ?: msg.plaintextPreview,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${MediaStorageHelper.formatBytes(msg.fileSizeBytes)} • Tap to open",
                style = MaterialTheme.typography.bodySmall,
                color = metaColor,
            )
        }
        Icon(Icons.Rounded.OpenInNew, contentDescription = "Open file", tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun GifBubbleContent(msg: MessageEntity) {
    val transition = rememberInfiniteTransition(label = "gifBubble")
    val shimmer by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "gifShimmer",
    )
    val loadableUrl = msg.mediaUri?.takeIf {
        it.startsWith("http", ignoreCase = true) &&
            (it.endsWith(".gif", true) || it.endsWith(".webp", true) || it.endsWith(".png", true) || it.endsWith(".jpg", true))
    }

    Box(
        modifier = Modifier
            .width(220.dp)
            .height(140.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF061B19), BlikPalette.TurquoiseDeep.copy(alpha = shimmer)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (loadableUrl != null) {
            AsyncImage(
                model = loadableUrl,
                contentDescription = msg.plaintextPreview,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            text = msg.plaintextPreview,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(12.dp),
        )
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.65f),
            contentColor = BlikPalette.TurquoisePrimary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
        ) {
            Text(
                text = "GIF",
                color = BlikPalette.TurquoisePrimary,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
internal fun FullScreenPhotoViewerDialog(
    msg: MessageEntity,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            AsyncImage(
                model = msg.mediaUri,
                contentDescription = msg.fileName ?: "Photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onDismiss),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
                Row {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val saved = MediaStorageHelper.saveToGallery(context, msg.mediaUri, msg.mimeType, msg.fileName)
                                Toast.makeText(context, if (saved) "Saved to Gallery" else "Save failed", Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Save to Gallery", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            MediaStorageHelper.shareMedia(context, msg.mediaUri, msg.mimeType, msg.fileName ?: "Photo")
                        },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun FullScreenVideoPlayerDialog(
    msg: MessageEntity,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(msg.mediaUri) {
        ExoPlayer.Builder(context).build().apply {
            msg.mediaUri?.let { setMediaItem(MediaItem.fromUri(it)) }
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
                Row {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val saved = MediaStorageHelper.saveToGallery(context, msg.mediaUri, msg.mimeType ?: "video/mp4", msg.fileName)
                                Toast.makeText(context, if (saved) "Saved to Gallery" else "Save failed", Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Save to Gallery", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            MediaStorageHelper.shareMedia(context, msg.mediaUri, msg.mimeType ?: "video/mp4", msg.fileName ?: "Video")
                        },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatInfoBottomSheet(
    chat: ChatEntity,
    messages: List<MessageEntity>,
    safetyFingerprint: String,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenMediaMsg: (MessageEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val mediaMsgs = remember(messages) { messages.filter { it.contentType in setOf("image", "video", "round_video") && !it.mediaUri.isNullOrBlank() } }
    val audioMsgs = remember(messages) { messages.filter { it.contentType in setOf("audio", "voice") && !it.mediaUri.isNullOrBlank() } }
    val fileMsgs = remember(messages) { messages.filter { it.contentType == "file" && !it.mediaUri.isNullOrBlank() } }
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BlikAvatar(
                name = chat.peerName,
                avatarUrl = chat.peerAvatarUrl,
                size = 76.dp,
                isSystemChannel = chat.isSystemChannel,
                isVerified = chat.isVerified,
            )
            Spacer(Modifier.height(10.dp))
            Text(chat.peerName, style = MaterialTheme.typography.titleLarge)
            Text(chat.peerBid, style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onTogglePin, shape = RoundedCornerShape(BlikRadius.md)) {
                    Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (chat.isPinned) "Unpin" else "Pin")
                }
                OutlinedButton(onClick = onToggleMute, shape = RoundedCornerShape(BlikRadius.md)) {
                    Icon(Icons.Rounded.NotificationsOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (chat.isMuted) "Unmute" else "Mute")
                }
            }
            Spacer(Modifier.height(12.dp))
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Media (${mediaMsgs.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Audio (${audioMsgs.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Files (${fileMsgs.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("E2EE") })
            }
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth().height(230.dp)) {
                when (selectedTab) {
                    0 -> {
                        if (mediaMsgs.isEmpty()) {
                            Text("No shared media yet", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(mediaMsgs, key = { it.id }) { m ->
                                    Box(
                                        modifier = Modifier
                                            .height(84.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.Black.copy(alpha = 0.25f))
                                            .clickable { onOpenMediaMsg(m) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AsyncImage(model = m.mediaUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        if (m.contentType != "image") {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        if (audioMsgs.isEmpty()) {
                            Text("No audio or voice messages yet", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(audioMsgs, key = { it.id }) { m ->
                                    Surface(
                                        shape = RoundedCornerShape(BlikRadius.md),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            MediaStorageHelper.openWithSystem(context, m.mediaUri, m.mimeType)
                                        },
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                            Spacer(Modifier.width(10.dp))
                                            Text(m.fileName ?: m.plaintextPreview, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(MediaStorageHelper.formatDuration(m.durationMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        if (fileMsgs.isEmpty()) {
                            Text("No shared files yet", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(fileMsgs, key = { it.id }) { m ->
                                    Surface(
                                        shape = RoundedCornerShape(BlikRadius.md),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            MediaStorageHelper.openWithSystem(context, m.mediaUri, m.mimeType)
                                        },
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                                            Spacer(Modifier.width(10.dp))
                                            Text(m.fileName ?: m.plaintextPreview, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(MediaStorageHelper.formatBytes(m.fileSizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            QrCodeCard(content = safetyFingerprint, size = 140.dp)
                            Spacer(Modifier.height(8.dp))
                            Text(safetyFingerprint, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun ForwardMessageDialog(
    chats: List<ChatEntity>,
    onSelectChat: (ChatEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Forward message") },
        text = {
            val targets = chats.filter { !it.isSystemChannel }
            if (targets.isEmpty()) {
                Text("No destination chats available.")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(targets, key = { it.id }) { c ->
                        Surface(
                            shape = RoundedCornerShape(BlikRadius.md),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth().clickable { onSelectChat(c) },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BlikAvatar(name = c.peerName, avatarUrl = c.peerAvatarUrl, size = 38.dp, isVerified = c.isVerified)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(c.peerName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                                    Text(c.peerBid, style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
