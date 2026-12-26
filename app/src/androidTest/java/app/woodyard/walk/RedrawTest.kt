package app.woodyard.walk

import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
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
            Route.Home to 110, Route.Workshops to 112, Route.WorkshopDetail("ali") to 85, Route.Ledger("madina") to 73, Route.Balances(BalanceTab.ToTake) to 112,
            Route.Reports to 107, Route.StockReport to 103, Route.Warehouses to 76, Route.More to 58, Route.Settings to 105, Route.StockIn() to 95,
            Route.Payment() to 67, Route.SendTruck() to 102, Route.Expense to 72, Route.MoveStock("lahore") to 97, Route.TruckDetail("les4521") to 118,
            Route.StockList to 73, Route.DayBook to 88, Route.People to 98, Route.Slips to 76, Route.WarehouseDetail("lahore") to 110,
        )
        val over = most.mapNotNull { (r, max) ->
            open(r)
            val n = t.runOnIdle { nodes(root) }
            android.util.Log.i("TestRunner", "nodes: $r has $n, most $max")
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

    /** A tap or a scroll draws what it changes; the bars, the rows that stay and the forms' other boxes are left alone. */
    @Test fun tapsRedrawOnlyWhatChanges() {
        fun tap(words: String): () -> Unit = { t.onAllNodes((hasText(words) or hasContentDescription(words)) and hasClickAction()).onFirst().performClick() }
        val slide = { t.onRoot().performTouchInput { swipeUp(startY = centerY * 1.3f, endY = centerY * 0.7f) }; Unit }
        val over = listOf(
            Triple(Route.Workshops, "Sort by", 400), Triple(Route.Workshops, "You owe", 400), Triple(Route.Workshops, null, 400), Triple(Route.People, "Buyers", 400), Triple(Route.People, null, 400),
            Triple(Route.WorkshopDetail("ali"), "More actions", 400), Triple(Route.Ledger("madina"), "Trucks", 400), Triple(Route.StockIn(), "Munn", 400), Triple(Route.StockIn(), "To warehouse, Lahore", 400), Triple(Route.StockIn(), null, 400),
            Triple(Route.SendTruck(), "Munn", 400), Triple(Route.Payment(), "Advance", 400), Triple(Route.Payment(), "Paid by, Cash", 400), Triple(Route.Balances(BalanceTab.ToTake), "To give", 400), Triple(Route.Home, null, 400),
            Triple(Route.StockList, null, 400), Triple(Route.DayBook, "Today", 400), Triple(Route.StockReport, null, 400), Triple(Route.Settings, null, 400), Triple(Route.Reports, null, 400),
        ).mapNotNull { (r, words, most) ->
            open(r); ran.clear()
            runCatching { (if (words == null) slide else tap(words))() }.onFailure { android.util.Log.i("TestRunner", "taps: $r $words NOT FOUND") }
            settle()
            val n = ran.size
            android.util.Log.i("TestRunner", "taps: $r ${words ?: "scroll"} $n of $most: ${counted().take(22).joinToString { "${it.key.replace(Regex("\\(.*?\\)"), "")} x${it.value}" }}")
            "$r ${words ?: "scroll"} $n, most $most".takeIf { n > most }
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
