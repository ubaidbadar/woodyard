package app.woodyard

import app.woodyard.data.export.Exports
import app.woodyard.data.export.Sheet
import app.woodyard.data.export.Xlsx
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

class ExportsTest {
    private fun files(bytes: ByteArray): Map<String, String> {
        val out = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { out[it.name] = zip.readBytes().toString(Charsets.UTF_8) }
        }
        return out
    }

    @Test fun xlsxHasEverySheetAndKeepsNumbers() {
        val f = files(Xlsx.build(listOf(Sheet("A & B", listOf(listOf("Name", "Rs"), listOf("Ali <1>", 1500L))), Sheet("Two", emptyList()))))
        assertTrue("xl/worksheets/sheet2.xml" in f)
        assertTrue(f.getValue("xl/workbook.xml").contains("name=\"A &amp; B\""))
        val sheet = f.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("<c r=\"B2\"><v>1500</v></c>"))
        assertTrue(sheet.contains("Ali &lt;1&gt;"))
    }

    @Test fun columnNames() {
        assertEquals("A", Xlsx.column(0)); assertEquals("Z", Xlsx.column(25)); assertEquals("AA", Xlsx.column(26)); assertEquals("AZ", Xlsx.column(51))
    }

    @Test fun reportLeavesCancelledOut() {
        val d = LocalDate.of(2026, 12, 1)
        val entries = listOf(
            Entry("1", EntryKind.MoneyIn, "Payment", "", 5000, date = d),
            Entry("2", EntryKind.MoneyOut, "Diesel", "", -2000, date = d),
            Entry("3", EntryKind.MoneyIn, "Wrong", "", 9999, date = d, status = EntryStatus.Cancelled),
        )
        val r = Exports.report("Test", d, d, entries, emptyList(), emptySet())
        assertEquals("Test", r.businessName)
        assertTrue(r.subtitle.contains("1 Dec 2026"))
        assertEquals("+Rs 5,000", r.totals.first { it.first == "Money in" }.second)
        assertEquals(listOf("Payment", "Diesel"), r.rows.map { it[1] })
    }

    @Test fun reportWithoutMoneyHasNoRupeesAndStockNowShows() {
        val d = LocalDate.of(2026, 12, 1)
        val entries = listOf(Entry("1", EntryKind.MoneyIn, "Payment", "", 5000, date = d), Entry("2", EntryKind.StockIn, "Stock in", "Lahore", -2000, 1_600.0, date = d))
        val r = Exports.report("Test", d, d, entries, emptyList(), emptySet(), money = false, stockNowKg = 4_000.0)
        assertEquals(listOf("Date", "Description"), r.header)
        assertTrue(r.totals.none { it.first.startsWith("Money") })
        assertEquals("100 munn", r.totals.first { it.first == "In stock now" }.second)
        assertTrue(r.rows.all { row -> row.size == 2 && row.none { it.contains("Rs") } })
        assertEquals(r.totals.size, r.totalTones.size)
    }

    @Test fun ledgerOptionsDropNotesAndBalance() {
        val person = app.woodyard.data.model.Person("p", "Ali Workshop", app.woodyard.data.model.PersonType.Workshop, "Lahore", phone = "0300")
        val lines = listOf(
            app.woodyard.data.model.LedgerLine("0", "Advance given", "Cash", 100_000, 100_000, LocalDate.of(2026, 12, 12), balanceLabel = "Advance left"),
            app.woodyard.data.model.LedgerLine("1", "Stock in", "Imran, Bilal", -42_000, 58_000, LocalDate.of(2026, 12, 14), balanceLabel = "Advance left"),
        )
        val full = Exports.ledger("Biz", person, lines)
        assertEquals(listOf("Date", "Description", "Given", "Used", "Left"), full.header)
        assertEquals("Stock in\nImran, Bilal", full.rows.last()[1])
        assertEquals(listOf("14 Dec", "Stock in\nImran, Bilal", "", "Rs 42,000", "Rs 58,000"), full.rows.last())
        assertEquals(listOf("Totals", "", "Rs 100,000", "Rs 42,000", "Rs 58,000"), full.totalsRow)
        assertEquals(listOf("Advance given", "Used in bills", "Advance left"), full.totals.map { it.first })
        assertEquals(full.totals.size, full.totalTones.size)
        assertEquals("Rs 100,000", full.totals[0].second)
        assertEquals("\u2212Rs 42,000", full.totals[1].second)
        assertEquals("Advance left" to "Rs 58,000", full.totals[2])
        assertTrue(full.subtitle.startsWith("Workshop \u00b7 Lahore \u00b7 0300"))
        val plain = Exports.ledger("Biz", person, lines, LocalDate.of(2026, 12, 1) to LocalDate.of(2026, 12, 22), Exports.LedgerOptions(details = false, balance = false))
        assertEquals(listOf("Date", "Description", "Given", "Used"), plain.header)
        assertEquals("Stock in", plain.rows.last()[1])
        assertTrue(plain.subtitle.endsWith("1 Dec \u2013 22 Dec 2026"))
        assertEquals(plain.header.size, plain.weights.size)
    }

    @Test fun urduPdfHasUrduWordsAndKeepsNames() {
        val d = LocalDate.of(2026, 12, 1)
        val entries = listOf(Entry("1", EntryKind.MoneyIn, "Payment", "Ali Workshop", 5000, date = d), Entry("2", EntryKind.StockIn, "Stock in", "Lahore", -2000, 1_600.0, date = d))
        val r = Exports.report("Rana Traders", d, d, entries, emptyList(), emptySet(), language = app.woodyard.data.export.PdfLanguage.Urdu)
        assertTrue(r.urdu)
        assertEquals("Rana Traders", r.businessName)
        assertEquals("\u06a9\u0627\u0631\u0648\u0628\u0627\u0631 \u06a9\u06cc \u0631\u067e\u0648\u0631\u0679", r.title)
        assertTrue(r.rows.first()[0].endsWith("\u062f\u0633\u0645\u0628\u0631"))
        assertTrue(r.rows.any { it[1].contains("Ali Workshop") })
        assertEquals(r.header.size, r.weights.size)
    }
}
