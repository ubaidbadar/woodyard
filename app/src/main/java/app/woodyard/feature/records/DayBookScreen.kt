package app.woodyard.feature.records

import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.components.ListScreen
import app.woodyard.ui.components.TurnRow
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.Figure
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SummaryCard
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.components.PageSearch
import app.woodyard.ui.components.SearchTopBar
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.theme.WyType
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.isPayment
import app.woodyard.data.matching
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.PayMethod
import app.woodyard.data.Query
import app.woodyard.data.useLive
import app.woodyard.feature.common.visual
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

/** Day book: one day's cash and every entry, with arrows for other days. The search looks through the entries of all days. */
@Composable
fun DayBookScreen() {
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val repo = useRepo()
    val search = rememberPageSearch()
    val entries = useLive(day) { repo.entries(day) }
    ListScreen(
        top = {
            SearchTopBar("Day book", search, "Name, truck, amount") { DayBookShareButton(day) }
        },
    ) {
        DayEntries(search, entries) {
            TurnRow("Previous day", "Next day", true, day < LocalDate.now(), { day = day.plusDays(it) }) { Text(Fmt.dayTitle(day), style = ts(16, 600)) }
            CashCard(day)
        }
    }
}

@Composable
private fun CashCard(day: LocalDate) {
    val repo = useRepo()
    val cash = useLive(day) { repo.cashDay(day) }.data ?: return SkeletonSummary(figures = 3)
    SummaryCard("Closing cash", Fmt.rsMinus(cash.closing)) {
        Row(Modifier.lineAbove(gap = WySize.SectionGap), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Opening cash", Fmt.rsMinus(cash.opening), Modifier.weight(1f))
            Figure("Money in", Fmt.rs(cash.moneyIn), Modifier.weight(1f), color = Wy.MoneyIn)
            Figure("Money out", Fmt.rs(cash.moneyOut), Modifier.weight(1f), color = Wy.MoneyOut)
        }
    }
}

/** Entries of all days that match [text]. Kept apart, so nothing is read before something is typed. */
@Composable
private fun found(text: String): Query<List<Entry>> {
    val repo = useRepo()
    val all = useLive { repo.allEntries() }
    val people = useLive { repo.people() }.data
    val match = remember(all.data, people, text) { if (people == null) null else all.data?.matching(text, people) }
    return Query(match == null && all.error == null, all.error, match, all.refetch)
}

/** Entries of the day, filtered by how they were paid; or, while something is typed, what was found. The state of both stays in here. */
@Composable
private fun DayEntries(search: PageSearch, ofDay: Query<List<Entry>>, header: @Composable () -> Unit) {
    val text = search.text
    val finding = text.isNotBlank()
    val entries = if (finding) found(text) else ofDay
    var method by rememberSaveable { mutableStateOf<PayMethod?>(null) }
    val all = entries.data.orEmpty()
    val payment = method.takeUnless { finding }
    val list = remember(all, payment) {
        if (payment == null) all else all.filter { it.detail.contains(payment.label, ignoreCase = true) }
    }
    RecordList(
        list, { it.id },
        header = {
            if (!finding) {
                header()
                val used = listOf(PayMethod.Cash, PayMethod.Bank, PayMethod.JazzCash).filter { m -> all.any { it.detail.contains(m.label, ignoreCase = true) } }
                if (used.size > 1 || method != null) ScrollRow {
                    Chip("All", method == null, { method = null })
                    used.forEach { m ->
                        Chip(m.label, method == m, { method = m })
                    }
                }
            }
        },
        empty = {
            QueryView(entries) {
                if (finding) EmptyState(WyIcons.Search, "Nothing found", "Try a name, a truck number or an amount.")
                else EmptyState(WyIcons.Slip, "No entries", "Nothing was added on this day.")
            }
        },
        footer = { TapToChange() },
    ) { entry, last, part -> EntryRow(entry, last, part, showDay = finding) }
}

/** Said once under a list of entries, for those who may change them. */
@Composable
internal fun TapToChange() {
    if (can(Permission.EditOld)) Text("Tap an entry to change or cancel it.", Modifier.padding(start = 2.dp), style = WyType.Muted)
}

/** One entry, the same in every list. Without its own [onClick] a tap opens a stock in, or a payment to be changed, and asks "Cancel this entry?" for anything else. */
@Composable
internal fun EntryRow(e: Entry, last: Boolean, modifier: Modifier = Modifier, showDay: Boolean = false, onClick: (() -> Unit)? = null) {
    val router = LocalRouter.current
    val (icon, tone) = e.kind.visual()
    val cancelled = e.status == EntryStatus.Cancelled
    val mayEdit = can(Permission.EditOld)
    ListRow(
        e.title, modifier,
        subtitle = listOf(
            if (showDay) Fmt.dayMonth(e.date) else e.time,
            // A stock in names the city, workshops and labourers, so keep all of it.
            if (e.kind == EntryKind.StockIn) e.detail else e.detail.substringAfterLast(" · "),
        ).filter { it.isNotBlank() }.joinToString(" · "),
        // The rest is on its own page, a tap away.
        subtitleLines = 2,
        last = last,
        titleLines = 2, cancelled = cancelled,
        onClick = onClick ?: {
            when {
                cancelled -> Unit
                e.kind == EntryKind.StockIn -> router.push(Route.StockInDetail(e.id))
                mayEdit -> router.push(if (e.isPayment) Route.EditPayment(e.id) else Route.CancelEntry(e.id))
            }
        },
        leading = { IconCircle(icon, tone) },
        trailing = {
            if (e.amount != 0L) Text(
                Fmt.sign(e.amount > 0) + Fmt.rs(e.amount),
                style = ts(14, 700, if (cancelled) Wy.Icon else if (e.amount > 0) Wy.MoneyIn else Wy.MoneyOut),
            )
        },
    )
}
