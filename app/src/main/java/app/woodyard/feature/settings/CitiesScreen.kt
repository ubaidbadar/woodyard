package app.woodyard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.useRepo
import app.woodyard.data.model.City
import app.woodyard.data.model.Permission
import app.woodyard.data.useLive
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import kotlinx.coroutines.launch

/** Settings › Cities: the one list that workshops, people and warehouses choose their city from. */
@Composable
fun CitiesScreen() {
    val repo = useRepo()
    Screen(top = { TopBar("Cities") }, contentPadding = PaddingValues(16.dp), spacing = 14.dp) {
        if (can(Permission.AddCities)) AddCityRow()
        QueryView(useLive { repo.cities() }, loading = { SkeletonList(5) }) { cities ->
            if (cities.isEmpty()) Notice("No cities yet", "Add the cities where your workshops, people and warehouses are.")
            else Card { cities.forEachIndexed { i, c -> CityRow(c, i == cities.lastIndex) } }
        }
        Notice(
            "Rename or hide a city.",
            "Renaming changes it for everyone in it. A city that is in use cannot be deleted; hide it instead.",
            icon = null,
        )
    }
}

/** "New city name" + Add, its own small form. */
@Composable
private fun AddCityRow() {
    val repo = useRepo()
    Form(
        defaultValues = mapOf("name" to ""),
        schema = schema { minLength("name", 2, "Type the city name.") },
        onSubmit = { repo.addCity(data.string("name")); setValue("name", "") },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            TextInput(register("name"), null, Modifier.weight(1f), placeholder = "New city name", height = 52.dp)
            PrimaryButton("Add", submit, loading = loading)
        }
    }
}

@Composable
private fun CityRow(c: City, last: Boolean) {
    val counts = listOfNotNull(
        c.workshops.takeIf { it > 0 }?.let { "$it workshop" + if (it > 1) "s" else "" },
        c.people.takeIf { it > 0 }?.let { "$it " + if (it > 1) "people" else "person" },
        c.warehouses.takeIf { it > 0 }?.let { "$it warehouse" + if (it > 1) "s" else "" },
    ).joinToString(" · ").ifBlank { "Not used yet" }
    val mayEdit = can(Permission.AddCities)
    Overlay(trigger = { tools ->
        ListRow(
            c.name, subtitle = if (c.hidden) "Hidden · $counts" else counts, last = last,
            onClick = if (mayEdit) tools.show else null,
            titleStyle = ts(15, 600, if (c.hidden) Wy.Muted else Wy.Text),
            leading = { IconCircle(WyIcons.Pin, if (c.hidden) Tones.Off else Tones.Green, 40.dp, 20.dp) },
            trailing = if (mayEdit) ({ Text("Edit", style = ts(14, 700, Wy.Primary700)) }) else null,
        )
    }) { tools -> EditCitySheet(c, tools.hide) }
}

/** Rename (one form) and Hide/Show (one tap). */
@Composable
private fun EditCitySheet(c: City, onClose: () -> Unit) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    Sheet("Edit ${c.name}", onClose, gap = 12.dp) {
        Form(
            defaultValues = mapOf("name" to c.name),
            schema = schema { minLength("name", 2, "Type the city name.") },
            onSubmit = { repo.renameCity(c, data.string("name")); onClose() },
        ) {
            TextInput(register("name"), "City name", hint = "Everyone in this city moves to the new name.")
            PrimaryButton("Save city", submit, Modifier.fillMaxWidth(), loading = loading)
        }
        OutlineButton(
            if (c.hidden) "Show in the lists again" else "Hide from the lists",
            { scope.launch { repo.setCityHidden(c, !c.hidden); onClose() } },
            Modifier.fillMaxWidth(),
        )
        Text(
            if (c.hidden) "Hidden cities are not offered when you choose a city." else "Hiding keeps everyone in it; it just leaves the pick lists.",
            style = WyType.Muted,
        )
    }
}
