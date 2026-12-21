package app.woodyard.ui.components

import app.woodyard.ui.theme.WyType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

/** "Today, Yesterday, 2 days ago are one tap. The calendar is only for older days. Future days are grey." */
@Composable
fun DateSheet(selected: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit, today: LocalDate = LocalDate.now()) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    Sheet("Choose date", onClose) {
        ChipRow(
            listOf(today to "Today", today.minusDays(1) to "Yesterday", today.minusDays(2) to "2 days ago"),
            selected,
            { onPick(it); onClose() },
        )
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", Modifier.press { month = month.minusMonths(1) }.padding(end = 10.dp), style = ts(18, 700))
            Text(Fmt.monthYear(month), Modifier.weight(1f), style = WyType.Button)
            Text("Future days are grey", style = WyType.Muted)
            if (month < YearMonth.from(today)) Text("›", Modifier.press { month = month.plusMonths(1) }.padding(start = 10.dp), style = ts(18, 700))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach {
                Text(it, Modifier.weight(1f), style = ts(12, 700, Wy.Muted), textAlign = TextAlign.Center)
            }
        }
        MonthGrid(month, selected, today) { onPick(it); onClose() }
        PrimaryButton("Done", onClose, Modifier.fillMaxWidth(), ButtonSize.Block)
    }
}

@Composable
private fun MonthGrid(month: YearMonth, selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val lead = month.atDay(1).dayOfWeek.value - 1
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                (0 until 7).forEach { i ->
                    val day = week.getOrNull(i)
                    Box(Modifier.weight(1f).height(34.dp), contentAlignment = Alignment.Center) {
                        if (day != null) DayCell(day, day == selected, day > today) { onPick(day) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, on: Boolean, future: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (on) Wy.Primary else Color.Transparent)
            .press(enabled = !future, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.dayOfMonth.toString(),
            style = ts(14, 600, when { on -> Color.White; future -> Wy.Faint; else -> Wy.Text }),
        )
    }
}
