package app.woodyard.feature.stockin

import app.woodyard.data.sharedBy
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.StockInRecord
import app.woodyard.data.wageIn
import app.woodyard.feature.common.weightTexts
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.model.Cost
import app.woodyard.data.model.ONLY_MINE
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
    /** Whose profit it is, when chosen for this purchase. */
    val chosen = "chosen:$row"
    val all = arrayOf(rate, pay, part, seller, phone, chosen)

    /** The boxes of a purchase that was saved before, to be changed. */
    fun filled(p: Pickup): Map<String, Any?> = mapOf(
        WeightCells(row).munn to "", WeightCells(row).kg to weightTexts(p.kg, WeightUnit.Kg).second, rate to p.ratePerMunn.takeIf { it > 0 }?.toString().orEmpty(),
        pay to if (p.paidCash) Pay.Cash else if (p.paidPart != null) Pay.Part else Pay.Account, part to p.paidPart?.toString().orEmpty(),
        seller to p.seller.orEmpty(), phone to p.sellerPhone, chosen to (p.partnerId ?: ONLY_MINE),
    )
}

private const val CASH = "cash:"

/** The choice in the "+" sheet, before the row has its own id. */
internal const val NEW_CASH = CASH

internal fun isCashRow(row: String) = row.startsWith(CASH)

internal fun newCashRow() = CASH + UUID.randomUUID()

/** A row is the workshop's id; a second purchase from one workshop on an older stock in gets "id#2". */
internal fun workshopOf(row: String) = row.substringBefore('#')

/** The rent has its own box, and is saved under this name with the other costs. */
private const val RENT = "Loader rickshaw rent"

internal fun startValues(): Map<String, Any?> = mapOf(
    F.Warehouse to "", F.Date to LocalDate.now(), F.Labourers to emptyList<String>(),
    F.Rent to "", F.Costs to emptyList<Cost>(), F.Photos to emptyList<String>(), F.Note to "",
) + rowValues()

/** Everything as it was saved, for a stock in that is being changed. */
internal fun savedValues(s: StockInRecord): Map<String, Any?> {
    val rows = s.pickups.mapIndexed { i, p ->
        val before = s.pickups.take(i).count { !it.isDirect && it.workshopId == p.workshopId }
        (if (p.isDirect) newCashRow() else if (before == 0) p.workshopId else "${p.workshopId}#${before + 1}") to p
    }
    val rent = s.costs.firstOrNull { it.label == RENT }
    return startValues() + mapOf(
        F.Warehouse to s.warehouseId, F.Date to s.date, F.Labourers to s.labourerIds, F.Rent to rent?.amount?.toString().orEmpty(),
        F.Costs to if (rent == null) s.costs else s.costs - rent, F.Photos to s.photos, F.Note to s.note,
    ) + rowValues(rows.map { it.first }) + rows.flatMap { (row, p) -> Cells(row).filled(p).toList() }
}

/** Puts a workshop (or a new cash purchase, [NEW_CASH]) on the page and returns its row id. */
internal fun FormState.addRow(choice: String): String {
    val row = if (choice == NEW_CASH) newCashRow() else choice
    val w = WeightCells(row)
    val c = Cells(row)
    if (addRow(row, listOf(w.munn, w.kg, c.rate, c.part, c.seller, c.phone, c.chosen))) setValue(c.pay, if (isCashRow(row)) Pay.Cash else Pay.Account)
    return row
}

/** One row as a purchase. [workshop] gives the usual rate; a cash purchase has none. */
internal fun FormValues.purchase(row: String, workshop: Person?): Pickup {
    val c = Cells(row)
    val cash = isCashRow(row)
    val pay = get<Pay>(c.pay)
    return Pickup(
        id = row,
        workshopId = if (cash) "" else workshopOf(row),
        kg = rowKg(row),
        ratePerMunn = number(c.rate).toLong().takeIf { it > 0 } ?: workshop?.ratePerMunn ?: 0,
        seller = if (cash) string(c.seller) else null,
        sellerPhone = if (cash && pay != Pay.Cash) string(c.phone) else "",
        paidCash = pay == Pay.Cash,
        paidPart = if (pay == Pay.Part) number(c.part).toLong() else null,
        chosen = string(c.chosen).ifEmpty { null },
    )
}

internal fun FormState.purchase(row: String, workshop: Person?): Pickup =
    WeightCells(row).let { read(RowField.Unit, it.munn, it.kg, *Cells(row).all) }.purchase(row, workshop)

/** Who sawdust is bought from in a form, and who shares in it. What was [agreed] on a saved one stays. */
internal open class Sellers(val all: List<Person>, private val agreed: List<Pickup>) {
    val byId = all.associateBy { it.id }
    val partners = all.filter { it.partnerRole == PartnerRole.Collect }
    /** Someone collects with you, so each purchase says whose its profit is. */
    val shares = partners.isNotEmpty()

    /** With who shares in it, and how much of the profit is his. */
    fun shared(p: Pickup) = p.sharedBy(byId, agreed)
}

/** Every row with a weight, and who shares in it. */
internal fun FormState.purchases(people: RunPeople): List<Pickup> =
    watch<List<String>>(RowField.Rows).map { row -> purchase(row, people.workshop(row)) }.filter { it.kg > 0 }.map(people::shared)

internal fun FormValues.purchases(people: RunPeople): List<Pickup> = purchases(people.all).map(people::shared)

internal fun FormValues.purchases(people: List<Person>, rows: List<String> = get(RowField.Rows)): List<Pickup> =
    rows.map { row -> purchase(row, people.firstOrNull { it.id == workshopOf(row) }) }.filter { it.kg > 0 }

/** Writes what the rate sheet handed back into the row's boxes. */
internal fun FormState.set(row: String, new: RateAndPayment) {
    val c = Cells(row)
    setValue(c.rate, new.rate); setValue(c.pay, new.pay); setValue(c.part, new.part)
    setValue(c.seller, new.seller); setValue(c.phone, new.phone); setValue(c.chosen, new.chosen)
}

/** The part paid is less than the bill, and someone paid later has a name. */
internal val Pickup.paymentIsClear: Boolean
    get() = (paidPart == null || paidPart in 1 until bill) && (!isDirect || paidCash || !seller.isNullOrBlank())

/** Rent has its own box; the rest are added one by one. */
internal fun FormValues.costs(): List<Cost> =
    listOfNotNull(number(F.Rent).toLong().takeIf { it > 0 }?.let { Cost(RENT, it) }) + otherCosts()

/** Wage of each labourer: their rate on an equal share of what was collected together. */
internal fun wagesOf(pickups: List<Pickup>, labourerIds: List<String>, people: RunPeople): Map<String, Long> =
    labourerIds.associateWith { id -> people.byId[id]?.wageIn(people.changing, pickups.kgShare(labourerIds.size)) ?: 0 }

/** What the bottom bar and the total sheet show. */
internal data class RunTotal(val purchases: List<Pickup>, val wages: List<Long>, val costs: List<Cost>) {
    val kg get() = purchases.sumOf { it.kg }
    val bills get() = purchases.sumOf { it.bill }
    /** The wages and everything else paid to bring it. */
    private val spent get() = wages.sum() + costs.sumOf { it.amount }
    val cost get() = bills + spent
}

internal fun FormState.total(people: RunPeople): RunTotal {
    val purchases = purchases(people)
    return RunTotal(purchases, wagesOf(purchases, watch(F.Labourers), people).values.toList(), read(F.Rent, F.Costs).costs())
}
