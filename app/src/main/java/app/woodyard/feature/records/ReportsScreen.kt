package app.woodyard.feature.records

import app.woodyard.app.tr
import app.woodyard.ui.components.TopBar
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.CornerRadius
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SummaryCard
import app.woodyard.ui.components.StatCard
import app.woodyard.ui.components.EqualCards
import app.woodyard.ui.components.ScrollRow
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonStats
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.MonthReport
import app.woodyard.data.useLive
import app.woodyard.data.useQuery
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import app.woodyard.ui.components.Screen
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Reports: month chips, profit with weekly bars, four totals, then the list of reports. */
@Composable
fun ReportsScreen() {
    val router = LocalRouter.current
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    Screen(top = {
        TopBar("Reports") { if (can(Permission.Export)) IconButton(WyIcons.FileDown, "Download", { router.push(Route.Backup) }, color = Wy.Text) }
    }) {
        ScrollRow {
            (0..2).map { YearMonth.now().minusMonths(it.toLong()) }.forEach { m ->
                Chip(m.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH), m == month, { month = m })
            }
        }
        MonthSummary(month)
    }
}

/** One query per month (a server-side summary), not a read of every entry. */
@Composable
private fun MonthSummary(month: YearMonth) {
    val repo = useRepo()
    val report = useQuery(month) { repo.monthReport(month) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Skeleton = the same card with week bars and the same four 3-line cards; the list below is real at once.
        QueryView(report, loading = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { SkeletonSummary(figures = 0, weeks = 4); SkeletonStats(4, lines = 3) }
        }) { r ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ProfitCard(r)
                EqualCards { half ->
                    StatCard("Bought", Fmt.munn(r.boughtKg), half, note = Fmt.rs(r.bought), size = 16)
                    StatCard("Sold", Fmt.munn(r.soldKg), half, note = Fmt.rs(r.sales), size = 16)
                }
                EqualCards { half ->
                    StatCard("Expenses", Fmt.rs(r.expenses), half, note = r.costsByType.take(3).joinToString(", ") { it.first.lowercase() }, size = 16)
                    StatCard("Wages", Fmt.rs(r.wages), half, note = Fmt.count(r.labourers, "labourer"), size = 16)
                }
            }
        }
        ReportList(report.data)
    }
}

@Composable
private fun ProfitCard(r: MonthReport) {
    val month = r.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    SummaryCard(
        "Profit in $month", Fmt.rsMinus(r.profit), "After sawdust cost, labour, trucks and expenses",
        color = if (r.profit < 0) Wy.MoneyOut else Wy.Primary700,
    ) {
        if (r.shares > 0) InfoRow("Partners' shares", Fmt.rs(r.shares))
        val max = (r.weekly.maxOrNull() ?: 1L).coerceAtLeast(1L)
        Row(Modifier.height(104.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            r.weekly.forEachIndexed { i, v ->
                // The bar is drawn over its word: one part for each week.
                Text("W${i + 1}", Modifier.weight(1f).barAbove((80f * v / max).coerceAtLeast(0f).dp, Wy.Primary200), style = WyType.Muted, textAlign = TextAlign.Center)
            }
        }
    }
}

/** A bar of this [height] standing on the text. */
private fun Modifier.barAbove(height: Dp, color: Color) = drawBehind {
    drawRoundRect(color, size = Size(size.width, height.toPx()), cornerRadius = CornerRadius(8.dp.toPx()))
}.padding(top = height + 6.dp)

/** Each report: opens a screen when there is one, otherwise a sheet with the month's figures. */
@Composable
private fun ReportList(report: MonthReport?) {
    val repo = useRepo()
    val router = LocalRouter.current
    val trucks = useLive { repo.trucks() }.data.orEmpty()
    data class Item(val title: String, val icon: WyIconPath, val rows: (() -> List<Pair<String, String>>)? = null, val route: Route? = null)
    val items = listOf(
        Item("Day book", WyIcons.Slip, route = Route.DayBook),
        Item("Profit by truck", WyIcons.Truck, rows = { trucks.filter { !it.cancelled && YearMonth.from(it.date) == report?.month }.map { it.name(tr("Truck")) to Fmt.rsMinus(it.profit) } }),
        Item("Purchase by workshop", WyIcons.StockIn, route = Route.Balances(BalanceTab.Advance)),
        Item("Purchase by city", WyIcons.Pin, rows = { report?.byCity.orEmpty().map { it.first to Fmt.munn(it.second) } }),
        Item("Sales by buyer", WyIcons.Upload, rows = { report?.topBuyers.orEmpty().map { it.first to Fmt.rs(it.second) } }),
        Item("Expenses by type", WyIcons.Receipt, rows = { report?.costsByType.orEmpty().map { it.first to Fmt.rs(it.second) } }),
        Item("Labour and wages", WyIcons.Person, route = Route.Balances(BalanceTab.ToGive)),
        Item("Advances given (workshops and labour)", WyIcons.Person, route = Route.Balances(BalanceTab.Advance)),
        Item("Stock report", WyIcons.StockIn, route = Route.StockReport),
        Item("Business report", WyIcons.FileDown, route = Route.BusinessReport),
        Item("All slips and photos", WyIcons.Camera, route = Route.Slips),
    )
    Card {
        items.forEachIndexed { i, item ->
            val row = @Composable { onClick: () -> Unit ->
                ListRow(
                    item.title, last = i == items.lastIndex, titleStyle = WyType.Body, onClick = onClick,
                    leading = { IconCircle(item.icon, Tones.Green, 38.dp) },
                    trailing = { WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon) },
                )
            }
            if (item.route != null) row { router.push(item.route) }
            else Overlay(trigger = { row(it.show) }) { tools ->
                Sheet(item.title, tools.hide) {
                    val rows = item.rows?.invoke().orEmpty()
                    if (rows.isEmpty()) Text("Nothing this month.", style = WyType.Muted)
                    rows.forEach { (k, v) -> InfoRow(k, v, bold = true) }
                }
            }
        }
    }
}
