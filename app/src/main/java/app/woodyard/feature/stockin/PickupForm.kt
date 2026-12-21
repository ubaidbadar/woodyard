package app.woodyard.feature.stockin

import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.data.model.Permission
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
import app.woodyard.feature.common.AddPhoto
import app.woodyard.ui.components.rounded
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import app.woodyard.feature.common.weightField
import app.woodyard.ui.components.press
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.LaunchedEffect
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.data.model.Cost
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.WeightUnit
import androidx.compose.runtime.remember
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.WeightFields
import app.woodyard.feature.common.weightDefaults
import app.woodyard.feature.common.weightKg
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChipButton
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.util.UUID

private fun FormValues.kg() = weightKg()

private fun FormValues.rate() = number("rate").toLong()

private val FormScope.values get() = form.snapshot()

/**
 * One pick-up typed right on Stock in step 2: no extra tap to open a form (rehan). Its own small
 * [Form] for the workshop, weight and rate boxes; every change goes straight back to the run.
 * [showErrors] turns on once Next was pressed with something missing.
 */
@Composable
internal fun InlinePickup(
    p: Pickup,
    showErrors: Boolean,
    onChange: (Pickup) -> Unit,
    onRemove: (() -> Unit)?,
    /** Set on the workshop's own screen: shown with a lock and "Change". */
    presetWorkshop: String = "",
    onAnother: (() -> Unit)? = null,
) {
    var locked by rememberSaveable(p.id) { mutableStateOf(presetWorkshop.isNotBlank() && p.workshopId == presetWorkshop) }
    val latest by rememberUpdatedState(onChange)
    val tried by rememberUpdatedState(showErrors)
    // Without "Prices and rates" the workshop's usual rate is used, unseen; they only type the weight.
    val seeRates = can(Permission.SeeRates)
    Form(
        defaultValues = mapOf(
            "labourerId" to p.labourerId,
            "workshopId" to p.workshopId,
            "rate" to (p.ratePerMunn.takeIf { it > 0 }?.toString() ?: ""),
            "photos" to p.photos,
        ) + weightDefaults(p.kg.takeIf { it > 0 }),
        imeSubmits = false,
        onSubmit = {},
    ) {
        LaunchedEffect(Unit) {
            snapshotFlow { values to tried }.collect { (v, on) ->
                latest(Pickup(p.id, p.labourerId, v.get("workshopId"), v.kg(), v.rate(), v.get("photos")))
                errors.clear()
                if (on) problems(v, seeRates).forEach { (field, message) -> form.setError(field, message) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WorkshopPick(locked) { locked = false }
            if (seeRates) {
                WeightFields("Weight") { MoneyInput(register("rate"), "Rate per munn", Modifier.weight(1f)) }
                BillLine()
            } else {
                WeightFields("Weight")
                Notice("Price is set by the owner.", "You only type the weight.", icon = WyIcons.Lock)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    AddPhoto({ id -> setValue("photos", watch<List<String>>("photos") + id) }) { open ->
                        val n = watch<List<String>>("photos").size
                        DashedButton(if (n > 0) "Slip photo ($n)" else "Slip photo", open, Modifier.fillMaxWidth(), height = 48.dp, radius = 24.dp, icon = WyIcons.Camera)
                    }
                }
                if (onAnother != null) DashedButton("+ Another workshop", onAnother, Modifier.weight(1f), height = 48.dp, radius = 24.dp, border = Wy.Primary, background = Wy.Card)
            }
            if (onRemove != null) Text(
                "Remove this pick-up", Modifier.press(onClick = onRemove).padding(vertical = 6.dp),
                style = ts(13, 700, Wy.MoneyOut),
            )
        }
    }
}

/** What is still missing in one pick-up; empty when it can be saved. */
internal fun Pickup.isComplete(needRate: Boolean = true) = workshopId.isNotBlank() && kg > 0 && (!needRate || ratePerMunn > 0)

private fun problems(v: FormValues, needRate: Boolean): Map<String, String> = buildMap {
    if (v.get<String>("workshopId").isBlank()) put("workshopId", "Choose the workshop")
    if (v.kg() <= 0) put(v.weightField(), "Type the weight")
    if (needRate && v.rate() <= 0) put("rate", "Type the rate")
}

/** Workshop picker (any city). Choosing one fills its usual rate. */
@Composable
private fun FormScope.WorkshopPick(locked: Boolean = false, onUnlock: () -> Unit = {}) {
    val router = LocalRouter.current
    val access = LocalAccess.current
    val people = LocalRunPeople.current.data
    val workshops = remember(people, access) {
        access.visible(people.orEmpty().filter { it.type == PersonType.Workshop })
    }
    val field = register<String>("workshopId")
    SelectField(
        field, "Picked up from", "Picked up from", remember(workshops) { workshops.asChoices() },
        searchHint = "Search workshop or city",
        addLabel = "New workshop", onAdd = { router.push(Route.WorkshopForm()) }, locked = locked,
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

/** "Bill Rs 24,588 from advance · Left Rs 12,512" in one soft line, under the weight and rate. */
@Composable
private fun FormScope.BillLine() {
    val workshopId = watch<String>("workshopId")
    val workshop = LocalRunPeople.current.data?.firstOrNull { it.id == workshopId }
    val bill = form.read("unit", "munn", "kg", "rate").let { Math.round(it.kg() / Fmt.KG_PER_MUNN * it.rate()) }
    if (bill <= 0) return
    val advance = workshop?.advanceLeft?.coerceAtLeast(0) ?: 0
    Row(
        Modifier.fillMaxWidth().background(Wy.Primary50, rounded(12)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                append("Bill "); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(Fmt.rs(bill)) }
                append(if (advance > 0) " from advance" else "")
            },
            Modifier.weight(1f), style = WyType.BodyRegular,
        )
        if (advance - bill >= 0) Text("Left ${Fmt.rs(advance - bill)}", style = ts(13, 500, Wy.Muted))
        else Text("You owe ${Fmt.rs(bill - advance)}", style = ts(13, 600, Wy.MoneyOut))
    }
}

@Composable
private fun Line(label: String, value: String, muted: Boolean = false, bold: Boolean = false, color: Color = Wy.Text) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = if (muted) WyType.BodyMuted else WyType.BodyRegular)
        Text(value, style = ts(14, if (bold) 700 else 400, color))
    }
}

@Composable
private fun FormScope.SlipPhotoButton() = app.woodyard.feature.common.SlipPhotoButton(
    register("photos"), label = "Add slip photo", fontSize = 15,
)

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
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(register("label"), "What for", placeholder = "Loader rickshaw rent")
                MoneyInput(register("amount"), "Amount")
                Text("It is added to the cost of this stock in.", style = WyType.Muted)
                PrimaryButton("Add", submit, Modifier.fillMaxWidth(), size = ButtonSize.Block)
            }
        }
    }
}
