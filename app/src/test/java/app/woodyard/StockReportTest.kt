package app.woodyard

import app.woodyard.data.StockInRecord
import app.woodyard.data.StockShareOptions
import app.woodyard.data.buildStockReport
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.stockReportText
import java.time.LocalDate
import app.woodyard.data.export.Exports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockReportTest {
    private val day = LocalDate.of(2026, 12, 22)
    private val people = mapOf(
        "ali" to Person("ali", "Ali Workshop", PersonType.Workshop, "Lahore"),
        "hamid" to Person("hamid", "Hamid Furniture", PersonType.Workshop, "Faisalabad"),
        "imran" to Person("imran", "Imran", PersonType.Labourer, "Lahore"),
        "bilal" to Person("bilal", "Bilal", PersonType.Labourer, "Lahore"),
        "sajid" to Person("sajid", "Sajid", PersonType.Labourer, "Lahore"),
    )
    // Imran and Bilal: Ali 80 munn at Rs 350 and Hamid 40 munn at Rs 340. Sajid alone: Ali 40 munn at Rs 350.
    private val records = listOf(
        StockInRecord("a", day, listOf("imran", "bilal"), listOf(Pickup("1", "ali", 80 * 40.0, 350), Pickup("2", "hamid", 40 * 40.0, 340))),
        StockInRecord("b", day, listOf("sajid"), listOf(Pickup("3", "ali", 40 * 40.0, 350))),
        StockInRecord("old", day.minusDays(1), listOf("imran"), listOf(Pickup("4", "ali", 10 * 40.0, 350))),
    )
    private val ledgers = mapOf(
        "ali" to listOf(
            LedgerLine("l2", "Stock in · 40 munn", "1 labourer", -14_000, 37_737, day, balanceLabel = "Advance left"),
            LedgerLine("l1", "Stock in · 80 munn", "2 labourers", -28_000, 51_737, day, balanceLabel = "Advance left"),
            LedgerLine("l0", "Advance given · cash", "", 80_000, 79_737, day.minusDays(9), balanceLabel = "Advance left"),
        ),
    )

    private fun report(only: Set<String> = emptySet(), from: LocalDate = day, to: LocalDate = day) =
        buildStockReport(from, to, records, people, ledgers, only)

    @Test fun totalsSplitByWorkshopAndLabourer() {
        val r = report()
        assertEquals(160 * 40.0, r.kg, 0.001)
        assertEquals(42_000L + 13_600L, r.bill)
        val ali = r.workshops.first()
        assertEquals("Ali Workshop", ali.name)
        assertEquals(120 * 40.0, ali.kg, 0.001)
        assertEquals(42_000L, ali.bill)
        assertEquals(350L, ali.ratePerMunn)
        assertEquals(37_737L, ali.advanceLeftAfter)
        assertEquals(listOf("Bilal" to 40 * 40.0, "Imran" to 40 * 40.0, "Sajid" to 40 * 40.0), ali.collectors.map { it.name to it.kg })
        val hamid = r.workshops[1]
        assertEquals(340L, hamid.ratePerMunn)
        assertNull(hamid.advanceLeftAfter)
        assertEquals(listOf("Bilal" to 60 * 40.0, "Imran" to 60 * 40.0, "Sajid" to 40 * 40.0), r.labourers.map { it.name to it.kg }.sortedBy { it.first })
    }

    @Test fun chosenLabourersOnlyCountTheirOwnShare() {
        val r = report(setOf("imran"))
        assertEquals(60 * 40.0, r.kg, 0.001)
        assertEquals(1, r.labourers.size)
        assertEquals(40 * 40.0, r.workshops.first { it.id == "ali" }.kg, 0.001)
        assertEquals(14_000L, r.workshops.first { it.id == "ali" }.bill)
        assertEquals(6_800L, r.workshops.first { it.id == "hamid" }.bill)
    }

    @Test fun rangeIncludesEarlierDaysAndMixedRatesAverage() {
        val r = report(from = day.minusDays(1))
        assertEquals(170 * 40.0, r.kg, 0.001)
        assertEquals(350L, r.workshops.first { it.id == "ali" }.ratePerMunn)
    }

    @Test fun oldStockInsWithoutLabourersStayInTheTotals() {
        val r = buildStockReport(day, day, listOf(StockInRecord("x", day, emptyList(), listOf(Pickup("1", "ali", 400.0, 350)))), people, emptyMap())
        assertEquals(400.0, r.kg, 0.001)
        assertEquals("Not recorded", r.labourers.single().name)
        assertEquals(0, buildStockReport(day, day, listOf(StockInRecord("x", day, emptyList(), listOf(Pickup("1", "ali", 400.0, 350)))), people, emptyMap(), setOf("imran")).workshops.size)
    }

    @Test fun shareTextFollowsTheOptions() {
        val full = stockReportText("Tuesday, 22 Dec 2026", report(), StockShareOptions())
        assertTrue(full.startsWith("Stock report Tuesday, 22 Dec 2026"))
        assertTrue(full.contains("Rs 350 per munn"))
        assertTrue(full.contains("Advance left after: Rs 37,737"))
        assertTrue(full.contains("Imran 40, Bilal 40") || full.contains("Bilal 40"))
        val plain = stockReportText("Tuesday, 22 Dec 2026", report(), StockShareOptions(money = false, advance = false, who = false))
        assertFalse(plain.contains("Rs"))
        assertFalse(plain.contains("Advance"))
        assertTrue(plain.contains("120 munn"))
        assertTrue(stockReportText("x", report(setOf("rafiq")), StockShareOptions()).contains("No stock collected."))
    }
    @Test fun pdfColumnsFollowTheOptions() {
        val full = Exports.stockReport("Biz", report(), "Tuesday, 22 Dec 2026", StockShareOptions())
        assertEquals(listOf("Workshop", "Munn", "Rate per munn", "Charged", "Advance left"), full.header)
        assertEquals(full.header.size, full.weights.size)
        assertEquals("Rs 350", full.rows.first()[2])
        assertEquals("Rs 42,000", full.rows.first()[3])
        assertEquals("Rs 37,737", full.rows.first()[4])
        assertEquals(listOf("Totals", "160", "", "Rs 55,600", "Rs 37,737"), full.totalsRow)
        assertTrue(full.rows.first()[0].startsWith("Ali Workshop\n"))
        assertTrue(full.chips.any { it.first == "Imran" })
        assertTrue(full.chipsList)
        val plain = Exports.stockReport("Biz", report(), "x", StockShareOptions(money = false, advance = false, who = false))
        assertEquals(listOf("Workshop", "Munn"), plain.header)
        assertEquals(2, plain.weights.size)
        assertTrue(plain.rows.all { it.size == 2 && !it[0].contains("\n") })
        assertTrue(plain.totals.none { it.first == "Charged" })
        assertTrue(plain.chips.isEmpty())
    }

    @Test fun cashSellersAreListedByName() {
        val pickups = listOf(
            Pickup("1", "", 400.0, 350, seller = "Akram", paidCash = true),
            Pickup("2", "", 800.0, 350, seller = "akram ", paidCash = true),
            Pickup("3", "", 400.0, 300, seller = "", paidCash = true),
        )
        val r = buildStockReport(day, day, listOf(StockInRecord("x", day, emptyList(), pickups)), people, emptyMap())
        assertEquals(listOf("akram", "Cash purchase"), r.workshops.map { it.name })
        assertEquals(listOf(true, true), r.workshops.map { it.direct })
        assertEquals(1_200.0, r.workshops.first().kg, 0.0)
    }
}
