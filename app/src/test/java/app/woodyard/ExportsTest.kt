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
}
