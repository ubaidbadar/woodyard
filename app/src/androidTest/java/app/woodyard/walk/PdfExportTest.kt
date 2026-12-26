package app.woodyard.walk

import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Cost
import app.woodyard.data.StockInShare
import app.woodyard.data.StockInRecord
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
import app.woodyard.data.export.PdfLanguage
import app.woodyard.data.export.PdfLook
import app.woodyard.platform.PdfColors
import app.woodyard.platform.PdfFonts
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

    init {
        PdfFonts.init(context)
    }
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
            assertEquals(Color.WHITE, preview.getPixel(38, 20))
        } else {
            assertFalse("No unrelated logo", Color.red(pixel) > 230 && Color.green(pixel) < 30 && Color.blue(pixel) < 30)
        }
        preview.recycle()
    }

    @Test fun reportAndLedgerUseCompactPagesAndBusinessLogo() = runBlocking {
        PhotoFiles.init(context)
        var remoteReads = 0
        val auth = object : AuthRepository by testRepository() {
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

        val ledger = Exports.ledger(business.name, person,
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
        val auth = object : AuthRepository by testRepository() {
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

    @Test fun extremelyLongEntriesAndAmountsStayInsideTheirRows() {
        val long = LedgerLine("1", "Long entry", "\u062a\u0641\u0635\u06cc\u0644 " + "LongUnbrokenReference".repeat(100),
            9_000_000_000, 9_000_000_000, date, balanceLabel = "Advance left")
        pdf("long-entry", renderPdf(Exports.ledger(business.name, person, listOf(long)), sampleLogo())) { renderer ->
            assertEquals(1, renderer.pageCount)
            renderer.openPage(0).use { checkPage(it, branded = true) }
        }
        val many = (0 until 40).map { long.copy(id = "$it") }
        pdf("long-entries", renderPdf(Exports.ledger(business.name, person, many), sampleLogo())) { renderer ->
            assertTrue(renderer.pageCount > 1)
            for (i in 0 until renderer.pageCount) renderer.openPage(i).use { checkPage(it, branded = true) }
        }
    }

    @Test fun phonePageIsOneLongPageAndSplitsWhenVeryLong() {
        val few = Exports.ledger(business.name, person, listOf(
            LedgerLine("1", "Advance given", "Cash", 100_000, 100_000, date, balanceLabel = "Advance left"),
            LedgerLine("2", "Stock in", "Imran, Bilal", -42_000, 58_000, date, balanceLabel = "Advance left"),
        ))
        pdf("phone-ledger", renderPdf(few, sampleLogo(), PdfLook.Phone)) { renderer ->
            assertEquals(1, renderer.pageCount)
            renderer.openPage(0).use { page ->
                assertEquals(360, page.width)
                assertTrue("A short ledger is a short page", page.height < 900)
                val preview = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                preview.eraseColor(Color.WHITE)
                page.render(preview, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val pixel = preview.getPixel(40, 46)
                assertTrue("Logo is visible in the header", Color.red(pixel) > 230 && Color.green(pixel) < 30 && Color.blue(pixel) < 30)
                assertEquals(Color.WHITE, preview.getPixel(40, 28))
                preview.recycle()
            }
        }
        val many = Exports.ledger(business.name, person, (0 until 60).map {
            LedgerLine("$it", "Stock in $it", "Imran, Bilal", -1_000, 99_000, date, balanceLabel = "Advance left")
        })
        pdf("phone-long", renderPdf(many, null, PdfLook.Phone)) { renderer ->
            assertTrue(renderer.pageCount > 1)
            for (i in 0 until renderer.pageCount) renderer.openPage(i).use { assertEquals(360, it.width) }
        }
    }

    /** One small pick-up with no labourer recorded, in both languages: the saved PDFs are for looking at. */
    @Test fun stockReportWithOneSmallPickupInBothLanguages() {
        val report = StockReport(
            date, date, 35.0, 333,
            listOf(WorkshopStock("s", "Sufyan Lodhi", 35.0, 333, 381, 19_667, listOf(Collected("", "Not recorded", 35.0)))),
            listOf(Collected("", "Not recorded", 35.0)),
        )
        for (language in PdfLanguage.entries) {
            val stock = Exports.stockReport(business.name, report, "", StockShareOptions(), language)
            pdf("one-row-stock-$language", renderPdf(stock)) { assertEquals(1, it.pageCount) }
        }
    }

    @Test fun urduPdfsRenderInBothLooks() {
        val imran = Collected("i", "Imran", 40 * 40.0)
        val report = StockReport(
            date, date, 160 * 40.0, 55_600,
            listOf(
                WorkshopStock("a", "Ali Furniture Workshop", 120 * 40.0, 42_000, 350, 37_737, listOf(imran)),
                WorkshopStock("h", "Hamid Furniture", 40 * 40.0, 13_600, 340, null, listOf(imran)),
            ),
            listOf(Collected("i", "Imran", 80 * 40.0)),
        )
        for (look in PdfLook.entries) {
            val stock = Exports.stockReport(business.name, report, "", StockShareOptions(), PdfLanguage.Urdu)
            pdf("urdu-stock-$look", renderPdf(stock, null, look)) { assertEquals(1, it.pageCount) }
            val ledger = Exports.ledger(business.name, person,
                listOf(LedgerLine("1", "Stock in", "Imran, Bilal", -42_000, 58_000, date, balanceLabel = "Advance left")),
                language = PdfLanguage.Urdu)
            pdf("urdu-ledger-$look", renderPdf(ledger, null, look)) { assertEquals(1, it.pageCount) }
        }
    }

    @Test fun oneStockInRendersInBothLooksAndLanguages() {
        val people = listOf(Person("ali", "Ali Workshop", PersonType.Workshop, "Lahore"), Person("imran", "Imran", PersonType.Labourer, "Lahore")).associateBy { it.id }
        val saved = StockInRecord(
            "s", date, listOf("imran"), listOf(Pickup("1", "ali", 4_000.0, 350), Pickup("2", "", 2_000.0, 340, seller = "", paidCash = true)),
            costs = listOf(Cost("Loader rickshaw", 1_500)), wages = mapOf("imran" to 3_000L),
        )
        for (look in PdfLook.entries) for (language in PdfLanguage.entries) {
            val report = Exports.stockIn(business.name, saved, "Lahore", people, StockInShare(), language)
            pdf("stock-in-$look-$language", renderPdf(report, null, look)) { assertEquals(1, it.pageCount) }
        }
    }

    /** Every length of the first table, so its end falls at every place near the bottom of the page. */
    @Test fun aHeadingNeverEndsAPageWithoutItsTable() {
        val people = mapOf("ali" to Person("ali", "Ali Workshop", PersonType.Workshop, "Lahore"))
        for (language in PdfLanguage.entries) for (rows in 4..24) {
            val saved = StockInRecord("s", date, emptyList(), List(rows) { Pickup("$it", "ali", 40.0, 380) }, costs = listOf(Cost("Loader rickshaw", 1_000)))
            pdf("stock-in-heading", renderPdf(Exports.stockIn(business.name, saved, "Lahore", people, StockInShare(), language), null, PdfLook.Statement)) { file ->
                file.openPage(0).use { page ->
                    val shot = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    shot.eraseColor(Color.WHITE)
                    page.render(shot, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    fun row(y: Int) = (0 until page.width).map { shot.getPixel(it, y) }
                    // Green is the totals row; what stands under it, above the footer, must have a table header (grey) too.
                    val green = (0 until 545).lastOrNull { y -> row(y).count { it == PdfColors.GREEN_BAND } > 100 }
                    if (green != null) {
                        val under = (green + 3 until 545).map(::row)
                        val words = under.any { line -> line.any { Color.green(it) < 120 } }
                        val table = under.any { line -> line.count { it == PdfColors.BAND } > 100 }
                        assertEquals("$language, $rows rows: heading and table together", words, table)
                    }
                    shot.recycle()
                }
            }
        }
    }
}
