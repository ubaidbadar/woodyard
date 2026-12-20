package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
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

    @Test fun moreDestinationsAndWorkshopDetailUseSharedBottomNavigation() {
        val repo = SampleRepository()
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
        ui.see("People")
        ui.see("Reports")
        ui.see("Settings")
        ui.shot("more")
        ui.tap("Workshops")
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
        ui.tap("Full ledger")
        ui.see("Ledger")
        t.runOnIdle { router.back() }
        t.onNodeWithContentDescription("More").performClick()
        ui.tap("Settings")
        ui.see("Dark mode")
        org.junit.Assert.assertTrue(t.onAllNodes(hasText("Warehouses") and hasClickAction()).fetchSemanticsNodes().isEmpty())
        t.onNodeWithContentDescription("Entries").performClick()
        ui.see("Day book")
        t.onNodeWithContentDescription("Entries").assertIsSelected()
        t.onNodeWithContentDescription("New entry").performClick()
        ui.see("Add new")
    }
}
