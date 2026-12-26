package app.woodyard.feature.workshop

import app.woodyard.data.WorkshopCitySummary
import androidx.compose.ui.draw.clip
import app.woodyard.ui.components.pick
import app.woodyard.ui.overlay.choices
import app.woodyard.ui.overlay.MenuItem
import app.woodyard.ui.overlay.MenuGroup
import app.woodyard.ui.overlay.DropDown
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.PaddingValues
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.components.SearchTopBar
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
import app.woodyard.ui.components.press

/**
 * Balance chips with the order beside them, two money cards, then one row per workshop. With workshops in more than one
 * city the rows say which, and the menu of the order also chooses cities.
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
                if (can(Permission.EditPeople)) IconButton(WyIcons.AddPerson, "Add workshop", { router.push(Route.WorkshopForm()) }, color = Wy.Text)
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
            val shown = remember(found, balance, cities, sort) { found.filter { it.matches(balance) }.inCities(cities).ordered(sort) }
            // Its city says something only when there is another one.
            val towns = remember(all) { workshopCitySummaries(all).filter { it.name.isNotBlank() } }
            RecordList(
                shown, { it.id }, WySize.ListPadding, WySize.SectionGap,
                header = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        BalanceChips(balance, Modifier.weight(1f)) { balance = it }
                        SortMenu(sort, { sort = it }, towns, cities) { cities = ArrayList(it) }
                    }
                    MoneyCards(shown, balance)
                    if (cities.isNotEmpty()) WrapRow {
                        towns.filter { it.id in cities }.forEach { c -> Chip("${c.name}  ×", true, { cities = ArrayList(cities - c.id) }) }
                    }
                },
                empty = {
                    if (text.isNotBlank() || balance != BalanceFilter.All || cities.isNotEmpty())
                        EmptyState(WyIcons.Search, "No workshop matches", "Try another filter or clear them.", action = "Clear filters", onAction = {
                            search.hide(); balance = BalanceFilter.All; cities = ArrayList(); sort = WorkshopSort.Name
                        })
                    else EmptyState(WyIcons.Factory, "No workshop yet", "Add the saw mills and furniture workshops you buy sawdust from.")
                },
            ) { w, last, part -> WorkshopRow(w, last, towns.size > 1, part) { router.push(Route.WorkshopDetail(w.id)) } }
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

/** The order of the list, and its cities when there are more than one. Dark green while the list is not simply by name. */
@Composable
private fun SortMenu(sort: WorkshopSort, onSort: (WorkshopSort) -> Unit, towns: List<WorkshopCitySummary>, cities: List<String>, onCities: (List<String>) -> Unit) {
    val on = sort != WorkshopSort.Name || cities.isNotEmpty()
    DropDown("Sort by", {
        listOfNotNull(
            choices("Sort by", WorkshopSort.entries.map { it to it.label }, sort, onSort),
            MenuGroup("City", towns.map { c ->
                MenuItem("${c.name} ${c.count}", on = c.id in cities, stays = true) { onCities(if (c.id in cities) cities - c.id else cities + c.id) }
            }).takeIf { towns.size > 1 },
        )
    }) { open ->
        WyIcon(
            WyIcons.Sort, 20.dp, if (on) Color.White else Wy.Label,
            modifier = Modifier.size(40.dp).clip(CircleShape).pick(on, CircleShape).press(onClick = open)
                .semantics { role = Role.Button; contentDescription = "Sort by" }.wrapContentSize(),
        )
    }
}

/** Advance left with the workshops shown, and what was bought this month (one month summary read). */
@Composable
private fun MoneyCards(list: List<Person>, balance: BalanceFilter) {
    val repo = useRepo()
    val month = useQuery(YearMonth.now()) { repo.monthReport(YearMonth.now()) }.data
    EqualCards { half ->
        if (balance == BalanceFilter.YouOwe)
            StatCard("You owe", money(Permission.SeeAdvance, Fmt.rs(list.sumOf { (-it.balance).coerceAtLeast(0) })), half, Wy.MoneyOut, note = "to ${Fmt.count(list.count { it.balance < 0 }, "workshop")}", size = 24)
        else
            StatCard("Advance left", money(Permission.SeeAdvance, Fmt.rs(list.sumOf { it.balance.coerceAtLeast(0) })), half, Wy.Primary700, note = "with ${Fmt.count(list.count { it.balance > 0 }, "workshop")}", size = 24)
        StatCard("Bills this month", money(Permission.SeeMoneyTotals, month?.let { Fmt.rs(it.bought) } ?: "…"), half, Wy.Text, note = "sawdust bought", size = 24)
    }
}

/** Initials and name, with the city when they differ; on the right what is left of the advance, or what you owe. */
@Composable
private fun WorkshopRow(w: Person, last: Boolean, showCity: Boolean, modifier: Modifier, onClick: () -> Unit) {
    ListRow(
        w.name, modifier,
        subtitle = w.city.takeIf { showCity },
        last = last,
        onClick = onClick,
        leading = { Avatar(Fmt.initials(w.name), Tones.Workshop, 42.dp) },
        trailing = { Standing(w.balance) },
    )
}

/** Green is an advance, as the card above the list says; only what you owe needs a word with it. */
@Composable
private fun Standing(balance: Long) {
    if (balance == 0L) return Text("Settled", style = WyType.Muted)
    val amount = money(Permission.SeeAdvance, Fmt.rs(abs(balance)))
    if (balance > 0) return Text(amount, style = ts(15, 700, Wy.Primary700))
    Column(horizontalAlignment = Alignment.End) {
        Text("You owe", style = WyType.Muted)
        Text(amount, style = ts(15, 700, Wy.MoneyOut))
    }
}

/** Money cards, then rows, while the list loads. */
@Composable
private fun WorkshopsSkeleton() {
    Column(Modifier.padding(WySize.ListPadding), verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        SkeletonStats(2)
        SkeletonList(4, circle = 42.dp)
    }
}
