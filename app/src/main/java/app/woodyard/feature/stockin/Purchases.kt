package app.woodyard.feature.stockin

import app.woodyard.data.stockShares
import app.woodyard.data.sharedBy
import app.woodyard.feature.common.weightTexts
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Person
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.kgShare
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.WeightCells
import app.woodyard.feature.common.addRow
import app.woodyard.feature.common.otherCosts
import app.woodyard.feature.common.rowKg
import app.woodyard.feature.common.rowValues
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.FormValues
import java.time.LocalDate
import java.util.UUID

/**
 * Form field names for a stock in, besides those of the list ([RowField]). A row is a workshop id, or a "cash:…" id
 * for each cash purchase; its own boxes are its [WeightCells] and [Cells].
 */
internal object F {
    const val Warehouse = "warehouseId"
    const val Date = "date"
    const val Labourers = "labourerIds"
    const val Rent = "rent"
    const val Costs = "costs"
    const val Photos = "photos"
    const val Note = "note"
    /** Blank until it is changed: the price of the last stock in or truck is used. */
    const val Inside = "insideRate"
}

/** How one purchase is paid: all on the account (cut from the advance, or owed), some cash now, or all cash now. */
internal enum class Pay { Account, Part, Cash }

/** The rate and payment of one row, set from its sheet. */
internal class Cells(private val row: String) {
    /** Blank until it is changed: the workshop's usual rate is used. */
    val rate = "rate:$row"
    val pay = "pay:$row"
    val part = "part:$row"
    val seller = "seller:$row"
    val phone = "phone:$row"
    val all = arrayOf(rate, pay, part, seller, phone)

    /** The boxes of a purchase that was saved before, to be changed. */
    fun filled(p: Pickup): Map<String, Any?> = mapOf(
        WeightCells(row).munn to "", WeightCells(row).kg to weightTexts(p.kg, WeightUnit.Kg).second, rate to p.ratePerMunn.takeIf { it > 0 }?.toString().orEmpty(),
        pay to if (p.paidCash) Pay.Cash else if (p.paidPart != null) Pay.Part else Pay.Account, part to p.paidPart?.toString().orEmpty(),
        seller to p.seller.orEmpty(), phone to p.sellerPhone,
    )
}

private const val CASH = "cash:"

/** The choice in the "+" sheet, before the row has its own id. */
internal const val NEW_CASH = CASH

internal fun isCashRow(row: String) = row.startsWith(CASH)

internal fun newCashRow() = CASH + UUID.randomUUID()

internal fun startValues(): Map<String, Any?> = mapOf(
    F.Warehouse to "", F.Date to LocalDate.now(), F.Labourers to emptyList<String>(),
    F.Rent to "", F.Costs to emptyList<Cost>(), F.Photos to emptyList<String>(), F.Note to "", F.Inside to "",
) + rowValues()

/** Puts a workshop (or a new cash purchase, [NEW_CASH]) on the page and returns its row id. */
internal fun FormState.addRow(choice: String): String {
    val row = if (choice == NEW_CASH) newCashRow() else choice
    val w = WeightCells(row)
    val c = Cells(row)
    if (addRow(row, listOf(w.munn, w.kg, c.rate, c.part, c.seller, c.phone))) setValue(c.pay, if (isCashRow(row)) Pay.Cash else Pay.Account)
    return row
}

/** One row as a purchase. [workshop] gives the usual rate; a cash purchase has none. */
internal fun FormValues.purchase(row: String, workshop: Person?): Pickup {
    val c = Cells(row)
    val cash = isCashRow(row)
    val pay = get<Pay>(c.pay)
    return Pickup(
        id = row,
        workshopId = if (cash) "" else row,
        kg = rowKg(row),
        ratePerMunn = number(c.rate).toLong().takeIf { it > 0 } ?: workshop?.ratePerMunn ?: 0,
        seller = if (cash) string(c.seller) else null,
        sellerPhone = if (cash && pay != Pay.Cash) string(c.phone) else "",
        paidCash = pay == Pay.Cash,
        paidPart = if (pay == Pay.Part) number(c.part).toLong() else null,
    )
}

internal fun FormState.purchase(row: String, workshop: Person?): Pickup =
    WeightCells(row).let { read(RowField.Unit, it.munn, it.kg, *Cells(row).all) }.purchase(row, workshop)

/** Every row with a weight, and who shares in it. */
internal fun FormState.purchases(people: RunPeople): List<Pickup> =
    watch<List<String>>(RowField.Rows).map { row -> purchase(row, people.byId[row]) }.filter { it.kg > 0 }.map { it.sharedBy(people.byId) }

internal fun FormValues.purchases(people: RunPeople): List<Pickup> = purchases(people.all).map { it.sharedBy(people.byId) }

/** A row without its weight, to see who shares in it. */
internal fun emptyPickup(row: String) = Pickup(row, row, 0.0, 0)

internal fun FormValues.purchases(people: List<Person>): List<Pickup> =
    get<List<String>>(RowField.Rows).map { row -> purchase(row, people.firstOrNull { it.id == row }) }.filter { it.kg > 0 }

/** Writes what the rate sheet handed back into the row's boxes. */
internal fun FormState.set(row: String, new: RateAndPayment) {
    val c = Cells(row)
    setValue(c.rate, new.rate); setValue(c.pay, new.pay); setValue(c.part, new.part)
    setValue(c.seller, new.seller); setValue(c.phone, new.phone)
}

/** The part paid is less than the bill, and someone paid later has a name. */
internal val Pickup.paymentIsClear: Boolean
    get() = (paidPart == null || paidPart in 1 until bill) && (!isDirect || paidCash || !seller.isNullOrBlank())

/** Rent has its own box; the rest are added one by one. */
internal fun FormValues.costs(): List<Cost> =
    listOfNotNull(number(F.Rent).toLong().takeIf { it > 0 }?.let { Cost("Loader rickshaw rent", it) }) + otherCosts()

/** Wage of each labourer: their rate on an equal share of what was collected together. */
internal fun wagesOf(pickups: List<Pickup>, labourerIds: List<String>, people: List<Person>): Map<String, Long> =
    labourerIds.associateWith { id -> people.firstOrNull { it.id == id }?.wageFor(pickups.kgShare(labourerIds.size)) ?: 0 }

/** What the bottom bar and the total sheet show. */
internal data class RunTotal(val purchases: List<Pickup>, val wages: List<Long>, val costs: List<Cost>, val insideRate: Long) {
    val kg get() = purchases.sumOf { it.kg }
    val bills get() = purchases.sumOf { it.bill }
    /** The wages and everything else paid to bring it. */
    private val spent get() = wages.sum() + costs.sumOf { it.amount }
    val cost get() = bills + spent
    /** What the partners get of the workshops you share. */
    val shares get() = stockShares(purchases, spent, insideRate)
    val sharedKg get() = purchases.filter { it.partnerId != null }.sumOf { it.kg }
    val noInsideRate get() = insideRate <= 0 && sharedKg > 0
}

/** The price to your own business: what is typed, or else the last one. */
internal fun FormState.insideRate(people: RunPeople): Long = read(F.Inside).number(F.Inside).toLong().takeIf { it > 0 } ?: people.insideRate

internal fun FormState.total(people: RunPeople): RunTotal {
    val purchases = purchases(people)
    return RunTotal(purchases, wagesOf(purchases, watch(F.Labourers), people.all).values.toList(), read(F.Rent, F.Costs).costs(), insideRate(people))
}
