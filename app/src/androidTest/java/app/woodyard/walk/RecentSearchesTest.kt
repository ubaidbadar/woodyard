package app.woodyard.walk

import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.platform.PrefsRecentSearches
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Search remembers what this person looked for, and shows nothing made up. */
@RunWith(AndroidJUnit4::class)
class RecentSearchesTest {
    @get:Rule val t = createComposeRule()
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun english() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Test fun onlyRealSearchesAreRemembered() {
        val repo = SampleRepository()
        runBlocking {
            repo.signInWithGoogle("new")
            repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
            repo.saveWarehouse(Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
            repo.savePerson(Person("", "Bilal", PersonType.Labourer, "Lahore"), setOf(PersonType.Labourer), 0)
            repo.finishSetup()
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        fun open() = t.runOnIdle { router.reset(Route.Home); router.push(Route.Search) }
        fun search(text: String) = t.onNode(hasSetTextAction()).performTextReplacement(text)
        with(Ui(t, "recent-searches")) {
            open()
            see("Try a name, a truck number or an amount.")
            gone("Recent"); gone("Al-Madina"); gone("LES-4521")
            shot("empty")

            // Nothing found: not worth remembering.
            search("zzzz"); see("Nothing found")
            // Found and opened: remembered at once.
            search("Bila"); see("Bilal"); tap("Bilal")
            t.runOnIdle { router.reset(Route.Home) }
            gone("Nothing found")
            open()
            see("Recent"); gone("zzzz")
            shot("recent")

            // One tap searches again, and Clear empties the list.
            tap("Bila"); see("Bilal")
            search(""); see("Recent")
            tap("Clear"); gone("Recent")
            see("Try a name, a truck number or an amount.")
        }
    }

    @Test fun keptOnThePhoneForEachLogin() {
        val store = PrefsRecentSearches(context)
        store.write("test-a", "yard", listOf("علی", "LES-4521"))
        store.write("test-b", "yard", listOf("Bilal"))
        assertEquals(listOf("علی", "LES-4521"), PrefsRecentSearches(context).read("test-a", "yard"))
        store.forget("test-a")
        assertEquals(emptyList<String>(), store.read("test-a", "yard"))
        assertEquals(listOf("Bilal"), store.read("test-b", "yard"))
        store.forget("test-b")
    }
}
