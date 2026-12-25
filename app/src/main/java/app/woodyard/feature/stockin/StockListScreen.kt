package app.woodyard.feature.stockin

import app.woodyard.data.costPerMunn
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.CompactStats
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
import java.time.LocalDate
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

/** The month so far, then every stock in; while something is typed, only what was found. */
@Composable
private fun StockRecords(search: PageSearch) {
    val repo = useRepo()
    val stock = useLive { repo.stockList() }
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = remember(people) { people.associateBy { it.id } }
    val all = stock.data.orEmpty()
    val name = search.text.trim()
    val shown = remember(all, byId, name) { all.about(name, byId) }
    RecordList(
        shown, { it.id }, WySize.ListPadding, WySize.SectionGap,
        header = { if (name.isEmpty() && all.isNotEmpty()) MonthCards(all) },
        empty = {
            QueryView(stock, loading = {
                Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) { SkeletonStats(2, lines = 3); SkeletonStats(3, columns = 3); SkeletonList(4) }
            }) {
                if (name.isEmpty()) EmptyState(WyIcons.StockIn, "No stock yet", "Every stock in you save shows here.")
                else EmptyState(WyIcons.Search, "Nothing found", "Try another name.")
            }
        },
    ) { r, last -> StockRow(r, byId, last) }
}

/** Those with a workshop, seller or labourer of this name. */
private fun List<StockInRecord>.about(name: String, people: Map<String, Person>) = if (name.isEmpty()) this else filter { r ->
    r.pickups.any { it.seller.orEmpty().contains(name, true) } || (r.pickups.map { it.workshopId } + r.labourerIds).any { people[it]?.names?.has(name) == true }
}

/** This month: what came, what it cost, and what that cost is made of. */
@Composable
private fun MonthCards(all: List<StockInRecord>) {
    val month = remember(all) { all.filter { YearMonth.from(it.date) == YearMonth.from(LocalDate.now()) } }
    val kg = month.sumOf { it.kg }
    val total = month.sumOf { it.total }
    @Composable fun rupees(amount: Long) = money(Permission.SeeMoneyTotals, Fmt.rs(amount))
    EqualCards { half ->
        StatCard("Collected", Fmt.munn(kg, unit = false), half, Wy.Primary700, note = "This month", unit = "munn")
        StatCard("Total cost", rupees(total), half, note = if (can(Permission.SeeMoneyTotals)) "${Fmt.rs(costPerMunn(total, kg))} ${tr("per munn")}" else null)
    }
    CompactStats(listOf("Sawdust" to rupees(month.sumOf { it.sawdust }), "Wages" to rupees(month.sumOf { it.wagesTotal }), "Expenses" to rupees(month.sumOf { it.otherCosts })))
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
