package app.woodyard.feature.stockin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Cost
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.useLive
import app.woodyard.feature.common.asChoices
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.SystemBackHandler
import app.woodyard.platform.usePhotoPicker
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

/** Weight typed in munn, kg or both, as kg. Decimals allowed ("120.55" munn). */
private fun FormValues.kg(): Double = when (get<WeightUnit>("unit")) {
    WeightUnit.Munn -> number("munn") * Fmt.KG_PER_MUNN
    WeightUnit.Kg -> number("kg")
    WeightUnit.Mixed -> number("munn") * Fmt.KG_PER_MUNN + number("kg")
}

private fun FormValues.rate() = number("rate").toLong()

private val FormScope.values get() = form.snapshot()

/**
 * "Add pick-up": one labourer, one workshop, weight and rate. Opens over Stock in step 2
 * and hands the pick-up back with [onSave]; nothing is saved to the database until Stock in is saved.
 */
@Composable
fun PickupForm(labourerId: String, existing: Pickup?, onSave: (Pickup) -> Unit, onClose: () -> Unit) {
    SystemBackHandler(true, onClose)
    Form(
        defaultValues = mapOf(
            "labourerId" to labourerId,
            "workshopId" to (existing?.workshopId ?: ""),
            "unit" to WeightUnit.Munn,
            "munn" to (existing?.let { Fmt.num(it.kg / Fmt.KG_PER_MUNN) } ?: ""),
            "kg" to "",
            "rate" to (existing?.ratePerMunn?.toString() ?: ""),
            "photos" to (existing?.slipPhotos ?: 0),
        ),
        schema = schema {
            required("workshopId", "Choose the workshop")
            rule("munn") { v -> "Type the weight".takeIf { v.kg() <= 0 && v.get<WeightUnit>("unit") != WeightUnit.Kg } }
            rule("kg") { v -> "Type the weight".takeIf { v.kg() <= 0 && v.get<WeightUnit>("unit") == WeightUnit.Kg } }
            rule("rate") { v -> "Type the rate".takeIf { v.rate() <= 0 } }
        },
        onSubmit = {
            onSave(
                Pickup(
                    existing?.id ?: UUID.randomUUID().toString(),
                    data.get("labourerId"), data.get("workshopId"), data.kg(), data.rate(), data.get("photos"),
                ),
            )
            onClose()
        },
    ) {
        Screen(
            top = { TopBar("Add pick-up", onBack = onClose) },
            spacing = 12.dp,
            bottom = {
                SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                    ChipButton("Cancel", onClose)
                    PrimaryButton("Save pick-up", submit, Modifier.weight(1f), size = ButtonSize.Hero)
                }
            },
        ) {
            LabourerPick()
            WorkshopPick()
            WeightFields()
            BillCard()
            SlipPhotoButton()
        }
    }
}

@Composable
private fun FormScope.LabourerPick() {
    val repo = useRepo()
    val labourers = useLive { repo.people() }.data.orEmpty().filter { it.type == PersonType.Labourer }
    SelectField(
        register<String>("labourerId"), "Labourer", "Labourer",
        labourers.asChoices { "Collected for you · wage ${it.rateLabel.replaceFirstChar(Char::lowercase)}" },
    )
}

/** Workshop picker (any city). Choosing one fills its usual rate. */
@Composable
private fun FormScope.WorkshopPick() {
    val repo = useRepo()
    val router = LocalRouter.current
    val workshops = useLive { repo.people() }.data.orEmpty().filter { it.type == PersonType.Workshop }
    val field = register<String>("workshopId")
    SelectField(
        field, "Picked up from", "Picked up from", workshops.asChoices(),
        searchHint = "Search workshop or city",
        addLabel = "New workshop", onAdd = { router.push(Route.PersonForm()) },
    )
    LaunchedEffect(field.value) {
        val usual = workshops.firstOrNull { it.id == field.value }?.ratePerMunn
        if (usual != null && watch<String>("rate").isBlank()) setValue("rate", usual.toString())
    }
}

/** Munn | Kg | Munn + Kg, then the weight and the rate side by side. */
@Composable
private fun FormScope.WeightFields() {
    val unit = register<WeightUnit>("unit")
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FieldLabel("Weight")
        SegmentedTabs(WeightUnit.entries.map { it to it.label }, unit.value, unit.onChange)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (unit.value != WeightUnit.Kg) WeightInput(register("munn"), "Munn", Modifier.weight(1f))
        if (unit.value != WeightUnit.Munn) WeightInput(register("kg"), "Kg", Modifier.weight(1f), unit = "kg")
        if (unit.value != WeightUnit.Mixed) MoneyInput(register("rate"), "Rate per munn", Modifier.weight(1f))
    }
    if (unit.value == WeightUnit.Mixed) MoneyInput(register("rate"), "Rate per munn")
}

/** Bill, how much comes from the advance, and what is left after. */
@Composable
private fun FormScope.BillCard() {
    val repo = useRepo()
    val workshopId = watch<String>("workshopId")
    val workshop = useLive(workshopId) { repo.person(workshopId) }.data
    val bill = values.let { Math.round(it.kg() / Fmt.KG_PER_MUNN * it.rate()) }
    if (bill <= 0) return
    val advance = workshop?.advanceLeft?.coerceAtLeast(0) ?: 0
    val fromAdvance = minOf(bill, advance)
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), spacing = 6.dp) {
        Line("Sawdust bill", Fmt.rs(bill), bold = true)
        Line("Taken from advance", Fmt.rs(fromAdvance), muted = true)
        if (advance - bill >= 0) Line("Advance left after this", Fmt.rs(advance - bill), muted = true, bold = true, color = Wy.Primary700)
        else Line("You will owe", Fmt.rs(bill - advance), muted = true, bold = true, color = Wy.MoneyOut)
    }
}

@Composable
private fun Line(label: String, value: String, muted: Boolean = false, bold: Boolean = false, color: Color = Wy.Text) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = if (muted) ts(14, 400, Wy.Muted) else ts(14))
        Text(value, style = ts(14, if (bold) 700 else 400, color))
    }
}

@Composable
private fun FormScope.SlipPhotoButton() {
    val photos = register<Int>("photos")
    val pick = usePhotoPicker { photos.value = photos.value + 1 }
    DashedButton(
        if (photos.value == 0) "Add slip photo" else "Slip photo added (${photos.value})",
        pick, height = 48.dp, icon = WyIcons.Camera, fontSize = 15, weight = 600,
        background = Color.White, center = false,
    )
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
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(register("label"), "What for", placeholder = "Loader rickshaw rent")
                MoneyInput(register("amount"), "Amount")
                Text("It is added to the cost of this stock in.", style = WyType.Muted)
                PrimaryButton("Add", submit, Modifier.fillMaxWidth(), size = ButtonSize.Block)
            }
        }
    }
}
