package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Adding a labourer or a workshop from Stock in: whoever is added there is chosen. */
@RunWith(AndroidJUnit4::class)
class StockInPickersTest {
    @get:Rule val t = createComposeRule()

    @Before fun english() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Test fun labourersAndWorkshopsAddedHereAreChosen() {
        val repo = testRepository()
        runBlocking {
            repo.signInWithGoogle("new")
            repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
            repo.saveWarehouse(Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
            repo.savePerson(Person("", "Mithu", PersonType.Labourer, "Lahore"), setOf(PersonType.Labourer), 0)
            repo.finishSetup()
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "stock-in-pickers")
        t.runOnIdle { router.push(Route.StockIn()) }
        with(ui) {
            // One labourer: his chip is on the page.
            choose("Mithu")
            shot("only-labourer")

            // A new labourer comes back ticked, and then has a chip too.
            tapIcon("Add labourer")
            tap("New labourer")
            type("Name", "Rafiq")
            shot("new-labourer")
            tap("Add labourer")
            gone("Wage per munn")
            shot("new-labourer-ticked")
            tap("Done")
            gone("New labourer")
            see("Rafiq")

            // A new workshop gets its own row, with its rate.
            see("No workshop yet")
            tapIcon("Add workshop or cash purchase")
            tap("New workshop")
            type("Workshop name (English)", "Ali Workshop")
            type("Rate per munn", "400")
            shot("new-workshop")
            tap("Add workshop")
            gone("Workshop name (English)")
            tap("Add 1 workshop"); gone("Choose workshops")
            see("Ali Workshop")
            see("Rs 400 per munn")
            type("Ali Workshop, Kg", "400")
            see("400 kg"); see("Rs 4,000")
            shot("workshop-chosen")
        }
        val people = runBlocking { repo.people().first() }
        assertEquals(setOf("Mithu", "Rafiq"), people.filter { PersonType.Labourer in it.types }.map { it.name }.toSet())
        assertEquals(400L, people.single { it.type == PersonType.Workshop }.ratePerMunn)
    }
}
