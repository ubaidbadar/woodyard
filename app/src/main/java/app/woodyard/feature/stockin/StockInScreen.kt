package app.woodyard.feature.stockin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.useRepo
import app.woodyard.data.Query
import app.woodyard.data.StockInDraft
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.LocalImeDone
import app.woodyard.ui.theme.WySize
import app.woodyard.util.Fmt
import java.time.LocalDate

/** Form field names for a stock in. */
internal object F {
    const val Warehouse = "warehouseId"
    const val Date = "date"
    const val Labourers = "labourerIds"
    const val Pickups = "pickups"
    const val Costs = "costs"
    const val Photos = "photos"
    const val Note = "note"
    /** Workshop chosen before Stock in opened (from its ledger); new pick-ups start with it. */
    const val Workshop = "presetWorkshopId"
    /** Save was pressed with something missing: the purchases show what. */
    const val Tried = "pickupsTried"
    /** The one pick-up shown in full; the others are a line each. */
    const val Open = "openPickupId"
    /** false for staff without "Prices and rates": the workshop's usual rate is used, no rate box. */
    const val NeedRate = "needRate"
}

internal val LocalRunPeople = compositionLocalOf<Query<List<Person>>> { error("Outside Stock in") }

private fun StockInDraft?.asValues(workshopId: String?): Map<String, Any?> = mapOf(
    F.Workshop to (workshopId ?: ""),
    F.Tried to false,
    F.Open to "",
    F.Warehouse to (this?.warehouseId ?: ""),
    F.Date to (this?.date ?: LocalDate.now()),
    F.Labourers to (this?.labourerIds ?: emptyList<String>()),
    F.Pickups to (this?.pickups ?: emptyList<Pickup>()),
    F.Costs to (this?.costs ?: emptyList<Cost>()),
    F.Photos to (this?.slipPhotos ?: emptyList<String>()),
    F.Note to (this?.note ?: ""),
)

/**
 * Stock in = sawdust bought for one warehouse, from one or more workshops or as cash purchases,
 * with the labourers who collected it, if any. One page, one form, one save.
 */
@Composable
fun StockInScreen(draft: StockInDraft? = null, workshopId: String? = null) {
    val repo = useRepo()
    val router = LocalRouter.current
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val people = useLive { repo.people() }

    Form(
        defaultValues = draft.asValues(workshopId) + (F.NeedRate to can(Permission.SeeRates)),
        onSubmit = {
            val d = StockInDraft(
                warehouseId = data.get(F.Warehouse),
                date = data.get(F.Date),
                labourerIds = data.get(F.Labourers),
                pickups = data.get(F.Pickups),
                costs = data.get(F.Costs),
                slipPhotos = data.get(F.Photos),
                note = data.string(F.Note),
            )
            val entry = repo.saveStockIn(d)
            val total = d.pickups.sumOf { it.bill } + d.costs.sumOf { it.amount } + wagesOf(d.pickups, d.labourerIds, people.data.orEmpty()).values.sum()
            val city = warehouses.firstOrNull { it.id == d.warehouseId }?.city.orEmpty()
            router.replace(
                Route.Saved(
                    body = "Stock in is added to $city warehouse. The balances are updated.",
                    rows = listOf(
                        "What" to listOfNotNull(
                            "Stock in",
                            d.pickups.filterNot { it.isDirect }.map { it.workshopId }.distinct().size.takeIf { it > 0 }?.let { Fmt.count(it, "workshop") },
                            d.pickups.count { it.isDirect }.takeIf { it > 0 }?.let { Fmt.count(it, "cash purchase") },
                        ).joinToString(" · "),
                        "Weight" to Fmt.munn(d.pickups.sumOf { it.kg }),
                        "Warehouse" to city,
                        "Total cost" to Fmt.rs(total),
                    ),
                    entryId = entry.id,
                    again = "Add another stock in" to Route.StockIn(),
                ),
            )
        },
    ) {
        CompositionLocalProvider(LocalRunPeople provides people) { StockInPage(warehouses) }
    }
}

@Composable
private fun FormScope.StockInPage(warehouses: List<Warehouse>) {
    val router = LocalRouter.current
    val save: () -> Unit = { if (checkRun()) submit() }
    Screen(
        top = { TopBar("Stock in", onBack = { router.back() }) },
        bottom = {
            Column {
                // Above the button, so it is seen even when the red field has scrolled away.
                FormErrorNotice(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), summarizeFields = true)
                SaveBar { PrimaryButton("Save", save, Modifier.weight(1f), loading = loading) }
            }
        },
        spacing = WySize.FormGap,
    ) {
        // Keyboard Next on the last box saves, after the same checks as the button.
        CompositionLocalProvider(LocalImeDone provides save) {
            RunFields(warehouses)
            Pickups()
            RunTotals()
        }
    }
}

/** Everything that must be filled before saving; errors show under the fields. */
private fun FormScope.checkRun(): Boolean {
    errors.clear()
    if (watch<String>(F.Warehouse).isBlank()) form.setError(F.Warehouse, "Choose a warehouse")
    val pickups = watch<List<Pickup>>(F.Pickups)
    if (pickups.isEmpty() || pickups.any { !it.isComplete(watch(F.NeedRate)) }) {
        form.setValue(F.Tried, true)
        form.setError(F.Pickups, "Fill in the boxes in red")
        pickups.firstOrNull { !it.isComplete(watch(F.NeedRate)) }?.let { form.setValue(F.Open, it.id) }
    }
    return errors.isEmpty()
}
