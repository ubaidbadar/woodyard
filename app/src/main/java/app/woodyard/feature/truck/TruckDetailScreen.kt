package app.woodyard.feature.truck

import app.woodyard.data.paidOn
import app.woodyard.ui.overlay.DropDown
import app.woodyard.ui.overlay.MenuGroup
import app.woodyard.ui.overlay.MenuItem
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.ui.overlay.useShow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import app.woodyard.app.LocalAccess
import app.woodyard.app.money
import app.woodyard.data.model.Role
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.linesBetween
import app.woodyard.ui.overlay.Overlay
import androidx.compose.runtime.remember
import app.woodyard.feature.common.usePaidTrucks
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.ButtonSize
import app.woodyard.app.tr
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SummaryCard
import app.woodyard.feature.common.PhotoTile
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.Figure
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.SkeletonList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.rentShare
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.feature.common.AddPhoto
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.common.PhotoViewer
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.form.Form
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** One order: the bill and what is received of it, what was sent and what the factory weighed, the profit, and the slips. */
@Composable
fun TruckDetailScreen(truckId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val truck = useLive(truckId) { repo.truck(truckId) }
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = remember(people) { people.associateBy { it.id } }
    val paid = usePaidTrucks()?.drops?.get(truckId)
    val t = truck.data
    // Changing a truck takes back its old entry, which not everyone may do.
    val canEdit = can(Permission.SendTrucks) && can(Permission.EditOld) && t != null && t.soldTo == null && !t.cancelled && t.completed == null && t.returned == null

    Screen(
        top = {
            TopBar(t?.name(byId).orEmpty(), subtitle = t?.let { Fmt.shortDate(it.date) }) { if (canEdit) TruckActions(t, byId) }
        },
        spacing = 16.dp,
        bottom = { if (t != null && !t.cancelled) OrderActions(t, byId, paid, canEdit) },
    ) {
        QueryView(truck, loading = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { SkeletonSummary(figures = 3); SkeletonList(2) }
        }) { found ->
            if (found == null) return@QueryView Text("This truck was removed.", style = WyType.Muted)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (found.cancelled) Notice("This truck was cancelled.", "Its money and weight are taken back.")
                found.completed?.let { Notice("Order completed", "${Fmt.shortDate(it.date)} · ${tr("Locked until the owner reopens it")}", NoticeKind.Success) }
                found.returned?.let { back ->
                    Notice("Truck returned", "${Fmt.shortDate(back.date)} · ${Fmt.munnAndKg(found.backKg)} ${tr("went into My stock")}", NoticeKind.Warning)
                }
                BillCard(found, paid)
                if (found.drops.size > 1) Buyers(found, byId, paid)
                if (found.soldTo == null) {
                    Weights(found, byId, canEdit && found.step == TruckStep.Delivered)
                    About(found, byId)
                }
                if (can(Permission.SeeProfit) && can(Permission.SeeRates)) Profit(found, byId)
                if (found.soldTo == null) SlipPhotos(found.id, found.photos)
            }
        }
    }
}

/** The three dots: change the truck, or say that it came back. */
@Composable
private fun TruckActions(t: Truck, people: Map<String, Person>) {
    val router = LocalRouter.current
    val back = useShow()
    DropDown("More actions", {
        listOf(MenuGroup(null, listOf(
            MenuItem("Edit", WyIcons.Edit) { router.push(Route.SendTruck(t)) },
            MenuItem("Truck returned", WyIcons.Truck, onClick = back.show),
        )))
    }) { open -> IconButton(WyIcons.MoreVertical, "More actions", open, color = Wy.Text) }
    SheetHost(back.takeIf { it.state }, portal = true) { ReturnSheet(t, people, it.hide) }
}

/** The bill, and what is received, let go and left of it. The buyer's money pays his oldest truck first. */
@Composable
private fun BillCard(t: Truck, paid: List<Long>?) {
    if (!can(Permission.SeeRates)) return
    val rate = t.drops.singleOrNull()?.let { " · ${Fmt.rs(it.ratePerMunn)} ${tr("per munn")}" }.orEmpty()
    SummaryCard(
        tr("Total bill") + rate, Fmt.rs(t.bill),
        more = if (t.cancelled || paid == null || !can(Permission.SeeBuyerBalances)) null else ({ Received(t.bill, paid.sum(), t.letGo, bar = t.completed == null && !t.allBack, given = if (t.returned == null) 0 else t.drops.sumOf(t::paidOn)) }),
    )
}

/** Each buyer of a truck with more than one: his weight and rate, his bill and what is left of it. */
@Composable
private fun Buyers(t: Truck, people: Map<String, Person>, paid: List<Long>?) {
    val router = LocalRouter.current
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        SectionHeader("Buyers on this truck")
        Card {
            t.drops.forEachIndexed { i, d ->
                val left = d.amount - (paid?.getOrNull(i) ?: d.amount)
                val seen = can(Permission.SeeBuyerBalances) && paid != null && !t.cancelled
                ListRow(
                    people[d.buyerId]?.name ?: tr("Buyer"), last = i == t.drops.lastIndex,
                    subtitle = Fmt.munnAndKg(d.billKg) + if (can(Permission.SeeRates)) " × ${Fmt.rs(d.ratePerMunn)}" else "",
                    onClick = { router.push(Route.Ledger(d.buyerId)) },
                    trailing = {
                        EndFigure(
                            money(Permission.SeeRates, Fmt.rs(d.amount)), if (!seen) null else if (left > 0) "${tr("Left")} ${Fmt.rs(left)}" else tr("Paid"),
                            Wy.Text, noteColor = if (left > 0) Wy.MoneyOut else Wy.Primary700,
                        )
                    },
                )
            }
        }
    }
}

/** What was sent beside what the factory weighed. Once it is there, "Change" corrects their weight. */
@Composable
private fun Weights(t: Truck, people: Map<String, Person>, change: Boolean) {
    val more = t.factoryKg - t.kg
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        Overlay(trigger = { SectionHeader("Weight", action = if (change) "Change" else null, onAction = it.show) }) { FactoryWeightSheet(t, people, it.hide) }
        Card(padding = WySize.PagePadding) {
            Row(Modifier.linesBetween(if (t.returned != null) 2 else 3, 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Figure("Sent", Fmt.munnAndKg(t.kg), Modifier.weight(1f), ts(13, 700))
                if (t.returned != null) return@Row Figure("Came back", Fmt.munnAndKg(t.backKg), Modifier.weight(1f), ts(13, 700))
                Figure("At factory", if (t.weighed) Fmt.munnAndKg(t.factoryKg) else if (t.step == TruckStep.Delivered) "—" else tr("On road"), Modifier.weight(1f), ts(13, 700))
                Figure("Difference", if (t.weighed) weightChange(more) else "—", Modifier.weight(1f), ts(13, 700), if (t.weighed && more < -0.005) Wy.MoneyOut else Wy.Text)
            }
        }
    }
}

/** The truck itself, as far as it was typed. */
@Composable
private fun About(t: Truck, people: Map<String, Person>) {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val rows = listOf(
        "From" to if (t.straight) "" else warehouses.firstOrNull { it.id == t.warehouseId }?.name.orEmpty(),
        "Truck number" to t.number, "Driver" to t.driver, "Truck owner" to people[t.ownerId]?.name.orEmpty(),
    ).filter { it.second.isNotBlank() }
    if (rows.isEmpty()) return
    Card(padding = WySize.PagePadding, spacing = 8.dp) { rows.forEach { (label, value) -> InfoRow(label, value) } }
}

@Composable
private fun Profit(t: Truck, people: Map<String, Person>) {
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        SectionHeader(if (t.money.partners || t.soldTo != null) "Who gets what" else if (t.money.whole < 0) "Loss" else "Profit")
        when {
            t.soldTo != null -> Card(padding = WySize.PagePadding, spacing = 10.dp) { StockSides(t, people, "${t.number} ${tr("pays")}") }
            t.money.sides -> {
                Card(padding = WySize.PagePadding, spacing = 8.dp) { ShareLines(t, people); ProfitTotal(t.money.whole) }
                Card(padding = WySize.PagePadding, spacing = 8.dp) { SideLines(t, people) }
            }
            else -> {
                CostsCard(t, people)
                if (t.money.partners) Card(padding = WySize.PagePadding, spacing = 10.dp) { StockSides(t, people, "Sale, less truck costs") }
            }
        }
    }
}

/** What comes next for this order: it reaches the factory, the buyer pays, it is completed; and a completed one can be opened again by the owner. */
@Composable
private fun OrderActions(t: Truck, people: Map<String, Person>, paid: List<Long>?, canEdit: Boolean) {
    val router = LocalRouter.current
    val buyer = t.drops.map { it.buyerId }.distinct().singleOrNull()
    val pays = can(Permission.AddMoney) && !t.paidNow && t.completed == null && !t.allBack
    val owner = LocalAccess.current.role == Role.Owner
    // What came back is settled, and the rest can still be completed.
    val mayClose = can(Permission.SendTrucks) && can(Permission.EditOld)
    val next: (@Composable RowScope.() -> Unit)? = when {
        t.completed != null -> if (!owner) null else ({
            Overlay(trigger = { OutlineButton("Reopen order", it.show, Modifier.weight(1f)) }) { ReopenSheet(t, it.hide) }
        })
        t.soldTo != null || t.allBack -> null
        t.step != TruckStep.Delivered && canEdit -> ({
            Overlay(trigger = { PrimaryButton("Reached factory", it.show, Modifier.weight(1f), ButtonSize.Block, padding = 10.dp) }) { FactoryWeightSheet(t, people, it.hide) }
        })
        t.step != TruckStep.Delivered -> ({ Delivered(t.id, Modifier.weight(1f)) })
        mayClose && pays && can(Permission.SeeRates) && paid != null -> ({
            Overlay(trigger = { PrimaryButton("Complete order", it.show, Modifier.weight(1f), ButtonSize.Block, padding = 10.dp) }) { CompleteSheet(t, people, paid, it.hide) }
        })
        else -> null
    }
    if (!pays && next == null) return
    SaveBar {
        if (pays) OutlineButton("Take payment", { router.push(Route.Payment(buyer, moneyIn = true)) }, Modifier.weight(1f), padding = 10.dp)
        next?.invoke(this)
    }
}

/** For who may not change a saved truck: it only says that it arrived. */
@Composable
private fun Delivered(truckId: String, modifier: Modifier) {
    val repo = useRepo()
    Form(modifier = modifier, onSubmit = { repo.markDelivered(truckId) }) {
        PrimaryButton("Mark delivered", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading, padding = 10.dp)
    }
}

/** What it cost, as on Stock in, then what each buyer pays, and what is left. */
@Composable
private fun CostsCard(t: Truck, people: Map<String, Person>) {
    Card(padding = WySize.PagePadding, spacing = 8.dp) {
        if (!t.allBack) SawdustLines(t, people)
        if (t.collectCost > 0) SumLine("Labour, rickshaw", Fmt.rs(t.collectCost))
        if (t.loadingLabour > 0) SumLine("Labour, rickshaw", Fmt.rs(t.loadingLabour))
        rentShare(t.rent, t.rentBy).let { if (it > 0) SumLine("Truck rent", Fmt.rs(it)) }
        t.otherCosts.forEach { SumLine(it.label, Fmt.rs(it.amount)) }
        if (t.money.backRent > 0) SumLine("Return rent", Fmt.rs(t.money.backRent))
        // Nothing was sold: all that is left are the costs of the way.
        if (t.allBack) return@Card ProfitTotal(t.money.whole)
        Row(Modifier.lineAbove(Wy.Line)) {
            Text("Total cost", Modifier.weight(1f), style = WyType.BodyRegular)
            Text(Fmt.rs(t.sawdustCost + t.costs), style = WyType.BodyStrong)
        }
        SumLine("Bill", Fmt.rs(t.bill))
        if (t.letGo > 0) SumLine("Let go", "− ${Fmt.rs(t.letGo)}")
        ProfitTotal(t.money.whole)
    }
}

/** "Profit Rs 12,000" under the figures it comes from, in green; a loss in red. */
@Composable
internal fun ProfitTotal(profit: Long) {
    Row(Modifier.lineAbove(Wy.Line)) {
        Text(if (profit >= 0) "Profit" else "Loss", Modifier.weight(1f), style = WyType.Button)
        Text(Fmt.rsMinus(profit), style = ts(16, 700, if (profit >= 0) Wy.MoneyIn else Wy.MoneyOut))
    }
}

/** Slip photo tiles (tap to see large) and a dashed camera tile to add one more. */
@Composable
private fun SlipPhotos(truckId: String, photos: List<String>) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    SectionHeader("Weighbridge slips and photos", note = Fmt.count(photos.size, "photo"))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.takeLast(3).forEach { id ->
            PhotoViewer(listOf(id), "Weighbridge slip") { open -> PhotoThumb(id, Modifier.weight(1f).height(76.dp).press(onClick = open)) }
        }
        AddPhoto({ id -> scope.launch { repo.addTruckPhotos(truckId, listOf(id)) } }) { open ->
            PhotoTile(null, "Add photo", open, Modifier.weight(1f).height(76.dp), 26.dp)
        }
        repeat((3 - photos.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
    }
}
