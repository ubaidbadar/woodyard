package app.woodyard.data

import java.time.LocalDate
import app.woodyard.data.model.HALF
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Truck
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
 * A stock in from a shared workshop has the collecting side alone. The sawdust is then yours, so his share is ready on that day,
 * and it is part of what that sawdust cost you.
 */

/** What one partner gets: [percent] of the [profit] on his side. */
data class Share(
    val partnerId: String, val role: PartnerRole, val percent: Long, val kg: Double, val profit: Long,
    /** When he collects: what was bought at the workshops he shares, their part of the labour, and what it was given at. */
    val pickups: List<Pickup>, val labour: Long, val inside: Long, val insideRate: Long,
) {
    /** The odd rupee stays with the owner, and so does a loss. */
    val amount: Long = Math.floorDiv(profit * percent, 100L).coerceAtLeast(0L)
}

/** One workshop's part of the collecting side. */
data class WorkshopPart(val pickup: Pickup, val labour: Long, val inside: Long) {
    val profit get() = inside - pickup.bill - labour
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
private fun collectShare(partnerId: String, pickups: List<Pickup>, labour: Long, inside: Long, insideRate: Long) =
    Share(partnerId, PartnerRole.Collect, pickups.first().partnerShare, pickups.sumOf { it.kg }, inside - pickups.sumOf { it.bill } - labour, pickups, labour, inside, insideRate)

/** Who shares in a stock in. [spent] is the wages and everything else paid to bring it, divided by weight over all of it. */
fun stockShares(pickups: List<Pickup>, spent: Long, insideRate: Long): List<Share> =
    pickups.zip(splitBy(spent, pickups.map { it.kg })).filter { it.first.partnerId != null }.groupBy { it.first.partnerId!! }.map { (id, his) ->
        collectShare(id, his.map { it.first }, his.sumOf { it.second }, priceOf(his.sumOf { it.first.kg }, insideRate), insideRate)
    }

/** This purchase with who shares the workshop's profit: what was [agreed] when the truck was saved, or else what holds today. */
fun Pickup.sharedBy(people: Map<String, Person>, agreed: List<Pickup> = emptyList()): Pickup {
    val before = agreed.firstOrNull { it.workshopId == workshopId }
    val partner = (if (before != null) before.partnerId else people[workshopId]?.partnerId) ?: return copy(partnerId = null)
    // One truck has one percentage for each partner, also for a workshop added to it later.
    return copy(partnerId = partner, partnerShare = agreed.firstOrNull { it.partnerId == partner }?.partnerShare ?: people[partner]?.sharePercent ?: HALF)
}

class TruckMoney(t: Truck) {
    val sale = t.drops.sumOf { it.amount }
    val sawdust = if (t.straight) t.pickups.sumOf { it.bill } else priceOf(t.kg, t.avgCostPerMunn)
    /** What it took to bring it to the buyer; [costs] has the labour of collecting too. */
    val sendCosts = t.loadingLabour + rentShare(t.rent, t.rentBy) + t.otherCosts.sumOf { it.amount }
    val costs = sendCosts + t.collectCost
    /** Before any partner gets his share. */
    val whole = sale - sawdust - costs

    /** Someone shares in it. */
    val partners = t.straight && (t.supplyPartnerId != null || t.pickups.any { it.partnerId != null })
    val inside = if (partners) priceOf(t.kg, t.insideRate) else 0L
    val collected: List<WorkshopPart> = t.pickups.map { it.kg }.let { kgs ->
        val labour = splitBy(t.collectCost, kgs)
        splitBy(inside, kgs).mapIndexed { i, moved -> WorkshopPart(t.pickups[i], labour[i], moved) }
    }
    val collectProfit get() = collected.sumOf { it.profit }
    val supply = sale - inside - sendCosts
    val shares: List<Share> = if (!partners) emptyList() else
        collected.filter { it.pickup.partnerId != null }.groupBy { it.pickup.partnerId!! }.map { (id, his) ->
            collectShare(id, his.map { it.pickup }, his.sumOf { it.labour }, his.sumOf { it.inside }, t.insideRate)
        } + listOfNotNull(t.supplyPartnerId?.let { Share(it, PartnerRole.Supply, t.supplyShare, t.kg, supply, emptyList(), 0, inside, t.insideRate) })
    val shared = shares.sumOf { it.amount }
    /** Yours, after the partners. */
    val profit = whole - shared
}

/** What a partner may have of his [share] now: as much of it as the buyer has paid of the sale. */
fun readyPart(share: Long, paid: Long, sale: Long): Long = if (paid >= sale) share else share * paid / sale

/** Live trucks, newest first. They come newest saved first, so trucks of one day keep that order. */
private fun List<Truck>.newestFirst() = filterNot { it.cancelled }.sortedByDescending { it.date }

/**
 * How much of each drop of each truck is paid. A buyer's money pays the oldest truck first, so what he still owes today, his
 * balance, stands on the newest ones.
 */
fun List<Truck>.paidDrops(people: List<Person>): Map<String, List<Long>> {
    val owed = people.associateTo(HashMap()) { it.id to it.balance.coerceAtLeast(0) }
    return newestFirst().associate { t ->
        t.id to t.drops.map { d ->
            val open = minOf(d.amount, owed[d.buyerId] ?: 0)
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
    PartnerRole.Collect -> share.pickups.map { it.sourceName(people) }
    PartnerRole.Supply -> truck?.drops.orEmpty().map { people[it.buyerId]?.name ?: "Buyer" }
}.distinct()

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
