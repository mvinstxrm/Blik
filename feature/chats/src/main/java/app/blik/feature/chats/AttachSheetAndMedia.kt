package app.blik.feature.chats

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.blik.core.data.ContactEntity
import app.blik.core.network.GifResultDto
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

enum class AttachSheetTab {
    MENU,
    STICKERS,
    GIFS,
    CAMERA,
    ROUND_VIDEO,
    CONTACT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachBottomSheet(
    contacts: List<ContactEntity>,
    gifs: List<GifResultDto>,
    initialTab: AttachSheetTab = AttachSheetTab.MENU,
    onSearchGifs: (String) -> Unit,
    onPickMedia: (List<Uri>) -> Unit,
    onPickAudio: (Uri) -> Unit,
    onPhotoCaptured: (File, Boolean) -> Unit,
    onVideoRecorded: (File, Long, Boolean, Boolean) -> Unit,
    onStartVoiceRecord: () -> Unit,
    onSendSticker: (String) -> Unit,
    onSendGif: (GifResultDto) -> Unit,
    onSendLocation: (Double, Double) -> Unit,
    onOpenPollCreator: () -> Unit,
    onSendContact: (ContactEntity) -> Unit,
    onPickFile: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var tab by remember(initialTab) { mutableStateOf(initialTab) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickMedia(uris)
            onDismiss()
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onPickAudio(uri)
            onDismiss()
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onPickFile(uri)
            onDismiss()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            fetchBestLocation(context, onSendLocation)
            onDismiss()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        if (tab != AttachSheetTab.MENU && initialTab == AttachSheetTab.MENU) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { tab = AttachSheetTab.MENU }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = when (tab) {
                        AttachSheetTab.CAMERA -> stringResource(R.string.chats_attach_camera)
                        AttachSheetTab.ROUND_VIDEO -> stringResource(R.string.chats_attach_round_video)
                        AttachSheetTab.STICKERS -> stringResource(R.string.chats_attach_stickers)
                        AttachSheetTab.GIFS -> stringResource(R.string.chats_attach_gifs)
                        AttachSheetTab.CONTACT -> stringResource(R.string.chats_attach_contact)
                        AttachSheetTab.MENU -> ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        when (tab) {
            AttachSheetTab.MENU -> {
                val items = listOf(
                    AttachOption(stringResource(R.string.chats_attach_photo_video), Icons.Rounded.PhotoLibrary, Color(0xFF00C9B7)) {
                        mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    AttachOption(stringResource(R.string.chats_attach_camera), Icons.Rounded.CameraAlt, Color(0xFF14D6C0)) {
                        tab = AttachSheetTab.CAMERA
                    },
                    AttachOption(stringResource(R.string.chats_attach_round_video), Icons.Rounded.RadioButtonChecked, Color(0xFF2ED573)) {
                        tab = AttachSheetTab.ROUND_VIDEO
                    },
                    AttachOption(stringResource(R.string.chats_attach_voice), Icons.Rounded.Mic, Color(0xFF00A899)) {
                        onDismiss()
                        onStartVoiceRecord()
                    },
                    AttachOption(stringResource(R.string.chats_attach_audio), Icons.Rounded.MusicNote, Color(0xFFFF7A59)) {
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    AttachOption(stringResource(R.string.chats_attach_file), Icons.Rounded.AttachFile, Color(0xFF8E8E93)) {
                        filePicker.launch(arrayOf("*/*"))
                    },
                    AttachOption(stringResource(R.string.chats_attach_stickers), Icons.Rounded.EmojiEmotions, Color(0xFFFFB800)) {
                        tab = AttachSheetTab.STICKERS
                    },
                    AttachOption(stringResource(R.string.chats_attach_gifs), Icons.Rounded.GifBox, Color(0xFFFF6B6B)) {
                        tab = AttachSheetTab.GIFS
                    },
                    AttachOption(stringResource(R.string.chats_attach_location), Icons.Rounded.LocationOn, Color(0xFF4DABF7)) {
                        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (fine) {
                            fetchBestLocation(context, onSendLocation)
                            onDismiss()
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                        }
                    },
                    AttachOption(stringResource(R.string.chats_attach_poll), Icons.Rounded.Poll, Color(0xFF9775FA)) {
                        onDismiss()
                        onOpenPollCreator()
                    },
                    AttachOption(stringResource(R.string.chats_attach_contact), Icons.Rounded.Contacts, Color(0xFF38D9A9)) {
                        tab = AttachSheetTab.CONTACT
                    },
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(330.dp),
                ) {
                    items(items.withIndex().toList(), key = { it.value.label }) { (idx, opt) ->
                        var shown by remember { mutableStateOf(false) }
                        LaunchedEffect(opt.label) {
                            delay(idx * 20L)
                            shown = true
                        }
                        AnimatedVisibility(
                            visible = shown,
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .testTag("attach_${opt.label.lowercase()}")
                                    .blikSpringClickable(onClick = opt.onClick),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(BlikRadius.md))
                                        .background(opt.color.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(opt.icon, contentDescription = opt.label, tint = opt.color)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    opt.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            AttachSheetTab.STICKERS -> {
                var selectedPackIdx by remember { mutableIntStateOf(0) }
                val pack = BuiltInStickerPacks.packs[selectedPackIdx]
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BuiltInStickerPacks.packs.indices.toList()) { idx ->
                            val p = BuiltInStickerPacks.packs[idx]
                            Surface(
                                modifier = Modifier.clickable { selectedPackIdx = idx },
                                shape = RoundedCornerShape(BlikRadius.pill),
                                color = if (idx == selectedPackIdx) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (idx == selectedPackIdx) Color.Black else MaterialTheme.colorScheme.onSurface,
                            ) {
                                Text(
                                    text = p.title,
                                    color = if (idx == selectedPackIdx) Color.Black else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(pack.stickers) { sticker ->
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(BlikRadius.md))
                                    .clickable {
                                        onSendSticker(sticker)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(sticker, fontSize = 36.sp)
                            }
                        }
                    }
                }
            }

            AttachSheetTab.GIFS -> {
                var gifQuery by remember { mutableStateOf("") }
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = gifQuery,
                        onValueChange = {
                            gifQuery = it
                            onSearchGifs(it)
                        },
                        placeholder = { Text("Search GIFs...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(BlikRadius.pill),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.height(260.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(gifs, key = { it.id }) { gif ->
                            Surface(
                                modifier = Modifier
                                    .height(92.dp)
                                    .clickable {
                                        onSendGif(gif)
                                        onDismiss()
                                    },
                                shape = RoundedCornerShape(BlikRadius.md),
                                color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                                contentColor = Color.White,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF0A2422), BlikPalette.TurquoiseDeep.copy(alpha = 0.45f)),
                                            ),
                                        )
                                        .padding(12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(gif.title, color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                }
                            }
                        }
                    }
                }
            }

            AttachSheetTab.CAMERA, AttachSheetTab.ROUND_VIDEO -> {
                val isRound = tab == AttachSheetTab.ROUND_VIDEO
                CameraCaptureSheetContent(
                    isRoundVideo = isRound,
                    onPhotoCaptured = { file, isFlash ->
                        onPhotoCaptured(file, isFlash)
                        onDismiss()
                    },
                    onVideoRecorded = { file, durationMs, isFlash ->
                        onVideoRecorded(file, durationMs, isRound, isFlash)
                        onDismiss()
                    },
                    onFallbackGalleryPick = {
                        mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                )
            }

            AttachSheetTab.CONTACT -> {
                var contactFilter by remember { mutableStateOf("") }
                val filtered = remember(contacts, contactFilter) {
                    if (contactFilter.isBlank()) contacts
                    else contacts.filter {
                        it.nickname.contains(contactFilter, ignoreCase = true) ||
                            it.bID.contains(contactFilter, ignoreCase = true) ||
                            (it.phoneNumber?.contains(contactFilter, ignoreCase = true) == true)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    OutlinedTextField(
                        value = contactFilter,
                        onValueChange = { contactFilter = it },
                        placeholder = { Text(stringResource(R.string.people_search_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(BlikRadius.pill),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { contact ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSendContact(contact)
                                        onDismiss()
                                    },
                                shape = RoundedCornerShape(BlikRadius.md),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BlikAvatar(name = contact.nickname, avatarUrl = contact.avatarUrl, size = 40.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            contact.nickname,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        val handle = contact.bID.ifBlank { contact.phoneNumber.orEmpty() }
                                        if (handle.isNotBlank()) {
                                            Text(handle, style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class AttachOption(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit,
)

@Composable
private fun CameraCaptureSheetContent(
    isRoundVideo: Boolean,
    onPhotoCaptured: (file: File, isFlash: Boolean) -> Unit,
    onVideoRecorded: (file: File, durationMs: Long, isFlash: Boolean) -> Unit,
    onFallbackGalleryPick: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasMicPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        hasCameraPerm = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasMicPerm = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    LaunchedEffect(Unit) {
        val req = buildList {
            if (!hasCameraPerm) add(Manifest.permission.CAMERA)
            if (!hasMicPerm) add(Manifest.permission.RECORD_AUDIO)
        }
        if (req.isNotEmpty()) permLauncher.launch(req.toTypedArray())
    }

    var useFront by remember { mutableStateOf(isRoundVideo) }
    var videoMode by remember(isRoundVideo) { mutableStateOf(isRoundVideo) }
    var flashMode by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            val start = System.currentTimeMillis()
            while (isRecording) {
                recordingElapsedMs = System.currentTimeMillis() - start
                if (isRoundVideo && recordingElapsedMs >= 60_000L) {
                    activeRecording?.stop()
                    isRecording = false
                    break
                }
                delay(100L)
            }
        } else {
            recordingElapsedMs = 0L
        }
    }

    LaunchedEffect(hasCameraPerm, useFront, videoMode) {
        if (!hasCameraPerm) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val preferredSelector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val selector = when {
                    runCatching { provider.hasCamera(preferredSelector) }.getOrDefault(false) -> preferredSelector
                    runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) -> CameraSelector.DEFAULT_BACK_CAMERA
                    else -> CameraSelector.DEFAULT_FRONT_CAMERA
                }
                provider.unbindAll()
                if (videoMode) {
                    val recorder = Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.SD))
                        .build()
                    val vc = VideoCapture.withOutput(recorder)
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, vc)
                    videoCapture = vc
                    imageCapture = null
                } else {
                    val ic = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, ic)
                    imageCapture = ic
                    videoCapture = null
                }
                cameraError = null
            }.onFailure {
                cameraError = it.localizedMessage ?: "Camera unavailable"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(if (isRoundVideo) 236.dp else 268.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isRoundVideo) 6.dp else 0.dp)
                    .clip(if (isRoundVideo) CircleShape else RoundedCornerShape(BlikRadius.lg))
                    .border(
                        width = 2.dp,
                        color = if (isRecording) BlikPalette.DangerRed else BlikPalette.TurquoisePrimary,
                        shape = if (isRoundVideo) CircleShape else RoundedCornerShape(BlikRadius.lg),
                    )
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (hasCameraPerm && cameraError == null) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = cameraError ?: "Camera permission required",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onFallbackGalleryPick) {
                            Text("Choose from Gallery", color = BlikPalette.TurquoisePrimary)
                        }
                    }
                }
            }

            if (isRoundVideo && isRecording) {
                val progress = (recordingElapsedMs / 60_000f).coerceIn(0f, 1f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = BlikPalette.TurquoisePrimary,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            if (isRecording) {
                Surface(
                    shape = RoundedCornerShape(BlikRadius.pill),
                    color = BlikPalette.DangerRed,
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                ) {
                    Text(
                        text = MediaStorageHelper.formatDuration(recordingElapsedMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (!isRoundVideo) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier.clickable(enabled = !isRecording) { videoMode = false },
                    shape = RoundedCornerShape(BlikRadius.pill),
                    color = if (!videoMode) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (!videoMode) Color.Black else MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        text = "Photo",
                        color = if (!videoMode) Color.Black else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    modifier = Modifier.clickable(enabled = !isRecording) { videoMode = true },
                    shape = RoundedCornerShape(BlikRadius.pill),
                    color = if (videoMode) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (videoMode) Color.Black else MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        text = "Video",
                        color = if (videoMode) Color.Black else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                enabled = !isRecording,
                onClick = { useFront = !useFront },
            ) {
                Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera", tint = BlikPalette.TurquoisePrimary)
            }

            if (videoMode) {
                Button(
                    enabled = hasCameraPerm && cameraError == null,
                    onClick = {
                        if (isRecording) {
                            activeRecording?.stop()
                            isRecording = false
                        } else {
                            val vc = videoCapture ?: return@Button
                            val sub = if (isRoundVideo) "round_videos" else "media"
                            val dir = File(context.filesDir, sub).apply { mkdirs() }
                            val outFile = File(dir, "${if (isRoundVideo) "round" else "vid"}_${UUID.randomUUID()}.mp4")
                            val startedAt = System.currentTimeMillis()
                            val pending = vc.output.prepareRecording(context, FileOutputOptions.Builder(outFile).build())
                                .apply {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                        withAudioEnabled()
                                    }
                                }
                            isRecording = true
                            activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                                if (event is VideoRecordEvent.Finalize) {
                                    isRecording = false
                                    if (!event.hasError() && outFile.exists() && outFile.length() > 0L) {
                                        val dur = (System.currentTimeMillis() - startedAt).coerceAtLeast(1000L)
                                        onVideoRecorded(outFile, dur, flashMode)
                                    } else {
                                        outFile.delete()
                                        Toast.makeText(context, "Recording failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(BlikRadius.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) BlikPalette.DangerRed else BlikPalette.TurquoisePrimary,
                        contentColor = if (isRecording) Color.White else Color.Black,
                    ),
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Rounded.Stop else if (isRoundVideo) Icons.Rounded.FiberManualRecord else Icons.Rounded.Videocam,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            isRecording -> "Stop & Send"
                            isRoundVideo -> "Record Video Note"
                            else -> "Record Video"
                        },
                    )
                }
            } else {
                Button(
                    enabled = hasCameraPerm && cameraError == null,
                    onClick = {
                        val ic = imageCapture ?: return@Button
                        val dir = File(context.filesDir, "media").apply { mkdirs() }
                        val outFile = File(dir, "photo_${UUID.randomUUID()}.jpg")
                        ic.takePicture(
                            ImageCapture.OutputFileOptions.Builder(outFile).build(),
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    onPhotoCaptured(outFile, flashMode)
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    outFile.delete()
                                    Toast.makeText(context, "Capture failed", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    },
                    shape = RoundedCornerShape(BlikRadius.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlikPalette.TurquoisePrimary,
                        contentColor = Color.Black,
                    ),
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (flashMode) "Capture Flash" else "Take Photo")
                }
            }

            if (!isRoundVideo) {
                IconButton(
                    enabled = !isRecording,
                    onClick = { flashMode = !flashMode },
                ) {
                    Icon(
                        Icons.Rounded.FlashOn,
                        contentDescription = "Flash view-once",
                        tint = if (flashMode) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun PollCreatorDialog(
    onDismiss: () -> Unit,
    onCreate: (question: String, options: List<String>, multiSelect: Boolean) -> Unit,
) {
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var multiSelect by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Encrypted Poll") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Question") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = BlikPalette.TurquoisePrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                )
                options.forEachIndexed { idx, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { options[idx] = it },
                        label = { Text("Option ${idx + 1}") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                    )
                }
                if (options.size < 10) {
                    TextButton(onClick = { options.add("") }) {
                        Text("+ Add option", color = BlikPalette.TurquoisePrimary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = multiSelect, onCheckedChange = { multiSelect = it })
                    Text("Allow multiple answers")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = question.isNotBlank() && options.count { it.isNotBlank() } >= 2,
                onClick = { onCreate(question, options.toList(), multiSelect) },
                colors = ButtonDefaults.buttonColors(containerColor = BlikPalette.TurquoisePrimary, contentColor = Color.Black),
            ) {
                Text("Send Poll")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@SuppressLint("MissingPermission")
private fun fetchBestLocation(context: android.content.Context, onResult: (Double, Double) -> Unit) {
    runCatching {
        LocationServices.getFusedLocationProviderClient(context)
            .lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null) onResult(loc.latitude, loc.longitude)
                else onResult(43.2389, 76.8897)
            }
            .addOnFailureListener {
                onResult(43.2389, 76.8897)
            }
    }.onFailure {
        onResult(43.2389, 76.8897)
    }
}
