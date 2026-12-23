package app.woodyard.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/** One visit to a route. [key] is new on every push, so opening the same form twice starts it empty. */
data class Visit(val route: Route, val key: Long, val depth: Int = 0)

/** A tiny stack router, like a React Router history: push, back, replace, reset. */
@Stable
class Router(start: Route) {
    private var nextKey = 0L
    private fun visit(route: Route, depth: Int = 0) = Visit(route, nextKey++, depth)
    private val stack = mutableStateListOf(visit(start))
    val current: Route get() = stack.last().route
    val root by derivedStateOf(structuralEqualityPolicy()) { stack.first().route }
    val canGoBack: Boolean get() = stack.size > 1

    /** The full screen to draw (the top visit that is not a sheet), with its key. */
    val screenVisit by derivedStateOf(structuralEqualityPolicy()) { stack.last { it.route !is SheetRoute } }
    val screen: Route get() = screenVisit.route

    /** A sheet open on top of [screen], if any. */
    val sheet: Route? get() = stack.last().route.takeIf { it is SheetRoute }

    fun push(route: Route) { stack.add(visit(route, stack.size)) }
    fun back() { if (canGoBack) stack.removeAt(stack.lastIndex) }
    fun replace(route: Route) { stack[stack.lastIndex] = visit(route, stack.lastIndex) }
    fun reset(route: Route) { stack.clear(); stack.add(visit(route)) }

    /** Between two pages that link to each other (Log in and Create account): back when that is where they came from. */
    fun swap(route: Route) { if (stack.size > 1 && stack[stack.lastIndex - 1].route == route) back() else push(route) }

    /** Go back to the nearest [route] in the stack, or reset to it. */
    fun backTo(route: Route) {
        val i = stack.indexOfLast { it.route == route }
        if (i >= 0) while (stack.size > i + 1) stack.removeAt(stack.lastIndex) else reset(route)
    }
}

val LocalRouter = staticCompositionLocalOf<Router> { error("No Router") }

@Composable
fun rememberRouter(start: Route) = remember { Router(start) }
