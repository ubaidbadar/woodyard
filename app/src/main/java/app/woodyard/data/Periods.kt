package app.woodyard.data

import java.time.YearMonth
import java.io.Serializable
import app.woodyard.util.Fmt
import app.woodyard.app.tr
import java.time.LocalDate

/** The quick day ranges offered wherever something is shared or reported. Both ends are included. */
enum class PeriodChoice(val label: String) {
    All("All"), ThisMonth("This month"), LastMonth("Last month"), ThreeMonths("3 months"), Dates("Pick dates");

    /** The days this choice covers; null means every day. [from] and [to] are the picked days, in either order. */
    fun range(today: LocalDate, from: LocalDate, to: LocalDate): Pair<LocalDate, LocalDate>? = when (this) {
        All -> null
        ThisMonth -> today.withDayOfMonth(1) to today
        LastMonth -> today.withDayOfMonth(1).minusMonths(1).let { it to it.withDayOfMonth(it.lengthOfMonth()) }
        ThreeMonths -> today.withDayOfMonth(1).minusMonths(2) to today
        Dates -> if (to.isBefore(from)) to to from else from to to
    }
}

/** The days a list is about, both ends included. */
data class Days(val from: LocalDate, val to: LocalDate) : Serializable {
    operator fun contains(day: LocalDate) = day in from..to

    /** "December", "15 Dec", "15 to 20 Dec". */
    fun label(today: LocalDate = LocalDate.now()): String {
        val month = YearMonth.from(from)
        val whole = from == month.atDay(1) && to == minOf(month.atEndOfMonth(), today)
        return when {
            from == FIRST -> tr("All dates")
            whole -> tr(Fmt.month(month)) + if (month.year == today.year) "" else " ${month.year}"
            from == to -> if (from == today) tr("Today") else Fmt.shortDate(from)
            month == YearMonth.from(to) -> "${from.dayOfMonth} ${tr("to")} ${Fmt.shortDate(to)}"
            else -> "${Fmt.dayMonth(from)} ${tr("to")} ${Fmt.shortDate(to)}"
        }
    }

    companion object {
        /** Before any stock there is: from here on is "all". */
        private val FIRST = LocalDate.of(2000, 1, 1)
        fun between(a: LocalDate, b: LocalDate) = Days(minOf(a, b), maxOf(a, b))
        fun today(today: LocalDate) = Days(today, today)
        /** From Monday. */
        fun week(today: LocalDate) = Days(today.minusDays(today.dayOfWeek.value - 1L), today)
        fun month(today: LocalDate) = Days(today.withDayOfMonth(1), today)
        fun lastMonth(today: LocalDate) = wholeMonth(YearMonth.from(today).minusMonths(1), today)
        fun wholeMonth(month: YearMonth, today: LocalDate) = Days(month.atDay(1), minOf(month.atEndOfMonth(), today))
        fun all(today: LocalDate) = Days(FIRST, today)
    }
}
