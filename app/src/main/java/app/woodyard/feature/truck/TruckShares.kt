package app.woodyard.feature.truck

import androidx.compose.ui.Modifier
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.components.Text
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.components.SumTotal
import androidx.compose.runtime.Composable
import app.woodyard.app.tr
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Person
import app.woodyard.data.model.Truck
import app.woodyard.data.model.rentShare
import app.woodyard.data.sourceName
import app.woodyard.ui.components.SumLine
import app.woodyard.util.Fmt

/*
 * Who gets what of a truck, worked out in TruckMoney.kt.
 */

/** You, then each partner with his share. */
@Composable
internal fun ShareLines(t: Truck, people: Map<String, Person>) {
    SumTotal("You", Fmt.rsMinus(t.profit), if (t.profit < 0) Wy.MoneyOut else Wy.MoneyIn, rule = false)
    t.money.shares.forEach { s ->
        SumTotal("${people[s.partnerId]?.name ?: tr("Partner")}, ${tr(if (s.role == PartnerRole.Collect) "collecting" else "supply")}", Fmt.rs(s.amount), rule = false)
    }
}

/** How it is worked out: collecting up to the price to your own business, then supply from there to the buyer. Your own stock on the same truck stands apart. */
@Composable
internal fun SideLines(t: Truck, people: Map<String, Person>) {
    val m = t.money
    val at = "${tr("at")} ${Fmt.rs(t.insideRate)}"
    Text("Collecting", style = WyType.Section)
    t.pickups.forEach { p -> SumLine(tr(p.sourceName(people)), Fmt.rs(p.bill), "${Fmt.munn(p.kg)} ${tr("at")} ${Fmt.rs(p.ratePerMunn)}") }
    (t.pickups.sumOf { it.bill } - m.collected.sumOf { it.bill }).let { if (it > 0) SumLine("Came back", "− ${Fmt.rs(it)}") }
    if (t.collectCost > 0) SumLine("Labour, rickshaw", Fmt.rs(t.collectCost))
    SumLine("${tr("Given")} $at", Fmt.rs(m.inside))
    ProfitTotal(m.collectProfit)
    Text("Supply", style = WyType.Section)
    SumLine("${tr("Taken")} $at", Fmt.rs(m.inside))
    if (t.stockKg > 0) SumLine("Sale, less truck costs", Fmt.rsMinus(m.pickedTaking), Fmt.munnAndKg(t.pickedKg))
    else SaleLines(t)
    if (t.drops.isNotEmpty()) ProfitTotal(m.supply)
    if (t.stockKg <= 0) return
    Text("My stock", style = WyType.Section)
    SumLine("Sale, less truck costs", Fmt.rsMinus(m.stockTaking), Fmt.munnAndKg(t.stockKg))
    SumLine("Cost of sawdust", Fmt.rs(m.stockCost))
    ProfitTotal(m.stockTaking - m.stockCost)
}

/** What sending it took. */
@Composable
private fun SendLines(t: Truck) {
    if (t.loadingLabour > 0) SumLine("Labour, rickshaw", Fmt.rs(t.loadingLabour))
    rentShare(t.rent, t.rentBy).let { if (it > 0) SumLine("Truck rent", Fmt.rs(it)) }
    t.otherCosts.forEach { SumLine(it.label, Fmt.rs(it.amount)) }
    if (t.money.backRent > 0) SumLine("Return rent", Fmt.rs(t.money.backRent))
}

/** Everything a truck cost: the sawdust, bringing it together and sending it. Of one that came back with all of it, only the way counts. */
@Composable
internal fun CostLines(t: Truck, people: Map<String, Person>) {
    if (!t.allBack) SawdustLines(t, people)
    if (t.collectCost > 0) SumLine("Labour, rickshaw", Fmt.rs(t.collectCost))
    SendLines(t)
    if (!t.allBack) SumLine("Total cost", Fmt.rs(t.sawdustCost + t.money.costs), modifier = Modifier.lineAbove(Wy.Line))
}

/** What sending it took, and what it was sold for. */
@Composable
private fun SaleLines(t: Truck) {
    SendLines(t)
    t.drops.forEach { d -> SumLine("${tr("Sold")} ${tr("at")} ${Fmt.rs(d.ratePerMunn)}" + if (d.less > 0) " − ${Fmt.rs(d.less)}" else "", Fmt.rs(d.amount)) }
}

/** What the sawdust cost: your own stock, then each workshop. */
@Composable
private fun SawdustLines(t: Truck, people: Map<String, Person>) {
    if (t.stockKg > 0) SumLine("My stock", Fmt.rs(t.money.stockSent), Fmt.munnAndKg(t.stockKg) + if (t.parts.isEmpty()) " × ${Fmt.rs(t.avgCostPerMunn)}" else "")
    t.pickups.forEach { p -> SumLine(tr(p.sourceName(people)), Fmt.rs(p.bill), "${Fmt.munnAndKg(p.kg)} × ${Fmt.rs(p.ratePerMunn)}") }
    if (t.money.back > 0) SumLine("Came back", "− ${Fmt.rs(t.money.back)}", Fmt.munnAndKg(t.backKg))
}
