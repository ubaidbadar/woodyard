package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.woodyard.navigation.LocalRouter
import app.woodyard.ui.components.BottomNav
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.theme.WoodYardTheme
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import org.junit.Assert.assertEquals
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkshopNavigationTest {
    @get:Rule val t = createComposeRule()

    @Before fun prepare() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Test fun largeTextKeepsNeighbouringTabsReachable() {
        val router = Router(Route.Home)
        t.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f), LocalRouter provides router) {
                WoodYardTheme {
                    BottomNav(MainTab.Home, Modifier.width(412.dp))
                }
            }
        }
        val home = t.onNodeWithContentDescription("Home").fetchSemanticsNode().boundsInRoot
        val stock = t.onNodeWithContentDescription("Stock")
        val middle = stock.fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(middle.width >= 48f && home.width <= 2f * middle.width + 2f)
        stock.performTouchInput { click() }
        t.runOnIdle { assertEquals(Route.StockList, router.current) }
    }

    @Test fun plusButtonRemainsOneStableNodeDuringTabTransitionAndAccountHasNoFakeDate() {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "stable-navigation")
        ui.see("Total sawdust in stock")
        val add = hasContentDescription("New entry")
        val before = t.onAllNodes(add).fetchSemanticsNodes().single().boundsInRoot
        t.mainClock.autoAdvance = false
        try {
            t.onNodeWithContentDescription("Stock").performClick()
            t.mainClock.advanceTimeBy(64)
            val during = t.onAllNodes(add).fetchSemanticsNodes().single().boundsInRoot
            assertEquals(before, during)
            for (tab in listOf("More", "Trucks", "Home", "Stock")) {
                t.onNodeWithContentDescription(tab).performClick()
                t.mainClock.advanceTimeBy(48)
                t.onNodeWithContentDescription(tab).assertIsSelected()
                assertEquals(before, t.onAllNodes(add).fetchSemanticsNodes().single().boundsInRoot)
            }
        } finally {
            t.mainClock.autoAdvance = true
        }
        ui.see("Total cost")
        t.onNodeWithContentDescription("Stock").assertIsSelected()
        t.onNodeWithContentDescription("Back").assertDoesNotExist()
        t.onNodeWithContentDescription("More").performClick()
        ui.tap("Settings")
        t.runOnIdle { router.push(Route.Account) }
        ui.see("Change password")
        ui.gone("Last changed 2 months ago")
    }

    @Test fun ownerEditsBusinessDetailsAndCorrectsStockFromTheHeader() {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val warehouse = runBlocking { repo.warehouses().first().first() }
        val router = Router(Route.Settings)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "business-details")
        ui.tap("Name, phone, address and logo")
        ui.see("Office address"); ui.shot("business-details")
        ui.type("Business name", "Timber Yard")
        ui.type("Phone", "0301 7654321")
        ui.type("Office address", "12 Timber Market")
        ui.tap("Save")
        ui.gone("Office address")
        val saved = runBlocking { repo.businessDetails().first() }
        assertEquals("Timber Yard", saved.name)
        assertEquals("0301 7654321", saved.phone)
        assertEquals("12 Timber Market", saved.officeAddress)
        t.runOnIdle { router.push(Route.WarehouseDetail(warehouse.id)) }
        ui.see("Stock movements"); ui.shot("warehouse-header")
        t.onNodeWithContentDescription("Correct").performClick()
        t.runOnIdle { assertEquals(Route.StockCorrection(warehouse.id), router.current) }
    }

    /** The rate is optional: it can be left out, and taken away again. */
    @Test fun aWorkshopIsSavedWithoutARate() {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "workshop-rate")
        t.runOnIdle { router.push(Route.WorkshopForm("hamid")) }
        ui.see("Edit workshop")
        ui.type("Usual rate per munn", "")
        ui.shot("empty")
        ui.tap("Save")
        ui.gone("Edit workshop")
        assertEquals(null, runBlocking { repo.person("hamid").first() }!!.ratePerMunn)
        assertEquals(listOf(340L to null), runBlocking { repo.rateHistory("hamid").first() }.map { it.from to it.to })
    }

    @Test fun labourerShowsSeparateBalancesAndSharedActions() {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val router = Router(Route.Ledger("bashir"))
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "labourer-detail")
        ui.see("Bashir")
        ui.see("Wages to pay him")
        ui.see("Rs 1,410")
        ui.see("Advance left")
        ui.see("Rs 2,000")
        ui.see("Give advance")
        ui.see("Pay wages")
        ui.see("Wages earned")
        ui.shot("labourer")
        ui.tap("Jobs")
        ui.see("Wages earned")
        ui.gone("Advance given · cash")
        ui.tap("Ledger")
        t.onNodeWithContentDescription("More actions").performClick()
        ui.see("Call")
        ui.see("WhatsApp")
        ui.see("Share PDF")
        ui.see("Remind")
        ui.see("Edit")
        ui.shot("labourer-actions")
        ui.tap("Share PDF")
        ui.see("Share ledger PDF")
        ui.see("Balance after each line")
        ui.shot("ledger-share")
        t.onNodeWithContentDescription("Close").performClick()
        t.onNodeWithContentDescription("More actions").performClick()
        ui.tap("Remind")
        ui.see("Add reminder")
        t.onNodeWithContentDescription("Close").performClick()
        ui.gone("Add reminder")
    }

    @Test fun moreDestinationsAndWorkshopDetailUseSharedBottomNavigation() {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "workshop-navigation")
        ui.see("Total sawdust in stock")
        t.onNodeWithContentDescription("Home").assertIsSelected()
        t.onNodeWithContentDescription("Warehouses").assertDoesNotExist()
        t.onNodeWithContentDescription("Workshops").assertDoesNotExist()
        t.onNodeWithContentDescription("More").performClick()
        ui.see("Warehouses")
        ui.see("Workshops")
        ui.see("Day book")
        ui.see("Expenses")
        ui.see("People")
        ui.see("Settings")
        ui.shot("more")
        ui.tap("Workshops")
        ui.see("Hamid Furniture")
        // The chip; the rows below say the same word.
        t.onAllNodes(hasText("Settled") and hasClickAction()).onFirst().performClick()
        ui.see("Noor Wood Works")
        ui.gone("Ali Workshop")
        ui.tap("All")
        // The order: one tap sorts and closes. Cities are in the same menu, and stay open to choose more.
        ui.tapIcon("Sort by")
        t.onNode(hasText("Name") and hasClickAction()).assertIsSelected()
        ui.tap("Most advance left"); ui.gone("You owe most")
        ui.tapIcon("Sort by"); ui.shot("workshops-sort")
        t.onNode(hasText("Most advance left") and hasClickAction()).assertIsSelected()
        ui.tap("Lahore 1")
        // Beside the menu, which covers the middle of the page.
        t.onNodeWithContentDescription("Close").performTouchInput { click(bottomLeft + Offset(20f, -20f)) }
        ui.gone("You owe most")
        ui.see("Ali Workshop")
        ui.gone("Hamid Furniture")
        ui.tap("Ali Workshop")
        ui.see("Rs 37,737")
        ui.see("Rs 42,263")
        ui.see("Rs 80,000")
        ui.see("120.75 munn")
        ui.see("This month")
        ui.see("Rs 350")
        ui.see("Full ledger")
        t.onNodeWithContentDescription("More").assertIsSelected()
        ui.shot("workshop-detail")
        t.onNodeWithContentDescription("More actions").performClick()
        ui.see("Call")
        ui.see("WhatsApp")
        ui.see("Share PDF")
        ui.see("Remind")
        ui.see("Edit")
        ui.shot("workshop-actions")
        t.onNodeWithContentDescription("Close").performClick()
        ui.gone("Share PDF")
        ui.tap("Full ledger")
        ui.see("Ledger")
        t.runOnIdle { router.back() }
        t.onNodeWithContentDescription("More").performClick()
        ui.tap("Settings")
        ui.see("Dark mode")
        org.junit.Assert.assertTrue(t.onAllNodes(hasText("Warehouses") and hasClickAction()).fetchSemanticsNodes().isEmpty())
        t.onNodeWithContentDescription("More").performClick()
        ui.tap("People")
        ui.see("Buyers")
        t.onNodeWithContentDescription("More").assertIsSelected()
        t.onNodeWithContentDescription("Back").performClick()
        ui.tap("Day book"); t.onNodeWithContentDescription("Next day").assertExists(); t.onNodeWithContentDescription("Back").performClick()
        ui.tap("Expenses"); ui.see("Total expenses"); t.onNodeWithContentDescription("More").assertIsSelected()
        t.onNodeWithContentDescription("Trucks").performClick()
        ui.see("Total sale")
        t.onNodeWithContentDescription("Trucks").assertIsSelected()
        t.onNodeWithContentDescription("Stock").performClick()
        ui.see("Total cost")
        t.onNodeWithContentDescription("Stock").assertIsSelected()
        t.onNodeWithContentDescription("New entry").performClick()
        ui.see("Add new")
    }
}
