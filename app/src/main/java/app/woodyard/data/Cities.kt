package app.woodyard.data

import app.woodyard.data.model.City
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse

/** Cities are matched without caring about case or spaces ("lahore " = "Lahore"). */
fun sameCity(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

/**
 * Settings › Cities: the saved list plus every city that people, workshops or warehouses already
 * use (so nothing in use is ever missing), each with how many use it. Same rule as the web's useCities.
 */
fun cityList(saved: List<City>, people: List<Person>, warehouses: List<Warehouse>): List<City> {
    val names = (saved.map { it.name } + people.map { it.city } + warehouses.map { it.city })
        .map { it.trim() }.filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
    return names.map { name ->
        val doc = saved.firstOrNull { sameCity(it.name, name) }
        val here = people.filter { sameCity(it.city, name) }
        City(
            id = doc?.id, name = doc?.name ?: name, hidden = doc?.hidden ?: false,
            workshops = here.count { it.type == PersonType.Workshop },
            people = here.count { it.type != PersonType.Workshop },
            warehouses = warehouses.count { sameCity(it.city, name) },
        )
    }.sortedBy { it.name.lowercase() }
}

/** Throws when [name] is blank or already in the list (unless that one is hidden: it comes back). */
fun checkNewCity(name: String, cities: List<City>): City? {
    val clean = name.trim()
    if (clean.length < 2) throw UserError("Type the city name.", "name")
    val same = cities.firstOrNull { sameCity(it.name, clean) }
    if (same != null && !same.hidden) throw UserError("You already have this city.", "name")
    return same
}

/** Staff limited to some cities see only the people and workshops there; empty = all cities. */
fun List<Person>.inCities(cities: List<String>): List<Person> =
    if (cities.isEmpty()) this else filter { p -> cities.any { sameCity(it, p.city) } }
