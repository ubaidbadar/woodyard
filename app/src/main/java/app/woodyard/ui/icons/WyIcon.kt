package app.woodyard.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.CornerRadius
import app.woodyard.ui.theme.Wy

/** An SVG path in a 24 x 24 box. Parsed once, the first time it is drawn. */
@Immutable
class WyIconPath(val data: String) {
    val path: Path by lazy { PathParser().parsePathString(data).toPath() }
}

/** Draws a line icon exactly like the design's `<svg stroke-linecap="round" stroke-linejoin="round">`. */
@Composable
fun WyIcon(
    icon: WyIconPath,
    size: Dp = 22.dp,
    color: Color = Wy.Label,
    stroke: Float = 2f,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale(k, pivot = Offset.Zero) {
            drawPath(icon.path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** The WoodYard tree-ring mark: green rounded square, two white rings and a dot. */
@Composable
fun WyLogo(size: Dp = 34.dp, modifier: Modifier = Modifier, tile: Color = Wy.Primary, rings: Color = Color.White) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 64f
        withTransform({ scale(k, pivot = Offset.Zero) }) {
            drawRoundRect(tile, size = Size(64f, 64f), cornerRadius = CornerRadius(18f))
            val c = Offset(32f, 32f)
            drawCircle(rings, 22.8f, c, style = Stroke(5.4f))
            drawCircle(rings, 12.6f, c, style = Stroke(5.4f))
            drawCircle(rings, 4.2f, c)
        }
    }
}
