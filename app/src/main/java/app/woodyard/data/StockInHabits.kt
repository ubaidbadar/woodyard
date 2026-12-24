package app.woodyard.data

import app.woodyard.data.model.Person
import java.time.LocalDate

/*
 * What Stock in starts with, taken from the last stock ins: the same labourers as last time, and the
 * workshops used most, so most days only the weights are typed.
 */

/** How many workshops wait on the page; the others are behind "+". */
const val STOCK_IN_ROWS = 3

/** The stock ins of the last month, newest first. */
suspend fun BusinessRepository.recentStockIns(entryIds: List<String>, today: LocalDate = LocalDate.now()): List<StockInRecord> {
    val place = entryIds.withIndex().associate { (i, id) -> id to i }
    return stockIns(today.minusDays(30), today)
        .sortedWith(compareByDescending<StockInRecord> { it.date }.thenBy { place[it.id] ?: Int.MAX_VALUE })
}

/** The labourers of the newest stock in, without anyone who is not in [labourers] any more. */
fun List<StockInRecord>.lastLabourers(labourers: List<Person>): List<String> {
    val known = labourers.map { it.id }.toSet()
    return firstOrNull()?.labourerIds.orEmpty().filter { it in known }
}

/** [people] with the ones used most first; the rest keep their order. */
fun List<Person>.mostUsedFirst(uses: List<String>): List<Person> {
    val count = uses.groupingBy { it }.eachCount()
    return sortedByDescending { count[it.id] ?: 0 }
}

/** The workshops that start on the page: [first] (Stock in was opened from it), then the ones used most. */
fun List<StockInRecord>.startWorkshops(workshops: List<Person>, first: String? = null): List<String> {
    val used = workshops.mostUsedFirst(flatMap { run -> run.pickups.filterNot { it.isDirect }.map { it.workshopId } }).map { it.id }
    return (listOfNotNull(first?.takeIf { it in used }) + used).distinct().take(STOCK_IN_ROWS)
}
