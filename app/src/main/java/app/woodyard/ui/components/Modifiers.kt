package app.woodyard.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.offset
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.padding
import kotlinx.coroutines.launch
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.animation.core.Animatable
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.woodyard.ui.theme.Wy

val Pill = RoundedCornerShape(999.dp)
fun rounded(r: Int) = RoundedCornerShape(r.dp)
/** The corners of every white card. */
val CardShape = RoundedCornerShape(WySize.CardRadius)

/**
 * CSS `0 1px 2px rgba(16,24,40,.06), 0 1px 3px rgba(16,24,40,.08)`: the soft card shadow. A shadow does not show on a dark
 * page, so there the same things have a thin edge.
 */
fun Modifier.softShadow(shape: Shape) = if (Wy.dark) border(1.dp, Wy.Edge, shape) else cardShadow(shape)

private fun Modifier.cardShadow(shape: Shape) = this
    .dropShadow(shape, Shadow(radius = 2.dp, color = Wy.ShadowNear, offset = DpOffset(0.dp, 1.dp)))
    .dropShadow(shape, Shadow(radius = 3.dp, color = Wy.ShadowFar, offset = DpOffset(0.dp, 1.dp)))

/** Any CSS-like box shadow: `shadow(12, 28, color)` = `0 12px 28px color`. */
fun Modifier.boxShadow(shape: Shape, y: Dp, blur: Dp, color: Color) =
    dropShadow(shape, Shadow(radius = blur, color = color, offset = DpOffset(0.dp, y)))

/** The design's `.card`: white, radius 20, soft shadow. */
fun Modifier.card(shape: Shape = CardShape, color: Color = Wy.Card) =
    softShadow(shape).clip(shape).background(color, shape)

/** The box of something to pick: white with a thin edge, and the dark green of the bottom bar once it is chosen. */
fun Modifier.pick(on: Boolean, shape: Shape, edge: Color = Wy.Border) =
    if (on) background(Wy.Banner, shape) else background(Wy.Card, shape).border(1.dp, edge, shape)

/**
 * One piece of a [card] that is drawn in pieces, such as a row of a long list. Past a cut the card goes on outside this
 * piece, where nothing is drawn, so its sides run on from piece to piece and only its two ends are round.
 */
fun Modifier.cardPart(first: Boolean, last: Boolean): Modifier {
    val above = if (first) 0.dp else WySize.CardRadius * 2
    val below = if (last) 0.dp else WySize.CardRadius * 2
    return drawWithContent {
        val shadow = 8.dp.toPx()
        clipRect(-shadow, if (first) -shadow else 0f, size.width + shadow, if (last) size.height + shadow else size.height) {
            this@drawWithContent.drawContent()
        }
    }.layout { measurable, constraints ->
        val outside = above.roundToPx() + below.roundToPx()
        val whole = measurable.measure(constraints.offset(vertical = outside))
        layout(whole.width, whole.height - outside) { whole.place(0, -above.roundToPx()) }
    }.card().padding(top = above, bottom = below)
}

/** See-through white on the green banner, with a thin edge. */
fun Modifier.glass(shape: Shape) =
    clip(shape).background(Color.White.copy(alpha = .2f)).border(1.dp, Color.White.copy(alpha = .35f), shape)

/**
 * A thin line under this part, like a CSS `border-bottom`: drawn, so a row needs no extra box for it.
 * It takes one dp of height, as the line in the design does.
 */
fun Modifier.lineBelow(color: Color = Wy.LineSoft, shown: Boolean = true) = if (!shown) this else drawBehind {
    val line = 1.dp.roundToPx().toFloat()
    drawRect(color, Offset(0f, size.height - line), Size(size.width, line))
}.padding(bottom = 1.dp)

/** The same line above this part (a total under its figures), with [gap] between them. */
fun Modifier.lineAbove(color: Color = Wy.LineSoft, gap: Dp = 8.dp) = drawBehind {
    drawRect(color, size = Size(size.width, 1.dp.roundToPx().toFloat()))
}.padding(top = 1.dp + gap)

/** Upright lines in the middle of the [gap]s between [count] equal columns. */
fun Modifier.linesBetween(count: Int, gap: Dp, color: Color = Wy.LineSoft) = drawBehind {
    val space = gap.toPx()
    val column = (size.width - space * (count - 1)) / count
    val line = 1.dp.roundToPx().toFloat()
    for (i in 1 until count) drawRect(color, Offset(i * (column + space) - (space + line) / 2, 0f), Size(line, size.height))
}

/**
 * Something that floats: the bottom bar. On a dark page it is lighter than what is under it.
 */
fun Modifier.raised(shape: Shape) =
    softShadow(shape).clip(shape).background(Wy.Raised)

/**
 * Tap target with the design's press feedback: `a:active { transform: scale(.97) }`.
 * Like a CSS rule, the feedback is drawn over what is already there: it adds no component and redraws nothing else.
 */
fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit) =
    clickable(interactionSource = null, indication = PressFeedback, enabled = enabled, onClick = onClick)

private data object PressFeedback : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource)
}

private class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val zoom = Animatable(1f)

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { touch ->
                val target = when (touch) {
                    is PressInteraction.Press -> 0.97f
                    is PressInteraction.Release, is PressInteraction.Cancel -> 1f
                    else -> return@collect
                }
                launch { zoom.animateTo(target, tween(WyMotion.Press)) }
            }
        }
    }

    override fun ContentDrawScope.draw() = scale(zoom.value) { this@draw.drawContent() }
}

/** The keyboard's Next and Previous go round in here (a form, a sheet) and never to what is outside. A tap may still leave. */
internal fun Modifier.keepsFocus() = focusProperties {
    onExit = {
        if (requestedFocusDirection == FocusDirection.Next || requestedFocusDirection == FocusDirection.Previous) cancelFocusChange()
    }
}.focusGroup()
