package app.blik.feature.chats

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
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
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.blik.core.data.ContactEntity
import app.blik.core.network.GifResultDto
import app.blik.core.ui.components.BlikAvatar
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.delay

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
    onSearchGifs: (String) -> Unit,
    onPickMedia: (List<Uri>) -> Unit,
    onSendCameraCapture: (isFlash: Boolean, isRoundVideo: Boolean) -> Unit,
    onStartVoiceRecord: () -> Unit,
    onSendSticker: (String) -> Unit,
    onSendGif: (GifResultDto) -> Unit,
    onSendLocation: (Double, Double) -> Unit,
    onOpenPollCreator: () -> Unit,
    onSendContact: (ContactEntity) -> Unit,
    onPickFile: (Uri, String, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(AttachSheetTab.MENU) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickMedia(uris)
            onDismiss()
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            var name = "encrypted_file.bin"
            var size = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
            if (size <= 100L * 1024L * 1024L) {
                onPickFile(uri, name, size)
            }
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
        when (tab) {
            AttachSheetTab.MENU -> {
                val items = listOf(
                    AttachOption("Photo/Video", Icons.Rounded.PhotoLibrary, Color(0xFF00C9B7)) {
                        mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    AttachOption("Camera", Icons.Rounded.CameraAlt, Color(0xFF14D6C0)) {
                        tab = AttachSheetTab.CAMERA
                    },
                    AttachOption("Voice", Icons.Rounded.Mic, Color(0xFF00A899)) {
                        onDismiss()
                        onStartVoiceRecord()
                    },
                    AttachOption("Round Video", Icons.Rounded.RadioButtonChecked, Color(0xFF2ED573)) {
                        tab = AttachSheetTab.ROUND_VIDEO
                    },
                    AttachOption("Stickers", Icons.Rounded.EmojiEmotions, Color(0xFFFFB800)) {
                        tab = AttachSheetTab.STICKERS
                    },
                    AttachOption("GIFs", Icons.Rounded.GifBox, Color(0xFFFF6B6B)) {
                        tab = AttachSheetTab.GIFS
                    },
                    AttachOption("Location", Icons.Rounded.LocationOn, Color(0xFF4DABF7)) {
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
                    AttachOption("Polls", Icons.Rounded.Poll, Color(0xFF9775FA)) {
                        onDismiss()
                        onOpenPollCreator()
                    },
                    AttachOption("Contact", Icons.Rounded.Contacts, Color(0xFF38D9A9)) {
                        tab = AttachSheetTab.CONTACT
                    },
                    AttachOption("File", Icons.Rounded.AttachFile, Color(0xFF8E8E93)) {
                        filePicker.launch("*/*")
                    },
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.height(310.dp),
                ) {
                    items(items.withIndex().toList(), key = { it.value.label }) { (idx, opt) ->
                        var shown by remember { mutableStateOf(false) }
                        LaunchedEffect(opt.label) {
                            delay(idx * 24L)
                            shown = true
                        }
                        AnimatedVisibility(
                            visible = shown,
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.8f),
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
                                Text(opt.label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                        }
                    }
                }
            }

            AttachSheetTab.STICKERS -> {
                var selectedPackIdx by remember { mutableStateOf(0) }
                val pack = BuiltInStickerPacks.packs[selectedPackIdx]
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BuiltInStickerPacks.packs.indices.toList()) { idx ->
                            val p = BuiltInStickerPacks.packs[idx]
                            Surface(
                                modifier = Modifier.clickable { selectedPackIdx = idx },
                                shape = RoundedCornerShape(BlikRadius.pill),
                                color = if (idx == selectedPackIdx) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surfaceVariant,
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
                        placeholder = { Text("Search Tenor GIFs...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(BlikRadius.pill),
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
                    onCapture = { isFlash ->
                        onSendCameraCapture(isFlash, isRound)
                        onDismiss()
                    },
                )
            }

            AttachSheetTab.CONTACT -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(contacts, key = { it.id }) { contact ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSendContact(contact)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(BlikRadius.md),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BlikAvatar(name = contact.nickname, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(contact.nickname, style = MaterialTheme.typography.bodyLarge)
                                    Text(contact.bID, style = MaterialTheme.typography.bodySmall, color = BlikPalette.TurquoisePrimary)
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
    onCapture: (isFlash: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(if (isRoundVideo) 220.dp else 260.dp)
                .clip(if (isRoundVideo) CircleShape else RoundedCornerShape(BlikRadius.lg))
                .border(
                    width = 2.dp,
                    color = BlikPalette.TurquoisePrimary,
                    shape = if (isRoundVideo) CircleShape else RoundedCornerShape(BlikRadius.lg),
                )
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (hasPermission) {
                AndroidView(
                    factory = { ctx -> PreviewView(ctx) },
                    update = { pv ->
                        val future = ProcessCameraProvider.getInstance(context)
                        future.addListener({
                            runCatching {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also { it.surfaceProvider = pv.surfaceProvider }
                                provider.unbindAll()
                                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview)
                            }
                        }, ContextCompat.getMainExecutor(context))
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text("Camera permission required", color = Color.White)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!isRoundVideo) {
                OutlinedButton(
                    onClick = { onCapture(true) },
                    shape = RoundedCornerShape(BlikRadius.pill),
                ) {
                    Icon(Icons.Rounded.FlashOn, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Send as Flash")
                }
            }
            Button(
                onClick = { onCapture(false) },
                shape = RoundedCornerShape(BlikRadius.pill),
                colors = ButtonDefaults.buttonColors(containerColor = BlikPalette.TurquoisePrimary, contentColor = Color.Black),
            ) {
                Text(if (isRoundVideo) "Send Round Video" else "Capture & Send")
            }
        }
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
                )
                options.forEachIndexed { idx, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { options[idx] = it },
                        label = { Text("Option ${idx + 1}") },
                        singleLine = true,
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
                else onResult(43.2389, 76.8897) // Almaty fallback when emulator has no GPS fix
            }
            .addOnFailureListener {
                onResult(43.2389, 76.8897)
            }
    }.onFailure {
        onResult(43.2389, 76.8897)
    }
}
