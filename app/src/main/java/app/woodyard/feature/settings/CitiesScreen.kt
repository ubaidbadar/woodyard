package app.woodyard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.Names
import app.woodyard.data.completeCity
import app.woodyard.data.model.City
import app.woodyard.data.model.Permission
import app.woodyard.data.useLive
import app.woodyard.feature.common.NameFields
import app.woodyard.feature.common.citySchema
import app.woodyard.feature.common.nameValues
import app.woodyard.feature.common.names
import app.woodyard.feature.common.uses
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.Switch
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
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
            "Rename or switch off a city.",
            "Renaming changes it for everyone in it. An inactive city keeps everyone in it; it just leaves the pick lists.",
            icon = null,
        )
    }
}

@Composable
private fun AddCityRow() {
    Overlay(trigger = { tools -> DashedButton("+ Add city", tools.show, height = 52.dp, radius = 999.dp, fontSize = 15) }) { tools -> CityNamesSheet(null, tools.hide) }
}

@Composable
private fun CityRow(c: City, last: Boolean) {
    val counts = uses(c).ifBlank { tr("Not used yet") }
    val mayEdit = can(Permission.AddCities)
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    Overlay(trigger = { tools ->
        ListRow(
            c.name, subtitle = listOf(c.names.alsoCalled(), if (c.hidden) tr("Inactive") else "", counts).filter { it.isNotBlank() }.joinToString(" · "), last = last,
            onClick = if (mayEdit) tools.show else null,
            titleStyle = ts(15, 600, if (c.hidden) Wy.Muted else Wy.Text),
            leading = { IconCircle(WyIcons.Pin, if (c.hidden) Tones.Off else Tones.Green, 40.dp, 20.dp) },
            trailing = if (mayEdit) ({
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(WyIcons.Edit, "Edit ${c.name}", tools.show, iconSize = 18.dp)
                    // On = active: offered when you choose a city.
                    Switch(
                        !c.hidden, { active -> scope.launch { repo.setCityHidden(c, !active) } },
                        Modifier.semantics { contentDescription = "Active ${c.name}" },
                    )
                }
            }) else null,
        )
    }) { tools -> CityNamesSheet(c, tools.hide) }
}

/** Add a city, or change the names of [city]; active or inactive is the switch on the row. */
@Composable
private fun CityNamesSheet(city: City?, onClose: () -> Unit) {
    val repo = useRepo()
    Sheet(if (city == null) "Add city" else "Edit city", onClose) {
        Form(
            defaultValues = nameValues(city?.names ?: Names()),
            schema = citySchema,
            onSubmit = {
                if (city == null) repo.addCity(completeCity(data.names())) else repo.renameCity(city, data.names())
                onClose()
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NameFields("City name", known = city == null)
                if (city != null) Text("The new name shows on every person, workshop and warehouse there.", style = WyType.Muted)
                error?.let { FieldError(it) }
                PrimaryButton(if (city == null) "Add city" else "Save city", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
            }
        }
    }
}
