package app.woodyard.feature.stockin

import app.woodyard.data.model.priceOf
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.data.model.Permission
import app.woodyard.data.model.PersonType
import app.woodyard.ui.components.Notice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import app.woodyard.ui.components.rounded
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import app.woodyard.feature.common.weightField
import app.woodyard.ui.components.press
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.LaunchedEffect
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Pickup
import androidx.compose.runtime.remember
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.WeightFields
import app.woodyard.feature.common.weightDefaults
import app.woodyard.feature.common.weightKg
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.SegmentedTabs
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** How one purchase is paid: all on the account (cut from the advance, or owed), some cash now, or all cash now. */
private enum class Pay { Account, Part, Cash }

private val Pickup.pay get() = if (paidCash) Pay.Cash else if (paidPart != null) Pay.Part else Pay.Account

private fun FormValues.kg() = weightKg()

private fun FormValues.rate() = number("rate").toLong()

private fun FormValues.bill() = priceOf(kg(), rate())

private val FormScope.values get() = form.snapshot()

/**
 * One purchase typed right on Stock in: no extra tap to open a form (rehan). Its own small
 * [Form] for the seller, weight, rate and payment; every change goes straight back to the run.
 * [showErrors] turns on once Save was pressed with something missing.
 */
@Composable
internal fun InlinePickup(
    p: Pickup,
    /** false: the boxes are hidden but the form stays, so what was typed (and its unit) is kept. */
    open: Boolean,
    showErrors: Boolean,
    onChange: (Pickup) -> Unit,
    /** Set on the workshop's own screen: shown with a lock and "Change". */
    presetWorkshop: String = "",
    /** Workshops of the other pick-ups: they cannot be chosen again. */
    takenWorkshops: Set<String> = emptySet(),
) {
    var locked by rememberSaveable(p.id) { mutableStateOf(presetWorkshop.isNotBlank() && p.workshopId == presetWorkshop) }
    val latest by rememberUpdatedState(onChange)
    val tried by rememberUpdatedState(showErrors)
    // Without "Prices and rates" the workshop's usual rate is used, unseen; they only type the weight.
    val seeRates = can(Permission.SeeRates)
    Form(
        defaultValues = mapOf(
            "workshopId" to if (p.isDirect) "" else p.workshopId,
            "direct" to p.isDirect,
            "seller" to p.seller.orEmpty(),
            "phone" to p.sellerPhone,
            "pay" to p.pay,
            "part" to (p.paidPart?.takeIf { it > 0 }?.toString() ?: ""),
            "rate" to (p.ratePerMunn.takeIf { it > 0 }?.toString() ?: ""),
        ) + weightDefaults(p.kg.takeIf { it > 0 }),
        imeSubmits = false,
        onSubmit = {},
    ) {
        LaunchedEffect(Unit) {
            snapshotFlow { values to tried }.collect { (v, on) ->
                val direct = v.get<Boolean>("direct")
                val pay = v.get<Pay>("pay")
                latest(
                    Pickup(
                        p.id, if (direct) "" else v.get("workshopId"), v.kg(), v.rate(), p.photos,
                        seller = if (direct) v.string("seller") else null,
                        sellerPhone = if (direct && pay != Pay.Cash) v.string("phone") else "",
                        paidCash = pay == Pay.Cash,
                        paidPart = if (pay == Pay.Part) v.number("part").toLong() else null,
                    ),
                )
                errors.clear()
                if (on) problems(v, seeRates).forEach { (field, message) -> form.setError(field, message) }
            }
        }
        if (open) Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
            val direct = watch<Boolean>("direct")
            // A cash purchase has no usual rate, so only someone who may see rates can record one.
            if (seeRates && !locked) SourceTabs(direct)
            if (direct) SellerFields() else WorkshopPick(takenWorkshops, locked) { locked = false }
            if (seeRates) {
                WeightFields("Weight") { MoneyInput(register("rate"), "Rate per munn", Modifier.weight(1f)) }
                PaymentTabs(direct)
                BillLine()
            } else {
                WeightFields("Weight")
                Notice("Price is set by the owner.", "You only type the weight.", icon = WyIcons.Lock)
            }
        }
    }
}

/** What is still missing in one purchase; empty when it can be saved. */
internal fun Pickup.isComplete(needRate: Boolean = true) = kg > 0 && (!needRate || ratePerMunn > 0) && (paidPart == null || paidPart in 1 until bill) &&
    if (isDirect) paidCash || !seller.isNullOrBlank() else workshopId.isNotBlank()

private fun problems(v: FormValues, needRate: Boolean): Map<String, String> = buildMap {
    if (!v.get<Boolean>("direct")) {
        if (v.get<String>("workshopId").isBlank()) put("workshopId", "Choose the workshop")
    } else if (v.get<Pay>("pay") != Pay.Cash && v.string("seller").isBlank()) put("seller", "Type the seller's name")
    if (v.kg() <= 0) put(v.weightField(), "Type the weight")
    if (needRate && v.rate() <= 0) put("rate", "Type the rate")
    if (v.get<Pay>("pay") == Pay.Part) {
        if (v.number("part") <= 0) put("part", "Type how much you paid now")
        else if (v.bill() > 0 && v.number("part") >= v.bill()) put("part", "It must be less than the bill")
    }
}

/** A workshop, or a cash purchase from anyone else (who is usually paid on the spot). */
@Composable
private fun FormScope.SourceTabs(direct: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Bought from")
        SegmentedTabs(listOf(false to "Workshop", true to "Cash purchase"), direct, {
            setValue("direct", it)
            setValue("pay", if (it) Pay.Cash else Pay.Account)
        })
    }
}

@Composable
private fun FormScope.SellerFields() {
    val later = watch<Pay>("pay") != Pay.Cash
    TextInput(register("seller"), if (later) "Seller name" else "Seller name (optional)", placeholder = "Akram")
    if (later) TextInput(register("phone"), "Phone (optional)", placeholder = "0300 1234567", keyboard = KeyboardType.Phone)
}

/** On the account (cut from the advance, or paid later), part of it in cash, or all in cash. */
@Composable
private fun FormScope.PaymentTabs(direct: Boolean) {
    val pay = watch<Pay>("pay")
    val workshopId = watch<String>("workshopId")
    val advance = LocalRunPeople.current.data?.firstOrNull { it.id == workshopId }?.advanceLeft ?: 0
    // Owing someone who is not a workshop means saving them, which needs "Edit people".
    if (direct && !can(Permission.EditPeople) && pay == Pay.Cash) return
    val account = Pay.Account to if (!direct && advance > 0) "Advance" else "Pay later"
    val part = Pay.Part to "Part cash"
    val cash = Pay.Cash to "Cash now"
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Payment")
        SegmentedTabs(if (direct) listOf(cash, part, account) else listOf(account, part, cash), pay, { setValue("pay", it) })
    }
    if (pay == Pay.Part) MoneyInput(register("part"), "Paid now")
}

/** Workshop picker (any city). Choosing one fills its usual rate. */
@Composable
private fun FormScope.WorkshopPick(taken: Set<String>, locked: Boolean, onUnlock: () -> Unit) {
    val all = runWorkshops()
    val workshops = remember(all, taken) { all.filterNot { it.id in taken } }
    val field = register<String>("workshopId")
    SelectField(
        field, "Picked up from", "Picked up from", remember(workshops) { workshops.asChoices() },
        searchHint = "Search workshop or city",
        addLabel = "New workshop".takeIf { can(Permission.EditPeople) }, addForm = { choose -> QuickPersonForm(PersonType.Workshop) { choose(it.id) } }, locked = locked,
    )
    if (locked) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Set from the workshop screen. ", style = WyType.Muted)
        Text("Change", Modifier.press(onClick = onUnlock).padding(vertical = 6.dp), style = WyType.Action)
    }
    // Also when the list arrives after the workshop was already chosen (Stock in from its ledger).
    LaunchedEffect(field.value, workshops) {
        val usual = workshops.firstOrNull { it.id == field.value }?.ratePerMunn
        if (usual != null && watch<String>("rate").isBlank()) setValue("rate", usual.toString())
    }
}

/** "Bill Rs 24,588 · Left Rs 12,512" in one soft line under the payment: the bill, and what it leaves. */
@Composable
private fun FormScope.BillLine() {
    val direct = watch<Boolean>("direct")
    val pay = watch<Pay>("pay")
    val workshopId = watch<String>("workshopId")
    val workshop = LocalRunPeople.current.data?.firstOrNull { it.id == workshopId }
    val typed = form.read("unit", "munn", "kg", "rate", "part")
    val bill = typed.bill()
    if (bill <= 0) return
    // Too much typed as the part paid shows its own error; the line then says nothing is left.
    val rest = if (pay == Pay.Part) (bill - typed.number("part").toLong()).coerceAtLeast(0L) else bill
    val left = (workshop?.advanceLeft?.coerceAtLeast(0L) ?: 0L) - rest
    val (text, owing) = when {
        pay == Pay.Cash -> tr("Paid in cash") to false
        direct -> "${tr("To pay later")} ${Fmt.rs(rest)}" to true
        left >= 0 -> "${tr("Left")} ${money(Permission.SeeAdvance, Fmt.rs(left))}" to false
        else -> "${tr("You owe")} ${money(Permission.SeeAdvance, Fmt.rs(-left))}" to true
    }
    Row(
        Modifier.fillMaxWidth().background(Wy.Primary50, rounded(12)).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString { append("${tr("Bill")} "); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(Fmt.rs(bill)) } },
            Modifier.weight(1f), style = WyType.BodyRegular,
        )
        Text(text, style = ts(13, if (owing) 600 else 500, if (owing) Wy.MoneyOut else Wy.Muted))
    }
}

/** Small sheet: name and amount of one extra cost of the run (rickshaw rent, tea). */
@Composable
fun AddCostSheet(onAdd: (Cost) -> Unit, onClose: () -> Unit) {
    Sheet("Add cost", onClose) {
        Form(
            defaultValues = mapOf("label" to "", "amount" to ""),
            schema = schema {
                required("label", "What was it for?")
                positive("amount", "Type the amount")
            },
            onSubmit = { onAdd(Cost(data.string("label"), data.number("amount").toLong())); onClose() },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
                TextInput(register("label"), "What for", placeholder = "Loader rickshaw rent")
                MoneyInput(register("amount"), "Amount")
                Text("It is added to the cost of this stock in.", style = WyType.Muted)
                PrimaryButton("Add", submit, Modifier.fillMaxWidth(), size = ButtonSize.Block)
            }
        }
    }
}
