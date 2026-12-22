package app.woodyard.feature.records

import app.woodyard.ui.theme.WyType
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import app.woodyard.ui.components.GlassBox
import androidx.compose.runtime.remember
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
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
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.rounded
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayTitle = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.ENGLISH)

/** Day book: one day's cash and every entry, with arrows for other days. */
@Composable
fun DayBookScreen() {
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val uri = LocalUriHandler.current
    val router = LocalRouter.current
    val repo = useRepo()
    val entries = useLive(day) { repo.entries(day) }
    // Stock and trucks only, no money: the text goes to people outside the business.
    val share: () -> Unit = {
        val text = dayBookShareText(dayTitle.format(day), entries.data.orEmpty())
        uri.openUri("https://wa.me/?text=" + java.net.URLEncoder.encode(text, "UTF-8"))
    }
    Screen(
        top = {
            TopBar("Day book") {
                IconButton(WyIcons.Share, "Share day book", share, iconSize = 20.dp)
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        DayEntries(day, entries) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(WyIcons.Back, "Previous day", { day = day.minusDays(1) }, Modifier.clip(CircleShape).background(Wy.Card), Wy.Text, 20.dp)
                Text(dayTitle.format(day), Modifier.weight(1f), style = ts(16, 600), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(
                    WyIcons.Back, "Next day", { if (day < LocalDate.now()) day = day.plusDays(1) },
                    Modifier.rotate(180f).clip(CircleShape).background(Wy.Card), Wy.Text, 20.dp,
                )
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

/** Entries of the day, filtered by how they were paid. The chip state stays in here. */
@Composable
private fun DayEntries(day: LocalDate, entries: Query<List<Entry>>, header: @Composable () -> Unit) {
    var method by rememberSaveable { mutableStateOf<PayMethod?>(null) }
    val all = entries.data.orEmpty()
    val payment = method
    val list = remember(all, payment) {
        if (payment == null) all else all.filter { it.detail.contains(payment.label, ignoreCase = true) }
    }
    RecordList(
        list, { it.id }, PaddingValues(16.dp), 16.dp,
        header = {
            header()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("All", method == null, { method = null })
                listOf(PayMethod.Cash, PayMethod.Bank, PayMethod.JazzCash).forEach { m ->
                    Chip(m.label, method == m, { method = m })
                }
            }
        },
        empty = {
            QueryView(entries) { EmptyState(WyIcons.Slip, "No entries", "Nothing was added on this day.") }
        },
    ) { entry, last -> EntryRow(entry, last) }
}

/** One entry as in the day book. Tapping it opens "Cancel this entry?". */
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
        onClick = { if (!cancelled && mayEdit) router.push(Route.CancelEntry(e.id)) },
        leading = { IconCircle(icon, tone, 40.dp) },
        trailing = {
            if (e.amount != 0L) Text(
                (if (e.amount > 0) "+" else "−") + Fmt.rs(e.amount),
                style = ts(14, 700, if (cancelled) Wy.Icon else if (e.amount > 0) Wy.MoneyIn else Wy.MoneyOut),
            )
        },
    )
}
