package app.woodyard

import app.woodyard.data.PeriodChoice
import app.woodyard.feature.common.safeFileName
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeriodsTest {
    private val today = LocalDate.of(2026, 3, 15)
    private val from = LocalDate.of(2026, 1, 10)
    private val to = LocalDate.of(2026, 1, 5)

    private fun range(choice: PeriodChoice) = choice.range(today, from, to)

    @Test
    fun everyChoiceCoversItsDays() {
        assertNull(range(PeriodChoice.All))
        assertEquals(LocalDate.of(2026, 3, 1) to today, range(PeriodChoice.ThisMonth))
        assertEquals(LocalDate.of(2026, 2, 1) to LocalDate.of(2026, 2, 28), range(PeriodChoice.LastMonth))
        assertEquals(LocalDate.of(2026, 1, 1) to today, range(PeriodChoice.ThreeMonths))
        // Picked backwards, still oldest first.
        assertEquals(to to from, range(PeriodChoice.Dates))
    }

    @Test
    fun fileNamesKeepOnlyLettersDigitsAndDashes() {
        assertEquals("Ali-s-Yard", safeFileName("Ali's Yard!"))
        assertEquals("WoodYard", safeFileName("لکڑی"))
    }
}
