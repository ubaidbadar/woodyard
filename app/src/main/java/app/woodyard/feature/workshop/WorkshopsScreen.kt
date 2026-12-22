package app.woodyard.feature.workshop

import app.woodyard.ui.theme.WySize
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.data.model.Permission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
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
import app.woodyard.data.sameCity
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
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TabScreen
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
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
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.press
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet

/**
 * Workshops tab (design "Workshops: quick filters"): search with a filter icon beside it, balance chips,
 * two money cards, then one row per workshop. The sheet adds city (one or more) and the order.
 */
@Composable
fun WorkshopsScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    var text by rememberSaveable { mutableStateOf("") }
    var balance by rememberSaveable { mutableStateOf(BalanceFilter.All) }
    var sort by rememberSaveable { mutableStateOf(WorkshopSort.Name) }
    // ArrayList so the list survives rotation (a plain listOf is not saveable).
    var cities by rememberSaveable { mutableStateOf<List<String>>(ArrayList()) }
    val access = LocalAccess.current
    TabScreen(
        header = {
            TopBar("Workshops") {
                if (can(Permission.EditPeople)) IconButton(WyIcons.Plus, "Add workshop", { router.push(Route.WorkshopForm()) }, color = Wy.Text)
            }
        },
    ) {
        QueryView(useLive { repo.people() }, loading = { WorkshopsSkeleton() }) { people ->
            // Staff limited to some cities see only the workshops there.
            val all = remember(people, access) { access.visible(people.filter { it.type == PersonType.Workshop }) }
            val found = remember(all, text) { all.matchingPeople(text) }
            val byBalance = remember(found, balance) { found.filter { it.matches(balance) } }
            val shown = remember(byBalance, cities, sort) { byBalance.inCities(cities).ordered(sort) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchBar(text, { text = it }, "Workshop name, phone or city", Modifier.weight(1f))
                FilterSheetButton(cities.size, byBalance, cities, sort, shown.size, { cities = ArrayList(it) }, { sort = it }) {
                    cities = ArrayList()
                    sort = WorkshopSort.Name
                }
            }
            BalanceChips(balance) { balance = it }
            WorkshopList(shown, balance, cities, anyFilter = text.isNotBlank() || balance != BalanceFilter.All || cities.isNotEmpty(),
                onRemoveCity = { c -> cities = ArrayList(cities - c) },
                onClear = { text = ""; balance = BalanceFilter.All; cities = ArrayList(); sort = WorkshopSort.Name })
        }
    }
}

/** All | Advance left | You owe | Settled: the main way to find who still has an advance or is owed. */
@Composable
private fun BalanceChips(selected: BalanceFilter, onSelect: (BalanceFilter) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BalanceFilter.entries.forEach { f -> Chip(f.label, selected == f, { onSelect(f) }) }
    }
}

/** Round icon button beside the search bar; the green number is how many city filters are on. */
@Composable
private fun FilterSheetButton(
    active: Int,
    base: List<Person>,
    cities: List<String>,
    sort: WorkshopSort,
    matching: Int,
    onCities: (List<String>) -> Unit,
    onSort: (WorkshopSort) -> Unit,
    onReset: () -> Unit,
) {
    Overlay(trigger = { tools ->
        Box(
            Modifier
                .size(48.dp)
                .background(Wy.Card, CircleShape)
                .border(1.dp, if (active > 0) Wy.Primary else Wy.BarBorder, CircleShape)
                .clip(CircleShape)
                .press(onClick = tools.show)
                .semantics { role = Role.Button; contentDescription = "Filters" },
            contentAlignment = Alignment.Center,
        ) {
            WyIcon(WyIcons.Filter, 22.dp, if (active > 0) Wy.Primary700 else Wy.Label)
            if (active > 0) Box(
                Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).size(20.dp).background(Wy.Primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(active.toString(), style = ts(12, 700, Color.White)) }
        }
    }) { tools ->
        FilterSheet(base, cities, sort, matching, onCities, onSort, onReset, tools.hide)
    }
}

/** City (one or more, with counts for the balance chosen) and Sort by. Changes apply at once. */
@OptIn(ExperimentalLayoutApi::class)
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
        if (counts.isNotEmpty()) FilterGroup("City", "Choose one or more") {
            counts.forEach { c ->
                val on = cities.any { sameCity(it, c.name) }
                Chip("${c.name}  ${c.count}", on, { onCities(if (on) cities.filterNot { sameCity(it, c.name) } else cities + c.name) })
            }
        }
        FilterGroup("Sort by", "Choose one") {
            WorkshopSort.entries.forEach { s -> Chip(s.label, sort == s, { onSort(s) }) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton("Reset", onReset, padding = 22.dp)
            PrimaryButton("Show ${Fmt.count(matching, "workshop")}", onClose, Modifier.weight(1f), size = ButtonSize.Block)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(title: String, hint: String, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(title, style = WyType.BodyStrong)
            Text(hint, style = WyType.Muted)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkshopList(
    list: List<Person>,
    balance: BalanceFilter,
    cities: List<String>,
    anyFilter: Boolean,
    onRemoveCity: (String) -> Unit,
    onClear: () -> Unit,
) {
    val router = LocalRouter.current
    Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        MoneyCards(list, balance)
        if (cities.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cities.forEach { c -> Chip("$c  ×", true, { onRemoveCity(c) }) }
        }
        Text(Fmt.count(list.size, "workshop"), style = WyType.Muted)
        when {
            list.isNotEmpty() ->
                Card { list.forEachIndexed { i, w -> key(w.id) { WorkshopRow(w, i == list.lastIndex) { router.push(Route.WorkshopDetail(w.id)) } } } }
            anyFilter -> EmptyState(WyIcons.Search, "No workshop matches", "Try another filter or clear them.", action = "Clear filters", onAction = onClear)
            else -> EmptyState(WyIcons.Factory, "No workshop yet", "Add the saw mills and furniture workshops you buy sawdust from.")
        }
    }
}

/** Advance left with the workshops shown, and what was bought this month (one month summary read). */
@Composable
private fun MoneyCards(list: List<Person>, balance: BalanceFilter) {
    val repo = useRepo()
    val month = useQuery(YearMonth.now()) { repo.monthReport(YearMonth.now()) }.data
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        if (balance == BalanceFilter.YouOwe)
            MoneyCard("You owe", money(Permission.SeeAdvance, Fmt.rs(list.sumOf { (-it.balance).coerceAtLeast(0) })), "to ${Fmt.count(list.size, "workshop")}", Modifier.weight(1f).fillMaxHeight(), Wy.MoneyOut)
        else
            MoneyCard("Advance left", money(Permission.SeeAdvance, Fmt.rs(list.sumOf { it.balance.coerceAtLeast(0) })), "with ${Fmt.count(list.size, "workshop")}", Modifier.weight(1f).fillMaxHeight(), Wy.Primary700)
        MoneyCard("Bills this month", money(Permission.SeeMoneyTotals, month?.let { Fmt.rs(it.bought) } ?: "…"), "sawdust bought", Modifier.weight(1f).fillMaxHeight(), Wy.Text)
    }
}

@Composable
private fun MoneyCard(label: String, value: String, note: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color) {
    Card(modifier, padding = WySize.PagePadding) {
        Text(label, style = ts(13, 500, Wy.Label))
        Text(value, Modifier.padding(top = 2.dp), style = ts(24, 800, color))
        Text(note, style = WyType.Muted)
    }
}

/** Initials, name, city · last activity; on the right what is left of the advance, or what you owe. */
@Composable
internal fun WorkshopRow(w: Person, last: Boolean, onClick: () -> Unit) {
    ListRow(
        w.name,
        subtitle = listOf(w.city, w.lastActivity).filter { it.isNotBlank() }.joinToString(" · "),
        last = last,
        onClick = onClick,
        leading = { Avatar(Fmt.initials(w.name), Tones.Workshop, 42.dp) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(if (w.balance >= 0) "Advance left" else "You owe", style = WyType.Muted)
                Text(money(Permission.SeeAdvance, Fmt.rs(kotlin.math.abs(w.balance))), style = ts(15, 700, if (w.balance >= 0) Wy.Primary700 else Wy.MoneyOut))
            }
        },
    )
}

/** Money cards, then rows, while the list loads. */
@Composable
private fun WorkshopsSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        SkeletonStats(2)
        SkeletonList(4, circle = 42.dp)
    }
}
