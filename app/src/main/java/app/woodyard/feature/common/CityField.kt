package app.woodyard.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.LocalFieldSize
import app.woodyard.ui.components.PickButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SheetAddRow
import app.woodyard.ui.components.SheetRow
import app.woodyard.ui.components.SheetSearch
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

/** Search in either language, pick, or add: a well-known city with one tap, any other with one or two names. */
@Composable
private fun CitySheet(cities: List<City>, chosen: String, onClose: () -> Unit, onPick: (String) -> Unit, onAdd: (suspend (Names) -> Unit)?) {
    var adding by remember { mutableStateOf(false) }
    Sheet(if (adding) "Add city" else "Choose city", onClose, maxHeight = 640.dp) {
        // A small form of its own, so the screen's form is not submitted.
        Form(defaultValues = nameValues(), schema = citySchema, onSubmit = { onAdd?.invoke(completeCity(data.names()).tidy()) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (adding) {
                    NameFields("City name", known = true)
                    error?.let { FieldError(it) }
                    PrimaryButton("Add city", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
                } else CityRows(cities, chosen, onPick, mayAdd = onAdd != null) { typed -> setNames(completeCity(typed)); adding = true }
            }
        }
    }
}

@Composable
private fun FormScope.CityRows(cities: List<City>, chosen: String, onPick: (String) -> Unit, mayAdd: Boolean, onNew: (Names) -> Unit) {
    var query by remember { mutableStateOf("") }
    val typed = Names.of(query)
    val own = cities.filter { it.names.has(query) }
    val ideas = if (!mayAdd || (query.isBlank() && cities.size >= IDEAS)) emptyList()
        else knownCities.filter { idea -> idea.has(query) && cities.none { it.names.sameAs(idea) } }.take(IDEAS)
    val isNew = mayAdd && !typed.isBlank && cities.none { it.names.sameAs(typed) } && ideas.none { it.sameAs(typed) }

    SheetSearch(query, { query = it; errors.clear() }, if (mayAdd) "Find a city or type a new one" else "Find a city")
    own.forEach { c ->
        SheetRow(Choice(c.id, c.name, listOf(c.names.alsoCalled(), uses(c)).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }), c.id == chosen) {
            if (!loading) onPick(c.id)
        }
    }
    if (ideas.isNotEmpty()) {
        if (cities.isNotEmpty()) Text("Add another city", style = WyType.Label)
        ideas.forEach { idea -> SheetRow(Choice(idea.en, idea.shown(), idea.alsoCalled()), false) { setNames(idea); submit() } }
    }
    (errors["name"] ?: error)?.let { FieldError(it) }
    if (isNew) SheetAddRow("${tr("Add city")}: ${query.trim()}") { onNew(typed) }
    if (own.isEmpty() && ideas.isEmpty() && !isNew) Text(if (cities.isEmpty()) "No cities yet." else "No city with that name.", style = WyType.Muted)
    if (!mayAdd) Text("Ask the owner to add a city.", style = WyType.Muted)
}

/** "3 workshops · 1 person", or "". */
internal fun uses(c: City) = listOfNotNull(
    c.workshops.takeIf { it > 0 }?.let { tr("$it workshop" + if (it > 1) "s" else "") },
    c.people.takeIf { it > 0 }?.let { tr("$it " + if (it > 1) "people" else "person") },
    c.warehouses.takeIf { it > 0 }?.let { tr("$it warehouse" + if (it > 1) "s" else "") },
).joinToString(" · ")
