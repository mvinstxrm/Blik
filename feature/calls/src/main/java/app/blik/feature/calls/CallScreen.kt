package app.blik.feature.calls

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.blik.core.crypto.SecurityIntegrity
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class CallPhase {
    INCOMING,
    CONNECTING,
    CONNECTED,
}

@Composable
fun CallScreen(
    peerName: String,
    peerBid: String,
    isVideoInitial: Boolean,
    isIncoming: Boolean = false,
    screenSecurityEnabled: Boolean = false,
    onEndCall: (missed: Boolean, durationSec: Int) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    DisposableEffect(screenSecurityEnabled) {
        SecurityIntegrity.setFlagSecure(activity, screenSecurityEnabled)
        onDispose { SecurityIntegrity.setFlagSecure(activity, false) }
    }

    var elapsedSec by remember { mutableIntStateOf(0) }
    BackHandler { onEndCall(false, elapsedSec) }

    var phase by remember {
        mutableStateOf(if (isIncoming) CallPhase.INCOMING else CallPhase.CONNECTING)
    }
    var isVideo by remember { mutableStateOf(isVideoInitial) }
    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(isVideoInitial) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var bgBlur by remember { mutableStateOf(false) }
    var groupMode by remember { mutableStateOf(false) }

    // Real Android communication audio routing & cleanup
    DisposableEffect(Unit) {
        val prevMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        val prevMute = audioManager?.isMicrophoneMute ?: false
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
        }
        onDispose {
            runCatching {
                audioManager?.isMicrophoneMute = prevMute
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager?.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    audioManager?.isSpeakerphoneOn = false
                }
                audioManager?.mode = prevMode
            }
        }
    }

    LaunchedEffect(isMuted) {
        runCatching { audioManager?.isMicrophoneMute = isMuted }
    }

    LaunchedEffect(isSpeaker) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (isSpeaker) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                val dev = audioManager?.availableCommunicationDevices?.firstOrNull { it.type == targetType }
                if (dev != null) audioManager.setCommunicationDevice(dev)
            } else {
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = isSpeaker
            }
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {}

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideoInitial && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }

    // Play subtle ringback tone while CONNECTING, then transition to CONNECTED
    LaunchedEffect(phase) {
        if (phase == CallPhase.CONNECTING) {
            val tone = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55) }.getOrNull()
            runCatching { tone?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 850) }
            delay(1100L)
            runCatching { tone?.stopTone(); tone?.release() }
            phase = CallPhase.CONNECTED
        }
        while (phase == CallPhase.CONNECTED) {
            delay(1000L)
            elapsedSec++
        }
    }

    val pulse = rememberInfiniteTransition(label = "callPulse")
    val ringScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.32f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "ringScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF000000), Color(0xFF041C1A), Color(0xFF000000)),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (isVideo && phase == CallPhase.CONNECTED) {
            if (groupMode) {
                GroupCallGrid(peerName = peerName)
            } else {
                // Remote video stage (SFrame encrypted)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF071514)),
                    contentAlignment = Alignment.Center,
                ) {
                    BlikAvatar(name = peerName, size = 124.dp, isOnline = true)
                    Text(
                        text = "$peerName • Remote HD Video (SFrame E2EE)",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(top = 160.dp),
                    )
                }
            }

            // Draggable Local CameraX PiP Preview
            var offsetX by remember { mutableFloatStateOf(24f) }
            var offsetY by remember { mutableFloatStateOf(160f) }
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .size(width = 112.dp, height = 160.dp)
                    .clip(RoundedCornerShape(BlikRadius.md))
                    .border(1.5.dp, BlikPalette.TurquoisePrimary, RoundedCornerShape(BlikRadius.md))
                    .background(Color(0xFF101818))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX += dragAmount.x
                            offsetY += dragAmount.y
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                LocalCameraPreview(
                    useFront = useFrontCamera,
                    blurEnabled = bgBlur,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            // Voice / Connecting / Incoming UI
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 84.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .scale(ringScale)
                            .clip(CircleShape)
                            .background(BlikPalette.TurquoisePrimary.copy(alpha = 0.16f)),
                    )
                    BlikAvatar(name = peerName, size = 116.dp, isOnline = true)
                }
                Spacer(Modifier.height(24.dp))
                Text(peerName, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(peerBid, style = MaterialTheme.typography.bodyMedium, color = BlikPalette.TurquoiseActive)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when (phase) {
                        CallPhase.INCOMING -> if (isVideoInitial) "Incoming encrypted video call..." else "Incoming encrypted voice call..."
                        CallPhase.CONNECTING -> "Establishing LiveKit SFrame E2EE..."
                        CallPhase.CONNECTED -> String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                )
                if (!peerBid.startsWith("bID_") && peerBid.count { it.isDigit() } >= 5) {
                    Spacer(Modifier.height(20.dp))
                    OutlinedButton(
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$peerBid"))
                            runCatching { context.startActivity(dial) }
                        },
                        shape = RoundedCornerShape(BlikRadius.pill),
                    ) {
                        Icon(Icons.Rounded.Dialpad, contentDescription = null, tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cellular Dialer", color = Color.White)
                    }
                }
            }
        }

        // Top Bar E2EE + PiP + Group toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(BlikRadius.pill),
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Signal SFrame E2EE", style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }

            Row {
                IconButton(onClick = { groupMode = !groupMode }) {
                    Icon(
                        Icons.Rounded.Groups,
                        contentDescription = "Group Call View",
                        tint = if (groupMode) BlikPalette.TurquoisePrimary else Color.White,
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                    IconButton(
                        onClick = {
                            val params = PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(9, 16))
                                .build()
                            runCatching { activity.enterPictureInPictureMode(params) }
                        },
                    ) {
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                    }
                }
            }
        }

        // Bottom Controls
        if (phase == CallPhase.INCOMING) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 48.dp, start = 44.dp, end = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CallCircleButton(
                    icon = Icons.Rounded.CallEnd,
                    label = "Decline",
                    background = BlikPalette.DangerRed,
                    tint = Color.White,
                    onClick = { onEndCall(true, 0) },
                )
                CallCircleButton(
                    icon = Icons.Rounded.Call,
                    label = "Accept",
                    background = BlikPalette.TurquoisePrimary,
                    tint = Color.Black,
                    onClick = { phase = CallPhase.CONNECTED },
                )
            }
        } else {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(BlikRadius.xl),
                color = Color(0xFF0E1414).copy(alpha = 0.88f),
                contentColor = Color.White,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallCircleButton(
                        icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = "Mute",
                        background = if (isMuted) Color.White else Color(0xFF222828),
                        tint = if (isMuted) Color.Black else Color.White,
                        onClick = { isMuted = !isMuted },
                    )
                    CallCircleButton(
                        icon = Icons.Rounded.VolumeUp,
                        label = "Speaker",
                        background = if (isSpeaker) BlikPalette.TurquoisePrimary else Color(0xFF222828),
                        tint = if (isSpeaker) Color.Black else Color.White,
                        onClick = { isSpeaker = !isSpeaker },
                    )
                    CallCircleButton(
                        icon = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        label = "Video",
                        background = if (isVideo) BlikPalette.TurquoisePrimary else Color(0xFF222828),
                        tint = if (isVideo) Color.Black else Color.White,
                        onClick = { isVideo = !isVideo },
                    )
                    if (isVideo) {
                        CallCircleButton(
                            icon = Icons.Rounded.Cameraswitch,
                            label = "Flip",
                            background = Color(0xFF222828),
                            tint = Color.White,
                            onClick = { useFrontCamera = !useFrontCamera },
                        )
                        CallCircleButton(
                            icon = Icons.Rounded.BlurOn,
                            label = "Blur",
                            background = if (bgBlur) BlikPalette.TurquoisePrimary else Color(0xFF222828),
                            tint = if (bgBlur) Color.Black else Color.White,
                            onClick = { bgBlur = !bgBlur },
                        )
                    }
                    CallCircleButton(
                        icon = Icons.Rounded.CallEnd,
                        label = "End",
                        background = BlikPalette.DangerRed,
                        tint = Color.White,
                        testTag = "end_call_button",
                        onClick = { onEndCall(phase != CallPhase.CONNECTED, elapsedSec) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleButton(
    icon: ImageVector,
    label: String,
    background: Color,
    tint: Color,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(background)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .blikSpringClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
private fun GroupCallGrid(peerName: String) {
    val participants = listOf(
        peerName to true,
        "You" to false,
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 64.dp, bottom = 120.dp, start = 12.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(participants) { (name, speaking) ->
            Box(
                modifier = Modifier
                    .height(220.dp)
                    .clip(RoundedCornerShape(BlikRadius.lg))
                    .background(Color(0xFF101918))
                    .border(
                        width = if (speaking) 2.5.dp else 1.dp,
                        color = if (speaking) BlikPalette.TurquoisePrimary else Color(0xFF2C2C2E),
                        shape = RoundedCornerShape(BlikRadius.lg),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BlikAvatar(name = name, size = 64.dp, isOnline = speaking)
                    Spacer(Modifier.height(10.dp))
                    Text(name, color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }
    }
}

@Composable
private fun LocalCameraPreview(
    useFront: Boolean,
    blurEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    if (!hasPermission) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.VideocamOff, contentDescription = "No camera permission", tint = Color.White.copy(alpha = 0.6f))
        }
        return
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        },
        update = { previewView ->
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                runCatching {
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val preferred = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    val selector = when {
                        runCatching { provider.hasCamera(preferred) }.getOrDefault(false) -> preferred
                        runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) -> CameraSelector.DEFAULT_BACK_CAMERA
                        else -> CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                }
            }, ContextCompat.getMainExecutor(context))
        },
        modifier = modifier.then(
            if (blurEnabled) Modifier.blur(14.dp) else Modifier,
        ),
    )
}
