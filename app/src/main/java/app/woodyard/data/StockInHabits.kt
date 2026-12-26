package app.woodyard.data

import app.woodyard.data.model.Person
import app.woodyard.data.model.Truck
import java.time.LocalDate

/*
 * What Stock in starts with, taken from the last stock ins: the same labourers as last time, and the
 * workshops used most, so most days only the weights are typed.
 */

/** How many workshops or buyers wait on the page; the others are behind "+". */
const val START_ROWS = 3

/** The stock ins of the last month, newest first, without what went straight on a truck. */
suspend fun BusinessRepository.recentStockIns(entryIds: List<String>, today: LocalDate = LocalDate.now()): List<StockInRecord> {
    val place = entryIds.withIndex().associate { (i, id) -> id to i }
    return stockIns(today.minusDays(30), today).filter { it.truckId == null }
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
fun List<StockInRecord>.startWorkshops(workshops: List<Person>, first: String? = null): List<String> =
    workshops.startRows(flatMap { run -> run.pickups.filterNot { it.isDirect }.map { it.workshopId } }, first)

/** The buyers that start on Send truck: [first] (it was opened from their page), then the ones sold to most. */
fun List<Truck>.startBuyers(buyers: List<Person>, first: String? = null): List<String> =
    buyers.startRows(flatMap { t -> t.drops.map { it.buyerId } }, first)

/** The workshops that start on a truck filled at them: the ones on the last such trucks most. */
fun List<Truck>.startPickups(workshops: List<Person>): List<String> = workshops.startRows(flatMap { t -> t.pickups.map { it.workshopId } }, null)

private fun List<Person>.startRows(uses: List<String>, first: String?): List<String> {
    val used = mostUsedFirst(uses).map { it.id }
    return (listOfNotNull(first?.takeIf { it in used }) + used).distinct().take(START_ROWS)
}
