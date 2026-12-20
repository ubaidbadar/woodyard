package app.woodyard.ui.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.components.boxShadow
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import kotlin.math.roundToInt

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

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
    LaunchedEffect(Unit) { enter.animateTo(0f, tween(220)) }
    SystemBackHandler(true, onClose)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .background(Color(0x73101828))
                .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
        )
        // The panel sits above the keyboard, and its form scrolls when the keyboard leaves little room.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .statusBarsPadding()
                .padding(top = 24.dp)
                .fillMaxWidth()
                .offset { IntOffset(0, (drag + enter.value * 600f).roundToInt()) }
                .boxShadow(SheetShape, (-8).dp, 28.dp, Color(0x2E101828))
                .clip(SheetShape)
                .background(background)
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
                            onDragEnd = { if (drag > 120f) onClose() else drag = 0f },
                        ) { _, dy -> drag = (drag + dy).coerceAtLeast(0f) }
                    },
            )
            Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = ts(titleSize, 700))
                if (closeButton) IconButton(WyIcons.Close, "Close", onClose, color = Wy.Label)
            }
            Column(
                Modifier.weight(1f, fill = false).heightIn(max = maxHeight).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(gap),
                content = content,
            )
            Spacer(Modifier)
        }
    }
}
