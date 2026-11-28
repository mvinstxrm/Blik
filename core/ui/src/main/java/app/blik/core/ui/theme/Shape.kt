package app.blik.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object BlikRadius {
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val pill = 999.dp
}

val BlikShapes = Shapes(
    extraSmall = RoundedCornerShape(BlikRadius.xs),
    small = RoundedCornerShape(BlikRadius.sm),
    medium = RoundedCornerShape(BlikRadius.md),
    large = RoundedCornerShape(BlikRadius.lg),
    extraLarge = RoundedCornerShape(BlikRadius.xl),
)
