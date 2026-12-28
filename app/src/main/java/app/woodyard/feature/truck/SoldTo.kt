package app.woodyard.feature.truck

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.SectionHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.data.model.Permission
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.TruckDrop
import app.woodyard.feature.common.RateButton
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.RowsCard
import app.woodyard.feature.common.WeightRow
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.rateLabel
import app.woodyard.feature.common.rowKg
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChoiceSheet
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.Text
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.live
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** Who buys it, his rate, and what he gives now, in one card. The arrow changes who it is. */
@Composable
internal fun FormScope.SoldTo(people: TruckPeople) {
    val rows = watch<List<String>>(RowField.Buyers)
    Column(verticalArrangement = Arrangement.spacedBy(WySize.CardGap)) {
        SectionHeader("Sold to")
        if (people.many) OlderBuyers(people, rows)
        else Card {
            val row = rows.firstOrNull()
            PickBuyer(people, row) { open ->
                if (row == null) ListRow("No buyer yet", subtitle = "Tap to choose who buys it", last = true, onClick = open)
                else ListRow(
                    people.name(row), last = !takes(), padding = PaddingValues(horizontal = WySize.Gutter, vertical = 10.dp),
                    subtitleContent = { if (can(Permission.SeeRates)) RateButton(row) { rateLabel(saleRate(row, people), truck(people).kg) } },
                    trailing = { IconButton(WyIcons.ChevronDown, tr("Change buyer"), open, Modifier.offset(x = 13.dp), Wy.Text, 18.dp) },
                )
            }
            if (row != null && takes()) key(row) { BuyerPaysNow(row, null, Modifier.padding(WySize.PagePadding)) { truck(people).drops.firstOrNull() } }
        }
    }
}

/** Only who sees the bills and may take money says what the buyer gives. */
@Composable
private fun takes() = can(Permission.SeeRates) && can(Permission.AddMoney)

/** An older truck went to more buyers than one: each has his own weight and payment. */
@Composable
private fun FormScope.OlderBuyers(people: TruckPeople, rows: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(WySize.CardGap)) {
    RowsCard(rows, empty = {}) { row, last ->
        WeightRow(row, people.name(row), last, { setValue(RowField.Buyers, rows - row) }) { rateLabel(saleRate(row, people), rowKg(row)) }
    }
    if (takes() && rows.isNotEmpty()) Card(padding = WySize.PagePadding, spacing = WySize.CardGap) {
        rows.forEach { row -> key(row) { BuyerPaysNow(row, people.name(row)) { truck(people).drops.firstOrNull { it.buyerId == buyerOf(row) } } } }
    }
}

@Composable
private fun FormScope.PickBuyer(people: TruckPeople, row: String?, trigger: @Composable (open: () -> Unit) -> Unit) {
    Overlay(trigger = { trigger(it.show) }) { tools ->
        ChoiceSheet(
            "Choose a buyer", people.buyers.asChoices(), row?.let(::buyerOf), { form.setBuyer(it) }, tools.hide,
            searchHint = "Search factory or brick kiln",
            addLabel = "New buyer".takeIf { can(Permission.EditPeople) },
            addForm = { choose -> QuickPersonForm(PersonType.Buyer) { choose(it.id) } },
        )
    }
}

/** Nothing, an advance or all of one buyer's bill. [name] is said when more than one buys. */
@Composable
private fun FormScope.BuyerPaysNow(row: String, name: String?, modifier: Modifier = Modifier, drop: FormState.() -> TruckDrop?) {
    val pays = watch<BuyerPays?>(payCell(row)) ?: BuyerPays.None
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (name != null) Text(name, style = WyType.Section)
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
