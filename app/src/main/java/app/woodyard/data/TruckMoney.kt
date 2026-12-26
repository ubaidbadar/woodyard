package app.woodyard.data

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
 * costs. A partner gets half of his side. The inside price only divides the profit; it is never cash and never a sale.
 */

/** What one partner gets of a truck, and what it is half of. */
data class Share(val partnerId: String, val role: PartnerRole, val kg: Double, val profit: Long, val amount: Long)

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

/** Half of a profit; the odd rupee stays with the owner, and so does a loss. */
private fun half(profit: Long) = Math.floorDiv(profit, 2L).coerceAtLeast(0L)

class TruckMoney(t: Truck) {
    val sale = t.drops.sumOf { it.amount }
    val sawdust = if (t.straight) t.pickups.sumOf { it.bill } else priceOf(t.kg, t.avgCostPerMunn)
    /** What it took to bring it to the buyer; [costs] has the labour of collecting too. */
    val sendCosts = t.loadingLabour + rentShare(t.rent, t.rentBy) + t.otherCosts.sumOf { it.amount }
    val costs = sendCosts + t.collectCost
    /** Before any partner gets his half. */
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
    // The workshops shared with one partner count together, a loss on one against the profit of another.
    val shares: List<Share> = if (!partners) emptyList() else
        collected.filter { it.pickup.partnerId != null }.groupBy { it.pickup.partnerId!! }.map { (id, his) ->
            val profit = his.sumOf { it.profit }
            Share(id, PartnerRole.Collect, his.sumOf { it.pickup.kg }, profit, half(profit))
        } + listOfNotNull(t.supplyPartnerId?.let { Share(it, PartnerRole.Supply, t.kg, supply, half(supply)) })
    val shared = shares.sumOf { it.amount }
    /** Yours, after the partners. */
    val profit = whole - shared
}

/** What a partner may have of his [share] now: as much of it as the buyer has paid of the sale. */
fun readyPart(share: Long, paid: Long, sale: Long): Long = if (paid >= sale) share else share * paid / sale

/** Live trucks, newest first. They come newest saved first, so trucks of one day keep that order. */
private fun List<Truck>.newestFirst() = filterNot { it.cancelled }.sortedByDescending { it.date }

/**
 * How much of each truck is paid. A buyer's money pays the oldest truck first, so what he still owes stands on the newest
 * ones. [owes] is a buyer's balance today.
 */
fun List<Truck>.paid(owes: (buyerId: String) -> Long): Map<String, Long> {
    val left = HashMap<String, Long>()
    val paid = HashMap<String, Long>()
    newestFirst().forEach { t ->
        t.drops.forEach { d ->
            val owed = left[d.buyerId] ?: owes(d.buyerId).coerceAtLeast(0)
            val open = minOf(d.amount, owed)
            left[d.buyerId] = owed - open
            paid[t.id] = (paid[t.id] ?: 0) + d.amount - open
        }
    }
    return paid
}

fun List<Truck>.paid(people: List<Person>): Map<String, Long> = people.associate { it.id to it.balance }.let { balances -> paid { balances[it] ?: 0 } }

/** [ready]: of his share, what the buyer's money has made ready; the rest waits. [due]: of what is ready, what he has not been paid. */
data class PartnerTruck(val truck: Truck, val share: Share, val ready: Long, val due: Long = 0) {
    val waiting get() = share.amount - ready
}

/** Who [partnerId] had this truck's sawdust from, when he collects, or who he sold it to. */
fun PartnerTruck.others(partnerId: String, people: Map<String, Person>): List<String> = when (share.role) {
    PartnerRole.Collect -> truck.pickups.filter { it.partnerId == partnerId }.map { it.sourceName(people) }
    PartnerRole.Supply -> truck.drops.map { people[it.buyerId]?.name ?: "Buyer" }
}.distinct()

/** A partner's trucks, newest first. What was paid to him pays the oldest one first too. */
fun Person.partnerTrucks(trucks: List<Truck>, paid: Map<String, Long>): List<PartnerTruck> {
    val rows = trucks.newestFirst().flatMap { t ->
        val money = t.money
        money.shares.filter { it.partnerId == id }.map { PartnerTruck(t, it, readyPart(it.amount, paid[t.id] ?: 0, money.sale)) }
    }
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
        people.map { p -> if (p.type == PersonType.Partner) p.copy(waiting = p.partnerTrucks(all, paid).sumOf { it.waiting }) else p }
    }
}
