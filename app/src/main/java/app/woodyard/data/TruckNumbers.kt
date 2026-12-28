package app.woodyard.data

import app.woodyard.data.model.Truck

/*
 * Which truck to a buyer it is: Alghani #1, #2, #3. It counts on for ever and a number is never used again, also when a truck was
 * cancelled. It is saved on the truck, and the buyer keeps the last one, so nothing is counted to give the next.
 * Line for line the same rules as the web portal's truck_numbers.ts.
 */

private val Truck.firstBuyer get() = drops.firstOrNull()?.buyerId.takeIf { soldTo == null }

/**
 * The numbers that are still missing. Trucks from before they were counted get theirs from the oldest on. When two phones sent one to
 * the same buyer without internet both have the same number, and the later one gets the next. The list comes newest saved first.
 */
fun List<Truck>.missingNumbers(): Map<String, Int> {
    val found = HashMap<String, Int>()
    asReversed().filter { it.firstBuyer != null }.groupBy { it.firstBuyer }.values.forEach { his ->
        val used = HashSet<Int>()
        val without = his.filterNot { it.serial > 0 && used.add(it.serial) }
        var last = used.maxOrNull() ?: 0
        without.sortedBy { it.date }.forEach { found[it.id] = ++last }
    }
    return found
}

/** Every truck with its number. */
fun List<Truck>.numbered(): List<Truck> = missingNumbers().let { missing -> if (missing.isEmpty()) this else map { t -> missing[t.id]?.let { t.copy(serial = it) } ?: t } }

/** The number of the next truck to this buyer. [last] is what he keeps himself. */
fun List<Truck>.nextNumber(buyerId: String, last: Int): Int = maxOf(last, numbered().filter { it.firstBuyer == buyerId }.maxOfOrNull { it.serial } ?: 0) + 1

/** The same truck, read by itself, with the number it has in the list of [all]. */
fun Truck.withNumber(all: List<Truck>): Truck = all.firstOrNull { it.id == id }?.let { copy(serial = it.serial) } ?: this
