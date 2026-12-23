package app.woodyard.walk

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.ui.components.Text
import app.woodyard.ui.theme.WoodYardTheme
import app.woodyard.ui.theme.ts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Urdu sits in the middle of buttons, boxes and rows, the same as in a browser. */
@RunWith(AndroidJUnit4::class)
class UrduLooksTest {
    @get:Rule val t = createComposeRule()

    @Before fun urdu() {
        AppLanguage.current = Language.Urdu
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    @After fun english() { AppLanguage.current = Language.English }

    /** How far the baseline is under the middle of the line, in letter sizes. */
    private fun baseline(text: String): Float {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = t.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        t.runOnUiThread { node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts) }
        val layout = layouts.single()
        val size = with(t.density) { layout.layoutInput.style.fontSize.toPx() }
        return (layout.firstBaseline - layout.size.height / 2f) / size
    }

    @Test fun wordsAndNumbersShareTheMiddleOfTheirLine() {
        t.setContent {
            WoodYardTheme { androidx.compose.foundation.layout.Column { listOf("محفوظ کریں", "Rs 1,890", "1,890 من").forEach { Text(it, style = ts(30, 700)) } } }
        }
        // A browser puts Urdu 0.408 letter sizes under the middle, exactly where the Latin font puts numbers.
        listOf("محفوظ کریں", "Rs 1,890", "1,890 من").forEach { assertEquals(it, 0.408f, baseline(it), 0.04f) }
    }

    @Test fun everyMainScreenInUrdu() {
        val repo = SampleRepository()
        runBlocking { repo.login("0300 1234567", "secret123", true); repo.openBusiness(repo.businesses().first().first().id) }
        val people = runBlocking { repo.people().first() }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "urdu")
        t.waitUntil(8000) { t.onAllNodes(hasText("گودام", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        ui.shot("home")
        mapOf(
            "reports" to Route.Reports, "more" to Route.More, "people" to Route.People, "workshops" to Route.Workshops,
            "workshop" to Route.WorkshopDetail(people.first { it.type == app.woodyard.data.model.PersonType.Workshop }.id),
            "stock-in" to Route.StockIn(), "payment" to Route.Payment(), "person-form" to Route.PersonForm(), "day-book" to Route.DayBook,
            "settings" to Route.Settings, "expense" to Route.Expense, "cities" to Route.Cities, "balances" to Route.Balances(), "warehouses" to Route.Warehouses,
        ).forEach { (name, route) ->
            t.runOnIdle { router.reset(Route.Home); router.push(route) }
            t.waitForIdle(); ui.shot(name)
        }
        t.runOnIdle { router.reset(Route.Home); router.push(Route.NewEntry) }
        t.waitForIdle(); ui.shot("new-entry")
    }
}
