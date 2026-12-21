package app.woodyard.ui.overlay

import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.CompositionLocalProvider
import app.woodyard.ui.form.LocalImeDone
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.components.boxShadow
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

private val SheetShape = RoundedCornerShape(topStart = WySize.SheetRadius, topEnd = WySize.SheetRadius)

/**
 * Bottom sheet from the Dropdowns board: grey scrim, white top-rounded panel, grab handle,
 * bold title and an X. Closes on X, on the scrim, on swipe down and on system back.
 */
@Composable
fun Sheet(
    title: String,
    onClose: () -> Unit,
    background: Color = Wy.Card,
    titleSize: Int = 18,
    closeButton: Boolean = true,
    gap: androidx.compose.ui.unit.Dp = 8.dp,
    maxHeight: androidx.compose.ui.unit.Dp = 560.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    var drag by remember { mutableFloatStateOf(0f) }
    val enter = remember { Animatable(1f) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val close = {
        focus.clearFocus(force = true)
        keyboard?.hide()
        onClose()
    }
    // A sheet is rendered in the root portal, outside the form that opened it.
    // Release the underlying input before the user starts editing fields in the sheet.
    LaunchedEffect(Unit) {
        focus.clearFocus(force = true)
        keyboard?.hide()
        enter.animateTo(0f, tween(WyMotion.Sheet))
    }
    SystemBackHandler(true, close)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .drawBehind { drawRect(Wy.Scrim, alpha = 1f - enter.value) }
                .clickable(remember { MutableInteractionSource() }, null, onClick = close),
        )
        // The panel sits above the keyboard, and its form scrolls when the keyboard leaves little room.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .statusBarsPadding()
                .padding(top = 24.dp)
                .fillMaxWidth()
                .graphicsLayer { translationY = drag + enter.value * size.height }
                .boxShadow(SheetShape, (-8).dp, 28.dp, Wy.PanelShadow)
                .clip(SheetShape)
                .background(background)
                .focusProperties {
                    onExit = {
                        if (requestedFocusDirection == FocusDirection.Next || requestedFocusDirection == FocusDirection.Previous) {
                            cancelFocusChange()
                        }
                    }
                }
                .focusGroup()
                .clickable(remember { MutableInteractionSource() }, null) {}
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(44.dp, 5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Wy.Border)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragCancel = { drag = 0f },
                            onDragEnd = { if (drag > 48.dp.toPx()) close() else drag = 0f },
                        ) { _, dy -> drag = (drag + dy).coerceAtLeast(0f) }
                    },
            )
            Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = ts(titleSize, 700))
                if (closeButton) IconButton(WyIcons.Close, "Close", close, color = Wy.Label)
            }
            Column(
                Modifier.weight(1f, fill = false).heightIn(max = maxHeight).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(gap),
                content = {
                    // Do not submit a screen's form from the keyboard in an overlay.
                    CompositionLocalProvider(LocalImeDone provides null) { content() }
                },
            )
            Spacer(Modifier)
        }
    }
}
