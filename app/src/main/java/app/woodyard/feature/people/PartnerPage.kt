package app.woodyard.feature.people

import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.PartnerRow
import app.woodyard.data.export.Exports
import app.woodyard.data.export.PdfLook
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.others
import app.woodyard.data.partnerRows
import app.woodyard.data.readyNow
import app.woodyard.data.useLive
import app.woodyard.data.whatsappNumber
import app.woodyard.feature.common.PdfChoices
import app.woodyard.feature.common.ShareOption
import app.woodyard.feature.common.SharePdfButton
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.rememberPdfChoice
import app.woodyard.feature.common.usePaidTrucks
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.CardTabs
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.components.EqualCards
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MultiChoiceSheet
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.StatCard
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import kotlinx.coroutines.launch

private enum class PartnerTab { Shares, Payments, Details }

/** A partner: what he can be paid now, what waits for the buyers, then his share of each truck and stock in, and what he was paid. */
@Composable
internal fun PartnerPage(p: Person) {
    val repo = useRepo()
    var tab by rememberSaveable { mutableStateOf(PartnerTab.Shares) }
    val shares = usePartnerRows(p)
    val people = useLive { repo.people() }.data
    val byId = remember(people) { people.orEmpty().associateBy { it.id } }
    val ledger = useLive(p.id) { repo.ledger(p.id) }
    val payments = remember(ledger.data) { ledger.data?.filterNot { it.title.startsWith("Truck") || it.title.startsWith("Sold to") || it.title.startsWith("Stock in") } }
    val rows: List<Any>? = when (tab) { PartnerTab.Shares -> shares; PartnerTab.Payments -> payments; PartnerTab.Details -> emptyList() }
    RecordList(
        rows.orEmpty(), { if (it is PartnerRow) it.id + it.share.role + it.share.percent else (it as LedgerLine).id }, WySize.ScreenPadding, 16.dp,
        header = {
            ReadyCards(p)
            if (p.partnerRole == PartnerRole.Collect && can(Permission.EditPeople)) SharedWorkshops(p, people.orEmpty())
        },
        tabs = { CardTabs(PartnerTab.entries.map { it to it.name }, tab, { tab = it }) },
        empty = {
            if (tab == PartnerTab.Details) Details(p)
            else if (rows == null) SkeletonList(3, Modifier.padding(horizontal = 14.dp, vertical = 12.dp), inCard = false)
            else if (tab == PartnerTab.Shares) EmptyState(WyIcons.Truck, "No shares yet", "His share of every truck and stock in shows here.", fill = false)
            else EmptyState(WyIcons.Cash, "Nothing here yet", "What you pay ${p.name} shows here.", fill = false)
        },
    ) { row, last, part -> if (row is PartnerRow) ShareRow(row, byId, last, part) else LineRow(row as LedgerLine, p.type, last, part) }
}

/** His share of every truck and stock in, newest first; null while it loads. */
@Composable
private fun usePartnerRows(p: Person): List<PartnerRow>? {
    val repo = useRepo()
    val all = usePaidTrucks()
    val stockIns = useLive { repo.stockList() }.data
    return remember(p, all, stockIns) { if (all == null || stockIns == null) null else p.partnerRows(all.trucks, all.paid, stockIns) }
}

@Composable
private fun ReadyCards(p: Person) {
    val ready = p.readyNow
    EqualCards { half ->
        StatCard(
            if (ready < 0) "Paid extra" else "Ready to pay", money(Permission.SeeAdvance, Fmt.rs(ready)), half, if (ready > 0) Wy.MoneyOut else Wy.Text,
            note = if (ready < 0) "cut from his next share" else "you can pay it now",
        )
        StatCard("Waiting for buyer", money(Permission.SeeAdvance, Fmt.rs(p.waiting)), half, note = "not paid yet")
    }
}

/** The workshops whose profit he shares, all ticked in one list. */
@Composable
private fun SharedWorkshops(p: Person, people: List<Person>) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    val all = remember(people) { people.filter { it.type == PersonType.Workshop } }
    val saved = remember(all, p.id) { all.filter { it.partnerId == p.id }.map { it.id } }
    Overlay(trigger = {
        Card(onClick = it.show) {
            ListRow(
                "Workshops you share", subtitle = if (saved.isEmpty()) "Tap to choose them" else "${saved.size} ${tr(if (saved.size == 1) "workshop" else "workshops")}", last = true,
                leading = { IconCircle(WyIcons.Warehouse, Tones.Workshop, 40.dp) },
                trailing = { WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon) },
            )
        }
    }) { tools ->
        var ticked by remember { mutableStateOf(saved) }
        MultiChoiceSheet(
            ticked, { ticked = it }, "Workshops you share",
            // Another partner's name stands beside a workshop that is shared with him.
            all.asChoices { w -> listOfNotNull(w.place, people.firstOrNull { it.id == w.partnerId && it.id != p.id }?.name).joinToString(" · ") }, tools.hide,
            searchHint = "Search workshop or city",
            onDone = { scope.launch { repo.shareWorkshops(p.id, ticked) }; tools.hide() },
        )
    }
}

/** "100 munn", the day and who it came from or went to; at the end his share and how much of it is ready. */
@Composable
private fun ShareRow(row: PartnerRow, people: Map<String, Person>, last: Boolean, modifier: Modifier) {
    val router = LocalRouter.current
    val seen = can(Permission.SeeAdvance)
    val names = row.others(people)
    val state = when {
        row.share.amount == 0L -> tr("No profit")
        row.due > 0 -> "${Fmt.rs(row.due)} ${tr("ready")}"
        row.waiting > 0 -> "${Fmt.rs(row.waiting)} ${tr("waiting")}"
        else -> tr("Paid")
    }
    ListRow(
        Fmt.munn(row.share.kg), modifier,
        subtitle = "${Fmt.dayMonth(row.date)} · ${if (row.truck == null) "${tr("Stock in")}, " else ""}${tr(names.firstOrNull().orEmpty())}" + if (names.size > 1) " +${names.size - 1}" else "",
        last = last, titleStyle = WyType.Body, onClick = { router.push(if (row.truck == null) Route.StockInDetail(row.id) else Route.TruckDetail(row.id)) },
        leading = { IconCircle(if (row.truck == null) WyIcons.StockIn else WyIcons.Truck, Tones.Green, 40.dp, 18.dp) },
        trailing = { EndFigure(money(Permission.SeeAdvance, Fmt.rs(row.share.amount)), state.takeIf { seen }, if (row.share.amount > 0) Wy.Primary700 else Wy.Text) },
    )
}

@Composable
internal fun RowScope.PartnerActions(p: Person) {
    val router = LocalRouter.current
    val ready = p.readyNow.coerceAtLeast(0)
    if (can(Permission.Export) && can(Permission.SeeAdvance)) Overlay(trigger = { OutlineButton("Share PDF", it.show, Modifier.weight(1f), padding = 10.dp) }) { PartnerShareSheet(p, it.hide) }
    PrimaryButton(
        if (ready > 0) "${tr("Pay")} ${money(Permission.SeeAdvance, Fmt.rs(ready))}" else "Pay",
        { router.push(Route.Payment(p.id, amount = ready)) }, Modifier.weight(1f), ButtonSize.Block, padding = 10.dp,
    )
}

/** His share of each truck and stock in as a PDF. Only his own side is in it: never what the sawdust was bought or sold for on the other. */
@Composable
internal fun PartnerShareSheet(p: Person, onClose: () -> Unit) {
    val repo = useRepo()
    val pdf = rememberPdfChoice(PdfLook.Statement)
    var details by remember { mutableStateOf(true) }
    val rows = usePartnerRows(p)
    val people = useLive { repo.people() }.data
    Sheet("Partner statement", onClose) {
        PdfChoices(pdf)
        Text("Include", style = WyType.BodyStrong)
        ShareOption("His share of each truck and stock in", "Always included", true, locked = true)
        ShareOption("How it is worked out", "Rates, costs and profit, only for his side", details) { details = !details }
        if (rows == null || people == null) SkeletonList(1, inCard = false)
        else SharePdfButton(pdf.look, { "${p.name}-share" }, onClose, p.whatsappNumber) { business ->
            Exports.partner(business.name, p, rows, people.associateBy { it.id }, details, pdf.language)
        }
    }
}
