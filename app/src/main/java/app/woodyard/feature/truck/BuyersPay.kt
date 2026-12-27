package app.woodyard.feature.truck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.data.model.Permission
import app.woodyard.data.model.TruckDrop
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.Text
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.live
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/**
 * What the buyers give now, right on the page: it is different for every truck. Only for who sees the bills and may take money.
 * [rows] are the buyers on the truck, [drop] what one of them gets.
 */
@Composable
internal fun FormScope.BuyersPay(people: TruckPeople, rows: List<String>, drop: FormState.(row: String) -> TruckDrop?) {
    if (rows.isEmpty() || !can(Permission.SeeRates) || !can(Permission.AddMoney)) return
    LabeledField("Payment from buyer") {
        Card(padding = PaddingValues(14.dp), spacing = 16.dp) {
            rows.forEach { row -> key(row) { BuyerPaysNow(row, people.name(row).takeIf { rows.size > 1 }) { drop(row) } } }
        }
    }
}

/** Nothing, an advance or all of one buyer's bill. [name] is said when more than one buys. */
@Composable
private fun FormScope.BuyerPaysNow(row: String, name: String?, drop: FormState.() -> TruckDrop?) {
    val pays = watch<BuyerPays?>(payCell(row)) ?: BuyerPays.None
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (name != null) Text(name, style = WyType.BodyStrong)
        SegmentedTabs(BuyerPays.entries.map { it to it.label }, pays, { form.setPays(row, it) })
        if (pays == BuyerPays.Part) MoneyInput(register(partCell(row)), "Advance received")
        BillLeft(drop)
    }
}

/** The bill and what is left of it, live. On its own, so typing redraws only this line. */
@Composable
private fun FormScope.BillLeft(drop: FormState.() -> TruckDrop?) {
    val (bill, left) = live { drop()?.let { it.amount to it.amount - it.paid.coerceIn(0, it.amount) } ?: (0L to 0L) }
    if (bill <= 0) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${tr("Bill")} ${Fmt.rs(bill)}", Modifier.weight(1f), style = WyType.Body)
        Text(if (left > 0) "${tr("Still to take")} ${Fmt.rs(left)}" else tr("Added to cash in hand"), style = ts(13, 600, if (left > 0) Wy.MoneyOut else Wy.MoneyIn))
    }
}
