package app.woodyard.feature.workshop

import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.data.model.Permission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.data.useQuery
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.TabHeader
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
        MainTab.Workshops,
        header = {
            TabHeader("Workshops") {
                if (can(Permission.EditPeople)) IconButton(WyIcons.Plus, "Add workshop", { router.push(Route.WorkshopForm()) }, color = Wy.Text)
            }
        },
    ) {
        SearchBar(text, { text = it }, "Workshop name, phone or city")
        SegmentedTabs(listOf(false to "List", true to "By city"), byCity, { byCity = it }, Modifier.fillMaxWidth(), height = 48.dp)
        QueryView(useLive { repo.people() }, loading = { WorkshopsSkeleton() }) { people ->
            // Staff limited to some cities see only the workshops there.
            val all = access.visible(people.filter { it.type == PersonType.Workshop })
            val found = all.filter { w ->
                text.isBlank() || listOf(w.name, w.phone, w.city).any { it.contains(text.trim(), ignoreCase = true) }
            }
            if (byCity) CityList(found) { city = it; byCity = false }
            else WorkshopList(found.filter { city == null || it.city.equals(city, ignoreCase = true) }, city) { city = null }
        }
    }
}

@Composable
private fun WorkshopList(list: List<Person>, city: String?, onClearCity: () -> Unit) {
    val router = LocalRouter.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MoneyCards(list)
        if (city != null) Chip("$city  ×", true, onClearCity)
        Text(Fmt.count(list.size, "workshop"), style = WyType.Muted)
        if (list.isEmpty()) EmptyState(WyIcons.Factory, "No workshop yet", "Add the saw mills and furniture workshops you buy sawdust from.")
        else Card { list.forEachIndexed { i, w -> WorkshopRow(w, i == list.lastIndex) { router.push(Route.WorkshopDetail(w.id)) } } }
    }
}

/** Advance left with the workshops shown, and what was bought this month (one month summary read). */
@Composable
private fun MoneyCards(list: List<Person>) {
    val repo = useRepo()
    val month = useQuery(YearMonth.now()) { repo.monthReport(YearMonth.now()) }.data
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MoneyCard("Advance left", money(Permission.SeeAdvance, Fmt.rs(list.sumOf { it.balance.coerceAtLeast(0) })), "with ${Fmt.count(list.size, "workshop")}", Modifier.weight(1f), Wy.Primary700)
        MoneyCard("Bills this month", money(Permission.SeeMoneyTotals, month?.let { Fmt.rs(it.bought) } ?: "…"), "sawdust bought", Modifier.weight(1f), Wy.Text)
    }
}

@Composable
private fun MoneyCard(label: String, value: String, note: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color) {
    Card(modifier, padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, style = ts(13, 500, Wy.Label))
        Text(value, Modifier.padding(top = 2.dp), style = ts(20, 800, color))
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
                Text(if (w.balance >= 0) "Advance left" else "You owe", style = ts(13, 400, Wy.Muted))
                Text(money(Permission.SeeAdvance, Fmt.rs(kotlin.math.abs(w.balance))), style = ts(15, 700, if (w.balance >= 0) Wy.Primary700 else Wy.MoneyOut))
            }
        },
    )
}

/** "Workshops in 5 cities", then one card per city: count, a bar for its share, advance left there. */
@Composable
private fun CityList(list: List<Person>, onCity: (String) -> Unit) {
    val cities = list.groupBy { it.city.trim() }.filterKeys { it.isNotBlank() }.toList().sortedByDescending { it.second.size }
    val most = cities.maxOfOrNull { it.second.size } ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            Text("Workshops in ${Fmt.count(cities.size, "city", "cities")}", style = ts(13, 600, Wy.Label))
            Text(
                buildAnnotatedString {
                    append("${list.size} ")
                    withStyle(SpanStyle(fontSize = 15.sp, fontWeight = ts(15, 500).fontWeight)) { append(if (list.size == 1) "workshop" else "workshops") }
                },
                style = ts(24, 800),
            )
            Text("Advance left ${money(Permission.SeeMoneyTotals, Fmt.rs(list.sumOf { it.balance.coerceAtLeast(0) }))}", style = WyType.Muted)
        }
        if (cities.isEmpty()) EmptyState(WyIcons.Pin, "No cities yet", "Each workshop's city shows here with how many you have there.")
        cities.forEach { (name, inCity) -> CityCard(name, inCity, inCity.size.toFloat() / most) { onCity(name) } }
    }
}

@Composable
private fun CityCard(name: String, list: List<Person>, share: Float, onClick: () -> Unit) {
    Card(onClick = onClick, padding = PaddingValues(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconCircle(WyIcons.Pin, Tones.Green, 44.dp, 20.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = ts(16, 600))
                    Text("${list.size}", style = ts(20, 800), textAlign = TextAlign.End)
                }
                Box(Modifier.fillMaxWidth().height(8.dp).clip(Pill).background(Wy.Line)) {
                    Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(Wy.Primary))
                }
                Text("Advance left ${money(Permission.SeeMoneyTotals, Fmt.rs(list.sumOf { it.balance.coerceAtLeast(0) }))}", style = WyType.Muted)
            }
            WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon)
        }
    }
}

/** Money cards, then rows, while the list loads. */
@Composable
private fun WorkshopsSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonStats(2)
        SkeletonList(4, circle = 42.dp)
    }
}
