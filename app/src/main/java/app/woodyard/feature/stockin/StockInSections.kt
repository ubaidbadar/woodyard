package app.woodyard.feature.stockin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.LocalAccess
import app.woodyard.app.money
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.feature.common.SlipPhotoButton
import app.woodyard.feature.common.asChoices
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.DateField
import app.woodyard.ui.components.MultiSelectField
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.util.UUID

/** Wage of each labourer for the pick-ups they carried. */
internal fun wagesOf(pickups: List<Pickup>, people: List<Person>): Map<String, Long> =
    pickups.groupBy { it.labourerId }.mapValues { (id, list) ->
        people.firstOrNull { it.id == id }?.wageFor(list.sumOf { it.kg }) ?: 0
    }

// ---------- Warehouse, date, who is collecting ----------

@Composable
internal fun FormScope.RunFields(warehouses: List<Warehouse>) {
    val router = LocalRouter.current
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap), verticalAlignment = Alignment.Top) {
        WarehousePick(warehouses, Modifier.weight(1f))
        DateField(register(F.Date), Modifier.width(96.dp), label = "Date")
    }
    val field = register<List<String>>(F.Labourers)
    QueryView(LocalRunPeople.current) { people ->
        val access = LocalAccess.current
        val choices = remember(people, access) {
            access.visible(people.filter { it.type == PersonType.Labourer }).asChoices { it.rateLabel.ifBlank { it.city } }
        }
        MultiSelectField(
            field, "Labourers", "Labourers", choices,
            placeholder = "Choose labourers", addLabel = "New labourer",
            onAdd = { router.push(Route.PersonForm(type = PersonType.Labourer)) },
        )
    }
    // Once a labourer is chosen, their pick-up shows the workshop, so this is not repeated.
    if (field.value.isEmpty()) PresetWorkshop()
}

/** Stock in opened from a workshop's page: says which workshop every pick-up starts with. */
@Composable
private fun FormScope.PresetWorkshop() {
    val id = watch<String>(F.Workshop)
    if (id.isBlank()) return
    val w = LocalRunPeople.current.data?.firstOrNull { it.id == id } ?: return
    Row(
        Modifier.fillMaxWidth().background(Wy.Primary50, rounded(16)).border(1.5.dp, Wy.Primary, rounded(16)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(Fmt.initials(w.name), Tones.Workshop, 38.dp)
        Column(Modifier.weight(1f)) {
            Text("Picked up from", style = ts(13, 500, Wy.Muted))
            Text("${w.name} · ${w.city}", style = WyType.Section)
        }
        Text("Set", style = WyType.Action)
    }
}

/** Warehouse picker; picks the first warehouse by itself when the form starts empty. */
@Composable
private fun FormScope.WarehousePick(list: List<Warehouse>, modifier: Modifier) {
    val field = register<String>(F.Warehouse)
    LaunchedEffect(list) { if (field.value.isBlank() && list.isNotEmpty()) field.value = list.first().id }
    SelectField(field, "To warehouse", "To warehouse", list.asChoices(), modifier)
}

// ---------- What each labourer picked up ----------

/** One card for each chosen labourer with their pick-ups already open (rehan). */
@Composable
internal fun FormScope.LabourerPickups() {
    val people = LocalRunPeople.current.data.orEmpty()
    val labourerIds = watch<List<String>>(F.Labourers)
    val pickups = register<List<Pickup>>(F.Pickups)
    val tried = watch<Boolean>(F.Tried)
    val preset = watch<String>(F.Workshop)
    val grouped = remember(pickups.value) { pickups.value.groupBy { it.labourerId } }
    val takenBefore = remember(grouped, labourerIds) { billsBefore(labourerIds.flatMap { grouped[it].orEmpty() }) }
    fun blank(labourerId: String) = Pickup(
        UUID.randomUUID().toString(), labourerId, preset, 0.0,
        people.firstOrNull { it.id == preset }?.ratePerMunn ?: 0,
    )
    // One open pick-up for each chosen labourer; drop those of labourers no longer chosen.
    LaunchedEffect(labourerIds) {
        val kept = pickups.value.filter { it.labourerId in labourerIds }
        pickups.value = kept + labourerIds.filter { id -> kept.none { it.labourerId == id } }.map(::blank)
    }
    labourerIds.forEach { id ->
        val labourer = people.firstOrNull { it.id == id } ?: return@forEach
        key(id) {
            LabourerCard(
                labourer, grouped[id].orEmpty(), takenBefore, tried, preset,
                onChange = { p -> if (p !in pickups.value) pickups.value = pickups.value.map { if (it.id == p.id) p else it } },
                onRemove = { p -> pickups.value = pickups.value.filterNot { it.id == p.id } },
                onAdd = { pickups.value = pickups.value + blank(id) },
            )
        }
    }
}

/** For each pick-up, the bills of the earlier ones from the same workshop. */
internal fun billsBefore(pickups: List<Pickup>): Map<String, Long> {
    val used = mutableMapOf<String, Long>()
    return pickups.associate { p ->
        val before = used[p.workshopId] ?: 0L
        used[p.workshopId] = before + p.bill
        p.id to before
    }
}

@Composable
private fun LabourerCard(
    labourer: Person,
    list: List<Pickup>,
    takenBefore: Map<String, Long>,
    tried: Boolean,
    preset: String,
    onChange: (Pickup) -> Unit,
    onRemove: (Pickup) -> Unit,
    onAdd: () -> Unit,
) {
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), spacing = 10.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap), verticalAlignment = Alignment.CenterVertically) {
            Avatar(Fmt.initials(labourer.name).take(1), Tones.Labour, 38.dp)
            Column(Modifier.weight(1f)) {
                Text(labourer.name, style = WyType.Section)
                val wage = labourer.wageFor(list.sumOf { it.kg })
                val line = listOfNotNull(
                    labourer.rateLabel.ifBlank { null },
                    if (wage > 0) "wage ${money(Permission.SeeRates, Fmt.rs(wage))}" else null,
                ).joinToString(" · ")
                if (line.isNotEmpty()) Text(line, style = WyType.Muted)
            }
        }
        list.forEachIndexed { i, p ->
            key(p.id) {
                if (list.size > 1) Text("Pick-up ${i + 1}", style = ts(13, 700, Wy.Muted))
                InlinePickup(
                    p, tried, onChange,
                    onRemove = if (list.size > 1) ({ onRemove(p) }) else null,
                    presetWorkshop = preset,
                    takenBefore = takenBefore[p.id] ?: 0,
                    onAnother = if (i == list.lastIndex) onAdd else null,
                )
            }
        }
    }
}

// ---------- Slips, note, costs and total ----------

@Composable
internal fun FormScope.RunTotals() {
    val people = LocalRunPeople.current.data.orEmpty()
    val pickups = watch<List<Pickup>>(F.Pickups)
    val costs = register<List<Cost>>(F.Costs)
    val wages = wagesOf(pickups, people)
    val bills = pickups.sumOf { it.bill }

    SlipPhotoButton(register(F.Photos), label = "Slip photos")
    TextInput(register(F.Note), "Note (optional)", placeholder = "Anything to remember")
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), spacing = 6.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Total weight", Modifier.weight(1f), style = WyType.BodyRegular)
            Text(Fmt.munn(pickups.sumOf { it.kg }), style = WyType.BodyStrong)
        }
        CostLine("Sawdust bills", bills)
        CostLine("Labour wages (${wages.size}), unpaid", wages.values.sum())
        costs.value.forEach { CostLine(it.label, it.amount) }
        Overlay(trigger = {
            DashedButton(
                "+ Add cost", it.show, height = 40.dp, radius = 12.dp,
                color = Wy.Label, border = Wy.Border, fontSize = 13, weight = 600,
            )
        }) { tools -> AddCostSheet(onAdd = { c -> costs.value = costs.value + c }, onClose = tools.hide) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Wy.LineSoft))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Total cost of this run", Modifier.weight(1f), style = WyType.BodyRegular)
            Text(money(Permission.SeeRates, Fmt.rs(bills + wages.values.sum() + costs.value.sumOf { it.amount })), style = ts(18, 700))
        }
    }
}

@Composable
private fun CostLine(label: String, amount: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = WyType.BodyRegular)
        Text(money(Permission.SeeRates, Fmt.rs(amount)), style = WyType.BodyStrong)
    }
}
