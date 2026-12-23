package app.woodyard.walk

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import app.woodyard.ui.overlay.LocalSheetOffset
import app.woodyard.ui.overlay.SheetHost
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.woodyard.app.ScreenTransition
import app.woodyard.navigation.Route
import app.woodyard.navigation.Visit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenMotionTest {
    // CI disables system animations for the other walkthroughs. Enable this test's clock explicitly.
    @get:Rule val t = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale {
        override val scaleFactor = 1f
    }))

    @Test fun dismissKeepsSheetMountedUntilItSlidesAway() {
        val visible = mutableStateOf(true)
        var offset: (() -> Float)? = null
        t.setContent {
            SheetHost(if (visible.value) Unit else null) {
                val read = LocalSheetOffset.current
                DisposableEffect(read) {
                    offset = read
                    onDispose { offset = null }
                }
            }
        }
        t.runOnIdle { assertEquals(0f, offset!!(), 0.001f) }
        t.mainClock.autoAdvance = false
        try {
            t.runOnIdle { visible.value = false }
            t.mainClock.advanceTimeBy(112)
            t.runOnIdle {
                val progress = offset!!()
                assertTrue(progress > 0f && progress < 1f)
            }
            t.mainClock.advanceTimeBy(400)
            t.runOnIdle { assertTrue(offset == null) }
        } finally {
            t.mainClock.autoAdvance = true
        }
    }

    @Test fun pushSlidesLeftAndBackSlidesRightWithoutVerticalMovement() {
        val home = Visit(Route.Home, 0, 0)
        val form = Visit(Route.StockIn(), 1, 1)
        val visit = mutableStateOf(home)
        t.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                ScreenTransition(visit.value, Modifier.fillMaxSize()) { current ->
                    // Deliberately use different content heights.
                    Box(Modifier.fillMaxWidth().height(if (current == home) 80.dp else 160.dp)
                        .testTag("screen-${current.key}"))
                }
            }
        }
        t.waitForIdle()
        fun position(key: Long) = t.onNodeWithTag("screen-$key").fetchSemanticsNode().positionInRoot
        val origin = position(home.key)
        t.mainClock.autoAdvance = false
        try {
            t.runOnIdle { visit.value = form }
            t.mainClock.advanceTimeBy(112)
            t.waitForIdle()
            val leaving = position(home.key)
            val entering = position(form.key)
            assertTrue(leaving.x < origin.x)
            assertTrue(entering.x > origin.x)
            assertEquals(origin.y, leaving.y, 0.5f)
            assertEquals(origin.y, entering.y, 0.5f)

            t.mainClock.advanceTimeBy(400)
            t.waitForIdle()
            assertEquals(origin.x, position(form.key).x, 0.5f)
            t.runOnIdle { visit.value = home }
            t.mainClock.advanceTimeBy(112)
            t.waitForIdle()
            assertTrue(position(form.key).x > origin.x)
            assertTrue(position(home.key).x < origin.x)
            assertEquals(origin.y, position(form.key).y, 0.5f)
            assertEquals(origin.y, position(home.key).y, 0.5f)
        } finally {
            t.mainClock.autoAdvance = true
        }
    }
}
