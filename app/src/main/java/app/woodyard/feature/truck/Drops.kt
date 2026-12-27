package app.woodyard.feature.truck

import app.woodyard.data.StockPart
import app.woodyard.data.ownBusinessId
import app.woodyard.feature.common.INSIDE
import app.woodyard.data.sharedBy
import app.woodyard.data.model.HALF
import app.woodyard.feature.common.weightKg
import app.woodyard.feature.stockin.paymentIsClear
import app.woodyard.feature.stockin.purchases
import app.woodyard.feature.stockin.newCashRow
import app.woodyard.feature.stockin.Cells
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.Postings
import app.woodyard.data.TruckDraft
import app.woodyard.data.model.Person
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.WeightCells
import app.woodyard.feature.common.addRow
import app.woodyard.feature.common.otherCosts
import app.woodyard.feature.common.rowKg
import app.woodyard.feature.common.rowValues
import app.woodyard.feature.common.weightTexts
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.FormValues
import app.woodyard.data.model.WeightUnit
import java.time.LocalDate

/** Filled straight at the workshops: the choice beside the warehouses. */
internal const val WORKSHOPS = "workshops"

/** The sale rate, for [RowField.Asking]: it is not of a row in the list, and neither is [INSIDE]. */
internal const val SALE = "sale"

/** Form field names for a truck, besides those of the list of buyers, or of workshops ([RowField]). */
internal object T {
    const val Warehouse = "warehouseId"
    const val Date = "date"
    const val Number = "number"
    const val Driver = "driver"
    const val Owner = "ownerId"
    /** Weight of the whole truck in munn, only when it is more than the buyers get. */
    const val Munn = "truckMunn"
    const val Loading = "loading"
    const val Rent = "rent"
    const val RentBy = "rentBy"
    const val Costs = "costs"
    const val Photos = "photos"
    // Only on a truck filled at the workshops, which goes to one buyer.
    const val Buyer = "buyerId"
    /** Blank until it is changed: the buyer's usual rate is used. */
    const val SaleRate = "saleRate"
    /** Blank until it is changed: the price of the last truck is used. */
    const val Inside = "insideRate"
    const val Collect = "collectCost"
    const val Less = "less"
    /** The partner who sells it with you, "" for none. */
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

/** The purchases of a truck filled at the workshops, each under its row. */
private fun Truck.purchases(): Map<String, Pickup> = pickups.associateBy { if (it.isDirect) newCashRow() else it.workshopId }

/** Empty for a new truck; everything as it was saved when [truck] is being changed. */
internal fun truckValues(truck: Truck?): Map<String, Any?> {
    val straight = truck?.straight == true
    val rows = truck?.takeIf { !straight }?.rows().orEmpty()
    val bought = truck?.purchases().orEmpty()
    val sold = truck?.drops?.firstOrNull()?.takeIf { straight }
    val spare = truck?.let { it.kg - it.drops.sumOf { d -> d.kg } } ?: 0.0
    return mapOf(
        T.Warehouse to if (straight) WORKSHOPS else truck?.warehouseId.orEmpty(), T.Date to (truck?.date ?: LocalDate.now()),
        T.Number to truck?.number.orEmpty(), T.Driver to truck?.driver.orEmpty(), T.Owner to truck?.ownerId.orEmpty(),
        T.Munn to if (truck != null && spare > 0.01) weightTexts(truck.kg, WeightUnit.Munn).first else "",
        T.Loading to typed(truck?.loadingLabour), T.Rent to typed(truck?.rent), T.RentBy to (truck?.rentBy ?: RentBy.Me),
        T.Costs to truck?.otherCosts.orEmpty(), T.Photos to emptyList<String>(),
        T.Buyer to sold?.buyerId.orEmpty(), T.SaleRate to typed(sold?.ratePerMunn), T.Less to typed(sold?.less),
        T.Collect to typed(truck?.collectCost), T.Inside to typed(truck?.insideRate), T.Supply to truck?.supplyPartnerId.orEmpty(),
    ) + rowValues((rows.keys + bought.keys).toList()) + bought.flatMap { (row, p) -> Cells(row).filled(p).toList() } + rows.flatMap { (row, d) ->
        val c = WeightCells(row)
        listOf(c.munn to "", c.kg to weightTexts(d.kg, WeightUnit.Kg).second, rateCell(row) to typed(d.ratePerMunn)) + paidValues(row, d)
    } + sold?.let { paidValues(it.buyerId, it) }.orEmpty()
}

private fun typed(amount: Long?) = amount?.takeIf { it > 0 }?.toString().orEmpty()

/** Puts a buyer on the page and returns the row. */
internal fun FormState.addBuyer(id: String): String {
    val c = WeightCells(id)
    if (addRow(id, listOf(c.munn, c.kg, rateCell(id), partCell(id)))) setPays(id, BuyerPays.None)
    return id
}

/** Everyone the page needs ([seen]: those this login may choose), what buyers paid per munn before, and the truck being changed. [insideRate] is the usual price to your own business. */
internal class TruckPeople(val all: List<Person>, seen: List<Person>, val trucks: List<Truck>, private val insideRate: Long, private val changing: Truck?) {
    val buyers = seen.filter { it.type == PersonType.Buyer && it.ownBusinessId == null }
    val workshops = seen.filter { it.type == PersonType.Workshop }
    val suppliers = all.filter { it.partnerRole == PartnerRole.Supply }
    val partners = all.filter { it.partnerRole == PartnerRole.Collect }
    /** Someone collects with you, so each purchase says whose its profit is. */
    val shares = partners.isNotEmpty()
    val byId = all.associateBy { it.id }
    private val before = changing?.rows().orEmpty()
    /** Newest first, so the first one found is the last rate. */
    private val lastRates = trucks.asReversed().flatMap { it.drops }.filter { it.ratePerMunn > 0 }.associate { it.buyerId to it.ratePerMunn }

    fun name(row: String) = byId[buyerOf(row)]?.name.orEmpty()

    /** Who sold the last truck with you, or the only one there is. */
    val usualSupplier get() = trucks.firstOrNull { it.straight }?.supplyPartnerId.let { last -> suppliers.firstOrNull { it.id == last } ?: suppliers.firstOrNull() }?.id.orEmpty()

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
            // What the buyer weighed stays, whatever is corrected here.
            receivedKg = old?.receivedKg, byFactory = old?.byFactory == true,
        )
    }
}

private fun FormValues.drop(row: String, people: TruckPeople) = paid(row, people.drop(row, rowKg(row), number(rateCell(row)).toLong()))

internal fun FormState.drop(row: String, people: TruckPeople): TruckDrop =
    WeightCells(row).let { read(RowField.Unit, it.munn, it.kg, rateCell(row), payCell(row), partCell(row)) }.drop(row, people)

/** Every buyer with a weight. */
internal fun FormValues.drops(people: TruckPeople): List<TruckDrop> =
    get<List<String>>(RowField.Rows).map { drop(it, people) }.filter { it.kg > 0 }

private fun FormValues.pickups(people: TruckPeople): List<Pickup> = purchases(people.all).map(people::shared)

/** All of [kg] to the one buyer. */
private fun FormValues.sale(people: TruckPeople, kg: Double): TruckDrop? {
    val buyer = string(T.Buyer)
    if (kg <= 0 || buyer.isEmpty()) return null
    return paid(buyer, people.drop(buyer, kg, number(T.SaleRate).toLong()).copy(less = number(T.Less).toLong()))
}

internal val FormValues.straight get() = string(T.Warehouse) == WORKSHOPS

internal fun FormValues.draft(people: TruckPeople, id: String?): TruckDraft {
    val pickups = if (straight) pickups(people) else emptyList()
    val drops = if (straight) listOfNotNull(sale(people, pickups.sumOf { it.kg })) else drops(people)
    return TruckDraft(
        id = id, warehouseId = if (straight) "" else get(T.Warehouse), number = string(T.Number), driver = string(T.Driver), ownerId = string(T.Owner).ifBlank { null },
        kg = if (straight) pickups.sumOf { it.kg } else truckKg(drops), drops = drops, loadingLabour = if (straight) 0 else number(T.Loading).toLong(),
        rent = number(T.Rent).toLong(), rentBy = get(T.RentBy), otherCosts = otherCosts(), slipPhotos = get(T.Photos), date = get(T.Date),
        pickups = pickups, collectCost = if (straight) number(T.Collect).toLong() else 0,
        insideRate = if (straight) people.insideRate(number(T.Inside).toLong()) else 0, supplyPartnerId = string(T.Supply).takeIf { straight && it.isNotEmpty() }, supplyShare = people.supplyShare(string(T.Supply)),
    )
}

/** What was weighed on the bridge, or else what the buyers get. */
private fun FormValues.truckKg(drops: List<TruckDrop>): Double =
    weightKg(WeightUnit.Munn, number(T.Munn), 0.0).takeIf { it > 0 } ?: drops.sumOf { it.kg }

/** The boxes that the money is worked out from. Not the number or the driver, so typing those redraws no total. */
private val moneyFields = arrayOf(
    T.Warehouse, T.Date, T.Munn, T.Loading, T.Rent, T.RentBy, T.Costs, T.Photos, T.Buyer, T.SaleRate, T.Less, T.Collect, T.Inside, T.Supply, RowField.Unit, RowField.Rows,
)

/** The truck as it stands on the page, for the bottom bar and its sheet. [averageCost] is what a munn in the warehouse has cost. */
internal fun FormState.truck(people: TruckPeople, averageCost: Long, parts: (kg: Double) -> List<StockPart> = { emptyList() }): Truck {
    val cells = watch<List<String>>(RowField.Rows).flatMap { row -> WeightCells(row).let { listOf(it.munn, it.kg) } + Cells(row).all + payCell(row) + partCell(row) } +
        watch<String>(T.Buyer).let { listOf(payCell(it), partCell(it)) }
    return Postings.newTruck("", read(*moneyFields, *cells.toTypedArray()).draft(people, null), null).let { it.copy(avgCostPerMunn = averageCost, parts = if (it.straight) emptyList() else parts(it.kg)) }
}

internal fun FormState.saleRate(people: TruckPeople): Long =
    read(T.SaleRate, T.Buyer).let { v -> v.number(T.SaleRate).toLong().takeIf { it > 0 } ?: people.usualRate(v.string(T.Buyer)) }

internal fun FormState.insideRate(people: TruckPeople): Long = people.insideRate(read(T.Inside).number(T.Inside).toLong())

/** What of [t] still has no rate, or no clear payment, as the row whose sheet asks for it; null when all is there. */
internal fun FormState.unclear(people: TruckPeople, t: Truck): String? =
    if (!t.straight) watch<List<String>>(RowField.Rows).firstOrNull { row -> drop(row, people).let { it.kg > 0 && it.ratePerMunn <= 0 } }
    else t.pickups.firstOrNull { it.ratePerMunn <= 0 || !it.paymentIsClear }?.id
        ?: SALE.takeIf { t.drops.any { it.ratePerMunn <= 0 } } ?: INSIDE.takeIf { t.money.partners && t.insideRate <= 0 }
