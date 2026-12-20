package app.woodyard

import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.workshopCitySummaries
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkshopCitiesTest {
    @Test fun citySummariesCountWorkshopsAndKeepAdvancesSeparateFromDebt() {
        val summaries = workshopCitySummaries(listOf(
            Person("a", "Ali", PersonType.Workshop, "Lahore", balance = 37_737),
            Person("b", "Bilal", PersonType.Workshop, " lahore ", balance = -10_000),
            Person("c", "Noor", PersonType.Workshop, "Faisalabad"),
            Person("d", "Other", PersonType.Buyer, "Lahore", balance = 999_999),
            Person("e", "No location", PersonType.Workshop, "", balance = 100),
        ))
        assertEquals(3, summaries.size)
        assertEquals("Lahore", summaries.first().name)
        assertEquals(2, summaries.first().count)
        assertEquals(37_737L, summaries.first().advanceLeft)
        assertEquals(10_000L, summaries.first().owed)
        assertEquals(37_837L, summaries.sumOf { it.advanceLeft })
        assertEquals(4, summaries.sumOf { it.count })
    }
}
