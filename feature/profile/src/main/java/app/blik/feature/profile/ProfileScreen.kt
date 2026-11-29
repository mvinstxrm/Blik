package app.blik.feature.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.blik.core.data.AuthRepository
import app.blik.core.data.AvatarStorage
import app.blik.core.data.BlikPreferencesStore
import app.blik.core.data.BlikUserPreferences
import app.blik.core.data.ChatRepository
import app.blik.core.ui.R
import app.blik.core.ui.components.BCardView
import app.blik.core.ui.components.BlikLogoMark
import app.blik.core.ui.components.QrCodeCard
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProfileViewModel(
    private val prefsStore: BlikPreferencesStore,
    private val chatRepository: ChatRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val prefs = prefsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        BlikUserPreferences(),
    )
    val sentCount = chatRepository.sentCount.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0,
    )

    fun updateNickname(name: String) {
        if (name.trim().length < 2) return
        viewModelScope.launch {
            authRepository.updateProfileRemote(nickname = name.trim().take(32))
        }
    }

    fun updateAvatar(uri: String?) {
        viewModelScope.launch {
            authRepository.updateProfileRemote(avatarUrl = uri)
        }
    }

    fun updateStatus(status: String) {
        viewModelScope.launch {
            authRepository.updateProfileRemote(status = status.trim().take(48))
        }
    }

    fun recordBCardShare() {
        viewModelScope.launch {
            prefsStore.incrementBCardShares()
        }
    }

    fun logout(credentialManager: androidx.credentials.CredentialManager? = null, onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.logout(credentialManager)
            onLoggedOut()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onOpenDevices: () -> Unit,
    onLoggedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val sentCount by viewModel.sentCount.collectAsStateWithLifecycle()

    var editingNickname by remember { mutableStateOf(false) }
    var nicknameDraft by remember(prefs.userNickname) { mutableStateOf(prefs.userNickname) }
    var editingStatus by remember { mutableStateOf(false) }
    var statusDraft by remember(prefs.userStatus) { mutableStateOf(prefs.userStatus) }
    var showBCardSheet by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val persisted = AvatarStorage.persistAvatarUri(context, uri)
                viewModel.updateAvatar(persisted ?: uri.toString())
            }
        }
    }

    val bId = prefs.userBid.ifBlank { "bID_blik_user" }
    val nickname = prefs.userNickname.ifBlank { "Blik User" }
    val memberDate = remember(prefs.memberSinceEpochMs) {
        val ts = if (prefs.memberSinceEpochMs > 0L) prefs.memberSinceEpochMs else System.currentTimeMillis()
        SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(ts))
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 108.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .testTag("profile_avatar_button")
                    .blikSpringClickable {
                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (!prefs.userAvatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = prefs.userAvatarUrl,
                        contentDescription = nickname,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(
                                elevation = 20.dp,
                                shape = CircleShape,
                                ambientColor = BlikPalette.TurquoisePrimary,
                                spotColor = BlikPalette.TurquoisePrimary,
                            )
                            .clip(CircleShape),
                    )
                } else {
                    BlikLogoMark(
                        size = 116.dp,
                        containerColor = BlikPalette.TurquoisePrimary,
                        letterColor = Color.White,
                        showGlow = true,
                    )
                }
            }
        }

        item {
            if (editingNickname) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = nicknameDraft,
                        onValueChange = { nicknameDraft = it.take(32) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            cursorColor = BlikPalette.TurquoisePrimary,
                        ),
                    )
                    IconButton(
                        onClick = {
                            viewModel.updateNickname(nicknameDraft)
                            editingNickname = false
                        },
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Save", tint = BlikPalette.TurquoisePrimary)
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        nickname,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (prefs.ghostMode) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Ghost Mode active",
                            tint = BlikPalette.TurquoisePrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = { editingNickname = true }) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Edit nickname",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .testTag("copy_bid_chip")
                    .blikSpringClickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("bID", bId))
                        Toast.makeText(context, context.getString(R.string.profile_copied), Toast.LENGTH_SHORT).show()
                    },
                shape = RoundedCornerShape(BlikRadius.pill),
                color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                contentColor = BlikPalette.TurquoisePrimary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = bId,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = BlikPalette.TurquoisePrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy bID",
                        tint = BlikPalette.TurquoisePrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            if (editingStatus) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = statusDraft,
                        onValueChange = { statusDraft = it.take(48) },
                        placeholder = { Text(stringResource(R.string.profile_status_hint)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                            focusedBorderColor = BlikPalette.TurquoisePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            cursorColor = BlikPalette.TurquoisePrimary,
                        ),
                    )
                    IconButton(
                        onClick = {
                            viewModel.updateStatus(statusDraft)
                            editingStatus = false
                        },
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Save status", tint = BlikPalette.TurquoisePrimary)
                    }
                }
            } else {
                val isRu = prefs.language.code == "ru"
                val presets = if (isRu) {
                    listOf("🔐 На связи", "🎧 Музыка", "✈️ В пути", "🔕 Занят", "☕ Кофе")
                } else {
                    listOf("🔐 Online", "🎧 Listening", "✈️ Traveling", "🔕 Busy", "☕ Coffee")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        modifier = Modifier
                            .testTag("profile_status_pill")
                            .blikSpringClickable { editingStatus = true },
                        shape = RoundedCornerShape(BlikRadius.pill),
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(
                            text = prefs.userStatus.ifBlank { "+ ${stringResource(R.string.profile_status_hint)}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (prefs.userStatus.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(presets) { preset ->
                            val selected = prefs.userStatus == preset
                            Surface(
                                modifier = Modifier.blikSpringClickable {
                                    viewModel.updateStatus(if (selected) "" else preset)
                                },
                                shape = RoundedCornerShape(BlikRadius.pill),
                                color = if (selected) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surface,
                                contentColor = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                            ) {
                                Text(
                                    text = preset,
                                    color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            QrCodeCard(content = "https://blik.app/u/$bId", size = 160.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "blik.app/u/$bId",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatPill(label = "Member since", value = memberDate, modifier = Modifier.weight(1f))
                StatPill(label = "Messages", value = sentCount.toString(), modifier = Modifier.weight(1f))
                StatPill(label = "B-Card shares", value = prefs.bCardShares.toString(), modifier = Modifier.weight(1f))
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { showBCardSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("share_bcard_button"),
                    shape = RoundedCornerShape(BlikRadius.md),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlikPalette.TurquoisePrimary,
                        contentColor = Color.Black,
                    ),
                ) {
                    Icon(Icons.Rounded.Badge, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_share_bcard), style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = { editingNickname = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(BlikRadius.md),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Edit profile")
                }

                OutlinedButton(
                    onClick = onOpenDevices,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(BlikRadius.md),
                ) {
                    Icon(Icons.Rounded.Devices, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_manage_devices))
                }

                OutlinedButton(
                    onClick = {
                        val cm = androidx.credentials.CredentialManager.create(context)
                        viewModel.logout(cm, onLoggedOut)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("logout_button"),
                    shape = RoundedCornerShape(BlikRadius.md),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = BlikPalette.DangerRed)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_logout), color = BlikPalette.DangerRed)
                }
            }
        }
    }

    if (showBCardSheet) {
        ModalBottomSheet(onDismissRequest = { showBCardSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BCardView(nickname = nickname, bId = bId, status = prefs.userStatus)
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) {
                                    val bmp = renderBCardBitmap(nickname, bId)
                                    saveBitmapToGallery(context, bmp, "blik_bcard_$bId.png")
                                }
                                Toast.makeText(
                                    context,
                                    if (saved) "Saved B-Card to Gallery" else "Could not save B-Card",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(BlikRadius.md),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val bmp = withContext(Dispatchers.IO) { renderBCardBitmap(nickname, bId) }
                                shareBCardBitmap(context, bmp, bId)
                                viewModel.recordBCardShare()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(BlikRadius.md),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BlikPalette.TurquoisePrimary,
                            contentColor = Color.Black,
                        ),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(BlikRadius.md),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = BlikPalette.TurquoisePrimary)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun renderBCardBitmap(nickname: String, bId: String): Bitmap {
    val w = 900
    val h = 1200
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            intArrayOf(0xFF031B19.toInt(), 0xFF063934.toInt(), 0xFF009E90.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 64f, 64f, bgPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 56f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF14D6C0.toInt()
        textSize = 40f
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("BLIK B-CARD", w / 2f, 110f, subPaint)

    val qrSize = 480
    val matrix = QRCodeWriter().encode("https://blik.app/u/$bId", BarcodeFormat.QR_CODE, qrSize, qrSize)
    val qrBmp = Bitmap.createBitmap(qrSize, qrSize, Bitmap.Config.ARGB_8888)
    for (x in 0 until qrSize) {
        for (y in 0 until qrSize) {
            qrBmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    canvas.drawRoundRect(180f, 220f, 720f, 760f, 40f, 40f, cardPaint)
    canvas.drawBitmap(qrBmp, 210f, 250f, null)

    canvas.drawText(nickname, w / 2f, 900f, titlePaint)
    canvas.drawText(bId, w / 2f, 975f, subPaint)
    return bmp
}

private fun saveBitmapToGallery(context: Context, bmp: Bitmap, filename: String): Boolean {
    return runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Blik")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        true
    }.getOrDefault(false)
}

private fun shareBCardBitmap(context: Context, bmp: Bitmap, bId: String) {
    val dir = File(context.cacheDir, "bcards").apply { mkdirs() }
    val file = File(dir, "bcard_$bId.png")
    FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Add me on Blik: https://blik.app/u/$bId")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share B-Card"))
}
