package app.woodyard.walk

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.data.AuthRepository
import app.woodyard.data.Collected
import app.woodyard.data.StockReport
import app.woodyard.data.StockShareOptions
import app.woodyard.data.UserError
import app.woodyard.data.WorkshopStock
import app.woodyard.data.export.Exports
import app.woodyard.data.model.Business
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Role
import app.woodyard.data.sample.SampleRepository
import app.woodyard.platform.PhotoFiles
import app.woodyard.platform.renderBusinessPdf
import app.woodyard.platform.renderPdf
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val date = LocalDate.of(2026, 12, 19)
    private val business = Business("test-business", "WoodYard Traders", Role.Owner, "", logoPhotoId = PhotoFiles.newId())
    private val person = Person("shop", "Ali Furniture Workshop", PersonType.Workshop, "Lahore", phone = "03001234567")

    // A landscape logo: the header should preserve its 2:1 aspect ratio.
    private fun sampleLogo(): ByteArray {
        val bitmap = Bitmap.createBitmap(384, 192, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.RED)
        return ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            bitmap.recycle()
            it.toByteArray()
        }
    }

    private fun pdf(name: String, bytes: ByteArray, check: (PdfRenderer) -> Unit) {
        val dir = File(context.getExternalFilesDir(null), "walk/pdf").apply { mkdirs() }
        val file = File(dir, "$name.pdf").apply { writeBytes(bytes) }
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use(check)
    }

    private fun checkPage(page: PdfRenderer.Page, branded: Boolean) {
        assertEquals(420, page.width)
        assertEquals(595, page.height)
        val preview = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        preview.eraseColor(Color.WHITE)
        page.render(preview, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        val pixel = preview.getPixel(38, 38)
        if (branded) {
            assertTrue("Logo is visible in the header", Color.red(pixel) > 230 && Color.green(pixel) < 30 && Color.blue(pixel) < 30)
            // A 2:1 logo is fitted, never stretched to fill the square.
            assertEquals(Color.WHITE, preview.getPixel(38, 25))
        } else {
            assertFalse("No unrelated logo", Color.red(pixel) > 230 && Color.green(pixel) < 30 && Color.blue(pixel) < 30)
        }
        preview.recycle()
    }

    @Test fun reportAndLedgerUseCompactPagesAndBusinessLogo() = runBlocking {
        PhotoFiles.init(context)
        var remoteReads = 0
        val auth = object : AuthRepository by SampleRepository() {
            override suspend fun businessLogo(businessId: String, photoId: String): ByteArray {
                assertEquals(this@PdfExportTest.business.id, businessId)
                assertEquals(this@PdfExportTest.business.logoPhotoId, photoId)
                remoteReads++
                return sampleLogo()
            }
        }
        val entries = (0 until 5).map {
            Entry("$it", EntryKind.MoneyIn, "Sale $it", "Payment received", 15000, date = date)
        }
        val report = Exports.report(business.name, date, date, entries, emptyList(), emptySet())
        val reportBytes = renderBusinessPdf(auth, business, report)
        assertEquals(1, remoteReads)
        assertTrue("A small report stays easy to share: ${reportBytes.size} bytes", reportBytes.size < 250_000)
        pdf("report", reportBytes) { renderer ->
            assertEquals(1, renderer.pageCount)
            renderer.openPage(0).use { checkPage(it, branded = true) }
        }

        val ledger = Exports.ledger(business.name, person, "owes Rs 200,000",
            (0 until 55).map {
                LedgerLine("$it", "Advance payment $it", "Payment for sawdust collection in Lahore",
                    1_234_567, 123_456_789, date, balanceLabel = "Advance left")
            })
        val ledgerBytes = renderBusinessPdf(auth, business, ledger)
        assertEquals("Previously downloaded logo works offline", 1, remoteReads)
        assertTrue("Multipage ledger stays compact: ${ledgerBytes.size} bytes", ledgerBytes.size < 1_000_000)
        pdf("ledger", ledgerBytes) { renderer ->
            assertTrue(renderer.pageCount > 1)
            for (i in 0 until renderer.pageCount) renderer.openPage(i).use { checkPage(it, branded = true) }
        }
    }

    @Test fun stockReportFitsOnePageWithAndWithoutMoney() {
        val imran = Collected("i", "Imran", 40 * 40.0)
        val bilal = Collected("b", "Bilal", 40 * 40.0)
        val report = StockReport(
            date, date, 160 * 40.0, 55_600,
            listOf(
                WorkshopStock("a", "Ali Furniture Workshop", 120 * 40.0, 42_000, 350, 37_737, listOf(imran, bilal)),
                WorkshopStock("h", "Hamid Furniture", 40 * 40.0, 13_600, 340, null, listOf(imran)),
            ),
            listOf(Collected("i", "Imran", 80 * 40.0), bilal),
        )
        for ((name, options) in listOf("stock-full" to StockShareOptions(), "stock-plain" to StockShareOptions(false, false, false))) {
            val bytes = renderPdf(Exports.stockReport(business.name, report, "Saturday, 19 Dec 2026", options))
            pdf(name, bytes) { renderer ->
                assertEquals(1, renderer.pageCount)
                renderer.openPage(0).use { checkPage(it, branded = false) }
            }
        }
    }

    @Test fun exportsWithoutALogoAndReportsMissingUploadedLogo() = runBlocking {
        val auth = object : AuthRepository by SampleRepository() {
            override suspend fun businessLogo(businessId: String, photoId: String): ByteArray? = null
        }
        val report = Exports.report(business.name, date, date, emptyList(), emptyList(), emptySet())
        val bytes = renderBusinessPdf(auth, business.copy(logoPhotoId = null), report)
        pdf("no-logo", bytes) { it.openPage(0).use { page -> checkPage(page, branded = false) } }
        try {
            renderBusinessPdf(auth, business, report)
            fail("An uploaded logo must not silently disappear")
        } catch (_: UserError) {
            // The existing export error UI lets the user retry.
        }
    }

    @Test fun extremelyLongEntriesAndAmountsWrapAndPaginate() {
        val ledger = Exports.ledger(business.name, person, "owes Rs 9,999,999",
            listOf(LedgerLine("1", "Long entry", "تفصیل " + "LongUnbrokenReference".repeat(100),
                9_000_000_000, 9_000_000_000, date, balanceLabel = "Advance left")))
        pdf("long-entry", renderPdf(ledger, sampleLogo())) { renderer ->
            assertTrue(renderer.pageCount > 1)
            for (i in 0 until renderer.pageCount) renderer.openPage(i).use { checkPage(it, branded = true) }
        }
    }
}
