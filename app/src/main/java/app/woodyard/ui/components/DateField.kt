package app.woodyard.ui.components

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
 * Three near days are one tap; the arrows change the month, and the month's name opens all twelve months with
 * arrows for the year. There is always room for six weeks, so the arrows never move. Choosing a day closes the sheet.
 * Money and stock are written down for today or a day gone by; with [coming] it is today or a day ahead.
 * The days on the other side are grey, and the arrow that would lead to them stops.
 */
@Composable
fun DateSheet(selected: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit, coming: Boolean = false, today: LocalDate = LocalDate.now()) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    var choosingMonth by remember { mutableStateOf(false) }
    val thisMonth = YearMonth.from(today)
    val pick = { day: LocalDate -> onPick(day); onClose() }
    fun turn(by: Long) {
        val next = if (choosingMonth) month.plusYears(by) else month.plusMonths(by)
        // A year away may land on a month that cannot be chosen.
        month = if (coming) maxOf(next, thisMonth) else minOf(next, thisMonth)
    }
    val atEnd = if (choosingMonth) month.year == today.year else month == thisMonth
    val near = if (coming) listOf(today.plusDays(1) to "Tomorrow", today.plusDays(3) to "In 3 days", today.plusDays(7) to "In 1 week")
    else listOf(today to "Today", today.minusDays(1) to "Yesterday", today.minusDays(2) to "2 days ago")
    Sheet("Choose date", onClose) {
        ChipRow(near, selected, pick)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundArrow(if (choosingMonth) "Previous year" else "Previous month", forward = false, enabled = !coming || !atEnd) { turn(-1) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.height(44.dp).clip(CircleShape).press { choosingMonth = !choosingMonth }.padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (choosingMonth) month.year.toString() else tr(Fmt.month(month)) + " " + month.year, style = ts(17, 700))
                    if (!choosingMonth) WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted)
                }
            }
            RoundArrow(if (choosingMonth) "Next year" else "Next month", forward = true, enabled = coming || !atEnd) { turn(1) }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 308.dp)) {
            if (choosingMonth) MonthPicker(month.year, YearMonth.from(selected), { if (coming) it >= thisMonth else it <= thisMonth }) { month = it; choosingMonth = false }
            else MonthDays(month, selected, today, { if (coming) it >= today else it <= today }, pick)
        }
    }
}

private const val WEEKS = 6

@Composable
private fun MonthDays(month: YearMonth, selected: LocalDate, today: LocalDate, allowed: (LocalDate) -> Boolean, onPick: (LocalDate) -> Unit) {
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
                            if (n in 1..month.lengthOfMonth()) month.atDay(n).let { DayCell(it, selected, today, allowed(it), onPick) }
                        }
                    }
                }
            }
        }
    }
}

/** Solid green = chosen, green ring = today, grey = cannot be chosen. The whole square takes the tap. */
@Composable
private fun DayCell(day: LocalDate, selected: LocalDate, today: LocalDate, allowed: Boolean, onPick: (LocalDate) -> Unit) {
    val on = day == selected
    Box(
        Modifier.fillMaxSize().press(enabled = allowed) { onPick(day) }.semantics { this.selected = on },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(if (on) Wy.Primary else Color.Transparent)
                .border(1.5.dp, if (day == today && !on) Wy.Primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = ts(16, if (allowed) 600 else 500, when { on -> Color.White; !allowed -> Wy.Faint; day == today -> Wy.Primary700; else -> Wy.Text }),
            )
        }
    }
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
