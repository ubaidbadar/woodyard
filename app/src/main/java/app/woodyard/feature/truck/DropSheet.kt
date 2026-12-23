package app.woodyard.feature.truck

import app.woodyard.ui.form.FormScope
import app.woodyard.data.model.priceOf
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.components.Notice
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.app.LocalAccess
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.TruckDrop
import app.woodyard.feature.common.asChoices
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.DangerButton
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.overlay.Sheet
import app.woodyard.util.Fmt

/** One buyer on the truck: who, how much, at what rate. [left] is what is still free on the truck. */
@Composable
fun DropSheet(
    drop: TruckDrop?,
    people: List<Person>,
    left: Double,
    onSave: (TruckDrop) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    val buyers = LocalAccess.current.visible(people.filter { it.type == PersonType.Buyer })
    // Without "Prices and rates" the buyer's usual rate is used, unseen; they only type the weight.
    val seeRates = can(Permission.SeeRates)
    Sheet(if (drop == null) "Add buyer" else "Change buyer", onClose) {
        Form(
            defaultValues = mapOf(
                "buyerId" to (drop?.buyerId ?: ""),
                "munn" to Fmt.num((drop?.kg ?: left) / Fmt.KG_PER_MUNN).replace(",", ""),
                "rate" to (drop?.ratePerMunn?.toString() ?: ""),
            ),
            schema = schema {
                required("buyerId", "Choose the buyer")
                positive("munn", "Type the weight")
                if (seeRates) positive("rate", "Type the rate")
            },
            onSubmit = {
                onSave(TruckDrop(data.get("buyerId"), data.number("munn") * Fmt.KG_PER_MUNN, data.number("rate").toLong(), drop?.receivedKg))
                onClose()
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val buyer = register<String>("buyerId")
                SelectField(buyer, "Buyer", "Buyer", buyers.asChoices(), searchHint = "Search factory or brick kiln")
                // Choosing a buyer fills their usual rate (Settings · Usual rates), like a workshop on Stock in.
                LaunchedEffect(buyer.value) {
                    val usual = buyers.firstOrNull { it.id == buyer.value }?.ratePerMunn
                    if (usual != null && watch<String>("rate").isBlank()) setValue("rate", usual.toString())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WeightInput(register("munn"), "Weight", Modifier.weight(1f))
                    if (seeRates) MoneyInput(register("rate"), "Rate per munn", Modifier.weight(1f))
                }
                if (seeRates) DropAmount() else Notice("Price is set by the owner.", "You only type the weight.", icon = WyIcons.Lock)
                Text("Free on truck: ${Fmt.munn(left)}", style = WyType.Muted)
                PrimaryButton(if (drop == null) "Add buyer" else "Save", submit, Modifier.fillMaxWidth(), size = ButtonSize.Block)
                if (drop != null) DangerButton("Remove this buyer", { onRemove(); onClose() }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Weight times rate, live while typing. On its own, so typing redraws only this row. */
@Composable
private fun FormScope.DropAmount() {
    val v = form.read("munn", "rate")
    InfoRow("Amount", Fmt.rs(priceOf(v.number("munn") * Fmt.KG_PER_MUNN, v.number("rate").toLong())), bold = true)
}
