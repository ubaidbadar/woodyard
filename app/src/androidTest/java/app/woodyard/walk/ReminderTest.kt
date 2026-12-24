package app.woodyard.walk

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.platform.PhotoFiles
import app.woodyard.ui.components.DateSheet
import app.woodyard.ui.theme.WoodYardTheme
import app.woodyard.util.Fmt
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A reminder is for a day ahead, and can carry a photo. */
@RunWith(AndroidJUnit4::class)
class ReminderTest {
    @get:Rule val t = createComposeRule()

    @Before fun prepare() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @After fun reset() { AppLanguage.current = Language.English }

    private fun calendar(picked: (LocalDate) -> Unit) = t.setContent {
        WoodYardTheme { DateSheet(LocalDate.of(2026, 12, 25), picked, {}, coming = true, today = LocalDate.of(2026, 12, 24)) }
    }

    @Test fun theCalendarLooksForward() {
        var picked: LocalDate? = null
        calendar { picked = it }
        fun day(n: Int) = t.onNode(hasText("$n") and hasClickAction())
        fun arrow(name: String) = t.onNode(hasContentDescription(name))
        with(Ui(t, "reminder-calendar")) {
            see("December 2026"); see("In 1 week"); shot("this-month")
            day(23).assertIsNotEnabled(); day(24).assertIsEnabled(); arrow("Previous month").assertIsNotEnabled()
            tap("December 2026")
            t.onNode(hasText("Nov") and hasClickAction()).assertIsNotEnabled(); arrow("Previous year").assertIsNotEnabled(); shot("months")
            tapIcon("Next year"); tap("Feb"); see("February 2027"); shot("next-year")
            tap("5")
        }
        t.runOnIdle { assertEquals(LocalDate.of(2027, 2, 5), picked) }
    }

    @Test fun nearDaysFitInUrdu() {
        AppLanguage.current = Language.Urdu
        var picked: LocalDate? = null
        calendar { picked = it }
        val near = arrayOf("\u0622\u0646\u06d2 \u0648\u0627\u0644\u0627 \u06a9\u0644", "3 \u062f\u0646 \u0628\u0639\u062f", "1 \u06c1\u0641\u062a\u06d2 \u0628\u0639\u062f")
        with(Ui(t, "reminder-calendar-urdu")) { see(near[0]); fits(*near); shot("near-days"); tap(near[2]) }
        t.runOnIdle { assertEquals(LocalDate.of(2026, 12, 31), picked) }
    }

    @Test fun aReminderIsSavedForNextWeekWithItsPhoto() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PhotoFiles.init(context)
        val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "reminder.png")
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
        val gallery = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    dispatchResult(requestCode, uri)
                }
            }
        }
        val repo = SampleRepository()
        runBlocking {
            repo.login("0300 1234567", "secret123", true)
            repo.openBusiness(repo.businesses().first().first().id)
        }
        val router = Router(Route.Ledger("ghazi"))
        t.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides gallery) { WoodYardApp(Services(repo, repo), router = router) }
        }
        val today = LocalDate.now()
        fun added() = runBlocking { repo.reminders().first() }.firstOrNull { it.title == "Promised a cheque" }
        with(Ui(t, "reminder")) {
            tapIcon("More actions"); tap("Remind"); see("Photo (optional)"); shot("form")
            tap(Fmt.shortDate(today.plusDays(1))); tap("In 1 week"); gone("Choose date"); see(Fmt.shortDate(today.plusDays(7)))
            type("Note (optional)", "Promised a cheque")
            tapIcon("Add photo"); tap("Choose from gallery"); gone("Choose from gallery"); shot("with-photo")
            tap("Add reminder")
            saved({ "The reminder" }) { added() != null }
            t.runOnIdle { router.push(Route.Reminders) }
            see("Promised a cheque"); tapIcon("See photo"); shot("photo"); tapIcon("Close")
        }
        val reminder = checkNotNull(added())
        assertEquals(today.plusDays(7), reminder.date)
        assertNotNull(PhotoFiles.read(reminder.photos.single()))
        file.delete()
    }
}
