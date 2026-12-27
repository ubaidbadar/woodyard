package app.woodyard.feature.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.useRepo
import app.woodyard.data.Days
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.Permission
import app.woodyard.data.useLive
import app.woodyard.feature.stockin.DayCircle
import app.woodyard.feature.stockin.ListDays
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SearchTopBar
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SummaryCard
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** The expenses of the chosen days, newest first. A tap asks to cancel a wrong one. */
@Composable
fun ExpenseListScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val search = rememberPageSearch()
    val entries = useLive { repo.allEntries() }
    val all = remember(entries.data) { entries.data.orEmpty().filter { it.kind == EntryKind.Expense && it.status != EntryStatus.Cancelled } }
    var chosen by rememberSaveable { mutableStateOf<Days?>(null) }
    // Until some are chosen: this month, or the newest that has any.
    val days = chosen ?: remember(all) { Days.wholeMonth(all.maxOfOrNull { YearMonth.from(it.date) } ?: YearMonth.now(), LocalDate.now()) }
    val words = search.text.trim()
    val shown = remember(all, days, words) {
        all.filter { if (words.isEmpty()) it.date in days else it.title.contains(words, true) || it.detail.contains(words, true) }.sortedByDescending { it.date }
    }
    // The day alone says enough while all are of the month on top.
    val month = words.isNotEmpty() || remember(shown) { shown.distinctBy { YearMonth.from(it.date) }.size > 1 }
    Screen(
        top = {
            SearchTopBar("Expenses", search, "Search expenses", before = { ListDays(days, all.map { it.date }, "expense", "expenses") { chosen = it } }) {
                if (can(Permission.AddExpenses)) IconButton(WyIcons.Plus, "Add expense", { router.push(Route.Expense) }, color = Wy.Text)
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        RecordList(
            shown, { it.id }, WySize.ScreenPadding, WySize.SectionGap,
            header = { if (shown.isNotEmpty()) SummaryCard("Total expenses", money(Permission.SeeMoneyTotals, Fmt.rs(shown.sumOf { abs(it.amount) }))) },
            empty = {
                QueryView(entries, loading = { Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) { SkeletonSummary(figures = 0); SkeletonList(4) } }) {
                    when {
                        words.isNotEmpty() -> EmptyState(WyIcons.Search, "Nothing found", "Try another name.")
                        all.isEmpty() -> EmptyState(WyIcons.Receipt, "No expenses yet", "Every expense you save shows here.")
                        else -> EmptyState(WyIcons.Receipt, "Nothing here", "Tap the date at the top to choose other days.")
                    }
                }
            },
            footer = { if (can(Permission.EditOld)) Text("Tap an expense to cancel it.", style = WyType.Muted) },
        ) { e, last, part -> ExpenseRow(e, month, last, part) }
    }
}

@Composable
private fun ExpenseRow(e: Entry, month: Boolean, last: Boolean, modifier: Modifier) {
    val router = LocalRouter.current
    ListRow(
        e.title, modifier, subtitle = e.detail, last = last, titleLines = 2, subtitleLines = 2,
        onClick = if (can(Permission.EditOld)) ({ router.push(Route.CancelEntry(e.id)) }) else null,
        leading = { DayCircle(e.date, null, month) },
        trailing = { Text(Fmt.rs(e.amount), style = ts(14, 700)) },
    )
}
