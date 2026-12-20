package app.woodyard.data

import java.time.LocalDate
import java.time.YearMonth

/** The weight attributable to one workshop in a stock-in entry. */
data class WorkshopPurchase(val date: LocalDate, val kg: Double, val cancelled: Boolean = false)

data class WorkshopPurchaseTotals(
    val boughtKg: Double,
    val monthKg: Double,
    val fromCache: Boolean = false,
)

/** Keep the totals in kg and exclude cancelled purchases from both figures. */
fun summarizeWorkshopPurchases(purchases: Iterable<WorkshopPurchase>, month: YearMonth): WorkshopPurchaseTotals {
    var total = 0.0
    var thisMonth = 0.0
    for (purchase in purchases) {
        if (purchase.cancelled || !purchase.kg.isFinite() || purchase.kg <= 0.0) continue
        total += purchase.kg
        if (YearMonth.from(purchase.date) == month) thisMonth += purchase.kg
    }
    return WorkshopPurchaseTotals(total, thisMonth)
}
