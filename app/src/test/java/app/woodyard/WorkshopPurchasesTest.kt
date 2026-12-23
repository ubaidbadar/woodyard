package app.woodyard

import app.woodyard.app.Access
import app.woodyard.data.WorkshopPurchase
import app.woodyard.data.model.Role
import app.woodyard.data.summarizeWorkshopPurchases
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.components.mainTabForRoute
import app.woodyard.ui.components.mainTabs
import app.woodyard.navigation.Route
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

    @Test fun navigationBelongsToTheAppFrameAndIsHiddenDuringSetupAndForms() {
        assertEquals(null, mainTabForRoute(Route.Home, Route.Home, false))
        assertEquals(MainTab.Home, mainTabForRoute(Route.Home, Route.Home, true))
        assertEquals(MainTab.Reports, mainTabForRoute(Route.Reports, Route.Reports, true))
        assertEquals(MainTab.More, mainTabForRoute(Route.People, Route.More, true))
        assertEquals(MainTab.More, mainTabForRoute(Route.DayBook, Route.More, true))
        assertEquals(MainTab.Home, mainTabForRoute(Route.DayBook, Route.Home, true))
        assertEquals(MainTab.More, mainTabForRoute(Route.WorkshopDetail("ali"), Route.More, true))
        assertEquals(MainTab.More, mainTabForRoute(Route.Settings, Route.More, true))
        assertEquals(null, mainTabForRoute(Route.Settings, Route.Home, false))
        assertEquals(null, mainTabForRoute(Route.WorkshopForm(), Route.More, true))
        assertEquals(null, mainTabForRoute(Route.Ledger("bashir"), Route.More, true))
    }

    @Test fun mainNavigationHasOnlyTheChosenTabs() {
        assertEquals(listOf("Home", "Reports", "More"), MainTab.entries.map { it.label })
        assertEquals(MainTab.entries.toList(), mainTabs(Access.Owner))
        val noMoney = Access(Role.Manager, emptySet())
        assertEquals(listOf(MainTab.Home, MainTab.More), mainTabs(noMoney))
    }
}
