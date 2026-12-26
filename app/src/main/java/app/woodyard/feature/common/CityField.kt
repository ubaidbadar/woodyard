package app.woodyard.feature.common

import app.woodyard.ui.components.SubmitButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.Names
import app.woodyard.data.completeCity
import app.woodyard.data.knownCities
import app.woodyard.data.model.City
import app.woodyard.data.model.Permission
import app.woodyard.data.useLive
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.LocalFieldSize
import app.woodyard.ui.components.PickButton
import app.woodyard.ui.components.LinkText
import app.woodyard.app.AppLanguage
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import app.woodyard.ui.components.SheetRow
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.Text
import app.woodyard.ui.form.Field
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType

/** The city of a person, workshop or warehouse; the value is its id. Hidden cities stay out of the list unless already chosen. */
@Composable
fun CityField(field: Field<String>, modifier: Modifier = Modifier) {
    val repo = useRepo()
    val cities = useLive { repo.cities() }.data.orEmpty()
    val mayAdd = can(Permission.AddCities)
    // Blank for a moment while the list loads, instead of asking for a city that is already chosen.
    CityBox(field, field.value.isBlank(), cities.firstOrNull { it.id == field.value }?.name.orEmpty(), modifier) { close ->
        CitySheet(
            cities.filter { !it.hidden || it.id == field.value }, field.value, close,
            onPick = { field.onChange(it); close() },
            onAdd = if (mayAdd) ({ field.onChange(repo.addCity(it)); close() }) else null,
        )
    }
}

/** The first city of a new business, before there is a list to save it in; the value is its names. */
@Composable
fun FirstCityField(field: Field<Names>, modifier: Modifier = Modifier) {
    CityBox(field, field.value.isBlank, field.value.shown(), modifier) { close ->
        CitySheet(emptyList(), "", close, onPick = {}, onAdd = { field.onChange(it); close() })
    }
}

@Composable
private fun CityBox(field: Field<*>, empty: Boolean, name: String, modifier: Modifier, sheet: @Composable (close: () -> Unit) -> Unit) {
    LabeledField("City", modifier, field.error, null, field.required) {
        Overlay(trigger = { tools ->
            PickButton(if (empty) "Choose city" else name, tools.show, error = field.error != null, placeholder = empty, height = LocalFieldSize.current.height)
        }) { tools -> sheet(tools.hide) }
    }
}

private const val IDEAS = 8

/** Checks a city's names in a form. */
internal val citySchema = schema {
    rule("name") { v -> "Type the city name.".takeIf { v.names().let { maxOf(it.en.length, it.ur.length) < 2 } } }
}

/** Search in either language, then one tap: on a city of the business, on a well-known one, or on "Add" when it is in neither. */
@Composable
private fun CitySheet(cities: List<City>, chosen: String, onClose: () -> Unit, onPick: (String) -> Unit, onAdd: (suspend (Names) -> Unit)?) =
    Sheet("Choose city", onClose, maxHeight = 640.dp) {
        // A small form of its own, so the screen's form is not submitted.
        Form(defaultValues = nameValues(), schema = citySchema, onSubmit = { onAdd?.invoke(completeCity(data.names()).tidy()) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { CityRows(cities, chosen, onPick, mayAdd = onAdd != null) }
        }
    }

@Composable
private fun FormScope.CityRows(cities: List<City>, chosen: String, onPick: (String) -> Unit, mayAdd: Boolean) {
    var query by remember { mutableStateOf("") }
    val typed = Names.of(query)
    val own = cities.filter { it.names.has(query) }
    val ideas = if (!mayAdd || (query.isBlank() && cities.size >= IDEAS)) emptyList()
        else knownCities.filter { idea -> idea.has(query) && cities.none { it.names.sameAs(idea) } }.take(IDEAS)
    val isNew = mayAdd && query.trim().length > 1 && cities.none { it.names.sameAs(typed) } && ideas.none { it.sameAs(typed) }
    val none = own.isEmpty() && ideas.isEmpty()
    val add = { names: Names -> setNames(names); submit() }

    SearchBar(query, { query = it; errors.clear() }, if (mayAdd) "Find a city or type a new one" else "Find a city")
    own.forEach { c ->
        SheetRow(Choice(c.id, c.name, listOf(c.names.alsoCalled(), uses(c)).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }), true.takeIf { c.id == chosen }) {
            if (!loading) onPick(c.id)
        }
    }
    if (ideas.isNotEmpty()) {
        if (cities.isNotEmpty()) Text("Add another city", style = WyType.Label)
        ideas.forEach { idea -> SheetRow(Choice(idea.en, idea.shown(), idea.alsoCalled()), null) { add(idea) } }
    }
    (errors["name"] ?: error)?.let { FieldError(it) }
    if (isNew) {
        // What was typed may be half of a name in the list, so adding it stays small until nothing matches.
        val label = query.trim().let { if (AppLanguage.urdu) "\u201c$it\u201d ${tr("Add")}" else "${tr("Add")} \u201c$it\u201d" }
        if (none) {
            Text("Not in the list yet.", style = WyType.Muted)
            SubmitButton(label, { add(typed) }, loading = loading)
        } else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Not your city?", style = WyType.Muted)
            LinkText(label, { add(typed) }, Modifier.weight(1f, fill = false), enabled = !loading)
        }
    } else if (none) Text(if (cities.isEmpty()) "No cities yet." else "No city with that name.", style = WyType.Muted)
    if (!mayAdd) Text("Ask the owner to add a city.", style = WyType.Muted)
}

/** "3 workshops · 1 person", or "". */
internal fun uses(c: City) = listOf(
    c.workshops to if (c.workshops == 1) "workshop" else "workshops",
    c.people to if (c.people == 1) "person" else "people",
    c.warehouses to if (c.warehouses == 1) "warehouse" else "warehouses",
).filter { it.first > 0 }.joinToString(" · ") { (n, word) -> "$n ${tr(word)}" }
