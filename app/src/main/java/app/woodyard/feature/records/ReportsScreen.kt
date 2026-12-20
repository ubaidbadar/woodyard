package app.woodyard.feature.records

import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.MonthReport
import app.woodyard.data.useLive
import app.woodyard.data.useQuery
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.TabHeader
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.rounded
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import app.woodyard.ui.components.MoreDestinationNav
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.Screen
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Reports: month chips, profit with weekly bars, four totals, then the list of reports. */
@Composable
fun ReportsScreen() {
    val router = LocalRouter.current
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    // Opened from More; use the same back header as the other menu screens.
    Screen(top = {
        TopBar("Reports") { if (can(Permission.Export)) IconButton(WyIcons.FileDown, "Download", { router.push(Route.Backup) }, color = Wy.Text) }
    }, bottom = { MoreDestinationNav() }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        // Skeleton = the same banner with week bars and the same four 3-line cards; the list below is real at once.
        QueryView(report, loading = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { SkeletonBanner(chartBars = 4); SkeletonStats(4, lines = 3) }
        }) { r ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ProfitBanner(r)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Total("Bought", Fmt.munn(r.boughtKg), Fmt.rs(r.bought), Modifier.weight(1f))
                    Total("Sold", Fmt.munn(r.soldKg), Fmt.rs(r.sales), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Total("Expenses", Fmt.rs(r.expenses), r.costsByType.take(3).joinToString(", ") { it.first.lowercase() }, Modifier.weight(1f))
                    Total("Wages", Fmt.rs(r.wages), Fmt.count(r.labourers, "labourer"), Modifier.weight(1f))
                }
            }
        }
        ReportList(report.data)
    }
}

@Composable
private fun ProfitBanner(r: MonthReport) {
    BannerCard {
        Column {
            Text("Profit in ${r.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}", style = ts(13, 400, Wy.OnBanner))
            Text(Fmt.rs(r.profit), style = ts(34, 800, Color.White, letterSpacing = (-0.02).em))
            Text("After sawdust cost, labour, trucks and expenses", style = ts(13, 400, Wy.OnBanner))
        }
        val max = (r.weekly.maxOrNull() ?: 1L).coerceAtLeast(1L)
        Row(Modifier.height(104.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            r.weekly.forEachIndexed { i, v ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height((80f * v / max).dp).clip(rounded(8)).background(Color.White.copy(alpha = .2f)))
                    Text("W${i + 1}", style = ts(13, 400, Wy.OnBanner))
                }
            }
        }
    }
}

@Composable
private fun Total(label: String, value: String, line: String, modifier: Modifier) {
    Card(modifier, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, style = WyType.Muted)
        Text(value, style = ts(16, 800))
        Text(line, style = WyType.Muted, maxLines = 1)
    }
}

/** Each report: opens a screen when there is one, otherwise a sheet with the month's figures. */
@Composable
private fun ReportList(report: MonthReport?) {
    val repo = useRepo()
    val router = LocalRouter.current
    val trucks = useLive { repo.trucks() }.data.orEmpty()
    data class Item(val title: String, val icon: WyIconPath, val rows: (() -> List<Pair<String, String>>)? = null, val route: Route? = null)
    val items = listOf(
        Item("Profit by truck", WyIcons.Truck, rows = { trucks.map { it.number to Fmt.rs(it.profit) } }),
        Item("Purchase by workshop", WyIcons.StockIn, route = Route.Balances(BalanceTab.Advance)),
        Item("Purchase by city", WyIcons.Pin, rows = { report?.byCity.orEmpty().map { it.first to Fmt.munn(it.second) } }),
        Item("Sales by buyer", WyIcons.Upload, rows = { report?.topBuyers.orEmpty().map { it.first to Fmt.rs(it.second) } }),
        Item("Stock by warehouse", WyIcons.Warehouse, route = Route.Warehouses),
        Item("Expenses by type", WyIcons.Receipt, rows = { report?.costsByType.orEmpty().map { it.first to Fmt.rs(it.second) } }),
        Item("Labour and wages", WyIcons.Person, route = Route.Balances(BalanceTab.ToGive)),
        Item("Advances given (workshops and labour)", WyIcons.Person, route = Route.Balances(BalanceTab.Advance)),
        Item("Day book", WyIcons.Slip, route = Route.DayBook),
        Item("All slips and photos", WyIcons.Camera, route = Route.Slips),
    )
    Card {
        items.forEachIndexed { i, item ->
            val row = @Composable { onClick: () -> Unit ->
                ListRow(
                    item.title, last = i == items.lastIndex, titleStyle = ts(14, 600), onClick = onClick,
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
