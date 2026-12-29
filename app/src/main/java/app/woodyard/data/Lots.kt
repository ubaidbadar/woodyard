package app.woodyard.data

import app.woodyard.data.model.blendAverage
import app.woodyard.data.model.Truck
import app.woodyard.data.model.HALF
import app.woodyard.data.model.Person
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.stockValue
import java.time.LocalDate

/*
 * Whose sawdust is in a warehouse. Every stock in leaves a lot for each partner who shares it and one for what is only yours, and
 * whatever goes out takes the oldest first, so a sale knows by itself how much of it was shared and what that part cost.
 * Line for line the same rules as the web portal's lots.ts.
 */

/** What is still there of one stock in. [cost] is what that part cost in all, and only kept for shared sawdust: your own goes at its average. */
data class Lot(
    val id: String, val warehouseId: String, val date: LocalDate, /** When it was saved: the order within a day. 0 on a new one: now. */ val order: Long,
    val partnerId: String?, val percent: Long, val kg: Double, val cost: Long,
)

/** What an entry changes of one lot. */
data class LotDelta(val kg: Double, val cost: Long) {
    operator fun unaryMinus() = LotDelta(-kg, -cost)
}

/** One owner's part of what went out: a partner shares its profit, or it is only yours. */
data class StockPart(val partnerId: String?, val percent: Long, val kg: Double, val cost: Long)

/** What goes out: the [pieces] of lots it takes, oldest first. [parts] is empty while nothing in the warehouse is shared; then it all goes at the average, as always. */
class Taken(val pieces: List<Lot>, val parts: List<StockPart>) {
    val lots: Map<String, LotDelta> get() = pieces.filter { it.id.isNotEmpty() }.associate { it.id to LotDelta(-it.kg, -it.cost) }

    companion object { val None = Taken(emptyList(), emptyList()) }
}

private const val GRAM = 0.001
private val LONG_AGO = LocalDate.of(2000, 1, 1)

/** What [part] kg of a lot cost. The last of it takes what is left, so nothing is lost in rounding. */
private fun Lot.costOf(part: Double) = if (part >= kg - GRAM) cost else Math.round(cost * part / kg)

/** The lots as the warehouse really has them. Sawdust from before there were lots is the oldest and yours; what a weighing found missing went from the oldest. */
private fun List<Lot>.within(w: Warehouse): List<Lot> {
    val mine = filter { it.warehouseId == w.id && it.kg > GRAM }.sortedWith(compareBy({ it.date }, { it.order }, { it.id }))
    val loose = w.stockKg - mine.sumOf { it.kg }
    if (loose > GRAM) return listOf(Lot("", w.id, LONG_AGO, 0, null, HALF, loose, 0)) + mine
    var gone = -loose
    return mine.mapNotNull { lot ->
        val less = minOf(gone.coerceAtLeast(0.0), lot.kg)
        gone -= less
        lot.copy(kg = lot.kg - less, cost = lot.cost - lot.costOf(less)).takeIf { it.kg > GRAM }
    }
}

/** What [kg] out of warehouse [w] is made of. */
fun List<Lot>.take(w: Warehouse, kg: Double): Taken {
    val there = within(w)
    var need = kg
    val pieces = there.mapNotNull { lot ->
        val part = minOf(need, lot.kg)
        if (part <= GRAM) return@mapNotNull null
        need -= part
        lot.copy(kg = part, cost = lot.costOf(part))
    }
    val shared = there.filter { it.partnerId != null }
    if (shared.isEmpty()) return Taken(pieces, emptyList())
    // Yours is worth what the warehouse is worth less what the shared sawdust cost.
    val ownKg = there.filter { it.partnerId == null }.sumOf { it.kg }
    val own = Lot("", w.id, LONG_AGO, 0, null, HALF, ownKg, (w.stockValue - shared.sumOf { it.cost }).coerceAtLeast(0))
    return Taken(pieces, pieces.groupBy { it.partnerId to it.percent.takeIf { _ -> it.partnerId != null } }.map { (_, list) ->
        val part = list.sumOf { it.kg }
        StockPart(list.first().partnerId, list.first().percent, part, if (list.first().partnerId == null) own.costOf(part) else list.sumOf { it.cost })
    })
}

/** What is still in warehouse [w] of the lots [ids]. */
fun List<Lot>.leftOf(w: Warehouse, ids: Set<String>): Double = within(w).filter { it.id in ids }.sumOf { it.kg }

/** What of warehouse [w] is only yours now, and what is shared with a partner, with what each cost. Together they are its stock and its value. */
fun List<Lot>.owners(w: Warehouse): Pair<StockSum, StockSum> {
    val shared = within(w).filter { it.partnerId != null }.let { his -> StockSum(his.sumOf { it.kg }, his.sumOf { it.cost }) }
    return StockSum((w.stockKg - shared.kg).coerceAtLeast(0.0), (w.stockValue - shared.cost).coerceAtLeast(0)) to shared
}

/** The warehouse as it was before [old] took its sawdust out. All of that was there, also when what came in was cancelled since and the stock is below zero. */
fun Warehouse.with(old: Truck) = copy(stockKg = maxOf(stockKg + old.stockKg, old.stockKg), avgCostPerMunn = if (old.parts.isEmpty()) avgCostPerMunn else blendAverage(stockKg, avgCostPerMunn, old.stockKg, old.money.stockSent.toDouble()))

/** What a stock in leaves in the warehouse: one lot for each partner and percentage, and one for what is yours. [spent] is the wages and other costs, divided by weight. */
fun lotsOf(pickups: List<Pickup>, spent: Long, warehouseId: String, date: LocalDate): List<Lot> =
    pickups.zip(splitBy(spent, pickups.map { it.kg })).groupBy { (p, _) -> p.partnerId to p.partnerShare.takeIf { p.partnerId != null } }.map { (_, list) ->
        val first = list.first().first
        Lot("", warehouseId, date, 0, first.partnerId, first.partnerShare, list.sumOf { it.first.kg }, if (first.partnerId == null) 0 else list.sumOf { it.first.bill + it.second })
    }

/** What was moved, as lots of the warehouse it came to; [spent] on the way is part of what the shared sawdust cost. They keep their age. */
fun Taken.movedTo(warehouseId: String, spent: Long): List<Lot> {
    val joined = mutableListOf<Lot>()
    pieces.zip(splitBy(spent, pieces.map { it.kg })).forEach { (p, more) ->
        val lot = p.copy(id = "", warehouseId = warehouseId, order = 0, cost = if (p.partnerId == null) 0 else p.cost + more)
        val last = joined.lastOrNull()
        if (last != null && last.partnerId == lot.partnerId && (lot.partnerId == null || last.percent == lot.percent)) joined[joined.lastIndex] = last.copy(kg = last.kg + lot.kg, cost = last.cost + lot.cost)
        else joined += lot
    }
    return joined
}

// ---- Selling to another business of your own ----

private const val OWN = "biz-"

/** The person who stands for another business of the same owner, in each of the two. */
fun ownBusinessPerson(businessId: String) = OWN + businessId

/** The business this person stands for; null for everyone else. */
val Person.ownBusinessId: String? get() = id.takeIf { it.startsWith(OWN) }?.removePrefix(OWN)

/** Bought from another business of the same owner. */
val Pickup.fromOwn: Boolean get() = workshopId.startsWith(OWN)
