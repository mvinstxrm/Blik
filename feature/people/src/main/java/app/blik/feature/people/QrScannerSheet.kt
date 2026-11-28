package app.blik.feature.people

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.blik.core.ui.R
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

fun extractBidFromQr(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val extracted = when {
        trimmed.contains("/u/") -> trimmed.substringAfterLast("/u/").substringBefore("?").substringBefore("#")
        trimmed.startsWith("blik://u/", ignoreCase = true) -> trimmed.substringAfter("blik://u/").substringBefore("?")
        else -> trimmed
    }.trim().removePrefix("@")

    val cleanBody = if (extracted.startsWith("bID_", ignoreCase = true)) {
        extracted.substring(4)
    } else {
        extracted
    }
    if (cleanBody.length !in 4..32) return null
    if (!cleanBody.all { it.isLetterOrDigit() || it == '_' }) return null
    return "bID_${cleanBody.lowercase()}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerSheet(
    onScannedBid: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var alreadyHandled by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPerm = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(hasCameraPerm) {
        if (!hasCameraPerm) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val reader = MultiFormatReader().apply {
                    setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
                }
                val analyzer = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analyzer.setAnalyzer(analysisExecutor) { image ->
                    try {
                        if (alreadyHandled) return@setAnalyzer
                        val plane = image.planes.firstOrNull() ?: return@setAnalyzer
                        val buffer = plane.buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        val source = PlanarYUVLuminanceSource(
                            bytes,
                            image.width,
                            image.height,
                            0,
                            0,
                            image.width,
                            image.height,
                            false,
                        )
                        val binary = BinaryBitmap(HybridBinarizer(source))
                        val result = runCatching { reader.decodeWithState(binary) }.getOrNull()
                        reader.reset()
                        val parsedBid = result?.text?.let(::extractBidFromQr)
                        if (parsedBid != null && !alreadyHandled) {
                            alreadyHandled = true
                            mainHandler.post { onScannedBid(parsedBid) }
                        }
                    } finally {
                        image.close()
                    }
                }
                val selector = if (runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analyzer)
                cameraError = null
            }.onFailure {
                cameraError = it.localizedMessage ?: "Camera unavailable"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.people_scan_qr),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.people_qr_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Box(
                modifier = Modifier
                    .size(250.dp)
                    .clip(RoundedCornerShape(BlikRadius.lg))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (hasCameraPerm && cameraError == null) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize(),
                    )
                    Canvas(modifier = Modifier.fillMaxSize().padding(22.dp)) {
                        val c = BlikPalette.TurquoisePrimary
                        val len = 34.dp.toPx()
                        val stroke = 4.dp.toPx()
                        // Top-left
                        drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke, StrokeCap.Round)
                        drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke, StrokeCap.Round)
                        // Top-right
                        drawLine(c, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke, StrokeCap.Round)
                        drawLine(c, Offset(size.width, 0f), Offset(size.width, len), stroke, StrokeCap.Round)
                        // Bottom-left
                        drawLine(c, Offset(0f, size.height), Offset(len, size.height), stroke, StrokeCap.Round)
                        drawLine(c, Offset(0f, size.height), Offset(0f, size.height - len), stroke, StrokeCap.Round)
                        // Bottom-right
                        drawLine(c, Offset(size.width, size.height), Offset(size.width - len, size.height), stroke, StrokeCap.Round)
                        drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - len), stroke, StrokeCap.Round)
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = BlikPalette.TurquoisePrimary,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = cameraError ?: stringResource(R.string.people_qr_hint),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                        if (!hasCameraPerm) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BlikPalette.TurquoisePrimary,
                                    contentColor = Color.Black,
                                ),
                            ) {
                                Text("Allow Camera")
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val raw = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                    val parsed = extractBidFromQr(raw)
                    if (parsed != null) {
                        onScannedBid(parsed)
                    } else {
                        Toast.makeText(context, "No valid Blik link or bID in clipboard", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("qr_paste_clipboard_button"),
                shape = RoundedCornerShape(BlikRadius.md),
            ) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                Spacer(Modifier.width(8.dp))
                Text("Paste Blik link / bID")
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}
