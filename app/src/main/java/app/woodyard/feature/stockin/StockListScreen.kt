package app.woodyard.feature.stockin

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.woodyard.ui.components.TurnRow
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

/** Every stock in that was saved, newest first, with all it cost. A tap opens one in full. */
@Composable
fun StockListScreen() {
    val router = LocalRouter.current
    val search = rememberPageSearch()
    Screen(
        top = {
            SearchTopBar("Stock", search, "Workshop or labourer", tab = true) {
                if (can(Permission.AddStockIn)) IconButton(WyIcons.Plus, "Stock in", { router.push(Route.StockIn()) }, color = Wy.Text)
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) { StockRecords(search) }
}

/** One month of stock, from the newest that has any. While something is typed, what was found in all months. */
@Composable
private fun StockRecords(search: PageSearch) {
    val repo = useRepo()
    val stock = useLive { repo.stockList() }
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = remember(people) { people.associateBy { it.id } }
    val all = stock.data.orEmpty()
    val name = search.text.trim()
    val finding = name.isNotEmpty()
    val now = YearMonth.now()
    var chosen by rememberSaveable { mutableStateOf<YearMonth?>(null) }
    val months = remember(all) { all.groupBy { YearMonth.from(it.date) } }
    val month = chosen ?: months.keys.maxOrNull() ?: now
    val shown = remember(all, months, month, byId, name) { if (finding) all.about(name, byId) else months[month].orEmpty() }
    RecordList(
        shown, { it.id }, WySize.ListPadding, WySize.SectionGap,
        header = {
            if (!finding && all.isNotEmpty()) {
                TurnRow(
                    if (month.year == now.year) Fmt.month(month) else "${tr(Fmt.month(month))} ${month.year}", "Previous month", "Next month",
                    mayBack = months.keys.any { it < month }, mayForward = month < now,
                ) { chosen = month.plusMonths(it) }
                MonthCards(shown)
            }
        },
        empty = {
            QueryView(stock, loading = {
                Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) { SkeletonStats(2); SkeletonList(4) }
            }) {
                when {
                    finding -> EmptyState(WyIcons.Search, "Nothing found", "Try another name.")
                    all.isEmpty() -> EmptyState(WyIcons.StockIn, "No stock yet", "Every stock in you save shows here.")
                    else -> EmptyState(WyIcons.StockIn, "No stock this month", "The arrows show other months.")
                }
            }
        },
    ) { r, last -> StockRow(r, byId, last) }
}

/** Those with a workshop, seller or labourer of this name. */
private fun List<StockInRecord>.about(name: String, people: Map<String, Person>) = filter { r ->
    r.pickups.any { it.seller.orEmpty().contains(name, true) } || (r.pickups.map { it.workshopId } + r.labourerIds).any { people[it]?.names?.has(name) == true }
}

/** What came in the month and all that it cost. What the cost is made of is on the page of each stock. */
@Composable
private fun MonthCards(month: List<StockInRecord>) = EqualCards { half ->
    StatCard("Collected", Fmt.munn(month.sumOf { it.kg }, unit = false), half, Wy.Primary700, unit = "munn")
    StatCard("Total cost", money(Permission.SeeMoneyTotals, Fmt.rs(month.sumOf { it.total })), half)
}

/** The weight, the day and who it came from (the first name and how many more); at the end all it cost, and how much of that was other expenses. */
@Composable
private fun StockRow(r: StockInRecord, people: Map<String, Person>, last: Boolean) {
    val router = LocalRouter.current
    val from = remember(r, people) { r.pickups.map { it.sourceName(people) }.distinct() }
    val others = if (from.size > 1) " +${from.size - 1}" else ""
    ListRow(
        Fmt.munn(r.kg),
        subtitle = "${Fmt.dayMonth(r.date)} \u00b7 ${tr(from.firstOrNull().orEmpty())}$others",
        subtitleLines = 2,
        last = last,
        onClick = { router.push(Route.StockInDetail(r.id)) },
        leading = { IconCircle(WyIcons.StockIn, Tones.Green, 40.dp) },
        trailing = {
            if (can(Permission.SeeMoneyTotals)) EndFigure(Fmt.rs(r.total), if (r.otherCosts > 0) "${tr("Expenses")} ${Fmt.rs(r.otherCosts)}" else null, Wy.Text)
        },
    )
}
