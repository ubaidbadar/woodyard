package app.woodyard.feature.records

import androidx.compose.ui.text.style.TextAlign
import app.woodyard.ui.components.RoundArrow
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.theme.WyType
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import app.woodyard.ui.components.GlassBox
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

/** Day book: one day's cash and every entry, with arrows for other days. The search box looks through the entries of all days. */
@Composable
fun DayBookScreen() {
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val router = LocalRouter.current
    val repo = useRepo()
    val entries = useLive(day) { repo.entries(day) }
    Screen(
        top = {
            TopBar("Day book") { DayBookShareButton(day) }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        DayEntries(day, entries) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundArrow("Previous day", forward = false, background = Wy.Card) { day = day.minusDays(1) }
                Text(Fmt.dayTitle(day), Modifier.weight(1f), style = ts(16, 600), textAlign = TextAlign.Center)
                RoundArrow("Next day", forward = true, enabled = day < LocalDate.now(), background = Wy.Card) { day = day.plusDays(1) }
            }
            CashBanner(day)
        }
    }
}

@Composable
private fun CashBanner(day: LocalDate) {
    val repo = useRepo()
    val cash = useLive(day) { repo.cashDay(day) }.data ?: return SkeletonBanner()
    BannerCard(spacing = 0.dp) {
        Row {
            Text("Opening cash", Modifier.weight(1f), style = WyType.BannerLabel)
            Text("Closing cash", style = WyType.BannerLabel)
        }
        Row {
            Text(Fmt.rsMinus(cash.opening), Modifier.weight(1f), style = ts(24, 800, Color.White, letterSpacing = (-0.01).em))
            Text(Fmt.rsMinus(cash.closing), style = ts(24, 800, Color.White, letterSpacing = (-0.01).em))
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassBox("Money in", Fmt.rs(cash.moneyIn), Modifier.weight(1f))
            GlassBox("Money out", Fmt.rs(cash.moneyOut), Modifier.weight(1f))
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
private fun DayEntries(day: LocalDate, ofDay: Query<List<Entry>>, header: @Composable () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val finding = text.isNotBlank()
    val entries = if (finding) found(text) else ofDay
    var method by rememberSaveable { mutableStateOf<PayMethod?>(null) }
    val all = entries.data.orEmpty()
    val payment = method.takeUnless { finding }
    val list = remember(all, payment) {
        if (payment == null) all else all.filter { it.detail.contains(payment.label, ignoreCase = true) }
    }
    RecordList(
        list, { it.id }, PaddingValues(16.dp), 16.dp,
        header = {
            SearchBar(text, { text = it }, "Name, truck, amount", bordered = false)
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
    ) { entry, last -> EntryRow(entry, last, showDay = finding) }
}

/** Said once under a list of entries, for those who may change them. */
@Composable
internal fun TapToChange() {
    if (can(Permission.EditOld)) Text("Tap an entry to change or cancel it.", Modifier.padding(start = 2.dp), style = WyType.Muted)
}

/** One entry as in the day book. A tap opens a stock in, or a payment to be changed, and asks "Cancel this entry?" for anything else. */
@Composable
internal fun EntryRow(e: Entry, last: Boolean, showDay: Boolean = false) {
    val router = LocalRouter.current
    val (icon, tone) = e.kind.visual()
    val cancelled = e.status == EntryStatus.Cancelled
    val mayEdit = can(Permission.EditOld)
    ListRow(
        e.title,
        subtitle = listOf(
            if (showDay) Fmt.dayMonth(e.date) else e.time,
            // A stock in names the city, workshops and labourers, so keep all of it.
            if (e.kind == EntryKind.StockIn) e.detail else e.detail.substringAfterLast(" · "),
        ).filter { it.isNotBlank() }.joinToString(" · "),
        last = last,
        titleLines = 2, titleStyle = ts(14, 600, if (cancelled) Wy.Icon else Wy.Text).let { if (cancelled) it.copy(textDecoration = TextDecoration.LineThrough) else it },
        onClick = {
            when {
                cancelled -> Unit
                e.kind == EntryKind.StockIn -> router.push(Route.StockInDetail(e.id))
                mayEdit -> router.push(if (e.isPayment) Route.EditPayment(e.id) else Route.CancelEntry(e.id))
            }
        },
        leading = { IconCircle(icon, tone, 40.dp) },
        trailing = {
            if (e.amount != 0L) Text(
                Fmt.sign(e.amount > 0) + Fmt.rs(e.amount),
                style = ts(14, 700, if (cancelled) Wy.Icon else if (e.amount > 0) Wy.MoneyIn else Wy.MoneyOut),
            )
        },
    )
}
