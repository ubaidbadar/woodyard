package app.woodyard.feature.records

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.Collected
import app.woodyard.data.StockReport
import app.woodyard.data.StockShareOptions
import app.woodyard.data.UserError
import app.woodyard.data.WorkshopStock
import app.woodyard.data.buildStockReport
import app.woodyard.data.export.Exports
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.stockReportText
import app.woodyard.data.useLive
import app.woodyard.data.useQuery
import app.woodyard.platform.renderBusinessPdf
import app.woodyard.platform.useShareFile
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.CheckBox
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DateSheet
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PickButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SheetRow
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val dayTitle = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.ENGLISH)

private enum class Period { Today, Yesterday, Day, Range }

/**
 * Stock report (design "Stock report"): how much sawdust was collected on a day or range, from which
 * workshop, at what rate and cost, how much advance the workshop has left, and who collected how much.
 * It can be limited to some labourers and shared as a WhatsApp text or a PDF.
 */
@Composable
fun StockReportScreen() {
    val repo = useRepo()
    val access = LocalAccess.current
    var period by rememberSaveable { mutableStateOf(Period.Today) }
    var from by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var to by rememberSaveable { mutableStateOf(LocalDate.now()) }
    // ArrayList so the choice survives rotation; empty means every labourer.
    var chosen by rememberSaveable { mutableStateOf<List<String>>(ArrayList()) }
    val today = LocalDate.now()
    val (start, end) = when (period) {
        Period.Today -> today to today
        Period.Yesterday -> today.minusDays(1) to today.minusDays(1)
        Period.Day -> from to from
        Period.Range -> if (to.isBefore(from)) to to from else from to to
    }
    val people = useLive { repo.people() }.data
    val labourers = remember(people, access) { access.visible(people.orEmpty().filter { it.type == PersonType.Labourer }) }
    val report = useQuery(start, end, chosen, people) {
        val byId = people.orEmpty().associateBy { it.id }
        val records = repo.stockIns(start, end)
        val ledgers = records.flatMap { r -> r.pickups.map { it.workshopId } }.distinct().associateWith { repo.ledger(it).first() }
        buildStockReport(start, end, records, byId, ledgers, chosen.toSet())
    }
    val title = if (start == end) dayTitle.format(start) else "${Fmt.dayMonth(start)} to ${Fmt.dayMonth(end)} ${end.year}"
    val data = report.data.takeIf { people != null }

    Screen(
        top = { TopBar("Stock report") { if (data != null) ShareReport(title, data) } },
        spacing = 12.dp,
    ) {
        PeriodChips(period, from, to, { period = it }, { from = it; to = it }, { f, t -> from = f; to = t })
        Text(title, style = WyType.Muted)
        LabourerPicker(labourers, chosen) { chosen = ArrayList(it) }
        when {
            data != null -> ReportBody(data)
            report.error != null -> Notice("Could not load", report.error, NoticeKind.Error)
            else -> SkeletonStats(2)
        }
    }
}

@Composable
private fun PeriodChips(
    period: Period,
    from: LocalDate,
    to: LocalDate,
    onPeriod: (Period) -> Unit,
    onDay: (LocalDate) -> Unit,
    onRange: (LocalDate, LocalDate) -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Today", period == Period.Today, { onPeriod(Period.Today) })
        Chip("Yesterday", period == Period.Yesterday, { onPeriod(Period.Yesterday) })
        Overlay(trigger = { tools ->
            Chip(if (period == Period.Day) Fmt.dayMonth(from) else "Pick day", period == Period.Day, tools.show, icon = WyIcons.Calendar)
        }) { tools ->
            DateSheet(from, { onPeriod(Period.Day); onDay(it) }, tools.hide)
        }
        Overlay(trigger = { tools ->
            Chip(if (period == Period.Range) "${Fmt.dayMonth(from)} to ${Fmt.dayMonth(to)}" else "Range", period == Period.Range, tools.show)
        }) { tools ->
            RangeSheet(from, to, { f, t -> onPeriod(Period.Range); onRange(f, t) }, tools.hide)
        }
    }
}

/** From and To days, with a few quick ranges. */
@Composable
private fun RangeSheet(from: LocalDate, to: LocalDate, onPick: (LocalDate, LocalDate) -> Unit, onClose: () -> Unit) {
    var start by remember { mutableStateOf(from) }
    var end by remember { mutableStateOf(to) }
    var picking by remember { mutableStateOf(0) } // 0 = this sheet, 1 = choosing From, 2 = choosing To
    val today = LocalDate.now()
    when (picking) {
        1 -> DateSheet(start, { start = it; if (end.isBefore(it)) end = it }, { picking = 0 })
        2 -> DateSheet(end, { end = it; if (start.isAfter(it)) start = it }, { picking = 0 })
        else -> Sheet("Choose dates", onClose) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Last 7 days", false, { start = today.minusDays(6); end = today })
                Chip("This month", false, { start = today.withDayOfMonth(1); end = today })
                Chip("Last month", false, {
                    val first = today.withDayOfMonth(1).minusMonths(1)
                    start = first; end = first.withDayOfMonth(first.lengthOfMonth())
                })
            }
            Text("From", style = WyType.Muted)
            PickButton(Fmt.date(start), { picking = 1 })
            Text("To", style = WyType.Muted)
            PickButton(Fmt.date(end), { picking = 2 })
            PrimaryButton("Show report", { onPick(start, end); onClose() }, Modifier.fillMaxWidth(), ButtonSize.Block)
        }
    }
}

/** All labourers, or tick the ones to report on. */
@Composable
private fun LabourerPicker(labourers: List<Person>, chosen: List<String>, onChange: (List<String>) -> Unit) {
    val names = labourers.filter { it.id in chosen }.map { it.name }
    val label = when {
        chosen.isEmpty() -> "All labourers"
        names.size <= 2 -> names.joinToString(", ")
        else -> "${names.size} labourers"
    }
    Overlay(trigger = { tools -> PickButton(label, tools.show, height = 52.dp) }) { tools ->
        Sheet("Choose labourers", tools.hide) {
            SheetRow(Choice("", "All labourers", "Everyone who collected in this period"), chosen.isEmpty(), multiple = true) { onChange(emptyList()) }
            labourers.forEach { p ->
                SheetRow(Choice(p.id, p.name, p.city.ifBlank { null }, Fmt.initials(p.name), tone = Tones.Labour), p.id in chosen, multiple = true) {
                    onChange(if (p.id in chosen) chosen - p.id else chosen + p.id)
                }
            }
            PrimaryButton("Done", tools.hide, Modifier.fillMaxWidth(), ButtonSize.Block)
        }
    }
}

@Composable
private fun ReportBody(r: StockReport) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("Collected", Fmt.munn(r.kg), "from ${Fmt.count(r.workshops.size, "workshop")}", Modifier.weight(1f).fillMaxHeight(), Wy.Primary700)
        Stat("Workshops charged", money(Permission.SeeMoneyTotals, Fmt.rs(r.bill)), "for this stock", Modifier.weight(1f).fillMaxHeight(), Wy.Text)
    }
    if (r.workshops.isEmpty()) {
        EmptyState(WyIcons.StockIn, "No stock collected", "Nothing was collected in this period.")
        return
    }
    Text("By workshop", style = WyType.BodyStrong)
    r.workshops.forEach { WorkshopCard(it) }
    Text("By labourer", style = WyType.BodyStrong)
    Card {
        r.labourers.forEachIndexed { i, l ->
            ListRow(
                l.name, last = i == r.labourers.lastIndex,
                leading = { Avatar(Fmt.initials(l.name), Tones.Labour, 36.dp) },
                trailing = { Text(Fmt.munn(l.kg), style = ts(15, 800, Wy.Primary700)) },
            )
        }
    }
}

@Composable
private fun Stat(label: String, value: String, note: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color) {
    Card(modifier, padding = PaddingValues(16.dp)) {
        Text(label, style = ts(13, 500, Wy.Label))
        Text(value, Modifier.padding(top = 2.dp), style = ts(22, 800, color))
        Text(note, style = WyType.Muted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkshopCard(w: WorkshopStock) {
    Card(padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(Fmt.initials(w.name), Tones.Workshop, 42.dp)
            Text(w.name, Modifier.weight(1f), style = ts(16, 700))
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.munn(w.kg), style = ts(18, 800, Wy.Primary700))
                Text(money(Permission.SeeMoneyTotals, Fmt.rs(w.bill)), style = ts(13, 600, Wy.Label))
            }
        }
        if (can(Permission.SeeRates)) InfoRow("Rate charged", "${Fmt.rs(w.ratePerMunn)} per munn", Modifier.padding(top = 10.dp), bold = true)
        val left = w.advanceLeftAfter
        if (left != null && can(Permission.SeeAdvance)) {
            InfoRow("Advance left after", Fmt.rsMinus(left), Modifier.padding(top = 6.dp), Wy.Primary700, bold = true)
        }
        Text("Collected by", Modifier.padding(top = 10.dp), style = WyType.Muted)
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            w.collectors.forEach { c -> Pill("${c.name} ${Fmt.munn(c.kg, unit = false)}") }
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(text, Modifier.clip(rounded(14)).background(Wy.Page).padding(horizontal = 10.dp, vertical = 5.dp), style = ts(13, 600, Wy.Label))
}

/** Share button in the header: pick WhatsApp text or PDF and what to include, see the text, send. */
@Composable
private fun ShareReport(title: String, report: StockReport) {
    val uri = LocalUriHandler.current
    val auth = useAuth()
    val sharePdf = useShareFile()
    val scope = rememberCoroutineScope()
    val canMoney = can(Permission.SeeRates) && can(Permission.SeeMoneyTotals)
    val canAdvance = can(Permission.SeeAdvance)
    val canPdf = can(Permission.Export)
    var asText by rememberSaveable { mutableStateOf(true) }
    var money by rememberSaveable { mutableStateOf(true) }
    var advance by rememberSaveable { mutableStateOf(true) }
    var who by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val options = StockShareOptions(money && canMoney, advance && canAdvance, who)

    Overlay(trigger = { tools -> IconButton(WyIcons.Share, "Share report", { error = null; tools.show() }, iconSize = 20.dp) }) { tools ->
        Sheet("Share report", tools.hide) {
            if (canPdf) SegmentedTabs(listOf(true to "WhatsApp text", false to "PDF"), asText, { asText = it }, Modifier.fillMaxWidth())
            Text("Include", style = WyType.BodyStrong)
            Option("Munn collected", "Always included", true, locked = true) {}
            if (canMoney) Option("Money charged and rate", "What each workshop charged, and Rs per munn", money) { money = !money }
            if (canAdvance) Option("Advance left with each workshop", "After the last stock in of the period", advance) { advance = !advance }
            Option("Who collected from which workshop", "Each labourer next to the workshop", who) { who = !who }
            if (asText) {
                Text("Preview", style = WyType.BodyStrong)
                Card(padding = PaddingValues(14.dp)) { Text(stockReportText(title, report, options), style = ts(13, 400)) }
            }
            error?.let { Notice(it, kind = NoticeKind.Error) }
            PrimaryButton(
                if (busy) "Preparing PDF…" else if (asText) "Share on WhatsApp" else "Share PDF",
                {
                    if (asText) {
                        uri.openUri("https://wa.me/?text=" + java.net.URLEncoder.encode(stockReportText(title, report, options), "UTF-8"))
                        tools.hide()
                    } else {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                val business = auth.business.value ?: throw UserError("Choose a business first.")
                                val bytes = renderBusinessPdf(auth, business, Exports.stockReport(business.name, report, title, options))
                                sharePdf("Stock-report-${report.from}.pdf", Exports.PDF, bytes)
                                tools.hide()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = e.message ?: "Could not prepare PDF."
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                Modifier.fillMaxWidth(), ButtonSize.Block, enabled = !busy,
            )
        }
    }
}

@Composable
private fun Option(title: String, detail: String, checked: Boolean, locked: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (locked) Modifier else Modifier.press(onClick = onClick)).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(checked)
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(15, 600))
            Text(detail, style = WyType.Muted)
        }
    }
}
