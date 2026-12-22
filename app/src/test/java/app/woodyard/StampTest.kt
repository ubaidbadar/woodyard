package app.woodyard

import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class StampTest {
    private val today = LocalDate.of(2026, 12, 22)
    private fun stamp(day: Int) = Fmt.stamp(LocalDateTime.of(2026, 12, day, 16, 5), today)

    @Test
    fun onlyTodayIsCalledToday() {
        assertEquals("today 4:05 PM", stamp(22))
        assertEquals("yesterday 4:05 PM", stamp(21))
        assertEquals("20 Dec 2026, 4:05 PM", stamp(20))
    }
}
