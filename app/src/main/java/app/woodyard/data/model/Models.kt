package app.woodyard.data.model

import app.woodyard.data.StockPart
import app.woodyard.data.TruckMoney
import kotlin.math.abs
import androidx.compose.runtime.Immutable
import app.woodyard.data.Names
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Tones
import app.woodyard.util.Fmt
import java.time.LocalDate

/*
 * What the app saves (Data model board). Totals are never typed: stock and balances are
 * worked out from entries, so two phones adding entries offline never overwrite each other.
 * Money is whole rupees (Long). Weight is kept in kg (Double).
 */

enum class Role(val label: String) { Owner("Owner"), Manager("Manager"), Assistant("Assistant") }

@Immutable
data class Session(
    val userId: String,
    val name: String,
    /** Phone or email they log in with, as shown ("0300 1234567"). */
    val login: String,
    /** Phone number shown as "0300 1234567" ("" until a Google account adds one). */
    val phone: String = "",
    /** Real email that reset links go to ("" if none). */
    val email: String = "",
    /** Email added in Account that waits for its confirm link to be opened. */
    val pendingEmail: String = "",
    /** Can sign in with Google. */
    val google: Boolean = false,
    /** Has a password (false for Google-only accounts). */
    val password: Boolean = true,
    /** Their Google picture. */
    val photoUrl: String? = null,
) {
    /** Google gives only a name and an email, and a login whose records are gone has no phone either: a new business needs one. */
    val needsPhone get() = phone.isBlank()
}

@Immutable
data class Business(
    val id: String,
    val name: String,
    val role: Role,
    val detail: String,
    val kgPerMunn: Double = Fmt.KG_PER_MUNN,
    val logoPhotoId: String? = null,
    /** The owner's office city, already chosen in every new form; "" for staff. */
    val cityId: String = "",
)

enum class PersonType(val label: String, val plural: String, private val toneOf: () -> Tone) {
    Workshop("Workshop", "Workshops", { Tones.Workshop }),
    Buyer("Buyer", "Buyers", { Tones.Buyer }),
    Labourer("Labourer", "Labour", { Tones.Labour }),
    TruckOwner("Truck owner", "Truck owners", { Tones.Truck }),
    Driver("Driver", "Drivers", { Tones.Truck }),
    Partner("Partner", "Partners", { Tones.Green }),
    Staff("Staff", "Staff", { Tones.Green }),
    Other("Other", "Others", { Tones.Off });

    /** Read on every draw so dark mode switches it. */
    val tone: Tone get() = toneOf()
}

/** Until something else is typed, a partner gets half. */
const val HALF = 50L

/** A partner gets his percentage of the profit on his side: collecting from workshops, or selling to buyers. */
enum class PartnerRole(val label: String) { Collect("Collecting partner"), Supply("Supply partner") }

/**
 * One list for everyone. [balance] is worked out from entries:
 * workshop + = advance they still hold, buyer + = they owe you, labourer/truck owner + = you owe them.
 */
@Immutable
data class Person(
    val id: String,
    val name: String,
    val type: PersonType,
    val city: String,
    val area: String = "",
    val phone: String = "",
    val fatherName: String = "",
    val rate: String? = null,
    /** Main balance, sign meaning depends on [type] (see class doc). */
    val balance: Long = 0,
    /** Advance given and the part already used in bills or cut from wages. */
    val advanceGiven: Long = 0,
    val advanceUsed: Long = 0,
    /** Labourer: wages earned and already settled. Partner: his shares and what he was paid. */
    val wagesEarned: Long = 0,
    val wagesSettled: Long = 0,
    /** Buyer: total sold and received. */
    val sold: Long = 0,
    val received: Long = 0,
    /** Short line like "paid 7 days ago" or "2 jobs this week". */
    val lastActivity: String = "",
    val note: String = "",
    /** A person can be more than one type (a workshop that also buys). */
    val extraTypes: Set<PersonType> = emptySet(),
    val cnic: String = "",
    val phone2: String = "",
    val whatsapp: Boolean = true,
    val photo: String? = null,
    val cnicPhoto: String? = null,
    /** What is saved. [name] and [city] are these in the chosen language (Names.kt). */
    val names: Names = Names(name),
    /** The saved city. Sample data and tests, which only give the name, get an id made from it. */
    val cityId: String = Names.fold(city),
    val cityNames: Names = Names.of(city),
    /** Only on a partner. */
    val partnerRole: PartnerRole? = null,
    /** Only on a partner: how much of the profit on his side is his, in percent. What is saved keeps the percentage of its day. */
    val sharePercent: Long = HALF,
    /** Only on a workshop: the partner who shares its profit; null when it is all yours. */
    val partnerId: String? = null,
    /** Only on a buyer: how many trucks he was sent, ever. The next one gets the number after it. */
    val trucks: Int = 0,
    /** Only on a partner, worked out when it is read: the part of [balance] that waits for the buyers' money. */
    val waiting: Long = 0,
) {
    val types get() = setOf(type) + extraTypes

    val advanceLeft get() = advanceGiven - advanceUsed
    val wagesDue get() = wagesEarned - wagesSettled
    val place get() = if (area.isBlank()) city else "$area, $city"

    /** "Rs 20 per munn" → 20 (labourer wage or workshop sawdust rate). */
    val ratePerMunn: Long? get() = rate.amountBefore("per munn")

    /** "Rs 1,200 per day" → 1,200 (labourer on daily wage). */
    val dailyWage: Long? get() = rate.amountBefore("per day")

    /** Short words for the rate: "Rs 20 per munn" or "Daily wage". */
    val rateLabel: String get() = if (dailyWage != null) "Daily wage" else rate.orEmpty()

    /** What a labourer earns for carrying [kg] in one run. */
    fun wageFor(kg: Double, kgPerMunn: Double = Fmt.KG_PER_MUNN): Long =
        ratePerMunn?.let { priceOf(kg, it, kgPerMunn) } ?: dailyWage ?: 0
}

/**
 * One change of a person's rate per munn, kept for good. [from] is null for the first rate, [to] when it was cleared.
 * [entryId] is the stock in it was changed on; null when it was changed on the person's form or in Usual rates.
 */
@Immutable
data class RateChange(val id: String, val personId: String, val from: Long?, val to: Long?, val date: LocalDate, val by: String, val entryId: String? = null)

/** 20 → "Rs 20 per munn", the way a [Person.rate] is stored. Null when nothing is typed. */
fun ratePerMunnText(rate: String): String? = rate.ifBlank { null }?.let { "Rs $it per munn" }

private fun String?.amountBefore(unit: String): Long? =
    this?.let { Regex("""Rs ([\d,]+) $unit""").find(it) }?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull()

@Immutable
data class Warehouse(
    val id: String,
    val name: String,
    val city: String,
    val stockKg: Double,
    val address: String = "",
    val inCharge: String? = null,
    val rent: Long = 0,
    val capacityKg: Double = 0.0,
    /** Average cost of a munn in stock, with the labour and everything else paid to bring it in. It keeps parts of a rupee; pages and trucks use the whole rupee. */
    val avgCostPerMunn: Double = 0.0,
    val active: Boolean = true,
    val photo: String? = null,
    /** The saved city; [city] is its name in the chosen language (Names.kt). */
    val cityId: String = Names.fold(city),
    val cityNames: Names = Names.of(city),
)

/**
 * Balance change that means "we owe this person [rs] more". Workshops and buyers keep "they owe us" as plus
 * (a workshop's advance, a buyer's unpaid sales), everyone else keeps "we owe them" as plus (wages, rent, bills).
 * Every posting uses this, so a payment, an advance or a pay-later bill moves the balance the right way for any type.
 */
fun Person.weOweMore(rs: Long): Long = when (type) {
    PersonType.Workshop, PersonType.Buyer -> -rs
    else -> rs
}

/** What you have to pay this person: workshops/buyers when their balance is below zero, everyone else when above. */
val Person.owedByMe: Long get() = when (type) {
    PersonType.Workshop, PersonType.Buyer -> (-balance).coerceAtLeast(0)
    else -> (balance - waiting).coerceAtLeast(0)
}

/**
 * The average cost per munn of a warehouse after [addKg] arrives costing [addCost] in all, or (both below zero) after an
 * arrival is taken back, mixed by weight with what is there. Stock whose cost was never known (average 0) takes the cost of
 * what arrives, and sawdust with no known cost leaves the average as it was. Same rule as the web portal's `blendAverage`.
 */
fun blendAverage(stockKg: Double, average: Double, addKg: Double, addCost: Double): Double {
    val left = stockKg + addKg
    if (addKg == 0.0 || addCost == 0.0 || left < 0.01) return average
    val known = stockKg > 0 && average > 0
    if (!known && addKg < 0) return average
    val kg = if (known) left else addKg
    val cost = if (known) stockKg / Fmt.KG_PER_MUNN * average + addCost else addCost
    return if (cost > 0) Math.round(cost / (kg / Fmt.KG_PER_MUNN) * 10_000) / 10_000.0 else average
}

/**
 * A workshop's or labourer's figures always add up to the balance, which every entry moves. Money given back, a bill or a
 * balance from before the app is in the balance only; here it finds its place, so "given, used, left" and "earned, paid,
 * to pay" are never apart from it. Same rule as the web portal's `settled`.
 */
fun Person.settled(): Person {
    if (type == PersonType.Workshop) return (balance + advanceUsed).coerceAtLeast(0).let { copy(advanceGiven = it, advanceUsed = it - balance) }
    if (type != PersonType.Labourer) return this
    val other = balance - (wagesDue - advanceLeft)
    // He gave money back: first his advance goes down, then he is owed it. Below nothing, he has it as an advance.
    val back = if (other > 0) minOf(other, advanceLeft.coerceAtLeast(0)) else other
    val rawLeft = advanceLeft - back
    val rawDue = wagesDue + other - back
    val due = rawDue.coerceAtLeast(0) + (-rawLeft).coerceAtLeast(0)
    val left = rawLeft.coerceAtLeast(0) + (-rawDue).coerceAtLeast(0)
    val earned = maxOf(wagesEarned, due)
    val given = maxOf(advanceGiven, left)
    return copy(wagesEarned = earned, wagesSettled = earned - due, advanceGiven = given, advanceUsed = given - left)
}

/** In the order of the tabs. */
enum class WeightUnit(val label: String) { Kg("Kg"), Munn("Munn"), Mixed("Munn + Kg") }

/** [Pickup.chosen] when a purchase is not shared. */
const val ONLY_MINE = "mine"

/** One purchase of sawdust inside a stock in: from a workshop, or a cash purchase from anyone else. */
@Immutable
data class Pickup(
    val id: String,
    val workshopId: String,
    val kg: Double,
    val ratePerMunn: Long,
    /** Photo ids (see PhotoThumb). */
    val photos: List<String> = emptyList(),
    /** Null for a workshop. For a cash purchase, the seller's name ("" when not given). */
    val seller: String? = null,
    val sellerPhone: String = "",
    /** true: paid in cash on the spot. false: on the seller's account (cut from advance, or paid later). */
    val paidCash: Boolean = false,
    /** Part payment: the cash given now, the rest goes on the account. Null when all of it is on one side. */
    val paidPart: Long? = null,
    /** The partner who shares this workshop's profit, and his percentage on that day. */
    val partnerId: String? = null,
    val partnerShare: Long = HALF,
    /** While a form is open: what was chosen on this purchase, a partner's id or [ONLY_MINE]. Null follows the workshop. Not saved. */
    val chosen: String? = null,
) {
    /** Bought outside a workshop. [workshopId] is then blank, or the saved seller we pay later. */
    val isDirect: Boolean get() = seller != null
    val bill: Long get() = priceOf(kg, ratePerMunn)
    /** Cash given on the spot. */
    val cashPaid: Long get() = if (paidCash) bill else (paidPart ?: 0L).coerceIn(0L, bill)
    /** The rest of the bill: cut from the advance, or owed. */
    val onAccount: Long get() = bill - cashPaid
    val slipPhotos: Int get() = photos.size
}

/** Labourers of one stock in collect together: each is paid for an equal share of the weight. */
fun List<Pickup>.kgShare(labourers: Int): Double = sumOf { it.kg } / labourers.coerceAtLeast(1)

@Immutable
data class Cost(val label: String, val amount: Long)

enum class EntryKind { StockIn, Truck, MoneyIn, MoneyOut, Advance, Wages, Expense, Move, Correction }

enum class EntryStatus(val label: String, private val toneOf: () -> Tone) {
    Done("Done", { Tones.Success }),
    Paid("Paid", { Tones.Success }),
    PartPaid("Part paid", { Tones.Warn }),
    Unpaid("Unpaid", { Tones.Danger }),
    Cancelled("Cancelled", { Tones.Off }),
    OnRoad("On road", { Tones.Green });

    val tone: Tone get() = toneOf()
}

/** A line in the day book / today list. */
@Immutable
data class Entry(
    val id: String,
    val kind: EntryKind,
    val title: String,
    val detail: String,
    val amount: Long = 0,
    val weightKg: Double = 0.0,
    val date: LocalDate,
    val time: String = "",
    val by: String = "",
    val warehouseId: String? = null,
    val status: EntryStatus = EntryStatus.Done,
    val photos: Int = 0,
    /** The truck (or other record) this entry belongs to. */
    val refId: String? = null,
    /** Move stock: the warehouse it went to (same field as the web portal), so both warehouses list the move. */
    val toWarehouseId: String? = null,
    val personIds: List<String> = emptyList(),
    /** What it did to the cash in hand. */
    val cash: Long = 0,
    /** What of a truck's weight came out of the warehouse, when it carried other sawdust too. */
    val stockKg: Double? = null,
    /** A truck that came back. */
    val returned: Boolean = false,
) {
    /** What it did to the stock of its warehouse. */
    val movedKg: Double get() = stockKg?.let { -it } ?: weightKg

    /** What really came (above zero) or went, in cash or through a bank. A sale is not money until the buyer pays, and a bill not until it is paid. */
    val money: Long get() = if (kind in setOf(EntryKind.MoneyIn, EntryKind.MoneyOut, EntryKind.Advance, EntryKind.Wages)) amount else cash

    /** How this entry looks in [warehouseId]'s stock list: a move arrives there as plus stock. */
    fun seenFrom(warehouseId: String): Entry =
        if (kind == EntryKind.Move && toWarehouseId == warehouseId && this.warehouseId != warehouseId)
            copy(title = "Moved in", weightKg = abs(weightKg), amount = 0)
        else this
}

enum class TruckStep(val label: String) { Loaded("Loaded"), OnRoad("On road"), Delivered("Delivered") }

@Immutable
data class TruckDrop(
    val buyerId: String,
    val kg: Double,
    val ratePerMunn: Long,
    val receivedKg: Double? = null,
    /** What the buyer gave in cash when the truck was sent. The truck's own page shows with it what he paid since. */
    val paid: Long = 0,
    /** What was let go of the bill. */
    val less: Long = 0,
    /** The buyer pays for what the factory weighed ([receivedKg]) and not for what was sent. */
    val byFactory: Boolean = false,
    /** What of it came back. */
    val backKg: Double = 0.0,
) {
    /** The weight the buyer pays for: what the factory weighed or what was sent, less what came back. */
    val billKg: Double get() = restOf(receivedKg?.takeIf { byFactory } ?: kg, backKg)
    /** The bill as it was when the truck left. */
    val sentBill: Long get() = priceOf(kg, ratePerMunn)
    /** The bill before anything is let go. */
    val bill: Long get() = priceOf(billKg, ratePerMunn)
    val amount: Long get() = (bill - less).coerceAtLeast(0)
    val status: EntryStatus get() = when {
        paid <= 0 -> EntryStatus.Unpaid
        paid < amount -> EntryStatus.PartPaid
        else -> EntryStatus.Paid
    }
}

/** A finished order. Nothing of it can be changed until the owner opens it again. */
@Immutable
data class Completed(
    val date: LocalDate,
    /** The entries of the money that was taken when it was completed. */
    val payments: List<String> = emptyList(),
    /** What was already let go of each drop before, to go back to when it is opened again. */
    val lessBefore: List<Long> = emptyList(),
)

/** The truck came back, with all of it or some ([TruckDrop.backKg]), and that went into this warehouse as your own stock. */
@Immutable
data class Returned(val date: LocalDate, /** What bringing it back cost. */ val rent: Long, val warehouseId: String)

@Immutable
data class Truck(
    val id: String,
    /** The number plate, when it was typed. The same truck goes many times: a trip is told by its [serial]. */
    val number: String,
    val warehouseId: String,
    val ownerId: String?,
    val driver: String,
    val kg: Double,
    val drops: List<TruckDrop>,
    val loadingLabour: Long,
    val rent: Long,
    val rentBy: RentBy,
    val otherCosts: List<Cost>,
    val avgCostPerMunn: Long,
    val step: TruckStep,
    val date: LocalDate,
    val time: String = "",
    /** Photo ids (weighbridge slips). */
    val photos: List<String> = emptyList(),
    /** Bought at these workshops for this truck. The rest of its weight came out of the warehouse [warehouseId], which is "" when nothing did. */
    val pickups: List<Pickup> = emptyList(),
    /** Labour and rickshaw to collect it. */
    val collectCost: Long = 0,
    /** The price per munn at which it goes to your own business; it divides the profit with the partners. */
    val insideRate: Long = 0,
    val supplyPartnerId: String? = null,
    /** His percentage on that day. */
    val supplyShare: Long = HALF,
    val cancelled: Boolean = false,
    /** Whose sawdust it took out of the warehouse, when some of it there was shared. */
    val parts: List<StockPart> = emptyList(),
    /** Not a truck but a sale to this other business of yours, whose name stands as the [number]. */
    val soldTo: String? = null,
    /** That business paid on the spot. */
    val paidNow: Boolean = false,
    /** Null while the order is open. */
    val completed: Completed? = null,
    val returned: Returned? = null,
    /** 4: the fourth truck to this buyer, ever. 0 on one that was saved before they were counted. */
    val serial: Int = 0,
) {
    /** "Truck LES-4521", or "Sold to Trading"; only "Truck" when nobody typed its number. */
    val title get() = (if (soldTo == null) "Truck $number" else "Sold to $number").trim()
    /** Who it went to and which of his trucks it is: "Alghani #4", or "Alghani #4 +1" for more buyers. The number, or [title], when a buyer is not known. */
    fun name(people: Map<String, Person>): String {
        if (soldTo != null) return number
        val buyers = drops.map { it.buyerId }.distinct().mapNotNull { people[it]?.name }
        return if (buyers.isEmpty()) title else buyers.first() + (if (serial > 0) " #$serial" else "") + if (buyers.size > 1) " +${buyers.size - 1}" else ""
    }
    val backKg: Double get() = drops.sumOf { it.backKg }
    /** All of it came back: there is nothing left to bill. */
    val allBack: Boolean get() = returned != null && drops.all { it.billKg < 0.005 }
    /** How much of the load came back, from 0 to 1. */
    val backPart: Double get() = if (returned == null || kg <= 0) 0.0 else if (allBack && drops.all { it.receivedKg == null }) 1.0 else (backKg / kg).coerceIn(0.0, 1.0)
    /** What the buyers weighed, as far as they did; the sent weight for the rest. */
    val factoryKg: Double get() = kg + drops.sumOf { (it.receivedKg ?: it.kg) - it.kg }
    val weighed: Boolean get() = drops.any { it.receivedKg != null }
    val bill: Long get() = drops.sumOf { it.bill }
    val letGo: Long get() = drops.sumOf { it.bill - it.amount }
    /** For who may not know the buyer: the number, or the day when nobody typed one. [word] is "Truck" in the language it is shown in. */
    fun name(word: String) = number.ifEmpty { "$word · ${Fmt.dayMonth(date)}" }
    val slipPhotos: Int get() = photos.size
    /** Nothing of it came out of a warehouse. */
    val straight get() = warehouseId.isEmpty()
    /** What was bought for it at the workshops, and what came out of the warehouse. */
    val pickedKg: Double get() = pickups.sumOf { it.kg }
    val stockKg: Double get() = if (straight) 0.0 else restOf(kg, pickedKg)
    /** Worked out once for each truck. */
    val money by lazy(LazyThreadSafetyMode.PUBLICATION) { TruckMoney(this) }
    val sale get() = money.sale
    val sawdustCost get() = money.sawdust
    val costs get() = money.costs
    /** Yours, after the partners. */
    val profit get() = money.profit
}

/** What is left of a weight, without the dust of adding fractions. */
fun restOf(kg: Double, part: Double): Double = if (part == 0.0) kg else (Math.round((kg - part) * 1000) / 1000.0).coerceAtLeast(0.0)

enum class RentBy(val label: String) { Me("I pay rent"), Buyer("Buyer pays"), Shared("Shared") }

/** Part of the truck rent that is my cost: all, none, or half when shared. */
fun rentShare(rent: Long, by: RentBy): Long = when (by) {
    RentBy.Me -> rent
    RentBy.Buyer -> 0
    RentBy.Shared -> rent / 2
}

enum class PayMethod(val label: String) { Cash("Cash"), Bank("Bank"), JazzCash("JazzCash"), Easypaisa("Easypaisa"), Cheque("Cheque") }

/** One line in a person's ledger. [change] + / − as shown in the ledger. */
@Immutable
data class LedgerLine(
    val id: String,
    val title: String,
    val detail: String,
    val change: Long,
    val balanceAfter: Long,
    val date: LocalDate,
    val hasSlip: Boolean = false,
    val cancelled: Boolean = false,
    /** Words before the running balance: "Bal", "Advance left", "Wages due". */
    val balanceLabel: String = "Bal",
    /** Cash handed over for this line on the spot; it does not move the balance. */
    val paid: Long = 0,
    /** The entry that made this line; "" for an opening balance. */
    val entryId: String = "",
) {
    /** How much was cash, when the rest went on the account. Null otherwise. */
    val partPaid: String? get() = if (paid > 0 && change != 0L) Fmt.rs(paid) else null
}

enum class SlipKind(val label: String) { StockIn("Stock in slip"), Weighbridge("Weighbridge slip"), Receipt("Receipt"), Person("Person"), Cnic("CNIC") }

@Immutable
data class Slip(val id: String, val kind: SlipKind, val title: String, val date: LocalDate? = null, val uri: String? = null)

enum class ReminderKind(val label: String) { ToTake("To take"), ToPay("To pay"), Wages("Wages") }

@Immutable
data class Reminder(
    val id: String,
    val title: String,
    val detail: String,
    val amount: Long,
    val kind: ReminderKind,
    val date: LocalDate,
    val personId: String? = null,
    val done: Boolean = false,
    /** Photo ids, for example the slip or bill it is about. */
    val photos: List<String> = emptyList(),
)

@Immutable
data class ExpenseType(val id: String, val name: String, val urdu: String, val icon: String = "receipt", val shown: Boolean = true)

@Immutable
data class MeasureUnit(val id: String, val name: String, val kg: Double, val main: Boolean = false)

/** The three groups of switches on a staff member's Permissions page (same as the web). */
enum class PermissionGroup(val title: String, val note: String?) {
    Money("Money they can see", "When off, the number is hidden and shows a lock."),
    Owner("Owner tools", null),
    Do("What they can do", "When off, the button is not shown."),
}

/**
 * What a staff member may see or do. Stored by name in staff/{uid}.permissions, exactly the same
 * names as the web portal (models.ts), so a switch set on one shows on the other. The owner has all.
 */
enum class Permission(val label: String, val detail: String, val group: PermissionGroup) {
    SeeProfit("Profit and margins", "Home, reports, truck detail", PermissionGroup.Money),
    SeeBuyerBalances("What buyers owe you", "To take, buyer ledgers", PermissionGroup.Money),
    SeeAdvance("Advance and what you owe", "Workshop advance, wages, rent", PermissionGroup.Money),
    SeeMoneyTotals("Money on By city and reports", "Totals in rupees, cash in hand, day book", PermissionGroup.Money),
    SeeRates("Prices and rates", "Usual rates, rate and bill amount on stock in and sales", PermissionGroup.Money),
    ManageStaff("Manage staff and permissions", "Settings, units, cities, backup", PermissionGroup.Owner),
    AddStockIn("Add stock in", "Sawdust bought from workshops", PermissionGroup.Do),
    SendTrucks("Send trucks and sales", "Trucks, buyers, deliveries", PermissionGroup.Do),
    AddMoney("Record payments and advance", "Money in and out", PermissionGroup.Do),
    AddExpenses("Add expenses", "Rent, diesel, bags, tea, repair", PermissionGroup.Do),
    EditPeople("Add and edit people and workshops", "Names, phones, rates", PermissionGroup.Do),
    AddCities("Add cities", "Off: pick from the list only", PermissionGroup.Do),
    EditOld("Edit or cancel old entries", "Cancelled entries stay in the Day book", PermissionGroup.Do),
    MoveStock("Move and correct stock", "Between warehouses, after weighing", PermissionGroup.Do),
    Export("Export and print", "Excel, PDF and print buttons", PermissionGroup.Do),
    ;

    companion object {
        private val assistant = setOf(AddStockIn, SendTrucks, AddMoney, AddExpenses)
        private val manager = entries.toSet() - ManageStaff

        /** What a new staff member gets (same as the web): an assistant sees no money; a manager sees all. */
        fun defaultsFor(role: Role): Set<Permission> = when (role) {
            Role.Owner -> entries.toSet()
            Role.Manager -> manager
            Role.Assistant -> assistant
        }

        /** Which preset the switches match: Assistant, Manager, or null (Custom) once changed. */
        fun presetOf(permissions: Set<Permission>): Role? = when (permissions) {
            assistant -> Role.Assistant
            manager -> Role.Manager
            else -> null
        }
    }
}

@Immutable
data class StaffMember(
    val id: String,
    val name: String,
    /** Phone or email the owner gave them to log in with. */
    val login: String,
    val role: Role,
    val isYou: Boolean = false,
    val warehouseIds: List<String> = emptyList(),
    val permissions: Set<Permission> = Permission.defaultsFor(role),
    /** Ids of the cities whose workshops and people they see; empty = all cities. */
    val cities: List<String> = emptyList(),
) {
    fun can(p: Permission) = role == Role.Owner || p in permissions
}

/** One city of Settings › Cities (businesses/{bid}/cities/{id}: name, urdu, nameLower, hidden), with how many use it. */
@Immutable
data class City(
    val id: String,
    val names: Names,
    val hidden: Boolean = false,
    val workshops: Int = 0,
    val people: Int = 0,
    val warehouses: Int = 0,
) {
    /** In the chosen language. */
    val name get() = names.shown()
}

/**
 * Settings of the open business. [allowDecimals], [allowMixedUnits] and [autoBackup] live in the
 * business document (same for every phone); [photosOnWifiOnly] and [pinOn] are kept on this phone only.
 */
@Immutable
data class AppSettings(
    val allowDecimals: Boolean = true,
    val allowMixedUnits: Boolean = true,
    val autoBackup: Boolean = true,
    val photosOnWifiOnly: Boolean = true,
    val pinOn: Boolean = true,
    /** Usual rates, filled in new entries (Rs per munn; wage Rs per munn picked up). */
    val buyRate: Long = 300,
    val sellRate: Long = 380,
    val wageRate: Long = 15,
)

/** Numbers on the Backup screen. */
@Immutable
data class BackupInfo(val entries: Int, val photos: Int, val waiting: Int, val lastBackup: String)

/** Why a saved entry has not reached the server yet. */
enum class WaitReason { NoInternet, Retrying, LoginAgain }

/** An entry saved on this phone but not on the server yet (Firestore `hasPendingWrites`). */
@Immutable
data class WaitingEntry(
    val id: String,
    val title: String,
    val detail: String,
    val kind: EntryKind,
    val reason: WaitReason,
    val retryInMinutes: Int = 0,
)

enum class ChangeKind(val label: String) { Edited("Edited"), Cancelled("Cancelled"), Deleted("Deleted") }

/** What [kg] is worth at a price per munn, to the nearest rupee. The one rule for bills, wages, sales and stock value. */
fun priceOf(kg: Double, perMunn: Long, kgPerMunn: Double = Fmt.KG_PER_MUNN): Long = Math.round(kg / kgPerMunn * perMunn)

/** What the stock is worth at its average cost. */
val Warehouse.stockValue: Long get() = Math.round(stockKg / Fmt.KG_PER_MUNN * avgCostPerMunn)
