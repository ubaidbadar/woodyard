package app.woodyard.ui.overlay

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** Like a React portal: content placed in [Portal] renders above the whole screen, at the [PortalHost]. */
class PortalState {
    internal val slots = mutableStateListOf<Slot>()

    internal class Slot { val content = mutableStateOf<@Composable () -> Unit>({}) }
}

val LocalPortal = staticCompositionLocalOf<PortalState?> { null }

@Composable
fun PortalHost(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val portal = remember { PortalState() }
    CompositionLocalProvider(LocalPortal provides portal) {
        Box(modifier.fillMaxSize()) {
            content()
            portal.slots.forEach { slot -> key(slot) { slot.content.value() } }
        }
    }
}

@Composable
fun Portal(content: @Composable () -> Unit) {
    val portal = LocalPortal.current ?: return content()
    val slot = remember { PortalState.Slot() }
    SideEffect { slot.content.value = content }
    DisposableEffect(portal) {
        portal.slots.add(slot)
        onDispose { portal.slots.remove(slot) }
    }
}
