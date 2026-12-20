package app.woodyard.feature.workshop

import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.data.model.Permission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

/**
 * One workshop (design "Workshop"): who, advance left and used, Stock in / Advance / Call / Edit,
 * its usual rate, and the last few ledger lines with a link to the full ledger.
 */
@Composable
fun WorkshopDetailScreen(workshopId: String) {
    val repo = useRepo()
    TabScreen(MainTab.Workshops, header = { TopBar("Workshop") }) {
        QueryView(useLive(workshopId) { repo.person(workshopId) }, loading = { SkeletonStats(4) }) { w ->
            if (w == null) return@QueryView EmptyState(WyIcons.Factory, "Workshop not found", "It may have been removed.")
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Header(w)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Big("Advance left", money(Permission.SeeAdvance, Fmt.rs(kotlin.math.abs(w.balance)).let { if (w.balance < 0) "−$it" else it }), "Given ${money(Permission.SeeAdvance, Fmt.rs(w.advanceGiven))}", Modifier.weight(1f), if (w.balance >= 0) Wy.Primary700 else Wy.MoneyOut)
                    Big("Used in bills", money(Permission.SeeAdvance, Fmt.rs(w.advanceUsed)), "from the advance", Modifier.weight(1f), Wy.Text)
                }
                Actions(w)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Small("Usual rate", money(Permission.SeeRates, w.ratePerMunn?.let { Fmt.rs(it) } ?: "Not set"), Modifier.weight(1f))
                    Small("City", w.city, Modifier.weight(1f))
                    Small(if (w.balance >= 0) "To take back" else "You owe", money(Permission.SeeAdvance, Fmt.rs(kotlin.math.abs(w.balance))), Modifier.weight(1f))
                }
                Recent(w.id)
            }
        }
    }
}

@Composable
private fun Header(w: Person) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(Fmt.initials(w.name), Tones.Workshop, 52.dp, 18)
        Column(Modifier.weight(1f)) {
            Text(w.name, style = ts(20, 800))
            Text(listOf("Workshop", w.place, w.phone).filter { it.isNotBlank() }.joinToString(" · "), style = WyType.Muted)
        }
    }
}

@Composable
private fun Big(label: String, value: String, note: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color) {
    Card(modifier, padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, style = ts(13, 500, Wy.Label))
        Text(value, Modifier.padding(top = 2.dp), style = ts(22, 800, color))
        Text(note, style = WyType.Muted)
    }
}

@Composable
private fun Small(label: String, value: String, modifier: Modifier) {
    Card(modifier, padding = PaddingValues(12.dp)) {
        Text(label, style = WyType.Muted, maxLines = 1)
        Text(value, style = ts(16, 700), maxLines = 1)
    }
}

/** Stock in (this workshop already chosen), Advance, Call, Edit. */
@Composable
private fun Actions(w: Person) {
    val router = LocalRouter.current
    val uri = LocalUriHandler.current
    val number = w.phone.filter { it.isDigit() || it == '+' }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (can(Permission.AddStockIn)) Tile("Stock in", WyIcons.StockIn, Modifier.weight(1f)) { router.push(Route.StockIn(workshopId = w.id)) }
        if (can(Permission.AddMoney)) Tile("Advance", WyIcons.Cash, Modifier.weight(1f)) { router.push(Route.GiveAdvance(w.id)) }
        Tile("Call", WyIcons.Phone, Modifier.weight(1f)) { if (number.isNotEmpty()) runCatching { uri.openUri("tel:$number") } }
        if (can(Permission.EditPeople)) Tile("Edit", WyIcons.Edit, Modifier.weight(1f)) { router.push(Route.WorkshopForm(w.id)) }
    }
}

@Composable
private fun Tile(label: String, icon: WyIconPath, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.softShadow(rounded(20)).background(Wy.Card, rounded(20)).press(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WyIcon(icon, 22.dp, Wy.Text)
        Text(label, style = ts(13, 600))
    }
}

/** Last three ledger lines; "Full ledger" opens all of them. */
@Composable
private fun Recent(workshopId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Recent", Modifier.weight(1f), style = ts(16, 700))
        Text("Full ledger ›", Modifier.press { router.push(Route.Ledger(workshopId)) }.padding(vertical = 8.dp), style = ts(14, 700, Wy.Primary700))
    }
    QueryView(useLive(workshopId) { repo.ledger(workshopId) }, loading = { SkeletonList(3) }) { lines ->
        val shown = lines.take(3)
        if (shown.isEmpty()) EmptyState(WyIcons.History, "Nothing yet", "Advances and stock in from this workshop show here.")
        else Card {
            shown.forEachIndexed { i, l ->
                ListRow(
                    l.title,
                    subtitle = listOf(if (l.date == LocalDate.now()) "Today" else Fmt.dayMonth(l.date), l.detail).filter { it.isNotBlank() }.joinToString(" · "),
                    last = i == shown.lastIndex,
                    leading = { WyIcon(if (l.change < 0) WyIcons.StockIn else WyIcons.Cash, 22.dp, Wy.Label) },
                    trailing = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.signedRs(l.change), style = ts(14, 700, if (l.change >= 0) Wy.MoneyIn else Wy.MoneyOut))
                            Text("left ${money(Permission.SeeAdvance, Fmt.rs(l.balanceAfter))}", style = WyType.Muted)
                        }
                    },
                )
            }
        }
    }
}
