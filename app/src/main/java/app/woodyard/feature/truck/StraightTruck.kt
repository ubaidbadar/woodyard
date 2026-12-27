package app.woodyard.feature.truck

import app.woodyard.ui.theme.Wy
import app.woodyard.ui.components.IconButton
import androidx.compose.foundation.layout.offset
import app.woodyard.feature.stockin.purchase
import app.woodyard.feature.common.INSIDE
import app.woodyard.feature.common.InsidePriceRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Truck
import app.woodyard.data.model.rentShare
import app.woodyard.data.sourceName
import app.woodyard.data.startBuyers
import app.woodyard.data.startPickups
import app.woodyard.feature.common.RateButton
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.RowsCard
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.rateLabel
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.feature.stockin.AddRow
import app.woodyard.feature.stockin.PurchaseRow
import app.woodyard.feature.stockin.addRow
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChoiceSheet
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.LabelRow
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.underHeader
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.live
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.WySize
import app.woodyard.util.Fmt

/*
 * A truck filled straight at the workshops for one buyer: what was picked up, who gets it, and the costs.
 * Who gets what of the profit is worked out from them (TruckMoney.kt).
 */

@Composable
internal fun FormScope.StraightRows(people: TruckPeople, new: Boolean, buyerId: String?) {
    val started = started(new) {
        people.trucks.startPickups(people.workshops).forEach { form.addRow(it) }
        if (watch<String>(T.Buyer).isEmpty()) setValue(T.Buyer, people.trucks.startBuyers(people.buyers, buyerId).firstOrNull().orEmpty())
        setValue(T.Supply, people.usualSupplier)
    }
    val rows = watch<List<String>>(RowField.Rows)
    Column {
        LabelRow("Picked up from", Modifier.underHeader()) { AddRow(people.workshops, rows) { EndIconButton(WyIcons.Plus, "Add workshop or cash purchase", it) } }
        RowsCard(rows, empty = {
            if (started) AddRow(people.workshops, rows) { ListRow("No workshop yet", subtitle = "Tap to choose where you picked up from", last = true, onClick = it) }
        }) { row, last ->
            PurchaseRow(row, people.byId[row], last, (people::shared).takeIf { people.shares })
        }
    }
    SoldTo(people)
    val sold = live { watch<String>(T.Buyer).takeIf { truck(people, 0).drops.isNotEmpty() } }
    BuyersPay(people, listOfNotNull(sold)) { truck(people, 0).drops.firstOrNull() }
    Card(padding = PaddingValues(14.dp), spacing = 12.dp) {
        InsidePrice(people)
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            MoneyInput(register(T.Collect), "Labour, rickshaw", Modifier.weight(1f))
            MoneyInput(register(T.Rent), "Truck rent", Modifier.weight(1f))
        }
    }
}

/** The one buyer with the sale rate; the arrow changes who it is. */
@Composable
private fun FormScope.SoldTo(people: TruckPeople) {
    val id = watch<String>(T.Buyer)
    LabeledField("Sold to") {
        Card {
            PickBuyer(people, id) { open ->
                if (id.isEmpty()) ListRow("No buyer yet", subtitle = "Tap to choose who buys it", last = true, onClick = open)
                else ListRow(
                    people.name(id), last = true, padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    subtitleContent = { if (can(Permission.SeeRates)) RateButton(SALE) { rateLabel(saleRate(people), truck(people, 0).kg) } },
                    trailing = { IconButton(WyIcons.ChevronDown, tr("Change buyer"), open, Modifier.offset(x = 13.dp), Wy.Text, 18.dp) },
                )
            }
        }
    }
}

@Composable
private fun FormScope.PickBuyer(people: TruckPeople, id: String, trigger: @Composable (open: () -> Unit) -> Unit) {
    Overlay(trigger = { trigger(it.show) }) { tools ->
        ChoiceSheet(
            "Choose buyers", people.buyers.asChoices(), id.ifEmpty { null },
            // The rate and the payment typed were for the one before.
            { if (it != id) { setValue(T.Buyer, it); setValue(T.SaleRate, ""); form.setPays(it, BuyerPays.None) } }, tools.hide,
            searchHint = "Search factory or brick kiln",
            addLabel = "New buyer".takeIf { can(Permission.EditPeople) },
            addForm = { choose -> QuickPersonForm(PersonType.Buyer) { choose(it.id) } },
        )
    }
}

@Composable
private fun FormScope.InsidePrice(people: TruckPeople) {
    if (!can(Permission.SeeRates) || !live { read(T.Supply).string(T.Supply).isNotEmpty() || watch<List<String>>(RowField.Rows).any { people.shared(purchase(it, people.byId[it])).partnerId != null } }) return
    InsidePriceRow { rateLabel(insideRate(people), truck(people, 0).kg) }
}

/** The sheet of the sale rate, or of the price to your own business. */
@Composable
internal fun FormScope.SideRateSheet(row: String, people: TruckPeople, new: Boolean, onClose: () -> Unit) {
    val kg = form.truck(people, 0).kg
    if (row == INSIDE) RateSheet("Price to my business", kg, form.insideRate(people), if (new) people.insideRate(0) else 0, { setValue(T.Inside, it) }, onClose)
    else watch<String>(T.Buyer).let { buyer -> RateSheet(people.name(buyer), kg, form.saleRate(people), people.usualRate(buyer), { setValue(T.SaleRate, it) }, onClose) }
}

// ---------- Who gets what ----------

/** You, then each partner with his share. */
@Composable
internal fun ShareLines(t: Truck, people: Map<String, Person>) {
    SumLine("You", Fmt.rsMinus(t.profit))
    t.money.shares.forEach { s ->
        SumLine("${people[s.partnerId]?.name ?: tr("Partner")}, ${tr(if (s.role == PartnerRole.Collect) "collecting" else "supply")}", Fmt.rs(s.amount))
    }
}

/** How it is worked out: collecting up to the price to your own business, then supply from there to the buyer. */
@Composable
internal fun SideLines(t: Truck, people: Map<String, Person>) {
    val m = t.money
    val at = "${tr("at")} ${Fmt.rs(t.insideRate)}"
    SectionHeader("Collecting")
    t.pickups.forEach { p -> SumLine(tr(p.sourceName(people)), Fmt.rs(p.bill), "${Fmt.munn(p.kg)} ${tr("at")} ${Fmt.rs(p.ratePerMunn)}") }
    if (t.collectCost > 0) SumLine("Labour, rickshaw", Fmt.rs(t.collectCost))
    SumLine("${tr("Given")} $at", Fmt.rs(m.inside))
    ProfitTotal(m.collectProfit)
    SectionHeader("Supply")
    SumLine("${tr("Taken")} $at", Fmt.rs(m.inside))
    if (t.loadingLabour > 0) SumLine("Loading labour", Fmt.rs(t.loadingLabour))
    rentShare(t.rent, t.rentBy).let { if (it > 0) SumLine("Truck rent", Fmt.rs(it)) }
    t.otherCosts.forEach { SumLine(it.label, Fmt.rs(it.amount)) }
    t.drops.forEach { d -> SumLine("${tr("Sold")} ${tr("at")} ${Fmt.rs(d.ratePerMunn)}" + if (d.less > 0) " − ${Fmt.rs(d.less)}" else "", Fmt.rs(d.amount)) }
    if (t.drops.isNotEmpty()) ProfitTotal(m.supply)
}
