package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.owedByMe
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A new owner's first day, on a real Android emulator (GitHub Actions), with the offline sample data
 * so no Firebase is needed: sign up, set up, add people, advance, stock in, truck, expenses, balances,
 * reports, day book, dark mode and Urdu. The money is checked at the end with the shared sign rule.
 */
@RunWith(AndroidJUnit4::class)
class NewOwnerFlowTest {
    @get:Rule val t = createComposeRule()

    /** The app asks for notifications when a reminder is due; a system dialog would cover the app mid-walk. */
    @Before fun allowNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @After fun english() { AppLanguage.current = Language.English }

    @Test fun newOwnerFullDay() {
        val repo = SampleRepository()
        val router = Router(Route.Intro)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "new-owner")
        fun id(name: String) = runBlocking { repo.people().first() }.first { it.name == name }.id
        fun person(name: String) = runBlocking { repo.people().first() }.let { all ->
            all.firstOrNull { it.name == name } ?: error("No person '$name'. Saved: ${all.map { it.name }}")
        }
        fun go(r: Route) = t.runOnIdle { router.reset(r) }
        fun open(r: Route) = t.runOnIdle { router.push(r) }

        with(ui) {
            see("Your sawdust business in one clear book"); shot("welcome")
            tap("Create account"); see("Your name"); shot("create-account")
            type("Your name", "Rehan Test"); type("Phone number", "0301 7654321"); type("Password", "secret123")
            tap("Create account"); see("Your business")
            t.waitForIdle()
            t.onNodeWithContentDescription("Back").assertDoesNotExist()
            t.onNodeWithText("Back", substring = false).assertDoesNotExist()
            t.onNodeWithText("Log out").assertIsDisplayed()
            type("Business name", "Test Traders"); pickCity("Lahore"); type("Office address", "12 Timber Market")
            shot("setup"); tap("Next")
            see("Who works for you?"); tap("Skip")
            see("Where do you keep the sawdust?"); type("Warehouse name", "Main warehouse"); shot("setup-warehouse"); tap("Next")
            see("Which workshops do you buy from?"); tap("Skip"); see("You are ready."); shot("home-new")

            fun addPerson(name: String, type: String?, city: String, extra: () -> Unit = {}) {
                go(Route.Home); open(if (type == null) Route.WorkshopForm() else Route.PersonForm())
                type(if (type == null) "Workshop name (English)" else "Name", name); if (type != null) tap(type); pickCity(city); extra()
                shot("person-$name"); tap("Save")
                ui.saved({ "person $name (people now: ${runBlocking { repo.people().first() }.map { "'${it.name}' ${it.type}" }})" }) {
                    runBlocking { repo.people().first() }.any { it.name == name }
                }
            }
            // Workshops have their own form (no type to choose).
            addPerson("Ali Workshop", null, "Kasur") {
                // Workshops: fixed address and their own price per munn, right on the form.
                type("Usual rate per munn", "400")
            }
            addPerson("Bashir", "Labourer", "Lahore")
            addPerson("Madina Bricks", "Buyer", "Sheikhupura")
            assertEquals(400L, person("Ali Workshop").ratePerMunn)

            // Advance Rs 50,000 to the workshop from his ledger
            go(Route.Home); open(Route.Ledger(id("Ali Workshop"))); see("Ali Workshop")
            tap("Give advance"); see("Give advance"); typeAmount("50000"); shot("advance")
            tap("Save"); gone("This is advance")

            // Stock in: 100 munn from Ali; the price is filled in from his saved price
            go(Route.Home); open(Route.NewEntry); see("Add new"); tap("Stock in"); see("Choose labourers")
            // Bashir is the only labourer, so one tap chooses him without opening the list.
            tap("Choose labourers"); see("Bashir"); gone("Done")
            // The pick-up is already open: choose the workshop and type the weight in place.
            tap("Choose"); see("New workshop"); tap("Ali Workshop")
            type("Kg", "4000"); shot("pickup")
            tap("Save"); see("Saved")
            assertEquals(50_000L - 40_000L, person("Ali Workshop").balance) // advance minus the Rs 40,000 bill

            // Truck: 60 munn to Madina Bricks at Rs 600
            go(Route.Home); open(Route.SendTruck()); see("Send truck")
            type("Truck number", "LES-1234"); type("Driver", "Karim"); type("Total weight on truck", "60")
            tap("Next"); see("Step 2"); tap("+ Add buyer"); see("Free on truck")
            tap("Choose"); see("Madina Bricks"); tap("Madina Bricks")
            typeAmount("600", last = true); tap("Add buyer"); gone("Free on truck")
            tap("Next"); see("Step 3"); tap("Send truck"); see("Saved"); shot("truck-saved")
            assertEquals(36_000L, person("Madina Bricks").balance)

            // Expense paid now, then pay later: pay later must name who is owed
            go(Route.Home); open(Route.Expense); see("Paid to")
            tap("Diesel"); typeAmount("2000"); tap("Save"); gone("Paid to")
            go(Route.Home); open(Route.Expense); see("Paid to")
            tap("Tea and food"); typeAmount("1500"); choose("Pay later"); tap("Save")
            see("Choose who you will pay later."); shot("pay-later-needs-person")
            tap("Choose a person"); see("Bashir"); tap("Bashir"); tap("Save"); gone("Pay to")
            assert(person("Bashir").owedByMe >= 1_500L)

            open(Route.Balances(BalanceTab.ToGive)); see("Total you have to give"); shot("balances-give")
            go(Route.Reports); see("Profit"); see("Stock report"); see("Business report"); shot("reports")
            go(Route.BusinessReport); see("Money in and out"); shot("business-report")
            go(Route.Home); open(Route.DayBook); see("Day book"); shot("daybook")
            // Both reports are shared as a PDF only.
            tapIcon("Share day book"); see("Money in and out"); see("Share PDF"); gone("WhatsApp"); shot("daybook-share")
            go(Route.Home); open(Route.StockReport); see("By workshop")
            tapIcon("Share report"); see("Munn collected"); see("Share PDF"); gone("WhatsApp"); shot("stock-report-share")

            // Dark mode and Urdu
            go(Route.Home); open(Route.Settings); see("Dark mode"); fits("Language", "Dark mode", "Account"); tap("Dark"); shot("settings-dark")
            tap("Light"); tap("اردو"); shot("settings-urdu")
            go(Route.Home); shot("home-urdu")
        }
        assertEquals(setOf(PersonType.Workshop), setOf(person("Ali Workshop").type))
    }
}
