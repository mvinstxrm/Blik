package app.blik.core.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Immutable
data class BlikExtendedColors(
    val isDark: Boolean,
    val outgoingBubble: Color,
    val incomingBubble: Color,
    val onOutgoingBubble: Color,
    val onIncomingBubble: Color,
    val outgoingMeta: Color,
    val incomingMeta: Color,
    val outgoingReplyBg: Color,
    val incomingReplyBg: Color,
    val divider: Color,
    val muted: Color,
    val elevatedSurface: Color,
    val turquoiseActive: Color,
    val danger: Color,
    val success: Color,
)

val LocalBlikColors = staticCompositionLocalOf {
    BlikExtendedColors(
        isDark = true,
        outgoingBubble = BlikPalette.OutgoingBubbleDark,
        incomingBubble = BlikPalette.IncomingBubbleDark,
        onOutgoingBubble = Color.White,
        onIncomingBubble = Color.White,
        outgoingMeta = Color.White.copy(alpha = 0.76f),
        incomingMeta = Color(0xFF9EA5AE),
        outgoingReplyBg = Color.White.copy(alpha = 0.16f),
        incomingReplyBg = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
        divider = BlikPalette.DarkDivider,
        muted = BlikPalette.MutedGray,
        elevatedSurface = BlikPalette.DarkSurfaceElevated,
        turquoiseActive = BlikPalette.TurquoiseActive,
        danger = BlikPalette.DangerRed,
        success = BlikPalette.SuccessGreen,
    )
}

enum class BlikThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Composable
fun BlikTheme(
    themeMode: BlikThemeMode = BlikThemeMode.SYSTEM,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        BlikThemeMode.SYSTEM -> systemDark
        BlikThemeMode.LIGHT -> false
        BlikThemeMode.DARK -> true
    }

    val animSpec = tween<Color>(durationMillis = 280)

    val background by animateColorAsState(
        targetValue = if (darkTheme) BlikPalette.DarkBackground else BlikPalette.LightBackground,
        animationSpec = animSpec,
        label = "bg",
    )
    val surface by animateColorAsState(
        targetValue = if (darkTheme) BlikPalette.DarkSurface else BlikPalette.LightSurface,
        animationSpec = animSpec,
        label = "surface",
    )
    val surfaceVariant by animateColorAsState(
        targetValue = if (darkTheme) BlikPalette.DarkSurfaceElevated else BlikPalette.LightSurfaceElevated,
        animationSpec = animSpec,
        label = "surfaceVariant",
    )
    val onBackground by animateColorAsState(
        targetValue = if (darkTheme) Color.White else Color(0xFF0A0A0A),
        animationSpec = animSpec,
        label = "onBg",
    )
    val outline by animateColorAsState(
        targetValue = if (darkTheme) BlikPalette.DarkDivider else BlikPalette.LightDivider,
        animationSpec = animSpec,
        label = "outline",
    )
    val outgoingBubble by animateColorAsState(
        targetValue = if (darkTheme) BlikPalette.OutgoingBubbleDark else BlikPalette.OutgoingBubbleLight,
        animationSpec = animSpec,
        label = "outgoing",
    )
    val incomingBubble by animateColorAsState(
        targetValue = if (darkTheme) BlikPalette.IncomingBubbleDark else BlikPalette.IncomingBubbleLight,
        animationSpec = animSpec,
        label = "incoming",
    )

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = BlikPalette.TurquoisePrimary,
            onPrimary = Color.Black,
            primaryContainer = BlikPalette.OutgoingBubbleDark,
            onPrimaryContainer = Color.White,
            secondary = BlikPalette.TurquoiseActive,
            onSecondary = Color.Black,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = BlikPalette.MutedGray,
            surfaceContainerLowest = BlikPalette.DarkBackground,
            surfaceContainerLow = BlikPalette.DarkSurface,
            surfaceContainer = BlikPalette.DarkSurfaceElevated,
            surfaceContainerHigh = Color(0xFF1C1D21),
            surfaceContainerHighest = Color(0xFF24262B),
            inverseSurface = Color(0xFFF2F4F5),
            inverseOnSurface = Color(0xFF0A0A0A),
            outline = outline,
            outlineVariant = BlikPalette.DarkDivider,
            error = BlikPalette.DangerRed,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = BlikPalette.TurquoisePrimary,
            onPrimary = Color.Black,
            primaryContainer = BlikPalette.OutgoingBubbleLight,
            onPrimaryContainer = Color.White,
            secondary = BlikPalette.TurquoiseActive,
            onSecondary = Color.Black,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = Color(0xFF636E75),
            surfaceContainerLowest = BlikPalette.LightBackground,
            surfaceContainerLow = BlikPalette.LightSurface,
            surfaceContainer = BlikPalette.LightSurfaceElevated,
            surfaceContainerHigh = Color(0xFFE7E8EC),
            surfaceContainerHighest = Color(0xFFDFDFE5),
            inverseSurface = Color(0xFF141416),
            inverseOnSurface = Color.White,
            outline = outline,
            outlineVariant = BlikPalette.LightDivider,
            error = BlikPalette.DangerRed,
            onError = Color.White,
        )
    }

    val onOutgoing = Color.White
    val onIncoming = if (darkTheme) Color.White else Color(0xFF11181C)
    val outgoingMeta = Color.White.copy(alpha = 0.78f)
    val incomingMeta = if (darkTheme) Color(0xFFAAB2BC) else Color(0xFF636E75)

    val extendedColors = BlikExtendedColors(
        isDark = darkTheme,
        outgoingBubble = outgoingBubble,
        incomingBubble = incomingBubble,
        onOutgoingBubble = onOutgoing,
        onIncomingBubble = onIncoming,
        outgoingMeta = outgoingMeta,
        incomingMeta = incomingMeta,
        outgoingReplyBg = Color.White.copy(alpha = 0.16f),
        incomingReplyBg = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
        divider = outline,
        muted = BlikPalette.MutedGray,
        elevatedSurface = surfaceVariant,
        turquoiseActive = BlikPalette.TurquoiseActive,
        danger = BlikPalette.DangerRed,
        success = BlikPalette.SuccessGreen,
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = blikTypography(fontScale),
        shapes = BlikShapes,
    ) {
        CompositionLocalProvider(
            LocalBlikColors provides extendedColors,
            LocalContentColor provides colorScheme.onBackground,
        ) {
            content()
        }
    }
}
