package app.woodyard.feature.truck

import app.woodyard.data.TruckDraft
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Person
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.priceOf
import app.woodyard.data.model.rentShare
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
import app.woodyard.util.Fmt
import java.time.LocalDate

/** Form field names for a truck, besides those of the list of buyers ([RowField]). */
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
}

/** Blank until it is changed: the buyer's usual rate is used. */
internal fun rateCell(row: String) = "rate:$row"

/** A row is the buyer's id; the second drop for one buyer on an older truck gets "id#2". */
internal fun buyerOf(row: String) = row.substringBefore('#')

private fun Truck.rows(): Map<String, TruckDrop> = drops.mapIndexed { i, d ->
    val before = drops.take(i).count { it.buyerId == d.buyerId }
    (if (before == 0) d.buyerId else "${d.buyerId}#${before + 1}") to d
}.toMap()

/** Empty for a new truck; everything as it was saved when [truck] is being changed. */
internal fun truckValues(truck: Truck?): Map<String, Any?> {
    val rows = truck?.rows().orEmpty()
    val spare = truck?.let { it.kg - it.drops.sumOf { d -> d.kg } } ?: 0.0
    return mapOf(
        T.Warehouse to truck?.warehouseId.orEmpty(), T.Date to (truck?.date ?: LocalDate.now()),
        T.Number to truck?.number.orEmpty(), T.Driver to truck?.driver.orEmpty(), T.Owner to truck?.ownerId.orEmpty(),
        T.Munn to if (truck != null && spare > 0.01) weightTexts(truck.kg, WeightUnit.Munn).first else "",
        T.Loading to typed(truck?.loadingLabour), T.Rent to typed(truck?.rent), T.RentBy to (truck?.rentBy ?: RentBy.Me),
        T.Costs to truck?.otherCosts.orEmpty(), T.Photos to emptyList<String>(),
    ) + rowValues(rows.keys.toList()) + rows.flatMap { (row, d) ->
        val c = WeightCells(row)
        listOf(c.munn to "", c.kg to weightTexts(d.kg, WeightUnit.Kg).second, rateCell(row) to typed(d.ratePerMunn))
    }
}

private fun typed(amount: Long?) = amount?.takeIf { it > 0 }?.toString().orEmpty()

/** Puts a buyer on the page and returns the row. */
internal fun FormState.addBuyer(id: String): String {
    val c = WeightCells(id)
    addRow(id, listOf(c.munn, c.kg, rateCell(id)))
    return id
}

/** Everyone the page needs, what buyers paid per munn before, and the truck being changed. */
internal class TruckPeople(val all: List<Person>, val buyers: List<Person>, val trucks: List<Truck>, private val changing: Truck?) {
    private val before = changing?.rows().orEmpty()
    private val byId = all.associateBy { it.id }
    /** Newest first, so the first one found is the last rate. */
    private val lastRates = trucks.asReversed().flatMap { it.drops }.filter { it.ratePerMunn > 0 }.associate { it.buyerId to it.ratePerMunn }

    fun name(row: String) = byId[buyerOf(row)]?.name.orEmpty()

    /** The buyer's own rate, or what they paid on the last truck. */
    fun usualRate(row: String): Long = byId[buyerOf(row)]?.ratePerMunn ?: lastRates[buyerOf(row)] ?: 0

    fun drop(row: String, kg: Double, typedRate: Long): TruckDrop {
        val old = before[row]
        return TruckDrop(
            buyerOf(row), kg, typedRate.takeIf { it > 0 } ?: usualRate(row),
            // What the buyer weighed belongs to the weight it was sent with.
            receivedKg = old?.receivedKg?.takeIf { old.kg == kg }, paid = old?.paid ?: 0,
        )
    }
}

private fun FormValues.drop(row: String, people: TruckPeople) = people.drop(row, rowKg(row), number(rateCell(row)).toLong())

internal fun FormState.drop(row: String, people: TruckPeople): TruckDrop =
    WeightCells(row).let { read(RowField.Unit, it.munn, it.kg, rateCell(row)) }.drop(row, people)

/** Every buyer with a weight. */
internal fun FormValues.drops(people: TruckPeople): List<TruckDrop> =
    get<List<String>>(RowField.Rows).map { drop(it, people) }.filter { it.kg > 0 }

internal fun FormValues.draft(people: TruckPeople, id: String?): TruckDraft {
    val drops = drops(people)
    return TruckDraft(
        id = id, warehouseId = get(T.Warehouse), number = string(T.Number), driver = string(T.Driver), ownerId = string(T.Owner).ifBlank { null },
        kg = truckKg(drops), drops = drops, loadingLabour = number(T.Loading).toLong(), rent = number(T.Rent).toLong(), rentBy = get(T.RentBy),
        otherCosts = otherCosts(), slipPhotos = get(T.Photos), date = get(T.Date),
    )
}

/** What was weighed on the bridge, or else what the buyers get. */
internal fun FormValues.truckKg(drops: List<TruckDrop>): Double =
    (number(T.Munn) * Fmt.KG_PER_MUNN).takeIf { it > 0 } ?: drops.sumOf { it.kg }

/** What the bottom bar and its sheet show. [averageCost] is what a munn in the warehouse has cost. */
internal data class TruckTotal(val drops: List<TruckDrop>, val kg: Double, val loading: Long, val rent: Long, val costs: List<Cost>, val averageCost: Long) {
    val sold get() = drops.sumOf { it.kg }
    val sale get() = drops.sumOf { it.amount }
    val sawdust get() = priceOf(kg, averageCost)
    val profit get() = sale - sawdust - loading - rent - costs.sumOf { it.amount }
}

internal fun FormState.truckTotal(people: TruckPeople, averageCost: Long): TruckTotal {
    val drops = watch<List<String>>(RowField.Rows).map { drop(it, people) }.filter { it.kg > 0 }
    val v = read(T.Munn, T.Loading, T.Rent, T.RentBy, T.Costs)
    return TruckTotal(
        drops, v.truckKg(drops), v.number(T.Loading).toLong(), rentShare(v.number(T.Rent).toLong(), v.get(T.RentBy)), v.otherCosts(), averageCost,
    )
}
