package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Send truck on one page, and changing it afterwards. */
@RunWith(AndroidJUnit4::class)
class SendTruckTest {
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

    private fun balance(id: String) = runBlocking { repo.person(id).first() }!!.balance
    private fun stock() = runBlocking { repo.warehouses().first() }.first { it.id == "lahore" }.stockKg

    @Test fun severalBuyersAreAddedAtOnce() {
        t.runOnIdle { router.push(Route.SendTruck()) }
        with(Ui(t, "send-truck-buyers")) {
            // Ghazi Bricks is on the page already, as a usual buyer.
            see("Who buys it"); tapIcon("Remove Ghazi Bricks"); gone("Ghazi Bricks, Kg"); tapIcon("Add buyer"); see("Choose buyers")
            tap("Ghazi Bricks"); tap("Noor Bricks"); shot("ticked"); tap("Add 2 buyers"); gone("Choose buyers")
            type("Ghazi Bricks, Kg", "400"); type("Noor Bricks, Kg", "800"); see("1,200 kg"); shot("added")
        }
    }

    /** What the buyer gives with the truck is in the cash, and only the rest is owed; without a number the truck has only its day. */
    @Test fun buyerPaysAnAdvanceThenAll() {
        fun cash() = runBlocking { repo.home().first().cashInHand }
        val before = cash()
        t.runOnIdle { router.push(Route.SendTruck()) }
        with(Ui(t, "truck-paid")) {
            see("Who buys it"); type("Al-Madina Bricks, Kg", "4000"); see("Payment from buyer"); shot("not-paid")
            choose("Advance"); tapFor("Send truck", "Type how much the buyer gave"); shot("no-amount")
            type("Advance received", "60000"); tapFor("Send truck", "It must be less than the bill")
            type("Advance received", "20000"); see("Still to take Rs 32,000"); shot("advance")
            tap("Send truck"); see("Open truck"); see("Buyer paid"); shot("saved")
        }
        assertEquals(303_600L + 32_000, balance("madina"))
        assertEquals(before + 20_000, cash())
        with(Ui(t, "truck-paid-all")) {
            tap("Open truck"); see("Left to take"); see("Rs 20,000"); shot("detail"); tapIcon("Edit truck"); see("Still to take Rs 32,000"); choose("Paid"); see("Added to cash in hand"); shot("all")
            tap("Save"); see("Left to take"); gone("Rs 32,000"); shot("changed")
        }
        assertEquals(303_600L, balance("madina"))
        assertEquals(before + 52_000, cash())
    }

    /** The factory weighs less, the order is completed for a round amount, and only then opened again by the owner. */
    @Test fun weighedAtTheFactoryThenCompletedAndReopened() {
        fun cash() = runBlocking { repo.home().first().cashInHand }
        t.runOnIdle { router.push(Route.SendTruck()) }
        with(Ui(t, "truck-order")) {
            see("Who buys it"); type("Al-Madina Bricks, Kg", "4000"); tap("Send truck"); see("Open truck"); tap("Open truck")
            see("On road"); shot("open"); tap("Reached factory"); see("Weight at factory")
            typeAmount("98"); typeAmount("20", last = true); see("60 kg less"); see("Rs 51,220"); shot("factory-weight"); tap("Save"); gone("Buyer pays for")
            see("60 kg less"); see("Rs 51,220"); shot("weighed")
        }
        assertEquals(303_600L + 51_220, balance("madina"))
        val before = cash()
        with(Ui(t, "truck-complete")) {
            tap("Complete order"); see("Net amount you accept"); typeAmount("51000"); see("Rs 220 will be let go"); shot("net"); tap("Complete order")
            see("Order completed"); gone("Net amount you accept"); shot("completed")
        }
        assertEquals(303_600L, balance("madina"))
        assertEquals(before + 51_000, cash())
        t.runOnIdle { router.reset(Route.TruckList) }
        with(Ui(t, "trucks")) {
            see("Total sale"); see("Let go"); shot("all"); choose("Completed"); see("Al-Madina Bricks"); shot("done"); tap("Al-Madina Bricks"); see("Order completed")
            tap("Reopen order"); see("Reopen this order?"); shot("reopen"); tap("Reopen"); gone("Order completed"); see("Complete order")
        }
        assertEquals(303_600L + 220, balance("madina"))
        assertEquals(before + 51_000, cash())
    }

    @Test fun sentOnOnePageThenChanged() {
        val stock = stock()
        val trucks = runBlocking { repo.trucks().first() }.size
        t.runOnIdle { router.push(Route.SendTruck()) }
        with(Ui(t, "send-truck")) {
            // The usual buyers are there, at the rate of their last truck.
            see("Who buys it"); see("Al-Madina Bricks"); see("Rs 520 per munn"); see("Type a weight to send"); shot("open")
            see("Truck number, driver, rent, other costs"); fits("Who buys it", "Type a weight to send")
            type("Al-Madina Bricks, Kg", "4000"); see("Rs 52,000"); see("Not paid"); see("Still to take Rs 52,000")

            type("Sharif Board Factory, Kg", "2000"); see("Rs 78,000")
            tap("Rs 520 per munn"); see("Rate per munn"); typeAmount("550", last = true); shot("rate"); tap("Done"); gone("Rate per munn")
            see("Rs 79,500"); choose("Munn"); see("150 munn"); shot("typed")
            tap("Rs 79,500"); see("Cost of sawdust"); see("Rs 24,750"); shot("profit"); tapIcon("Close"); gone("Cost of sawdust")
            tap("More details"); see("Truck number"); shot("number"); tap("LES-4521"); see("LES-4521 · Aslam"); see("Loading labour"); type("Truck rent", "4000"); see("Who pays the rent"); shot("more")

            // Other costs: one tap and the amount. A wrong one goes with the bin; one left empty is not a cost.
            tap("Unloading"); type("Unloading, Amount", "1500"); tap("Tea"); type("Tea, Amount", "600"); see("Rs 6,100")
            tap("Food"); type("Food, Amount", "900"); see("Rs 7,000"); shot("costs")
            tapIcon("Remove Food"); see("Rs 6,100"); tap("Food")
            tapIcon("Add cost"); type("What for", "Toll"); typeAmount("200", last = true); tap("Add"); see("Rs 6,300"); shot("costs-other")
            tap("Rs 79,500"); see("Rs 18,450"); see("Total cost"); see("Rs 1,500"); shot("profit-costs"); tapIcon("Close"); gone("Cost of sawdust")
            tap("Send truck"); see("Open truck"); shot("saved")
        }
        assertEquals(303_600L + 52_000, balance("madina"))
        assertEquals(stock - 6_000, stock(), .01)
        val costs = listOf("Unloading" to 1_500L, "Tea" to 600L, "Toll" to 200L)
        fun saved() = runBlocking { repo.trucks().first() }.first().otherCosts.map { it.label to it.amount }
        assertEquals(costs, saved())
        // Both rates are the buyers' own now, with their history.
        assertEquals(listOf(null to 550L), runBlocking { repo.rateHistory("sharif").first() }.map { it.from to it.to })
        assertEquals(520L, runBlocking { repo.person("madina").first() }!!.ratePerMunn)

        with(Ui(t, "edit-truck")) {
            tap("Open truck"); see("Reached factory"); shot("detail")
            tapIcon("Edit truck"); see("Who buys it"); see("Rs 550 per munn"); shot("open")
            type("Al-Madina Bricks, Kg", "4400"); see("Rs 84,700"); tap("Save"); see("Reached factory"); shot("changed")
        }
        // The same truck with new figures: nothing is counted twice.
        assertEquals(trucks + 1, runBlocking { repo.trucks().first() }.size)
        assertEquals(303_600L + 57_200, balance("madina"))
        assertEquals(stock - 6_400, stock(), .01)
        assertEquals(4_000L, runBlocking { repo.trucks().first() }.first().rent)
        assertEquals(costs, saved())
    }
}
