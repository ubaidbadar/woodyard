package app.woodyard.ui.components

import app.woodyard.ui.theme.WyType
import app.woodyard.data.Days
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import app.woodyard.app.tr
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.form.Field
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth

/** Date picker field: shows "19 Dec", opens the date sheet. [coming]: for a day ahead, like a reminder. */
@Composable
fun DateField(field: Field<LocalDate>, modifier: Modifier = Modifier, label: String? = "Date", height: Dp = 48.dp, coming: Boolean = false) {
    LabeledField(label, modifier, field.error, required = field.required) {
        Overlay(trigger = { PickButton(Fmt.shortDate(field.value), it.show, height = height, centered = true) }) { tools ->
            DateSheet(field.value, field.onChange, tools.hide, coming)
        }
    }
}

/** The day in the top bar, "24 Dec": usually today, so it is only a word there. A tap opens the calendar. */
@Composable
fun TopBarDate(field: Field<LocalDate>) {
    val day = field.value
    Overlay(trigger = { PickText(Fmt.shortDate(day), "Date", it.show) }) { tools ->
        DateSheet(day, field.onChange, tools.hide)
    }
}

/**
 * Three near days are one tap; the calendar has the rest. Choosing a day closes the sheet.
 * Money and stock are written down for today or a day gone by; with [coming] it is today or a day ahead.
 */
@Composable
fun DateSheet(selected: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit, coming: Boolean = false, today: LocalDate = LocalDate.now()) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    val pick = { day: LocalDate -> onPick(day); onClose() }
    val near = if (coming) listOf(today.plusDays(1) to "Tomorrow", today.plusDays(3) to "In 3 days", today.plusDays(7) to "In 1 week")
    else listOf(today to "Today", today.minusDays(1) to "Yesterday", today.minusDays(2) to "2 days ago")
    Sheet("Choose date", onClose) {
        SegmentedTabs(near, selected, pick, Modifier.fillMaxWidth())
        Calendar(month, { month = it }, today, coming) { day, allowed -> DayCell(day, day == selected, today, allowed, onPick = pick) }
    }
}

/**
 * The days a page or a paper is about. A tap on a day is that day alone, a second tap makes it from-to; the tabs hold
 * the usual ones, all in one line. Nothing changes under the sheet until [button] is tapped.
 */
@Composable
fun DaysSheet(
    days: Days, onPick: (Days) -> Unit, onClose: () -> Unit,
    /** Also offers every day there is. */
    all: Boolean = false,
    /** Days with something on them get a dot. */
    marked: Set<LocalDate> = emptySet(),
    button: (Days) -> String = { "Show" },
    today: LocalDate = LocalDate.now(),
) {
    var chosen by remember { mutableStateOf(days) }
    var month by remember { mutableStateOf(YearMonth.from(days.to)) }
    /** The first tap is made; the next one is the other end. */
    var half by remember { mutableStateOf(false) }
    val usual = listOfNotNull(
        Days.today(today) to "Today", Days.week(today) to "Week", Days.month(today) to "Month", Days.lastMonth(today) to "Last month",
        (Days.all(today) to "All").takeIf { all },
    )
    Sheet("Choose dates", onClose) {
        SegmentedTabs(usual, chosen, { chosen = it; month = YearMonth.from(it.to); half = false }, Modifier.fillMaxWidth(), fontSize = 13, fit = true)
        Calendar(month, { month = it }, today) { day, allowed ->
            DayCell(day, day == chosen.from || day == chosen.to, today, allowed, chosen, day in marked) {
                chosen = if (half) Days.between(chosen.from, it) else Days(it, it)
                half = !half
            }
        }
        Text(if (marked.isEmpty()) "Tap one day, or a first and last day." else "Tap one day, or a first and last day. Dots show stock.", style = WyType.Muted)
        SubmitButton(button(chosen), { onPick(chosen); onClose() })
    }
}

/**
 * One month of days between arrows; the month's name opens all twelve months, with arrows for the year. There is always
 * room for six weeks, so the arrows never move. Days that cannot be chosen are grey, and the arrow that would lead to them stops.
 */
@Composable
private fun Calendar(month: YearMonth, onMonth: (YearMonth) -> Unit, today: LocalDate, coming: Boolean = false, day: @Composable (LocalDate, allowed: Boolean) -> Unit) {
    var choosingMonth by remember { mutableStateOf(false) }
    val thisMonth = YearMonth.from(today)
    val atEnd = if (choosingMonth) month.year == today.year else month == thisMonth
    // A year away may land on a month that cannot be chosen.
    fun turn(to: YearMonth) = onMonth(if (coming) maxOf(to, thisMonth) else minOf(to, thisMonth))
    TurnRow(
        if (choosingMonth) "Previous year" else "Previous month", if (choosingMonth) "Next year" else "Next month",
        !coming || !atEnd, coming || !atEnd, { turn(if (choosingMonth) month.plusYears(it) else month.plusMonths(it)) },
        Modifier.fillMaxWidth().padding(top = 8.dp), Wy.LineSoft,
    ) {
        Row(
            Modifier.height(44.dp).clip(CircleShape).press { choosingMonth = !choosingMonth }.padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (choosingMonth) month.year.toString() else tr(Fmt.month(month)) + " " + month.year, style = ts(17, 700))
            if (!choosingMonth) WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted)
        }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 308.dp)) {
        if (choosingMonth) MonthPicker(month.year, month, { if (coming) it >= thisMonth else it <= thisMonth }) { onMonth(it); choosingMonth = false }
        else MonthDays(month) { day(it, if (coming) it >= today else it <= today) }
    }
}

private const val WEEKS = 6

@Composable
private fun MonthDays(month: YearMonth, day: @Composable (LocalDate) -> Unit) {
    val lead = month.atDay(1).dayOfWeek.value - 1
    Column {
        Row(Modifier.lineBelow(Wy.Line).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach {
                Text(it, Modifier.weight(1f), style = ts(13, 600, Wy.Muted), textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        Column(Modifier.padding(top = 8.dp)) {
            repeat(WEEKS) { week ->
                Row {
                    repeat(7) { i ->
                        val n = week * 7 + i - lead + 1
                        Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                            if (n in 1..month.lengthOfMonth()) day(month.atDay(n))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Solid green = chosen, green ring = today, grey = cannot be chosen. Between the first and the last of [range] runs a soft
 * green band, and a [marked] day has a dot. The whole square takes the tap.
 */
@Composable
private fun DayCell(
    day: LocalDate, on: Boolean, today: LocalDate, allowed: Boolean, range: Days? = null, marked: Boolean = false, onPick: (LocalDate) -> Unit,
) {
    val band = if (range == null || range.from == range.to || day !in range) null else (day != range.from) to (day != range.to)
    val soft = Wy.Primary100
    val dot = if (on) Color.White else Wy.Primary
    Box(
        Modifier.fillMaxSize().press(enabled = allowed) { onPick(day) }.semantics { this.selected = on }
            .drawBehind { if (band != null) dayBand(soft, before = band.first, after = band.second) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(if (on) Wy.Primary else Color.Transparent)
                .border(1.5.dp, if (day == today && !on) Wy.Primary else Color.Transparent, CircleShape)
                .drawBehind { if (marked) drawCircle(dot, 2.5.dp.toPx(), Offset(size.width / 2, size.height - 6.dp.toPx())) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = ts(16, if (allowed) 600 else 500, when { on -> Color.White; !allowed -> Wy.Faint; day == today -> Wy.Primary700; else -> Wy.Text }),
            )
        }
    }
}

/** The band behind a day: over the half that leads to the day [before] it, the half [after] it, or both. */
private fun DrawScope.dayBand(color: Color, before: Boolean, after: Boolean) {
    val height = 40.dp.toPx()
    val rtl = layoutDirection == LayoutDirection.Rtl
    val left = if (if (rtl) after else before) 0f else size.width / 2
    val right = if (if (rtl) before else after) size.width else size.width / 2
    drawRect(color, Offset(left, (size.height - height) / 2), Size(right - left, height))
}

/** The twelve months of [year], for going far in two taps. */
@Composable
private fun MonthPicker(year: Int, selected: YearMonth, allowed: (YearMonth) -> Boolean, onPick: (YearMonth) -> Unit) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        (1..12).map { YearMonth.of(year, it) }.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                row.forEach { m ->
                    val on = m == selected
                    val open = allowed(m)
                    Box(
                        Modifier.weight(1f).height(56.dp).clip(CircleShape)
                            .background(if (on) Wy.Primary else Wy.Card)
                            .border(1.dp, when { on -> Wy.Primary; !open -> Wy.Line; else -> Wy.Border }, CircleShape)
                            .press(enabled = open) { onPick(m) }
                            .semantics { this.selected = on },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(Fmt.monthShort(m), style = ts(15, 600, when { on -> Color.White; !open -> Wy.Faint; else -> Wy.Label }))
                    }
                }
            }
        }
    }
}
