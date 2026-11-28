package app.blik.feature.chats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.blik.core.data.BlikUserPreferences
import app.blik.core.ui.R
import app.blik.core.ui.theme.BlikPalette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class RichSpanType {
    TEXT,
    BOLD,
    ITALIC,
    CODE,
    SPOILER,
}

data class RichSegment(
    val text: String,
    val type: RichSpanType,
)

fun parseRichSegments(input: String): List<RichSegment> {
    if (input.isEmpty()) return emptyList()
    val result = mutableListOf<RichSegment>()
    var i = 0
    val buffer = StringBuilder()

    fun flushBuffer() {
        if (buffer.isNotEmpty()) {
            result.add(RichSegment(buffer.toString(), RichSpanType.TEXT))
            buffer.clear()
        }
    }

    while (i < input.length) {
        when {
            input.startsWith("||", i) -> {
                val end = input.indexOf("||", i + 2)
                if (end > i + 2) {
                    flushBuffer()
                    result.add(RichSegment(input.substring(i + 2, end), RichSpanType.SPOILER))
                    i = end + 2
                    continue
                }
            }
            input[i] == '`' -> {
                val end = input.indexOf('`', i + 1)
                if (end > i + 1) {
                    flushBuffer()
                    result.add(RichSegment(input.substring(i + 1, end), RichSpanType.CODE))
                    i = end + 1
                    continue
                }
            }
            input[i] == '*' -> {
                val end = input.indexOf('*', i + 1)
                if (end > i + 1 && !input.substring(i + 1, end).contains('\n')) {
                    flushBuffer()
                    result.add(RichSegment(input.substring(i + 1, end), RichSpanType.BOLD))
                    i = end + 1
                    continue
                }
            }
            input[i] == '_' -> {
                val end = input.indexOf('_', i + 1)
                if (end > i + 1 && !input.substring(i + 1, end).contains('\n')) {
                    flushBuffer()
                    result.add(RichSegment(input.substring(i + 1, end), RichSpanType.ITALIC))
                    i = end + 1
                    continue
                }
            }
        }
        buffer.append(input[i])
        i++
    }
    flushBuffer()
    return result
}

@Composable
fun RichMessageText(
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier,
    onDoubleTap: () -> Unit = {},
    onLongPress: () -> Unit = {},
) {
    val context = LocalContext.current
    val segments = remember(text) { parseRichSegments(text) }
    val revealedSpoilers = remember(text) { mutableStateListOf<Int>() }
    val hasInteractiveTokens = remember(segments) {
        segments.any { it.type == RichSpanType.SPOILER || it.type == RichSpanType.CODE }
    }

    val annotated = remember(segments, textColor, revealedSpoilers.toList()) {
        buildAnnotatedString {
            segments.forEachIndexed { idx, seg ->
                when (seg.type) {
                    RichSpanType.TEXT -> append(seg.text)
                    RichSpanType.BOLD -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(seg.text)
                    }
                    RichSpanType.ITALIC -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(seg.text)
                    }
                    RichSpanType.CODE -> {
                        pushStringAnnotation(tag = "CODE_COPY", annotation = seg.text)
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = textColor.copy(alpha = 0.14f),
                                fontSize = 13.5.sp,
                            ),
                        ) {
                            append(" ${seg.text} ")
                        }
                        pop()
                    }
                    RichSpanType.SPOILER -> {
                        val revealed = revealedSpoilers.contains(idx)
                        pushStringAnnotation(tag = "SPOILER_IDX", annotation = idx.toString())
                        if (revealed) {
                            withStyle(SpanStyle(background = BlikPalette.TurquoisePrimary.copy(alpha = 0.22f))) {
                                append(seg.text)
                            }
                        } else {
                            val masked = "░".repeat(seg.text.length.coerceIn(4, 14))
                            withStyle(
                                SpanStyle(
                                    color = textColor.copy(alpha = 0.72f),
                                    background = textColor.copy(alpha = 0.22f),
                                ),
                            ) {
                                append(masked)
                            }
                        }
                        pop()
                    }
                }
            }
        }
    }

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val textModifier = if (hasInteractiveTokens) {
        modifier.pointerInput(annotated) {
            detectTapGestures(
                onTap = { pos ->
                    val layout = textLayoutResult ?: return@detectTapGestures
                    val offset = layout.getOffsetForPosition(pos)
                    val spoilerAnn = annotated.getStringAnnotations("SPOILER_IDX", offset, offset).firstOrNull()
                    if (spoilerAnn != null) {
                        val idx = spoilerAnn.item.toIntOrNull()
                        if (idx != null && !revealedSpoilers.contains(idx)) {
                            revealedSpoilers.add(idx)
                            return@detectTapGestures
                        }
                    }
                    val codeAnn = annotated.getStringAnnotations("CODE_COPY", offset, offset).firstOrNull()
                    if (codeAnn != null) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Code", codeAnn.item))
                        Toast.makeText(context, context.getString(R.string.profile_copied), Toast.LENGTH_SHORT).show()
                    }
                },
                onDoubleTap = { onDoubleTap() },
                onLongPress = { onLongPress() },
            )
        }
    } else {
        modifier
    }

    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge,
        color = textColor,
        onTextLayout = { textLayoutResult = it },
        modifier = textModifier,
    )
}

private data class ConfettiParticle(
    val startXFraction: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val sizeDp: Float,
    val spinDeg: Float,
)

@Composable
fun ConfettiBurstOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier,
) {
    if (triggerKey <= 0) return

    val progress = remember(triggerKey) { Animatable(0f) }
    val particles = remember(triggerKey) {
        val rng = Random(triggerKey * 31 + 7)
        val palette = listOf(
            BlikPalette.TurquoisePrimary,
            BlikPalette.TurquoiseActive,
            Color(0xFFFFD166),
            Color(0xFFFF6B6B),
            Color(0xFF9775FA),
            Color.White,
        )
        List(44) {
            val angle = -Math.PI / 2.0 + (rng.nextFloat() - 0.5f) * 1.65
            val speed = 0.55f + rng.nextFloat() * 0.85f
            ConfettiParticle(
                startXFraction = 0.25f + rng.nextFloat() * 0.5f,
                vx = (cos(angle) * speed).toFloat(),
                vy = (sin(angle) * speed).toFloat(),
                color = palette[rng.nextInt(palette.size)],
                sizeDp = 6f + rng.nextFloat() * 6f,
                spinDeg = (rng.nextFloat() - 0.5f) * 540f,
            )
        }
    }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1500, easing = LinearOutSlowInEasing),
        )
    }

    val t = progress.value
    if (t >= 0.99f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val alpha = (1f - t).coerceIn(0f, 1f)
        val gravity = 1.6f
        particles.forEach { p ->
            val x = size.width * p.startXFraction + p.vx * size.width * 0.55f * t
            val y = size.height * 0.72f + (p.vy * t + 0.5f * gravity * t * t) * size.height * 0.75f
            val pxSize = p.sizeDp.dp.toPx()
            rotate(degrees = p.spinDeg * t, pivot = Offset(x, y)) {
                drawRect(
                    color = p.color.copy(alpha = alpha),
                    topLeft = Offset(x - pxSize / 2f, y - pxSize / 2f),
                    size = Size(pxSize, pxSize * 0.65f),
                )
            }
        }
    }
}

object ChatSoundPlayer {
    fun playSend(prefs: BlikUserPreferences) {
        if (!prefs.soundEnabled || prefs.isInSilentHoursNow()) return
        playTone(ToneGenerator.TONE_PROP_ACK, 70)
    }

    fun playReaction(prefs: BlikUserPreferences) {
        if (!prefs.soundEnabled || prefs.isInSilentHoursNow()) return
        playTone(ToneGenerator.TONE_PROP_BEEP, 55)
    }

    private fun playTone(tone: Int, durationMs: Int) {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 24)
            tg.startTone(tone, durationMs)
            // Keep release safe & non-blocking
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                { runCatching { tg.release() } },
                (durationMs + 80).toLong(),
            )
        }
    }
}
