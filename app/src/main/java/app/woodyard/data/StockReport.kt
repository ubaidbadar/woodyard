package app.woodyard.data

import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Person
import app.woodyard.data.model.Pickup
import app.woodyard.util.Fmt
import java.time.LocalDate

/** One saved stock in, as the report needs it: who collected together and each pick-up. */
data class StockInRecord(
    val id: String,
    val date: LocalDate,
    val labourerIds: List<String>,
    val pickups: List<Pickup>,
)

/** A labourer's munn, in total or at one workshop. */
data class Collected(val id: String, val name: String, val kg: Double)

/** What was taken from one workshop: weight, what it charged, its average rate, and its advance after the last stock in. */
data class WorkshopStock(
    val id: String,
    val name: String,
    val kg: Double,
    val bill: Long,
    /** Average Rs per munn (several pick-ups may have different rates). */
    val ratePerMunn: Long,
    /** The workshop's advance left after its last stock in of the period; null when its ledger has no such line. */
    val advanceLeftAfter: Long?,
    val collectors: List<Collected>,
    /** A cash purchase (seller outside the workshops), not a workshop. */
    val direct: Boolean = false,
)

data class StockReport(
    val from: LocalDate,
    val to: LocalDate,
    val kg: Double,
    val bill: Long,
    val workshops: List<WorkshopStock>,
    val labourers: List<Collected>,
)

/** Where a purchase came from: a workshop, or a cash seller (the same name counts as the same seller). */
private val Pickup.sourceKey get() = if (isDirect) "cash:" + seller.orEmpty().trim().lowercase() else workshopId

/** Stock ins with no labourers are listed under this name, never dropped. */
const val NOT_RECORDED = "Not recorded"

/** A cash purchase whose seller's name was not typed. */
const val CASH_PURCHASE = "Cash purchase"

/**
 * Collected stock between [from] and [to]. Labourers of one stock in collect together, so every
 * pick-up is split equally between them (the same rule as wages). With [onlyLabourers] the report
 * counts just their shares, so weights and bills add up to what those labourers collected.
 */
fun buildStockReport(
    from: LocalDate,
    to: LocalDate,
    records: List<StockInRecord>,
    people: Map<String, Person>,
    ledgers: Map<String, List<LedgerLine>>,
    onlyLabourers: Set<String> = emptySet(),
): StockReport {
    val kgBy = HashMap<Pair<String, String>, Double>() // (workshop, labourer) -> kg
    val billBy = HashMap<String, Double>()
    val sellers = HashMap<String, String>() // cash source -> the seller's name
    records.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.forEach { r ->
        val ids = r.labourerIds.distinct().ifEmpty { listOf("") }
        val chosen = ids.filter { onlyLabourers.isEmpty() || it in onlyLabourers }
        if (chosen.isEmpty()) return@forEach
        r.pickups.forEach { p ->
            if (p.isDirect) sellers[p.sourceKey] = p.seller.orEmpty().trim().ifEmpty { CASH_PURCHASE }
            chosen.forEach { l -> kgBy.merge(p.sourceKey to l, p.kg / ids.size, Double::plus) }
            billBy.merge(p.sourceKey, p.bill.toDouble() * chosen.size / ids.size, Double::plus)
        }
    }
    fun name(id: String) = if (id.isEmpty()) NOT_RECORDED else people[id]?.name ?: "Labourer"
    val workshops = kgBy.keys.map { it.first }.distinct().map { wid ->
        val mine = kgBy.filterKeys { it.first == wid }
        val kg = mine.values.sum()
        val bill = Math.round(billBy[wid] ?: 0.0)
        WorkshopStock(
            wid, sellers[wid] ?: people[wid]?.name ?: "Workshop", kg, bill,
            if (kg > 0.0) Math.round(bill / (kg / 40.0)) else 0L,
            ledgers[wid]?.firstOrNull { !it.cancelled && it.title.startsWith("Stock in") && !it.date.isBefore(from) && !it.date.isAfter(to) }?.balanceAfter,
            mine.map { (k, v) -> Collected(k.second, name(k.second), v) }.sortedWith(compareBy<Collected> { it.name.lowercase() }),
            direct = wid in sellers,
        )
    }.sortedWith(compareByDescending<WorkshopStock> { it.kg }.thenBy { it.name.lowercase() })
    val labourers = kgBy.entries.groupBy { it.key.second }
        .map { (id, list) -> Collected(id, name(id), list.sumOf { it.value }) }
        .sortedWith(compareByDescending<Collected> { it.kg }.thenBy { it.name.lowercase() })
    return StockReport(from, to, kgBy.values.sum(), workshops.sumOf { it.bill }, workshops, labourers)
}

/** What the shared message holds besides munn, which is always in. */
data class StockShareOptions(
    val money: Boolean = true,
    val advance: Boolean = true,
    val who: Boolean = true,
)

/** The WhatsApp text. [title] is the period, like "Tuesday, 22 Dec 2026". */
fun stockReportText(title: String, r: StockReport, o: StockShareOptions): String = buildString {
    append("Stock report ").append(title)
    if (r.workshops.isEmpty()) {
        append("\n\nNo stock collected.")
        return@buildString
    }
    append("\nCollected: ").append(Fmt.munn(r.kg))
    if (o.money) append(" · ").append(Fmt.rs(r.bill))
    r.workshops.forEach { w ->
        append("\n\n").append(w.name).append(" · ").append(Fmt.munn(w.kg))
        if (o.money) append(" · ").append(Fmt.rs(w.bill)).append(" · ").append(Fmt.rs(w.ratePerMunn)).append(" per munn")
        if (o.who) append("\n").append(w.collectors.joinToString(", ") { it.name + " " + Fmt.munn(it.kg, unit = false) }).append(" munn")
        if (o.advance && w.advanceLeftAfter != null) append("\nAdvance left after: ").append(Fmt.rsMinus(w.advanceLeftAfter))
    }
    if (o.who) {
        append("\n\nBy labourer")
        r.labourers.forEach { append("\n").append(it.name).append(" · ").append(Fmt.munn(it.kg)) }
    }
}
