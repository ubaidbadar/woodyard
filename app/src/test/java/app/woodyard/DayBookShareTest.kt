package app.woodyard

import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.feature.records.dayBookShareText
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayBookShareTest {
    private val day = LocalDate.of(2026, 12, 22)
    private val entries = listOf(
        Entry("1", EntryKind.StockIn, "Stock in · 120 munn", "Lahore · 1 workshop · Imran, Bilal", -30_600, 4_800.0, day, "3:05 PM"),
        Entry("2", EntryKind.Advance, "Advance to Ali Workshop", "cash", -20_000, 0.0, day, "4:00 PM"),
        Entry("3", EntryKind.StockIn, "Stock in · 50 munn", "Faisalabad · 1 workshop · Noor", -10_000, 2_000.0, day, "5:00 PM", status = EntryStatus.Cancelled),
    )

    @Test fun shareTextListsStockAndLeavesMoneyOut() {
        val text = dayBookShareText("Tuesday, 22 Dec 2026", entries)
        assertTrue(text.startsWith("Day book Tuesday, 22 Dec 2026"))
        assertTrue(text.contains("Stocked in:"))
        assertTrue(text.contains("Lahore · 1 workshop · Imran, Bilal"))
        assertFalse(text.contains("Advance"))
        assertFalse(text.contains("Rs"))
        assertFalse(text.contains("30,600"))
        assertFalse(text.contains("Faisalabad"))
    }

    @Test fun emptyDayStillSaysSo() {
        assertTrue(dayBookShareText("Tuesday, 22 Dec 2026", emptyList()).contains("No stock in or truck entries."))
    }

    @Test fun moneyTextAddsAmountsAndOtherMoneyEntries() {
        val text = dayBookShareText("Tuesday, 22 Dec 2026", entries, money = true)
        assertTrue(text.contains("Paid for stock: Rs 30,600"))
        assertTrue(text.contains("Lahore · 1 workshop · Imran, Bilal · Rs 30,600"))
        assertTrue(text.contains("Money out: Rs 50,600"))
        assertTrue(text.contains("Advance to Ali Workshop · \u2212Rs 20,000"))
        assertFalse("Cancelled entries stay out", text.contains("10,000"))
    }
}
