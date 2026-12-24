package app.woodyard.feature.stockin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.data.lastLabourers
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.startWorkshops
import app.woodyard.feature.common.AddPhoto
import app.woodyard.feature.common.PhotoStrip
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.ChoiceSheet
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.MultiChoiceSheet
import app.woodyard.ui.components.RoundIconButton
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.WeightBox
import app.woodyard.ui.components.press
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.live
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import kotlinx.coroutines.delay

/** Labourers as chips on the page; the rest are behind "More". */
private const val CHIPS = 3

/** Who collected, and a weight for each workshop. Starts like the last stock in. */
@Composable
internal fun FormScope.StockInRows(people: RunPeople, workshopId: String?) {
    LaunchedEffect(Unit) {
        if (watch<List<String>>(F.Rows).isEmpty()) people.runs.startWorkshops(people.workshops, workshopId).forEach { form.addRow(it) }
        if (watch<List<String>>(F.Labourers).isEmpty()) setValue(F.Labourers, people.runs.lastLabourers(people.labourers))
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LabourerChips(people)
        Workshops(people)
    }
}

// ---------- Who collected ----------

@Composable
private fun FormScope.LabourerChips(people: RunPeople) {
    val field = register<List<String>>(F.Labourers)
    val chosen = field.value
    val last = remember(people) { people.runs.lastLabourers(people.labourers).toSet() }
    val shown = people.labourers.filterIndexed { i, p -> i < CHIPS || p.id in chosen }
    val canAdd = can(Permission.EditPeople)
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldLabel("Labourers who collected", Modifier.weight(1f))
            if (last.isNotEmpty() && chosen.toSet() == last) Text("Same as last time", style = WyType.Muted)
        }
        ScrollRow {
            shown.forEach { p ->
                Chip(p.name, p.id in chosen, { field.value = if (p.id in chosen) chosen - p.id else chosen + p.id })
            }
            val more = people.labourers.size > shown.size
            if (more || canAdd) Overlay(trigger = {
                if (more) Chip("More", false, it.show) else RoundIconButton(WyIcons.Plus, "Add labourer", it.show, size = 40.dp)
            }) { tools ->
                MultiChoiceSheet(
                    field, "Labourers", people.labourers.asChoices { it.rateLabel.ifBlank { it.city } }, tools.hide,
                    addLabel = "New labourer".takeIf { canAdd },
                    addForm = { choose -> QuickPersonForm(PersonType.Labourer) { choose(it.id) } },
                )
            }
        }
    }
}

// ---------- What was picked up ----------

@Composable
private fun FormScope.Workshops(people: RunPeople) {
    val rows = watch<List<String>>(F.Rows)
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldLabel("Picked up from", Modifier.weight(1f))
            AddRowButton(people, rows)
        }
        SegmentedTabs(WeightUnit.entries.map { it to it.label }, watch(F.Unit), { changeUnit(it) })
        if (rows.isEmpty() && people.workshops.isEmpty()) Text("Tap + to add a workshop, or sawdust bought with cash.", style = WyType.Muted)
        else Card {
            rows.forEachIndexed { i, row ->
                key(row) { PurchaseRow(row, people.all.firstOrNull { it.id == row }, last = i == rows.lastIndex) }
            }
        }
    }
}

/** "+": the other workshops, a cash purchase, or a new workshop. The new row takes the cursor. */
@Composable
private fun FormScope.AddRowButton(people: RunPeople, rows: List<String>) {
    // A cash purchase has no usual rate, so only someone who may see rates can record one.
    val cash = Choice(NEW_CASH, "Bought with cash", "Not from a workshop", icon = WyIcons.Cash, tone = Tones.Green).takeIf { can(Permission.SeeRates) }
    Overlay(trigger = { RoundIconButton(WyIcons.Plus, "Add workshop or cash purchase", it.show) }) { tools ->
        ChoiceSheet(
            "Choose workshop", people.workshops.filterNot { it.id in rows }.asChoices() + listOfNotNull(cash), selected = null,
            onPick = { setValue(F.Added, form.addRow(it)) }, onClose = tools.hide,
            searchHint = "Search workshop or city",
            addLabel = "New workshop".takeIf { can(Permission.EditPeople) },
            addForm = { choose -> QuickPersonForm(PersonType.Workshop) { choose(it.id) } },
        )
    }
}

/** One workshop: its name, its rate as a small text button, the weight box, and what the weight comes to. */
@Composable
private fun FormScope.PurchaseRow(row: String, workshop: Person?, last: Boolean) {
    val cash = isCashRow(row)
    // A workshop added a moment ago is still on its way into the list.
    val name = if (cash) tr("Bought with cash") else workshop?.name.orEmpty()
    val purchase = live { purchase(row, workshop) }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (cash) IconCircle(WyIcons.Cash, Tones.Green, 40.dp, 20.dp) else Avatar(Fmt.initials(name), Tones.Workshop, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(name, style = ts(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (can(Permission.SeeRates)) RateButton(purchase) { setValue(F.Asking, row) }
                WeightLine(purchase, watch(F.Unit), can(Permission.SeeRates))
            }
            WeightBoxes(row, name)
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Wy.LineSoft))
    }
}

/** "Rs 400 per munn": rarely changed, so it is plain green text that opens the rate sheet. */
@Composable
private fun RateButton(purchase: Pickup, onClick: () -> Unit) {
    val rate = purchase.ratePerMunn
    Text(
        if (rate > 0) "${Fmt.rs(rate)} ${tr("per munn")}" else tr("Add rate"),
        Modifier.press(onClick = onClick).padding(vertical = 4.dp),
        style = ts(13, 600, if (rate <= 0 && purchase.kg > 0) Wy.MoneyOut else Wy.Primary700),
    )
}

/** What was typed, in the other unit, and the bill: "100 munn · Rs 40,000". */
@Composable
private fun WeightLine(purchase: Pickup, unit: WeightUnit, seeBill: Boolean) {
    if (purchase.kg <= 0) return
    Text(
        listOfNotNull(
            if (unit == WeightUnit.Kg) Fmt.munnAndKg(purchase.kg) else Fmt.kg(purchase.kg),
            Fmt.rs(purchase.bill).takeIf { seeBill && purchase.bill > 0 },
            tr("Part cash").takeIf { purchase.paidPart != null },
            tr("Paid in cash").takeIf { purchase.paidCash && !purchase.isDirect },
        ).joinToString(" · "),
        style = WyType.Muted,
    )
}

/** One box, or munn and kg side by side. The tabs above the list say the unit. */
@Composable
private fun FormScope.WeightBoxes(row: String, name: String) {
    val c = remember(row) { Cells(row) }
    val unit = watch<WeightUnit>(F.Unit)
    val focus = remember { FocusRequester() }
    val added = watch<String>(F.Added) == row
    LaunchedEffect(added) {
        if (!added) return@LaunchedEffect
        // The sheet lets go of the keyboard while it slides away.
        delay(WyMotion.Sheet + 80L)
        focus.requestFocus()
        setValue(F.Added, "")
    }
    val both = unit == WeightUnit.Mixed
    val width = Modifier.width(if (both) 64.dp else 84.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (unit != WeightUnit.Kg) WeightBox(register(c.munn), "$name, ${tr("Munn")}", width.focusRequester(focus), if (both) "Munn" else "0")
        if (unit != WeightUnit.Munn) WeightBox(register(c.kg), "$name, ${tr("Kg")}", if (both) width else width.focusRequester(focus), if (both) "Kg" else "0")
    }
}

// ---------- Rent, other costs, note and slips ----------

@Composable
internal fun FormScope.MoreDetails() {
    var open by remember { mutableStateOf(false) }
    val rent = live { read(F.Rent).number(F.Rent).toLong() }
    val noted = live { watch<String>(F.Note).isNotBlank() }
    val costs = register<List<Cost>>(F.Costs)
    val photos = register<List<String>>(F.Photos)
    val filled = listOfNotNull(
        money(Permission.SeeRates, Fmt.rs(rent + costs.value.sumOf { it.amount })).takeIf { rent > 0 || costs.value.isNotEmpty() },
        tr("Note").takeIf { noted },
        "${photos.value.size} ${tr("photos")}".takeIf { photos.value.isNotEmpty() },
    )
    Card {
        ListRow(
            "More details", subtitle = filled.joinToString(" · ").ifEmpty { "Rent, costs, note, slip photos" }, last = true, onClick = { open = !open },
            trailing = { WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted, modifier = Modifier.rotate(if (open) 180f else 0f)) },
        )
        if (open) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
            MoneyInput(register(F.Rent), "Loader rickshaw rent")
            TextInput(register(F.Note), "Note (optional)", placeholder = "Anything to remember")
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldLabel("Other costs", Modifier.weight(1f))
                    Overlay(trigger = { RoundIconButton(WyIcons.Plus, "Add cost", it.show) }) { tools ->
                        AddCostSheet(onAdd = { costs.value = costs.value + it }, onClose = tools.hide)
                    }
                }
                costs.value.forEach { InfoRow(it.label, money(Permission.SeeRates, Fmt.rs(it.amount))) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldLabel("Slip photos", Modifier.weight(1f))
                    AddPhoto({ photos.value = photos.value + it }) { show -> RoundIconButton(WyIcons.Camera, "Add slip photo", show) }
                }
                PhotoStrip(photos.value, onRemove = { photos.value = photos.value - it })
            }
        }
    }
}
