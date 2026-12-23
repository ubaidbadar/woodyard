package app.woodyard.data

import app.woodyard.data.model.City
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse

/** Saved cities with how many use each, A to Z in the chosen language. Same as the web's cityList. */
fun cityList(saved: List<City>, people: List<Person>, warehouses: List<Warehouse>): List<City> = saved.map { city ->
    val here = people.filter { it.cityId == city.id }
    city.copy(
        workshops = here.count { it.type == PersonType.Workshop },
        people = here.count { it.type != PersonType.Workshop },
        warehouses = warehouses.count { it.cityId == city.id },
    )
}.sortedBy { it.name.lowercase() }

/** Throws when [names] has no name yet, or is another city of the list than [except]. Gives a hidden one with this name: it comes back. */
fun checkCity(names: Names, cities: List<City>, except: String? = null): City? {
    if (maxOf(names.en.trim().length, names.ur.trim().length) < 2) throw UserError("Type the city name.", "name")
    val same = cities.firstOrNull { it.id != except && it.names.sameAs(names) }
    if (same != null && (!same.hidden || except != null)) throw UserError("You already have this city.", "name")
    return same
}
