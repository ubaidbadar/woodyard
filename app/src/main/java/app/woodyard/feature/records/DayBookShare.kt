package app.woodyard.feature.records

import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.util.Fmt

/** Only entries about sawdust moving; money, wages and advances never go into the shared text. */
private val sharedKinds = setOf(EntryKind.StockIn, EntryKind.Truck, EntryKind.Move)

/**
 * The WhatsApp text for one day: total stocked in, then one line per stock in, truck or move
 * (time, what, and for a stock in the city, workshops and labourers). It has no rupee amounts,
 * because this text is meant for people outside the business.
 */
fun dayBookShareText(dayTitle: String, entries: List<Entry>): String {
    val shown = entries.filter { it.kind in sharedKinds && it.status != EntryStatus.Cancelled }
    val stockedIn = shown.filter { it.kind == EntryKind.StockIn }.sumOf { kotlin.math.abs(it.weightKg) }
    return buildString {
        append("Day book ").append(dayTitle)
        if (shown.isEmpty()) {
            append("\n\nNo stock in or truck entries.")
            return@buildString
        }
        if (stockedIn > 0.0) append("\nStocked in: ").append(Fmt.munn(stockedIn))
        append("\n")
        shown.forEach { e ->
            val detail = if (e.kind == EntryKind.StockIn) e.detail else e.detail.substringAfterLast(" · ")
            append("\n• ").append(listOf(e.time, e.title).filter { it.isNotBlank() }.joinToString(" · "))
            if (detail.isNotBlank()) append("\n  ").append(detail)
        }
    }
}
