package app.woodyard.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.WyType
import kotlin.math.roundToInt

/** The room of a page: [height] from its [start] down to what floats at the bottom. Set by [Screen], [TabScreen] and [LazyPage]. */
internal class PageRoom {
    var height by mutableIntStateOf(0)
    var start: LayoutCoordinates? = null
}

internal val LocalPageRoom = staticCompositionLocalOf<PageRoom?> { null }

/**
 * "Explain, then offer the next step." It stands in the middle of the room that is left on the page.
 * [fill] = false when something else of the page comes after it.
 */
@Composable
fun EmptyState(
    icon: WyIconPath,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tones.Green,
    action: String? = null,
    onAction: () -> Unit = {},
    fill: Boolean = true,
) {
    val room = LocalPageRoom.current
    Column(
        modifier.testTag("empty-state").fillMaxWidth().then(if (fill && room != null) Modifier.restOf(room) else Modifier).padding(horizontal = 16.dp, vertical = if (fill) 6.dp else 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        IconCircle(icon, tone, 56.dp, 26.dp)
        Text(title, style = WyType.BodyStrong, textAlign = TextAlign.Center)
        Text(body, style = WyType.Muted, textAlign = TextAlign.Center)
        if (action != null) PrimaryButton(action, onAction, size = ButtonSize.Bar)
    }
}

/** At least as tall as what is left of [room] below the top of this part. It is not drawn before its place is known, so it never jumps. */
@Composable
private fun Modifier.restOf(room: PageRoom): Modifier {
    var top by remember { mutableIntStateOf(-1) }
    return onGloballyPositioned { me -> room.start?.takeIf { it.isAttached }?.let { top = it.localPositionOf(me, Offset.Zero).y.roundToInt() } }
        .graphicsLayer { alpha = if (top < 0) 0f else 1f }
        .layout { measurable, constraints ->
            val rest = if (top < 0) 0 else room.height - top
            val part = measurable.measure(constraints.copy(minHeight = maxOf(rest, constraints.minHeight).coerceAtMost(constraints.maxHeight)))
            layout(part.width, part.height) { part.place(0, 0) }
        }
}
