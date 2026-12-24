package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.ui.theme.AppTheme
import app.woodyard.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Stock in on a normal day: who and where are already chosen, only the weights are typed. */
@RunWith(AndroidJUnit4::class)
class StockInFormTest {
    @get:Rule val t = createComposeRule()
    private val repo = SampleRepository()
    private val router = Router(Route.Home)

    @Before fun open() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        runBlocking { repo.login("0300 1234567", "secret123", true); repo.openBusiness(repo.businesses().first().first().id) }
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
    }
    @After fun light() { AppTheme.mode = ThemeMode.System }

    private fun lastSaved() = runBlocking { repo.stockIns(LocalDate.now(), LocalDate.now()).last() }

    @Test fun onlyWeightsAreTyped() {
        t.runOnIdle { router.push(Route.StockIn()) }
        with(Ui(t, "stock-in")) {
            see("Same as last time")
            see("Type a weight to save")
            fits("Kg", "Munn", "Munn + Kg", "Type a weight to save", "Labourers who collected")
            shot("open")
            type("Ali Workshop, Kg", "4015")
            see("100 munn 15 kg")
            shot("kg")
            // The other tabs keep the weight.
            choose("Munn"); see("4,015 kg"); shot("munn")
            choose("Munn + Kg"); fits("Munn + Kg"); shot("munn-and-kg")
            type("Rana Furniture, Munn", "60"); see("2,400 kg"); shot("both-boxes")
            choose("Kg"); see("60 munn")

            // The rate is a text button; closing the sheet keeps the old one.
            tap("Rs 350 per munn"); see("Rate and payment"); see("Usual rate Rs 350"); shot("rate")
            type("Rate per munn", "999"); tapIcon("Close"); gone("Rate and payment"); gone("Rs 999 per munn")
            tap("Rs 350 per munn"); type("Rate per munn", "400"); tap("Done"); gone("Rate and payment")
            see("Rs 400 per munn"); shot("rate-changed")

            tap("More details"); type("Loader rickshaw rent", "1500"); shot("more-details")
            tap("More details")
            tap("6,415 kg"); see("Weight is shared equally"); see("Loader rickshaw rent"); shot("total")
            tapIcon("Close"); gone("Weight is shared equally")
        }
        t.runOnIdle { AppTheme.mode = ThemeMode.Dark }
        with(Ui(t, "stock-in-dark")) {
            shot("ready")
            tap("Add rate"); type("Rate per munn", "340"); tap("Done"); gone("Rate and payment")
            tap("Save"); see("Saved"); shot("saved")
        }
        val run = lastSaved()
        assertEquals(setOf("bashir", "javed", "nadeem"), run.labourerIds.toSet())
        assertEquals(mapOf("ali" to 4_015.0, "rana" to 2_400.0), run.pickups.associate { it.workshopId to it.kg })
        assertEquals(400L, run.pickups.first { it.workshopId == "ali" }.ratePerMunn)
        // The usual rate of the workshop itself did not change.
        assertEquals(350L, runBlocking { repo.person("ali").first() }!!.ratePerMunn)
    }

    @Test fun anotherWorkshopFromThePlus() {
        t.runOnIdle { router.push(Route.StockIn()) }
        with(Ui(t, "stock-in-plus")) {
            see("Picked up from")
            tapIcon("Add workshop or cash purchase"); see("Choose workshop"); shot("list")
            tap("Rahim Saw Mill"); gone("Choose workshop")
            type("Rahim Saw Mill, Kg", "400"); see("10 munn")
            shot("added")
            tap("More"); see("Rafiq"); shot("labourers"); tap("Done")
        }
        t.runOnIdle { router.reset(Route.Home); router.push(Route.StockIn(workshopId = "gondal")) }
        with(Ui(t, "stock-in-from-workshop")) { see("Gondal Saw Mill"); shot("first-in-the-list") }
    }
}
