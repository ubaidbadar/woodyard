package app.woodyard.ui.overlay

import app.woodyard.ui.components.CardShape
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.components.PickText
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.woodyard.app.tr
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.boxShadow
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.ts
import kotlin.math.roundToInt

/** One line of a [DropDown]. [on] is for a choice: true shows the check mark. With [stays] the menu is still open after a tap, to choose more. */
class MenuItem(val title: String, val icon: WyIconPath? = null, val on: Boolean? = null, val stays: Boolean = false, /** Where the check marks are, for a line that adds one. */ val end: WyIconPath? = null, val onClick: () -> Unit)

/** Lines that belong together, under a small grey [title] when they need one. */
class MenuGroup(val title: String?, val items: List<MenuItem>)

/**
 * A small menu under what opens it: the three dots, and a choice of a few words. It is as wide as its words. A list with
 * pictures or a search is a [Sheet].
 *
 * [name] is what a screen reader says. It lines up with the end of the [trigger], or with its [start].
 */
@Composable
fun DropDown(name: String, groups: () -> List<MenuGroup>, start: Boolean = false, modifier: Modifier = Modifier, trigger: @Composable (open: () -> Unit) -> Unit) {
    val tools = useShow()
    var anchor by remember { mutableStateOf(Rect.Zero) }
    val closing = tr("Close")
    val right = start == (LocalLayoutDirection.current == LayoutDirection.Rtl)
    Box(modifier.onGloballyPositioned { anchor = it.boundsInRoot() }) { trigger(tools.show) }
    if (tools.state) Portal {
        SystemBackHandler(true, tools.hide)
        val shown = remember { Animatable(0f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(WyMotion.FadeOut)) }
        Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            Spacer(Modifier.fillMaxSize().clickable(null, null, onClick = tools.hide).semantics { contentDescription = closing })
            Menu(name, groups(), tools.hide, Modifier.under({ anchor }, right).graphicsLayer {
                alpha = shown.value
                scaleX = 0.94f + 0.06f * shown.value
                scaleY = scaleX
                transformOrigin = TransformOrigin(if (right) 1f else 0f, 0f)
                // Without this the shadow is cut off until the menu is fully there.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            })
        }
    }
}

/** The chosen one of a few words, such as Cash or Bank; a tap opens the others in a [DropDown]. */
@Composable
fun <T> PickMenu(name: String, options: List<Pair<T, String>>, chosen: T, onPick: (T) -> Unit, modifier: Modifier = Modifier, start: Boolean = false) =
    DropDown(name, { listOf(choices(null, options, chosen, onPick)) }, start) { open ->
        PickText(options.firstOrNull { it.first == chosen }?.second ?: name, name, open, modifier)
    }

/** The lines of a choice, with a check mark at the chosen one. */
fun <T> choices(title: String?, options: List<Pair<T, String>>, chosen: T, onPick: (T) -> Unit) =
    MenuGroup(title, options.map { (value, label) -> MenuItem(label, on = value == chosen) { onPick(value) } })

/** Under [anchor], or above it when there is more room there, and never nearer to the side of the screen than the cards are. */
private fun Modifier.under(anchor: () -> Rect, right: Boolean) = layout { measurable, room ->
    val side = 16.dp.roundToPx()
    val gap = 8.dp.roundToPx()
    val at = anchor()
    val below = room.maxHeight - at.bottom.roundToInt() - gap
    val above = at.top.roundToInt() - gap
    val menu = measurable.measure(Constraints(maxWidth = room.maxWidth - side * 2, maxHeight = maxOf(below, above, 0)))
    layout(room.maxWidth, room.maxHeight) {
        val left = if (right) at.right.roundToInt() - menu.width else at.left.roundToInt()
        val y = if (menu.height <= below || below >= above) at.bottom.roundToInt() + gap else above - menu.height
        menu.place(left.coerceIn(side, room.maxWidth - side - menu.width), y)
    }
}

@Composable
private fun Menu(name: String, groups: List<MenuGroup>, close: () -> Unit, modifier: Modifier) {
    val shape = CardShape
    val spoken = tr(name)
    Column(
        modifier
            .semantics { paneTitle = spoken }
            .boxShadow(shape, 12.dp, 32.dp, Wy.PanelShadow)
            .clip(shape)
            .background(Wy.Raised)
            .border(1.dp, Wy.Line, shape)
            // A tap between two lines must not reach what is under it.
            .pointerInput(Unit) {}
            .verticalScroll(rememberScrollState())
            .widthIn(min = 150.dp)
            .width(IntrinsicSize.Max)
            .padding(6.dp),
    ) {
        groups.forEach { group ->
            // The same room above these words as under the last line.
            if (group.title != null) Text(group.title, Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp), style = WyType.Muted, maxLines = 1)
            group.items.forEach { item ->
                MenuLine(item) {
                    if (!item.stays) close()
                    item.onClick()
                }
            }
        }
    }
}

@Composable
private fun MenuLine(item: MenuItem, onClick: () -> Unit) {
    val on = item.on == true
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(Pill).press(onClick = onClick)
            .semantics { role = Role.Button; if (item.on != null) selected = on }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) WyIcon(item.icon, 18.dp, Wy.Label)
        Text(item.title, Modifier.weight(1f), style = ts(15, if (on) 700 else 600, if (on) Wy.Text else Wy.Label), maxLines = 1)
        if (on) WyIcon(WyIcons.Check, 18.dp, Wy.Primary700) else if (item.end != null) WyIcon(item.end, 18.dp, Wy.Label) else if (item.on != null) Spacer(Modifier.size(18.dp))
    }
}
