package app.woodyard.feature.stockin

import app.woodyard.app.can
import app.woodyard.data.model.Permission
import androidx.compose.runtime.CompositionLocalProvider
import app.woodyard.ui.form.LocalImeDone
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.StockInDraft
import app.woodyard.data.useLive
import app.woodyard.data.Query
import app.woodyard.data.model.Person
import app.woodyard.data.model.Warehouse
import androidx.compose.runtime.compositionLocalOf
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Pickup
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ChipButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.util.Fmt
import java.time.LocalDate

private val stepTitles = listOf("Who is collecting?", "What they picked up", "Check and save")

/** Form field names for a stock in. One [Form] holds all three steps. */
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
    /** Next was pressed on step 2 with something missing: the pick-ups show what. */
    const val Tried = "pickupsTried"
    /** Which chosen labourer is open on step 2. */
    const val Current = "currentLabourer"
    /** false for staff without "Prices and rates": the workshop's usual rate is used, no rate box. */
    const val NeedRate = "needRate"
}

internal val LocalRunPeople = compositionLocalOf<Query<List<Person>>> { error("Outside Stock in") }
internal val LocalRunWarehouses = compositionLocalOf<List<Warehouse>> { error("Outside Stock in") }

private fun StockInDraft?.asValues(workshopId: String?): Map<String, Any?> = mapOf(
    F.Workshop to (workshopId ?: ""),
    F.Tried to false,
    F.Current to 0,
    F.Warehouse to (this?.warehouseId ?: ""),
    F.Date to (this?.date ?: LocalDate.now()),
    F.Labourers to (this?.labourerIds ?: emptyList<String>()),
    F.Pickups to (this?.pickups ?: emptyList<Pickup>()),
    F.Costs to (this?.costs ?: emptyList<Cost>()),
    F.Photos to (this?.slipPhotos ?: emptyList<String>()),
    F.Note to (this?.note ?: ""),
)

/**
 * Stock in = one collection run: several labourers, each picks up from one or more workshops,
 * all bring sawdust to one warehouse. Three short steps, one form, one save.
 */
@Composable
fun StockInScreen(draft: StockInDraft? = null, startStep: Int = 1, workshopId: String? = null) {
    val repo = useRepo()
    val router = LocalRouter.current
    var step by rememberSaveable { mutableIntStateOf(startStep) }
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
            val total = d.pickups.sumOf { it.bill } + d.costs.sumOf { it.amount } + wagesOf(d.pickups, people.data.orEmpty()).values.sum()
            val city = warehouses.firstOrNull { it.id == d.warehouseId }?.city.orEmpty()
            router.replace(
                Route.Saved(
                    body = "Stock in is added to $city warehouse. The balances are updated.",
                    rows = listOf(
                        "What" to "Stock in · ${Fmt.count(d.pickups.map { it.workshopId }.distinct().size, "workshop")}",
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
        CompositionLocalProvider(LocalRunPeople provides people, LocalRunWarehouses provides warehouses) {
            StockInSteps(step, { step = it }, router)
        }
    }
}

@Composable
private fun FormScope.StockInSteps(current: Int, changeStep: (Int) -> Unit, router: app.woodyard.navigation.Router) {
    app.woodyard.platform.SystemBackHandler(current > 1 && router.current is Route.StockIn) {
        changeStep(current - 1)
    }
    Screen(
        step = current,
        top = {
            Column {
                TopBar("Stock in", onBack = { if (current > 1) changeStep(current - 1) else router.back() })
                StepHeader(current, 3, stepTitles[current - 1])
            }
        },
        bottom = {
            SaveBar(padding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 20.dp)) {
                if (current > 1) ChipButton("Back", { changeStep(current - 1) })
                Spacer(Modifier.weight(1f))
                if (current == 2) {
                    // "Save and add Nadeem" while labourers are left, then "Next".
                    val next = nextLabourerName()
                    PrimaryButton(if (next != null) "Save and add $next" else "Next", { if (nextLabourer() && checkStep(2)) changeStep(current + 1) })
                } else if (current < 3) PrimaryButton("Next", { if (checkStep(current)) changeStep(current + 1) })
                else PrimaryButton("Save", submit, loading = loading)
            }
        },
        spacing = if (current == 1) 14.dp else 10.dp,
    ) {
        // Keyboard Next on the last box of a step goes to the next step; on step 3 it saves.
        CompositionLocalProvider(LocalImeDone provides {
            when (current) {
                1 -> if (checkStep(1)) changeStep(current + 1)
                2 -> if (nextLabourer() && checkStep(2)) changeStep(current + 1)
                else -> submit()
            }
        }) {
            when (current) {
                1 -> WhoStep()
                2 -> PickupsStep()
                else -> CheckStep()
            }
        }
    }
}

/** Small checks before moving to the next step; errors show under the field. */
private fun FormScope.checkStep(step: Int): Boolean {
    errors.clear()
    when (step) {
        1 -> {
            if (watch<String>(F.Warehouse).isBlank()) form.setError(F.Warehouse, "Choose a warehouse")
            if (watch<List<String>>(F.Labourers).isEmpty()) form.setError(F.Labourers, "Choose at least one labourer")
        }
        2 -> {
            val list = watch<List<Pickup>>(F.Pickups)
            if (list.isEmpty()) form.setError(F.Pickups, "Add at least one pick-up")
            else if (list.any { !it.isComplete(watch(F.NeedRate)) }) {
                form.setValue(F.Tried, true)
                form.setError(F.Pickups, "Fill in the workshop, weight and rate in red below")
            }
        }
    }
    return errors.isEmpty()
}
