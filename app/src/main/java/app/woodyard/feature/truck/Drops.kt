package app.woodyard.feature.truck

import app.woodyard.data.Postings
import app.woodyard.data.StockPart
import app.woodyard.data.TruckDraft
import app.woodyard.data.model.HALF
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.ownBusinessId
import app.woodyard.data.sharedBy
import app.woodyard.feature.common.INSIDE
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.WeightCells
import app.woodyard.feature.common.addRow
import app.woodyard.feature.common.otherCosts
import app.woodyard.feature.common.rowKg
import app.woodyard.feature.common.rowValues
import app.woodyard.feature.common.weightTexts
import app.woodyard.feature.stockin.Cells
import app.woodyard.feature.stockin.newCashRow
import app.woodyard.feature.stockin.paymentIsClear
import app.woodyard.feature.stockin.purchases
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.FormValues
import java.time.LocalDate

/** The row of your own sawdust, among the workshops the truck was filled at. It comes out of the warehouse in [T.Warehouse]. */
internal const val STOCK = "stock"

/** Form field names for a truck, besides those of what it was filled with ([RowField.Rows]) and who buys it ([RowField.Buyers]). */
internal object T {
    const val Warehouse = "warehouseId"
    const val Date = "date"
    const val Number = "number"
    const val Driver = "driver"
    const val Owner = "ownerId"
    const val Labour = "labour"
    const val Rent = "rent"
    const val RentBy = "rentBy"
    const val Costs = "costs"
    const val Photos = "photos"
    /** Blank until it is changed: the price of the last truck is used. */
    const val Inside = "insideRate"
    /** The partner who sells with you what was bought at the workshops, "" for none. */
    const val Supply = "supplyPartnerId"
}

/** Blank until it is changed: the buyer's usual rate is used. */
internal fun rateCell(row: String) = "rate:$row"

/** What a buyer gives when the truck is sent: nothing, a part of the bill, or all of it. */
internal enum class BuyerPays(val label: String) { None("Not paid"), Part("Advance"), Full("Paid") }

internal fun payCell(row: String) = "pays:$row"
/** How much, for [BuyerPays.Part]. */
internal fun partCell(row: String) = "paid:$row"

/** Nothing, until something else is chosen. */
internal fun FormValues.pays(row: String) = map[payCell(row)] as? BuyerPays ?: BuyerPays.None

private val TruckDrop.pays get() = if (paid <= 0) BuyerPays.None else if (paid < amount) BuyerPays.Part else BuyerPays.Full

/** The boxes of what was paid when it was sent, as it was saved. */
private fun paidValues(row: String, d: TruckDrop) = listOf(payCell(row) to d.pays, partCell(row) to if (d.pays == BuyerPays.Part) typed(d.paid) else "")

internal fun FormState.setPays(row: String, pays: BuyerPays) {
    if (watch<String?>(partCell(row)) == null) setValue(partCell(row), "")
    setValue(payCell(row), pays)
    errors.remove(partCell(row))
}

/** [d] with what is given for it. */
private fun FormValues.paid(row: String, d: TruckDrop) = d.copy(
    paid = when (pays(row)) {
        BuyerPays.None -> 0
        BuyerPays.Part -> number(partCell(row)).toLong()
        // He gave the whole bill of that day, also when the factory weighed less since.
        BuyerPays.Full -> maxOf(d.amount, d.sentBill - d.less)
    },
)

/** What is wrong with the advance typed for [d], or null. Without a rate there is no bill yet to compare with. */
internal fun FormState.payProblem(row: String, d: TruckDrop): String? = when {
    read(payCell(row)).pays(row) != BuyerPays.Part || d.amount <= 0 -> null
    d.paid <= 0 -> "Type how much the buyer gave"
    d.paid >= d.amount -> "It must be less than the bill"
    else -> null
}

/** A row is the buyer's id; the second drop for one buyer on an older truck gets "id#2". */
internal fun buyerOf(row: String) = row.substringBefore('#')

private fun Truck.rows(): Map<String, TruckDrop> = drops.mapIndexed { i, d ->
    val before = drops.take(i).count { it.buyerId == d.buyerId }
    (if (before == 0) d.buyerId else "${d.buyerId}#${before + 1}") to d
}.toMap()

/** What was bought at the workshops, each under its row. */
private fun Truck.purchases(): Map<String, Pickup> = pickups.associateBy { if (it.isDirect) newCashRow() else it.workshopId }

/** Empty for a new truck; everything as it was saved when [truck] is being changed. */
internal fun truckValues(truck: Truck?): Map<String, Any?> {
    val buyers = truck?.rows().orEmpty()
    val bought = truck?.purchases().orEmpty()
    val stock = truck?.stockKg ?: 0.0
    fun weight(row: String, kg: Double) = WeightCells(row).let { listOf(it.munn to "", it.kg to weightTexts(kg, WeightUnit.Kg).second) }
    return mapOf(
        T.Warehouse to truck?.warehouseId.orEmpty(), T.Date to (truck?.date ?: LocalDate.now()),
        T.Number to truck?.number.orEmpty(), T.Driver to truck?.driver.orEmpty(), T.Owner to truck?.ownerId.orEmpty(),
        T.Labour to typed(truck?.let { it.collectCost + it.loadingLabour }), T.Rent to typed(truck?.rent), T.RentBy to (truck?.rentBy ?: RentBy.Me),
        T.Costs to truck?.otherCosts.orEmpty(), T.Photos to emptyList<String>(),
        T.Inside to typed(truck?.insideRate), T.Supply to truck?.supplyPartnerId.orEmpty(), RowField.Buyers to buyers.keys.toList(),
    ) + rowValues(listOfNotNull(STOCK.takeIf { stock > 0 }) + bought.keys) + weight(STOCK, stock) + bought.flatMap { (row, p) -> Cells(row).filled(p).toList() } +
        buyers.flatMap { (row, d) -> weight(row, d.kg) + (rateCell(row) to typed(d.ratePerMunn)) + paidValues(row, d) }
}

private fun typed(amount: Long?) = amount?.takeIf { it > 0 }?.toString().orEmpty()

/** The buyer of the truck. The rate and the payment typed were for the one before. */
internal fun FormState.setBuyer(id: String) {
    if (watch<List<String>>(RowField.Buyers) == listOf(id)) return
    listOf(rateCell(id), partCell(id)).forEach { setValue(it, "") }
    setValue(payCell(id), BuyerPays.None)
    setValue(RowField.Buyers, listOf(id))
}

/** Puts your own sawdust on the page, first in the list. */
internal fun FormState.addStock(): String {
    if (addRow(STOCK, WeightCells(STOCK).let { listOf(it.munn, it.kg) })) setValue(RowField.Rows, listOf(STOCK) + (watch<List<String>>(RowField.Rows) - STOCK))
    return STOCK
}

/** Everyone the page needs ([seen]: those this login may choose), what buyers paid per munn before, and the truck being changed. [insideRate] is the usual price to your own business. */
internal class TruckPeople(
    val all: List<Person>, seen: List<Person>, val trucks: List<Truck>, private val insideRate: Long, private val changing: Truck?,
    /** The page was opened from this buyer. */
    val first: String? = null,
) {
    val buyers = seen.filter { it.type == PersonType.Buyer && it.ownBusinessId == null }
    val workshops = seen.filter { it.type == PersonType.Workshop }
    val suppliers = all.filter { it.partnerRole == PartnerRole.Supply }
    val partners = all.filter { it.partnerRole == PartnerRole.Collect }
    /** Someone collects with you, so each purchase says whose its profit is. */
    val shares = partners.isNotEmpty()
    val byId = all.associateBy { it.id }
    private val before = changing?.rows().orEmpty()
    /** A truck saved with more buyers than one: each keeps his own weight. Any other truck goes to one buyer, who gets all of it. */
    val many = before.size > 1
    /** What was on such an older truck and not sold. */
    val spare = changing?.takeIf { !many }?.let { t -> (t.kg - t.drops.sumOf { it.kg }).takeIf { it > 0.01 } } ?: 0.0
    /** Newest first, so the first one found is the last rate. */
    private val lastRates = trucks.asReversed().flatMap { it.drops }.filter { it.ratePerMunn > 0 }.associate { it.buyerId to it.ratePerMunn }

    fun name(row: String) = byId[buyerOf(row)]?.name.orEmpty()

    /** Who sold the last truck with you, or the only one there is. */
    val usualSupplier get() = trucks.firstOrNull { it.pickups.isNotEmpty() }?.supplyPartnerId.let { last -> suppliers.firstOrNull { it.id == last } ?: suppliers.firstOrNull() }?.id.orEmpty()

    /** With who shares in it, and how much of the profit is his. */
    fun shared(p: Pickup) = p.sharedBy(byId, changing?.pickups.orEmpty())

    /** What the partner who sells it gets: the same one keeps the percentage the truck was saved with. */
    fun supplyShare(id: String): Long = changing?.takeIf { it.supplyPartnerId == id }?.supplyShare ?: byId[id]?.sharePercent ?: HALF

    fun insideRate(typed: Long) = typed.takeIf { it > 0 } ?: insideRate

    /** The buyer's own rate, or what they paid on the last truck. */
    fun usualRate(row: String): Long = byId[buyerOf(row)]?.ratePerMunn ?: lastRates[buyerOf(row)] ?: 0

    fun drop(row: String, kg: Double, typedRate: Long): TruckDrop {
        val old = before[row]
        return TruckDrop(
            buyerOf(row), kg, typedRate.takeIf { it > 0 } ?: usualRate(row),
            // What the buyer weighed and what he was let off stay, whatever is corrected here.
            receivedKg = old?.receivedKg, byFactory = old?.byFactory == true, less = old?.less ?: 0,
        )
    }
}

/** What this buyer gets of the [loaded] kg: his own weight when there are more of them, or else all of it. */
private fun FormValues.drop(row: String, people: TruckPeople, loaded: Double) =
    paid(row, people.drop(row, if (people.many) rowKg(row) else (loaded - people.spare).coerceAtLeast(0.0), number(rateCell(row)).toLong()))

private fun FormValues.pickups(people: TruckPeople): List<Pickup> = purchases(people.all, get<List<String>>(RowField.Rows) - STOCK).map(people::shared)

private fun FormValues.stockKg() = if (STOCK in get<List<String>>(RowField.Rows)) rowKg(STOCK) else 0.0

internal fun FormValues.draft(people: TruckPeople, id: String?): TruckDraft {
    val pickups = pickups(people)
    val stock = stockKg()
    val loaded = stock + pickups.sumOf { it.kg }
    val labour = number(T.Labour).toLong()
    return TruckDraft(
        id = id, warehouseId = if (stock > 0) get(T.Warehouse) else "", number = string(T.Number), driver = string(T.Driver), ownerId = string(T.Owner).ifBlank { null },
        kg = loaded, drops = get<List<String>>(RowField.Buyers).map { drop(it, people, loaded) }.filter { it.kg > 0 },
        // Bringing it from the workshops is part of what the sawdust cost; without them it was the loading.
        loadingLabour = if (pickups.isEmpty()) labour else 0, collectCost = if (pickups.isEmpty()) 0 else labour,
        rent = number(T.Rent).toLong(), rentBy = get(T.RentBy), otherCosts = otherCosts(), slipPhotos = get(T.Photos), date = get(T.Date), pickups = pickups,
        insideRate = if (pickups.isEmpty()) 0 else people.insideRate(number(T.Inside).toLong()),
        supplyPartnerId = string(T.Supply).takeIf { pickups.isNotEmpty() && it.isNotEmpty() }, supplyShare = people.supplyShare(string(T.Supply)),
    )
}

/** The boxes that the money is worked out from. Not the number or the driver, so typing those redraws no total. */
private val moneyFields = arrayOf(
    T.Warehouse, T.Date, T.Labour, T.Rent, T.RentBy, T.Costs, T.Photos, T.Inside, T.Supply, RowField.Unit, RowField.Rows, RowField.Buyers,
)

/** The truck as it stands on the page, for the bottom bar and its sheet. [averageCost] is what a munn in the warehouse has cost, and [parts] whose the sawdust out of it is. */
internal fun FormState.truck(people: TruckPeople, averageCost: Long = 0, parts: (kg: Double) -> List<StockPart> = { emptyList() }): Truck {
    val rows = watch<List<String>>(RowField.Rows)
    val buyers = watch<List<String>>(RowField.Buyers)
    val cells = (rows + buyers).flatMap { row -> WeightCells(row).let { listOf(it.munn, it.kg) } } + (rows - STOCK).flatMap { Cells(it).all.toList() } +
        buyers.flatMap { listOf(rateCell(it), payCell(it), partCell(it)) }
    return Postings.newTruck("", read(*moneyFields, *cells.toTypedArray()).draft(people, null), null).let { if (it.straight) it else it.copy(avgCostPerMunn = averageCost, parts = parts(it.stockKg)) }
}

/** The rate of this buyer: the one typed, or his usual one. */
internal fun FormState.saleRate(row: String, people: TruckPeople): Long = read(rateCell(row)).number(rateCell(row)).toLong().takeIf { it > 0 } ?: people.usualRate(row)

internal fun FormState.insideRate(people: TruckPeople): Long = people.insideRate(read(T.Inside).number(T.Inside).toLong())

/** What of [t] still has no rate, or no clear payment, as the row whose sheet asks for it; null when all is there. */
internal fun FormState.unclear(people: TruckPeople, t: Truck): String? =
    t.pickups.firstOrNull { it.ratePerMunn <= 0 || !it.paymentIsClear }?.id
        ?: watch<List<String>>(RowField.Buyers).firstOrNull { row -> t.drops.any { it.buyerId == buyerOf(row) } && saleRate(row, people) <= 0 }
        ?: INSIDE.takeIf { t.money.sides && t.insideRate <= 0 }
