package app.woodyard.ui.components

import app.woodyard.app.tr
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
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
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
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
import java.time.format.TextStyle
import java.util.Locale

/** Date picker field: shows "19 Dec", opens the date sheet. */
@Composable
fun DateField(
    field: Field<LocalDate>,
    modifier: Modifier = Modifier,
    label: String? = "Date",
    height: Dp = 56.dp,
    centered: Boolean = true,
) {
    LabeledField(label, modifier, field.error, required = field.required) {
        Overlay(trigger = { PickButton(Fmt.dayMonth(field.value), it.show, height = height, centered = centered) }) { tools ->
            DateSheet(field.value, field.onChange, tools.hide)
        }
    }
}

/**
 * Today, Yesterday and 2 days ago are one tap; the arrows change the month, and the month's name opens all
 * twelve months with arrows for the year. There is always room for six weeks, so the arrows never move.
 * Choosing a day closes the sheet. Days that have not come yet are grey.
 */
@Composable
fun DateSheet(selected: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit, today: LocalDate = LocalDate.now()) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    var choosingMonth by remember { mutableStateOf(false) }
    val thisMonth = YearMonth.from(today)
    val pick = { day: LocalDate -> onPick(day); onClose() }
    Sheet("Choose date", onClose) {
        ChipRow(listOf(today to "Today", today.minusDays(1) to "Yesterday", today.minusDays(2) to "2 days ago"), selected, pick)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CalendarArrow(WyIcons.Back, if (choosingMonth) "Previous year" else "Previous month") {
                month = if (choosingMonth) month.minusYears(1) else month.minusMonths(1)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.height(44.dp).clip(CircleShape).press { choosingMonth = !choosingMonth }.padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (choosingMonth) month.year.toString() else tr(month.name(TextStyle.FULL)) + " " + month.year, style = ts(17, 700))
                    if (!choosingMonth) WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted)
                }
            }
            CalendarArrow(
                WyIcons.ChevronRight, if (choosingMonth) "Next year" else "Next month",
                enabled = if (choosingMonth) month.year < today.year else month < thisMonth,
            ) {
                // A year ahead may land on a month that has not come yet.
                month = if (choosingMonth) minOf(month.plusYears(1), thisMonth) else month.plusMonths(1)
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 308.dp)) {
            if (choosingMonth) MonthPicker(month.year, YearMonth.from(selected), thisMonth) { month = it; choosingMonth = false }
            else MonthDays(month, selected, today, pick)
        }
    }
}

private fun YearMonth.name(style: TextStyle) = this.month.getDisplayName(style, Locale.ENGLISH)

/** Round button that turns the calendar one month or year. */
@Composable
private fun CalendarArrow(icon: WyIconPath, name: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Wy.LineSoft).press(enabled, onClick)
            .semantics { role = Role.Button; contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { WyIcon(icon, 22.dp, if (enabled) Wy.Text else Wy.Border, 2.2f) }
}

private const val WEEKS = 6

@Composable
private fun MonthDays(month: YearMonth, selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val lead = month.atDay(1).dayOfWeek.value - 1
    Column {
        Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach {
                Text(it, Modifier.weight(1f), style = ts(13, 600, Wy.Muted), textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Wy.Line))
        Column(Modifier.padding(top = 8.dp)) {
            repeat(WEEKS) { week ->
                Row {
                    repeat(7) { i ->
                        val n = week * 7 + i - lead + 1
                        Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                            if (n in 1..month.lengthOfMonth()) DayCell(month.atDay(n), selected, today, onPick)
                        }
                    }
                }
            }
        }
    }
}

/** Solid green = chosen, green ring = today, grey = not here yet. The whole square takes the tap. */
@Composable
private fun DayCell(day: LocalDate, selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val on = day == selected
    val future = day > today
    Box(
        Modifier.fillMaxSize().press(enabled = !future) { onPick(day) }.semantics { this.selected = on },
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
                style = ts(16, if (future) 500 else 600, when { on -> Color.White; future -> Wy.Faint; day == today -> Wy.Primary700; else -> Wy.Text }),
            )
        }
    }
}

/** The twelve months of [year], for going far back in two taps. */
@Composable
private fun MonthPicker(year: Int, selected: YearMonth, thisMonth: YearMonth, onPick: (YearMonth) -> Unit) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        (1..12).map { YearMonth.of(year, it) }.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                row.forEach { m ->
                    val on = m == selected
                    val future = m > thisMonth
                    Box(
                        Modifier.weight(1f).height(56.dp).clip(CircleShape)
                            .background(if (on) Wy.Primary else Wy.Card)
                            .border(1.dp, when { on -> Wy.Primary; future -> Wy.Line; else -> Wy.Border }, CircleShape)
                            .press(enabled = !future) { onPick(m) }
                            .semantics { this.selected = on },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(m.name(TextStyle.SHORT), style = ts(15, 600, when { on -> Color.White; future -> Wy.Faint; else -> Wy.Label }))
                    }
                }
            }
        }
    }
}
