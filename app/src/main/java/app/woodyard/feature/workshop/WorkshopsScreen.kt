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
import app.woodyard.data.WorkshopCitySummary
import app.woodyard.data.workshopCitySummaries
import app.woodyard.data.useQuery
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.rounded
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.YearMonth

/**
 * Workshops tab (design "Workshops" / "Workshops by city"): search, List | By city, two money cards,
 * then one row per workshop. By city shows how many workshops each city has; a city opens its list.
 */
@Composable
fun WorkshopsScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    var text by rememberSaveable { mutableStateOf("") }
    var byCity by rememberSaveable { mutableStateOf(false) }
    var city by rememberSaveable { mutableStateOf<String?>(null) }
    val access = LocalAccess.current
    TabScreen(
        header = {
            TopBar("Workshops") {
                if (can(Permission.EditPeople)) IconButton(WyIcons.Plus, "Add workshop", { router.push(Route.WorkshopForm()) }, color = Wy.Text)
            }
        },
    ) {
        SearchBar(text, { text = it }, "Workshop name, phone or city")
        SegmentedTabs(listOf(false to "List", true to "By city"), byCity, { byCity = it; city = null }, Modifier.fillMaxWidth())
        QueryView(useLive { repo.people() }, loading = { WorkshopsSkeleton() }) { people ->
            // Staff limited to some cities see only the workshops there.
            val all = remember(people, access) { access.visible(people.filter { it.type == PersonType.Workshop }) }
            val found = remember(all, text) { all.matchingPeople(text) }
            if (byCity) CityList(found, text.isNotBlank()) { city = it; byCity = false }
            else {
                val selected = city
                val shown = remember(found, selected) {
                    if (selected == null) found else found.filter { sameCity(it.city, selected) }
                }
                WorkshopList(shown, city) { city = null }
            }
        }
    }
}

@Composable
private fun WorkshopList(list: List<Person>, city: String?, onClearCity: () -> Unit) {
    val router = LocalRouter.current
    Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        MoneyCards(list)
        if (city != null) Chip("${city.ifBlank { tr("No city") }}  ×", true, onClearCity)
        Text(Fmt.count(list.size, "workshop"), style = WyType.Muted)
        if (list.isEmpty()) EmptyState(WyIcons.Factory, "No workshop yet", "Add the saw mills and furniture workshops you buy sawdust from.")
        else Card { list.forEachIndexed { i, w -> key(w.id) { WorkshopRow(w, i == list.lastIndex) { router.push(Route.WorkshopDetail(w.id)) } } } }
    }
}

/** Advance left with the workshops shown, and what was bought this month (one month summary read). */
@Composable
private fun MoneyCards(list: List<Person>) {
    val repo = useRepo()
    val month = useQuery(YearMonth.now()) { repo.monthReport(YearMonth.now()) }.data
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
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

/** The same compact cards as List, followed by one grouped city list. */
@Composable
private fun CityList(list: List<Person>, searching: Boolean, onCity: (String) -> Unit) {
    val cities = workshopCitySummaries(list)
    val most = cities.maxOfOrNull { it.count } ?: 1
    val cityCount = cities.count { it.name.isNotBlank() }
    Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            MoneyCard("Workshops", Fmt.int(list.size.toLong()), "${tr("in")} $cityCount ${tr(if (cityCount == 1) "city" else "cities")}",
                Modifier.weight(1f).fillMaxHeight(), Wy.Text)
            MoneyCard("Advance left", money(Permission.SeeAdvance, Fmt.rs(cities.sumOf { it.advanceLeft })),
                if (searching) "matching workshops" else "across all cities", Modifier.weight(1f).fillMaxHeight(), Wy.Primary700)
        }
        if (cities.isEmpty()) EmptyState(WyIcons.Pin, "No cities yet", "Each workshop's city shows here with how many you have there.")
        else Card {
            cities.forEachIndexed { i, summary ->
                CityRow(summary, summary.count.toFloat() / most, i == cities.lastIndex) { onCity(summary.name) }
            }
        }
    }
}

@Composable
private fun CityRow(city: WorkshopCitySummary, share: Float, last: Boolean, onClick: () -> Unit) {
    val detail = when {
        !can(Permission.SeeAdvance) -> money(Permission.SeeAdvance, "")
        city.advanceLeft > 0L -> "${tr("Advance left")} ${Fmt.rs(city.advanceLeft)}"
        city.owed > 0L -> "${tr("You owe")} ${Fmt.rs(city.owed)}"
        else -> tr("Settled")
    }
    ListRow(
        city.name.ifBlank { tr("No city") }, last = last, onClick = onClick,
        titleStyle = WyType.Button,
        leading = { IconCircle(WyIcons.Pin, Tones.Green, 44.dp, 20.dp, shape = rounded(12)) },
        subtitleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(detail, style = WyType.Muted)
                ProgressTrack(share, height = 6.dp, trackColor = Wy.LineSoft)
            }
        },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.int(city.count.toLong()), style = ts(24, 800))
                Text(if (city.count == 1) "workshop" else "workshops", style = WyType.Caption)
            }
            WyIcon(WyIcons.ChevronRight, 16.dp, Wy.Icon)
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
