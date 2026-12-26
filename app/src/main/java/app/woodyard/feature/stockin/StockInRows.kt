package app.woodyard.feature.stockin

import app.woodyard.ui.components.underHeader
import androidx.compose.ui.Modifier
import app.woodyard.ui.components.Card
import app.woodyard.feature.common.whose
import app.woodyard.feature.common.InsidePriceRow
import app.woodyard.data.sharedBy
import androidx.compose.foundation.layout.PaddingValues
import app.woodyard.feature.common.AddRowsSheet
import app.woodyard.feature.common.MoreDetails
import app.woodyard.feature.common.OtherCosts
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.RowsCard
import app.woodyard.feature.common.WeightRow
import app.woodyard.feature.common.rateLabel
import app.woodyard.feature.common.PhotosField
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.LabelRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.data.lastLabourers
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.startWorkshops
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.MultiChoiceSheet
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.live
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** A weight for each workshop, and who collected. Starts like the last stock in. */
@Composable
internal fun FormScope.StockInRows(people: RunPeople, workshopId: String?) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (watch<List<String>>(RowField.Rows).isEmpty()) people.runs.startWorkshops(people.workshops, workshopId).forEach { form.addRow(it) }
        if (watch<List<String>>(F.Labourers).isEmpty()) setValue(F.Labourers, people.runs.lastLabourers(people.labourers))
        started = true
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Workshops(people, started)
        InsidePrice(people)
        LabourerChips(people)
    }
}

// ---------- What was picked up ----------

@Composable
private fun FormScope.Workshops(people: RunPeople, started: Boolean) {
    val rows = watch<List<String>>(RowField.Rows)
    Column {
        LabelRow("Picked up from", Modifier.underHeader()) {
            AddRow(people.workshops, rows) { EndIconButton(WyIcons.Plus, "Add workshop or cash purchase", it) }
        }
        RowsCard(rows, empty = {
            if (started) AddRow(people.workshops, rows) { ListRow("No workshop yet", subtitle = "Tap to choose where you picked up from", last = true, onClick = it) }
        }) { row, last -> PurchaseRow(row, people.byId[row], last, emptyPickup(row).sharedBy(people.byId).whose().takeIf { people.shares }) }
    }
}

/** Once a workshop you share is in the list. */
@Composable
private fun FormScope.InsidePrice(people: RunPeople) {
    if (!can(Permission.SeeRates) || !live { watch<List<String>>(RowField.Rows).any { emptyPickup(it).sharedBy(people.byId).partnerId != null } }) return
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) { InsidePriceRow { rateLabel(insideRate(people), total(people).sharedKg) } }
}

/** Opens the other workshops, a cash purchase, or a new workshop. */
@Composable
internal fun FormScope.AddRow(workshops: List<Person>, rows: List<String>, trigger: @Composable (open: () -> Unit) -> Unit) {
    // A cash purchase has no usual rate, so only someone who may see rates can record one.
    val cash = Choice(NEW_CASH, "Bought with cash", "Not from a workshop", icon = WyIcons.Cash, tone = Tones.Green).takeIf { can(Permission.SeeRates) }
    Overlay(trigger = { trigger(it.show) }) { tools ->
        AddRowsSheet(
            "Choose workshops", "workshop", workshops.filterNot { it.id in rows }.asChoices() + listOfNotNull(cash), { form.addRow(it) }, tools.hide,
            searchHint = "Search workshop or city", cash = NEW_CASH,
            addLabel = "New workshop".takeIf { can(Permission.EditPeople) },
            addForm = { choose -> QuickPersonForm(PersonType.Workshop) { choose(it.id) } },
        )
    }
}

/** One workshop, or a cash purchase; [more] is said after the rate. A workshop added a moment ago is still on its way into the list. */
@Composable
internal fun FormScope.PurchaseRow(row: String, workshop: Person?, last: Boolean, more: String? = null) =
    WeightRow(row, if (isCashRow(row)) tr("Bought with cash") else workshop?.name.orEmpty(), last) {
        val p = purchase(row, workshop)
        rateLabel(
            p.ratePerMunn, p.kg,
            listOfNotNull(
                when {
                    p.paidPart != null -> tr("Part cash")
                    p.paidCash && !p.isDirect -> tr("Cash")
                    else -> null
                },
                more,
            ).joinToString(" · ").ifEmpty { null },
        )
    }

// ---------- Who collected ----------

/** Everyone as a chip, the chosen ones first; the plus beside the title opens the whole list. */
@Composable
private fun FormScope.LabourerChips(people: RunPeople) {
    val last = remember(people) { people.runs.lastLabourers(people.labourers) }
    // Set only here and when the list closes, so a chip never moves away under the finger.
    var front by remember { mutableStateOf(last) }
    val inOrder = remember(people, front) {
        people.labourers.sortedBy { p -> front.indexOf(p.id).let { if (it < 0) Int.MAX_VALUE else it } }
    }
    val canAdd = can(Permission.EditPeople)
    Column {
        LabelRow("Labourers who collected") {
            ChosenNote(last)
            Overlay(trigger = { EndIconButton(WyIcons.Plus, "Add labourer", it.show) }) { tools ->
                val field = register<List<String>>(F.Labourers)
                MultiChoiceSheet(
                    field.value, field.onChange, "Labourers", people.labourers.asChoices { it.rateLabel.ifBlank { it.city } }, { front = field.value; tools.hide() },
                    addLabel = "New labourer".takeIf { canAdd },
                    addForm = { choose -> QuickPersonForm(PersonType.Labourer) { choose(it.id) } },
                )
            }
        }
        // A new order starts from its first chip again.
        key(front) { ScrollRow { inOrder.forEach { p -> key(p.id) { LabourerChip(p) } } } }
    }
}

/** Reads only whether this person is chosen, so a tap redraws this chip and not the others. */
@Composable
private fun FormScope.LabourerChip(p: Person) {
    val on = live { p.id in watch<List<String>>(F.Labourers) }
    Chip(p.name, on, {
        val chosen = watch<List<String>>(F.Labourers)
        setValue(F.Labourers, if (p.id in chosen) chosen - p.id else chosen + p.id)
    })
}

/** "Same as last time" or "2 chosen". */
@Composable
private fun FormScope.ChosenNote(last: List<String>) {
    val chosen = watch<List<String>>(F.Labourers)
    if (chosen.isEmpty()) return
    Text(
        if (last.isNotEmpty() && chosen.toSet() == last.toSet()) "Same as last time" else "${chosen.size} ${tr("chosen")}",
        style = WyType.Muted,
    )
}

// ---------- Rent, other costs, note and slips ----------

@Composable
internal fun FormScope.StockInMore() {
    val spent = live { read(F.Rent, F.Costs).costs().sumOf { it.amount } }
    val noted = live { watch<String>(F.Note).isNotBlank() }
    val photos = watch<List<String>>(F.Photos)
    MoreDetails(
        listOfNotNull(
            money(Permission.SeeRates, Fmt.rs(spent)).takeIf { spent > 0 },
            tr("Note").takeIf { noted },
            "${photos.size} ${tr("photos")}".takeIf { photos.isNotEmpty() },
        ),
        empty = "Rent, costs, note, slip photos",
    ) {
        MoneyInput(register(F.Rent), "Loader rickshaw rent")
        TextInput(register(F.Note), "Note (optional)", placeholder = "Anything to remember")
        OtherCosts()
        PhotosField("Slip photos", "Add slip photo")
    }
}
