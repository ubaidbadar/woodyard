package app.woodyard.data

import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Person

/** What someone owed before the app comes before everything else, whatever day it was typed. */
internal val LedgerLine.isOpening get() = title == "Opening balance"

/**
 * A ledger by the date of each line, newest first, with the balance after each one. It comes in the order it was saved,
 * but an entry can be saved today for a day last week; counted in that order the page and the PDF would not agree.
 * The balances are worked out backwards from the person's totals now, so the newest line always shows what is true today.
 */
internal fun List<LedgerLine>.byDate(p: Person?): List<LedgerLine> {
    val now = mutableMapOf(
        Measure.Balance.label to (p?.balance ?: 0L), Measure.AdvanceLeft.label to (p?.advanceLeft ?: 0L), Measure.WagesDue.label to (p?.wagesDue ?: 0L),
    )
    return sortedWith(compareBy<LedgerLine> { it.isOpening }.thenByDescending { it.date }).map { line ->
        val after = now[line.balanceLabel] ?: 0L
        if (!line.cancelled) now[line.balanceLabel] = after - line.change
        line.copy(balanceAfter = after)
    }
}
