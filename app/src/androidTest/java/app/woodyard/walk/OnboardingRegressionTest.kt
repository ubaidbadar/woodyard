package app.woodyard.walk

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import app.woodyard.ui.theme.AppTheme
import app.woodyard.data.model.Warehouse
import app.woodyard.data.UserError
import app.woodyard.data.Landing
import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import app.woodyard.platform.PhotoFiles
import java.io.File
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestoreException
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import app.woodyard.data.AuthRepository
import app.woodyard.data.LoginId
import app.woodyard.data.model.Business
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.BusinessRepository
import app.woodyard.data.HomeSummary
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.PersonType
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingRegressionTest {
    @get:Rule val t = createComposeRule()

    @Before fun prepare() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @After fun resetLanguage() { AppLanguage.current = Language.English }

    @Test fun logoutCancelReloginAndDelayedBusinessList() {
        val repo = testRepository()
        runBlocking {
            repo.login("03001234567", "secret123", true)
            repo.openBusiness("b1")
        }
        val gate = CompletableDeferred<Unit>()
        val delayed = repo.withSlowLogin(gate)
        val router = Router(Route.More)
        t.setContent { WoodYardApp(Services(delayed, repo), router = router) }
        with(Ui(t, "session")) {
            see("Switch business")
            tap("Switch business")
            see("Choose business")
            t.onNodeWithContentDescription("Back").assertIsDisplayed()
            t.runOnIdle { router.back() }
            see("Switch business")
            tap("Log out")
            see("Log out?")
            val cancel = t.onAllNodesWithText("Cancel").fetchSemanticsNodes().last()
            val confirm = t.onAllNodesWithText("Log out").fetchSemanticsNodes().last()
            assertTrue(cancel.positionInRoot.y < confirm.positionInRoot.y)
            shot("logout-confirmation")
            tap("Cancel")
            gone("Log out?")
            see("Switch business")
            tap("Log out")
            see("Log out?")
            tap("Log out")
            see("Phone number")
            t.onNodeWithContentDescription("Back").assertDoesNotExist()
            type("Phone number", "03001234567")
            type("Password", "secret123")
            tap("Log in")
            // The login screen stays until the businesses are here: nobody is half logged in.
            see("Welcome back")
            gone("Choose business")
            assertEquals(null, repo.session.value)
            shot("waiting-for-businesses")
            gate.complete(Unit)
            see("Choose business"); see("WoodYard Traders")
            t.onNodeWithContentDescription("Back").assertDoesNotExist()
            tap("Log out")
            see("Log out?")
            tap("Cancel")
            tap("WoodYard Traders")
            gone("Choose business")
            assertEquals("b1", repo.business.value?.id)
        }
    }

    /** Holds a login as a slow network would: it ends only when the businesses are loaded. */
    private fun SampleRepository.withSlowLogin(gate: CompletableDeferred<Unit>): AuthRepository {
        val repo = this
        return object : AuthRepository by repo {
            override suspend fun login(login: String, password: String, stayLoggedIn: Boolean): Landing {
                gate.await()
                return repo.login(login, password, stayLoggedIn)
            }
        }
    }

    @Test fun ownerWithOneBusinessGoesFromLoginStraightToHome() {
        val repo = testRepository()
        runBlocking {
            repo.createAccount("Rehan", LoginId.phone("03017654321")!!, LoginId.email("rehan@example.com")!!, "secret123")
            repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
            repo.saveWarehouse(Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
            repo.finishSetup()
            repo.logout()
        }
        val router = Router(Route.Login)
        val visited = mutableListOf<Route>()
        t.setContent {
            LaunchedEffect(router) { snapshotFlow { router.screen }.collect { visited += it } }
            WoodYardApp(Services(repo, repo), router = router)
        }
        with(Ui(t, "login-to-home")) {
            type("Phone number", "03017654321")
            type("Password", "secret123")
            tap("Log in")
            see("Test Yard")
            shot("home")
        }
        assertEquals(listOf(Route.Login, Route.Home), visited)
        assertEquals("Test Yard", repo.business.value?.name)
    }

    @Test fun aLoginThatCannotLoadBusinessesStaysOnTheForm() {
        val repo = testRepository()
        val failing = object : AuthRepository by repo {
            override suspend fun login(login: String, password: String, stayLoggedIn: Boolean): Landing =
                throw UserError("Could not load businesses. Try again.")
        }
        val router = Router(Route.Login)
        t.setContent { WoodYardApp(Services(failing, repo), router = router) }
        with(Ui(t, "login-failure")) {
            type("Phone number", "03001234567")
            type("Password", "secret123")
            tap("Log in")
            see("Could not load businesses. Try again.")
            assertEquals(Route.Login, router.screen)
        }
    }

    /** The app was closed before the first business was made: the logo, then setup. No list, no placeholders. */
    @Test fun openingWithoutABusinessShowsTheLogoThenSetup() {
        val repo = testRepository()
        runBlocking { repo.signInWithGoogle("new") }
        val gate = CompletableDeferred<Unit>()
        val delayed = object : AuthRepository by repo {
            override fun businesses(): Flow<List<Business>> = flow {
                gate.await()
                emitAll(repo.businesses())
            }
        }
        val router = Router(Route.ChooseBusiness)
        t.setContent { WoodYardApp(Services(delayed, repo), router = router) }
        with(Ui(t, "opening")) {
            t.waitUntil(5_000) { t.onAllNodesWithTag("opening").fetchSemanticsNodes().isNotEmpty() }
            gone("Choose business")
            shot("logo")
            gate.complete(Unit)
            see("Set up your business")
            assertEquals(Route.SetUpBusiness, router.root)
        }
    }

    @Test fun accountWithoutBusinessesReturnsToFirstSetupAfterLogin() {
        val repo = testRepository()
        runBlocking {
            repo.createAccount("New Owner", LoginId.phone("03017654321")!!, LoginId.email("rehan@example.com")!!, "secret123")
            repo.logout()
        }
        val gate = CompletableDeferred<Unit>()
        val delayed = repo.withSlowLogin(gate)
        val visited = mutableListOf<Route>()
        val router = Router(Route.Login)
        t.setContent {
            LaunchedEffect(router) { snapshotFlow { router.screen }.collect { visited += it } }
            WoodYardApp(Services(delayed, repo), router = router)
        }
        with(Ui(t, "empty-business-login")) {
            type("Phone number", "03017654321")
            type("Password", "secret123")
            tap("Log in")
            see("Welcome back")
            assertEquals(null, repo.session.value)
            gate.complete(Unit)
            see("Set up your business")
            assertEquals(listOf(Route.Login, Route.SetUpBusiness), visited)
            t.waitForIdle()
            t.onNodeWithContentDescription("Back").assertDoesNotExist()
            t.onNodeWithText("Back", substring = false).assertDoesNotExist()
            val title = t.onNodeWithText("Set up your business").fetchSemanticsNode().boundsInRoot
            val logout = t.onNodeWithText("Log out").fetchSemanticsNode().boundsInRoot
            assertTrue(logout.left >= title.right)
            assertTrue(logout.top < title.bottom && logout.bottom > title.top)
            assertEquals(Route.SetUpBusiness, router.root)
            assertFalse(router.canGoBack)
            plainHeader(); gone("\u0627\u0631\u062f\u0648")
            shot("first-business-header")
            tap("Log out")
            see("Log out?")
            tap("Cancel")
            gone("Log out?")
            see("Set up your business")
        }
    }

    /** The green top belongs to the sign-in pages only: setup and the business list look like the app itself. */
    private fun plainHeader() = t.runOnIdle { assertEquals("Green tops on this page", 0, AppTheme.greenTops) }

    @Test fun ownerSwitchesToStaffBusinessButCannotCreateAnother() {
        val repo = testRepository()
        runBlocking {
            repo.login("03001234567", "secret123", true)
            repo.openBusiness("b1")
        }
        val router = Router(Route.More)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        with(Ui(t, "one-business")) {
            tap("Switch business")
            see("Choose business")
            see("Rehan and Sons Wood")
            gone("Create a new business")
            gone("Log out")
            plainHeader()
            shot("owner-picker")
            t.onNodeWithContentDescription("Back").performClick()
            see("Switch business")
            assertEquals("b1", repo.business.value?.id)
            assertEquals(Route.More, router.root)
        }
    }

    @Test fun onlyBusinessOpensWithoutAPicker() {
        val repo = testRepository()
        runBlocking {
            repo.newYard()
        }
        val router = Router(Route.ChooseBusiness)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        with(Ui(t, "single-business")) {
            see("Where do you keep the sawdust?")
            t.runOnIdle { router.reset(Route.More) }
            see("Test Yard")
            gone("Switch business")
        }
    }

    @Test fun setupFailureUsesFriendlyNoticeWithRoomAboveStartAndCanRetry() {
        val repo = testRepository()
        runBlocking { repo.signInWithGoogle("new") }
        var attempt = 0
        val failing = object : AuthRepository by repo {
            override suspend fun createBusiness(details: NewBusiness) {
                if (++attempt == 1) throw FirebaseFirestoreException(
                    "NOT_FOUND: No document to update: projects/example/databases/(default)/documents/users/sample",
                    FirebaseFirestoreException.Code.NOT_FOUND,
                )
                repo.createBusiness(details)
            }
        }
        t.setContent { WoodYardApp(Services(failing, repo), router = Router(Route.SetUpBusiness)) }
        with(Ui(t, "setup-error-retry")) {
            type("Business name", "Test Yard")
            officeDetails()
            tap("Next")
            see("Some information is missing. Try again.")
            gone("NOT_FOUND")
            gone("projects/example")
            val messageBottom = t.onNodeWithText("Some information is missing. Try again.")
                .fetchSemanticsNode().boundsInRoot.bottom
            val buttonTop = t.onNodeWithText("Next").fetchSemanticsNode().boundsInRoot.top
            assertTrue(buttonTop - messageBottom >= with(t.density) { 12.dp.toPx() })
            assertEquals(null, repo.business.value)
            shot("friendly-error")
            tap("Next")
            firstWarehouse()
            assertEquals("Test Yard", repo.business.value?.name)
            assertEquals("Main warehouse", runBlocking { repo.warehouses().first().single().name })
        }
    }

    @Test fun optionalBusinessLogoCanBeReplacedRemovedAndSaved() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PhotoFiles.init(context)
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val image = File(dir, "business-logo.png")
        val source = Bitmap.createBitmap(768, 384, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.TRANSPARENT)
        source.setPixel(384, 192, Color.BLUE)
        image.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
        source.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", image)
        val badUri = FileProvider.getUriForFile(context, "${context.packageName}.photos", File(dir, "missing-logo.png"))
        var choice = badUri
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
                ) {
                    check(contract is ActivityResultContracts.PickVisualMedia)
                    dispatchResult(requestCode, choice)
                }
            }
        }
        val repo = testRepository()
        runBlocking { repo.signInWithGoogle("new") }
        val router = Router(Route.SetUpBusiness)
        t.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                WoodYardApp(Services(repo, repo), router = router)
            }
        }
        with(Ui(t, "business-logo")) {
            see("Add logo")
            val logoNode = t.onNodeWithTag("photo-field")
            logoNode.assertIsDisplayed()
            val tile = logoNode.fetchSemanticsNode()
            val name = t.onNodeWithContentDescription("Business name", useUnmergedTree = true).fetchSemanticsNode()
            assertTrue("Logo is before the business name", tile.positionInRoot.y + tile.size.height <= name.positionInRoot.y)
            assertTrue("Logo is in the middle of the form", kotlin.math.abs(tile.positionInRoot.x + tile.size.width / 2f -
                name.positionInRoot.x - name.size.width / 2f) < 3f)
            shot("logo")
            fun openLogo() {
                logoNode.performScrollTo().performClick()
                see("Business logo (optional)")
                see("Take photo")
                see("Choose from gallery")
            }
            fun expectLogoAction(action: String) {
                t.waitUntil(8000) { t.onAllNodes(hasTestTag("photo-field") and hasText(action)).fetchSemanticsNodes().isNotEmpty() }
            }
            openLogo()
            tap("Choose from gallery")
            see("Could not read the logo. Choose it again.")
            choice = uri
            openLogo()
            tap("Choose from gallery")
            see("Use photo")
            shot("crop-logo")
            tap("Cancel")
            gone("Use photo")
            expectLogoAction("Add logo")
            fun usePhoto() {
                see("Use photo")
                tap("Use photo")
                gone("Use photo")
            }
            openLogo()
            tap("Choose from gallery")
            usePhoto()
            expectLogoAction("Change logo")
            gone("Could not read the logo. Choose it again.")
            openLogo()
            tap("Remove logo")
            expectLogoAction("Add logo")
            gone("Remove logo")
            openLogo()
            tap("Choose from gallery")
            usePhoto()
            expectLogoAction("Change logo")
            openLogo()
            see("Remove logo")
            tap("Choose from gallery")
            usePhoto()
            expectLogoAction("Change logo")
            shot("selected-logo")
            val nameTop = t.onNodeWithContentDescription("Business name", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
            val phoneTop = t.onNodeWithContentDescription("Phone", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
            assertTrue("Phone comes after the business name", nameTop < phoneTop)
            type("Business name", "Logo Yard")
            officeDetails()
            tap("Next")
            firstWarehouse()
            gone("Set up your business")
            val business = checkNotNull(repo.business.value)
            val id = checkNotNull(business.logoPhotoId)
            val bytes = checkNotNull(PhotoFiles.read(id))
            val restored = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            // 768 x 384 picture: the middle square (384) is shrunk to 300.
            assertEquals(300, restored.width)
            assertEquals(300, restored.height)
            val header = String(bytes, 0, 16, Charsets.ISO_8859_1)
            if (android.os.Build.VERSION.SDK_INT >= 30) assertTrue("Saved as WebP", "WEBP" in header)
            assertEquals(0, Color.alpha(restored.getPixel(0, 0)))
            restored.recycle()
            assertEquals(id, runBlocking { repo.businesses().first().single { it.id == business.id }.logoPhotoId })
            t.runOnIdle { router.push(Route.ChooseBusiness) }
            see("Logo Yard")
            shot("logo-in-business-chooser")
        }
        image.delete()
    }

    @Test fun googleSetupWaitsForSummaryAndWorkshopAdvanceIsSaved() {
        val repo = testRepository()
        runBlocking { repo.signInWithGoogle("new") }
        val gate = CompletableDeferred<Unit>()
        val delayed = object : BusinessRepository by repo {
            override fun home(): Flow<HomeSummary> = flow {
                gate.await()
                emitAll(repo.home())
            }
        }
        val router = Router(Route.SetUpBusiness)
        t.setContent { WoodYardApp(Services(repo, delayed), router = router) }
        val ui = Ui(t, "onboarding-regressions")
        with(ui) {
            type("Business name", "Test Yard")
            officeDetails()
            tap("Next")
            t.waitUntil(8_000) { repo.business.value != null }
            t.waitForIdle()
            // While Home's first data is slow, step 1 stays with its turning button: no Home, not even a loading one.
            see("Set up your business"); assertEquals(Route.SetUpBusiness, router.root)
            gone("Total sawdust in stock"); gone("Sawdust in ")
            t.onNodeWithContentDescription("Loading").assertDoesNotExist()
            gate.complete(Unit)
            see("Who works for you?")
            gone("Set up your business")
            see("Test Yard"); plainHeader()
            t.onNodeWithContentDescription("From contacts").assertIsDisplayed()
            shot("labourers")
            // "Add" empties the form for the next one and keeps the wage.
            type("Name", "Bashir")
            type("Phone", "0300 5550101")
            type("Wage per munn", "20")
            tapIcon("Add labourer")
            see("Bashir")
            gone("Skip")
            shot("labourer-added")
            // "Next" also saves what is typed but not added.
            type("Name", "Bilal")
            tap("Next")
            see("Where do you keep the sawdust?")
            type("Warehouse name", "Main warehouse")
            type("Stock now", "200")
            // The person in charge is picked from the labourers just added; the owner is the start value.
            tap("You (owner)")
            tap("Bashir")
            shot("warehouse")
            tapIcon("Add warehouse")
            see("200 munn")
            shot("warehouses")
            tap("Next")
            see("Which workshops do you buy from?")
            type("Workshop name (English)", "Ali Workshop")
            type("Rate per munn", "400")
            type("Advance given now", "50000")
            tapIcon("Add workshop")
            see("Lahore · Rs 400 per munn · Rs 50,000")
            shot("workshops")
            // The advance is an entry already, but the owner is still asked for more workshops.
            tap("Ali Workshop")
            see("Edit workshop")
            tap("Lahore")
            searchCity("Kasur")
            see("Kasur")
            tap("More details (optional)")
            type("Owner name", "Ali", touch = true)
            type("Workshop address", "Main road", touch = true)
            tap("Done")
            gone("Workshop address")
            tap("Save")
            gone("Edit workshop")
            see("Which workshops do you buy from?")
            tap("Finish")
            see("You are ready.")
            see("Sawdust in Main warehouse")
            shot("ready")
        }
        val labour = runBlocking { repo.people().first().filter { PersonType.Labourer in it.types } }
        assertEquals(setOf("Bashir", "Bilal"), labour.map { it.name }.toSet())
        assertEquals(setOf(20L), labour.map { it.ratePerMunn }.toSet())
        val warehouse = runBlocking { repo.warehouses().first().single() }
        assertEquals("Lahore", warehouse.city)
        assertEquals(200 * 40.0, warehouse.stockKg, 0.0)
        assertEquals("Bashir", warehouse.inCharge)
        val saved = runBlocking { repo.people().first().single { it.type == PersonType.Workshop } }
        assertEquals("Kasur", saved.city)
        assertEquals("Ali", saved.fatherName)
        assertEquals("Main road", saved.area)
        assertEquals(400L, saved.ratePerMunn)
        assertEquals(50_000L, saved.balance)
        assertEquals(50_000L, saved.advanceGiven)
        assertEquals(-50_000L, runBlocking { repo.home().first().cashInHand })
        val entry = runBlocking { repo.entries().first().single() }
        assertEquals(EntryKind.Advance, entry.kind)
        assertEquals(-50_000L, entry.amount)
        assertEquals(50_000L, runBlocking { repo.ledger(saved.id).first().single().change })
    }

    @Test fun warehouseCannotBeSkippedAndLabourCanBeAddedThere() {
        val repo = testRepository()
        runBlocking {
            repo.signInWithGoogle("new")
            repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
        }
        t.setContent { WoodYardApp(Services(repo, repo), router = Router(Route.Home)) }
        with(Ui(t, "warehouse-needed")) {
            see("Who works for you?")
            tap("Skip")
            see("Where do you keep the sawdust?")
            gone("Skip")
            tap("Next")
            see("Where do you keep the sawdust?")
            type("Warehouse name", "Main warehouse")
            tap("You (owner)")
            tap("New labourer")
            type("Name", "Karim")
            type("Wage per munn", "25")
            shot("labourer-in-list")
            tap("Add labourer")
            gone("Wage per munn")
            // Karim is chosen and the sheet has closed, with what was typed for the warehouse still there.
            gone("New labourer")
            see("Karim")
            tap("Next")
            see("Which workshops do you buy from?")
            tap("Skip")
            see("You are ready.")
        }
        val warehouse = runBlocking { repo.warehouses().first().single() }
        assertEquals("Main warehouse", warehouse.name)
        assertEquals("Karim", warehouse.inCharge)
        assertEquals(25L, runBlocking { repo.people().first().single().ratePerMunn })
    }

    @Test fun skipRemainingSetupWithoutRecordingMoneyOrStock() {
        val repo = testRepository()
        runBlocking {
            repo.newYard()
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "skip-onboarding")
        with(ui) {
            // Something is added in this step, so it goes on with Next; an empty step can be skipped.
            see("Where do you keep the sawdust?")
            see("Test Yard")
            see("Main warehouse")
            gone("Skip")
            tap("Next")
            see("Which workshops do you buy from?")
            tap("Skip")
            see("Sawdust in Main warehouse")
            gone("Which workshops do you buy from?")
            t.runOnIdle { router.push(Route.Settings) }
            see("Dark mode")
            t.runOnIdle { router.back() }
            see("Sawdust in Main warehouse")
        }
        assertTrue(runBlocking { repo.home().first().setupDone })
        assertEquals(0L, runBlocking { repo.home().first().cashInHand })
        assertEquals(0, runBlocking { repo.entries().first().size })
        assertEquals(0.0, runBlocking { repo.warehouses().first().single().stockKg }, 0.0)
    }

    @Test fun setupOpensAgainOnTheLastStepWithSomethingInIt() {
        val repo = testRepository()
        runBlocking {
            repo.newYard()
            repo.savePerson(app.woodyard.data.model.Person("", "Ali Workshop", PersonType.Workshop, "Lahore"),
                setOf(PersonType.Workshop), 0L)
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        with(Ui(t, "setup-goes-on")) {
            see("Which workshops do you buy from?")
            see("Ali Workshop")
            t.onNodeWithContentDescription("Back").performClick()
            see("Where do you keep the sawdust?")
            tap("Next")
            see("Which workshops do you buy from?")
            tap("Finish")
            see("Sawdust in Main warehouse")
        }
        assertTrue(runBlocking { repo.home().first().setupDone })
        assertEquals(0, runBlocking { repo.entries().first().size })
    }

    @Test fun signOutWhileOnProtectedScreenReturnsToLogin() {
        val repo = testRepository()
        runBlocking {
            repo.newYard()
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        with(Ui(t, "revoked-session")) {
            see("Where do you keep the sawdust?")
            t.runOnIdle { router.push(Route.Settings) }
            see("Dark mode")
            runBlocking { repo.logout() }
            see("Log in")
            gone("Dark mode")
        }
        assertEquals(Route.Login, router.root)
    }


    /** A new owner in the middle of setup: a business and one warehouse. */
    private suspend fun SampleRepository.newYard() {
        signInWithGoogle("new")
        createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
        saveWarehouse(app.woodyard.data.model.Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
    }

    private fun Ui.officeDetails() {
        pickCity("Lahore")
        type("Office address", "12 Timber Market")
    }

    /** Skips labourers and adds a warehouse, which leaves the owner on the workshops step. */
    private fun Ui.firstWarehouse() {
        see("Who works for you?")
        tap("Skip")
        see("Where do you keep the sawdust?")
        type("Warehouse name", "Main warehouse")
        tap("Next")
        see("Which workshops do you buy from?")
    }
}
