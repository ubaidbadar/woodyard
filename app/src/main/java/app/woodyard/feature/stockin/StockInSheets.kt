package app.woodyard.feature.stockin

import app.woodyard.ui.components.SubmitButton
import app.woodyard.feature.common.RateInput
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.LabeledField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.data.model.ONLY_MINE
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.priceOf
import app.woodyard.ui.components.ChipField
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.schema
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** What the rate sheet hands back, for the row's own boxes. */
internal class RateAndPayment(val rate: String, val pay: Pay, val part: String, val seller: String, val phone: String, val chosen: String)

/**
 * The rate, how it is paid and whose profit it is, for one row. All are rarely changed, so they wait here behind the rate's text button.
 * Nothing changes on the page until "Done".
 */
@Composable
internal fun RateSheet(name: String, purchase: Pickup, workshop: Person?, partners: List<Person>, onDone: (RateAndPayment) -> Unit, onClose: () -> Unit) {
    val usual = workshop?.ratePerMunn
    val direct = purchase.isDirect
    val shown = purchase.partnerId ?: ONLY_MINE
    Sheet("Rate and payment", onClose) {
        Form(
            defaultValues = mapOf(
                "rate" to (purchase.ratePerMunn.takeIf { it > 0 }?.toString() ?: ""),
                "pay" to if (purchase.paidCash) Pay.Cash else if (purchase.paidPart != null) Pay.Part else Pay.Account,
                "part" to (purchase.paidPart?.takeIf { it > 0 }?.toString() ?: ""),
                "seller" to purchase.seller.orEmpty(),
                "phone" to purchase.sellerPhone,
                "chosen" to shown,
            ),
            schema = schema {
                positive("rate", "Type the rate")
                rule("seller", required = false) { v -> "Type the seller's name".takeIf { direct && v.pay != Pay.Cash && v.string("seller").isBlank() } }
                rule("part", required = false) { v ->
                    when {
                        v.pay != Pay.Part || purchase.kg <= 0 -> null
                        v.number("part") <= 0 -> "Type how much you paid now"
                        v.number("part") >= priceOf(purchase.kg, v.number("rate").toLong()) -> "It must be less than the bill"
                        else -> null
                    }
                }
            },
            onSubmit = {
                // The usual rate stays blank in the row; any other becomes the usual rate when the stock in is saved.
                val rate = data.string("rate").takeUnless { it.toLongOrNull() == usual }.orEmpty()
                // Left as it was, the workshop's own setting still decides.
                val chosen = data.string("chosen").let { if (it == shown) purchase.chosen.orEmpty() else it }
                onDone(RateAndPayment(rate, data.pay, data.string("part"), data.string("seller"), data.string("phone"), chosen))
                onClose()
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
                Text(name, style = WyType.Section)
                RateInput(usual)
                PaymentFields(direct, workshop?.advanceLeft ?: 0)
                if (partners.isNotEmpty() && can(Permission.SeeProfit)) WhoseProfit(purchase, partners)
                BillAfter(purchase.kg, direct, workshop)
                SubmitButton("Done", submit)
            }
        }
    }
}

private val FormValues.pay get() = get<Pay>("pay")

/** On the account (cut from the advance, or paid later), part of it in cash, or all in cash; and who a cash purchase was from. */
@Composable
private fun FormScope.PaymentFields(direct: Boolean, advance: Long) {
    val pay = watch<Pay>("pay")
    // Owing someone who is not a workshop means saving them, which needs "Edit people".
    if (!direct || can(Permission.EditPeople)) LabeledField("Payment") {
        val account = Pay.Account to if (!direct && advance > 0) "Advance" else "Pay later"
        val part = Pay.Part to "Part cash"
        val cash = Pay.Cash to "Cash now"
        SegmentedTabs(if (direct) listOf(cash, part, account) else listOf(account, part, cash), pay, { setValue("pay", it) })
    }
    if (pay == Pay.Part) MoneyInput(register("part"), "Paid now")
    if (direct) {
        val later = pay != Pay.Cash
        TextInput(register("seller"), if (later) "Seller name" else "Seller name (optional)", placeholder = "Akram")
        if (later) TextInput(register("phone"), "Phone (optional)", placeholder = "0300 1234567", keyboard = KeyboardType.Phone)
    }
}

/** Shared with a partner who collects, or only yours. */
@Composable
private fun FormScope.WhoseProfit(purchase: Pickup, partners: List<Person>) {
    val field = register<String>("chosen")
    val options = partners.map {
        val percent = if (it.id == purchase.partnerId) purchase.partnerShare else it.sharePercent
        it.id to "$percent% ${tr("with")} ${it.name}"
    } + (ONLY_MINE to "Only mine")
    // Tabs hold two; more partners than one need the room of chips.
    if (options.size > 2) ChipField(field, "Profit of this purchase", options)
    else LabeledField("Profit of this purchase") { SegmentedTabs(field, options) }
}

/** "Bill Rs 40,000 · Advance left Rs 10,000", live with the boxes above it. */
@Composable
private fun FormScope.BillAfter(kg: Double, direct: Boolean, workshop: Person?) {
    val typed = form.read("rate", "pay", "part")
    val bill = priceOf(kg, typed.number("rate").toLong())
    if (bill <= 0) return
    val rest = when (typed.pay) {
        Pay.Cash -> 0L
        Pay.Part -> (bill - typed.number("part").toLong()).coerceAtLeast(0L)
        Pay.Account -> bill
    }
    val left = (workshop?.advanceLeft?.coerceAtLeast(0L) ?: 0L) - rest
    val (text, owing) = when {
        typed.pay == Pay.Cash -> tr("Paid in cash") to false
        direct -> "${tr("To pay later")} ${Fmt.rs(rest)}" to true
        left >= 0 -> "${tr("Advance left")} ${money(Permission.SeeAdvance, Fmt.rs(left))}" to false
        else -> "${tr("You owe")} ${money(Permission.SeeAdvance, Fmt.rs(-left))}" to true
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${tr("Bill")} ${Fmt.rs(bill)}", Modifier.weight(1f), style = WyType.BodyStrong)
        Text(text, style = ts(13, 600, if (owing) Wy.MoneyOut else Wy.Muted))
    }
}

/** How the total is made up. Opens from the total in the bottom bar. */
@Composable
internal fun TotalSheet(total: RunTotal, people: Map<String, Person>, onClose: () -> Unit) {
    Sheet("Total cost", onClose) {
        SumLine("Total weight", "${Fmt.kg(total.kg)} = ${Fmt.munnAndKg(total.kg)}")
        total.purchases.forEach { p ->
            val name = people[p.workshopId]?.name ?: p.seller?.ifBlank { null } ?: "Bought with cash"
            SumLine(name, Fmt.rs(p.bill), "${Fmt.munnAndKg(p.kg)} × ${Fmt.rs(p.ratePerMunn)}")
        }
        val cashNow = total.purchases.sumOf { it.cashPaid }
        if (cashNow > 0) SumLine("Paid in cash now", Fmt.rs(cashNow))
        val later = total.purchases.filter { it.isDirect }.sumOf { it.onAccount }
        if (later > 0) SumLine("To pay later", Fmt.rs(later))
        if (total.wages.isNotEmpty()) SumLine("${tr("Labour wages, unpaid")} (${total.wages.size})", Fmt.rs(total.wages.sum()))
        if (total.wages.size > 1) Text("Weight is shared equally between them.", style = WyType.Muted)
        total.costs.forEach { SumLine(it.label, Fmt.rs(it.amount)) }
        Row(Modifier.lineAbove(), verticalAlignment = Alignment.CenterVertically) {
            Text("Total cost", Modifier.weight(1f), style = WyType.BodyRegular)
            Text(Fmt.rs(total.cost), style = ts(18, 700))
        }
    }
}
