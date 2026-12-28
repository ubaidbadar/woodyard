package app.woodyard.data

import java.time.LocalDate
import app.woodyard.data.model.HALF
import app.woodyard.data.model.ONLY_MINE
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.priceOf
import app.woodyard.data.model.rentShare
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/*
 * What a truck earned and who gets it, in whole rupees. Line for line the same rules as the web portal's truck_money.ts:
 * both write to one database, so a change here must be made there too.
 *
 * A truck filled straight at the workshops has two sides. Collecting: the sawdust goes to your own business at the inside
 * price, less what it was bought for and the labour. Supply: it is sold to the buyer, less the inside price and the truck's
 * costs. A partner gets his percentage of his side. The inside price only divides the profit; it is never cash and never a sale.
 *
 * A truck can have both on it. Its sale, less the truck's costs, is then divided by weight between what came out of the warehouse and
 * what was bought for it, and each part follows its own rule.
 *
 * What came back is your stock again, at what it had cost and with the same partners. The truck then has only what the buyer kept,
 * with all of its costs and the rent of the way back.
 *
 * What leaves a warehouse knows how much of it was shared (Lots.kt): that part gets the sale by weight, less the truck's costs, and the
 * partner has his percentage of what is left after its cost. Stock ins from before that kept his share themselves, at an inside price.
 */

/** What one partner gets: [percent] of the [profit] on his side. */
data class Share(
    val partnerId: String, val role: PartnerRole, val percent: Long, val kg: Double, val profit: Long,
    /** When he collects: what was bought at the workshops he shares, their part of the labour, and what it was given at. */
    val pickups: List<Pickup>, val labour: Long, val inside: Long, val insideRate: Long,
    /** What of the bills of [pickups] came back as stock. */
    val back: Long = 0,
) {
    /** The odd rupee stays with the owner, and so does a loss. */
    val amount: Long = Math.floorDiv(profit * percent, 100L).coerceAtLeast(0L)
}

/** One workshop's part of the collecting side; [bill] is what the sawdust that did not come back had cost. */
data class WorkshopPart(val pickup: Pickup, val labour: Long, val inside: Long, val bill: Long = pickup.bill) {
    val profit get() = inside - bill - labour
}

/** An amount divided by weight, adding up to the rupee. */
fun splitBy(total: Long, weights: List<Double>): List<Long> {
    var left = total
    var weight = weights.sum()
    return weights.mapIndexed { i, w ->
        val part = if (i == weights.lastIndex) left else if (weight > 0) Math.round(left * w / weight) else 0L
        left -= part
        weight -= w
        part
    }
}

/** The workshops shared with one partner count together, a loss on one against the profit of another. */
private fun collectShare(partnerId: String, pickups: List<Pickup>, labour: Long, inside: Long, insideRate: Long, kept: Double = 1.0, back: Long = 0) =
    Share(partnerId, PartnerRole.Collect, pickups.first().partnerShare, pickups.sumOf { it.kg } * kept, inside - pickups.sumOf { it.bill } + back - labour, pickups, labour, inside, insideRate, back)

/** Who shares in a stock in that was saved with an inside price. [spent] is the wages and everything else paid to bring it, divided by weight over all of it. */
fun stockShares(pickups: List<Pickup>, spent: Long, insideRate: Long): List<Share> =
    if (insideRate <= 0) emptyList() else pickups.zip(splitBy(spent, pickups.map { it.kg })).filter { it.first.partnerId != null }.groupBy { it.first.partnerId!! }.map { (id, his) ->
        collectShare(id, his.map { it.first }, his.sumOf { it.second }, priceOf(his.sumOf { it.first.kg }, insideRate), insideRate)
    }

/**
 * This purchase with who shares its profit: what was chosen on it, or else for a workshop what was [agreed] when the truck was
 * saved, or what holds today. A cash purchase is shared only when that is chosen: it has no workshop to take it from.
 */
fun Pickup.sharedBy(people: Map<String, Person>, agreed: List<Pickup> = emptyList()): Pickup {
    val before = agreed.firstOrNull { it.workshopId == workshopId }
    val usual = if (isDirect) null else if (before != null) before.partnerId else people[workshopId]?.partnerId
    val partner = (chosen ?: usual)?.takeIf { it != ONLY_MINE } ?: return copy(partnerId = null)
    // One truck has one percentage for each partner, also for a workshop added to it later.
    return copy(partnerId = partner, partnerShare = agreed.firstOrNull { it.partnerId == partner }?.partnerShare ?: people[partner]?.sharePercent ?: HALF)
}

/** One owner's part of what left a warehouse: what it was sold for, after the truck's costs, and what of that is his. */
data class StockSide(val part: StockPart, val taking: Long) {
    val profit = taking - part.cost
    /** The odd rupee stays with the owner, and so does a loss. */
    val share: Long = if (part.partnerId == null) 0 else Math.floorDiv(profit * part.percent, 100L).coerceAtLeast(0L)
    val kept get() = profit - share
}

class TruckMoney(t: Truck) {
    val sale = t.drops.sumOf { it.amount }
    /** How much of the load the buyer kept, from 0 to 1. */
    private val gone = t.backPart
    private val kept = 1.0 - gone
    /** What of a [cost] is left on the truck. */
    private fun left(cost: Long) = if (kept == 1.0) cost else cost - Math.round(cost * gone)
    /** What the sawdust out of the warehouse had cost when it left, by whose it was. All yours while nothing there is shared. */
    val sent: List<StockPart> = if (t.straight) emptyList() else t.parts.ifEmpty { listOf(StockPart(null, HALF, t.stockKg, priceOf(t.stockKg, t.avgCostPerMunn))) }
    val stockSent = sent.sumOf { it.cost }
    /** The same, less what came back. */
    val stockCost = sent.sumOf { left(it.cost) }
    val sawdust = t.pickups.sumOf { left(it.bill) } + stockCost
    /** What the sawdust that came back had cost. */
    val back = t.pickups.sumOf { it.bill } + stockSent - sawdust
    val backRent = t.returned?.rent ?: 0L
    /** What it took to bring it to the buyer; [costs] has the labour of collecting too. */
    val sendCosts = t.loadingLabour + rentShare(t.rent, t.rentBy) + t.otherCosts.sumOf { it.amount } + backRent
    val costs = sendCosts + t.collectCost
    /** Before any partner gets his share. */
    val whole = sale - sawdust - costs

    /** It has two sides, with the inside price between them. */
    val sides = t.pickups.isNotEmpty() && (t.supplyPartnerId != null || t.pickups.any { it.partnerId != null })
    /** Someone shares in it. */
    val partners = sides || t.parts.any { it.partnerId != null }
    val inside = if (sides) priceOf(t.pickedKg * kept, t.insideRate) else 0L
    /** The sale after the truck's costs: the part of what came out of the warehouse, and of what was bought at the workshops. */
    private val takings = splitBy(sale - sendCosts, listOf(t.stockKg, t.pickedKg).let { if (t.straight) listOf(0.0, 1.0) else if (t.pickups.isEmpty()) listOf(1.0, 0.0) else it })
    val stockTaking = takings[0]
    val pickedTaking = takings[1]
    val collected: List<WorkshopPart> = t.pickups.map { it.kg }.let { kgs ->
        val labour = splitBy(t.collectCost, kgs)
        splitBy(inside, kgs).mapIndexed { i, moved -> WorkshopPart(t.pickups[i], labour[i], moved, left(t.pickups[i].bill)) }
    }
    val collectProfit get() = collected.sumOf { it.profit }
    val supply = pickedTaking - inside
    /** Out of a warehouse: whose sawdust it was. */
    val stockSides: List<StockSide> = sent.zip(splitBy(stockTaking, sent.map { it.kg })) { part, taking -> StockSide(part.copy(kg = part.kg * kept, cost = left(part.cost)), taking) }
    val shares: List<Share> = stockSides.filter { it.part.partnerId != null }.map {
        Share(it.part.partnerId!!, PartnerRole.Collect, it.part.percent, it.part.kg, it.profit, emptyList(), 0, it.taking, 0)
    } + if (!sides) emptyList() else collected.filter { it.pickup.partnerId != null }.groupBy { it.pickup.partnerId!! }.map { (id, his) ->
        collectShare(id, his.map { it.pickup }, his.sumOf { it.labour }, his.sumOf { it.inside }, t.insideRate, kept, his.sumOf { it.pickup.bill - it.bill })
    } + listOfNotNull(t.supplyPartnerId?.let { Share(it, PartnerRole.Supply, t.supplyShare, t.pickedKg * kept, supply, emptyList(), 0, inside, t.insideRate) })
    val shared = shares.sumOf { it.amount }
    /** Yours, after the partners. */
    val profit = whole - shared
}

/** What a partner may have of his [share] now: as much of it as the buyer has paid of the sale. */
fun readyPart(share: Long, paid: Long, sale: Long): Long = if (paid >= sale) share else share * paid / sale

/** Live trucks, newest first. They come newest saved first, so trucks of one day keep that order. */
private fun List<Truck>.newestFirst() = filterNot { it.cancelled }.sortedByDescending { it.date }

/** What the buyer gave for [d] when it was sent: all of it, or what was typed, and never more than the bill of that day. The factory may weigh less later: what he gave stays. */
fun Truck.paidOn(d: TruckDrop): Long = if (paidNow) d.amount else d.paid.coerceIn(0, maxOf(d.amount, d.sentBill - d.less).coerceAtLeast(0))

/**
 * How much of each drop of each truck is paid. What the buyer gave when it was sent is for that truck. All his other money pays
 * the oldest truck first, so what he still owes today, his balance, stands on the newest ones. A completed order has nothing open.
 */
fun List<Truck>.paidDrops(people: List<Person>): Map<String, List<Long>> {
    val owed = people.associateTo(HashMap()) { it.id to it.balance.coerceAtLeast(0) }
    return newestFirst().associate { t ->
        t.id to t.drops.map { d ->
            val open = if (t.completed != null) 0 else minOf(d.amount - t.paidOn(d), owed[d.buyerId] ?: 0).coerceAtLeast(0)
            owed[d.buyerId] = (owed[d.buyerId] ?: 0) - open
            d.amount - open
        }
    }
}

/** The same for each whole truck. */
fun List<Truck>.paid(people: List<Person>): Map<String, Long> = paidDrops(people).mapValues { it.value.sum() }

/**
 * One share of a partner: of a truck, or of a stock in, which has no [truck]. [ready]: what he may have of it now, all of it for a stock
 * in, and for a truck what the buyer's money has made ready; the rest waits. [due]: of what is ready, what he has not been paid.
 */
data class PartnerRow(val id: String, val date: LocalDate, val truck: Truck?, val share: Share, val ready: Long, val due: Long = 0) {
    val waiting get() = share.amount - ready
}

/** Who a partner had this sawdust from, when he collects, or who he sold it to. */
fun PartnerRow.others(people: Map<String, Person>): List<String> = when (share.role) {
    PartnerRole.Collect -> share.pickups.map { it.sourceName(people) }.ifEmpty { buyers(people) }
    PartnerRole.Supply -> buyers(people)
}.distinct()

private fun PartnerRow.buyers(people: Map<String, Person>) = truck?.drops.orEmpty().map { people[it.buyerId]?.name ?: "Buyer" }

/** A partner's shares, newest first; [trucks] and [stockIns] come newest saved first. What was paid to him pays the oldest one first too. */
fun Person.partnerRows(trucks: List<Truck>, paid: Map<String, Long>, stockIns: List<StockInRecord> = emptyList()): List<PartnerRow> {
    val bought = stockIns.flatMap { s -> s.shares.filter { it.partnerId == id }.map { PartnerRow(s.id, s.date, null, it, it.amount) } }
    val sent = trucks.newestFirst().flatMap { t ->
        val money = t.money
        money.shares.filter { it.partnerId == id }.map { PartnerRow(t.id, t.date, t, it, readyPart(it.amount, paid[t.id] ?: 0, money.sale)) }
    }
    val rows = (bought + sent).sortedByDescending { it.date }
    var left = (balance - rows.sumOf { it.waiting }).coerceAtLeast(0)
    return rows.map { row -> minOf(row.ready, left).let { due -> left -= due; row.copy(due = due) } }
}

/** What he can be paid now; below zero when he was paid more than that. */
val Person.readyNow: Long get() = balance - waiting

/** Partners with what waits for the buyers' money, so every list and payment counts only what is ready. A business without partners reads no trucks for it. */
@OptIn(ExperimentalCoroutinesApi::class)
fun Flow<List<Person>>.withWaiting(trucks: () -> Flow<List<Truck>>): Flow<List<Person>> = flatMapLatest { people ->
    if (people.none { it.type == PersonType.Partner }) flowOf(people)
    else trucks().map { all ->
        val paid = all.paid(people)
        people.map { p -> if (p.type == PersonType.Partner) p.copy(waiting = p.partnerRows(all, paid).sumOf { it.waiting }) else p }
    }
}
