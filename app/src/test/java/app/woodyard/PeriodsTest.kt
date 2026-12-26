package app.woodyard

import org.junit.Assert.assertTrue
import java.time.YearMonth
import app.woodyard.data.Days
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
    fun daysAreSaidInAFewWords() {
        fun day(m: Int, d: Int) = LocalDate.of(2026, m, d)
        fun label(a: LocalDate, b: LocalDate) = Days.between(a, b).label(today)
        assertEquals("March", Days.month(today).label(today))
        assertEquals("February", Days.wholeMonth(YearMonth.from(today).minusMonths(1), today).label(today))
        assertEquals("December 2025", Days.wholeMonth(YearMonth.of(2025, 12), today).label(today))
        assertEquals("All dates", Days.all(today).label(today))
        assertEquals("Today", label(today, today))
        // Tapped backwards, still oldest first.
        assertEquals("1 to 6 Mar", Days.between(day(3, 6), day(3, 1)).label(today).replace("Mar 2026", "Mar"))
        assertEquals("28 Feb to 5 Mar", label(day(2, 28), day(3, 5)).replace("Mar 2026", "Mar"))
        assertEquals(LocalDate.of(2026, 3, 9), Days.week(today).from)
        assertTrue(day(3, 1) in Days.month(today) && day(2, 28) !in Days.month(today))
    }

    @Test
    fun fileNamesKeepOnlyLettersDigitsAndDashes() {
        assertEquals("Ali-s-Yard", safeFileName("Ali's Yard!"))
        assertEquals("WoodYard", safeFileName("لکڑی"))
    }
}
