package app.woodyard.feature.stockin

import androidx.compose.runtime.key
import java.util.UUID
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.useLive
import app.woodyard.feature.common.asChoices
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.CheckBox
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.DateField
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.feature.common.SlipPhotoButton
import app.woodyard.util.Fmt

/** Wage of each labourer for the pick-ups they carried. */
internal fun wagesOf(pickups: List<Pickup>, people: List<Person>): Map<String, Long> =
    pickups.groupBy { it.labourerId }.mapValues { (id, list) ->
        people.firstOrNull { it.id == id }?.wageFor(list.sumOf { it.kg }) ?: 0
    }

// ---------- Step 1: warehouse, date, labourers ----------

@Composable
internal fun FormScope.WhoStep() {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        WarehousePick(Modifier.weight(1f))
        DateField(register(F.Date), Modifier.width(96.dp), label = "Date")
    }
    LabourerList()
    Text(
        "Each labourer can pick up from one or more workshops, in any city. You add the pick-ups next.",
        style = ts(13, 400, Wy.Muted, lineHeight = 1.5.em),
    )
}

/** Warehouse picker; picks the first warehouse by itself when the form starts empty. */
@Composable
private fun FormScope.WarehousePick(modifier: Modifier) {
    val repo = useRepo()
    val list = useLive { repo.warehouses() }.data.orEmpty()
    val field = register<String>(F.Warehouse)
    LaunchedEffect(list) { if (field.value.isBlank() && list.isNotEmpty()) field.value = list.first().id }
    SelectField(field, "To warehouse", "To warehouse", list.asChoices(), modifier)
}

/** Labourers with a tick box each. Only this block re-draws when a tick changes. */
@Composable
private fun FormScope.LabourerList() {
    val repo = useRepo()
    val router = LocalRouter.current
    val field = register<List<String>>(F.Labourers)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Labourers (choose one or more)", Modifier.weight(1f), style = WyType.Label)
            if (field.value.isNotEmpty()) Text("${field.value.size} chosen", style = ts(13, 700, Wy.Primary700))
        }
        QueryView(useLive { repo.people() }) { people ->
            val labourers = people.filter { it.type == PersonType.Labourer }
            Card {
                labourers.forEachIndexed { i, p ->
                    val on = p.id in field.value
                    LabourerRow(p, p.rateLabel, i == labourers.lastIndex, tick = on) {
                        field.value = if (on) field.value - p.id else field.value + p.id
                    }
                }
            }
        }
        field.error?.let { FieldError(it) }
        DashedButton("+ New labourer", { router.push(Route.PersonForm()) })
    }
}

// ---------- Step 2: pick-ups per labourer ----------

/**
 * Every chosen labourer already has a pick-up open: workshop, weight and rate are typed right here,
 * nothing to tap first (rehan). A workshop chosen before (Stock in from its ledger) is filled in.
 */
@Composable
internal fun FormScope.PickupsStep() {
    val repo = useRepo()
    val people = useLive { repo.people() }.data.orEmpty()
    val labourerIds = watch<List<String>>(F.Labourers)
    val pickups = register<List<Pickup>>(F.Pickups)
    val tried = watch<Boolean>(F.Tried)
    val wages = wagesOf(pickups.value, people)
    val preset = watch<String>(F.Workshop)
    fun blank(labourerId: String) = Pickup(
        UUID.randomUUID().toString(), labourerId, preset, 0.0,
        people.firstOrNull { it.id == preset }?.ratePerMunn ?: 0,
    )
    // One open pick-up for each chosen labourer; drop those of labourers no longer chosen.
    LaunchedEffect(labourerIds) {
        val kept = pickups.value.filter { it.labourerId in labourerIds }
        pickups.value = kept + labourerIds.filter { id -> kept.none { it.labourerId == id } }.map(::blank)
    }

    Card(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${Fmt.count(pickups.value.map { it.workshopId }.filter { it.isNotBlank() }.distinct().size, "workshop")} · ${Fmt.count(labourerIds.size, "labourer")}",
                Modifier.weight(1f),
                style = ts(14),
            )
            Text(Fmt.munn(pickups.value.sumOf { it.kg }), style = ts(14, 700))
        }
    }
    pickups.error?.let { FieldError(it) }
    labourerIds.forEach { id ->
        val labourer = people.firstOrNull { it.id == id } ?: return@forEach
        val mine = pickups.value.filter { it.labourerId == id }
        LabourerCard(
            labourer, mine, wages[id] ?: 0, tried,
            // Only a real change is written, so the message on top stays until something is typed.
            onChange = { p -> if (p !in pickups.value) pickups.value = pickups.value.map { if (it.id == p.id) p else it } },
            onRemove = { p -> pickups.value = pickups.value.filterNot { it.id == p.id } },
            onAdd = { pickups.value = pickups.value + blank(id) },
        )
    }
}

/** One labourer (the same row as on step 1), then their pick-ups, each typed in place. */
@Composable
private fun LabourerCard(
    labourer: Person,
    list: List<Pickup>,
    wage: Long,
    tried: Boolean,
    onChange: (Pickup) -> Unit,
    onRemove: (Pickup) -> Unit,
    onAdd: () -> Unit,
) {
    Card {
        LabourerRow(labourer, "${Fmt.munn(list.sumOf { it.kg })} · wage ${Fmt.rs(wage)}", last = false)
        list.forEachIndexed { i, p ->
            key(p.id) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list.size > 1) Text("Pick-up ${i + 1}", style = ts(13, 700, Wy.Muted))
                    InlinePickup(p, tried, onChange, onRemove = if (list.size > 1) ({ onRemove(p) }) else null)
                }
                Box(Modifier.fillMaxWidth().size(1.dp).background(Wy.LineSoft))
            }
        }
        Text(
            "+ Another workshop",
            Modifier.fillMaxWidth().press(onClick = onAdd).padding(horizontal = 14.dp, vertical = 14.dp),
            style = ts(14, 700, Wy.Primary700),
        )
    }
}

/** Labourer line used on step 1 (with a tick) and step 2 (without), so both lists look the same. */
@Composable
private fun LabourerRow(p: Person, subtitle: String, last: Boolean, tick: Boolean? = null, onClick: (() -> Unit)? = null) {
    ListRow(
        p.name,
        subtitle = subtitle,
        last = last,
        padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        onClick = onClick,
        leading = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (tick != null) CheckBox(tick)
                Avatar(Fmt.initials(p.name).take(1), Tones.Labour, 38.dp)
            }
        },
    )
}

// ---------- Step 3: bills, costs, photos, note, total ----------

@Composable
internal fun FormScope.CheckStep() {
    val repo = useRepo()
    val people = useLive { repo.people() }.data.orEmpty()
    val pickups = watch<List<Pickup>>(F.Pickups)
    val costs = register<List<Cost>>(F.Costs)
    val wages = wagesOf(pickups, people)

    BillsCard(pickups, people)
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), spacing = 6.dp) {
        CostLine("Labour wages (${wages.size}), unpaid", wages.values.sum())
        costs.value.forEach { CostLine(it.label, it.amount) }
        Overlay(trigger = {
            DashedButton(
                "+ Add cost", it.show, height = 40.dp, radius = 12.dp,
                color = Wy.Label, border = Wy.Border, fontSize = 13, weight = 600,
            )
        }) { tools -> AddCostSheet(onAdd = { c -> costs.value = costs.value + c }, onClose = tools.hide) }
    }
    SlipPhotoButton(register(F.Photos), label = "Slip photos")
    TextInput(register(F.Note), "Note (optional)", placeholder = "Anything to remember")
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Total cost of this run", Modifier.weight(1f), style = ts(14))
            Text(Fmt.rs(pickups.sumOf { it.bill } + wages.values.sum() + costs.value.sumOf { it.amount }), style = ts(18, 700))
        }
    }
}

/** Sawdust bill per workshop, and how much advance is left after it. */
@Composable
private fun BillsCard(pickups: List<Pickup>, people: List<Person>) {
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Sawdust bills", Modifier.weight(1f), style = ts(14, 700))
            Text("taken from advance", style = WyType.Muted)
        }
        pickups.groupBy { it.workshopId }.forEach { (id, list) ->
            val w = people.firstOrNull { it.id == id } ?: return@forEach
            val bill = list.sumOf { it.bill }
            val left = w.advanceLeft.coerceAtLeast(0) - bill
            Box(Modifier.fillMaxWidth().size(1.dp).background(Wy.LineSoft))
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(Fmt.initials(w.name), Tones.Workshop, 32.dp, 12)
                Column(Modifier.weight(1f)) {
                    Text(w.name, style = ts(14, 700))
                    if (left >= 0) Text("${w.city} · Advance left ${Fmt.rs(left)}", style = WyType.Muted)
                    else Text(
                        "${w.city} · You owe ${Fmt.rs(-left)}" + if (w.advanceLeft <= 0) " (no advance)" else "",
                        style = ts(13, 400, Wy.MoneyOut),
                    )
                }
                Text(Fmt.rs(bill), style = ts(14, 700))
            }
        }
    }
}

@Composable
private fun CostLine(label: String, amount: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = ts(14))
        Text(Fmt.rs(amount), style = ts(14, 700))
    }
}
