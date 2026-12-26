package app.woodyard.walk

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.platform.PhotoFiles
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WarehousePhotoTest {
    @get:Rule val t = createComposeRule()

    @Test fun warehousePhotoIsSharedByCreateListDetailAndEdit() {
        AppLanguage.current = Language.English
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        PhotoFiles.init(context)
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        fun image(name: String, color: Int): File {
            val file = File(dir, name)
            val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            return file
        }
        val firstPhoto = image("warehouse-first.png", Color.RED)
        val secondPhoto = image("warehouse-second.png", Color.BLUE)
        fun uri(file: File) = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
        var choice = uri(File(dir, "missing-warehouse.png"))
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
        runBlocking {
            repo.login("03001234567", "secret123", true)
            repo.openBusiness("b1")
        }
        val before = runBlocking { repo.warehouses().first() }
        val router = Router(Route.Warehouses)
        t.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                WoodYardApp(Services(repo, repo), router = router)
            }
        }
        with(Ui(t, "warehouse-photo")) {
            // Warehouses exist, so only the top-bar plus adds one.
            t.onNodeWithText("Add warehouse").assertDoesNotExist()
            t.onNodeWithContentDescription("Add warehouse").performClick()
            see("Warehouse name")
            val picker = t.onNodeWithTag("photo-field")
            val tile = picker.fetchSemanticsNode()
            val name = t.onNodeWithContentDescription("Warehouse name", useUnmergedTree = true).fetchSemanticsNode()
            assertTrue(tile.positionInRoot.y + tile.size.height <= name.positionInRoot.y)
            assertTrue("The picture starts where the name box starts", kotlin.math.abs(tile.positionInRoot.x - name.positionInRoot.x) < 3f)
            // An address is enough: nothing asks where the phone is.
            t.onNodeWithText("Pin where I am").assertDoesNotExist()
            shot("warehouse-photo")
            fun openPhoto() {
                picker.performScrollTo().performClick()
                see("Take photo")
                see("Choose from gallery")
            }
            fun expectAction(action: String) {
                t.waitUntil(8000) { t.onAllNodes(hasTestTag("photo-field") and hasText(action)).fetchSemanticsNodes().isNotEmpty() }
            }
            fun editWarehouse() {
                t.onNodeWithContentDescription("Edit warehouse").performClick()
                expectAction("Change photo")
            }
            openPhoto()
            tap("Choose from gallery")
            see("Could not read the photo. Choose it again.")
            choice = uri(firstPhoto)
            openPhoto()
            tap("Choose from gallery")
            see("Use photo")
            tap("Use photo")
            expectAction("Change photo")
            gone("Could not read the photo. Choose it again.")
            type("Warehouse name", "Multan stock yard")
            pickCity("Multan")
            type("Opening stock", "100")
            tap("Save")
            gone("Warehouse name")
            see("Multan stock yard")
            val created = runBlocking { repo.warehouses().first().single { it.name == "Multan stock yard" } }
            val photo = checkNotNull(created.photo)
            assertNotNull(PhotoFiles.read(photo))
            assertEquals(4000.0, created.stockKg, 0.01)
            assertEquals(before.size + 1, runBlocking { repo.warehouses().first().size })
            t.onNodeWithTag("warehouse-list-photo-${created.id}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            shot("list-with-warehouse-photo")
            tap("Multan stock yard")
            see("Stock movements")
            val detail = t.onNodeWithTag("warehouse-detail-photo-${created.id}")
            detail.assertIsDisplayed()
            shot("specific-warehouse-photo")
            detail.performClick()
            t.onNodeWithContentDescription("Close").performClick()
            editWarehouse()
            expectAction("Change photo")
            t.onNodeWithText("Opening stock").assertDoesNotExist()
            choice = uri(secondPhoto)
            openPhoto()
            tap("Choose from gallery")
            see("Use photo")
            tap("Use photo")
            gone("Preparing photo…")
            // Wait for the actual replacement image, not just the old "Change photo" action.
            t.waitUntil(8000) {
                val bitmap = picker.captureToImage().asAndroidBitmap()
                val c = bitmap.getPixel(bitmap.height / 2, bitmap.height / 2) // the picture is at the start of the line
                Color.blue(c) > 200 && Color.red(c) < 50
            }
            type("Warehouse name", "Renamed stock yard")
            // Use the Save button's accessibility click: the IME still animates the footer
            // position on the headless emulator after text replacement.
            t.onNodeWithText("Save").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            gone("Edit warehouse")
            see("Renamed stock yard")
            val updated = runBlocking { repo.warehouses().first().single { it.id == created.id } }
            assertNotEquals(photo, updated.photo)
            assertEquals(created.stockKg, updated.stockKg, 0.01)
            assertEquals(before.size + 1, runBlocking { repo.warehouses().first().size })
            detail.assertIsDisplayed()
            editWarehouse()
            openPhoto()
            tap("Remove photo")
            expectAction("Add photo")
            t.onNodeWithText("Save").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            gone("Edit warehouse")
            see("Renamed stock yard")
            assertNull(runBlocking { repo.warehouses().first().single { it.id == created.id }.photo })
            detail.assertDoesNotExist()
        }
        firstPhoto.delete()
        secondPhoto.delete()
    }
}
