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
import app.woodyard.data.model.owedByMe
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

/** Sawdust bought for cash, without a workshop or labourers: paid on the spot, then paid later. */
@RunWith(AndroidJUnit4::class)
class CashPurchaseTest {
    @get:Rule val t = createComposeRule()

    @Before fun english() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Test fun cashPurchasePaidNowAndLater() {
        val repo = SampleRepository()
        runBlocking {
            repo.signInWithGoogle("new")
            repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
            repo.saveWarehouse(Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
            repo.savePerson(Person("", "Ali Workshop", PersonType.Workshop, "Lahore"), setOf(PersonType.Workshop), 0)
            repo.finishSetup()
        }
        val ali = runBlocking { repo.people().first() }.single().id
        fun cash() = runBlocking { repo.home().first().cashInHand }
        fun stock() = runBlocking { repo.warehouses().first().single().stockKg }
        val before = cash()
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "cash-purchase")
        t.runOnIdle { router.push(Route.StockIn()) }
        with(ui) {
            // Cash is one of the choices behind "+"; it has no usual rate, so Save asks for it.
            tapIcon("Add workshop or cash purchase")
            tap("Bought with cash")
            type("Bought with cash, Kg", "4000")
            shot("no-rate-yet")
            tap("Add rate")
            see("Rate and payment")
            see("Seller name (optional)")
            fits("Pay later", "Part cash", "Cash now")
            type("Rate per munn", "400")
            shot("paid-now")
            tap("Done")
            see("100 munn \u00b7 Rs 40,000")
            tap("Save")
            see("Saved")
        }
        assertEquals(before - 40_000L, cash())
        assertEquals(4_000.0, stock(), 0.0)

        t.runOnIdle { router.push(Route.StockIn()) }
        with(ui) {
            tapIcon("Add workshop or cash purchase")
            tap("Bought with cash")
            type("Bought with cash, Kg", "400")
            tap("Add rate")
            choose("Pay later")
            type("Rate per munn", "500")
            tap("Done")
            see("Type the seller's name")
            shot("name-needed")
            type("Seller name", "Akram")
            shot("pay-later")
            tap("Done")
            gone("Seller name")
            tap("Save")
            see("Saved")
            t.runOnIdle { router.push(Route.StockReport) }
            see("By seller")
            shot("stock-report")
        }
        assertEquals(before - 40_000L, cash())
        val akram = runBlocking { repo.people().first() }.single { it.name == "Akram" }
        assertEquals(PersonType.Other, akram.type)
        assertEquals(5_000L, akram.owedByMe)
        t.runOnIdle { router.push(Route.Ledger(akram.id)) }
        with(ui) { see("You owe them"); shot("seller-ledger") }

        // Part cash from a workshop with no advance: the rest is owed to it.
        t.runOnIdle { router.push(Route.StockIn(workshopId = ali)) }
        with(ui) {
            // Ali has no usual rate either: his row offers to add one.
            type("Ali Workshop, Kg", "4000")
            tap("Add rate")
            type("Rate per munn", "400")
            choose("Part cash")
            tap("Done")
            see("Type how much you paid now")
            type("Paid now", "10000")
            see("You owe Rs 30,000")
            fits("Pay later", "Part cash", "Cash now")
            shot("part-cash")
            tap("Done")
            see("Part cash")
            tap("Save")
            see("Saved")
        }
        assertEquals(before - 50_000L, cash())
        assertEquals(30_000L, runBlocking { repo.person(ali).first() }!!.owedByMe)
        t.runOnIdle { router.push(Route.Ledger(ali)) }
        with(ui) { see("part paid in cash \u00b7 Rs 10,000"); shot("workshop-ledger") }
    }
}
