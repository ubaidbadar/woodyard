package app.woodyard.feature.truck

import app.woodyard.data.TruckDraft
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.em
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
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChipButton
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.dashedBorder
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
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
    val number = truck.data?.number.orEmpty()

    Form(onSubmit = { repo.markDelivered(truckId); router.back() }) {
        Screen(
            top = {
                TopBar("Truck $number") {
                    if (can(Permission.SendTrucks)) IconButton(WyIcons.Edit, "Edit truck", { truck.data?.let { router.push(Route.SendTruck(it.asDraft())) } }, iconSize = 20.dp)
                }
            },
            contentPadding = PaddingValues(16.dp),
            spacing = 16.dp,
            bottom = {
                if (truck.data?.step != TruckStep.Delivered) SaveBar {
                    if (can(Permission.SendTrucks)) ChipButton("Edit", { truck.data?.let { router.push(Route.SendTruck(it.asDraft())) } })
                    Spacer(Modifier.weight(1f))
                    PrimaryButton("Mark delivered", submit, loading = loading)
                }
            },
        ) {
            QueryView(truck, loading = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { SkeletonBanner(); SkeletonList(2) }
            }) { t ->
                if (t == null) return@QueryView Text("This truck was removed.", style = WyType.Muted)
                val people = useLive { repo.people() }.data.orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TruckBanner(t, people)
                    SectionHeader("Buyers on this truck", note = Fmt.count(t.drops.size, "drop"))
                    t.drops.forEach { DropCard(it, people.firstOrNull { p -> p.id == it.buyerId }) }
                    SectionHeader("Costs of this truck")
                    CostsCard(t)
                    SlipPhotos(t.id, t.photos)
                }
            }
        }
    }
}

private fun Truck.asDraft() = TruckDraft(
    warehouseId, number, driver, ownerId, kg, drops, loadingLabour, rent, rentBy, otherCosts, emptyList(), date,
)

/** Green banner: where it goes, weight, driver and owner, date, and the 3 status steps. */
@Composable
private fun TruckBanner(t: Truck, people: List<Person>) {
    val repo = useRepo()
    val from = useLive { repo.warehouses() }.data?.firstOrNull { it.id == t.warehouseId }?.city.orEmpty()
    val to = t.drops.mapNotNull { d -> people.firstOrNull { it.id == d.buyerId }?.city }.distinct()
    val owner = people.firstOrNull { it.id == t.ownerId }?.name
    BannerCard(spacing = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("$from to ${to.joinToString(" and ")}", style = WyType.BannerLabel)
                Text(Fmt.munn(t.kg), style = ts(30, 800, Color.White, letterSpacing = (-0.02).em))
                Text(listOfNotNull("Driver ${t.driver}", owner).joinToString(" · "), style = WyType.BannerLabel)
            }
            Text(
                Fmt.dayMonth(t.date),
                Modifier.clip(Pill).background(Color.White.copy(alpha = .2f)).border(1.dp, Color.White.copy(alpha = .35f), Pill)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                style = ts(13, 600, Color.White),
            )
        }
        Row {
            TruckStep.entries.forEach { s -> StepDot(s, t.step, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun StepDot(s: TruckStep, current: TruckStep, modifier: Modifier) {
    val done = s.ordinal < current.ordinal || current == TruckStep.Delivered
    val now = s == current && !done
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(28.dp).clip(CircleShape)
                .background(if (done || now) Color.White else Color.White.copy(alpha = .2f))
                .border(2.dp, Color.White.copy(alpha = .35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                done -> WyIcon(WyIcons.Check, 14.dp, Wy.Primary700, 3f)
                now -> Box(Modifier.size(8.dp).clip(CircleShape).background(Wy.Primary))
            }
        }
        Text(s.label, style = ts(13, 600, if (done || now) Color.White else Wy.OnBanner))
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
            Box3("Sent", Fmt.munn(d.kg), Modifier.weight(1f))
            Box3("Received", d.receivedKg?.let { Fmt.munn(it) } ?: "—", Modifier.weight(1f))
            Box3("Amount", Fmt.rs(d.amount), Modifier.weight(1f))
        }
        Row {
            Text("Rate ${Fmt.rs(d.ratePerMunn)}", Modifier.weight(1f), style = WyType.Muted)
            Text("Paid ${Fmt.rs(d.paid)}", style = ts(13, 600))
        }
    }
}

@Composable
private fun Box3(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(Wy.Page, rounded(10)).padding(8.dp)) {
        Text(label, style = WyType.Muted)
        Text(value, style = WyType.Section, maxLines = 1)
    }
}

@Composable
private fun CostsCard(t: Truck) {
    Card(padding = WySize.PagePadding, spacing = 8.dp) {
        CostRow("Cost of sawdust", t.sawdustCost)
        CostRow("Loading labour", t.loadingLabour)
        CostRow("Truck rent", rentShare(t.rent, t.rentBy))
        t.otherCosts.forEach { CostRow(it.label, it.amount) }
        Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(1.dp).background(Wy.Line))
        Row(Modifier.padding(top = 2.dp)) {
            Text(if (t.profit >= 0) "Profit" else "Loss", Modifier.weight(1f), style = WyType.Button)
            Text(Fmt.rs(t.profit), style = ts(16, 700, if (t.profit >= 0) Wy.MoneyIn else Wy.MoneyOut))
        }
    }
}

@Composable
private fun CostRow(label: String, amount: Long) {
    Row {
        Text(label, Modifier.weight(1f), style = WyType.BodyRegular)
        Text(Fmt.rs(amount), style = WyType.BodyStrong)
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
            PhotoViewer(id, "Weighbridge slip") { open -> PhotoThumb(id, Modifier.weight(1f).height(76.dp).press(onClick = open)) }
        }
        AddPhoto({ id -> scope.launch { repo.addTruckPhotos(truckId, listOf(id)) } }) { open ->
            Box(
                Modifier.weight(1f).height(76.dp).background(Wy.Card, rounded(12)).dashedBorder(Wy.Primary, 12.dp).press(onClick = open),
                contentAlignment = Alignment.Center,
            ) { WyIcon(WyIcons.Camera, 26.dp, Wy.Primary700) }
        }
        repeat((3 - photos.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
    }
}
