package app.woodyard.walk

import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.components.InkRow
import app.woodyard.ui.components.IconButton
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.ListRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.data.model.Warehouse
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.model.PersonType
import app.woodyard.data.sample.SampleRepository
import app.woodyard.ui.theme.AppTheme
import app.woodyard.ui.theme.ThemeMode
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.lineBelow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The parts every screen shares, and the pages whose long lists only draw what is on screen. */
@RunWith(AndroidJUnit4::class)
class SharedPartsTest {
    @get:Rule val t = createComposeRule()

    @Before fun english() { AppLanguage.current = Language.English }

    /** Taking one row away leaves the rows that stay as they are; only a row that becomes the last one is drawn again. */
    @Test fun removingARowDoesNotRedrawTheOthers() {
        var list by mutableStateOf(listOf("a", "b", "c", "d"))
        val drawn = mutableListOf<String>()
        t.setContent { Rows(list, { it }) { item, last -> Drawn(item, last) { drawn += it } } }
        t.runOnIdle { assertEquals(listOf("a", "b", "c", "d"), drawn.sorted()); drawn.clear(); list = listOf("b", "c", "d") }
        t.runOnIdle { assertEquals(emptyList<String>(), drawn); list = listOf("b", "c") }
        t.runOnIdle { assertEquals(listOf("c"), drawn) }
    }

    /** Whatever stands in a header, what is seen ends in line with the cards and stands 20 dp apart; in Urdu the same the other way round. */
    @Test fun iconsLineUpWithTheCards() {
        var urdu by mutableStateOf(false)
        t.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (urdu) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Row(Modifier.width(300.dp).testTag("page")) {
                    Box(Modifier.weight(1f))
                    InkRow { IconButton(WyIcons.Search, "Search", {}); IconButton(WyIcons.Plus, "Add", {}) }
                }
            }
        }
        // A plus is drawn from 4 to 20 of its box of 24, a search from 3 to 21; each box is 22 dp in a tap area of 44.
        val (plus, search) = (11 + 22 * 4 / 24f) to (11 + 22 * 3 / 24f)
        fun box(name: String) = t.onNodeWithContentDescription(name).getUnclippedBoundsInRoot().let { it.left.value to it.right.value }
        val page = t.onNodeWithTag("page").getUnclippedBoundsInRoot()
        assertEquals(page.right.value, box("Add").second - plus, 1f)
        assertEquals(20f, box("Add").first + plus - (box("Search").second - search), 1f)
        t.runOnIdle { urdu = true }
        val left = t.onNodeWithTag("page").getUnclippedBoundsInRoot().left.value
        assertEquals(left, box("Add").first + plus, 1f)
        assertEquals(20f, box("Search").first + search - (box("Add").second - plus), 1f)
    }

    /** The back arrow is drawn 16 dp from the side on every screen, like the cards. */
    @Test fun everyHeaderStartsInLineWithTheCards() {
        val repo = testRepository()
        val router = Router(Route.Home)
        runBlocking { repo.login("0300 1234567", "secret123", true); repo.openBusiness(repo.businesses().first().first().id) }
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val drawnAt = 11 + 22 * 7 / 24f
        listOf(
            Route.StockIn(), Route.SendTruck(), Route.Payment(null, true), Route.Workshops, Route.People, Route.Warehouses, Route.Expenses, Route.DayBook,
            Route.Settings, Route.WorkshopDetail("ali"), Route.Ledger("madina"), Route.PersonForm(), Route.Search,
        ).forEach { route ->
            t.runOnIdle { router.reset(Route.Home); router.push(route) }
            t.waitUntil(8_000) { t.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Back"))).fetchSemanticsNodes().size == 1 }
            t.waitForIdle()
            assertEquals("$route", 16f, t.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot().left.value + drawnAt, 1f)
        }
        // It stands at the middle of the title, also when there is a line under it.
        t.runOnIdle { router.reset(Route.Home); router.push(Route.WorkshopDetail("ali")) }
        t.waitUntil(8_000) { t.onAllNodes(hasText("Ali Workshop")).fetchSemanticsNodes().isNotEmpty() }
        val title = t.onAllNodes(hasText("Ali Workshop")).fetchSemanticsNodes().minBy { it.boundsInRoot.top }.boundsInRoot
        val back = t.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot
        assertEquals(title.center.y, back.center.y, 3f)
    }

    /** A row like the app's own: a component, told what it shows. */
    @Composable
    private fun Drawn(item: String, last: Boolean, onDrawn: (String) -> Unit) {
        val name = if (last) item.trim() else item
        SideEffect { onDrawn(name) }
    }

    /** The name, the details and the amount, not only the name. */
    @Test fun aCancelledEntryIsCrossedOutWhole() {
        t.setContent {
            ListRow("Expense", subtitle = "Diesel", cancelled = true, trailing = { Text("Rs 500") })
            ListRow("Truck", last = true)
        }
        fun line(text: String): TextDecoration? {
            val found = mutableListOf<TextLayoutResult>()
            t.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(found)
            return found.first().layoutInput.style.textDecoration
        }
        listOf("Expense", "Diesel", "Rs 500").forEach { assertEquals(it, TextDecoration.LineThrough, line(it)) }
        assertTrue(line("Truck") != TextDecoration.LineThrough)
    }

    /** The drawn line takes the same room as the box it replaced. */
    @Test fun aLineTakesOneDp() {
        t.setContent { Box(Modifier.testTag("row").fillMaxWidth().lineBelow().height(40.dp)) }
        assertEquals(41f, t.onNodeWithTag("row").getUnclippedBoundsInRoot().height.value, 0.6f)
    }

    private fun open(route: (SampleRepository) -> Route, name: String): Ui {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        t.setContent { WoodYardApp(Services(repo, repo), router = Router(route(repo))) }
        return Ui(t, name)
    }

    /** The last line can be scrolled clear of the bottom bar, whose round corners show the page behind it. */
    private fun clearOfBar(text: String) {
        t.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(text, substring = true))
        t.waitForIdle()
        val row = t.onAllNodes(hasText(text, substring = true)).onLast().getUnclippedBoundsInRoot()
        val bar = t.onNodeWithTag("bottom-bar", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("'$text' ends at ${row.bottom}, the bar starts at ${bar.top}", row.bottom <= bar.top)
    }

    @Test fun aBuyersLedgerScrollsAndKeepsItsTabs() {
        val ui = open({ repo -> Route.Ledger(runBlocking { repo.people().first() }.first { it.type == PersonType.Buyer && it.balance > 0 }.id) }, "buyer-ledger")
        ui.see("They owe you"); ui.shot("top")
        ui.choose("Trucks"); ui.gone("Opening balance")
        ui.choose("Details"); ui.see("Phone"); ui.shot("details")
        ui.choose("Ledger"); clearOfBar("Opening balance"); ui.shot("end")
    }

    /** The search icon puts the field in place of the title; back brings the title and the whole list again. */
    @Test fun searchOpensInTheTopBar() {
        val ui = open({ Route.People }, "search-in-bar")
        ui.see("Al-Madina Bricks"); ui.shot("closed")
        ui.tapIcon("Search"); ui.gone("People"); ui.typeAmount("jave"); ui.see("Javed"); ui.gone("Al-Madina Bricks"); ui.shot("open")
        ui.tapIcon("Back"); ui.see("People"); ui.see("Al-Madina Bricks")
    }

    @Test fun changeHistoryFiltersAndEndsWithItsNote() {
        val ui = open({ Route.ChangeLog }, "change-history")
        ui.see("Stock in \u00b7 Ali Workshop"); ui.shot("all")
        ui.choose("Cancelled"); ui.gone("Stock in \u00b7 Ali Workshop"); ui.see("entered twice"); ui.see("Nothing is ever really deleted")
        ui.shot("cancelled")
    }

    @Test fun slipsFilterInALazyPage() {
        val ui = open({ Route.Slips }, "slips")
        ui.see("Weighbridge slip"); ui.shot("all")
        ui.choose("Receipts"); ui.shot("receipts")
    }

    @Test fun trucksWarehousesAndBalancesUseTheSameCards() {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val router = Router(Route.Balances(BalanceTab.ToTake))
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "shared-cards")
        ui.see("Still to take"); ui.shot("balances")
        ui.choose("Advance"); ui.see("Cut from wages"); ui.shot("balances-advance"); ui.choose("To give"); ui.see("Who to pay"); ui.shot("balances-give")
        listOf(Route.TruckList to "Total sale", Route.Warehouses to "All warehouses", Route.Workshops to "Bills this month", Route.Expenses to "Total expenses").forEach { (route, text) ->
            t.runOnIdle { router.push(route) }
            ui.see(text); ui.shot(text.lowercase().replace(' ', '-'))
        }
    }

    /** Every form that takes slips or bills has the same camera beside its label. */
    @Test fun everyFormAddsPhotosTheSameWay() {
        val repo = testRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val warehouse = runBlocking { repo.warehouses().first().first().id }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "photos")
        listOf(
            Route.Expense to "Add bill photo", Route.MoveStock(warehouse) to "Add photo",
            Route.StockCorrection(warehouse) to "Add photo of weighing", Route.SendTruck() to "Add slip photo", Route.Payment() to "Add receipt photo",
        ).forEach { (route, camera) ->
            t.runOnIdle { router.push(route) }
            ui.tapIcon(camera); ui.see("Choose from gallery"); ui.tapIcon("Close"); ui.gone("Choose from gallery")
            ui.shot(camera.lowercase().replace(' ', '-'))
        }
    }

    /** Settings lists are added to from the plus in the top bar, and staff are found in one place. */
    @Test fun settingsAddFromTheTopBarInTheDark() {
        AppTheme.mode = ThemeMode.Dark
        try {
            val repo = testRepository()
            runBlocking {
                repo.login("0300 1234567", "secret123", true)
                repo.openBusiness(repo.businesses().first().first().id)
            }
            val router = Router(Route.More)
            t.setContent { WoodYardApp(Services(repo, repo), router = router) }
            val ui = Ui(t, "settings-dark")
            t.runOnIdle { router.push(Route.Settings) }; ui.see("Dark mode"); ui.shot("settings")
            listOf(
                Triple(Route.Units, "Add unit", "How many kg in one"), Triple(Route.Cities, "Add city", "City name (English)"),
                Triple(Route.ExpenseTypes, "New type", "Name"), Triple(Route.Staff, "Add staff", "Password for them"),
            ).forEach { (route, add, field) ->
                t.runOnIdle { router.push(route) }
                ui.shot("list-" + add.lowercase().replace(' ', '-')); ui.tapIcon(add); ui.see(field); ui.shot(add.lowercase().replace(' ', '-'))
                t.runOnIdle { router.reset(Route.More) }
            }
            t.runOnIdle { router.push(Route.Backup) }; ui.see("Last backup"); ui.shot("backup"); ui.tapIcon("Back up now")
            t.runOnIdle { router.push(Route.Account) }; ui.see("Change password"); ui.gone("Staff and permissions"); ui.shot("account")
        } finally { AppTheme.mode = ThemeMode.System }
    }

    /** "No people yet" and the like stand in the middle of what is left of the page, on lazy pages and on scrolling ones. */
    /** Under the dots, in line with the cards, and as narrow as its words. */
    @Test fun aMenuOpensUnderItsButton() {
        with(open({ Route.WorkshopDetail("ali") }, "menu")) {
            tapIcon("More actions"); shot("open")
            val page = t.onRoot().getUnclippedBoundsInRoot()
            val dots = t.onNodeWithContentDescription("More actions").getUnclippedBoundsInRoot()
            val menu = t.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).getUnclippedBoundsInRoot()
            assertEquals(16f, (page.right - menu.right).value, 1f)
            assertEquals(8f, (menu.top - dots.bottom).value, 1f)
            assertTrue("It is ${menu.right - menu.left} wide", menu.right - menu.left in 150.dp..200.dp)
        }
    }

    @Test fun emptyMessagesStandInTheMiddle() {
        val repo = testRepository()
        runBlocking {
            repo.signInWithGoogle("new")
            repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
            repo.saveWarehouse(Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
            repo.finishSetup()
        }
        val router = Router(Route.More)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "empty")
        val page = t.onRoot().getUnclippedBoundsInRoot()
        // The last thing above each message, by its words.
        listOf(
            Triple(Route.People, "No people yet", "People"), Triple(Route.Workshops, "No workshop yet", "0 workshops"),
            Triple(Route.DayBook, "No entries", "Money out"), Triple(Route.Reminders, "No reminders", "Wages"),
        ).forEach { (route, title, above) ->
            t.runOnIdle { router.push(route) }
            ui.see(title); ui.see(above); ui.shot(title.lowercase().replace(' ', '-'))
            val part = t.onNodeWithTag("empty-state").getUnclippedBoundsInRoot()
            val words = t.onNodeWithText(title).getUnclippedBoundsInRoot()
            val top = t.onAllNodes(hasText(above, substring = true)).onLast().getUnclippedBoundsInRoot().bottom
            assertTrue("$title starts at ${part.top}, right under $top", part.top >= top && part.top - top < 130.dp)
            assertTrue("$title ends at ${part.bottom} of ${page.bottom}", page.bottom - part.bottom < 170.dp && part.bottom <= page.bottom)
            assertEquals(title, (part.top + part.bottom).value / 2, words.top.value + 10f, 40f)
            t.runOnIdle { router.reset(Route.More) }
            ui.gone(title)
        }
    }
}
