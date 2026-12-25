package app.woodyard.walk

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.platform.shareIntent
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** After saving, the person it is about gets a PDF: on their WhatsApp when the number is saved. */
@RunWith(AndroidJUnit4::class)
class WhatsappPdfTest {
    @get:Rule val t = createComposeRule()
    private val repo = SampleRepository()
    private val router = Router(Route.Home)
    private val opened = CopyOnWriteArrayList<Intent>()

    /** Keeps what the app would open, instead of leaving the app. */
    private inner class Phone(base: Context) : ContextWrapper(base) {
        override fun startActivity(intent: Intent) { opened += intent }
    }

    @Before fun open() {
        AppLanguage.current = Language.English
        val i = InstrumentationRegistry.getInstrumentation()
        if (android.os.Build.VERSION.SDK_INT >= 33) i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { repo.login("0300 1234567", "secret123", true); repo.openBusiness(repo.businesses().first().first().id) }
        t.setContent {
            val context = LocalContext.current
            CompositionLocalProvider(LocalContext provides remember { Phone(context) }) { WoodYardApp(Services(repo, repo), router = router) }
        }
    }

    /** The PDF that was handed over: its name, after checking that it opens and has a page. */
    private fun sentPdf(count: Int): String {
        t.waitUntil(20_000) { opened.size == count }
        // The test phone has no WhatsApp, so the share menu opens with the file inside.
        val send = IntentCompat.getParcelableExtra(opened.last(), Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("application/pdf", send.type)
        val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        resolver.openFileDescriptor(uri, "r")!!.use { fd: ParcelFileDescriptor -> PdfRenderer(fd).use { assertTrue(it.pageCount > 0) } }
        return uri.lastPathSegment!!
    }

    @Test fun advanceWagesAndStockIn() {
        with(Ui(t, "whatsapp-pdf")) {
            t.runOnIdle { router.push(Route.GiveAdvance("ali")) }
            see("Type the amount"); typeAmount("5000"); tap("Save"); see("Send PDF on WhatsApp")
            fits("Cancel this entry", "Send PDF on WhatsApp"); shot("advance")
            tap("Send PDF on WhatsApp"); assertEquals("Ali-Workshop-receipt.pdf", sentPdf(1))
            tap("Done")

            t.runOnIdle { router.push(Route.PayWages("bashir")) }
            see("Wages not settled"); tap("Save"); see("Wages paid"); shot("wages")
            tap("Send PDF on WhatsApp"); assertEquals("Bashir-receipt.pdf", sentPdf(2))
            tap("Done")

            // Several people on one stock in: it asks who.
            t.runOnIdle { router.push(Route.StockIn()) }
            see("Picked up from"); type("Ali Workshop, Kg", "400"); type("Hamid Furniture, Kg", "400"); tap("Save")
            tap("Send PDF on WhatsApp"); see("Send PDF to"); shot("who"); tap("Hamid Furniture")
            assertEquals("Hamid-Furniture-receipt.pdf", sentPdf(3))
            tap("Done")

            // The whole ledger, from the person's own page.
            t.runOnIdle { router.push(Route.WorkshopDetail("ali")) }
            see("Full ledger"); tapIcon("More actions"); tap("Share PDF"); see("Share another way"); shot("ledger")
            tap("Send on WhatsApp"); assertEquals("Ali-Workshop-ledger.pdf", sentPdf(4))
        }
    }

    @Test fun opensTheChatOfThatNumber() {
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
        val both = listOf("com.whatsapp", "com.whatsapp.w4b")
        // One WhatsApp: straight to the chat.
        val chat = shareIntent(send, "a.pdf", "923001112233", both.take(1))
        assertEquals("com.whatsapp", chat.`package`)
        assertEquals("923001112233@s.whatsapp.net", chat.getStringExtra("jid"))
        // Both: it asks which. No number or no WhatsApp: the share menu.
        assertEquals(Intent.ACTION_CHOOSER, shareIntent(send, "a.pdf", "923001112233", both).action)
        assertEquals(Intent.ACTION_CHOOSER, shareIntent(send, "a.pdf", "923001112233", emptyList()).action)
        assertEquals(Intent.ACTION_CHOOSER, shareIntent(send, "a.pdf", null, both).action)
    }
}
