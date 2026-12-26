package app.woodyard.walk

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.PaymentDraft
import app.woodyard.app.Language
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** A partner is added, shares a workshop, gets his half of a truck filled there, and is paid as far as the buyer has paid. */
@RunWith(AndroidJUnit4::class)
class PartnersTest {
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

    private fun people() = runBlocking { repo.people().first() }
    private fun balance(name: String) = people().first { it.name == name }.balance

    @Test fun halfOfATruckIsPaidAsTheBuyerPays() {
        runBlocking { repo.savePerson(Person("", "Kamran", PersonType.Partner, "Lahore", partnerRole = PartnerRole.Supply), setOf(PersonType.Partner), 0) }
        t.runOnIdle { router.push(Route.PersonForm()) }
        with(Ui(t, "partner")) {
            type("Name", "Usman"); choose("Partner"); see("What he does"); choose("Collects sawdust"); pickCity("Lahore"); shot("form"); tap("Save")
            saved({ "Usman" }) { people().any { it.name == "Usman" && it.partnerRole == PartnerRole.Collect } }
            val usman = people().first { it.name == "Usman" }.id
            t.runOnIdle { router.reset(Route.Home); router.push(Route.Ledger(usman)) }
            see("Ready to pay"); see("No trucks yet"); tap("Workshops you share"); see("Done"); tap("Ali Workshop"); shot("workshops"); tap("Done"); see("1 workshop"); shot("page")

            t.runOnIdle { router.reset(Route.Home); router.push(Route.SendTruck()) }
            see("Who buys it"); tapIcon("From, Lahore"); shot("from"); tap("Workshops"); see("Picked up from"); see("Sold to"); see("Rs 350 per munn · Half"); shot("truck")
            tap("LES-4521"); type("Ali Workshop, Kg", "2400"); type("Hamid Furniture, Kg", "1600")
            type("Labour, rickshaw", "1000"); type("Truck rent", "2000"); shot("typed")
            // The price to your own business is asked once, by the main button.
            tapFor("Add rate", "Rate per munn"); typeAmount("450", last = true); shot("inside"); tap("Done"); gone("Rate per munn")
            see("Rs 9,200"); tap("Rs 9,200"); see("Who gets what"); see("Usman, collecting"); see("Rs 2,700"); see("Kamran, supply"); see("Rs 2,500"); shot("who-gets-what"); tapIcon("Close"); gone("Who gets what")
            tap("Send truck"); see("Open truck"); shot("saved"); tap("Open truck"); see("Buyer paid"); see("of Rs 52,000"); see("Rs 14,400"); shot("truck-page")
            assertEquals(2_700, balance("Usman"))
            assertEquals(2_500, balance("Kamran"))

            // Nothing is ready until the buyer pays; half of the sale makes half of the share ready.
            t.runOnIdle { router.reset(Route.Home); router.push(Route.Ledger(usman)) }
            see("Rs 2,700 waiting"); shot("waiting")
            runBlocking { repo.savePayment(PaymentDraft("madina", true, 303_600L + 26_000, PayMethod.Cash, false, null, emptyList(), LocalDate.now())) }
            see("Rs 1,350 ready"); shot("ready"); tap("Pay Rs 1,350"); see("Who are you paying?"); shot("pay"); tap("Save"); see("The balance is updated.")
        }
        assertEquals(1_350, balance("Usman"))
    }
}
