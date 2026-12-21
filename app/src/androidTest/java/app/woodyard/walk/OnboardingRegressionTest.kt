package app.woodyard.walk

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
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import app.woodyard.data.AuthRepository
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
        val repo = SampleRepository()
        runBlocking {
            repo.login("03001234567", "secret123", true)
            repo.openBusiness("b1")
        }
        val gate = CompletableDeferred<Unit>()
        var slow = false
        val delayed = object : AuthRepository by repo {
            override fun businesses(): Flow<List<Business>> = flow {
                if (slow) gate.await()
                emitAll(repo.businesses())
            }
        }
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
            slow = true
            tap("Log out")
            see("Phone number")
            t.onNodeWithContentDescription("Back").assertDoesNotExist()
            type("Phone number", "03001234567")
            type("Password", "secret123")
            tap("Log in")
            see("Choose business")
            t.onNodeWithTag("business-loading").assertIsDisplayed()
            t.onNodeWithContentDescription("Back").assertDoesNotExist()
            gone("Create a new business")
            shot("waiting-for-businesses")
            tap("Log out")
            see("Log out?")
            tap("Cancel")
            gate.complete(Unit)
            see("WoodYard Traders")
            t.onNodeWithTag("business-loading").assertDoesNotExist()
            tap("WoodYard Traders")
            gone("Choose business")
            assertEquals("b1", repo.business.value?.id)
        }
    }

    @Test fun accountWithoutBusinessesReturnsToFirstSetupAfterLogin() {
        val repo = SampleRepository()
        runBlocking {
            repo.createAccount("New Owner", "03017654321", null, "secret123")
            repo.logout()
        }
        val gate = CompletableDeferred<Unit>()
        val delayed = object : AuthRepository by repo {
            override fun businesses(): Flow<List<Business>> = flow {
                gate.await()
                emitAll(repo.businesses())
            }
        }
        val router = Router(Route.Login)
        t.setContent { WoodYardApp(Services(delayed, repo), router = router) }
        with(Ui(t, "empty-business-login")) {
            type("Phone number", "03017654321")
            type("Password", "secret123")
            tap("Log in")
            see("Choose business")
            t.onNodeWithTag("business-loading").assertIsDisplayed()
            gone("Create a new business")
            gate.complete(Unit)
            see("Set up your business")
            gone("Choose business")
            t.waitForIdle()
            t.onNodeWithContentDescription("Back").assertDoesNotExist()
            t.onNodeWithText("Back", substring = false).assertDoesNotExist()
            val title = t.onNodeWithText("Set up your business").fetchSemanticsNode().boundsInRoot
            val logout = t.onNodeWithText("Log out").fetchSemanticsNode().boundsInRoot
            assertTrue(logout.left >= title.right)
            assertTrue(logout.top < title.bottom && logout.bottom > title.top)
            assertEquals(Route.SetUpBusiness, router.root)
            assertFalse(router.canGoBack)
            shot("first-business-header")
            tap("Log out")
            see("Log out?")
            tap("Cancel")
            gone("Log out?")
            see("Set up your business")
        }
    }

    @Test fun ownerSwitchesToStaffBusinessButCannotCreateAnother() {
        val repo = SampleRepository()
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
            shot("owner-picker")
            t.onNodeWithContentDescription("Back").performClick()
            see("Switch business")
            assertEquals("b1", repo.business.value?.id)
            assertEquals(Route.More, router.root)
        }
    }

    @Test fun onlyBusinessOpensWithoutAPicker() {
        val repo = SampleRepository()
        runBlocking {
            repo.newYard()
        }
        val router = Router(Route.ChooseBusiness)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        with(Ui(t, "single-business")) {
            see("Let us get started")
            t.runOnIdle { router.reset(Route.More) }
            see("Test Yard")
            gone("Switch business")
        }
    }

    @Test fun setupFailureUsesFriendlyNoticeWithRoomAboveStartAndCanRetry() {
        val repo = SampleRepository()
        runBlocking { repo.signInWithGoogle("new") }
        var attempt = 0
        val failing = object : AuthRepository by repo {
            override suspend fun setPhone(phone: String) {
                if (++attempt == 1) throw FirebaseFirestoreException(
                    "NOT_FOUND: No document to update: projects/example/databases/(default)/documents/users/sample",
                    FirebaseFirestoreException.Code.NOT_FOUND,
                )
                repo.setPhone(phone)
            }
        }
        t.setContent { WoodYardApp(Services(failing, repo), router = Router(Route.SetUpBusiness)) }
        with(Ui(t, "setup-error-retry")) {
            type("Your phone number", "0301 7654321")
            type("Business name", "Test Yard")
            officeDetails()
            tap("Next")
            see("Could not save")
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
            see("Let us get started")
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
        val repo = SampleRepository()
        runBlocking { repo.signInWithGoogle("new") }
        val router = Router(Route.SetUpBusiness)
        t.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                WoodYardApp(Services(repo, repo), router = router)
            }
        }
        with(Ui(t, "business-logo")) {
            see("Logo")
            val logoNode = t.onNodeWithTag("business-logo-preview")
            logoNode.assertIsDisplayed()
            val circle = logoNode.fetchSemanticsNode()
            val name = t.onNodeWithContentDescription("Business name", useUnmergedTree = true).fetchSemanticsNode()
            assertTrue("Logo is before the business name", circle.positionInRoot.y + circle.size.height <= name.positionInRoot.y)
            assertTrue("Logo is centered on the form", kotlin.math.abs(circle.positionInRoot.x + circle.size.width / 2f -
                name.positionInRoot.x - name.size.width / 2f) < 3f)
            shot("centered-logo")
            fun openLogo() {
                logoNode.performScrollTo().performClick()
                see("Business logo (optional)")
                see("Take photo")
                see("Choose from gallery")
            }
            fun expectLogoAction(action: String) {
                t.waitUntil(8000) { t.onAllNodesWithContentDescription(action).fetchSemanticsNodes().isNotEmpty() }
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
            expectLogoAction("Upload logo")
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
            expectLogoAction("Upload logo")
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
            val phoneTop = t.onNodeWithContentDescription("Your phone number", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
            assertTrue("Phone comes after the business name", nameTop < phoneTop)
            type("Business name", "Logo Yard")
            type("Your phone number", "0301 7654321")
            officeDetails()
            tap("Next")
            firstWarehouse()
            gone("Set up your business")
            see("Let us get started")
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
        val repo = SampleRepository()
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
            type("Your phone number", "0301 7654321")
            type("Business name", "Test Yard")
            officeDetails()
            tap("Next")
            firstWarehouse()
            gone("Set up your business")
            // A slow first Home snapshot must never render dashboard content.
            gone("Total sawdust in stock")
            gone("Let us get started")
            gate.complete(Unit)
            see("Let us get started")
            see("Add labour")
            gone("Add workshops")
            gone("All saved")
            gone("No stock yet")
            tap("Add labour")
            type("Name", "Bashir", touch = true)
            pickCity("Lahore")
            tap("Save")
            gone("You can edit later")
            see("Total sawdust in stock")
            // A workshop with an advance still records the money.
            t.runOnIdle { router.push(Route.WorkshopForm()) }
            type("Name", "Ali Workshop", touch = true)
            tap("Choose city")
            tap("Add new city")
            type("City name", "Kasur", touch = true)
            tap("Add")
            gone("Add new city")
            see("Kasur")
            tap("More details (optional)")
            type("Owner name", "Ali", touch = true)
            type("Workshop address", "Main road", touch = true)
            tap("Done")
            gone("Workshop address")
            type("Usual rate per munn", "400")
            type("Advance given now", "50000")
            tap("Save")
            gone("Advance given now")
            see("Total sawdust in stock")
        }
        val saved = runBlocking { repo.people().first().single { it.type == PersonType.Workshop } }
        assertTrue(runBlocking { repo.people().first().any { PersonType.Labourer in it.types } })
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

    @Test fun skipRemainingSetupWithoutRecordingMoneyOrStock() {
        val repo = SampleRepository()
        runBlocking {
            repo.newYard()
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        val ui = Ui(t, "skip-onboarding")
        with(ui) {
            see("Add labour")
            see("Test Yard")
            gone("All saved")
            tap("Skip")
            see("Total sawdust in stock")
            gone("Let us get started")
            t.runOnIdle { router.push(Route.Settings) }
            see("Dark mode")
            t.runOnIdle { router.back() }
            see("Total sawdust in stock")
        }
        assertFalse(runBlocking { repo.home().first().isNew })
        assertEquals(0L, runBlocking { repo.home().first().cashInHand })
        assertEquals(0, runBlocking { repo.entries().first().size })
        assertEquals(0.0, runBlocking { repo.warehouses().first().single().stockKg }, 0.0)
    }

    @Test fun workshopWithoutAdvanceCompletesSetup() {
        val repo = SampleRepository()
        runBlocking {
            repo.newYard()
            repo.savePerson(app.woodyard.data.model.Person("", "Ali Workshop", PersonType.Workshop, "Lahore"),
                setOf(PersonType.Workshop), 0L)
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        with(Ui(t, "workshop-completes-setup")) {
            see("Total sawdust in stock")
            gone("Let us get started")
        }
        assertFalse(runBlocking { repo.home().first().isNew })
        assertEquals(0, runBlocking { repo.entries().first().size })
    }

    @Test fun signOutWhileOnProtectedScreenReturnsToLogin() {
        val repo = SampleRepository()
        runBlocking {
            repo.newYard()
        }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        with(Ui(t, "revoked-session")) {
            see("Let us get started")
            t.runOnIdle { router.push(Route.Settings) }
            see("Dark mode")
            runBlocking { repo.logout() }
            see("Log in")
            gone("Dark mode")
        }
        assertEquals(Route.Login, router.root)
    }


    /** A new owner with a business and one warehouse, as after setup step 2. */
    private suspend fun SampleRepository.newYard() {
        signInWithGoogle("new")
        createBusiness(NewBusiness("Test Yard", "Lahore", "12 Timber Market"))
        saveWarehouse(app.woodyard.data.model.Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
    }

    private fun Ui.officeDetails() {
        type("City", "Lahore")
        type("Office address", "12 Timber Market")
    }

    private fun Ui.firstWarehouse() {
        see("Your first warehouse")
        type("Warehouse name", "Main warehouse")
        pickCity("Lahore")
        tap("Save")
        gone("Your first warehouse")
    }
}
