package app.woodyard.feature.workshop

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.components.SearchTopBar
import app.woodyard.ui.components.SubmitTop
import app.woodyard.ui.components.WrapRow
import app.woodyard.ui.components.StatCard
import app.woodyard.ui.components.EqualCards
import kotlin.math.abs
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.theme.WySize
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.data.model.Permission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.woodyard.feature.common.matchingPeople
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.data.workshopCitySummaries
import app.woodyard.data.useQuery
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.YearMonth
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.woodyard.data.BalanceFilter
import app.woodyard.data.WorkshopSort
import app.woodyard.data.inCities
import app.woodyard.data.matches
import app.woodyard.data.ordered
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.press
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet

/**
 * Workshops tab (design "Workshops: quick filters"): balance chips with a filter icon beside them,
 * two money cards, then one row per workshop. The sheet adds city (one or more) and the order.
 */
@Composable
fun WorkshopsScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val search = rememberPageSearch()
    var balance by rememberSaveable { mutableStateOf(BalanceFilter.All) }
    var sort by rememberSaveable { mutableStateOf(WorkshopSort.Name) }
    // ArrayList so the list survives rotation (a plain listOf is not saveable).
    var cities by rememberSaveable { mutableStateOf<List<String>>(ArrayList()) }
    val access = LocalAccess.current
    Screen(
        top = {
            SearchTopBar("Workshops", search, "Workshop name, phone or city") {
                if (can(Permission.EditPeople)) IconButton(WyIcons.Plus, "Add workshop", { router.push(Route.WorkshopForm()) }, color = Wy.Text)
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        QueryView(useLive { repo.people() }, Modifier.padding(horizontal = WySize.Gutter), loading = { WorkshopsSkeleton() }) { people ->
            // Staff limited to some cities see only the workshops there.
            val all = remember(people, access) { access.visible(people.filter { it.type == PersonType.Workshop }) }
            val text = search.text
            val found = remember(all, text) { all.matchingPeople(text) }
            val byBalance = remember(found, balance) { found.filter { it.matches(balance) } }
            val shown = remember(byBalance, cities, sort) { byBalance.inCities(cities).ordered(sort) }
            RecordList(
                shown, { it.id }, WySize.ListPadding, WySize.SectionGap,
                header = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        BalanceChips(balance, Modifier.weight(1f)) { balance = it }
                        FilterButton(cities.size) { close ->
                            FilterSheet(
                                byBalance, cities, sort, shown.size, onCities = { cities = ArrayList(it) }, onSort = { sort = it },
                                onReset = { cities = ArrayList(); sort = WorkshopSort.Name }, onClose = close,
                            )
                        }
                    }
                    MoneyCards(shown, balance)
                    if (cities.isNotEmpty()) WrapRow {
                        workshopCitySummaries(all).filter { it.id in cities }.forEach { c -> Chip("${c.name}  ×", true, { cities = ArrayList(cities - c.id) }) }
                    }
                    Text(Fmt.count(shown.size, "workshop"), style = WyType.Muted)
                },
                empty = {
                    if (text.isNotBlank() || balance != BalanceFilter.All || cities.isNotEmpty())
                        EmptyState(WyIcons.Search, "No workshop matches", "Try another filter or clear them.", action = "Clear filters", onAction = {
                            search.hide(); balance = BalanceFilter.All; cities = ArrayList(); sort = WorkshopSort.Name
                        })
                    else EmptyState(WyIcons.Factory, "No workshop yet", "Add the saw mills and furniture workshops you buy sawdust from.")
                },
            ) { w, last, part -> WorkshopRow(w, last, part) { router.push(Route.WorkshopDetail(w.id)) } }
        }
    }
}

/** All | Advance left | You owe | Settled: the main way to find who still has an advance or is owed. */
@Composable
private fun BalanceChips(selected: BalanceFilter, modifier: Modifier, onSelect: (BalanceFilter) -> Unit) {
    ScrollRow(modifier) {
        BalanceFilter.entries.forEach { f -> Chip(f.label, selected == f, { onSelect(f) }) }
    }
}

/** Round icon button beside the chips; the green number is how many city filters are on. */
@Composable
private fun FilterButton(active: Int, sheet: @Composable (close: () -> Unit) -> Unit) {
    Overlay(trigger = { tools ->
        val on = active > 0
        Box(Modifier.size(40.dp).press(onClick = tools.show).semantics { role = Role.Button; contentDescription = "Filters" }) {
            WyIcon(
                WyIcons.Filter, 20.dp, if (on) Wy.Primary700 else Wy.Label,
                modifier = Modifier.fillMaxSize().background(Wy.Card, CircleShape).border(1.dp, if (on) Wy.Primary else Wy.Border, CircleShape).wrapContentSize(),
            )
            if (on) Text(
                active.toString(),
                Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(18.dp).background(Wy.Primary, CircleShape).wrapContentSize(),
                style = ts(11, 700, Color.White),
            )
        }
    }) { tools -> sheet(tools.hide) }
}

/** City (one or more, with counts for the balance chosen) and Sort by. Changes apply at once. */
@Composable
private fun FilterSheet(
    base: List<Person>,
    cities: List<String>,
    sort: WorkshopSort,
    matching: Int,
    onCities: (List<String>) -> Unit,
    onSort: (WorkshopSort) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    val counts = remember(base) { workshopCitySummaries(base).filter { it.name.isNotBlank() } }
    Sheet("Filters", onClose, gap = 16.dp, maxHeight = 640.dp) {
        if (counts.size > 1) FilterGroup("City", "Choose one or more") {
            counts.forEach { c ->
                val on = c.id in cities
                Chip("${c.name}  ${c.count}", on, { onCities(if (on) cities - c.id else cities + c.id) })
            }
        }
        FilterGroup("Sort by", "Choose one") {
            WorkshopSort.entries.forEach { s -> Chip(s.label, sort == s, { onSort(s) }) }
        }
        Row(SubmitTop.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton("Reset", onReset, padding = 22.dp)
            PrimaryButton("Show ${Fmt.count(matching, "workshop")}", onClose, Modifier.weight(1f), size = ButtonSize.Block)
        }
    }
}

@Composable
private fun FilterGroup(title: String, hint: String, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(title, style = WyType.BodyStrong)
            Text(hint, style = WyType.Muted)
        }
        WrapRow(content = chips)
    }
}

/** Advance left with the workshops shown, and what was bought this month (one month summary read). */
@Composable
private fun MoneyCards(list: List<Person>, balance: BalanceFilter) {
    val repo = useRepo()
    val month = useQuery(YearMonth.now()) { repo.monthReport(YearMonth.now()) }.data
    EqualCards { half ->
        if (balance == BalanceFilter.YouOwe)
            StatCard("You owe", money(Permission.SeeAdvance, Fmt.rs(list.sumOf { (-it.balance).coerceAtLeast(0) })), half, Wy.MoneyOut, note = "to ${Fmt.count(list.size, "workshop")}", size = 24)
        else
            StatCard("Advance left", money(Permission.SeeAdvance, Fmt.rs(list.sumOf { it.balance.coerceAtLeast(0) })), half, Wy.Primary700, note = "with ${Fmt.count(list.size, "workshop")}", size = 24)
        StatCard("Bills this month", money(Permission.SeeMoneyTotals, month?.let { Fmt.rs(it.bought) } ?: "…"), half, Wy.Text, note = "sawdust bought", size = 24)
    }
}

/** Initials, name, city · last activity; on the right what is left of the advance, or what you owe. */
@Composable
internal fun WorkshopRow(w: Person, last: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ListRow(
        w.name, modifier,
        subtitle = listOf(w.city, w.lastActivity).filter { it.isNotBlank() }.joinToString(" · "),
        last = last,
        onClick = onClick,
        leading = { Avatar(Fmt.initials(w.name), Tones.Workshop, 42.dp) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(if (w.balance >= 0) "Advance left" else "You owe", style = WyType.Muted)
                Text(money(Permission.SeeAdvance, Fmt.rs(abs(w.balance))), style = ts(15, 700, if (w.balance >= 0) Wy.Primary700 else Wy.MoneyOut))
            }
        },
    )
}

/** Money cards, then rows, while the list loads. */
@Composable
private fun WorkshopsSkeleton() {
    Column(Modifier.padding(WySize.ListPadding), verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        SkeletonStats(2)
        SkeletonList(4, circle = 42.dp)
    }
}
