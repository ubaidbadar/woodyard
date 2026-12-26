package app.woodyard.feature.people

import androidx.compose.ui.Modifier
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.components.PageSearch
import app.woodyard.ui.components.SearchTopBar
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.theme.WySize
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.data.model.Permission
import app.woodyard.feature.common.balancePermission
import app.woodyard.ui.components.Notice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.PaddingValues
import app.woodyard.feature.common.matchingPeople
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.util.Fmt

/** Filter chips on People. null = everyone. */
private val filters = listOf(null, PersonType.Buyer, PersonType.Labourer)

/** People, opened from More: everyone except workshops, with search and filters. */
@Composable
fun PeopleScreen() {
    val router = LocalRouter.current
    val search = rememberPageSearch()
    Screen(
        scroll = false,
        contentPadding = PaddingValues(0.dp),
        top = {
            SearchTopBar("People", search, "Name, phone or city") {
                if (can(Permission.EditPeople)) IconButton(WyIcons.AddPerson, "Add person", { router.push(Route.PersonForm()) }, color = Wy.Text)
            }
        },
    ) { PeopleList(search) }
}

@Composable
private fun PeopleList(search: PageSearch) {
    val repo = useRepo()
    var type by rememberSaveable { mutableStateOf<PersonType?>(null) }
    // Workshops have their own list (Warehouses tab › Workshops).
    QueryView(useLive { repo.people() }) { all ->
        val access = LocalAccess.current
        val people = remember(all, access) { access.visible(all.filter { it.type != PersonType.Workshop }) }
        val selected = type
        val filtered = remember(people, selected) {
            if (selected == null) people else people.filter { selected in it.types }
        }
        val text = search.text
        val shown = remember(filtered, text) { filtered.matchingPeople(text) }
        RecordList(
            shown, { it.id }, WySize.ListPadding, WySize.SectionGap,
            header = {
                PeopleFilters(people, type) { type = it }
                if (!access.can(Permission.SeeBuyerBalances) || !access.can(Permission.SeeAdvance)) {
                    Notice("Money is hidden for you.", "The owner decides who can see balances.", icon = WyIcons.Lock)
                }
            },
            empty = {
                if (people.isEmpty()) EmptyState(WyIcons.People, "No people yet", "Add your labourers, buyers and truck owners.")
                else EmptyState(WyIcons.People, "Nobody found", "Try another name, or add this person.")
            },
        ) { person, last, part -> PersonRow(person, last, part) }
    }
}

@Composable
internal fun PersonRow(p: Person, last: Boolean, modifier: Modifier = Modifier) {
    val router = LocalRouter.current
    ListRow(
        p.name, modifier,
        subtitle = "${p.type.label} · ${p.city}",
        last = last,
        onClick = { router.push(Route.Ledger(p.id)) },
        leading = { Avatar(Fmt.initials(p.name), p.type.tone, 42.dp) },
        trailing = { if (can(p.balancePermission)) p.balanceLabel()?.let { (text, color) -> BalanceText(text, color) } },
    )
}

@Composable
private fun PeopleFilters(people: List<Person>, selected: PersonType?, onSelect: (PersonType?) -> Unit) {
    val counts = remember(people) {
        filters.associateWith { type -> if (type == null) people.size else people.count { type in it.types } }
    }
    // With only one kind of person there is nothing to choose.
    if (selected == null && filters.count { it != null && (counts[it] ?: 0) in 1 until people.size } == 0) return
    ScrollRow {
        filters.forEach { type ->
            Chip("${type?.plural ?: "All"} ${counts[type]}", selected == type, { onSelect(type) })
        }
    }
}
