package app.woodyard.feature.common

import app.woodyard.data.model.Person
import app.woodyard.data.model.Warehouse
import app.woodyard.ui.components.Choice
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.util.Fmt

/** People as sheet choices, grouped by city for the city chips. */
fun List<Person>.asChoices(line: (Person) -> String = { it.pickerLine() }): List<Choice<String>> =
    map { Choice(it.id, it.name, line(it), initials = Fmt.initials(it.name), tone = it.type.tone, group = it.city, find = it.names.alsoCalled() + " " + it.phone) }

/** Warehouses as sheet choices: "Lahore warehouse · Now 1,200 munn". */
fun List<Warehouse>.asChoices(prefix: String = "Now"): List<Choice<String>> =
    map { Choice(it.id, it.name, "$prefix ${Fmt.munn(it.stockKg)}", initials = it.city.take(1), tone = Tones.Green) }

/** Same, with the warehouse icon (as in the sheet). */
fun List<Warehouse>.asIconChoices(): List<Choice<String>> =
    map { Choice(it.id, it.name, "${it.city} · now ${Fmt.munn(it.stockKg)}", icon = WyIcons.Warehouse, tone = Tones.Green) }

/** Callers apply city permissions before searching. */
internal fun List<Person>.matchingPeople(text: String): List<Person> {
    val query = text.trim()
    if (query.isEmpty()) return this
    return filter { it.names.has(query) || it.cityNames.has(query) || it.phone.contains(query, true) }
}
