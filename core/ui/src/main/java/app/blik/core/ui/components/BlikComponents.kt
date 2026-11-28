package app.blik.core.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

enum class BlikLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val flag: String,
) {
    EN("en", "English", "English", "🇺🇸"),
    RU("ru", "Русский", "Russian", "🇷🇺"),
    DE("de", "Deutsch", "German", "🇩🇪"),
    ES("es", "Español", "Spanish", "🇪🇸"),
    FR("fr", "Français", "French", "🇫🇷"),
    ZH("zh", "中文", "Chinese", "🇨🇳"),
    AR("ar", "العربية", "Arabic", "🇸🇦"),
    TR("tr", "Türkçe", "Turkish", "🇹🇷"),
    UK("uk", "Українська", "Ukrainian", "🇺🇦"),
    KK("kk", "Қазақша", "Kazakh", "🇰🇿");

    companion object {
        fun fromCode(code: String): BlikLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

enum class BlikIconVariant(val id: String, val label: String) {
    WHITE("white", "White"),
    BLACK("black", "Black"),
    TURQUOISE("turquoise", "Turquoise"),
    OUTLINE("outline", "Outline"),
}

data class ChatWallpaper(
    val id: String,
    val name: String,
    val darkColors: List<Color>,
    val lightColors: List<Color>,
)

object BlikWallpapers {
    val all = listOf(
        ChatWallpaper(
            id = "obsidian",
            name = "Obsidian",
            darkColors = listOf(Color(0xFF000000), Color(0xFF061614)),
            lightColors = listOf(Color(0xFFFFFFFF), Color(0xFFF2FAF9)),
        ),
        ChatWallpaper(
            id = "aurora",
            name = "Turquoise Aurora",
            darkColors = listOf(Color(0xFF031413), Color(0xFF072B27), Color(0xFF000000)),
            lightColors = listOf(Color(0xFFE7FBF8), Color(0xFFF6FDFC), Color(0xFFFFFFFF)),
        ),
        ChatWallpaper(
            id = "midnight",
            name = "Midnight Teal",
            darkColors = listOf(Color(0xFF060B12), Color(0xFF0B2228)),
            lightColors = listOf(Color(0xFFEEF5FA), Color(0xFFF7FAFC)),
        ),
        ChatWallpaper(
            id = "carbon",
            name = "Carbon Pure",
            darkColors = listOf(Color(0xFF050505), Color(0xFF0F0F11)),
            lightColors = listOf(Color(0xFFF7F7F7), Color(0xFFFFFFFF)),
        ),
    )

    fun byId(id: String): ChatWallpaper = all.firstOrNull { it.id == id } ?: all.first()
}

fun Modifier.blikSpringClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    role: Role? = Role.Button,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.75f,
            stiffness = 400f,
        ),
        label = "springPress",
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

@Composable
fun BlikLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    containerColor: Color = Color.White,
    letterColor: Color = BlikPalette.TurquoisePrimary,
    outlineOnly: Boolean = false,
    showGlow: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (showGlow) {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(size * 0.28f),
                        ambientColor = BlikPalette.TurquoisePrimary,
                        spotColor = BlikPalette.TurquoisePrimary,
                    )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(size * 0.28f))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            fun sx(x: Float) = x / 108f * w
            fun sy(y: Float) = y / 108f * h

            val outer = Path().apply {
                fillType = PathFillType.EvenOdd
                moveTo(sx(34f), sy(33f))
                cubicTo(sx(34f), sy(29.5f), sx(36.5f), sy(27f), sx(40f), sy(27f))
                lineTo(sx(58f), sy(27f))
                cubicTo(sx(69f), sy(27f), sx(74f), sy(33f), sx(74f), sy(40.5f))
                cubicTo(sx(74f), sy(46f), sx(70.5f), sy(50f), sx(66f), sy(52f))
                cubicTo(sx(72f), sy(54f), sx(76f), sy(59f), sx(76f), sy(66.5f))
                cubicTo(sx(76f), sy(75f), sx(69.5f), sy(81f), sx(59f), sy(81f))
                lineTo(sx(40f), sy(81f))
                cubicTo(sx(36.5f), sy(81f), sx(34f), sy(78.5f), sx(34f), sy(75f))
                close()

                moveTo(sx(44f), sy(36f))
                lineTo(sx(44f), sy(48f))
                lineTo(sx(56f), sy(48f))
                cubicTo(sx(61.5f), sy(48f), sx(64.5f), sy(45.5f), sx(64.5f), sy(42f))
                cubicTo(sx(64.5f), sy(38.5f), sx(61.5f), sy(36f), sx(56f), sy(36f))
                close()

                moveTo(sx(44f), sy(57f))
                lineTo(sx(44f), sy(72f))
                lineTo(sx(58f), sy(72f))
                cubicTo(sx(63.5f), sy(72f), sx(66.5f), sy(68f), sx(66.5f), sy(64f))
                cubicTo(sx(66.5f), sy(60f), sx(63.5f), sy(57f), sx(58f), sy(57f))
                close()
            }

            if (outlineOnly) {
                drawPath(
                    path = outer,
                    color = letterColor,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.045f),
                )
            } else {
                drawPath(
                    path = outer,
                    brush = Brush.linearGradient(
                        colors = listOf(letterColor, letterColor.copy(alpha = 0.85f)),
                        start = Offset(0f, 0f),
                        end = Offset(w, h),
                    ),
                )
            }
        }
    }
}

@Composable
fun BlikWordmark(
    modifier: Modifier = Modifier,
    onTripleTap: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    var tapTimestamps = remember { mutableListOf<Long>() }

    Row(
        modifier = modifier
            .then(
                if (onTripleTap != null) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                val now = System.currentTimeMillis()
                                tapTimestamps.add(now)
                                tapTimestamps.removeAll { now - it > 900L }
                                if (tapTimestamps.size >= 3) {
                                    tapTimestamps.clear()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTripleTap()
                                }
                            },
                        )
                    }
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BlikLogoMark(
            size = 32.dp,
            containerColor = BlikPalette.TurquoisePrimary,
            letterColor = Color.White,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Blik",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
fun BlikAvatar(
    name: String,
    avatarUrl: String? = null,
    size: Dp = 52.dp,
    isSystemChannel: Boolean = false,
    isVerified: Boolean = false,
    isGhost: Boolean = false,
    isOnline: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(size)) {
        val shape = RoundedCornerShape(size * 0.30f)
        if (isSystemChannel) {
            BlikLogoMark(
                size = size,
                containerColor = BlikPalette.TurquoisePrimary,
                letterColor = Color.White,
                showGlow = false,
            )
        } else if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
            )
        } else {
            val initials = remember(name) {
                name.trim()
                    .split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercase() }
                    .ifBlank { "B" }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                BlikPalette.TurquoisePrimary.copy(alpha = 0.25f),
                                BlikPalette.TurquoiseDeep.copy(alpha = 0.12f),
                            ),
                        ),
                    )
                    .border(
                        width = 1.dp,
                        color = BlikPalette.TurquoisePrimary.copy(alpha = 0.35f),
                        shape = shape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initials,
                    color = BlikPalette.TurquoisePrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.36f).sp,
                )
            }
        }

        if (isVerified) {
            Icon(
                imageVector = Icons.Filled.Verified,
                contentDescription = "Verified",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .background(BlikPalette.TurquoisePrimary, CircleShape)
                    .padding(2.dp),
            )
        } else if (isGhost) {
            Icon(
                imageVector = Icons.Rounded.VisibilityOff,
                contentDescription = "Ghost Mode",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .background(Color(0xFF2C2C2E), CircleShape)
                    .padding(3.dp),
            )
        } else if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(BlikPalette.TurquoiseActive),
            )
        }
    }
}

fun generateQrBitmap(content: String, sizePx: Int = 512): ImageBitmap? {
    return try {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE)
            }
        }
        bmp.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

@Composable
fun QrCodeCard(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
) {
    val qr = remember(content) { generateQrBitmap(content, 512) }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(BlikRadius.lg),
        color = Color.White,
        shadowElevation = 4.dp,
    ) {
        Box(
            modifier = Modifier.padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (qr != null) {
                Image(
                    bitmap = qr,
                    contentDescription = "QR code for $content",
                    modifier = Modifier.size(size),
                )
            }
        }
    }
}

@Composable
fun BCardView(
    nickname: String,
    bId: String,
    status: String = "",
    modifier: Modifier = Modifier,
) {
    val deepLink = "https://blik.app/u/$bId"
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 24.dp,
                shape = RoundedCornerShape(BlikRadius.xl),
                ambientColor = BlikPalette.TurquoisePrimary,
                spotColor = BlikPalette.TurquoisePrimary,
            ),
        shape = RoundedCornerShape(BlikRadius.xl),
        color = Color.Transparent,
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF031B19),
                            Color(0xFF063934),
                            BlikPalette.TurquoiseDeep,
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    color = BlikPalette.TurquoiseActive.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(BlikRadius.xl),
                )
                .padding(24.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BlikLogoMark(
                            size = 34.dp,
                            containerColor = Color.White,
                            letterColor = BlikPalette.TurquoisePrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "BLIK B-CARD",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.5.sp,
                        )
                    }
                    Text(
                        text = "E2EE",
                        color = BlikPalette.TurquoiseActive,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .clip(RoundedCornerShape(BlikRadius.pill))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                Spacer(Modifier.height(22.dp))
                QrCodeCard(content = deepLink, size = 168.dp)
                Spacer(Modifier.height(20.dp))

                Text(
                    text = nickname,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = status,
                        color = Color.White.copy(alpha = 0.92f),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .clip(RoundedCornerShape(BlikRadius.pill))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = bId,
                    color = BlikPalette.TurquoiseActive,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "blik.app/u/$bId",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
