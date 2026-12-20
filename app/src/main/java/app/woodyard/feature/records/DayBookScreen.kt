package app.woodyard.feature.records

import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.PayMethod
import app.woodyard.data.useLive
import app.woodyard.feature.common.visual
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TabHeader
import app.woodyard.ui.components.BottomNav
import app.woodyard.ui.components.MainTab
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
    val share: () -> Unit = { uri.openUri("https://wa.me/?text=" + java.net.URLEncoder.encode("Day book ${dayTitle.format(day)}", "UTF-8")) }
    Screen(
        top = {
            if (router.root == Route.DayBook) TabHeader("Day book") {
                IconButton(WyIcons.Share, "Share day book", share, iconSize = 20.dp)
            } else TopBar("Day book") {
                IconButton(WyIcons.Share, "Share day book", share, iconSize = 20.dp)
            }
        },
        bottom = { BottomNav(MainTab.Entries) },
        contentPadding = PaddingValues(16.dp),
        spacing = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(WyIcons.Back, "Previous day", { day = day.minusDays(1) }, Modifier.clip(CircleShape).background(Wy.Card), Wy.Text, 20.dp)
            Text(dayTitle.format(day), Modifier.weight(1f), style = ts(16, 600), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(
                WyIcons.Back, "Next day", { if (day < LocalDate.now()) day = day.plusDays(1) },
                Modifier.rotate(180f).clip(CircleShape).background(Wy.Card), Wy.Text, 20.dp,
            )
        }
        CashBanner(day)
        DayEntries(day)
    }
}

@Composable
private fun CashBanner(day: LocalDate) {
    val repo = useRepo()
    val cash = useLive(day) { repo.cashDay(day) }.data ?: return SkeletonBanner()
    BannerCard(spacing = 0.dp) {
        Row {
            Text("Opening cash", Modifier.weight(1f), style = ts(13, 400, Wy.OnBanner))
            Text("Closing cash", style = ts(13, 400, Wy.OnBanner))
        }
        Row {
            Text(Fmt.rsMinus(cash.opening), Modifier.weight(1f), style = ts(24, 800, Color.White, letterSpacing = (-0.01).em))
            Text(Fmt.rsMinus(cash.closing), style = ts(24, 800, Color.White, letterSpacing = (-0.01).em))
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Glass("Money in", Fmt.rs(cash.moneyIn), Modifier.weight(1f))
            Glass("Money out", Fmt.rs(cash.moneyOut), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Glass(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(rounded(14)).background(Color.White.copy(alpha = .2f))
            .border(1.dp, Color.White.copy(alpha = .35f), rounded(14)).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = ts(13, 400, Wy.OnBanner))
        Text(value, style = ts(16, 700, Color.White))
    }
}

/** Entries of the day, filtered by how they were paid. The chip state stays in here. */
@Composable
private fun DayEntries(day: LocalDate) {
    val repo = useRepo()
    var method by rememberSaveable { mutableStateOf<PayMethod?>(null) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("All", method == null, { method = null })
        listOf(PayMethod.Cash, PayMethod.Bank, PayMethod.JazzCash).forEach { m -> Chip(m.label, method == m, { method = m }) }
    }
    QueryView(useLive(day) { repo.entries(day) }) { all ->
        val list = all.filter { method == null || it.detail.contains(method!!.label, ignoreCase = true) }
        if (list.isEmpty()) EmptyState(WyIcons.Slip, "No entries", "Nothing was added on this day.")
        else Card { list.forEachIndexed { i, e -> EntryRow(e, i == list.lastIndex) } }
    }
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
        subtitle = listOf(if (showDay) Fmt.dayMonth(e.date) else e.time, e.detail.substringAfterLast(" · ")).filter { it.isNotBlank() }.joinToString(" · "),
        last = last,
        titleStyle = ts(14, 600, if (cancelled) Wy.Icon else Wy.Text).let { if (cancelled) it.copy(textDecoration = TextDecoration.LineThrough) else it },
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
