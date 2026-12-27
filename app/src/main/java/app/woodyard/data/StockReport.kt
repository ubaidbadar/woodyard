package app.woodyard.data

import app.woodyard.util.Fmt
import app.woodyard.data.model.Cost
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.kgShare
import app.woodyard.data.model.Person
import app.woodyard.data.model.Pickup
import java.time.LocalDate

internal fun costPerMunn(cost: Long, kg: Double): Long = if (kg > 0) Math.round(cost / (kg / Fmt.KG_PER_MUNN)) else 0L

/** One saved stock in: who collected together, each pick-up, and all that was paid for it. */
data class StockInRecord(
    val id: String,
    val date: LocalDate,
    val labourerIds: List<String>,
    val pickups: List<Pickup>,
    val warehouseId: String = "",
    /** Rickshaw, loading, food: whatever else was typed. */
    val costs: List<Cost> = emptyList(),
    /** What each labourer earned, as it was worked out when it was saved. */
    val wages: Map<String, Long> = emptyMap(),
    val note: String = "",
    val photos: List<String> = emptyList(),
    /** The truck it went straight on; null when it is in a warehouse. */
    val truckId: String? = null,
    /** With a shared workshop: the price per munn to your own business. */
    val insideRate: Long = 0,
) {
    val kg get() = pickups.sumOf { it.kg }
    val sawdust get() = pickups.sumOf { it.bill }
    val wagesTotal get() = wages.values.sum()
    val otherCosts get() = costs.sumOf { it.amount }
    val total get() = sawdust + wagesTotal + otherCosts
    /** What one munn really cost, with everything in it. */
    val costPerMunn: Long get() = costPerMunn(total, kg)
    val kgEach get() = pickups.kgShare(labourerIds.size)
    /** What the partners get. What went straight on a truck is shared on that truck. */
    val shares: List<Share> by lazy(LazyThreadSafetyMode.NONE) { if (truckId != null) emptyList() else stockShares(pickups, wagesTotal + otherCosts, insideRate) }
    /**
     * It can be changed on its own page. Not what is on a truck (the truck is changed), what came from another business of yours
     * (it is saved in both), or what a partner already got his share of when it was bought.
     */
    val mayChange get() = truckId == null && shares.isEmpty() && pickups.none { it.fromOwn }
    /** What of it is shared with a partner, with its part of the wages and other costs: the same rule as its lots. */
    val inPartnership: StockSum get() = pickups.zip(splitBy(wagesTotal + otherCosts, pickups.map { it.kg })).filter { (p, _) -> p.partnerId != null }
        .let { his -> StockSum(his.sumOf { (p, _) -> p.kg }, his.sumOf { (p, spent) -> p.bill + spent }) }
}

/** Whose sawdust: all of it, only yours, or what a partner shares. */
enum class Whose(val label: String) { All("All"), Mine("Only mine"), Shared("Partnership") }

/** Whose a stock in is; [Whose.All] when some of it is yours and some is shared. */
val StockInRecord.whose: Whose
    get() = when (pickups.count { it.partnerId != null }) { 0 -> Whose.Mine; pickups.size -> Whose.Shared; else -> Whose.All }

/** The purchases of that part of it. */
fun StockInRecord.pickupsOf(whose: Whose): List<Pickup> = if (whose == Whose.All) pickups else pickups.filter { (it.partnerId != null) == (whose == Whose.Shared) }

/** Weight and cost of that part of it. The two parts are the whole, to the rupee. */
fun StockInRecord.partOf(whose: Whose): StockSum = when (whose) {
    Whose.All -> StockSum(kg, total)
    Whose.Shared -> inPartnership
    Whose.Mine -> StockSum(pickupsOf(whose).sumOf { it.kg }, total - inPartnership.cost)
}

/** Weight, and all that it cost. */
data class StockSum(val kg: Double, val cost: Long) {
    operator fun plus(o: StockSum) = StockSum(kg + o.kg, cost + o.cost)
}

/** What is only yours, and what is in partnership. Together they are all of it, to the rupee. */
fun List<StockInRecord>.mineAndShared(): Pair<StockSum, StockSum> {
    val shared = fold(StockSum(0.0, 0)) { sum, r -> sum + r.inPartnership }
    return StockSum(sumOf { it.kg } - shared.kg, sumOf { it.total } - shared.cost) to shared
}

/** What a labourer earns for [kg]. On a stock in that is changed ([old]) he keeps the rate it was saved with, whatever his rate is today. */
fun Person.wageIn(old: StockInRecord?, kg: Double, kgPerMunn: Double = Fmt.KG_PER_MUNN): Long {
    val now = wageFor(kg, kgPerMunn)
    val was = old?.wages?.get(id) ?: return now
    return if (wageFor(old.kgEach, kgPerMunn) == was) now else if (ratePerMunn == null || old.kgEach <= 0) was else Math.round(was * kg / old.kgEach)
}

/** Who a pick-up was from, in the words of the lists. */
fun Pickup.sourceName(people: Map<String, Person>): String =
    if (isDirect) seller.orEmpty().trim().ifEmpty { CASH_PURCHASE } else people[workshopId]?.name ?: "Workshop"

/** What the shared PDF of one stock in holds besides munn, which is always in. */
data class StockInShare(val rates: Boolean = true, val labourers: Boolean = true, val expenses: Boolean = true) {
    val all get() = rates && labourers && expenses
}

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
            if (kg > 0.0) Math.round(bill / (kg / Fmt.KG_PER_MUNN)) else 0L,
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

/** What the shared PDF holds besides munn, which is always in. */
data class StockShareOptions(
    val money: Boolean = true,
    val advance: Boolean = true,
    val who: Boolean = true,
)
