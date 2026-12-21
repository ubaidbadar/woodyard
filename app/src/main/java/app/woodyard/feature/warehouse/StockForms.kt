package app.woodyard.feature.warehouse

import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import app.woodyard.ui.components.OutlineButton
import app.woodyard.platform.useCurrentLocation
import app.woodyard.feature.common.PhotoCircle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import app.woodyard.app.useRepo
import app.woodyard.data.model.Role
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.useLive
import app.woodyard.feature.common.SlipPhotoButton
import app.woodyard.feature.common.WeightFields
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.weightDefaults
import app.woodyard.feature.common.weightField
import app.woodyard.feature.common.weightKg
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SkeletonForm
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.SwitchRow
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.components.card
import app.woodyard.ui.components.press
import app.woodyard.data.UserError
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** Save bar with a grey note on the left: "Total stock stays same · Move". */
@Composable
private fun FormScope.NoteSaveBar(note: String, action: String) {
    SaveBar {
        Text(note, Modifier.weight(1f), style = WyType.Muted)
        PrimaryButton(action, submit, loading = loading)
    }
}

/** Picks [fallback] (or the first warehouse) when the field is still empty. */
@Composable
private fun FormScope.WarehouseField(name: String, label: String, list: List<Warehouse>, fallback: String?, prefix: String = "Now") {
    val field = register<String>(name)
    LaunchedEffect(list) { if (field.value.isBlank()) (fallback ?: list.firstOrNull()?.id)?.let { field.value = it } }
    SelectField(field, label, label, list.asChoices(prefix))
}

// ---------- Move stock ----------

/** Move sawdust from one warehouse to another. Total stock stays the same. */
@Composable
fun MoveStockScreen(fromId: String?) {
    val repo = useRepo()
    val router = LocalRouter.current
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    Form(
        defaultValues = mapOf("fromId" to "", "toId" to "", "truck" to "", "cost" to "", "photos" to emptyList<String>()) +
            weightDefaults(unit = WeightUnit.Mixed),
        schema = schema {
            rule("toId") { v -> "Choose another warehouse".takeIf { v.string("toId").isBlank() || v.string("toId") == v.string("fromId") } }
            rule("munn") { v -> "Type the weight".takeIf { v.weightKg() <= 0 && v.weightField() == "munn" } }
            rule("kg") { v -> "Type the weight".takeIf { v.weightKg() <= 0 && v.weightField() == "kg" } }
        },
        onSubmit = {
            val from = warehouses.first { it.id == data.string("fromId") }
            if (data.weightKg() > from.stockKg) throw UserError("Only ${Fmt.munn(from.stockKg)} in ${from.city}.", data.weightField())
            repo.moveStock(data.string("fromId"), data.string("toId"), data.weightKg(), data.string("truck").ifBlank { null }, data.number("cost").toLong(), data.get("photos"))
            router.back()
        },
    ) {
        Screen(top = { TopBar("Move stock") }, bottom = { NoteSaveBar("Total stock stays same", "Move") }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WarehouseField("fromId", "From warehouse", warehouses, fromId)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { WyIcon(WyIcons.Move, 22.dp, Wy.Primary700) }
                WarehouseField("toId", "To warehouse", warehouses, warehouses.firstOrNull { it.id != (fromId ?: warehouses.firstOrNull()?.id) }?.id)
            }
            WeightFields("Weight to move")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextInput(register("truck"), "Truck (optional)", Modifier.weight(1f), placeholder = "LEA-221")
                MoneyInput(register("cost"), "Transport cost", Modifier.weight(1f))
            }
            SlipPhotoButton(register("photos"), label = "Add photo")
            AfterMove(warehouses)
        }
    }
}

/** "After: Lahore / Faisalabad  1,079.25 / 970.75", live while typing. */
@Composable
private fun FormScope.AfterMove(list: List<Warehouse>) {
    val v = form.read("fromId", "toId", "unit", "munn", "kg")
    val from = list.firstOrNull { it.id == v.string("fromId") } ?: return
    val to = list.firstOrNull { it.id == v.string("toId") } ?: return
    val kg = v.weightKg()
    Card(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Text("After: ${from.city} / ${to.city}", Modifier.weight(1f), style = WyType.BodyRegular)
            Text("${Fmt.munn(from.stockKg - kg, unit = false)} / ${Fmt.munn(to.stockKg + kg, unit = false)}", style = WyType.BodyStrong)
        }
    }
}

// ---------- Stock correction ----------

private val reasons = listOf("Dried", "Wet", "Waste", "Spoiled", "Theft", "Recount")

/** After weighing: type what you counted, pick a reason. The change is kept in history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockCorrectionScreen(warehouseId: String?) {
    val repo = useRepo()
    val router = LocalRouter.current
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    Form(
        defaultValues = mapOf("warehouseId" to "", "reason" to "Dried", "photos" to emptyList<String>()) + weightDefaults(unit = WeightUnit.Mixed),
        schema = schema {
            rule("munn") { v -> "Type what you counted".takeIf { v.weightKg() <= 0 && v.weightField() == "munn" } }
            rule("kg") { v -> "Type what you counted".takeIf { v.weightKg() <= 0 && v.weightField() == "kg" } }
        },
        onSubmit = {
            repo.correctStock(data.string("warehouseId"), data.weightKg(), data.string("reason"), data.get("photos"))
            router.back()
        },
    ) {
        Screen(top = { TopBar("Stock correction") }, bottom = { NoteSaveBar("Saved in change history", "Save") }) {
            WarehouseField("warehouseId", "Warehouse", warehouses, warehouseId, prefix = "App says")
            WeightFields("You counted")
            Difference(warehouses)
            Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
                FieldLabel("Reason")
                val reason = register<String>("reason")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    reasons.forEach { r -> Chip(r, reason.value == r, { reason.value = r }) }
                }
            }
            SlipPhotoButton(register("photos"), label = "Add photo of weighing")
        }
    }
}

@Composable
private fun FormScope.Difference(list: List<Warehouse>) {
    val v = form.read("warehouseId", "unit", "munn", "kg")
    val w = list.firstOrNull { it.id == v.string("warehouseId") } ?: return
    val counted = v.weightKg()
    if (counted <= 0) return
    val diff = counted - w.stockKg
    Card(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Difference", Modifier.weight(1f), style = WyType.BodyRegular)
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    (if (diff >= 0) "+" else "−") + Fmt.munn(kotlin.math.abs(diff)),
                    style = ts(18, 700, if (diff >= 0) Wy.MoneyIn else Wy.MoneyOut),
                )
                Text(
                    "about ${Fmt.rs(Math.round(kotlin.math.abs(diff) / Fmt.KG_PER_MUNN * w.avgCostPerMunn))}",
                    style = WyType.Muted, textAlign = TextAlign.End,
                )
            }
        }
    }
}

// ---------- Add warehouse ----------

/** The same centered photo form for a new warehouse and an existing one. */
@Composable
fun AddWarehouseScreen(warehouseId: String? = null, setup: Boolean = false) {
    if (warehouseId == null) {
        WarehouseForm(null, setup)
        return
    }
    val repo = useRepo()
    val query = useLive(warehouseId) { repo.warehouses() }
    val warehouse = query.data?.firstOrNull { it.id == warehouseId }
    if (warehouse != null) {
        androidx.compose.runtime.key(warehouseId) { WarehouseForm(warehouse) }
    } else {
        Screen(top = { TopBar("Edit warehouse") }) {
            QueryView(query, loading = { SkeletonForm(5) }) {
                EmptyState(WyIcons.Warehouse, "Warehouse not found", "It may have been removed.")
            }
        }
    }
}

@Composable
private fun WarehouseForm(existing: Warehouse?, setup: Boolean = false) {
    val repo = useRepo()
    val router = LocalRouter.current
    val staff = useLive { repo.staff() }.data.orEmpty().filter { it.role != Role.Owner }
    val inChargeChoices = (staff.map { Choice(it.name, it.name, it.role.label, tone = Tones.Off) } +
        listOfNotNull(existing?.inCharge?.takeIf { name -> staff.none { it.name == name } }?.let {
            Choice(it, it, tone = Tones.Off)
        }))
    var preparingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    Form(
        defaultValues = mapOf(
            "name" to existing?.name.orEmpty(), "city" to existing?.city.orEmpty(),
            "rent" to (existing?.rent?.takeIf { it > 0 }?.toString().orEmpty()),
            "inCharge" to existing?.inCharge.orEmpty(), "opening" to "",
            "address" to existing?.address.orEmpty(), "pin" to existing?.pin.orEmpty(),
            "photo" to existing?.photo, "active" to (existing?.active ?: true),
        ),
        schema = schema {
            required("name", "Type a name")
            required("city", "Choose the city")
        },
        onSubmit = {
            if (preparingPhoto) return@Form
            val base = existing ?: Warehouse("", "", "", 0.0)
            repo.saveWarehouse(
                base.copy(
                    name = data.string("name"), city = data.string("city"),
                    address = data.string("address"), pin = data.string("pin"), photo = data.get("photo"),
                    inCharge = data.string("inCharge").ifBlank { null },
                    rent = data.number("rent").toLong(), active = data.bool("active"),
                ),
                if (existing == null) data.number("opening") * Fmt.KG_PER_MUNN else 0.0,
            )
            router.back()
        },
    ) {
        Screen(
            top = {
                Column {
                    TopBar(if (existing == null) "Add warehouse" else "Edit warehouse")
                    if (setup) StepHeader(2, 3, "Your first warehouse")
                }
            },
            bottom = {
                Column {
                    FormErrorNotice(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), summarizeFields = true)
                    SaveBar {
                        Text(if (existing == null) "Add as many as you need" else "You can edit later",
                            Modifier.weight(1f), style = WyType.Muted)
                        PrimaryButton("Save", submit, loading = loading, enabled = !preparingPhoto)
                    }
                }
            },
        ) {
            val photo = register<String?>("photo")
            PhotoCircle(
                photo.value, photo.onChange, Modifier.testTag("warehouse-photo-picker"),
                enabled = !loading, busy = preparingPhoto, error = photoError,
                onSaving = { preparingPhoto = it; if (it) photoError = null },
                onFailed = { photoError = "Could not read the photo. Choose it again." },
                onRemove = { photo.value = null; photoError = null },
            )
            TextInput(register("name"), "Warehouse name", placeholder = "Multan warehouse")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                app.woodyard.feature.common.CityField(register("city"), Modifier.weight(1f))
                MoneyInput(register("rent"), "Monthly rent", Modifier.weight(1f))
            }
            SelectField(
                register<String>("inCharge"), "In charge (optional)", "In charge", inChargeChoices,
                placeholder = "Choose a person",
            )
            // Editing its identity must not recreate the opening stock or overwrite live balances.
            if (existing == null) WeightInput(register("opening"), "Opening stock")
            AddressRow()
            val active = register<Boolean>("active")
            SwitchRow("Active", active.value, active.onChange, height = 52.dp)
        }
    }
}

/** Address and map pin; the photo now lives in the same top-of-form picker as workshops. */
@Composable
private fun FormScope.AddressRow() {
    var open by remember { mutableStateOf(watch<String>("address").isNotBlank() || watch<String>("pin").isNotBlank()) }
    if (open) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextInput(register("address"), "Address", placeholder = "Area, road, landmark")
        MapPinButton(register("pin"), Modifier.fillMaxWidth())
    }
    else Row(
        Modifier.fillMaxWidth().height(52.dp).card().press { open = true }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Address and map pin", Modifier.weight(1f), style = WyType.Body)
        WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted)
    }
}

/** "Pin where I am": saves the phone's location now, so the warehouse opens in Maps later. */
@Composable
private fun MapPinButton(pin: app.woodyard.ui.form.Field<String>, modifier: Modifier) {
    var finding by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val locate = useCurrentLocation { found ->
        finding = false
        failed = found == null
        if (found != null) pin.value = found
    }
    OutlineButton(
        when { finding -> "Finding…"; pin.value.isNotBlank() -> "Pinned"; failed -> "Turn on location"; else -> "Pin where I am" },
        { finding = true; locate() }, modifier, height = 48.dp,
        leading = { WyIcon(if (pin.value.isNotBlank()) WyIcons.Check else WyIcons.Pin, 18.dp, Wy.Primary700) },
    )
}
