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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.CornerRadius
import app.woodyard.ui.theme.Wy

/** An SVG path in a 24 x 24 box. Parsed once, the first time it is drawn. */
@Immutable
class WyIconPath(val data: String) {
    val path: Path by lazy { PathParser().parsePathString(data).toPath() }
    /** How far across the box the drawing starts and ends, with half of its line. */
    val drawn: ClosedFloatingPointRange<Float> by lazy { path.getBounds().let { (it.left - 1f) / 24f..(it.right + 1f) / 24f } }
}

/** Draws a line icon exactly like the design's `<svg stroke-linecap="round" stroke-linejoin="round">`. */
@Composable
fun WyIcon(icon: WyIconPath, size: Dp = 22.dp, color: Color = Wy.Label, stroke: Float = 2f, modifier: Modifier = Modifier) =
    WyIcon(icon, size, stroke, modifier) { color }

/** The same icon in a colour that is moving: [color] is asked only while drawing, so nothing is built again for it. */
@Composable
fun WyIcon(icon: WyIconPath, size: Dp, stroke: Float = 2f, modifier: Modifier = Modifier, color: () -> Color) {
    // In Urdu (right to left) back and "open" arrows point the other way, like the rest of the screen.
    val flip = icon in mirrored && LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        scale(if (flip) -1f else 1f, 1f, pivot = center) {
            scale(k, pivot = Offset.Zero) {
                drawPath(icon.path, color(), style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Arrows that mean "back" or "go in"; drawn mirrored when the screen is right to left. */
private val mirrored = setOf(WyIcons.Back, WyIcons.ChevronRight)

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

private val googleParts = listOf(
    Color(0xFFEA4335) to "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z",
    Color(0xFF4285F4) to "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z",
    Color(0xFFFBBC05) to "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z",
    Color(0xFF34A853) to "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z",
).map { (c, d) -> c to PathParser().parsePathString(d).toPath() }

/** Google's four-colour "G", required on a "Continue with Google" button. */
@Composable
fun GoogleMark(size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        scale(this.size.minDimension / 48f, pivot = Offset.Zero) { googleParts.forEach { (c, p) -> drawPath(p, c) } }
    }
}
