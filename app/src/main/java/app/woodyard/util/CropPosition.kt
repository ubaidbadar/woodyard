package app.woodyard.util

import kotlin.math.roundToInt

/** A square cut from a picture, in picture pixels. */
data class CropSquare(val left: Int, val top: Int, val side: Int)

/**
 * Where a picture sits behind a square crop window. At [zoom] 1 its short side fills the window.
 * [x] and [y] are how far the picture's middle is from the window's middle, in window pixels.
 */
data class CropPosition(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    fun scale(width: Int, height: Int, window: Float): Float = window / minOf(width, height) * zoom

    /** Pinch around a point (measured from the window's middle), then drag. Never leaves a gap. */
    fun move(
        width: Int, height: Int, window: Float,
        focusX: Float, focusY: Float, panX: Float, panY: Float, zoomBy: Float,
    ): CropPosition {
        val next = (zoom * zoomBy).coerceIn(1f, MAX_ZOOM)
        val ratio = next / zoom
        return CropPosition(next, focusX - (focusX - x) * ratio + panX, focusY - (focusY - y) * ratio + panY)
            .clamped(width, height, window)
    }

    fun clamped(width: Int, height: Int, window: Float): CropPosition {
        val scale = scale(width, height, window)
        val maxX = ((width * scale - window) / 2).coerceAtLeast(0f)
        val maxY = ((height * scale - window) / 2).coerceAtLeast(0f)
        return copy(x = x.coerceIn(-maxX, maxX), y = y.coerceIn(-maxY, maxY))
    }

    /** The part of the picture seen through the window. */
    fun square(width: Int, height: Int, window: Float): CropSquare {
        val at = clamped(width, height, window)
        val scale = at.scale(width, height, window)
        val side = (window / scale).roundToInt().coerceIn(1, minOf(width, height))
        return CropSquare(
            (width / 2f - at.x / scale - side / 2f).roundToInt().coerceIn(0, width - side),
            (height / 2f - at.y / scale - side / 2f).roundToInt().coerceIn(0, height - side),
            side,
        )
    }

    companion object { const val MAX_ZOOM = 5f }
}
