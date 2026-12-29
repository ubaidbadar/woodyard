package app.woodyard.data

import app.woodyard.data.model.Returned
import app.woodyard.data.model.restOf
import app.woodyard.data.model.Completed
import app.woodyard.data.model.ratePerMunnText
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Cost
import app.woodyard.data.model.kgShare
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.weOweMore
import app.woodyard.util.Fmt
import java.time.LocalDate

/** Changes to one person's running totals. Every field is *added* (Firestore `FieldValue.increment`). */
data class PersonDelta(
    val balance: Long = 0,
    val advanceGiven: Long = 0,
    val advanceUsed: Long = 0,
    val wagesEarned: Long = 0,
    val wagesSettled: Long = 0,
    val sold: Long = 0,
    val received: Long = 0,
) {
    operator fun plus(o: PersonDelta) = PersonDelta(
        balance + o.balance, advanceGiven + o.advanceGiven, advanceUsed + o.advanceUsed,
        wagesEarned + o.wagesEarned, wagesSettled + o.wagesSettled, sold + o.sold, received + o.received,
    )

    operator fun unaryMinus() = PersonDelta(-balance, -advanceGiven, -advanceUsed, -wagesEarned, -wagesSettled, -sold, -received)

    /** Only the fields that change, for the write and for undoing it on cancel. */
    fun asMap(): Map<String, Long> = mapOf(
        "balance" to balance, "advanceGiven" to advanceGiven, "advanceUsed" to advanceUsed,
        "wagesEarned" to wagesEarned, "wagesSettled" to wagesSettled, "sold" to sold, "received" to received,
    ).filterValues { it != 0L }

    companion object {
        fun from(map: Map<String, Any?>) = PersonDelta(
            map.long("balance"), map.long("advanceGiven"), map.long("advanceUsed"),
            map.long("wagesEarned"), map.long("wagesSettled"), map.long("sold"), map.long("received"),
        )
        private fun Map<String, Any?>.long(k: String) = (this[k] as? Number)?.toLong() ?: 0L
    }
}

/** Which running number a ledger line moves; the ledger shows it after the line. */
enum class Measure(val label: String) { Balance("Bal"), AdvanceLeft("Advance left"), WagesDue("Wages due") }

/** One line written to `people/{id}/lines`. The running balance is worked out when reading. */
data class LedgerPost(
    val personId: String,
    val title: String,
    val detail: String,
    val change: Long,
    val measure: Measure = Measure.Balance,
    val hasSlip: Boolean = false,
    /** Cash handed over on the spot (the balance does not move). */
    val paid: Long = 0,
)

/**
 * Everything one save changes, worked out once from a draft. The Firestore repository writes a
 * posting in one batch (works offline, no transaction needed) and stores its effects on the entry,
 * so cancelling an entry writes the exact opposite.
 */
data class Posting(
    val kind: EntryKind,
    val title: String,
    val detail: String,
    val amount: Long,
    val weightKg: Double,
    val date: LocalDate,
    val warehouseId: String? = null,
    val status: EntryStatus = EntryStatus.Done,
    val photos: List<String> = emptyList(),
    val refId: String? = null,
    val people: Map<String, PersonDelta> = emptyMap(),
    val ledger: List<LedgerPost> = emptyList(),
    /** Warehouse id → kg added (negative = taken out). */
    val stock: Map<String, Double> = emptyMap(),
    /** Warehouse id → what that stock cost, with the same sign. What arrives, or is taken back, changes the average cost there (same as the portal). */
    val cost: Map<String, Double> = emptyMap(),
    /** It left with its own cost, as shared sawdust does and a truck that is saved again, so what stays has another average. */
    val exact: Boolean = false,
    /** What it takes from the lots, and the lots it leaves (Lots.kt). */
    val lots: Map<String, LotDelta> = emptyMap(),
    val newLots: List<Lot> = emptyList(),
    /** Cash in hand change. */
    val cash: Long = 0,
    /** Counter fields in `months/{yyyy-MM}` (dots make nested maps: `byCity.{city id}`). */
    val month: Map<String, Double> = emptyMap(),
    /** Extra fields kept on the entry document (pick-ups, drops, costs). */
    val payload: Map<String, Any?> = emptyMap(),
    /** People this entry is about; Search and ledgers use it. */
    val personIds: List<String> = people.keys.toList(),
)

/** The business rules for every save, in one place, with no Firebase code (easy to test). */
object Postings {
    /** Stops a second copy of a person: same name in the same city, or the same phone. */
    fun checkDuplicate(person: Person, others: Collection<Person>) {
        val phone = person.phone.filter(Char::isDigit).takeLast(10)
        others.filter { it.id != person.id }.forEach { o ->
            if (o.names.sameAs(person.names) && o.cityId == person.cityId)
                throw UserError("${o.name} in ${o.city} is already added. Open them from People.", "name")
            if (phone.length == 10 && o.phone.filter(Char::isDigit).takeLast(10) == phone)
                throw UserError("This phone is already saved for ${o.name}.", "phone")
        }
    }

    /** The first ledger line of someone added with a balance from before the app. */
    fun openingLine(personId: String, opening: Long) = LedgerPost(personId, "Opening balance", "before the app", opening)

    /** Rs 10 crore: no single entry in this business is that big. */
    const val MAX_AMOUNT = 100_000_000L

    private fun week(d: LocalDate) = ((d.dayOfMonth - 1) / 7).coerceAtMost(3)
    private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

    /** Day book line under a stock in: where it went, what it was bought from, and who collected. */
    fun stockInDetail(city: String, workshops: Int, labourers: List<String>, cashPurchases: Int = 0, own: String? = null) = listOfNotNull(
        city,
        plural(workshops, "workshop").takeIf { workshops > 0 },
        own,
        plural(cashPurchases, "cash purchase").takeIf { cashPurchases > 0 },
        labourers.joinToString(", ").ifEmpty { null },
    ).joinToString(" · ")

    /**
     * A cash purchase paid later needs a saved person to owe. Finds that seller among "Others" by name or
     * phone, or makes a new one. Returns the draft pointing at them and the people still to be saved.
     */
    fun resolveSellers(d: StockInDraft, people: Collection<Person>, into: Warehouse, newId: () -> String): Pair<StockInDraft, List<Person>> =
        resolveSellers(d.pickups, people, into, newId).let { (pickups, added) -> d.copy(pickups = pickups) to added }

    fun resolveSellers(list: List<Pickup>, people: Collection<Person>, into: Warehouse?, newId: () -> String): Pair<List<Pickup>, List<Person>> {
        val added = mutableListOf<Person>()
        fun digits(s: String) = s.filter(Char::isDigit).takeLast(10)
        val pickups = list.map { p ->
            if (!p.isDirect || p.paidCash) return@map p
            val name = p.seller.orEmpty().trim()
            if (name.isEmpty()) throw UserError("Type the seller's name to pay later")
            val phone = digits(p.sellerPhone)
            val all = people + added
            val known = all.firstOrNull {
                it.type == PersonType.Other && (it.names.sameAs(Names(name)) || (phone.length == 10 && digits(it.phone) == phone))
            }
            val seller = known ?: Person(newId(), name, PersonType.Other, into?.city.orEmpty(), phone = p.sellerPhone.trim(), cityId = into?.cityId.orEmpty(), cityNames = into?.cityNames ?: Names()).also { new ->
                all.firstOrNull { it.names.sameAs(Names(name)) && it.cityId == into?.cityId.orEmpty() }?.let {
                    throw UserError("${it.name} is already saved as a ${it.type.label.lowercase()}. Add a surname or area to the seller's name.")
                }
                // Without a field, so the message shows above Save.
                try { checkDuplicate(new, all) } catch (e: UserError) { throw UserError(e.message.orEmpty()) }
                added += new
            }
            p.copy(workshopId = seller.id)
        }
        return pickups to added
    }

    /** The workshops whose rate in this stock in is not their usual one: it becomes the usual rate. A rate that [old] already had is no new one. */
    fun newRates(d: StockInDraft, people: Map<String, Person>, old: StockInRecord? = null): Map<String, Long> =
        newRates(d.pickups.filter { !it.isDirect }.map { it.workshopId to it.ratePerMunn }, people)
            .filterNot { (id, rate) -> old?.pickups.orEmpty().any { it.workshopId == id && it.ratePerMunn == rate } }

    /**
     * Before [old] is changed: it must be one that can be, and what already left its warehouse [from] cannot be taken out of it. [kg] is
     * what stays there of it, and [ids] are its own among the [lots]; a stock in from before there were lots has none, and counts as the last to leave.
     */
    fun checkChange(old: StockInRecord, from: Warehouse?, kg: Double, lots: List<Lot>, ids: Set<String>) {
        if (!old.mayChange) throw UserError("Cancel this entry and save it again.")
        if (from == null || kg >= old.kg) return
        val gone = (old.kg - if (ids.isEmpty()) from.stockKg else lots.leftOf(from, ids)).coerceIn(0.0, old.kg)
        if (kg < gone - 0.001) throw UserError("${Fmt.munn(gone)} of this stock already left ${from.name}.")
    }

    /** The same for a truck: its buyers, and the workshops it was filled at. */
    fun newRates(t: Truck, people: Map<String, Person>, old: Truck? = null): Map<String, Long> {
        val agreed = old?.rates().orEmpty().toSet()
        return newRates(t.rates(), people).filterNot { (id, rate) -> (id to rate) in agreed }
    }

    private fun Truck.rates() = pickups.filter { !it.isDirect }.map { it.workshopId to it.ratePerMunn } + drops.map { it.buyerId to it.ratePerMunn }

    private fun newRates(rates: List<Pair<String, Long>>, people: Map<String, Person>): Map<String, Long> =
        rates.filter { it.second > 0 }.toMap().filter { (id, rate) -> people[id]?.let { it.ratePerMunn != rate } == true }

    /** A partner's line in his ledger: what of, and how it was worked out. */
    private fun shareLine(what: String, s: Share) = LedgerPost(s.partnerId, "$what · ${Fmt.munn(s.kg)}", "${s.percent}% of ${Fmt.rs(s.profit.coerceAtLeast(0))}", s.amount)

    /** Without a [warehouse] the sawdust went straight on truck [onto], and is shared there. [old] is the one it takes the place of. */
    fun stockIn(d: StockInDraft, people: Map<String, Person>, warehouse: Warehouse?, kgPerMunn: Double, onto: Truck? = null, old: StockInRecord? = null): Posting {
        if (d.pickups.isEmpty()) throw UserError("Add at least one pick-up")
        if (d.pickups.any { !it.isDirect && it.workshopId.isBlank() }) throw UserError("Choose the workshop")
        if (d.pickups.any { !it.paidCash && it.workshopId.isBlank() }) throw UserError("Type the seller's name to pay later")
        if (d.pickups.any { p -> p.paidPart?.let { it <= 0 || it >= p.bill } == true }) throw UserError("The part paid now must be less than the bill.")
        notFuture(d.date)
        val kg = d.pickups.sumOf { it.kg }
        val deltas = mutableMapOf<String, PersonDelta>()
        val lines = mutableListOf<LedgerPost>()
        val collectors = if (d.labourerIds.isEmpty()) "" else plural(d.labourerIds.size, "labourer")
        d.pickups.filter { it.workshopId.isNotBlank() }.groupBy { it.workshopId }.forEach { (id, list) ->
            val seller = people[id]
            val workshop = seller == null || seller.type == PersonType.Workshop
            val measure = if (workshop) Measure.AdvanceLeft else Measure.Balance
            val title = "Stock in · ${Fmt.munn(list.sumOf { it.kg })}"
            val slip = d.slipPhotos.isNotEmpty() || list.any { it.photos.isNotEmpty() }
            val owed = list.sumOf { it.onAccount }
            val paid = list.sumOf { it.cashPaid }
            // A workshop's balance is its advance with us; anyone else's is what we owe them.
            val change = if (workshop) -owed else owed
            deltas[id] = PersonDelta(balance = change, advanceUsed = if (workshop) owed else 0)
            val how = if (paid == 0L) "" else if (owed > 0) "part paid in cash" else "paid in cash"
            lines += LedgerPost(id, title, listOf(collectors, how).filter { it.isNotEmpty() }.joinToString(" · "), change, measure, slip, paid)
        }
        var wages = 0L
        val share = d.pickups.kgShare(d.labourerIds.size)
        d.labourerIds.forEach { lid ->
            val wage = people[lid]?.wageIn(old, share, kgPerMunn) ?: 0L
            wages += wage
            deltas[lid] = (deltas[lid] ?: PersonDelta()) + PersonDelta(balance = wage, wagesEarned = wage)
            lines += LedgerPost(lid, "Wages · stock in", Fmt.munn(share), wage, Measure.Balance)
        }
        val bills = d.pickups.sumOf { it.bill }
        val cashBills = d.pickups.sumOf { it.cashPaid }
        val costs = d.costs.sumOf { it.amount }
        // His share is worked out when it is sold, and that needs what it cost.
        if (d.pickups.any { it.partnerId != null && it.ratePerMunn <= 0 }) throw UserError("Type the rate")
        val workshops = d.pickups.filterNot { it.isDirect }.map { it.workshopId }.distinct()
        val byCity = d.pickups.groupBy { people[it.workshopId]?.cityId?.ifBlank { null } ?: "Other" }
            .mapKeys { "byCity.${it.key}" }.mapValues { (_, l) -> l.sumOf { it.kg } }
        return Posting(
            EntryKind.StockIn, "Stock in · ${Fmt.munn(kg)}",
            stockInDetail(if (warehouse != null) warehouse.city else onto?.title ?: "Truck", workshops.size, d.labourerIds.map { people[it]?.name ?: "Labourer" }, d.pickups.count { it.isDirect && !it.fromOwn }, d.pickups.firstOrNull { it.fromOwn }?.seller),
            -(bills + costs), kg, d.date, warehouse?.id, refId = onto?.id, photos = d.slipPhotos + d.pickups.flatMap { it.photos },
            people = deltas, ledger = lines, stock = if (warehouse != null) mapOf(warehouse.id to kg) else emptyMap(),
            // All that was paid or is owed for this sawdust.
            cost = if (warehouse != null) mapOf(warehouse.id to (bills + wages + costs).toDouble()) else emptyMap(),
            newLots = if (warehouse != null) lotsOf(d.pickups, wages + costs, warehouse.id, d.date) else emptyList(),
            cash = -(costs + cashBills),
            month = mapOf("bought" to bills.toDouble(), "boughtKg" to kg, "wages" to wages.toDouble(), "costs" to costs.toDouble()) + byCity,
            payload = mapOf(
                "pickups" to d.pickups.map { it.asMap() },
                "costs" to d.costs.map { mapOf("label" to it.label, "amount" to it.amount) },
                "labourerIds" to d.labourerIds, "note" to d.note,
            ),
        )
    }

    /** What was bought at the workshops for a truck, as a stock in that went into no warehouse. */
    fun purchaseOf(t: Truck) = StockInDraft(
        "", t.date, emptyList(), t.pickups, listOfNotNull(Cost("Labour, rickshaw", t.collectCost).takeIf { t.collectCost > 0 }), emptyList(), "",
    )

    /** The sale and what it took to send it. What was bought at the workshops for it is a stock in of its own ([purchaseOf]). */
    fun truck(t: Truck, people: Map<String, Person>, warehouse: Warehouse?, taken: Taken = Taken.None): Posting {
        notFuture(t.date)
        val money = t.money
        if (money.sides && t.insideRate <= 0) throw UserError("Type the price to your own business", "insideRate")
        if (t.pickups.any { it.ratePerMunn <= 0 }) throw UserError("Type the rate")
        if (warehouse != null && t.stockKg > warehouse.stockKg + 0.001) throw UserError("Only ${Fmt.munn(warehouse.stockKg)} in ${warehouse.name}", "kg")
        // Two drops for one buyer count together.
        val sold = t.drops.groupBy { it.buyerId }.mapValues { (_, d) ->
            val paid = d.sumOf(t::paidOn)
            d.sumOf { it.amount }.let { PersonDelta(balance = it - paid, sold = it, received = paid) }
        }
        // A partner can have both sides of one truck.
        val shared = money.shares.groupBy { it.partnerId }.mapValues { (_, s) -> s.sumOf { it.amount }.let { PersonDelta(balance = it, wagesEarned = it) } }
        val number = if (t.soldTo != null || t.number.isEmpty()) "" else "${t.number} · "
        // In a buyer's account the line says which of his trucks it was.
        val which = if (t.serial > 0) "#${t.serial} · " else ""
        val lines = t.drops.map {
            val less = if (it.less > 0) " · ${Fmt.rs(it.less)} less" else ""
            val back = if (it.backKg > 0) " · ${Fmt.munn(it.backKg)} came back" else ""
            LedgerPost(it.buyerId, "${if (t.soldTo == null) "Sawdust" else t.title} · ${Fmt.munn(it.billKg)}", "$which${number}Rs ${it.ratePerMunn} per munn$less$back", it.amount - t.paidOn(it), hasSlip = t.slipPhotos > 0, paid = t.paidOn(it))
        } + money.shares.map { shareLine(t.title, it) }
        val buyers = sold.entries.associate { (id, d) -> "topBuyers.${people[id]?.name ?: id}" to d.sold.toDouble() }
        val delivered = t.step == TruckStep.Delivered
        // The way back is paid on the day it came back, by an entry of its own ([cameBack]).
        val costs = money.sendCosts - money.backRent
        return Posting(
            EntryKind.Truck, if (t.soldTo != null) t.title else t.name(people),
            if (t.soldTo != null) "${Fmt.munn(t.kg)} · ${if (t.paidNow) "paid in cash" else "to be paid"}" else "$number${Fmt.munn(t.kg)} to ${plural(t.drops.size, "buyer")} · ${if (delivered) "delivered" else "on road"}",
            t.sale, -restOf(t.kg, t.backKg), t.date, warehouse?.id, if (delivered) EntryStatus.Done else EntryStatus.OnRoad, refId = t.id,
            people = sold + shared, ledger = lines, stock = if (warehouse != null) mapOf(warehouse.id to -t.stockKg) else emptyMap(),
            cost = if (warehouse != null) mapOf(warehouse.id to -money.stockSent.toDouble()) else emptyMap(),
            exact = t.parts.isNotEmpty(), lots = taken.lots,
            cash = t.drops.sumOf(t::paidOn) - costs,
            month = mapOf(
                "sales" to t.sale.toDouble(), "soldKg" to restOf(t.kg, t.backKg), "trucks" to if (t.soldTo == null) 1.0 else 0.0, "profit" to t.profit.toDouble(),
                "costs" to costs.toDouble(), "weekly.${week(t.date)}" to t.profit.toDouble(),
            ) + (if (money.shared > 0) mapOf("shares" to money.shared.toDouble()) else emptyMap()) + buyers,
            // With other sawdust on the truck, less than all of it left the warehouse.
            payload = if (t.stockKg > 0 && t.pickups.isNotEmpty()) mapOf("stockKg" to t.stockKg) else emptyMap(),
        )
    }

    /** No entries for days that have not come yet (they would change cash today). */
    private fun notFuture(date: LocalDate) {
        if (date.isAfter(LocalDate.now())) throw UserError("The date cannot be after today.", "date")
    }

    /** Guards against a slip of the finger (Rs 10 crore and more). */
    private fun sane(amount: Long, field: String) {
        if (amount >= MAX_AMOUNT) throw UserError("That is too much. Check the amount.", field)
    }

    /** Validate before creating the workshop so the advance can be saved in the same operation. */
    fun initialWorkshopAdvance(p: Person, amount: Long, date: LocalDate = LocalDate.now()): Posting? {
        if (amount == 0L) return null
        if (p.type != PersonType.Workshop || amount < 0) throw UserError("Check the advance amount.", "advanceNow")
        sane(amount, "advanceNow")
        return payment(PaymentDraft(p.id, false, amount, PayMethod.Cash, true, null, emptyList(), date), p)
    }

    fun payment(d: PaymentDraft, p: Person): Posting {
        if (d.amount <= 0) throw UserError("Type the amount", "amount")
        sane(d.amount, "amount"); notFuture(d.date)
        val advance = d.isAdvance && !d.moneyIn
        // Paying someone (or giving advance) means we owe them less; taking money means we owe them more.
        val change = if (d.moneyIn) p.weOweMore(d.amount) else -p.weOweMore(d.amount)
        val delta = when {
            advance -> PersonDelta(balance = change, advanceGiven = d.amount)
            p.type == PersonType.Buyer && d.moneyIn -> PersonDelta(balance = change, received = d.amount)
            (p.type == PersonType.Labourer || p.type == PersonType.Partner) && !d.moneyIn -> PersonDelta(balance = change, wagesSettled = d.amount)
            p.type == PersonType.Workshop && d.moneyIn -> PersonDelta(balance = change, advanceUsed = d.amount)
            else -> PersonDelta(balance = change)
        }
        val how = d.method.label.lowercase()
        val title = when { advance -> "Advance given · $how"; d.moneyIn -> "Payment taken · $how"; else -> "Payment given · $how" }
        val signed = if (d.moneyIn) d.amount else -d.amount
        return Posting(
            if (d.moneyIn) EntryKind.MoneyIn else if (advance) EntryKind.Advance else EntryKind.MoneyOut,
            (if (d.moneyIn) "Payment from " else if (advance) "Advance to " else "Payment to ") + p.name,
            how, signed, 0.0, d.date, photos = d.photos, refId = d.linkTo,
            people = mapOf(p.id to delta),
            ledger = listOf(LedgerPost(p.id, title, if (d.photos.isNotEmpty()) "Receipt photo" else "", delta.balance,
                if (advance && p.type == PersonType.Workshop) Measure.AdvanceLeft else Measure.Balance, d.photos.isNotEmpty())),
            cash = if (d.method == PayMethod.Cash) signed else 0,
            payload = mapOf("method" to d.method.name),
        )
    }

    /** [p] as if payment [d] had never been saved: the page that changes it counts from there. */
    fun without(d: PaymentDraft, p: Person): Person = payment(d, p).people.getValue(p.id).let {
        p.copy(balance = p.balance - it.balance, advanceGiven = p.advanceGiven - it.advanceGiven, advanceUsed = p.advanceUsed - it.advanceUsed, wagesSettled = p.wagesSettled - it.wagesSettled, received = p.received - it.received)
    }

    fun wages(d: WagesDraft, p: Person): Posting {
        if (d.fromAdvance > p.advanceLeft) throw UserError("Only ${Fmt.rs(p.advanceLeft)} advance is left", "fromAdvance")
        val total = d.fromAdvance + d.cash
        if (total <= 0) throw UserError("Type the amount", "cash")
        sane(total, "cash")
        // The advance already lowered his balance when it was given, so only the cash moves it now.
        return Posting(
            EntryKind.Wages, "Wages paid · ${p.name}", if (d.fromAdvance > 0) "cut from advance" else "cash",
            -d.cash, 0.0, LocalDate.now(),
            people = mapOf(p.id to PersonDelta(balance = -d.cash, advanceUsed = d.fromAdvance, wagesSettled = total)),
            ledger = listOf(LedgerPost(p.id, "Wages paid", if (d.fromAdvance > 0) "${Fmt.rs(d.fromAdvance)} from advance" else "cash", -d.cash, Measure.Balance)),
            cash = -d.cash,
        )
    }

    fun expense(d: ExpenseDraft, typeName: String, paidTo: Person?): Posting {
        if (d.amount <= 0) throw UserError("Type the amount", "amount")
        sane(d.amount, "amount"); notFuture(d.date)
        // Pay later with nobody named would save an unpaid bill that no one is owed: the money would vanish.
        if (!d.paidNow && paidTo == null) throw UserError("Choose who you will pay", "paidToId")
        val owe = paidTo?.weOweMore(d.amount) ?: 0
        return Posting(
            EntryKind.Expense, listOfNotNull(typeName, paidTo?.name?.substringBefore(' ')).joinToString(" · "),
            if (d.paidNow) "cash" else "pay later", -d.amount, 0.0, d.date, d.warehouseId,
            if (d.paidNow) EntryStatus.Paid else EntryStatus.Unpaid, d.photos, d.truckId,
            // Pay later: we owe them, so it goes on their ledger.
            people = if (!d.paidNow && paidTo != null) mapOf(paidTo.id to PersonDelta(balance = owe, advanceUsed = if (paidTo.type == PersonType.Workshop) d.amount else 0)) else emptyMap(),
            ledger = if (!d.paidNow && paidTo != null) listOf(LedgerPost(paidTo.id, typeName, "to pay", owe)) else emptyList(),
            cash = if (d.paidNow) -d.amount else 0,
            month = mapOf("expenses" to d.amount.toDouble(), "costsByType.$typeName" to d.amount.toDouble(), "profit" to -d.amount.toDouble()),
            payload = mapOf("typeId" to d.typeId),
        )
    }

    fun move(from: Warehouse, to: Warehouse, kg: Double, truck: String?, cost: Long, taken: Taken = Taken.None): Posting {
        if (from.id == to.id) throw UserError("Choose two different warehouses", "toId")
        if (kg <= 0) throw UserError("Type the weight", "munn")
        if (kg > from.stockKg) throw UserError("Only ${Fmt.munn(from.stockKg)} in ${from.name}", "munn")
        // The sawdust keeps its cost, and the move cost is added to it at the new warehouse. Stock whose cost is not known counts as the stock it joins.
        val worth = if (taken.parts.isNotEmpty()) taken.parts.sumOf { it.cost }.toDouble() else kg / Fmt.KG_PER_MUNN * (from.avgCostPerMunn.takeIf { it > 0 } ?: to.avgCostPerMunn)
        return Posting(
            EntryKind.Move, "Moved to ${to.city}", listOfNotNull(truck?.let { "truck $it" }).joinToString(),
            -cost, -kg, LocalDate.now(), from.id,
            stock = mapOf(from.id to -kg, to.id to kg), cash = -cost,
            payload = mapOf("toWarehouseId" to to.id),
            cost = mapOf(from.id to -worth, to.id to worth + cost), exact = taken.parts.isNotEmpty(), lots = taken.lots, newLots = taken.movedTo(to.id, cost),
            month = if (cost > 0) mapOf("costs" to cost.toDouble()) else emptyMap(),
        )
    }

    fun correction(w: Warehouse, countedKg: Double, reason: String): Posting {
        val diff = countedKg - w.stockKg
        return Posting(
            EntryKind.Correction, "Correction: sawdust ${reason.lowercase()}", "after weighing", 0, diff, LocalDate.now(), w.id,
            stock = mapOf(w.id to diff), payload = mapOf("countedKg" to countedKg, "reason" to reason),
        )
    }

    /** Truck as saved when it leaves: on the road, with the warehouse's average cost. */
    fun newTruck(id: String, d: TruckDraft, warehouse: Warehouse?, taken: Taken = Taken.None) = Truck(
        id, d.number.trim().uppercase(), d.warehouseId, d.ownerId, d.driver.trim(), d.kg, d.drops,
        d.loadingLabour, d.rent, d.rentBy, d.otherCosts, warehouse.wholeAverage, TruckStep.OnRoad, d.date,
        photos = d.slipPhotos, pickups = d.pickups, collectCost = d.collectCost, insideRate = d.insideRate, supplyPartnerId = d.supplyPartnerId, supplyShare = d.supplyShare, parts = taken.parts,
    )

    /** [old] with what was changed: it keeps its time, whether it has arrived, its photos and the cost it was sent at. */
    fun changedTruck(old: Truck, d: TruckDraft, warehouse: Warehouse?, taken: Taken = Taken.None): Truck = newTruck(old.id, d, warehouse, taken).copy(
        time = old.time, step = old.step, photos = old.photos + d.slipPhotos,
        avgCostPerMunn = when (warehouse?.id) { null -> 0; old.warehouseId -> old.avgCostPerMunn; else -> warehouse.wholeAverage },
    )

    // ---------- The order: the factory's weight, completing it and opening it again ----------

    /** A completed order stays as it is. */
    fun checkOpen(t: Truck?) {
        if (t?.completed != null) throw UserError("This order is completed. Reopen it first.")
    }

    /** [t] reached the factory: [weights] has what each buyer weighed and which weight he pays for. */
    fun reached(t: Truck, weights: List<DropWeight>): Truck {
        checkOpen(t); checkOut(t)
        if (weights.size != t.drops.size || weights.any { it.kg <= 0 }) throw UserError("Type the weight", "kg")
        return t.copy(step = TruckStep.Delivered, drops = t.drops.zip(weights) { d, w ->
            d.copy(receivedKg = w.kg, byFactory = w.byFactory).also { sane(it.bill, "kg") }
        })
    }

    /**
     * [t] is finished: each buyer pays the [nets] amount for his drop and the rest of the bill is let go. [paid] is what he
     * has paid of it so far. The second is what he gives now, for each drop.
     */
    fun completed(t: Truck, nets: List<Long>, paid: List<Long>, date: LocalDate = LocalDate.now()): Pair<Truck, List<Long>> {
        checkOpen(t)
        if (t.cancelled || t.soldTo != null) throw UserError("This truck was cancelled.")
        if (t.allBack) throw UserError("All of it came back.")
        if (t.drops.isEmpty() || t.drops.any { it.ratePerMunn <= 0 }) throw UserError("Type the rate")
        t.drops.forEachIndexed { i, d ->
            if (nets[i] <= 0) throw UserError("Type the amount", netField(i))
            if (nets[i] > d.bill) throw UserError("It cannot be more than the bill.", netField(i))
            if (nets[i] < paid[i]) throw UserError("${Fmt.rs(paid[i])} is already received.", netField(i))
        }
        val done = t.copy(
            step = TruckStep.Delivered, drops = t.drops.mapIndexed { i, d -> d.copy(less = d.bill - nets[i]) },
            completed = Completed(date, lessBefore = t.drops.map { it.less }),
        )
        return done to nets.zip(paid) { net, before -> net - before }
    }

    /** The order is open again. The money that was taken stays; what was let go to complete it is owed again. */
    fun reopened(t: Truck): Truck {
        val done = t.completed ?: throw UserError("This order is open.")
        return t.copy(completed = null, drops = t.drops.mapIndexed { i, d -> d.copy(less = done.lessBefore.getOrElse(i) { 0 }) })
    }

    // ---------- A truck that came back ----------

    /** Before anything else of [t] is changed: what came back is in the stock already. */
    fun checkOut(t: Truck?) {
        if (t?.returned != null) throw UserError("This truck came back. Cancel its return in the Day book first.")
    }

    /** [t] came back with [backs] kg of each buyer's part, into warehouse [into]. He pays only for what he kept. */
    fun returned(t: Truck, backs: List<Double>, rent: Long, into: String, date: LocalDate = LocalDate.now()): Truck {
        checkOpen(t); checkOut(t)
        if (t.cancelled || t.soldTo != null) throw UserError("This truck was cancelled.")
        if (backs.size != t.drops.size || backs.all { it <= 0 }) throw UserError("Type the weight", "kg")
        t.drops.zip(backs) { d, back -> if (back > maxOf(d.kg, d.receivedKg ?: 0.0) + 0.001) throw UserError("It is more than you sent.", "kg") }
        sane(rent, "rent")
        return t.copy(step = TruckStep.Delivered, drops = t.drops.zip(backs) { d, back -> d.copy(backKg = back) }, returned = Returned(date, rent, into))
    }

    /** What came back of [t] goes into the warehouse: at what it had cost, and shared with the partners it was bought with. The workshops are not in it: their bills stay. */
    fun cameBack(t: Truck, people: Map<String, Person>, into: Warehouse): Posting {
        val what = checkNotNull(t.returned)
        val money = t.money
        fun back(cost: Long) = Math.round(cost * t.backPart)
        val parts = t.pickups.map { StockPart(it.partnerId, it.partnerShare, it.kg, it.bill) } + money.sent
        val whole = parts.sumOf { it.kg }
        val lots = parts.groupBy { p -> p.partnerId to p.percent.takeIf { p.partnerId != null } }.map { (_, list) ->
            val first = list.first()
            Lot("", into.id, what.date, 0, first.partnerId, first.percent, list.sumOf { it.kg } / whole * t.backKg, if (first.partnerId == null) 0 else list.sumOf { back(it.cost) })
        }
        val kg = t.backKg
        return Posting(
            EntryKind.Move, "Returned from ${t.name(people)}", "", -what.rent, kg, what.date, into.id, refId = t.id,
            stock = mapOf(into.id to kg), cost = mapOf(into.id to money.back.toDouble()), newLots = lots, cash = -what.rent,
            month = if (what.rent > 0) mapOf("costs" to what.rent.toDouble()) else emptyMap(),
            payload = mapOf("returned" to true), personIds = t.drops.map { it.buyerId }.distinct(),
        )
    }

    /** [t] as it was before it came back. The sawdust must still be in [from] to go out again. */
    fun notReturned(t: Truck, from: Warehouse?): Truck {
        checkOpen(t)
        checkStillThere(t, from)
        return t.copy(drops = t.drops.map { it.copy(backKg = 0.0) }, returned = null)
    }

    /** What came back of [t] can only be taken back while it is there. */
    fun checkStillThere(t: Truck, from: Warehouse?) {
        if (t.returned != null && from != null && from.stockKg < t.backKg - 0.001) throw UserError("The sawdust that came back already left ${from.name}.")
    }

    /** The box of what is taken for the drop at this place. */
    fun netField(at: Int) = "net:$at"

    /** Money of a completed order cannot be changed: what was taken to complete it, or what this buyer gave while it was open. */
    fun checkPayment(entryId: String, personIds: Collection<String>, date: LocalDate, trucks: List<Truck>) {
        val order = trucks.firstOrNull { t ->
            val done = t.completed.takeIf { !t.cancelled } ?: return@firstOrNull false
            entryId in done.payments || (t.drops.any { it.buyerId in personIds } && date >= t.date && date < done.date)
        } ?: return
        throw UserError("This money is in the completed order of ${Fmt.dayMonth(order.date)}. Reopen that order first.")
    }
}

/** What a buyer weighed of his drop, and whether he pays for that weight or for what was sent. */
data class DropWeight(val kg: Double, val byFactory: Boolean = true)

/** What a sale to another business of yours saves in both: sold here, bought there. */
data class SaleDraft(
    val warehouseId: String, val date: LocalDate, val kg: Double, val ratePerMunn: Long, val paidNow: Boolean,
    val toBusinessId: String, val toBusinessName: String, val toWarehouseId: String,
)

/** The sale in this business: like a truck that arrived at once, with no truck. */
fun Postings.sale(id: String, d: SaleDraft, warehouse: Warehouse, taken: Taken, time: String): Truck {
    if (d.kg <= 0) throw UserError("Type the weight", "kg")
    if (d.ratePerMunn <= 0) throw UserError("Type the rate")
    return Truck(
        id, d.toBusinessName, warehouse.id, null, "", d.kg, listOf(TruckDrop(ownBusinessPerson(d.toBusinessId), d.kg, d.ratePerMunn)), 0, 0, RentBy.Me, emptyList(),
        warehouse.wholeAverage, TruckStep.Delivered, d.date, time, parts = taken.parts, soldTo = d.toBusinessId, paidNow = d.paidNow,
    )
}

/** The same sale in the business that bought it: a stock in from this one. */
fun SaleDraft.asStockIn(businessId: String, businessName: String) = StockInDraft(
    toWarehouseId, date, emptyList(), listOf(Pickup("own", ownBusinessPerson(businessId), kg, ratePerMunn, seller = businessName, paidCash = paidNow)), emptyList(), emptyList(), "",
)

/** The person who stands for another business of yours: a buyer where you sell to it, a seller where you buy from it. */
fun ownBusiness(id: String, name: String, type: PersonType, cityId: String, ratePerMunn: Long) =
    Person(ownBusinessPerson(id), name, type, "", rate = ratePerMunnText(ratePerMunn.toString()), cityId = cityId)

/** The same payment as the other business sees it: what one gives, the other takes. */
fun PaymentDraft.mirrored(businessId: String) = copy(personId = ownBusinessPerson(businessId), moneyIn = !moneyIn, isAdvance = false, linkTo = null, photos = emptyList(), changes = null)

/** What a truck takes a munn at, so that its weight times this is exactly what it says. */
val Warehouse?.wholeAverage: Long get() = Math.round(this?.avgCostPerMunn ?: 0.0)

/** A cash seller who was paid on the spot has no id: the key is left out, so older app versions skip it. */
internal fun Pickup.asMap(): Map<String, Any?> = buildMap {
    if (workshopId.isNotBlank()) put("workshopId", workshopId)
    put("kg", kg)
    put("rate", ratePerMunn)
    put("photos", photos)
    seller?.let { put("seller", it.trim()) }
    if (sellerPhone.isNotBlank()) put("sellerPhone", sellerPhone.trim())
    if (paidCash) put("paidCash", true)
    paidPart?.let { put("paidPart", it) }
    partnerId?.let { put("partnerId", it); put("partnerShare", partnerShare) }
}
