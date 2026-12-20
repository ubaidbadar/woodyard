package app.woodyard

import app.woodyard.data.WorkshopPurchase
import app.woodyard.data.summarizeWorkshopPurchases
import app.woodyard.ui.components.MainTab
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class WorkshopPurchasesTest {
    @Test fun totalsUseKgAcrossAllDatesAndExcludeCancelledEntries() {
        val month = YearMonth.of(2026, 12)
        val totals = summarizeWorkshopPurchases(
            listOf(
                WorkshopPurchase(LocalDate.of(2026, 11, 30), 2_400.0),
                WorkshopPurchase(LocalDate.of(2026, 12, 1), 4_830.0),
                WorkshopPurchase(LocalDate.of(2026, 12, 10), 1_000.0, cancelled = true),
                WorkshopPurchase(LocalDate.of(2025, 12, 1), 800.0),
            ), month,
        )
        assertEquals(8_030.0, totals.boughtKg, 0.001)
        assertEquals(4_830.0, totals.monthKg, 0.001)
    }

    @Test fun mainNavigationHasOnlyTheChosenTabs() {
        assertEquals(listOf("Home", "Entries", "More"), MainTab.entries.map { it.label })
    }
}
