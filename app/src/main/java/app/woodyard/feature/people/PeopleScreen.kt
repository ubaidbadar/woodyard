package app.woodyard.feature.people

import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.data.model.Permission
import app.woodyard.feature.common.balancePermission
import app.woodyard.ui.components.Notice
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.feature.common.balanceLabel
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.BalanceText
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.MoreDestinationNav
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.util.Fmt

/** Filter chips on People. null = everyone. */
private val filters = listOf(null, PersonType.Buyer, PersonType.Labourer)

/** People opens from More; the search and filters remain in the existing shared list. */
@Composable
fun PeopleScreen() {
    val router = LocalRouter.current
    Screen(
        bottom = { MoreDestinationNav() },
        top = {
            TopBar("People") {
                if (can(Permission.EditPeople)) IconButton(WyIcons.Plus, "Add person", { router.push(Route.PersonForm()) }, color = Wy.Text)
            }
        },
    ) { PeopleList() }
}

@Composable
private fun PeopleList() {
    val repo = useRepo()
    var text by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf<PersonType?>(null) }
    // Workshops have their own list (Warehouses tab › Workshops).
    QueryView(useLive { repo.people() }) { all ->
        val access = LocalAccess.current
        val people = access.visible(all.filter { it.type != PersonType.Workshop })
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchBar(text, { text = it }, "Name, phone or city")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                filters.forEach { f ->
                    val count = if (f == null) people.size else people.count { f in it.types }
                    Chip("${f?.plural ?: "All"} $count", type == f, { type = f })
                }
            }
            val shown = people.filter { p ->
                (type == null || type in p.types) &&
                    (text.isBlank() || listOf(p.name, p.phone, p.city).any { it.contains(text.trim(), ignoreCase = true) })
            }
            if (!access.can(Permission.SeeBuyerBalances) || !access.can(Permission.SeeAdvance)) {
                Notice("Money is hidden for you.", "The owner decides who can see balances.", icon = WyIcons.Lock)
            }
            if (shown.isEmpty()) EmptyState(WyIcons.People, "Nobody found", "Try another name, or add this person.")
            else Card { shown.forEachIndexed { i, p -> PersonRow(p, i == shown.lastIndex) } }
        }
    }
}

@Composable
internal fun PersonRow(p: Person, last: Boolean) {
    val router = LocalRouter.current
    ListRow(
        p.name,
        subtitle = "${p.type.label} · ${p.city}",
        last = last,
        onClick = { router.push(Route.Ledger(p.id)) },
        leading = { Avatar(Fmt.initials(p.name), p.type.tone, 42.dp) },
        trailing = { if (can(p.balancePermission)) p.balanceLabel()?.let { (text, color) -> BalanceText(text, color) } },
    )
}
