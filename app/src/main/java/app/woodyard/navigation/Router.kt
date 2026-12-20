package app.woodyard.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/** A tiny stack router, like a React Router history: push, back, replace, reset. */
@Stable
class Router(start: Route) {
    private val stack = mutableStateListOf(start)
    val current: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    /** The full screen to draw: the top route that is not a sheet. */
    val screen: Route get() = stack.last { it !is SheetRoute }

    /** A sheet open on top of [screen], if any. */
    val sheet: Route? get() = stack.last().takeIf { it is SheetRoute }

    fun push(route: Route) { stack.add(route) }
    fun back() { if (canGoBack) stack.removeAt(stack.lastIndex) }
    fun replace(route: Route) { stack[stack.lastIndex] = route }
    fun reset(route: Route) { stack.clear(); stack.add(route) }

    /** Go back to the nearest [route] in the stack, or reset to it. */
    fun backTo(route: Route) {
        val i = stack.lastIndexOf(route)
        if (i >= 0) while (stack.size > i + 1) stack.removeAt(stack.lastIndex) else reset(route)
    }
}

val LocalRouter = staticCompositionLocalOf<Router> { error("No Router") }

@Composable
fun rememberRouter(start: Route) = remember { Router(start) }
