package app.woodyard.feature.stockin

import java.time.LocalDate
import app.woodyard.data.costPerMunn
import app.woodyard.data.Query
import app.woodyard.data.Days
import app.woodyard.ui.overlay.Overlay
import androidx.compose.ui.Alignment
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
import app.woodyard.ui.components.DaysSheet
import app.woodyard.ui.components.PickText
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.woodyard.ui.components.SkeletonSummary
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
import androidx.compose.ui.unit.em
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
    val found = remember(all, days, byId, name) { if (finding) all.about(name, byId) else all.filter { it.date in days } }
    // Someone collects with you, or did: then it matters whose each one is.
    val owners = can(Permission.SeeProfit) && (people.any { it.partnerRole == PartnerRole.Collect } || found.any { it.whose != Whose.Mine })
    var chosen by rememberSaveable { mutableStateOf(Whose.All) }
    val tabs = owners && !finding && found.isNotEmpty()
    val whose = if (tabs) chosen else Whose.All
    val shown = remember(found, whose) { found.filter { it.pickupsOf(whose).isNotEmpty() } }
    // The day alone says enough while all are of the month on top. Not when they are of several, or found by a name on any day.
    val month = finding || remember(shown) { shown.distinctBy { YearMonth.from(it.date) }.size > 1 }
    RecordList(
        shown, { it.id }, WySize.ScreenPadding, WySize.SectionGap,
        header = { if (!finding && all.isNotEmpty()) StockTotals(found, owners) },
        empty = {
            QueryView(stock, loading = {
                Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
                    SkeletonSummary()
                    SkeletonList(4)
                }
            }) {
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

/** "Sawdust Rs 101,550 · Expenses Rs 9,700" in one text, so it goes to a second line by itself when it is long. Nothing is said of what was not paid. */
@Composable
private fun CostLine(list: List<StockInRecord>, modifier: Modifier) {
    val parts = listOf("Sawdust" to list.sumOf { it.sawdust }, "Wages" to list.sumOf { it.wagesTotal }, "Expenses" to list.sumOf { it.otherCosts }).filter { it.second > 0 }
    Text(
        buildAnnotatedString {
            parts.forEachIndexed { i, (label, amount) ->
                if (i > 0) append(" \u00b7 ")
                append(tr(label) + " ")
                withStyle(SpanStyle(color = Wy.Text, fontWeight = FontWeight.SemiBold)) { append(Fmt.rs(amount)) }
            }
        },
        modifier.fillMaxWidth(), style = WyType.Muted,
    )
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

/**
 * The day it came, in the colour of whose it is: green yours, amber shared, half and half when some of it is each. With [month] its
 * name is under the day.
 */
@Composable
private fun DayCircle(date: LocalDate, whose: Whose?, month: Boolean) {
    val (day, name) = Fmt.dayMonth(date).split(' ')
    val start = if (whose == Whose.Shared) Tones.Workshop else Tones.Green
    val end = if (whose == Whose.All) Tones.Workshop else start
    val colour = if (whose == Whose.All) Wy.Text else start.fg
    Column(
        Modifier.size(40.dp).clip(CircleShape).drawBehind {
            drawRect(start.bg)
            drawRect(end.bg, Offset(size.width / 2, 0f), Size(size.width / 2, size.height))
        },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(day, style = ts(if (month) 14 else 16, 700, colour, lineHeight = 1.1.em))
        if (month) Text(name, style = ts(10, 600, colour, lineHeight = 1.1.em))
    }
}
