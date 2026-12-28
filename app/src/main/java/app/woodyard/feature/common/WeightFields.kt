package app.woodyard.feature.common

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.form.SchemaBuilder
import app.woodyard.ui.components.LabeledField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.data.model.WeightUnit
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import java.math.BigDecimal
import java.math.RoundingMode

/** Default values for [WeightFields]: `mapOf(...) + weightDefaults()`. Kg is chosen first; the others are one tap away. */
fun weightDefaults(kg: Double? = null, unit: WeightUnit = WeightUnit.Kg): Map<String, Any?> = mapOf(
    "unit" to unit,
    "munn" to "",
    "kg" to (kg?.let { Fmt.num(it).replace(",", "") } ?: ""),
)

/** The weight typed in [WeightFields], in kg. "120 munn + 30 kg" = 4,830 kg. */
fun FormValues.weightKg(): Double = weightKg(get("unit"), number("munn"), number("kg"))

/** What the boxes of [unit] add up to, in kg. */
fun weightKg(unit: WeightUnit, munn: Double, kg: Double): Double = BigDecimal.valueOf(
    when (unit) {
        WeightUnit.Munn -> munn * Fmt.KG_PER_MUNN
        WeightUnit.Kg -> kg
        WeightUnit.Mixed -> munn * Fmt.KG_PER_MUNN + kg
    },
).setScale(4, RoundingMode.HALF_UP).toDouble()

/** [kg] as typed text for the munn box and the kg box of [unit], so changing the tab keeps the weight. */
fun weightTexts(kg: Double, unit: WeightUnit): Pair<String, String> {
    val munn = Fmt.wholeMunn(kg)
    return when (unit) {
        WeightUnit.Kg -> "" to typedNumber(kg)
        WeightUnit.Munn -> typedNumber(kg / Fmt.KG_PER_MUNN) to ""
        WeightUnit.Mixed -> typedNumber(munn) to typedNumber(kg - munn * Fmt.KG_PER_MUNN)
    }
}

/** 70.25 → "70.25", 0 → "". No commas, as a person would type it, and nothing rounded off, so an untouched box gives the same weight back. */
private fun typedNumber(v: Double): String =
    BigDecimal.valueOf(v).setScale(6, RoundingMode.HALF_UP).takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString().orEmpty()

/** Error goes under the box the person types in. */
fun FormValues.weightField() = if (get<WeightUnit>("unit") == WeightUnit.Kg) "kg" else "munn"

/** A weight must be there; [message] goes under the box that is typed in. */
fun SchemaBuilder.weight(message: String) =
    listOf("munn", "kg").forEach { box -> rule(box) { v -> message.takeIf { v.weightKg() <= 0 && v.weightField() == box } } }

/**
 * Kg | Munn | Munn + Kg tabs, then the boxes for that unit. Under them, the total in munn when both boxes are used.
 */
@Composable
fun FormScope.WeightFields(label: String) {
    val unit = register<WeightUnit>("unit")
    LabeledField(label, required = register<String>("munn").required || register<String>("kg").required) {
        SegmentedTabs(WeightUnit.entries.map { it to it.label }, unit.value, unit.onChange)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        if (unit.value != WeightUnit.Kg) WeightInput(register("munn"), "Munn", Modifier.weight(1f), unit = "")
        if (unit.value != WeightUnit.Munn) WeightInput(register("kg"), "Kg", Modifier.weight(1f), unit = "")
    }
    if (unit.value == WeightUnit.Mixed) MixedTotal()
}

/** "= 120.55 munn", live while typing. On its own, so typing redraws only this line. */
@Composable
private fun FormScope.MixedTotal() {
    val kg = form.read("unit", "munn", "kg").weightKg()
    if (kg > 0) Text("= ${Fmt.munn(kg)}", style = WyType.Muted)
}
