package app.woodyard.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import app.woodyard.ui.components.FieldError
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.useRepo
import app.woodyard.data.model.City
import app.woodyard.data.model.Permission
import app.woodyard.data.sameCity
import app.woodyard.data.useLive
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.PickButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SheetAddRow
import app.woodyard.ui.components.SheetRow
import app.woodyard.ui.components.SheetSearch
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.Field
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType

/**
 * City of a person, workshop or warehouse: picked from Settings › Cities (rehan: chosen from a
 * list, not typed). Staff with "Add cities" can add one from the sheet; others pick only.
 */
@Composable
fun CityField(field: Field<String>, modifier: Modifier = Modifier, label: String = "City") {
    LabeledField(label, modifier, field.error, null, field.required) {
        Overlay(
            trigger = { tools ->
                PickButton(field.value.ifBlank { "Choose city" }, tools.show, error = field.error != null, placeholder = field.value.isBlank(), height = 48.dp)
            },
        ) { tools -> CitySheet(field.value, { field.onChange(it); tools.hide() }, tools.hide) }
    }
}

/** "Choose city": search, one row per city with how many use it, then "Add new city". */
@Composable
private fun CitySheet(selected: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    val repo = useRepo()
    val cities = useLive { repo.cities() }.data.orEmpty().filter { !it.hidden || sameCity(it.name, selected) }
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val mayAdd = can(Permission.AddCities)
    Sheet(if (adding) "Add new city" else "Choose city", onClose, maxHeight = 640.dp) {
        if (adding) AddCityForm(query, onPick)
        else {
            if (cities.size > 6) SheetSearch(query, { query = it }, "Find a city")
            val shown = cities.filter { query.isBlank() || it.name.contains(query.trim(), true) }
            shown.forEach { c ->
                SheetRow(Choice(c.name, c.name, uses(c)), sameCity(c.name, selected)) { onPick(c.name) }
            }
            if (shown.isEmpty()) Text(if (cities.isEmpty()) "No cities yet." else "No city with that name.", style = WyType.Muted)
            if (mayAdd) SheetAddRow("Add new city") { adding = true }
            else Text("Ask the owner to add a city.", style = WyType.Muted)
        }
    }
}

private fun uses(c: City) = listOfNotNull(
    c.workshops.takeIf { it > 0 }?.let { "$it workshop" + if (it > 1) "s" else "" },
    c.people.takeIf { it > 0 }?.let { "$it " + if (it > 1) "people" else "person" },
    c.warehouses.takeIf { it > 0 }?.let { "$it warehouse" + if (it > 1) "s" else "" },
).joinToString(" · ").ifBlank { null }

/** Small form of its own inside the sheet, so the screen's form is not submitted. */
@Composable
private fun AddCityForm(start: String, onAdded: (String) -> Unit) {
    val repo = useRepo()
    Form(
        defaultValues = mapOf("name" to start.trim()),
        schema = schema { minLength("name", 2, "Type the city name.") },
        onSubmit = { onAdded(repo.addCity(data.string("name"))) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                TextInput(register("name"), "City name", Modifier.weight(1f), placeholder = "New city name")
                PrimaryButton("Add", submit, loading = loading)
            }
            error?.let { FieldError(it) }
        }
    }
}
