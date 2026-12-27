package app.woodyard.walk

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import app.woodyard.data.Days
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.StockInDraft
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.ui.theme.AppTheme
import app.woodyard.ui.theme.ThemeMode
import app.woodyard.util.Fmt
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
    private val repo = testRepository()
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
            see("4,015 kg")
            shot("kg")
            // The other tabs keep the weight.
            choose("Munn"); see("100.38 munn"); shot("munn")
            choose("Munn + Kg"); see("100 munn 15 kg"); fits("Munn + Kg"); shot("munn-and-kg")
            type("Rana Furniture, Munn", "60"); see("160 munn 15 kg"); shot("both-boxes")
            choose("Kg"); see("6,415 kg")

            // A row taken away by mistake comes back with its weight.
            tapIcon("Remove Rana Furniture"); see("Rana Furniture removed"); see("4,015 kg"); shot("removed")
            tap("Undo"); gone("Rana Furniture removed"); see("6,415 kg")

            // The day and the city are words in the top bar.
            tap(Fmt.dayMonth(LocalDate.now())); see("Choose date"); tapIcon("Close"); gone("Choose date")
            tapIcon("To warehouse, Lahore"); shot("warehouse"); tap("Faisalabad"); tapIcon("To warehouse, Faisalabad"); tapIcon("Close")

            // The rate is a text button; closing the sheet keeps the old one.
            tap("Rs 350 per munn"); see("Rate and payment"); see("Usual rate Rs 350"); shot("rate")
            type("Rate per munn", "999"); tapIcon("Close"); gone("Rate and payment"); gone("Rs 999 per munn")
            tap("Rs 350 per munn"); type("Rate per munn", "400"); tap("Done"); gone("Rate and payment")
            see("Rs 400 per munn"); shot("rate-changed")

            tap("More details"); type("Loader rickshaw rent", "1500"); shot("more-details")
            tap("More details")
            tap("6,415 kg"); see("Weight is shared equally"); see("Loader rickshaw rent"); see("100 munn 15 kg \u00d7 Rs 400"); shot("total")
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
        // The changed rate is the workshop's rate from now on, and the old one is kept in its history.
        assertEquals(400L, runBlocking { repo.person("ali").first() }!!.ratePerMunn)
        assertEquals(listOf(350L to 400L), runBlocking { repo.rateHistory("ali").first() }.map { it.from to it.to })
        assertEquals(run.id, runBlocking { repo.rateHistory("ali").first() }.single().entryId)
        assertEquals(listOf(null to 340L), runBlocking { repo.rateHistory("rana").first() }.map { it.from to it.to })
        t.runOnIdle { router.reset(Route.Home); router.push(Route.WorkshopDetail("ali")) }
        with(Ui(t, "rate-history")) { see("Rate history"); see("Before Rs 350 \u00b7 Stock in"); shot("workshop") }
    }

    /** The list of what was saved, one of them in full, its PDF choices, and back to the list when it is cancelled. */
    @Test fun savedStockIsListedAndOpensInFull() {
        val today = LocalDate.now()
        val old = today.withDayOfMonth(1).minusMonths(1)
        runBlocking { repo.saveStockIn(StockInDraft("lahore", old, emptyList(), listOf(Pickup("p", "rana", 777 * 40.0, 300)), emptyList(), emptyList(), "")) }
        t.runOnIdle { router.push(Route.StockList) }
        with(Ui(t, "stock-list")) {
            see("Total cost"); see(Days.month(today).label(today)); see("170.75 munn"); see("Expenses Rs 1,500"); see("per munn"); gone("777"); shot("list")
            fun dates() = t.onNodeWithContentDescription("Dates,", substring = true).performClick()
            dates(); see("Choose dates"); shot("dates"); tapIcon("Previous month"); tap("1"); shot("month-ago"); tap("Show"); gone("Choose dates")
            see("777"); gone("Expenses Rs 1,500"); shot("month-before")
            // One day, then from there to another one.
            dates(); choose("Today"); tap("Show"); gone("Choose dates"); see("170.75 munn"); gone("777"); gone("Hamid Furniture")
            dates(); choose("All"); tap("Show 3 stocks"); gone("Choose dates"); see("All dates"); see("Hamid Furniture"); see(Fmt.dayMonth(old).substringAfter(' ')); shot("all")
            tapIcon("Search"); typeAmount("hamid"); gone("Total cost"); gone("Expenses Rs 1,500"); see("90 munn"); shot("found")
            typeAmount("zzzz"); see("Nothing found"); tapIcon("Back"); see("Total cost")
            tap("Ali Workshop"); see("What it cost"); see("Rs 42,263"); see("Weight is shared equally"); shot("one")
            see("Loader rickshaw"); see("Rs 64,539"); see("Wet sawdust")
            tapIcon("Share stock in"); see("Rates and bills"); see("Share PDF"); shot("share"); tap("Other expenses"); see("The total cost shows only when everything is ticked.")
            tapIcon("Close"); gone("Rates and bills")
            tap("Send PDF on WhatsApp"); see("Send PDF to"); see("Rana Furniture"); shot("send"); tapIcon("Close"); gone("Send PDF to")
            tap("Cancel this entry"); see("Cancel this entry?"); tap("Cancel entry"); gone("Ali Workshop")
            see("Hamid Furniture"); shot("cancelled")
        }
        t.runOnIdle { AppTheme.mode = ThemeMode.Dark }
        with(Ui(t, "stock-list-dark")) { shot("list"); tap("Hamid Furniture"); see("What it cost"); shot("one") }
    }

    /** A cash purchase of your own becomes shared and gets its rent, on its own page; the list says how much is yours and how much is shared. */
    @Test fun aSavedStockIsChanged() {
        val id = runBlocking {
            repo.savePerson(Person("", "Usman", PersonType.Partner, "Lahore", partnerRole = PartnerRole.Collect, sharePercent = 40), setOf(PersonType.Partner), 0)
            repo.saveStockIn(StockInDraft("lahore", LocalDate.now(), emptyList(), listOf(Pickup("c", "", 400.0, 500, seller = "", paidCash = true)), emptyList(), emptyList(), "")).id
        }
        val before = runBlocking { repo.warehouses().first() }.first { it.id == "lahore" }.stockKg
        t.runOnIdle { router.push(Route.StockList); router.push(Route.StockInDetail(id)) }
        with(Ui(t, "stock-change")) {
            see("Total cost Rs 5,000"); tapIcon("Edit stock in"); see("More details"); shot("open")
            tap("Rs 500 per munn"); see("Profit of this purchase"); choose("40% with Usman"); shot("shared"); tap("Done"); gone("Rate and payment")
            see("Rs 500 per munn \u00b7 40%")
            tap("More details"); type("Loader rickshaw rent", "1500"); tap("More details"); tap("Save")
            gone("More details"); see("Total cost Rs 6,500"); see("40% with Usman"); shot("changed")
            t.runOnIdle { router.back() }
            see("Only mine"); see("Partnership"); see("Rs 6,500"); fits("Only mine", "Partnership"); shot("list")
            choose("Partnership"); gone("Ali Workshop"); see("Cash purchase"); shot("list-shared")
            choose("Only mine"); see("Ali Workshop"); gone("Cash purchase"); choose("All"); see("Cash purchase")
            // Home says how much of what is there now is whose.
            t.runOnIdle { router.reset(Route.Home) }
            see("Only mine"); see("10 munn"); see("Rs 6,500"); fits("Only mine", "Partnership"); shot("home")
        }
        val now = lastSaved()
        assertEquals(listOf(6_500L, emptyList<String>()), listOf(now.total, now.labourerIds))
        assertEquals(before, runBlocking { repo.warehouses().first() }.first { it.id == "lahore" }.stockKg, 0.001)
    }

    @Test fun anotherWorkshopFromThePlus() {
        t.runOnIdle { router.push(Route.StockIn()) }
        with(Ui(t, "stock-in-plus")) {
            see("Picked up from")
            tapIcon("Add workshop or cash purchase"); see("Choose workshops"); shot("list")
            // Several at once: tick, untick, tick, and one button adds them all.
            tap("Rahim Saw Mill"); see("Add 1 workshop"); tap("Bought with cash"); see("Add 1 workshop + cash"); tap("Rahim Saw Mill"); see("Add cash purchase")
            tap("Rahim Saw Mill"); shot("ticked"); tap("Add 1 workshop + cash"); gone("Choose workshops")
            see("Bought with cash")
            type("Rahim Saw Mill, Kg", "400"); see("400 kg")
            shot("added")
            tapIcon("Add labourer"); see("New labourer"); shot("labourers"); tap("Done")
        }
        t.runOnIdle { router.reset(Route.Home); router.push(Route.StockIn(workshopId = "gondal")) }
        with(Ui(t, "stock-in-from-workshop")) { see("Gondal Saw Mill"); shot("first-in-the-list") }
    }
}
