package app.woodyard

import app.woodyard.data.Postings
import app.woodyard.data.StockInDraft
import app.woodyard.data.StockInRecord
import app.woodyard.data.lastLabourers
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.startWorkshops
import app.woodyard.feature.common.weightKg
import app.woodyard.feature.common.weightTexts
import app.woodyard.util.Fmt
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StockInFormTest {
    private val day = LocalDate.of(2026, 12, 24)
    private fun workshop(id: String) = Person(id, id, PersonType.Workshop, "Lahore")
    private fun run(id: String, labourers: List<String>, vararg from: String) =
        StockInRecord(id, day, labourers, from.map { Pickup("$id-$it", it, 400.0, 350) } + Pickup("$id-cash", "", 40.0, 300, seller = "", paidCash = true))

    @Test fun changingTheTabKeepsTheWeight() {
        assertEquals("100" to "15", weightTexts(4_015.0, WeightUnit.Mixed))
        assertEquals("100.375" to "", weightTexts(4_015.0, WeightUnit.Munn))
        assertEquals("" to "4015", weightTexts(4_015.0, WeightUnit.Kg))
        assertEquals("" to "", weightTexts(0.0, WeightUnit.Mixed))
        assertEquals("" to "30", weightTexts(30.0, WeightUnit.Mixed))
        for (unit in WeightUnit.entries) {
            val (munn, kg) = weightTexts(2_810.0, unit)
            assertEquals(2_810.0, weightKg(unit, munn.toDoubleOrNull() ?: 0.0, kg.toDoubleOrNull() ?: 0.0), 0.0)
        }
        // Every half kg, and odd ones: 1,001 kg once came back from the portal's boxes as 1,001.2.
        for (weight in (1..6_000).map { it * 0.5 } + listOf(1_001.0, 12_345.125, 0.875)) for (unit in WeightUnit.entries) {
            val (munn, kg) = weightTexts(weight, unit)
            assertEquals(weight, weightKg(unit, munn.toDoubleOrNull() ?: 0.0, kg.toDoubleOrNull() ?: 0.0), 0.0)
        }
    }

    @Test fun weightInWords() {
        assertEquals("100 munn 15 kg", Fmt.munnAndKg(4_015.0))
        assertEquals("100 munn", Fmt.munnAndKg(4_000.0))
        assertEquals("0.75 munn", Fmt.munnAndKg(30.0))
        assertEquals("4,015 kg", Fmt.kg(4_015.0))
    }

    @Test fun aChangedRateIsKept() {
        val people = listOf(workshop("a").copy(rate = "Rs 350 per munn"), workshop("b").copy(rate = "Rs 340 per munn"), workshop("c")).associateBy { it.id }
        val draft = StockInDraft("w", day, emptyList(), listOf(
            Pickup("1", "a", 400.0, 400), Pickup("2", "b", 400.0, 340), Pickup("3", "c", 400.0, 300), Pickup("4", "", 40.0, 500, seller = "", paidCash = true),
        ), emptyList(), emptyList(), "")
        assertEquals(mapOf("a" to 400L, "c" to 300L), Postings.newRates(draft, people))
    }

    @Test fun startsLikeTheLastStockIn() {
        val runs = listOf(run("new", listOf("bashir", "gone"), "c"), run("old", listOf("javed"), "c", "b"))
        val labourers = listOf("javed", "bashir").map { Person(it, it, PersonType.Labourer, "Lahore") }
        assertEquals(listOf("bashir"), runs.lastLabourers(labourers))
        val workshops = listOf("a", "b", "c", "d").map(::workshop)
        assertEquals(listOf("c", "b", "a"), runs.startWorkshops(workshops))
        assertEquals(listOf("d", "c", "b"), runs.startWorkshops(workshops, "d"))
        assertEquals(listOf("a", "b", "c"), emptyList<StockInRecord>().startWorkshops(workshops))
    }
}
