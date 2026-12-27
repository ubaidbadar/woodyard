package app.woodyard.feature.stockin

import app.woodyard.ui.components.card
import app.woodyard.ui.components.SkeletonScreen
import app.woodyard.feature.common.ShareSheet
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SummaryCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.StockInRecord
import app.woodyard.data.StockInShare
import app.woodyard.data.export.Exports
import app.woodyard.data.inLanguage
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.data.export.PdfLanguage
import app.woodyard.data.export.PdfLook
import app.woodyard.data.sourceName
import app.woodyard.data.useLive
import app.woodyard.feature.common.EntryActions
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.common.PhotoViewer
import app.woodyard.feature.common.ShareOption
import app.woodyard.feature.common.SharePdfButton
import app.woodyard.feature.common.rememberPdfChoice
import app.woodyard.feature.common.rememberPdfSender
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** One stock in, with all of it: who it was collected from, the labourers, everything paid for it, and its slips. */
@Composable
fun StockInDetailScreen(entryId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val stock = useLive(entryId) { repo.stockIn(entryId) }
    val people = useLive { repo.people() }.data
    val warehouse = useLive { repo.warehouses() }.data?.firstOrNull { it.id == stock.data?.warehouseId }
    // Cancelled, here or on another phone: there is nothing left to show.
    val gone = !stock.loading && stock.error == null && stock.data == null
    LaunchedEffect(gone) { if (gone) router.back() }
    val r = stock.data
    // Bought for a truck: all of it is on the truck's page.
    val truckId = r?.truckId
    LaunchedEffect(truckId) { if (truckId != null) router.replace(Route.TruckDetail(truckId)) }
    if (truckId != null) return SkeletonScreen("Truck")
    val byId = remember(people) { people.orEmpty().associateBy { it.id } }
    val pdf = rememberPdfSender()
    Screen(
        top = {
            TopBar("Stock in") {
                if (r != null && people != null) {
                    if (r.mayChange && can(Permission.AddStockIn) && can(Permission.EditOld)) IconButton(WyIcons.Edit, "Edit stock in", { router.push(Route.StockIn(stock = r)) }, iconSize = 20.dp)
                    ShareStockIn(r, warehouse, byId)
                }
            }
        },
        spacing = 16.dp,
    ) {
        stock.error?.let { Notice("Could not load", it, NoticeKind.Error) }
        if (r == null || people == null) {
            if (stock.error == null) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { SkeletonSummary(figures = 0); SkeletonList(2); SkeletonList(3) }
            return@Screen
        }
        SummaryCard(
            warehouse?.name.orEmpty(), Fmt.munn(r.kg),
            if (can(Permission.SeeMoneyTotals)) "${tr("Total cost")} ${Fmt.rs(r.total)} \u00b7 ${Fmt.rs(r.costPerMunn)} ${tr("per munn")}" else null,
            end = { Tag(Fmt.dayMonth(r.date), Tones.Off, size = 13) },
        )
        SectionHeader("Collected from", note = Fmt.count(r.pickups.size, "pick-up"))
        Card { Rows(r.pickups, { it.id }) { p, last -> PickupRow(p, byId, last) } }
        if (r.labourerIds.isNotEmpty()) {
            SectionHeader("Labourers", note = tr("Weight is shared equally"))
            Card { Rows(r.labourerIds, { it }) { id, last -> LabourerRow(byId[id], r.kgEach, r.wages[id], last) } }
        }
        SectionHeader("What it cost")
        CostsCard(r)
        if (can(Permission.SeeRates) && can(Permission.SeeProfit)) StockShares(r.shares, byId, Modifier.card())
        if (r.note.isNotBlank()) Card(padding = WySize.PagePadding, spacing = 4.dp) {
            Text("Note", style = WyType.Muted)
            Text(r.note, style = WyType.BodyRegular)
        }
        if (r.photos.isNotEmpty()) SlipPhotos(r.photos)
        pdf.error?.let { Notice(it, kind = NoticeKind.Error) }
        EntryActions(entryId, pdf, mayCancel = can(Permission.EditOld))
    }
}

/** What one workshop or seller gave, at what rate, and how it was paid. */
@Composable
private fun PickupRow(p: Pickup, people: Map<String, Person>, last: Boolean) {
    val router = LocalRouter.current
    val seller = people[p.workshopId]
    val name = p.sourceName(people)
    val rates = can(Permission.SeeRates)
    val open = when {
        seller == null -> null
        seller.type == PersonType.Workshop -> Route.WorkshopDetail(seller.id)
        else -> Route.Ledger(seller.id)
    }
    val paid = when {
        p.cashPaid == 0L -> tr(if (p.isDirect) "Pay later" else "On account")
        p.onAccount == 0L -> tr("Paid in cash")
        else -> "${tr("Paid in cash")} ${Fmt.rs(p.cashPaid)}"
    }
    val partner = p.partnerId?.takeIf { can(Permission.SeeProfit) }?.let { "${p.partnerShare}% ${tr("with")} ${people[it]?.name ?: tr("Partner")}" }
    ListRow(
        name, subtitle = listOfNotNull(Fmt.munn(p.kg) + if (rates) " \u00d7 ${Fmt.rs(p.ratePerMunn)}" else "", partner).joinToString(" \u00b7 "), last = last,
        onClick = open?.let { { router.push(it) } },
        leading = { Avatar(Fmt.initials(name), (seller?.type ?: PersonType.Workshop).tone, 40.dp) },
        trailing = { EndFigure(money(Permission.SeeRates, Fmt.rs(p.bill)), paid.takeIf { rates }, Wy.Text) },
    )
}

@Composable
private fun LabourerRow(p: Person?, kg: Double, wage: Long?, last: Boolean) {
    val router = LocalRouter.current
    val name = p?.name ?: tr("Labourer")
    ListRow(
        name, subtitle = Fmt.munn(kg), last = last,
        onClick = p?.let { { router.push(Route.Ledger(it.id)) } },
        leading = { Avatar(Fmt.initials(name), Tones.Labour, 40.dp) },
        trailing = { Text(money(Permission.SeeAdvance, wage?.let(Fmt::rs) ?: tr("No wage")), style = ts(14, 700)) },
    )
}

@Composable
private fun CostsCard(r: StockInRecord) = Card(padding = WySize.PagePadding, spacing = 8.dp) {
    @Composable fun line(label: String, amount: Long) = SumLine(label, money(Permission.SeeMoneyTotals, Fmt.rs(amount)))
    line("Sawdust", r.sawdust)
    if (r.wagesTotal > 0) line("Wages", r.wagesTotal)
    r.costs.forEach { line(it.label, it.amount) }
    Row(Modifier.lineAbove(Wy.Line)) {
        Text("Total cost", Modifier.weight(1f), style = WyType.Button)
        Text(money(Permission.SeeMoneyTotals, Fmt.rs(r.total)), style = ts(16, 700))
    }
}

/** How many photos stand beside each other. */
private const val PHOTOS = 4

@Composable
private fun SlipPhotos(photos: List<String>) {
    SectionHeader("Slip photos", note = Fmt.count(photos.size, "photo"))
    photos.chunked(PHOTOS).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { id -> PhotoViewer(listOf(id), "Slip photos") { open -> PhotoThumb(id, Modifier.weight(1f).height(76.dp).press(onClick = open)) } }
            repeat(PHOTOS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The whole stock in as a PDF: its look, its language, and what to leave out. */
@Composable
private fun ShareStockIn(r: StockInRecord, warehouse: Warehouse?, people: Map<String, Person>) {
    if (!can(Permission.Export)) return
    val mayRates = can(Permission.SeeRates) && can(Permission.SeeMoneyTotals)
    val mayWages = can(Permission.SeeAdvance)
    var rates by rememberSaveable { mutableStateOf(true) }
    var labourers by rememberSaveable { mutableStateOf(true) }
    var expenses by rememberSaveable { mutableStateOf(true) }
    val pdf = rememberPdfChoice(PdfLook.Phone)
    val share = StockInShare(rates && mayRates, labourers && mayWages, expenses && mayRates)
    ShareSheet("Share stock in", pdf, "Munn collected", options = {
        if (mayRates) ShareOption("Rates and bills", "What each workshop charged", rates) { rates = !rates }
        if (mayWages) ShareOption("Labourers and wages", "Each one's munn and wage", labourers) { labourers = !labourers }
        if (mayRates) ShareOption("Other expenses", "Rickshaw, loading, food", expenses) { expenses = !expenses }
        if (mayRates && mayWages && !share.all) Text("The total cost shows only when everything is ticked.", style = WyType.Muted)
    }) { close ->
        SharePdfButton(pdf.look, { "Stock-in-${r.date}" }, close) { business ->
            val place = warehouse?.inLanguage(pdf.language == PdfLanguage.Urdu)?.let { it.name.ifBlank { it.city } }.orEmpty()
            Exports.stockIn(business.name, r, place, people, share, pdf.language)
        }
    }
}
