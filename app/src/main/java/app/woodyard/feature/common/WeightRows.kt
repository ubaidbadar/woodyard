package app.woodyard.feature.common

import app.woodyard.data.model.Pickup
import app.woodyard.ui.overlay.PickMenu
import app.woodyard.ui.components.MultiChoiceSheet
import app.woodyard.ui.components.Choice
import app.woodyard.app.AppLanguage
import app.woodyard.ui.components.SubmitButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.WeightUnit
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.LabelRow
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyBox
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.TabsCard
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.WeightBox
import app.woodyard.ui.components.lineBelow
import app.woodyard.ui.components.press
import app.woodyard.ui.components.requestAfterSheet
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.Field
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.live
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import kotlinx.coroutines.delay

/*
 * What Stock in and Send truck have in common: a list of people with a weight each (workshops picked up from,
 * buyers on the truck), typed in one unit for the whole page, with the rate behind a text button.
 */

/** Form field names of the list. Each row also has its own boxes, see [WeightCells]. */
internal object RowField {
    /** Kg, munn or both: one choice for the whole page. */
    const val Unit = "unit"
    /** The rows on the page, by id. Rows with no weight are not saved. */
    const val Rows = "rows"
    /** A second list with its own rows, on the page of a truck: who buys it. */
    const val Buyers = "buyers"
    /** The row whose rate sheet is open, "" for none. */
    const val Asking = "askingRow"
    /** The row just added from "+": its box takes the cursor. */
    const val Added = "addedRow"
    /** The row just taken away ([RemovedRow]), for "Undo"; null for none. */
    const val Removed = "removedRow"
}

/** The names of one row's weight boxes, so typing in one row redraws only that row. */
internal class WeightCells(row: String) {
    val munn = "munn:$row"
    val kg = "kg:$row"
}

internal fun rowValues(rows: List<String> = emptyList()): Map<String, Any?> = mapOf(
    RowField.Unit to WeightUnit.Kg, RowField.Rows to rows, RowField.Asking to "", RowField.Added to "", RowField.Removed to null,
)

/** The weight typed in one row. */
internal fun FormValues.rowKg(row: String): Double =
    WeightCells(row).let { weightKg(get(RowField.Unit), number(it.munn), number(it.kg)) }

/** The same, read from the page itself: whoever asks is drawn again only when this row changes. */
internal fun FormState.rowKg(row: String): Double = WeightCells(row).let { read(RowField.Unit, it.munn, it.kg).rowKg(row) }

/** Puts a row on the page with empty boxes ([cells]); one that is there already stays as it is. */
internal fun FormState.addRow(row: String, cells: List<String>): Boolean {
    val rows = watch<List<String>>(RowField.Rows)
    if (row in rows) return false
    cells.forEach { setValue(it, "") }
    setValue(RowField.Rows, rows + row)
    return true
}

/**
 * The people behind "+" who are not on the page yet: tick as many as needed, and one button adds them all. The first of them
 * takes the cursor. [onAdd] puts one on the page and returns its row; [cash] and [stock] are the choices that are not a person.
 */
@Composable
internal fun FormScope.AddRowsSheet(
    title: String, word: String, choices: List<Choice<String>>, onAdd: (String) -> String, onClose: () -> Unit,
    searchHint: String, addLabel: String?, addForm: @Composable (onAdded: (String) -> Unit) -> Unit, cash: String? = null, stock: String? = null,
) {
    var picked by remember { mutableStateOf(emptyList<String>()) }
    MultiChoiceSheet(
        picked, { picked = it }, title, choices, onClose, addLabel, addForm, searchHint,
        button = if (picked.isEmpty()) title else if (stock in picked) "${tr("Add")} ${picked.size}" else addText(picked.count { it != cash }, word, cash in picked),
        enabled = picked.isNotEmpty(),
        onDone = {
            setValue(RowField.Added, picked.map(onAdd).first())
            onClose()
        },
    )
}

/** "Add 3 workshops", "Add 2 workshops + cash", "Add cash purchase". */
internal fun addText(count: Int, word: String, cash: Boolean): String {
    val what = listOfNotNull(
        "$count ${tr(if (count == 1) word else word + "s")}".takeIf { count > 0 },
        tr(if (count > 0) "cash" else "cash purchase").takeIf { cash },
    ).joinToString(" + ")
    // Urdu puts the verb last.
    return if (AppLanguage.urdu) "$what ${tr("Add")}" else "${tr("Add")} $what"
}

/** A row taken off the page, and where it was. Its boxes keep what was typed. */
internal class RemovedRow(val row: String, val at: Int)

internal fun FormState.removeRow(row: String) {
    val rows = watch<List<String>>(RowField.Rows)
    setValue(RowField.Rows, rows - row)
    setValue(RowField.Removed, RemovedRow(row, rows.indexOf(row)))
}

/** Puts the last removed row back in its place with its weight. */
internal fun FormState.undoRemove() {
    val gone = watch<RemovedRow?>(RowField.Removed) ?: return
    val rows = watch<List<String>>(RowField.Rows)
    if (gone.row !in rows) setValue(RowField.Rows, rows.toMutableList().apply { add(gone.at.coerceIn(0, size), gone.row) })
    setValue(RowField.Removed, null)
}

/** Changes the tab and rewrites every typed weight in the new unit, so nothing is typed twice. */
internal fun FormState.changeUnit(unit: WeightUnit) {
    if (unit == watch<WeightUnit>(RowField.Unit)) return
    // The removed row too: it may come back.
    val rows = watch<List<String>>(RowField.Rows) + listOfNotNull(watch<RemovedRow?>(RowField.Removed)?.row) + watch<List<String>?>(RowField.Buyers).orEmpty()
    val texts = rows.distinct().map { row ->
        val c = WeightCells(row)
        c to weightTexts(rowKg(row), unit)
    }
    setValue(RowField.Unit, unit)
    texts.forEach { (c, text) -> setValue(c.munn, text.first); setValue(c.kg, text.second) }
}

/** The card of a page's rows: the unit tabs on top, then a [row] for each, or [empty] while there are none. */
@Composable
internal fun FormScope.RowsCard(rows: List<String>, empty: @Composable () -> Unit, row: @Composable (row: String, last: Boolean) -> Unit) =
    TabsCard(WeightUnit.entries.map { it to it.label }, watch(RowField.Unit), { form.changeUnit(it) }) {
        if (rows.isEmpty()) empty() else Rows(rows, { it }, row)
    }

/** One person: the name, the rate as a small text button ([rate]), the weight box, and the bin that takes the row away. */
@Composable
internal fun FormScope.WeightRow(row: String, name: String, last: Boolean, onRemove: () -> Unit = { form.removeRow(row) }, rate: FormState.() -> RateLabel) =
    WeightLine(row, name, last, onRemove) { if (can(Permission.SeeRates)) RateButton(row, rate) }

/** A name with [under] it, its weight and the bin. */
@Composable
internal fun FormScope.WeightLine(row: String, name: String, last: Boolean, onRemove: () -> Unit = { form.removeRow(row) }, under: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().lineBelow(shown = !last).padding(start = WySize.Gutter, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(name, style = WyType.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            under()
        }
        WeightBoxes(row, name)
        IconButton(WyIcons.Trash, "${tr("Remove")} $name", onRemove, iconSize = 20.dp)
    }
}

/** What the rate button says, and whether it is red: a weight is typed but no rate is known. */
internal data class RateLabel(val text: String, val missing: Boolean)

/** "Rs 400 per munn", or "Add rate"; [more] is how it is paid. */
internal fun rateLabel(rate: Long, kg: Double, more: String? = null) = RateLabel(
    listOfNotNull(if (rate > 0) "${Fmt.rs(rate)} ${tr("per munn")}" else tr("Add rate"), more).joinToString(" · "),
    missing = rate <= 0 && kg > 0,
)

/**
 * Rarely changed, so it is plain green text that opens the rate sheet.
 * It reads the row itself and only redraws when its words change, not on every digit of the weight.
 */
@Composable
internal fun FormScope.RateButton(row: String, label: FormState.() -> RateLabel) {
    val shown = live(label)
    Text(
        shown.text, Modifier.press(onClick = { setValue(RowField.Asking, row) }).padding(vertical = 4.dp),
        style = ts(13, 600, if (shown.missing) Wy.MoneyOut else Wy.Primary700),
    )
}

/** One box, or munn and kg side by side. The tabs above the list say the unit. */
@Composable
internal fun FormScope.WeightBoxes(row: String, name: String) {
    val c = remember(row) { WeightCells(row) }
    val unit = watch<WeightUnit>(RowField.Unit)
    val focus = remember { FocusRequester() }
    val added = watch<String>(RowField.Added) == row
    LaunchedEffect(added) {
        if (!added) return@LaunchedEffect
        focus.requestAfterSheet()
        setValue(RowField.Added, "")
    }
    val both = unit == WeightUnit.Mixed
    val width = Modifier.width(if (both) 64.dp else 84.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (unit != WeightUnit.Kg) WeightBox(register(c.munn), "$name, ${tr("Munn")}", width.focusRequester(focus), if (both) "Munn" else "0")
        if (unit != WeightUnit.Munn) WeightBox(register(c.kg), "$name, ${tr("Kg")}", if (both) width else width.focusRequester(focus), if (both) "Kg" else "0")
    }
}

/** The price to your own business, for [RowField.Asking]: it is not of a row in the list. */
internal const val INSIDE = "inside"

/** "Price to my business  Rs 550 per munn": only where someone shares, because all it does is divide the profit. */
@Composable
internal fun FormScope.InsidePriceRow(modifier: Modifier = Modifier, label: FormState.() -> RateLabel) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("Price to my business", Modifier.weight(1f), style = WyType.BodyRegular)
        RateButton(INSIDE, label)
    }
}

/** What a partner gets of a purchase's profit, "40%", or "Mine". */
internal fun Pickup.whose(): String = if (partnerId != null) "$partnerShare%" else tr("Mine")

/** The rate in a row's sheet, with the person's [usual] one under it. */
@Composable
internal fun FormScope.RateInput(usual: Long?) = MoneyInput(
    register("rate"), "Rate per munn",
    hint = if (usual != null) "${tr("Usual rate")} ${Fmt.rs(usual)}. ${tr("A new rate is kept for next time.")}" else null,
)

/** Long enough to notice a wrong tap. */
private const val UNDO_TIME = 6_000L

/** "Ali Workshop removed · Undo", for a few seconds after a row is taken away. */
@Composable
internal fun FormScope.UndoBar(nameOf: (row: String) -> String) {
    val gone = watch<RemovedRow?>(RowField.Removed) ?: return
    LaunchedEffect(gone) {
        delay(UNDO_TIME)
        setValue(RowField.Removed, null)
    }
    if (gone.row in watch<List<String>>(RowField.Rows)) return
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(rounded(14)).background(Wy.Text)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${nameOf(gone.row)} ${tr("removed")}", Modifier.weight(1f), style = ts(14, 500, Wy.Card), maxLines = 1, overflow = TextOverflow.Ellipsis)
        LinkText("Undo", { form.undoRemove() }, Modifier.padding(horizontal = 10.dp), color = Wy.Card)
    }
}

/**
 * The warehouse, as its city in the top bar; [first] is chosen by itself when the form starts empty.
 * With one place there is nothing to ask. [title] is "To warehouse" or "From warehouse".
 */
@Composable
internal fun FormScope.WarehousePick(list: List<Warehouse>, title: String, first: String? = list.firstOrNull()?.id) {
    val field = register<String>("warehouseId")
    LaunchedEffect(first) { if (field.value.isBlank() && first != null) field.value = first }
    // Two warehouses in one city need their full names.
    val names = list.map { w -> w.id to if (list.count { it.city == w.city } > 1) w.name else w.city }
    if (names.size < 2) return
    PickMenu(title, names, field.value, field.onChange)
}

/** The weight so far, in the unit it is typed in, and the money under it; [what] says which money when it is not the plain total. A tap shows how it is made up. */
@Composable
internal fun FormScope.FooterTotal(kg: Double, amount: Long, what: String? = null, profit: Boolean = false, onClick: () -> Unit) {
    val rates = can(Permission.SeeRates)
    Column(Modifier.widthIn(max = 180.dp).then(if (rates) Modifier.press(onClick = onClick) else Modifier)) {
        val weight = when (watch<WeightUnit>(RowField.Unit)) {
            WeightUnit.Kg -> Fmt.kg(kg)
            WeightUnit.Munn -> Fmt.munn(kg)
            WeightUnit.Mixed -> Fmt.munnAndKg(kg)
        }
        Text(if (what != null) "$weight · ${tr(what)}" else weight, style = WyType.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (rates) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Fmt.rsMinus(amount), style = WyType.Total.copy(color = if (amount < 0) Wy.MoneyOut else if (profit) Wy.MoneyIn else Wy.Text))
            WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Primary700, modifier = Modifier.rotate(180f))
        }
    }
}

/** What is not needed every day, behind one row: [filled] says what is in it, [empty] what could be. */
@Composable
internal fun MoreDetails(filled: List<String>, empty: String, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Card {
        ListRow(
            "More details", subtitle = filled.joinToString(" · ").ifEmpty { empty }, last = true, onClick = { open = !open },
            trailing = { WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted, modifier = Modifier.rotate(if (open) 180f else 0f)) },
        )
        if (open) Column(Modifier.padding(start = WySize.Gutter, end = WySize.Gutter, top = 4.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) { content() }
    }
}

/** What a trip often costs besides loading and rent: one tap puts it on the page. */
private val usualCosts = listOf("Unloading", "Food", "Tea")

/** The other costs that have an amount. One that was only tapped, with nothing typed, is not a cost. */
internal fun FormValues.otherCosts(): List<Cost> = get<List<Cost>>("costs").filter { it.amount > 0 }

/** Unloading, food, tea: tap it and type the amount. "+" is for anything else. The form keeps them under "costs". */
@Composable
internal fun FormScope.OtherCosts() {
    val costs = register<List<Cost>>("costs")
    // The cost just tapped: its box takes the cursor.
    var added by remember { mutableStateOf("") }
    Column {
        LabelRow("Other costs") {
            Overlay(trigger = { EndIconButton(WyIcons.Plus, "Add cost", it.show) }) { tools ->
                AddCostSheet(onAdd = { costs.value = costs.value + it }, onClose = tools.hide)
            }
        }
        val more = usualCosts.filter { usual -> costs.value.none { it.label == usual } }
        if (more.isNotEmpty()) ScrollRow { more.forEach { Chip(it, false, { costs.value += Cost(it, 0); added = it }) } }
        costs.value.forEachIndexed { i, cost -> CostRow(costs, i, cost, focus = cost.label == added) { added = "" } }
    }
}

/** One cost: its name, the amount in a box, and the bin that takes it away. */
@Composable
private fun CostRow(costs: Field<List<Cost>>, at: Int, cost: Cost, focus: Boolean, onFocused: () -> Unit) {
    val cursor = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus) { cursor.requestFocus(); onFocused() } }
    val name = tr(cost.label)
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f).padding(end = 10.dp), style = WyType.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MoneyBox(
            if (cost.amount > 0) "${cost.amount}" else "",
            { typed -> costs.value = costs.value.mapIndexed { i, c -> if (i == at) c.copy(amount = typed.toLongOrNull() ?: 0) else c } },
            "$name, ${tr("Amount")}", Modifier.width(128.dp).focusRequester(cursor),
        )
        EndIconButton(WyIcons.Trash, "${tr("Remove")} $name", { costs.value = costs.value.filterIndexed { i, _ -> i != at } })
    }
}

/** Small sheet: name and amount of one extra cost. */
@Composable
private fun AddCostSheet(onAdd: (Cost) -> Unit, onClose: () -> Unit) {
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
                TextInput(register("label"), "What for", placeholder = "Toll, repair")
                MoneyInput(register("amount"), "Amount")
                SubmitButton("Add", submit)
            }
        }
    }
}
