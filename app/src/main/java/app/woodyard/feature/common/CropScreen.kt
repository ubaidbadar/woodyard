package app.woodyard.feature.common

import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.woodyard.platform.CropRequest
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.overlay.Portal
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.util.CropPosition

/** Full screen: drag and pinch the picture inside a square. The circle shows how it will look. */
@Composable
internal fun CropScreen(request: CropRequest) = Portal {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    SystemBackHandler(true, request.cancel)

    val image = request.image
    var position by remember(image) { mutableStateOf(CropPosition()) }
    var window by remember { mutableFloatStateOf(0f) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Wy.Page)
            // Taps must not reach the form underneath.
            .pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(WySize.SectionGap),
    ) {
        Text("Crop photo", style = WyType.TopBar)
        Text("Drag to move, pinch to zoom.", style = WyType.Muted)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .size(minOf(maxWidth, maxHeight))
                    .testTag("crop-window")
                    .clipToBounds()
                    .onSizeChanged { window = it.width.toFloat() }
                    .pointerInput(image) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val side = size.width.toFloat()
                            position = position.move(
                                image.width, image.height, side,
                                centroid.x - side / 2, centroid.y - side / 2, pan.x, pan.y, zoom,
                            )
                        }
                    },
            ) {
                val at = position.clamped(image.width, image.height, size.width)
                val scale = at.scale(image.width, image.height, size.width)
                withTransform({
                    translate(
                        size.width / 2 + at.x - image.width * scale / 2,
                        size.height / 2 + at.y - image.height * scale / 2,
                    )
                    scale(scale, scale, Offset.Zero)
                }) { drawImage(image) }
                val frame = Rect(Offset.Zero, size)
                drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(frame); addOval(frame) }, Wy.Scrim)
                drawCircle(Color.White, size.width / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            OutlineButton("Cancel", request.cancel, Modifier.weight(1f))
            PrimaryButton(
                "Use photo",
                { if (window > 0f) request.confirm(position.square(image.width, image.height, window)) },
                Modifier.weight(1f),
            )
        }
    }
}
