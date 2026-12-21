package app.woodyard.ui.components

import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.woodyard.ui.theme.Wy

val Pill = RoundedCornerShape(999.dp)
fun rounded(r: Int) = RoundedCornerShape(r.dp)

/** CSS `0 1px 2px rgba(16,24,40,.06), 0 1px 3px rgba(16,24,40,.08)`: the soft card shadow. */
fun Modifier.softShadow(shape: Shape) = this
    .dropShadow(shape, Shadow(radius = 2.dp, color = Wy.ShadowNear, offset = DpOffset(0.dp, 1.dp)))
    .dropShadow(shape, Shadow(radius = 3.dp, color = Wy.ShadowFar, offset = DpOffset(0.dp, 1.dp)))

/** Any CSS-like box shadow: `shadow(12, 28, color)` = `0 12px 28px color`. */
fun Modifier.boxShadow(shape: Shape, y: Dp, blur: Dp, color: Color) =
    dropShadow(shape, Shadow(radius = blur, color = color, offset = DpOffset(0.dp, y)))

/** The design's `.card`: white, radius 20, soft shadow. */
fun Modifier.card(shape: Shape = RoundedCornerShape(WySize.CardRadius), color: Color = Wy.Card) =
    softShadow(shape).clip(shape).background(color, shape)

/**
 * Tap target with the design's press feedback: `a:active { transform: scale(.97); filter: brightness(.94) }`.
 * Keeps its own interaction state so callers only pass what happens on tap.
 */
fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit) = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 0.97f else 1f, tween(WyMotion.Press), label = "press")
    this
        .graphicsLayer { scaleX = k; scaleY = k }
        .clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

