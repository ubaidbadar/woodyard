package app.woodyard.feature.truck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Warehouse
import app.woodyard.data.startBuyers
import app.woodyard.data.startPickups
import app.woodyard.feature.common.InsidePriceRow
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.RowsCard
import app.woodyard.feature.common.WeightLine
import app.woodyard.feature.common.addRow
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.rateLabel
import app.woodyard.feature.stockin.AddRow
import app.woodyard.feature.stockin.PurchaseRow
import app.woodyard.feature.stockin.addRow
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.ChoiceSheet
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.LabelRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.press
import app.woodyard.ui.components.underHeader
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.live
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** What the truck was filled with, in one list: your own stock, while there is some, and what was bought at the workshops for it. */
@Composable
internal fun FormScope.PickedUpFrom(people: TruckPeople, places: List<Warehouse>, new: Boolean) {
    val started = started(new) {
        if (watch<String>(T.Warehouse).isEmpty()) setValue(T.Warehouse, places.firstOrNull { it.stockKg > 0 }?.id.orEmpty())
        if (new) {
            if (places.any { it.stockKg > 0 }) form.addStock()
            people.trucks.startPickups(people.workshops).forEach { form.addRow(it) }
            people.trucks.startBuyers(people.buyers, people.first).firstOrNull()?.let { form.setBuyer(it) }
            setValue(T.Supply, people.usualSupplier)
        }
    }
    val rows = watch<List<String>>(RowField.Rows)
    // Only what there is: without stock of your own it is not offered.
    val stock = places.firstOrNull { it.id == watch<String>(T.Warehouse) }?.takeIf { STOCK !in rows && it.stockKg > 0 }
        ?.let { Choice(STOCK, "My stock", available(it), icon = WyIcons.Warehouse, tone = Tones.Green) }
    val add: @Composable (@Composable (() -> Unit) -> Unit) -> Unit = { trigger ->
        AddRow(people.workshops, rows, stock, { if (it == STOCK) form.addStock() else form.addRow(it) }, trigger)
    }
    Column {
        LabelRow("Picked up from", Modifier.underHeader()) { add { EndIconButton(WyIcons.Plus, "Add workshop or cash purchase", it) } }
        RowsCard(rows, empty = {
            if (started) add { ListRow("No workshop yet", subtitle = "Tap to choose where you picked up from", last = true, onClick = it) }
        }) { row, last ->
            if (row == STOCK) StockRow(places, last) else PurchaseRow(row, people.byId[row], last, (people::shared).takeIf { people.shares })
        }
    }
}

private fun available(w: Warehouse) = "${Fmt.munnAndKg(w.stockKg)} ${tr("available")}"

/** Your own sawdust, with how much there is. With more warehouses a tap says which one. */
@Composable
private fun FormScope.StockRow(places: List<Warehouse>, last: Boolean) {
    val id = watch<String>(T.Warehouse)
    val from = places.firstOrNull { it.id == id }
    WeightLine(STOCK, tr("My stock"), last) {
        val others = places.filter { it.stockKg > 0 || it.id == id }
        if (from != null) Overlay(trigger = {
            Text(
                if (others.size > 1) "${from.city} · ${Fmt.munnAndKg(from.stockKg)}" else available(from),
                (if (others.size > 1) Modifier.press(onClick = it.show) else Modifier).padding(vertical = 4.dp), style = ts(13, 600, Wy.Primary700),
            )
        }) { tools -> ChoiceSheet("Choose a warehouse", others.asChoices(), id, { setValue(T.Warehouse, it) }, tools.hide) }
    }
}

/** What the trip cost. The price to your own business only divides the profit with a partner. */
@Composable
internal fun FormScope.TripCosts(people: TruckPeople) {
    Card(padding = PaddingValues(14.dp), spacing = 12.dp) {
        InsidePrice(people)
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            MoneyInput(register(T.Labour), "Labour, rickshaw", Modifier.weight(1f))
            MoneyInput(register(T.Rent), "Truck rent", Modifier.weight(1f))
        }
    }
}

@Composable
private fun FormScope.InsidePrice(people: TruckPeople) {
    if (!can(Permission.SeeRates) || !live { truck(people).money.sides }) return
    InsidePriceRow { rateLabel(insideRate(people), truck(people).pickedKg) }
}

/** Fills the page with the usual rows when it opens; true once that is done. */
@Composable
internal fun FormScope.started(new: Boolean, fill: () -> Unit): Boolean {
    var done by remember { mutableStateOf(!new) }
    LaunchedEffect(Unit) { fill(); done = true }
    return done
}
