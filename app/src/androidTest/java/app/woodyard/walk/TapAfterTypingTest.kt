package app.woodyard.walk

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.NewBusiness
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Typing opens the keyboard, which moves the page. A tab tapped right after must still be chosen, every time. */
@RunWith(AndroidJUnit4::class)
class TapAfterTypingTest {
    @get:Rule val t = createComposeRule()

    @Before fun english() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Test fun aTabTappedAfterTypingIsAlwaysChosen() {
        val repo = SampleRepository()
        runBlocking {
            repo.signInWithGoogle("new")
            repo.createBusiness(NewBusiness("Test Yard", "Lahore", "12 Timber Market"))
            repo.saveWarehouse(Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
            repo.savePerson(Person("", "Ali Workshop", PersonType.Workshop, "Lahore"), setOf(PersonType.Workshop), 0)
            repo.finishSetup()
        }
        val ali = runBlocking { repo.people().first() }.single().id
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "tap-after-typing")
        t.runOnIdle { router.push(Route.StockIn(workshopId = ali)) }
        val tabs = listOf("Part cash", "Cash now", "Pay later")
        val missed = mutableListOf<String>()
        with(ui) {
            see("Payment")
            repeat(TIMES) { i ->
                val tab = tabs[i % tabs.size]
                fun top() = t.onAllNodes(hasText(tab) and hasClickAction()).onLast().fetchSemanticsNode().positionInRoot.y.toInt()
                type("Rate per munn", "${400 + i}", touch = i % 2 == 1)
                val before = top()
                tap(tab)
                val after = top()
                val chosen = try {
                    t.waitUntil(1500) { t.onAllNodes(hasText(tab) and isSelected()).fetchSemanticsNodes().isNotEmpty() }; true
                } catch (_: Throwable) { false }
                if (!chosen) missed += "#$i $tab: top $before before the tap, $after after it, ${top()} later"
            }
        }
        assertEquals("Missed taps:\n" + missed.joinToString("\n"), 0, missed.size)
    }

    private companion object { const val TIMES = 45 }
}
