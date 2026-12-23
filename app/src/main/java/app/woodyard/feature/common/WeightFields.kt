package app.woodyard.feature.common

import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.data.model.WeightUnit
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** Default values for [WeightFields]: `mapOf(...) + weightDefaults()`. Kg is chosen first; the others are one tap away. */
fun weightDefaults(kg: Double? = null, unit: WeightUnit = WeightUnit.Kg): Map<String, Any?> = mapOf(
    "unit" to unit,
    "munn" to "",
    "kg" to (kg?.let { Fmt.num(it).replace(",", "") } ?: ""),
)

/** The weight typed in [WeightFields], in kg. "120 munn + 30 kg" = 4,830 kg. */
fun FormValues.weightKg(): Double = when (get<WeightUnit>("unit")) {
    WeightUnit.Munn -> number("munn") * Fmt.KG_PER_MUNN
    WeightUnit.Kg -> number("kg")
    WeightUnit.Mixed -> number("munn") * Fmt.KG_PER_MUNN + number("kg")
}

/** Error goes under the box the person types in. */
fun FormValues.weightField() = if (get<WeightUnit>("unit") == WeightUnit.Kg) "kg" else "munn"

/**
 * Munn | Kg | Munn + Kg tabs, then the boxes for that unit. [extra] sits in the same row
 * (the rate on Add pick-up). Under it, the total in munn when both boxes are used.
 */
@Composable
fun FormScope.WeightFields(label: String, extra: (@Composable RowScope.() -> Unit)? = null) {
    val unit = register<WeightUnit>("unit")
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel(label, required = register<String>("munn").required || register<String>("kg").required)
        SegmentedTabs(WeightUnit.entries.map { it to it.label }, unit.value, unit.onChange)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (unit.value != WeightUnit.Kg) WeightInput(register("munn"), "Munn", Modifier.weight(1f), unit = "")
        if (unit.value != WeightUnit.Munn) WeightInput(register("kg"), "Kg", Modifier.weight(1f), unit = "")
        if (unit.value != WeightUnit.Mixed) extra?.invoke(this)
    }
    if (unit.value == WeightUnit.Mixed) {
        MixedTotal()
        if (extra != null) Row(content = extra)
    }
}

/** "= 120.55 munn", live while typing. On its own, so typing redraws only this line. */
@Composable
private fun FormScope.MixedTotal() {
    val kg = form.read("unit", "munn", "kg").weightKg()
    if (kg > 0) Text("= ${Fmt.munn(kg)}", style = WyType.Muted)
}
