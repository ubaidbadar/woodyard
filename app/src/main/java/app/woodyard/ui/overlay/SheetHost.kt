package app.woodyard.ui.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.theme.WyMotion

internal val LocalSheetOffset = staticCompositionLocalOf<() -> Float> { { 0f } }

/** Keep the outgoing sheet mounted until the panel and scrim finish their shared transition. */
@Composable
internal fun <T : Any> SheetHost(item: T?, portal: Boolean = false, content: @Composable (T) -> Unit) {
    var retained by remember { mutableStateOf<T?>(null) }
    val shown = item ?: retained ?: return
    val offset = remember { Animatable(1f) }
    LaunchedEffect(item) {
        if (item != null) retained = item
        offset.animateTo(if (item == null) 1f else 0f, tween(WyMotion.Sheet))
        if (item == null) retained = null
    }
    val closing = item == null
    val panel: @Composable () -> Unit = {
        CompositionLocalProvider(LocalSheetOffset provides { offset.value }) {
            Box(Modifier.fillMaxSize().then(if (closing) Modifier.clearAndSetSemantics {} else Modifier)) {
                key(shown) { content(shown) }
                if (closing) {
                    // Consume repeat taps and Back while the previous panel is still visible.
                    Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) {})
                    SystemBackHandler(true) {}
                }
            }
        }
    }
    if (portal) Portal(panel) else panel()
}
