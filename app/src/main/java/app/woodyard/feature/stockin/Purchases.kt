package app.woodyard.feature.stockin

import app.woodyard.data.model.Cost
import app.woodyard.data.model.Person
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.model.kgShare
import app.woodyard.feature.common.weightKg
import app.woodyard.feature.common.weightTexts
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.FormValues
import java.time.LocalDate
import java.util.UUID

/** Form field names for a stock in. Each row on the page also has its own boxes, see [Cells]. */
internal object F {
    const val Warehouse = "warehouseId"
    const val Date = "date"
    const val Labourers = "labourerIds"
    /** Kg, munn or both: one choice for the whole page. */
    const val Unit = "unit"
    /** The rows on the page: workshop ids, and a "cash:…" id for each cash purchase. Rows with no weight are not saved. */
    const val Rows = "rows"
    /** The row whose rate and payment sheet is open, "" for none. */
    const val Asking = "askingRow"
    /** The row just added from "+": its box takes the cursor. */
    const val Added = "addedRow"
    /** The row just taken away ([RemovedRow]), for "Undo"; null for none. */
    const val Removed = "removedRow"
    const val Rent = "rent"
    const val Costs = "costs"
    const val Photos = "photos"
    const val Note = "note"
}

/** How one purchase is paid: all on the account (cut from the advance, or owed), some cash now, or all cash now. */
internal enum class Pay { Account, Part, Cash }

/** The names of one row's own boxes in the form, so typing in one row redraws only that row. */
internal class Cells(row: String) {
    val munn = "munn:$row"
    val kg = "kg:$row"
    /** Blank until it is changed: the workshop's usual rate is used. */
    val rate = "rate:$row"
    val pay = "pay:$row"
    val part = "part:$row"
    val seller = "seller:$row"
    val phone = "phone:$row"
    val all = arrayOf(munn, kg, rate, pay, part, seller, phone)
}

private const val CASH = "cash:"

/** The choice in the "+" sheet, before the row has its own id. */
internal const val NEW_CASH = CASH

internal fun isCashRow(row: String) = row.startsWith(CASH)

internal fun startValues(): Map<String, Any?> = mapOf(
    F.Warehouse to "", F.Date to LocalDate.now(), F.Labourers to emptyList<String>(), F.Unit to WeightUnit.Kg,
    F.Rows to emptyList<String>(), F.Asking to "", F.Added to "", F.Removed to null,
    F.Rent to "", F.Costs to emptyList<Cost>(), F.Photos to emptyList<String>(), F.Note to "",
)

/** Puts a workshop (or a new cash purchase, [NEW_CASH]) on the page and returns its row id. */
internal fun FormState.addRow(choice: String): String {
    val row = if (choice == NEW_CASH) CASH + UUID.randomUUID() else choice
    val rows = watch<List<String>>(F.Rows)
    if (row in rows) return row
    val c = Cells(row)
    listOf(c.munn, c.kg, c.rate, c.part, c.seller, c.phone).forEach { setValue(it, "") }
    setValue(c.pay, if (isCashRow(row)) Pay.Cash else Pay.Account)
    setValue(F.Rows, rows + row)
    return row
}

/** A row taken off the page, and where it was. Its boxes keep what was typed. */
internal class RemovedRow(val row: String, val at: Int)

internal fun FormState.removeRow(row: String) {
    val rows = watch<List<String>>(F.Rows)
    setValue(F.Rows, rows - row)
    setValue(F.Removed, RemovedRow(row, rows.indexOf(row)))
}

/** Puts the last removed row back in its place with its weight. */
internal fun FormState.undoRemove() {
    val gone = watch<RemovedRow?>(F.Removed) ?: return
    val rows = watch<List<String>>(F.Rows)
    if (gone.row !in rows) setValue(F.Rows, rows.toMutableList().apply { add(gone.at.coerceIn(0, size), gone.row) })
    setValue(F.Removed, null)
}

/** One row as a purchase. [workshop] gives the usual rate; a cash purchase has none. */
internal fun FormValues.purchase(row: String, workshop: Person?): Pickup {
    val c = Cells(row)
    val cash = isCashRow(row)
    val pay = get<Pay>(c.pay)
    return Pickup(
        id = row,
        workshopId = if (cash) "" else row,
        kg = weightKg(get(F.Unit), number(c.munn), number(c.kg)),
        ratePerMunn = number(c.rate).toLong().takeIf { it > 0 } ?: workshop?.ratePerMunn ?: 0,
        seller = if (cash) string(c.seller) else null,
        sellerPhone = if (cash && pay != Pay.Cash) string(c.phone) else "",
        paidCash = pay == Pay.Cash,
        paidPart = if (pay == Pay.Part) number(c.part).toLong() else null,
    )
}

internal fun FormState.purchase(row: String, workshop: Person?): Pickup = read(F.Unit, *Cells(row).all).purchase(row, workshop)

/** Every row with a weight. */
internal fun FormState.purchases(people: List<Person>): List<Pickup> =
    watch<List<String>>(F.Rows).map { row -> purchase(row, people.firstOrNull { it.id == row }) }.filter { it.kg > 0 }

internal fun FormValues.purchases(people: List<Person>): List<Pickup> =
    get<List<String>>(F.Rows).map { row -> purchase(row, people.firstOrNull { it.id == row }) }.filter { it.kg > 0 }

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
    listOfNotNull(number(F.Rent).toLong().takeIf { it > 0 }?.let { Cost("Loader rickshaw rent", it) }) + get<List<Cost>>(F.Costs)

/** Changes the tab and rewrites every typed weight in the new unit, so nothing is typed twice. */
internal fun FormScope.changeUnit(unit: WeightUnit) {
    val old = watch<WeightUnit>(F.Unit)
    if (unit == old) return
    // The removed row too: it may come back.
    val rows = watch<List<String>>(F.Rows) + listOfNotNull(watch<RemovedRow?>(F.Removed)?.row)
    val texts = rows.distinct().map { row ->
        val c = Cells(row)
        val typed = form.read(c.munn, c.kg)
        c to weightTexts(weightKg(old, typed.number(c.munn), typed.number(c.kg)), unit)
    }
    setValue(F.Unit, unit)
    texts.forEach { (c, text) -> setValue(c.munn, text.first); setValue(c.kg, text.second) }
}

/** Wage of each labourer: their rate on an equal share of what was collected together. */
internal fun wagesOf(pickups: List<Pickup>, labourerIds: List<String>, people: List<Person>): Map<String, Long> =
    labourerIds.associateWith { id -> people.firstOrNull { it.id == id }?.wageFor(pickups.kgShare(labourerIds.size)) ?: 0 }

/** What the bottom bar and the total sheet show. */
internal data class RunTotal(val purchases: List<Pickup>, val wages: List<Long>, val costs: List<Cost>) {
    val kg get() = purchases.sumOf { it.kg }
    val bills get() = purchases.sumOf { it.bill }
    val cost get() = bills + wages.sum() + costs.sumOf { it.amount }
}

internal fun FormState.total(people: List<Person>): RunTotal {
    val purchases = purchases(people)
    return RunTotal(purchases, wagesOf(purchases, watch(F.Labourers), people).values.toList(), read(F.Rent, F.Costs).costs())
}
