package app.woodyard.feature.stockin

import app.woodyard.ui.theme.WySize
import app.woodyard.app.LocalAccess
import app.woodyard.data.model.Permission
import app.woodyard.app.money
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import java.util.UUID
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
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
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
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
    PresetWorkshop()
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap), verticalAlignment = Alignment.Top) {
        WarehousePick(Modifier.weight(1f))
        DateField(register(F.Date), Modifier.width(96.dp), label = "Date")
    }
    LabourerList()
    Text(
        "Each labourer can pick up from one or more workshops, in any city. You add the pick-ups next.",
        style = ts(13, 400, Wy.Muted, lineHeight = 1.5.em),
    )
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
private fun FormScope.WarehousePick(modifier: Modifier) {
    val list = LocalRunWarehouses.current
    val field = register<String>(F.Warehouse)
    LaunchedEffect(list) { if (field.value.isBlank() && list.isNotEmpty()) field.value = list.first().id }
    SelectField(field, "To warehouse", "To warehouse", list.asChoices(), modifier)
}

/** Labourers with a tick box each. Only this block re-draws when a tick changes. */
@Composable
private fun FormScope.LabourerList() {
    val router = LocalRouter.current
    val field = register<List<String>>(F.Labourers)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Labourers (choose one or more)", Modifier.weight(1f), style = WyType.Label)
            if (field.value.isNotEmpty()) Text("${field.value.size} chosen", style = WyType.Action)
        }
        QueryView(LocalRunPeople.current) { people ->
            val labourers = LocalAccess.current.visible(people.filter { it.type == PersonType.Labourer })
            Card {
                labourers.forEachIndexed { i, p ->
                    val on = p.id in field.value
                    LabourerRow(p, p.rateLabel, i == labourers.lastIndex, tick = on, onClick = {
                        field.value = if (on) field.value - p.id else field.value + p.id
                    })
                }
            }
        }
        field.error?.let { FieldError(it) }
        DashedButton("+ New labourer", { router.push(Route.PersonForm()) })
    }
}

// ---------- Step 2: pick-ups per labourer ----------

/**
 * One labourer at a time (design "Stock in step 2"): the current one is open with their pick-up
 * already showing, nothing to tap first (rehan). Done ones fold up with a tick and "Edit"; the
 * rest wait. "Save and add <next>" moves on. A workshop chosen on its own screen is filled in, locked.
 */
@Composable
internal fun FormScope.PickupsStep() {
    val people = LocalRunPeople.current.data.orEmpty()
    val labourerIds = watch<List<String>>(F.Labourers)
    val pickups = register<List<Pickup>>(F.Pickups)
    val current = register<Int>(F.Current)
    val tried = watch<Boolean>(F.Tried)
    val grouped = remember(pickups.value) { pickups.value.groupBy { it.labourerId } }
    val labourers = remember(people) { people.asReversed().associateBy { it.id } }
    val needRate = watch<Boolean>(F.NeedRate)
    val completed = remember(grouped, needRate) {
        grouped.filterValues { rows -> rows.all { it.isComplete(needRate) } }.keys
    }
    val preset = watch<String>(F.Workshop)
    fun blank(labourerId: String) = Pickup(
        UUID.randomUUID().toString(), labourerId, preset, 0.0,
        people.firstOrNull { it.id == preset }?.ratePerMunn ?: 0,
    )
    // One open pick-up for each chosen labourer; drop those of labourers no longer chosen.
    LaunchedEffect(labourerIds) {
        val kept = pickups.value.filter { it.labourerId in labourerIds }
        pickups.value = kept + labourerIds.filter { id -> kept.none { it.labourerId == id } }.map(::blank)
        if (current.value > labourerIds.lastIndex) current.value = 0
    }
    val done = labourerIds.count { it in completed }

    Card(padding = PaddingValues(horizontal = WySize.Gutter, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$done of ${Fmt.count(labourerIds.size, "labourer")} done", Modifier.weight(1f), style = WyType.BodyRegular)
            Text("${Fmt.munn(pickups.value.sumOf { it.kg })} so far", style = WyType.BodyStrong)
        }
    }
    pickups.error?.let { FieldError(it) }
    labourerIds.forEachIndexed { index, id ->
        val labourer = labourers[id] ?: return@forEachIndexed
        val mine = grouped[id].orEmpty()
        when {
            index == current.value -> OpenLabourer(
                labourer, mine, tried, preset,
                onChange = { p -> if (p !in pickups.value) pickups.value = pickups.value.map { if (it.id == p.id) p else it } },
                onRemove = { p -> pickups.value = pickups.value.filterNot { it.id == p.id } },
                onAdd = { pickups.value = pickups.value + blank(id) },
            )
            id in completed -> DoneLabourer(labourer, mine, labourer.wageFor(mine.sumOf { it.kg })) { current.value = index }
            else -> WaitingLabourer(labourer) { current.value = index }
        }
    }
}

/** A labourer is done when every pick-up of theirs has a workshop, weight and rate. */
private fun FormScope.labourerDone(id: String, pickups: List<Pickup>): Boolean {
    val needRate = watch<Boolean>(F.NeedRate)
    var found = false
    for (pickup in pickups) if (pickup.labourerId == id) {
        if (!pickup.isComplete(needRate)) return false
        found = true
    }
    return found
}

/**
 * What the green button on step 2 does: checks the open labourer, then opens the next one that is
 * not done, or (all done) returns true so the screen goes to step 3.
 */
internal fun FormScope.nextLabourer(): Boolean {
    val ids = watch<List<String>>(F.Labourers)
    val list = watch<List<Pickup>>(F.Pickups)
    val now = watch<Int>(F.Current)
    errors.remove(F.Pickups)
    if (ids.isNotEmpty() && !labourerDone(ids[now.coerceIn(ids.indices)], list)) {
        form.setValue(F.Tried, true)
        form.setError(F.Pickups, "Fill in the workshop, weight and rate in red below")
        return false
    }
    form.setValue(F.Tried, false)
    val next = ids.indices.firstOrNull { it != now && !labourerDone(ids[it], list) } ?: return true
    form.setValue(F.Current, next)
    return false
}

/** Name of the next labourer still to fill in, for "Save and add Nadeem"; null when this is the last. */
@Composable
internal fun FormScope.nextLabourerName(): String? {
    val people = LocalRunPeople.current.data.orEmpty()
    val ids = watch<List<String>>(F.Labourers)
    val list = watch<List<Pickup>>(F.Pickups)
    val now = watch<Int>(F.Current)
    val next = ids.indices.firstOrNull { it != now && !labourerDone(ids[it], list) } ?: return null
    return people.firstOrNull { it.id == ids[next] }?.name
}

/** The labourer being filled in: green border, "Now adding", their pick-ups open. */
@Composable
private fun OpenLabourer(
    labourer: Person,
    list: List<Pickup>,
    tried: Boolean,
    preset: String,
    onChange: (Pickup) -> Unit,
    onRemove: (Pickup) -> Unit,
    onAdd: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(Wy.Card, rounded(20)).border(2.dp, Wy.Primary, rounded(20)),
    ) {
        LabourerRow(
            labourer, listOf(labourer.rateLabel, "pick-up ${list.size}").filter { it.isNotBlank() }.joinToString(" · "), last = true,
            trailing = { Text("Now adding", style = WyType.Action) },
        )
        list.forEachIndexed { i, p ->
            key(p.id) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list.size > 1) Text("Pick-up ${i + 1}", style = ts(13, 700, Wy.Muted))
                    InlinePickup(
                        p, tried, onChange,
                        onRemove = if (list.size > 1) ({ onRemove(p) }) else null,
                        presetWorkshop = preset,
                        onAnother = if (i == list.lastIndex) onAdd else null,
                    )
                }
            }
        }
    }
}

/** Folded: name, pick-ups and wage, total bill, "Edit" and a green tick. */
@Composable
private fun DoneLabourer(labourer: Person, list: List<Pickup>, wage: Long, onEdit: () -> Unit) {
    Card {
        LabourerRow(
            labourer, "${Fmt.count(list.size, "pick-up")} · wage ${money(Permission.SeeRates, Fmt.rs(wage))}", last = true, onClick = onEdit,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap), verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(Permission.SeeRates, Fmt.rs(list.sumOf { it.bill })), style = WyType.BodyStrong)
                        Text("Edit", style = WyType.Action)
                    }
                    Box(Modifier.size(26.dp).clip(CircleShape).background(Wy.Primary), contentAlignment = Alignment.Center) {
                        WyIcon(WyIcons.Check, 16.dp, androidx.compose.ui.graphics.Color.White, 2.6f)
                    }
                }
            },
        )
    }
}

/** Folded, not started yet: tap to fill this one in now. */
@Composable
private fun WaitingLabourer(labourer: Person, onOpen: () -> Unit) {
    Card {
        LabourerRow(labourer, labourer.rateLabel, last = true, onClick = onOpen, trailing = { Text("Waiting", style = ts(13, 500, Wy.Muted)) })
    }
}

/** Labourer line used on step 1 (with a tick) and step 2 (without), so both lists look the same. */
@Composable
private fun LabourerRow(
    p: Person,
    subtitle: String,
    last: Boolean,
    tick: Boolean? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    ListRow(
        p.name,
        subtitle = subtitle,
        last = last,
        padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        onClick = onClick,
        trailing = trailing,
        leading = {
            Row(horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap), verticalAlignment = Alignment.CenterVertically) {
                if (tick != null) CheckBox(tick)
                Avatar(Fmt.initials(p.name).take(1), Tones.Labour, 38.dp)
            }
        },
    )
}

// ---------- Step 3: bills, costs, photos, note, total ----------

@Composable
internal fun FormScope.CheckStep() {
    val people = LocalRunPeople.current.data.orEmpty()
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
            Text("Total cost of this run", Modifier.weight(1f), style = WyType.BodyRegular)
            Text(money(Permission.SeeRates, Fmt.rs(pickups.sumOf { it.bill } + wages.values.sum() + costs.value.sumOf { it.amount })), style = ts(18, 700))
        }
    }
}

/** Sawdust bill per workshop, and how much advance is left after it. */
@Composable
private fun BillsCard(pickups: List<Pickup>, people: List<Person>) {
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Sawdust bills", Modifier.weight(1f), style = WyType.BodyStrong)
            Text("taken from advance", style = WyType.Muted)
        }
        pickups.groupBy { it.workshopId }.forEach { (id, list) ->
            val w = people.firstOrNull { it.id == id } ?: return@forEach
            val bill = list.sumOf { it.bill }
            val left = w.advanceLeft.coerceAtLeast(0) - bill
            Box(Modifier.fillMaxWidth().size(1.dp).background(Wy.LineSoft))
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap), verticalAlignment = Alignment.CenterVertically) {
                Avatar(Fmt.initials(w.name), Tones.Workshop, 32.dp, 12)
                Column(Modifier.weight(1f)) {
                    Text(w.name, style = WyType.BodyStrong)
                    if (left >= 0) Text("${w.city} · Advance left ${money(Permission.SeeAdvance, Fmt.rs(left))}", style = WyType.Muted)
                    else Text(
                        "${w.city} · You owe ${money(Permission.SeeAdvance, Fmt.rs(-left))}" + if (w.advanceLeft <= 0) " (no advance)" else "",
                        style = ts(13, 400, Wy.MoneyOut),
                    )
                }
                Text(money(Permission.SeeRates, Fmt.rs(bill)), style = WyType.BodyStrong)
            }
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
