package app.woodyard

import app.woodyard.data.matching
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FindEntriesTest {
    private val day = LocalDate.of(2026, 12, 23)
    private val people = listOf(Person("h", "Haji Nisar", PersonType.Workshop, "Tandlianwala"), Person("m", "Al-Madina", PersonType.Buyer, "Kasur"))
    private val entries = listOf(
        Entry("advance", EntryKind.Advance, "Advance to Haji Nisar", "cash", -75_000, date = day, personIds = listOf("h")),
        Entry("stock", EntryKind.StockIn, "Stock in \u00b7 13.75 munn", "Tandlianwala \u00b7 1 workshop", -6_600, date = day, personIds = listOf("h")),
        Entry("truck", EntryKind.Truck, "Truck LES-4521", "Al-Madina", 104_000, date = day, personIds = listOf("m")),
    )
    private fun find(text: String) = entries.matching(text, people).map { it.id }

    @Test fun byNameAmountAndTruck() {
        // A stock in does not have the workshop's name in it.
        assertEquals(listOf("advance", "stock"), find("haji"))
        listOf("75,000", "75000", "Rs 75,000").forEach { assertEquals(it, listOf("advance"), find(it)) }
        assertEquals(listOf("truck"), find("les-45"))
        assertEquals(emptyList<String>(), find("zzz"))
        assertEquals(emptyList<String>(), find("  "))
    }
}
