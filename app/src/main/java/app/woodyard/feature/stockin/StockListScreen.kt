package app.woodyard.feature.stockin

import java.time.LocalDate
import app.woodyard.data.costPerMunn
import app.woodyard.data.Query
import app.woodyard.data.Days
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.ts
import androidx.compose.ui.Modifier
import app.woodyard.ui.components.Figure
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.DaysSheet
import app.woodyard.ui.components.PickText
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.StatCard
import app.woodyard.ui.components.EqualCards
import androidx.compose.foundation.layout.Column
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.components.PageSearch
import app.woodyard.ui.components.SearchTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.StockInRecord
import app.woodyard.data.StockSum
import app.woodyard.data.mineAndShared
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.sourceName
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Screen
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.util.Fmt
import java.time.YearMonth

/** The stock of the chosen days, newest first, with all it cost. A tap opens one in full. */
@Composable
fun StockListScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val search = rememberPageSearch()
    val stock = useLive { repo.stockList() }
    val all = stock.data.orEmpty()
    var chosen by rememberSaveable { mutableStateOf<Days?>(null) }
    // Until some are chosen: this month, or the newest that has any, so the page is not empty on the first of a month.
    val days = chosen ?: remember(all) { Days.wholeMonth(all.maxOfOrNull { YearMonth.from(it.date) } ?: YearMonth.now(), LocalDate.now()) }
    Screen(
        top = {
            SearchTopBar("Stock", search, "Workshop or labourer", tab = true, before = { StockDays(days, all) { chosen = it } }) {
                if (can(Permission.AddStockIn)) IconButton(WyIcons.Plus, "Stock in", { router.push(Route.StockIn()) }, color = Wy.Text)
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) { StockRecords(stock, days, search) }
}

/** "December": the days the page shows. A tap opens the calendar, where a dot is a day with stock. */
@Composable
private fun StockDays(days: Days, all: List<StockInRecord>, onPick: (Days) -> Unit) {
    if (all.isEmpty()) return
    Overlay(trigger = { PickText(days.label(), "Dates", it.show) }) { tools ->
        val marked = remember(all) { all.mapTo(HashSet()) { it.date } }
        DaysSheet(days, onPick, tools.hide, all = true, marked = marked, button = { chosen ->
            when (val n = all.count { it.date in chosen }) {
                0 -> "Show"
                1 -> "${tr("Show")} 1 ${tr("stock")}"
                else -> "${tr("Show")} $n ${tr("stocks")}"
            }
        })
    }
}

/** What came on these days and what it cost, then each stock. While something is typed, what was found on all days. */
@Composable
private fun StockRecords(stock: Query<List<StockInRecord>>, days: Days, search: PageSearch) {
    val repo = useRepo()
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = remember(people) { people.associateBy { it.id } }
    val all = stock.data.orEmpty()
    val name = search.text.trim()
    val finding = name.isNotEmpty()
    val shown = remember(all, days, byId, name) { if (finding) all.about(name, byId) else all.filter { it.date in days } }
    RecordList(
        shown, { it.id }, WySize.ScreenPadding, WySize.SectionGap,
        header = { if (!finding && all.isNotEmpty()) StockTotals(shown, partners = people.any { it.partnerRole == PartnerRole.Collect }) },
        empty = {
            QueryView(stock, loading = {
                Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
                    SkeletonStats(2, lines = 3)
                    SkeletonStats(3, columns = 3)
                    SkeletonList(4)
                }
            }) {
                when {
                    finding -> EmptyState(WyIcons.Search, "Nothing found", "Try another name.")
                    all.isEmpty() -> EmptyState(WyIcons.StockIn, "No stock yet", "Every stock in you save shows here.")
                    else -> EmptyState(WyIcons.StockIn, "No stock on these days", "Tap the date at the top to choose other days.")
                }
            }
        },
    ) { r, last, part -> StockRow(r, byId, last, part) }
}

/** Those with a workshop, seller or labourer of this name. */
private fun List<StockInRecord>.about(name: String, people: Map<String, Person>) = filter { r ->
    r.pickups.any { it.seller.orEmpty().contains(name, true) } || (r.pickups.map { it.workshopId } + r.labourerIds).any { people[it]?.names?.has(name) == true }
}

/** What came and all that it cost; with [partners], how much of both is only yours and how much is shared; then what the cost is made of. */
@Composable
private fun StockTotals(list: List<StockInRecord>, partners: Boolean) {
    val kg = list.sumOf { it.kg }
    val total = list.sumOf { it.total }
    @Composable fun rupees(amount: Long) = money(Permission.SeeMoneyTotals, Fmt.rs(amount))
    EqualCards { half ->
        StatCard("Collected", Fmt.munn(kg, unit = false), half, Wy.Primary700, note = "${Fmt.num(kg)} ${tr("kg")}", unit = "munn", size = 22)
        StatCard("Total cost", rupees(total), half, note = if (can(Permission.SeeMoneyTotals)) "${Fmt.rs(costPerMunn(total, kg))} ${tr("per munn")}" else null, size = 22)
    }
    val (mine, shared) = remember(list) { list.mineAndShared() }
    if (can(Permission.SeeProfit) && (partners || shared.kg > 0)) EqualCards { half ->
        @Composable fun part(label: String, sum: StockSum) =
            StatCard(label, Fmt.munn(sum.kg, unit = false), half, note = if (can(Permission.SeeMoneyTotals)) Fmt.rs(sum.cost) else null, unit = "munn")
        part("Only mine", mine)
        part("Partnership", shared)
    }
    val parts = listOf(
        "Sawdust" to rupees(list.sumOf { it.sawdust }), "Wages" to rupees(list.sumOf { it.wagesTotal }), "Expenses" to rupees(list.sumOf { it.otherCosts }),
    )
    // All three in one size, also when only one of them is long.
    val size = if (parts.any { it.second.length > 10 }) 13 else 15
    EqualCards { third -> parts.forEach { (label, value) -> Part(label, value, size, third) } }
}

/** One part of the cost in its own small card. */
@Composable
private fun Part(label: String, value: String, size: Int, modifier: Modifier) =
    Card(modifier, padding = PaddingValues(12.dp)) { Figure(label, value, style = ts(size, 800)) }

/** The weight, the day and who it came from (the first name and how many more); at the end all it cost, and how much of that was other expenses. */
@Composable
private fun StockRow(r: StockInRecord, people: Map<String, Person>, last: Boolean, modifier: Modifier) {
    val router = LocalRouter.current
    val from = remember(r, people) { r.pickups.map { it.sourceName(people) }.distinct() }
    val others = if (from.size > 1) " +${from.size - 1}" else ""
    val shared = if (can(Permission.SeeProfit)) r.pickups.count { it.partnerId != null } else 0
    val partnership = when (shared) { 0 -> ""; r.pickups.size -> " \u00b7 ${tr("Partnership")}"; else -> " \u00b7 ${tr("Part partnership")}" }
    ListRow(
        Fmt.munn(r.kg), modifier,
        subtitle = "${Fmt.dayMonth(r.date)} \u00b7 ${tr(from.firstOrNull().orEmpty())}$others$partnership",
        subtitleLines = 2,
        last = last,
        onClick = { router.push(Route.StockInDetail(r.id)) },
        leading = { IconCircle(WyIcons.StockIn, Tones.Green, 40.dp) },
        trailing = {
            if (can(Permission.SeeMoneyTotals)) EndFigure(Fmt.rs(r.total), if (r.otherCosts > 0) "${tr("Expenses")} ${Fmt.rs(r.otherCosts)}" else null, Wy.Text)
        },
    )
}
