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

    @Test fun reportLeavesCancelledOutOfTotals() {
        val d = LocalDate.of(2026, 12, 1)
        val entries = listOf(
            Entry("1", EntryKind.MoneyIn, "Payment", "", 5000, date = d),
            Entry("2", EntryKind.MoneyOut, "Diesel", "", -2000, date = d),
            Entry("3", EntryKind.MoneyIn, "Wrong", "", 9999, date = d, status = EntryStatus.Cancelled),
        )
        val r = Exports.report("Test", d, d, entries, emptyList(), emptySet())
        assertEquals("Test", r.businessName)
        assertTrue(r.subtitle.contains("1 Dec 2026"))
        assertEquals("Rs 5,000", r.totals.first { it.first == "Money in" }.second)
        assertEquals(3, r.rows.size)
    }

    @Test fun reportWithoutMoneyHasNoRupeesAndStockNowShows() {
        val d = LocalDate.of(2026, 12, 1)
        val entries = listOf(Entry("1", EntryKind.MoneyIn, "Payment", "", 5000, date = d), Entry("2", EntryKind.StockIn, "Stock in", "Lahore", -2000, 1_600.0, date = d))
        val r = Exports.report("Test", d, d, entries, emptyList(), emptySet(), money = false, stockNowKg = 4_000.0)
        assertEquals(listOf("Date", "Entry", "Weight"), r.header)
        assertTrue(r.totals.none { it.first.startsWith("Money") })
        assertEquals("100 munn", r.totals.first { it.first == "In stock now" }.second)
        assertTrue(r.rows.all { row -> row.size == 3 && row.none { it.contains("Rs") } })
        assertEquals(r.totals.size, r.totalTones.size)
    }

    @Test fun ledgerOptionsDropNotesAndBalance() {
        val person = app.woodyard.data.model.Person("p", "Ali Workshop", app.woodyard.data.model.PersonType.Workshop, "Lahore", phone = "0300")
        val line = app.woodyard.data.model.LedgerLine("1", "Stock in", "Imran, Bilal", -42_000, 37_737, LocalDate.of(2026, 12, 14), balanceLabel = "Advance left")
        val full = Exports.ledger("Biz", person, "Advance left Rs 37,737", listOf(line))
        assertEquals(listOf("Date", "Entry", "Change", "Balance"), full.header)
        assertEquals("Stock in\nImran, Bilal", full.rows.single()[1])
        assertEquals("Rs 37,737\nAdvance left", full.rows.single()[3])
        assertTrue(full.subtitle.startsWith("Workshop statement"))
        val plain = Exports.ledger("Biz", person, "x", listOf(line), "1 Dec to 22 Dec", Exports.LedgerOptions(details = false, balance = false))
        assertEquals(listOf("Date", "Entry", "Change"), plain.header)
        assertEquals("Stock in", plain.rows.single()[1])
        assertTrue(plain.subtitle.endsWith("1 Dec to 22 Dec"))
    }
}
