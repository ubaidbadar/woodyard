package app.woodyard.feature.stockin

import app.woodyard.data.rememberById
import app.woodyard.feature.common.ofSeveralMonths
import app.woodyard.feature.common.DayListSkeleton
import app.woodyard.feature.common.DayListScreen
import app.woodyard.feature.common.DayCircle
import app.woodyard.data.costPerMunn
import app.woodyard.data.Query
import app.woodyard.data.Days
import androidx.compose.ui.Modifier
import app.woodyard.ui.components.SplitBar
import app.woodyard.ui.components.StatLines
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.dotBefore
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.ui.components.CardTabs
import app.woodyard.ui.components.Card
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.components.PageSearch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.StockInRecord
import app.woodyard.data.StockSum
import app.woodyard.data.Whose
import app.woodyard.data.mineAndShared
import app.woodyard.data.partOf
import app.woodyard.data.pickupsOf
import app.woodyard.data.whose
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
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.util.Fmt

/** The stock of the chosen days, newest first, with all it cost. A tap opens one in full. */
@Composable
fun StockListScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val search = rememberPageSearch()
    val stock = useLive { repo.stockList() }
    val all = stock.data.orEmpty()
    DayListScreen(
        "Stock", search, "Workshop or labourer", remember(all) { all.map { it.date } }, "stock", "stocks",
        add = { if (can(Permission.AddStockIn)) IconButton(WyIcons.Plus, "Stock in", { router.push(Route.StockIn()) }, color = Wy.Text) },
    ) { days -> StockRecords(stock, days, search) }
}

/** What came on these days and what it cost, then each stock. While something is typed, what was found on all days. */
@Composable
private fun StockRecords(stock: Query<List<StockInRecord>>, days: Days, search: PageSearch) {
    val repo = useRepo()
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = rememberById(people)
    val all = stock.data.orEmpty()
    val name = search.text.trim()
    val finding = name.isNotEmpty()
    val found = remember(all, days, byId, name) { if (finding) all.about(name, byId) else all.filter { it.date in days } }
    // Someone collects with you, or did: then it matters whose each one is.
    val owners = can(Permission.SeeProfit) && (people.any { it.partnerRole == PartnerRole.Collect } || found.any { it.whose != Whose.Mine })
    var chosen by rememberSaveable { mutableStateOf(Whose.All) }
    val tabs = owners && !finding && found.isNotEmpty()
    val whose = if (tabs) chosen else Whose.All
    val shown = remember(found, whose) { found.filter { it.pickupsOf(whose).isNotEmpty() } }
    // The day alone says enough while all are of the month on top. Not when they are of several, or found by a name on any day.
    val month = finding || remember(shown) { shown.map { it.date }.ofSeveralMonths() }
    RecordList(
        shown, { it.id }, WySize.ScreenPadding, WySize.SectionGap,
        header = { if (!finding && all.isNotEmpty()) StockTotals(found, owners) },
        empty = {
            QueryView(stock, loading = { DayListSkeleton() }) {
                when {
                    tabs -> EmptyState(WyIcons.StockIn, "Nothing here", "Tap the date at the top to choose other days.")
                    finding -> EmptyState(WyIcons.Search, "Nothing found", "Try another name.")
                    all.isEmpty() -> EmptyState(WyIcons.StockIn, "No stock yet", "Every stock in you save shows here.")
                    else -> EmptyState(WyIcons.StockIn, "No stock on these days", "Tap the date at the top to choose other days.")
                }
            }
        },
        tabs = if (tabs) ({ CardTabs(Whose.entries.map { it to it.label }, chosen, { chosen = it }) }) else null,
    ) { r, last, part -> StockRow(r, byId, owners, whose, month, last, part) }
}

/** Those with a workshop, seller or labourer of this name. */
private fun List<StockInRecord>.about(name: String, people: Map<String, Person>) = filter { r ->
    r.pickups.any { it.seller.orEmpty().contains(name, true) } || (r.pickups.map { it.workshopId } + r.labourerIds).any { people[it]?.names?.has(name) == true }
}

/** All in one card: what came and what it cost; with [owners], how much of both is only yours and how much is shared; then what the cost is made of. */
@Composable
private fun StockTotals(list: List<StockInRecord>, owners: Boolean) {
    val kg = list.sumOf { it.kg }
    val total = list.sumOf { it.total }
    val seesMoney = can(Permission.SeeMoneyTotals)
    val (mine, shared) = remember(list) { list.mineAndShared() }
    Card(padding = WySize.PagePadding, spacing = WySize.SectionGap) {
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            Column(Modifier.weight(1f)) { StatLines("Collected", Fmt.munn(kg, unit = false), Wy.Primary700, "${Fmt.num(kg)} ${tr("kg")}", 22, "munn") }
            Column(Modifier.weight(1f)) {
                StatLines("Total cost", money(Permission.SeeMoneyTotals, Fmt.rs(total)), note = if (seesMoney) "${Fmt.rs(costPerMunn(total, kg))} ${tr("per munn")}" else null, size = 22)
            }
        }
        if (owners) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SplitBar(listOf(mine.kg to Wy.Primary, shared.kg to Wy.Shared), Modifier.padding(bottom = 6.dp))
            OwnerRow(Whose.Mine, mine, Wy.Primary)
            OwnerRow(Whose.Shared, shared, Wy.Shared)
        }
        // Only sawdust is the total itself, so there is nothing to tell.
        if (seesMoney && total > list.sumOf { it.sawdust }) CostLine(list, Modifier.lineAbove(Wy.Line, 10.dp))
    }
}

/** "● Partnership   111.05 munn   Rs 50,311": whose it is, how much, and what it cost, each under the other. */
@Composable
private fun OwnerRow(whose: Whose, sum: StockSum, color: Color) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(whose.label, Modifier.weight(1f).dotBefore(color), style = WyType.BodyRegular, maxLines = 1)
    Text(Fmt.munn(sum.kg), Modifier.weight(1f), style = WyType.BodyMuted, textAlign = TextAlign.End, maxLines = 1)
    Text(money(Permission.SeeMoneyTotals, Fmt.rs(sum.cost)), Modifier.weight(1f), style = WyType.BodyStrong, textAlign = TextAlign.End, maxLines = 1)
}

/** What the cost is made of, side by side in one row: each has its amount under it, so a big one never goes to a second line. Nothing is said of what was not paid. */
@Composable
private fun CostLine(list: List<StockInRecord>, modifier: Modifier) {
    val parts = listOf("Sawdust" to list.sumOf { it.sawdust }, "Wages" to list.sumOf { it.wagesTotal }, "Expenses" to list.sumOf { it.otherCosts }).filter { it.second > 0 }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { (label, amount) ->
            Column(Modifier.weight(1f)) {
                Text(label, style = WyType.Muted, maxLines = 1)
                Text(Fmt.rs(amount), style = WyType.BodyStrong, maxLines = 1)
            }
        }
    }
}

/**
 * The day in a circle, the weight and who it came from (the first name and how many more); at the end all it cost, and how much of that was other expenses.
 * With [owners] the day and the weight have the colour of whose it is. Under a tab ([whose]) only that part of it counts, so the
 * rows add up to the card on top.
 */
@Composable
private fun StockRow(r: StockInRecord, people: Map<String, Person>, owners: Boolean, whose: Whose, month: Boolean, last: Boolean, modifier: Modifier) {
    val router = LocalRouter.current
    val from = remember(r, people, whose) { r.pickupsOf(whose).map { it.sourceName(people) }.distinct() }
    val part = remember(r, whose) { r.partOf(whose) }
    val others = if (from.size > 1) " +${from.size - 1}" else ""
    val whole = whose == Whose.All || r.whose == whose
    val words = when {
        !owners -> ""
        !whole -> " \u00b7 ${tr("part of")} ${Fmt.munn(r.kg)}"
        whose != Whose.All || r.whose == Whose.Mine -> ""
        else -> " \u00b7 ${tr(if (r.whose == Whose.Shared) "Partnership" else "Both")}"
    }
    val colour = if (!owners) null else if (whose == Whose.All) r.whose else whose
    ListRow(
        Fmt.munn(part.kg), modifier,
        subtitle = "${tr(from.firstOrNull().orEmpty())}$others$words",
        titleStyle = ts(15, 600, when (colour) { Whose.Mine -> Wy.Primary700; Whose.Shared -> Wy.Warning; else -> Wy.Text }),
        subtitleLines = 2,
        last = last,
        onClick = { router.push(Route.StockInDetail(r.id)) },
        leading = { DayCircle(r.date, colour, month) },
        trailing = {
            if (can(Permission.SeeMoneyTotals)) EndFigure(Fmt.rs(part.cost), if (whole && r.otherCosts > 0) "${tr("Expenses")} ${Fmt.rs(r.otherCosts)}" else null, Wy.Text)
        },
    )
}
