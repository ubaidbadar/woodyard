package app.woodyard.feature.truck

import app.woodyard.app.HIDDEN
import androidx.compose.runtime.remember
import app.woodyard.feature.common.usePaidTrucks
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.ButtonSize
import app.woodyard.app.tr
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.draw.drawBehind
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SummaryCard
import app.woodyard.feature.common.PhotoTile
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.greyBox
import app.woodyard.ui.components.Figure
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.SkeletonList
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.rentShare
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.feature.common.AddPhoto
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.common.PhotoViewer
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChipButton
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.form.Form
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** One truck: route and status, each buyer's drop, costs and profit, slip photos. */
@Composable
fun TruckDetailScreen(truckId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val truck = useLive(truckId) { repo.truck(truckId) }
    // Changing a truck takes back its old entry, which not everyone may do.
    val canEdit = can(Permission.SendTrucks) && can(Permission.EditOld) && truck.data?.soldTo == null

    Form(onSubmit = { repo.markDelivered(truckId); router.back() }) {
        Screen(
            top = {
                TopBar(truck.data?.title.orEmpty()) {
                    if (canEdit && truck.data?.cancelled != true) IconButton(WyIcons.Edit, "Edit truck", { truck.data?.let { router.push(Route.SendTruck(it)) } }, iconSize = 20.dp)
                }
            },
            spacing = 16.dp,
            bottom = {
                val t = truck.data
                if (t?.straight == true || t?.soldTo != null) { if (!t.cancelled) StraightActions(t) }
                else if (t?.cancelled != true && t?.step != TruckStep.Delivered) SaveBar {
                    if (canEdit) ChipButton("Edit", { truck.data?.let { router.push(Route.SendTruck(it)) } })
                    Spacer(Modifier.weight(1f))
                    PrimaryButton("Mark delivered", submit, loading = loading)
                }
            },
        ) {
            QueryView(truck, loading = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { SkeletonSummary(figures = 3); SkeletonList(2) }
            }) { t ->
                if (t == null) return@QueryView Text("This truck was removed.", style = WyType.Muted)
                val people = useLive { repo.people() }.data.orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (t.cancelled) Notice("This truck was cancelled.", "Its money and weight are taken back.")
                    TruckCard(t, people)
                    if (t.straight || t.soldTo != null) StraightTruckCards(t, people)
                    else {
                        SectionHeader("Buyers on this truck", note = Fmt.count(t.drops.size, "drop"))
                        val paid = usePaidTrucks()?.drops?.get(t.id)
                        // As far as the buyer's money goes: it pays the oldest truck first.
                        t.drops.forEachIndexed { i, d -> DropCard(d.copy(paid = paid?.getOrNull(i) ?: 0), people.firstOrNull { p -> p.id == d.buyerId }) }
                        SectionHeader("Costs of this truck")
                        CostsCard(t)
                        if (t.money.partners && can(Permission.SeeProfit)) WhoGetsWhat(t, remember(people) { people.associateBy { it.id } })
                    }
                    if (t.soldTo == null) SlipPhotos(t.id, t.photos)
                }
            }
        }
    }
}

/** Where it goes, weight, driver and owner, date, and the 3 status steps. */
@Composable
private fun TruckCard(t: Truck, people: List<Person>) {
    val repo = useRepo()
    val from = if (t.straight) tr("Workshops") else useLive { repo.warehouses() }.data?.firstOrNull { it.id == t.warehouseId }?.city.orEmpty()
    val to = t.drops.mapNotNull { d -> people.firstOrNull { it.id == d.buyerId }?.city }.distinct()
    val owner = people.firstOrNull { it.id == t.ownerId }?.name
    SummaryCard(
        if (t.soldTo != null) "$from · ${tr("Sold to")} ${t.number}" else "$from to ${to.joinToString(" and ")}", Fmt.munn(t.kg), listOfNotNull("${tr("Driver")} ${t.driver}".takeIf { t.driver.isNotBlank() }, owner).joinToString(" · "),
        end = { Tag(Fmt.dayMonth(t.date), Tones.Off, size = 13) },
    ) {
        if (t.soldTo == null) Row(Modifier.lineAbove(gap = WySize.SectionGap)) {
            TruckStep.entries.forEach { s -> StepDot(s, t.step, Modifier.weight(1f)) }
        }
    }
}

/** A green tick when the step is done, a green ring with a dot when the truck is there now, a grey circle before that. */
@Composable
private fun StepDot(s: TruckStep, current: TruckStep, modifier: Modifier) {
    val done = s.ordinal < current.ordinal || current == TruckStep.Delivered
    val now = s == current && !done
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val dot = Modifier.size(28.dp).clip(CircleShape)
        if (done) WyIcon(WyIcons.Check, 14.dp, Color.White, 3f, dot.background(Wy.Primary).wrapContentSize())
        else Spacer(dot.background(Wy.Page).border(2.dp, if (now) Wy.Primary else Wy.Border, CircleShape).drawBehind { if (now) drawCircle(Wy.Primary, 4.dp.toPx()) })
        Text(s.label, style = ts(13, 600, if (done || now) Wy.Text else Wy.Muted))
    }
}

@Composable
private fun DropCard(d: TruckDrop, buyer: Person?) {
    val router = LocalRouter.current
    Card(onClick = { buyer?.let { router.push(Route.Ledger(it.id)) } }, padding = PaddingValues(14.dp), spacing = 10.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(Fmt.initials(buyer?.name.orEmpty()), Tones.Buyer, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(buyer?.name.orEmpty(), style = WyType.Body)
                Text(buyer?.city.orEmpty(), style = WyType.Muted)
            }
            Tag(d.status.label, d.status.tone)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Sent", Fmt.munn(d.kg), Modifier.weight(1f).greyBox(), WyType.Section)
            Figure("Received", d.receivedKg?.let { Fmt.munn(it) } ?: "—", Modifier.weight(1f).greyBox(), WyType.Section)
            Figure("Amount", Fmt.rs(d.amount), Modifier.weight(1f).greyBox(), WyType.Section)
        }
        Row {
            Text("Rate ${Fmt.rs(d.ratePerMunn)}", Modifier.weight(1f), style = WyType.Muted)
            Text("Paid ${Fmt.rs(d.paid)}", style = ts(13, 600))
        }
    }
}

/** A truck filled at the workshops: what the buyer has paid of it, the profit and who gets it, and how that is worked out. */
@Composable
private fun StraightTruckCards(t: Truck, people: List<Person>) {
    val byId = remember(people) { people.associateBy { it.id } }
    if (!t.cancelled) BuyerPaid(t)
    if (t.soldTo != null) { if (can(Permission.SeeProfit) && can(Permission.SeeRates)) WhoGetsWhat(t, byId) }
    else if (can(Permission.SeeProfit) && can(Permission.SeeRates)) {
        SummaryCard(if (t.money.whole >= 0) "Profit" else "Loss", Fmt.rsMinus(t.money.whole), color = if (t.money.whole >= 0) Wy.Primary700 else Wy.MoneyOut) {
            if (t.money.partners) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { ShareLines(t, byId) }
        }
        if (t.money.partners) Card(padding = WySize.PagePadding, spacing = 8.dp) { SideLines(t, byId) } else CostsCard(t, byId)
    }
}

/** Sawdust from a warehouse where some of it is shared: each part with what it brought. */
@Composable
private fun WhoGetsWhat(t: Truck, people: Map<String, Person>) {
    SectionHeader("Who gets what")
    Card(padding = WySize.PagePadding, spacing = 10.dp) { StockSides(t, people, if (t.soldTo != null) "${t.number} ${tr("pays")}" else "Sale, less truck costs") }
}

/** The buyer's money pays the oldest truck first. */
@Composable
private fun BuyerPaid(t: Truck) {
    val seen = can(Permission.SeeBuyerBalances) && can(Permission.SeeRates)
    val paid = usePaidTrucks()?.paid?.get(t.id)
    SummaryCard(
        "Buyer paid", if (!seen) HIDDEN else if (paid == null) "…" else Fmt.rs(paid), if (seen) "${tr("of")} ${Fmt.rs(t.sale)}" else null, Wy.Primary700,
        more = if (seen) ({ ProgressTrack(if (t.sale > 0) (paid ?: 0).toFloat() / t.sale else 0f) }) else null,
    )
}

@Composable
private fun FormScope.StraightActions(t: Truck) {
    val router = LocalRouter.current
    val buyer = t.drops.firstOrNull()?.buyerId?.takeIf { can(Permission.AddMoney) && !t.paidNow }
    if (t.step == TruckStep.Delivered && buyer == null) return
    SaveBar {
        if (t.step != TruckStep.Delivered) OutlineButton("Delivered", submit, Modifier.weight(1f), padding = 10.dp)
        if (buyer != null) PrimaryButton("Take payment", { router.push(Route.Payment(buyer, moneyIn = true)) }, Modifier.weight(1f), ButtonSize.Block, padding = 10.dp)
    }
}

@Composable
private fun CostsCard(t: Truck, people: Map<String, Person> = emptyMap()) {
    Card(padding = WySize.PagePadding, spacing = 8.dp) {
        PickupLines(t, people)
        SumLine("Cost of sawdust", Fmt.rs(t.sawdustCost))
        if (t.collectCost > 0) SumLine("Labour, rickshaw", Fmt.rs(t.collectCost))
        SumLine("Loading labour", Fmt.rs(t.loadingLabour))
        SumLine("Truck rent", Fmt.rs(rentShare(t.rent, t.rentBy)))
        t.otherCosts.forEach { SumLine(it.label, Fmt.rs(it.amount)) }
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
