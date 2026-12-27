package app.woodyard.walk

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.AuthRepository
import app.woodyard.data.PaymentDraft
import app.woodyard.data.sample.SampleRepository
import app.woodyard.data.model.Business
import app.woodyard.data.model.Role
import app.woodyard.app.Language
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.woodyard.util.Fmt
import java.time.LocalDate

/** The same account with one more business of its own to sell to. */
private class TwoBusinesses(private val one: SampleRepository) : AuthRepository by one {
    override fun businesses() = one.businesses().map { it + Business("trading", "Trading", Role.Owner, "") }
}

/** A partner is added, shares a workshop, gets his percentage of a truck filled there and of stock sold to your other business, and is paid as far as the buyer has paid. */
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
        t.setContent { WoodYardApp(Services(TwoBusinesses(repo), repo), router = router) }
    }

    private fun people() = runBlocking { repo.people().first() }
    private fun balance(name: String) = people().first { it.name == name }.balance

    @Test fun hisShareIsPaidAsTheBuyerPays() {
        runBlocking { repo.savePerson(Person("", "Kamran", PersonType.Partner, "Lahore", partnerRole = PartnerRole.Supply), setOf(PersonType.Partner), 0) }
        t.runOnIdle { router.push(Route.PersonForm()) }
        with(Ui(t, "partner")) {
            type("Name", "Usman"); choose("Partner"); see("What he does"); choose("Collects sawdust"); see("You keep 50%"); type("His share of the profit", "40"); see("You keep 60%"); pickCity("Lahore"); shot("form"); tap("Save")
            saved({ "Usman" }) { people().any { it.name == "Usman" && it.partnerRole == PartnerRole.Collect && it.sharePercent == 40L } }
            val usman = people().first { it.name == "Usman" }.id
            t.runOnIdle { router.reset(Route.Home); router.push(Route.Ledger(usman)) }
            see("Ready to pay"); see("No shares yet"); tap("Workshops you share"); see("Done"); tap("Ali Workshop"); shot("workshops"); tap("Done"); see("1 workshop"); shot("page")

            t.runOnIdle { router.reset(Route.Home); router.push(Route.SendTruck()) }
            see("Who buys it"); tapIcon("From, Lahore"); shot("from"); tap("Workshops"); see("Picked up from"); see("Sold to"); see("Rs 350 per munn · 40%"); shot("truck")
            type("Ali Workshop, Kg", "2400"); type("Hamid Furniture, Kg", "1600")
            type("Labour, rickshaw", "1000"); type("Truck rent", "2000"); shot("typed")
            // The price to your own business is asked once, by the main button.
            tapFor("Add rate", "Rate per munn"); typeAmount("450", last = true); shot("inside"); tap("Done"); gone("Rate per munn")
            see("Rs 9,740"); tap("Rs 9,740"); see("Who gets what"); see("Usman, collecting"); see("Rs 2,160"); see("Kamran, supply"); see("Rs 2,500"); shot("who-gets-what"); tapIcon("Close"); gone("Who gets what")
            tap("Send truck"); see("Open truck"); shot("saved"); tap("Open truck"); see("Total bill"); see("Rs 52,000"); see("Left to take"); see("Rs 14,400"); shot("truck-page")
            assertEquals(2_160, balance("Usman"))
            assertEquals(2_500, balance("Kamran"))

            // Nothing is ready until the buyer pays; half of the sale makes half of the share ready.
            t.runOnIdle { router.reset(Route.Home); router.push(Route.Ledger(usman)) }
            see("Rs 2,160 waiting"); shot("waiting")
            runBlocking { repo.savePayment(PaymentDraft("madina", true, 303_600L + 26_000, PayMethod.Cash, false, null, emptyList(), LocalDate.now())) }
            see("Rs 1,080 ready"); shot("ready"); tap("Pay Rs 1,080"); see("Who are you paying?"); shot("pay"); tap("Save"); see("The balance is updated.")
            assertEquals(1_080, balance("Usman"))

            // Sawdust bought from his workshop for the warehouse: no price to your own business is asked, and his share waits until it is sold.
            t.runOnIdle { router.reset(Route.Home); router.push(Route.StockIn()) }
            see("Rs 350 per munn · 40%"); gone("Price to my business"); type("Ali Workshop, Kg", "4000"); shot("stock-in"); tap("Save"); see("Saved")
            assertEquals(1_080, balance("Usman"))
            val lot = runBlocking { repo.lots().first() }.single { it.partnerId == usman }
            assertEquals(4_000.0, lot.kg, 0.001)

            // All of the warehouse is sold to the other business: 100 munn of it is his, at 550.
            val all = runBlocking { repo.warehouses().first() }.first { it.id == lot.warehouseId }.stockKg.toLong()
            t.runOnIdle { router.reset(Route.Home) }
            tapIcon("New entry"); see("Sell stock"); shot("entry-sheet"); tap("Sell stock"); see("Paid now"); see("Trading"); see("in stock"); shot("sell")
            type("Weight, Kg", "$all"); tapFor("Add rate", "Rate per munn"); typeAmount("550", last = true); shot("price"); tap("Done"); gone("Rate per munn")
            val share = Math.round((55_000 - lot.cost) * 0.4)
            tap(Fmt.rs(Math.round(all / 40.0 * 550))); see("With Usman, 100"); see("Usman gets 40%"); see(Fmt.rs(share)); see("You keep in total"); shot("sell-who-gets-what"); tapIcon("Close"); gone("You keep in total")
            tap("Save"); see("It is sold here, and it is in stock there."); shot("sold")
            assertEquals(1_080 + share, balance("Usman"))
            t.runOnIdle { router.reset(Route.Home); router.push(Route.Ledger(usman)) }
            see("Trading"); see("${Fmt.rs(share)} ready"); shot("shares"); tap("${Fmt.rs(share)} ready"); see("Usman gets 40%"); shot("sale-page")
        }
    }
}
