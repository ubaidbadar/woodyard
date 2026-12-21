package app.woodyard

import app.woodyard.util.CropPosition
import app.woodyard.util.CropSquare
import org.junit.Assert.assertEquals
import org.junit.Test

class CropPositionTest {
    @Test fun startsWithTheMiddleSquare() {
        assertEquals(CropSquare(192, 0, 384), CropPosition().square(768, 384, 1000f))
        assertEquals(CropSquare(0, 192, 384), CropPosition().square(384, 768, 1000f))
    }

    @Test fun draggingStopsAtTheEdges() {
        val left = CropPosition().move(768, 384, 1000f, 0f, 0f, 99_999f, 99_999f, 1f)
        assertEquals(CropSquare(0, 0, 384), left.square(768, 384, 1000f))
        val right = CropPosition().move(768, 384, 1000f, 0f, 0f, -99_999f, 0f, 1f)
        assertEquals(CropSquare(384, 0, 384), right.square(768, 384, 1000f))
    }

    @Test fun zoomIsLimitedAndKeepsTheSquareInside() {
        val close = CropPosition().move(1000, 1000, 500f, 0f, 0f, 0f, 0f, 100f)
        assertEquals(CropSquare(400, 400, 200), close.square(1000, 1000, 500f))
        val out = close.move(1000, 1000, 500f, 0f, 0f, 0f, 0f, 0.001f)
        assertEquals(CropSquare(0, 0, 1000), out.square(1000, 1000, 500f))
    }

    @Test fun zoomingKeepsThePointUnderTheFingers() {
        // Pinch at the window's top-left corner: that corner of the picture stays put.
        val zoomed = CropPosition().move(1000, 1000, 500f, -250f, -250f, 0f, 0f, 2f)
        assertEquals(CropSquare(0, 0, 500), zoomed.square(1000, 1000, 500f))
    }
}
