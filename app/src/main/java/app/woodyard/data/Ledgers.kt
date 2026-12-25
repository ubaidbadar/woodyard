package app.woodyard.data

import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import kotlin.math.abs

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

/** A payment or an advance, which can be changed on the page it was made on. */
val Entry.isPayment get() = kind in setOf(EntryKind.MoneyIn, EntryKind.MoneyOut, EntryKind.Advance) && personIds.size == 1

/** The same, for its line in a ledger. */
val LedgerLine.isPayment get() = listOf("Advance given ·", "Payment taken ·", "Payment given ·").any(title::startsWith)

/** What was typed for this payment. Its photos stay on it, so only new ones are listed. */
fun Entry.asPayment() = PaymentDraft(
    personIds.single(), moneyIn = kind == EntryKind.MoneyIn, amount = abs(amount),
    method = PayMethod.entries.firstOrNull { it.label.equals(detail, ignoreCase = true) } ?: PayMethod.Cash,
    isAdvance = kind == EntryKind.Advance, linkTo = refId, photos = emptyList(), date = date, changes = id,
)
