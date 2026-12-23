package app.woodyard.ui.components

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.navigation.LocalRouter
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

/** Draws a 1 px line on top, like CSS `border-top`. */
fun Modifier.topBorder(color: Color = Wy.BarBorder) = drawBehind {
    drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
}

/**
 * Top bar of a sub screen: back arrow, 20 px bold title, optional actions. No white, no shadow.
 * A detail page passes its photo as [leading], with the name as [title] and the place under it.
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    onSubtitleClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val router = LocalRouter.current
    Row(
        // Grows for a second subtitle line or large text.
        modifier.fillMaxWidth().heightIn(min = WySize.Header).padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(WyIcons.Back, "Back", onBack ?: router::back, color = Wy.Text)
        if (leading != null) Box(Modifier.padding(end = 6.dp)) { leading() }
        Column(Modifier.weight(1f)) {
            Text(title, style = WyType.TopBar, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(
                subtitle,
                if (onSubtitleClick != null) Modifier.press(onClick = onSubtitleClick) else Modifier,
                style = WyType.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
    }
}

/** White bar fixed at the bottom with the one main action (`Saved with date and time · Save`). */
@Composable
fun SaveBar(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 20.dp),
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Wy.Card)
            .topBorder()
            .navigationBarsPadding()
            .padding(padding),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Same white bottom bar, but stacking full-width buttons (sign-in screens). */
@Composable
fun ActionBar(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Wy.Card)
            .topBorder()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(WySize.FieldGap),
        content = content,
    )
}

/**
 * Sub screen frame: grey page, [top] bar, scrolling body with 16 px sides, and a [bottom] bar.
 * Each screen passes only its own parts.
 */
@Composable
fun Screen(
    modifier: Modifier = Modifier,
    top: @Composable () -> Unit = {},
    bottom: @Composable () -> Unit = {},
    contentPadding: PaddingValues = WySize.PagePadding,
    spacing: Dp = 14.dp,
    scroll: Boolean = true,
    step: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Wy.Page).statusBarsPadding().imePadding()) {
        top()
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (step == null) Modifier else stepMotion(step))
                .then(if (scroll) androidx.compose.runtime.key(step) { Modifier.verticalScroll(rememberScrollState()) } else Modifier)
                .padding(contentPadding)
                // Lists that scroll themselves (scroll = false) add this in RecordList.
                .padding(bottom = if (scroll) LocalBottomBarSpace.current else 0.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
        bottom()
    }
}

/** Only the incoming step is mounted, so hidden fields cannot take focus or run effects. */
@Composable
internal fun stepMotion(step: Int): Modifier {
    val last = remember { intArrayOf(step) }
    val direction = remember(step) { step.compareTo(last[0]) }
    val progress = remember(step) { Animatable(if (direction == 0) 1f else 0f) }
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    LaunchedEffect(step) {
        last[0] = step
        progress.animateTo(1f, tween(WyMotion.Step))
    }
    return Modifier.graphicsLayer {
        alpha = progress.value
        translationX = sign * direction * (1f - progress.value) * size.width / 8f
    }
}

/** Step bar of a 3-step form: three bars, the title and "Step 2 of 3". */
@Composable
fun StepHeader(step: Int, total: Int, title: String, modifier: Modifier = Modifier, barHeight: Dp = 5.dp) {
    Column(modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StepBars(step, total, barHeight)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, Modifier.weight(1f), style = ts(17, 700))
            Text("Step $step of $total", style = WyType.Muted)
        }
    }
}

/** One bar per step, green up to this one. */
@Composable
fun StepBars(step: Int, total: Int, barHeight: Dp = 5.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i ->
            Box(Modifier.weight(1f).height(barHeight).clip(rounded(3)).background(if (i < step) Wy.Primary else Wy.Border))
        }
    }
}

/** Small green dot + word, e.g. "All saved". */
@Composable
fun StatusDot(text: String, color: Color, modifier: Modifier = Modifier, size: Int = 13, dot: Dp = 8.dp) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(dot).clip(androidx.compose.foundation.shape.CircleShape).background(color))
        Text(text, style = ts(size, 600, color))
    }
}

/** A labelled value row inside a card: "Rate · Rs 350 per munn". */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Wy.Text, bold: Boolean = false) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = WyType.BodyMuted)
        Text(value, style = ts(14, if (bold) 800 else 600, valueColor))
    }
}
