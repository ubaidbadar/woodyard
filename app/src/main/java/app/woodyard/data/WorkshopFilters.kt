package app.woodyard.data

import app.woodyard.data.model.Person

/** The balance chips under the search bar on Workshops. */
enum class BalanceFilter(val label: String) {
    All("All"),
    AdvanceLeft("Advance left"),
    YouOwe("You owe"),
    Settled("Settled"),
}

/** "Sort by" in the Workshops filter sheet. */
enum class WorkshopSort(val label: String) {
    Name("Name"),
    MostAdvance("Most advance left"),
    MostOwed("Most owed"),
}

/** Positive balance = advance left, negative = you owe the workshop, zero = settled. */
fun Person.matches(filter: BalanceFilter) = when (filter) {
    BalanceFilter.All -> true
    BalanceFilter.AdvanceLeft -> balance > 0L
    BalanceFilter.YouOwe -> balance < 0L
    BalanceFilter.Settled -> balance == 0L
}

/** An empty [cities] means every city. */
fun List<Person>.inCities(cities: Collection<String>): List<Person> =
    if (cities.isEmpty()) this else filter { p -> cities.any { sameCity(p.city, it) } }

fun List<Person>.ordered(sort: WorkshopSort): List<Person> = when (sort) {
    WorkshopSort.Name -> sortedBy { it.name.lowercase() }
    WorkshopSort.MostAdvance -> sortedWith(compareByDescending<Person> { it.balance }.thenBy { it.name.lowercase() })
    WorkshopSort.MostOwed -> sortedWith(compareBy<Person> { it.balance }.thenBy { it.name.lowercase() })
}

/** What the list shows: balance chip, then cities, then the order. Search is applied before this. */
fun List<Person>.workshopView(balance: BalanceFilter, cities: Collection<String>, sort: WorkshopSort): List<Person> =
    filter { it.matches(balance) }.inCities(cities).ordered(sort)
