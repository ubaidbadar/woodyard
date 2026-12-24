package app.woodyard.walk

import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.or
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Counts what each screen is built from, and which components run again when one digit is typed. */
@OptIn(InternalComposeTracingApi::class)
@RunWith(AndroidJUnit4::class)
class RedrawTest {
    @get:Rule val t = createComposeRule()
    private val repo = SampleRepository()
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

    @Test fun report() {
        val out = StringBuilder("REPORT\n")
        val warehouse = "lahore"
        val screens = listOf(
            Route.Home, Route.Workshops, Route.WorkshopDetail("ali"), Route.Ledger("madina"), Route.Ledger("bashir"), Route.Balances(BalanceTab.ToTake),
            Route.Reports, Route.StockReport, Route.Warehouses, Route.More, Route.Settings, Route.StockIn(), Route.Payment(), Route.SendTruck(),
            Route.Expense, Route.MoveStock(warehouse), Route.TruckDetail("les4521"),
        )
        screens.forEach { r ->
            ran.clear()
            t.runOnIdle { router.reset(Route.Home); if (r != Route.Home) router.push(r) }
            t.waitForIdle(); t.mainClock.advanceTimeBy(2_000); Thread.sleep(1200); t.waitForIdle()
            val opened = counted()
            val n = t.runOnIdle { nodes(root) }
            out.append("@@ SCREEN $r nodes=$n ran=${opened.sumOf { it.value }} top=${opened.take(12).joinToString { "${it.key.substringBefore(' ')}x${it.value}" }}\n")
        }
        listOf(
            Triple(Route.StockIn(), "Ali Workshop, Kg", "stock"), Triple(Route.SendTruck(), "Al-Madina Bricks, Kg", "truck"),
            Triple(Route.SendTruck(), "Truck number", "truck number"), Triple(Route.Payment("madina", moneyIn = true), "Amount", "money"),
        ).forEach { (r, box, name) ->
            t.runOnIdle { router.reset(Route.Home); router.push(r) }
            t.waitForIdle(); Thread.sleep(1500); t.waitForIdle()
            val field = t.onAllNodes(hasSetTextAction() and (hasContentDescription(box) or hasText(box))).onFirst()
            field.performTextInput("4"); t.waitForIdle(); Thread.sleep(500); t.waitForIdle()
            ran.clear()
            field.performTextInput("5"); t.waitForIdle(); Thread.sleep(300); t.waitForIdle()
            val again = counted()
            out.append("@@ TYPE $name ran=${again.sumOf { it.value }}\n")
            again.forEach { out.append("@@    ${it.key} x${it.value}\n") }
        }
        throw AssertionError(out.toString())
    }
}
