package app.woodyard.ui.overlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Open/close state for one overlay. Same idea as the `useShow` hook in React. */
@Stable
class ShowTools internal constructor(initial: Boolean) {
    var state by mutableStateOf(initial)
        private set
    val show: () -> Unit = { state = true }
    val hide: () -> Unit = { state = false }
    val toggle: () -> Unit = { state = !state }
}

@Composable
fun useShow(initial: Boolean = false): ShowTools {
    return remember { ShowTools(initial) }
}

/**
 * Compose version of `withOverlay`: owns its open state, renders the trigger,
 * and mounts the panel only while it is open.
 *
 * ```
 * Overlay(trigger = { PickerButton(onClick = it.show) }) { tools -> WarehouseSheet(onClose = tools.hide) }
 * ```
 */
@Composable
fun Overlay(
    trigger: @Composable (ShowTools) -> Unit,
    panel: @Composable (ShowTools) -> Unit,
) {
    val tools = useShow()
    trigger(tools)
    SheetHost(tools.takeIf { it.state }, portal = true) { panel(it) }
}
