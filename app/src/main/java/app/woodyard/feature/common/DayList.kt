package app.woodyard.feature.common

import androidx.compose.ui.graphics.Color
import app.woodyard.ui.components.StatLines
import androidx.compose.foundation.layout.RowScope
import app.woodyard.ui.components.SkeletonChips
import app.woodyard.ui.components.SkeletonFigures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.tr
import app.woodyard.data.Days
import app.woodyard.data.Whose
import app.woodyard.ui.components.DaysSheet
import app.woodyard.ui.components.ListScreen
import app.woodyard.ui.components.PageSearch
import app.woodyard.ui.components.PickText
import app.woodyard.ui.components.SearchTopBar
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.Text
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth

/*
 * Stock, Trucks and Expenses: a list of chosen days, with the days, a search and a "+" at the top.
 */

/**
 * The frame of such a page. [dates] are the days of everything there is; [one] and [many] say what it is ("truck", "trucks").
 * Until some days are chosen the list has this month, or the newest that has any, so the page is not empty on the first of a month.
 */
@Composable
internal fun DayListScreen(
    title: String, search: PageSearch, hint: String, dates: List<LocalDate>, one: String, many: String,
    tab: Boolean = true, add: @Composable () -> Unit, content: @Composable (Days) -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf<Days?>(null) }
    val days = chosen ?: remember(dates) { Days.wholeMonth(YearMonth.from(dates.maxOrNull() ?: LocalDate.now()), LocalDate.now()) }
    ListScreen(top = {
        SearchTopBar(title, search, hint, tab, before = { if (dates.isNotEmpty()) PickDays(days, dates, one, many) { chosen = it } }, actions = add)
    }) { content(days) }
}

/** "December": the days the list shows. A tap opens the calendar, where a dot is a day with something, said as "Show 3 stocks". */
@Composable
private fun PickDays(days: Days, dates: List<LocalDate>, one: String, many: String, onPick: (Days) -> Unit) =
    Overlay(trigger = { PickText(days.label(), "Dates", it.show) }) { tools ->
        DaysSheet(days, onPick, tools.hide, all = true, marked = remember(dates) { dates.toHashSet() }, button = { chosen ->
            when (val n = dates.count { it in chosen }) {
                0 -> "Show"
                1 -> "${tr("Show")} 1 ${tr(one)}"
                else -> "${tr("Show")} $n ${tr(many)}"
            }
        })
    }

/** Whether each row says its month: the day alone says enough while all are of the month on top. */
internal fun List<LocalDate>.ofSeveralMonths() = distinctBy(YearMonth::from).size > 1

/** One of the two totals at the top of such a page. */
@Composable
internal fun RowScope.DayTotal(label: String, value: String, color: Color = Wy.Text, note: String? = null, unit: String? = null) =
    Column(Modifier.weight(1f)) { StatLines(label, value, color, note, 22, unit) }

/** What such a page shows while it loads: its total, or [figures] beside each other with their [parts] or [lines] below, the [chips] of its filter, and the rows. */
@Composable
internal fun DayListSkeleton(figures: Int = 0, parts: Int = 0, lines: Int = 0, chips: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(WySize.CardGap)) {
    if (figures > 0) SkeletonFigures(figures, parts, lines) else SkeletonSummary(figures = 0)
    if (chips) SkeletonChips()
    SkeletonList(4)
}

/**
 * The day at the start of a row, in the colour of whose it is: green yours, amber shared, half and half when some of it is each.
 * With [month] its name is under the day.
 */
@Composable
internal fun DayCircle(date: LocalDate, whose: Whose?, month: Boolean) {
    val (day, name) = Fmt.dayMonth(date).split(' ')
    val start = if (whose == Whose.Shared) Tones.Workshop else Tones.Green
    val end = if (whose == Whose.All) Tones.Workshop else start
    val colour = if (whose == Whose.All) Wy.Text else start.fg
    Column(
        Modifier.size(40.dp).clip(CircleShape).drawBehind {
            drawRect(start.bg)
            drawRect(end.bg, Offset(size.width / 2, 0f), Size(size.width / 2, size.height))
        },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(day, style = ts(if (month) 14 else 16, 700, colour, lineHeight = 1.1.em))
        if (month) Text(name, style = ts(10, 600, colour, lineHeight = 1.1.em))
    }
}
