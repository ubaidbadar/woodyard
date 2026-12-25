package app.woodyard.walk

import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Counts what each screen is built from, and which components run again when one digit is typed. */
@OptIn(InternalComposeTracingApi::class)
@RunWith(AndroidJUnit4::class)
class RedrawTest {
    @get:Rule val t = createComposeRule()
    private val repo = testRepository()
    private val router = Router(Route.Home)
    private lateinit var root: View
    private val ran = ConcurrentLinkedQueue<String>()

    @Before fun open() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        runBlocking { repo.login("0300 1234567", "secret123", true); repo.openBusiness(repo.businesses().first().first().id) }
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { if ("app.woodyard" in info) ran += info.substringAfterLast("app.woodyard.") }
            override fun traceEventEnd() = Unit
            override fun isTraceInProgress() = true
        })
        t.setContent {
            root = androidx.compose.ui.platform.LocalView.current
            WoodYardApp(Services(repo, repo), router = router)
        }
    }

    @After fun stop() = Composer.setTracer(null)

    /** Every layout node under [view]: Compose keeps them out of the public API, so they are found by name. */
    private fun nodes(view: View): Int {
        fun count(node: Any): Int {
            val m = node.javaClass.methods.first { it.name.startsWith("getChildren") && it.parameterCount == 0 && List::class.java.isAssignableFrom(it.returnType) }
            return 1 + (m.invoke(node) as List<*>).sumOf { count(it!!) }
        }
        val m = view.javaClass.methods.first { it.name.startsWith("getRoot") && it.parameterCount == 0 && it.returnType.simpleName == "LayoutNode" }
        return count(m.invoke(view)!!)
    }

    /** Every box with one thing in it, by what it does: a place to look when a screen gets heavy. */
    private fun lonely(view: View): List<String> {
        val out = mutableListOf<String>()
        fun call(o: Any, name: String) = o.javaClass.methods.firstOrNull { it.name.startsWith(name) && it.parameterCount == 0 }?.let { it.isAccessible = true; runCatching { it.invoke(o) }.getOrNull() }
        fun words(n: Any): String = Regex("Text = \\[([^,\\]]{0,24})").find(call(n, "getSemanticsConfiguration").toString())?.groupValues?.get(1).orEmpty()
        fun kids(n: Any) = call(n, "getChildren") as? List<*> ?: emptyList<Any>()
        fun first(n: Any): String = words(n).ifEmpty { kids(n).firstNotNullOfOrNull { c -> first(c!!).ifEmpty { null } }.orEmpty() }
        fun mods(n: Any) = (call(n, "getModifierInfo") as? List<*>).orEmpty().joinToString(" ") { m -> call(m!!, "getModifier")!!.javaClass.simpleName.removeSuffix("Element").removeSuffix("Modifier") }
        fun walk(n: Any, depth: Int) {
            val c = kids(n)
            val policy = call(n, "getMeasurePolicy")?.javaClass?.simpleName.orEmpty()
            out += "$depth ${c.size} $policy [${mods(n)}] ${if (c.size <= 1) first(n) else ""}"
            c.forEach { walk(it!!, depth + 1) }
        }
        val m = view.javaClass.methods.first { it.name.startsWith("getRoot") && it.parameterCount == 0 && it.returnType.simpleName == "LayoutNode" }
        walk(m.invoke(view)!!, 0)
        return out
    }

    private fun counted() = ran.toList().groupingBy { it }.eachCount().entries.sortedByDescending { it.value }

    private fun settle() { t.waitForIdle(); Thread.sleep(1200); t.waitForIdle() }

    private fun open(r: Route) {
        t.runOnIdle { router.reset(Route.Home); if (r != Route.Home) router.push(r) }
        settle()
    }

    /**
     * How many layout nodes a screen may be built from: what it needs today and a little room. A screen that goes over
     * has usually got a box around one thing: put the modifier on the thing itself, or draw the decoration.
     */
    @Test fun screensStayLight() {
        val most = mapOf(
            Route.Home to 110, Route.Workshops to 125, Route.WorkshopDetail("ali") to 85, Route.Ledger("madina") to 75, Route.Balances(BalanceTab.ToTake) to 115,
            Route.Reports to 110, Route.StockReport to 110, Route.Warehouses to 76, Route.More to 58, Route.Settings to 110, Route.StockIn() to 105,
            Route.Payment() to 70, Route.SendTruck() to 108, Route.Expense to 80, Route.MoveStock("lahore") to 100, Route.TruckDetail("les4521") to 125,
            Route.StockList to 90, Route.DayBook to 95, Route.People to 110, Route.Slips to 82, Route.WarehouseDetail("lahore") to 115,
        )
        val over = most.mapNotNull { (r, max) ->
            open(r)
            val n = t.runOnIdle { nodes(root) }
            android.util.Log.i("TestRunner", "nodes: $r has $n, most $max")
            t.runOnIdle { lonely(root) }.forEach { android.util.Log.i("TestRunner", "nodes: tree ${r.toString().substringBefore('(')} $it") }
            "$r has $n, most $max".takeIf { n > max }
        }
        assertTrue(over.joinToString("\n"), over.isEmpty())
    }

    /** One more digit draws its own box, the total and the button; not the other rows, the chips or the page. */
    @Test fun typingRedrawsOnlyWhatShowsIt() {
        val over = listOf(
            Route.StockIn() to "Ali Workshop, Kg", Route.SendTruck() to "Al-Madina Bricks, Kg", Route.SendTruck() to "Truck number", Route.Payment("madina", moneyIn = true) to "Amount",
        ).mapNotNull { (r, box) ->
            open(r)
            val field = t.onAllNodes(hasSetTextAction() and (hasContentDescription(box) or hasText(box))).onFirst()
            field.performTextInput("4"); settle(); ran.clear()
            field.performTextInput("5"); settle()
            "$box: ${counted().joinToString { "${it.key} x${it.value}" }}".takeIf { ran.isEmpty() || ran.size > 15 }
        }
        assertTrue(over.joinToString("\n"), over.isEmpty())
    }

    /** A sliding tab is drawn on every frame, but its icons and names are not built again for it. */
    @Test fun movingTabsAreOnlyDrawn() {
        open(Route.Home); ran.clear()
        t.runOnIdle { router.reset(Route.More) }; settle()
        val icons = ran.count { "TabIcon" in it }
        open(Route.Payment()); ran.clear()
        t.onAllNodes(hasText("Money in") and hasClickAction()).onFirst().performClick(); settle()
        val names = ran.count { "components.Segment " in it }
        assertTrue("Tab icons ran $icons times, names $names", icons in 0..6 && names in 1..6)
    }
}
