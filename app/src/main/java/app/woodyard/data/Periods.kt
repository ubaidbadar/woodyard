package app.woodyard.data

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
