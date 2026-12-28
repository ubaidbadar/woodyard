package app.woodyard

import app.woodyard.data.StockInRecord
import app.woodyard.data.StockInShare
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import java.time.LocalDate
import app.woodyard.data.export.Exports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StockShareTest {
    private val day = LocalDate.of(2026, 12, 22)
    private val people = mapOf(
        "ali" to Person("ali", "Ali Workshop", PersonType.Workshop, "Lahore"),
        "hamid" to Person("hamid", "Hamid Furniture", PersonType.Workshop, "Faisalabad"),
        "imran" to Person("imran", "Imran", PersonType.Labourer, "Lahore"),
        "bilal" to Person("bilal", "Bilal", PersonType.Labourer, "Lahore"),
        "sajid" to Person("sajid", "Sajid", PersonType.Labourer, "Lahore"),
    )

    private val saved = StockInRecord(
        "s", day, listOf("imran", "bilal"), listOf(Pickup("1", "ali", 4_000.0, 350), Pickup("2", "", 2_000.0, 340, seller = "Akram", paidCash = true)),
        costs = listOf(Cost("Loader rickshaw", 1_500)), wages = mapOf("imran" to 1_500L),
    )

    @Test fun oneStockInAddsUpAllThatWasPaid() {
        assertEquals(35_000L + 17_000, saved.sawdust)
        assertEquals(35_000L + 17_000 + 1_500 + 1_500, saved.total)
        assertEquals(367L, saved.costPerMunn)
        assertEquals(3_000.0, saved.kgEach, 0.001)
    }

    @Test fun itsPdfHoldsWhatWasTicked() {
        val full = Exports.stockIn("Biz", saved, "Lahore", people, StockInShare())
        assertEquals(listOf("Ali Workshop", "100", "Rs 350", "Rs 35,000"), full.rows.first())
        assertEquals(listOf("Akram", "50", "Rs 340", "Rs 17,000"), full.rows.last())
        assertEquals(listOf("Totals", "150", "", "Rs 52,000"), full.totalsRow)
        assertEquals("Total cost" to "Rs 55,000", full.totals[1])
        assertTrue(full.chips.any { it.first.startsWith("Imran") && it.second == "Rs 1,500" })
        assertTrue(full.chips.any { it.second == "No wage" })
        assertTrue("Loader rickshaw" to "Rs 1,500" in full.chips)
        assertEquals(full.header.size, full.weights.size)
        // Without the expenses there is no total to show, and without rates no money at all in the table.
        val part = Exports.stockIn("Biz", saved, "Lahore", people, StockInShare(rates = false, expenses = false))
        assertEquals(listOf("Ali Workshop", "100"), part.rows.first())
        assertEquals(listOf("Munn collected"), part.totals.map { it.first })
        assertTrue(part.chips.none { it.first.startsWith("Total cost") || it.first == "Loader rickshaw" })
    }
}
