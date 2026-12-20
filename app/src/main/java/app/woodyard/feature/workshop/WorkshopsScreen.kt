package app.woodyard.feature.workshop

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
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
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.warehouse.PlacesHeader
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.StatCard
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/**
 * Workshops, next to Warehouses in the same tab: totals as white cards, city chips with counts
 * (how many workshops in each city), then one card per workshop. A card opens its ledger.
 */
@Composable
fun WorkshopsScreen() {
    val repo = useRepo()
    TabScreen(MainTab.Warehouses, header = { PlacesHeader(Route.Workshops) }) {
        QueryView(useLive { repo.people() }, loading = { WorkshopsSkeleton() }) { people ->
            WorkshopList(people.filter { it.type == PersonType.Workshop })
        }
    }
}

@Composable
private fun WorkshopList(all: List<Person>) {
    val router = LocalRouter.current
    var city by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = all.filter { city == null || it.city.equals(city, ignoreCase = true) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Workshops", Fmt.num(shown.size.toDouble()), Modifier.weight(1f))
            StatCard("Advance left", Fmt.rs(shown.sumOf { it.balance.coerceAtLeast(0) }), Modifier.weight(1f), Wy.Primary700) {
                router.push(Route.Balances(app.woodyard.navigation.BalanceTab.Advance))
            }
        }
        CityChips(all, city) { city = it }
        if (shown.isEmpty()) EmptyState(WyIcons.People, "No workshop yet", "Add the saw mills and furniture workshops you buy sawdust from.")
        shown.forEach { w -> WorkshopCard(w) { router.push(Route.Ledger(w.id)) } }
        DashedButton(
            "Add workshop", { router.push(Route.WorkshopForm()) }, height = 52.dp, radius = 26.dp,
            icon = WyIcons.Plus, color = Wy.Text, fontSize = 15, weight = 600,
        )
    }
}

/** "All 7", "Faisalabad 3", ... so the owner sees how many workshops each city has. */
@Composable
private fun CityChips(all: List<Person>, city: String?, onCity: (String?) -> Unit) {
    val cities = all.groupBy { it.city.trim() }.filterKeys { it.isNotBlank() }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    if (cities.size < 2) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("All ${all.size}", city == null, { onCity(null) })
        cities.forEach { (name, list) -> Chip("$name ${list.size}", city.equals(name, ignoreCase = true), { onCity(name) }) }
    }
}

@Composable
private fun WorkshopCard(w: Person, onClick: () -> Unit) {
    Card(onClick = onClick, padding = PaddingValues(16.dp), spacing = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (w.photo != null) PhotoThumb(w.photo, Modifier.size(44.dp), CircleShape, 20.dp)
            else IconCircle(WyIcons.People, Tones.Green, 44.dp, 22.dp)
            Column(Modifier.weight(1f)) {
                Text(w.name, style = ts(16, 600), maxLines = 1)
                Text(w.place, style = WyType.Muted, maxLines = 1)
            }
            WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Sawdust price", style = WyType.Muted)
                Text(w.ratePerMunn?.let { "${Fmt.rs(it)} / munn" } ?: "Not set", style = ts(15, 700))
            }
            Column(Modifier.weight(1f)) {
                Text(if (w.balance >= 0) "Advance left" else "To give", style = WyType.Muted)
                Text(Fmt.rs(kotlin.math.abs(w.balance)), style = ts(15, 700, if (w.balance >= 0) Wy.Primary700 else Wy.ToGive))
            }
        }
    }
}

/** Two stat cards, then workshop cards, while the list loads. */
@Composable
private fun WorkshopsSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonStats(2)
        SkeletonList(3, circle = 44.dp)
    }
}
