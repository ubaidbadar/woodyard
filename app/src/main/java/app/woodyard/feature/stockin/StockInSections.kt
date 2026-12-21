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
import app.woodyard.data.model.kgShare
import app.woodyard.feature.common.SlipPhotoButton
import app.woodyard.feature.common.asChoices
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.DateField
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.MultiSelectField
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.util.UUID

/** Wage of each labourer: their rate on an equal share of what was collected together. */
internal fun wagesOf(pickups: List<Pickup>, labourerIds: List<String>, people: List<Person>): Map<String, Long> =
    labourerIds.associateWith { id ->
        people.firstOrNull { it.id == id }?.wageFor(pickups.kgShare(labourerIds.size)) ?: 0
    }

/** Workshops this person may pick up from. */
@Composable
internal fun runWorkshops(): List<Person> {
    val access = LocalAccess.current
    val people = LocalRunPeople.current.data
    return remember(people, access) { access.visible(people.orEmpty().filter { it.type == PersonType.Workshop }) }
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

// ---------- What was picked up ----------

/** Who is collecting, then a card for each workshop they collected from. Only one card is open. */
@Composable
internal fun FormScope.Pickups() {
    val people = LocalRunPeople.current.data.orEmpty()
    val labourerIds = watch<List<String>>(F.Labourers)
    val pickups = register<List<Pickup>>(F.Pickups)
    val tried = watch<Boolean>(F.Tried)
    val preset = watch<String>(F.Workshop)
    val needRate = watch<Boolean>(F.NeedRate)
    val workshops = runWorkshops()
    fun blank(workshopId: String) = Pickup(
        UUID.randomUUID().toString(), workshopId, 0.0,
        people.firstOrNull { it.id == workshopId }?.ratePerMunn ?: 0,
    )
    // The first pick-up opens as soon as someone is chosen; with nobody chosen there is none.
    LaunchedEffect(labourerIds.isEmpty()) {
        if (labourerIds.isEmpty()) pickups.value = emptyList()
        else if (pickups.value.isEmpty()) pickups.value = listOf(blank(preset))
    }
    val collectors = labourerIds.mapNotNull { id -> people.firstOrNull { it.id == id } }
    if (collectors.isEmpty()) return
    val list = pickups.value
    val wages = wagesOf(list, labourerIds, people)
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), spacing = 10.dp) {
        collectors.forEach { Collector(it, wages[it.id] ?: 0) }
        if (collectors.size > 1) Text("Weight is shared equally between them.", style = WyType.Muted)
    }
    val chosen = watch<String>(F.Open)
    val open = list.firstOrNull { it.id == chosen }?.id ?: list.lastOrNull()?.id
    list.forEachIndexed { i, p ->
        key(p.id) {
            val several = list.size > 1
            val isOpen = !several || p.id == open
            Card {
                if (several) PickupHeader(
                    number = i + 1,
                    pickup = p,
                    workshop = people.firstOrNull { it.id == p.workshopId }?.name,
                    open = isOpen,
                    missing = tried && !p.isComplete(needRate),
                    onOpen = { setValue(F.Open, p.id) },
                    onRemove = { pickups.value = pickups.value.filterNot { it.id == p.id } },
                )
                InlinePickup(
                    p, isOpen, tried,
                    onChange = { new -> if (new !in pickups.value) pickups.value = pickups.value.map { if (it.id == new.id) new else it } },
                    presetWorkshop = preset,
                    takenWorkshops = list.filter { it.id != p.id }.map { it.workshopId }.toSet(),
                )
            }
        }
    }
    // Each workshop only once, and the next one only after the last is chosen.
    if (list.isNotEmpty() && list.size < workshops.size && list.all { it.workshopId.isNotBlank() }) {
        DashedButton(
            "+ Another workshop",
            {
                val next = blank("")
                pickups.value = pickups.value + next
                setValue(F.Open, next.id)
            },
            Modifier.fillMaxWidth(), height = 48.dp, radius = 24.dp, border = Wy.Primary, background = Wy.Card,
        )
    }
}

/** Top of a pick-up card when there are several: what it holds, open it, remove it. */
@Composable
private fun PickupHeader(
    number: Int,
    pickup: Pickup,
    workshop: String?,
    open: Boolean,
    missing: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().press(onClick = onOpen).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(number.toString(), Tones.Workshop, 32.dp)
        Column(Modifier.weight(1f)) {
            Text(workshop ?: "Pick-up $number", style = WyType.Section)
            when {
                missing -> Text("Not complete yet", style = ts(13, 600, Wy.MoneyOut))
                open -> Unit
                pickup.kg <= 0 -> Text("Not complete yet", style = WyType.Muted)
                else -> Text(
                    listOfNotNull(
                        Fmt.munn(pickup.kg),
                        if (pickup.bill > 0) money(Permission.SeeRates, Fmt.rs(pickup.bill)) else null,
                    ).joinToString(" · "),
                    style = WyType.Muted,
                )
            }
        }
        if (!open) WyIcon(WyIcons.ChevronDown, 20.dp, Wy.Muted)
        IconButton(WyIcons.Trash, "Remove this pick-up", onRemove, color = Wy.MoneyOut, iconSize = 20.dp)
    }
}

@Composable
private fun Collector(labourer: Person, wage: Long) {
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap), verticalAlignment = Alignment.CenterVertically) {
        Avatar(Fmt.initials(labourer.name).take(1), Tones.Labour, 38.dp)
        Column(Modifier.weight(1f)) {
            Text(labourer.name, style = WyType.Section)
            val line = listOfNotNull(
                labourer.rateLabel.ifBlank { null },
                if (wage > 0) "wage ${money(Permission.SeeRates, Fmt.rs(wage))}" else null,
            ).joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = WyType.Muted)
        }
    }
}

// ---------- Slips, note, costs and total ----------

@Composable
internal fun FormScope.RunTotals() {
    val people = LocalRunPeople.current.data.orEmpty()
    val pickups = watch<List<Pickup>>(F.Pickups)
    val costs = register<List<Cost>>(F.Costs)
    val wages = wagesOf(pickups, watch<List<String>>(F.Labourers), people)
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
