package app.woodyard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.model.MeasureUnit
import app.woodyard.data.useLive
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** Units of weight. Every weight is saved in kg, so renaming or changing a unit never breaks old records. */
@Composable
fun UnitsScreen() {
    val repo = useRepo()
    val units = useLive { repo.units() }
    Screen(top = { TopBar("Units") }, contentPadding = PaddingValues(16.dp), spacing = 16.dp) {
        QueryView(units) { list ->
            Card { list.forEachIndexed { i, u -> UnitRow(u, i == list.lastIndex) } }
        }
        Overlay(trigger = { DashedButton("+ Add your own unit", it.show, height = 52.dp, radius = 999.dp, fontSize = 15) }) { tools ->
            UnitSheet(null, tools.hide)
        }
        SectionHeader("Try it")
        units.data?.let { TryIt(it) }
        Card(padding = PaddingValues(16.dp), spacing = 14.dp) {
            SettingSwitch("Allow decimals", "like 120.55 munn", { it.allowDecimals }) { copy(allowDecimals = it) }
            SettingSwitch("Allow mixed units", "like 120 munn + 30 kg", { it.allowMixedUnits }) { copy(allowMixedUnits = it) }
        }
        Text(
            "The app saves every weight in kg inside, so changing a unit later never breaks old records.",
            style = WyType.Muted.copy(lineHeight = 1.5.em),
        )
    }
}

private val DefaultTone get() = Tones.Green.copy(fg = if (Wy.dark) Wy.Primary700 else androidx.compose.ui.graphics.Color(0xFF33691E))

private fun MeasureUnit.rule() = "1 ${name.lowercase()} = ${Fmt.num(kg)} kg"

@Composable
private fun UnitRow(u: MeasureUnit, last: Boolean) {
    ListRow(
        u.name, subtitle = u.rule(), last = last, titleStyle = ts(14, 600),
        badge = if (u.main) ({ Tag("Default", DefaultTone, size = 13) }) else null,
        leading = { IconCircle(WyIcons.Trend, Tones.Green, 40.dp) },
        trailing = {
            Overlay(trigger = { IconButton(WyIcons.Edit, "Edit ${u.name}", it.show, iconSize = 18.dp) }) { tools -> UnitSheet(u, tools.hide) }
        },
    )
}

/** Add or change one unit: name and how many kg in one. */
@Composable
private fun UnitSheet(unit: MeasureUnit?, onClose: () -> Unit) {
    val repo = useRepo()
    Sheet(if (unit == null) "Add a unit" else "Change ${unit.name}", onClose) {
        Form(
            defaultValues = mapOf("name" to unit?.name.orEmpty(), "kg" to unit?.kg?.let(Fmt::num).orEmpty()),
            schema = schema {
                required("name", "Type a name, like Sack.")
                positive("kg", "Type how many kg are in one.")
            },
            onSubmit = { repo.saveUnit(unit?.id, data.string("name"), data.number("kg")); onClose() },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(register("name"), "Name", placeholder = "Sack")
                TextInput(register("kg"), "How many kg in one", placeholder = "20", keyboard = KeyboardType.Decimal)
                PrimaryButton(if (unit == null) "Add unit" else "Save", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
            }
        }
    }
}

/** Small calculator: type an amount in the main unit, see kg and the next unit. Its state stays here. */
@Composable
private fun TryIt(units: List<MeasureUnit>) {
    val main = units.firstOrNull { it.main } ?: units.firstOrNull() ?: return
    val other = units.firstOrNull { !it.main && it.kg != 1.0 }
    var amount by rememberSaveable { mutableStateOf("120.75") }
    val kg = (amount.replace(",", "").toDoubleOrNull() ?: 0.0) * main.kg
    Card(padding = PaddingValues(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextInput(amount, { amount = it }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
            Text(main.name.lowercase(), style = ts(15, 700))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
            WyIcon(WyIcons.Move, 20.dp, Wy.Primary700)
        }
        Text("${Fmt.num(kg)} kg", Modifier.fillMaxWidth(), style = ts(26, 800), textAlign = TextAlign.Center)
        if (other != null) Text(
            "or ${Fmt.num(kg / other.kg)} ${other.name.lowercase()}",
            Modifier.fillMaxWidth().padding(top = 2.dp), style = WyType.Muted, textAlign = TextAlign.Center,
        )
    }
}
