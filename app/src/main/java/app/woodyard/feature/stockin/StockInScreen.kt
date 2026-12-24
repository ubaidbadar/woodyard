package app.woodyard.feature.stockin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.Query
import app.woodyard.data.StockInDraft
import app.woodyard.data.StockInRecord
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.WeightUnit
import app.woodyard.data.mostUsedFirst
import app.woodyard.data.recentStockIns
import app.woodyard.data.useLive
import app.woodyard.data.useQuery
import app.woodyard.feature.common.asChoices
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ChoiceSheet
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TopBarDate
import app.woodyard.ui.components.TopBarPick
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.LocalImeDone
import app.woodyard.ui.form.live
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** People this person may choose from, the ones used most first, and what the last stock ins were like. */
@Stable
internal class RunPeople(val all: List<Person>, val labourers: List<Person>, val workshops: List<Person>, val runs: List<StockInRecord>)

/** Long enough for a good connection; without one the page starts with the plain lists. */
private const val HISTORY_WAIT = 1_500L

/**
 * Stock in = sawdust brought to one warehouse, from workshops or bought for cash, with the labourers who
 * collected it. The usual things are already chosen, so most days only the weights are typed:
 * one page, one form, one save.
 */
@Composable
fun StockInScreen(workshopId: String? = null) {
    val repo = useRepo()
    val router = LocalRouter.current
    val access = LocalAccess.current
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val people = useLive { repo.people() }
    val history = useQuery { withTimeoutOrNull(HISTORY_WAIT) { repo.recentStockIns(repo.entries().first().map { it.id }) }.orEmpty() }
    // Not being able to read old entries is no reason to stop a new one.
    val runs = history.data ?: emptyList<StockInRecord>().takeIf { !history.loading }
    val ready = remember(people.data, runs, access) {
        val all = people.data
        if (all == null || runs == null) null else {
            val seen = access.visible(all)
            RunPeople(
                all,
                seen.filter { it.type == PersonType.Labourer }.mostUsedFirst(runs.flatMap { it.labourerIds }),
                seen.filter { it.type == PersonType.Workshop },
                runs,
            )
        }
    }

    Form(
        defaultValues = remember { startValues() },
        onSubmit = {
            val pickups = data.purchases(people.data.orEmpty())
            val draft = StockInDraft(
                warehouseId = data.get(F.Warehouse),
                date = data.get(F.Date),
                labourerIds = data.get(F.Labourers),
                pickups = pickups,
                costs = data.costs(),
                slipPhotos = data.get(F.Photos),
                note = data.string(F.Note),
            )
            val entry = repo.saveStockIn(draft)
            val total = RunTotal(pickups, wagesOf(pickups, draft.labourerIds, people.data.orEmpty()).values.toList(), draft.costs)
            val city = warehouses.firstOrNull { it.id == draft.warehouseId }?.city.orEmpty()
            router.replace(
                Route.Saved(
                    body = "Stock in is added to $city warehouse. The balances are updated.",
                    rows = listOf(
                        "What" to listOfNotNull(
                            "Stock in",
                            pickups.count { !it.isDirect }.takeIf { it > 0 }?.let { Fmt.count(it, "workshop") },
                            pickups.count { it.isDirect }.takeIf { it > 0 }?.let { Fmt.count(it, "cash purchase") },
                        ).joinToString(" · "),
                        "Weight" to Fmt.munnAndKg(total.kg),
                        "Warehouse" to city,
                        "Total cost" to Fmt.rs(total.cost),
                    ),
                    entryId = entry.id,
                    again = "Add another stock in" to Route.StockIn(),
                ),
            )
        },
    ) {
        // The frame shows at once; the lists come when both people and the last stock ins are here.
        StockInPage(warehouses, Query(ready == null, people.error, ready, people.refetch), workshopId)
        ready?.let { AskedRateSheet(it.all) }
    }
}

@Composable
private fun FormScope.StockInPage(warehouses: List<Warehouse>, people: Query<RunPeople>, workshopId: String?) {
    val router = LocalRouter.current
    val all = people.data?.all.orEmpty()
    val needRate = can(Permission.SeeRates)
    val save: () -> Unit = { if (checkRun(all, needRate)) submit() }
    Screen(
        top = {
            TopBar("Stock in", onBack = { router.back() }) {
                TopBarDate(register(F.Date))
                WarehousePick(warehouses)
            }
        },
        bottom = {
            Column {
                // Above the button, so it is seen even when the red field has scrolled away.
                UndoBar(all)
                FormErrorNotice(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), summarizeFields = true)
                SaveBar { TotalAndSave(all, needRate, save, Modifier.weight(1f)) }
            }
        },
    ) {
        // Keyboard Next on the last box saves, after the same checks as the button.
        CompositionLocalProvider(LocalImeDone provides save) {
            QueryView(people) { StockInRows(it, workshopId) }
            MoreDetails()
        }
    }
}

/**
 * Where it goes, as the city in the top bar; the first warehouse is chosen by itself when the form starts empty.
 * With one warehouse there is nothing to ask.
 */
@Composable
private fun FormScope.WarehousePick(list: List<Warehouse>) {
    val field = register<String>(F.Warehouse)
    LaunchedEffect(list) { if (field.value.isBlank() && list.isNotEmpty()) field.value = list.first().id }
    if (list.size < 2) return
    val chosen = list.firstOrNull { it.id == field.value }
    // Two warehouses in one city need their full names.
    val shown = chosen?.let { w -> if (list.count { it.city == w.city } > 1) w.name else w.city } ?: "Warehouse"
    Overlay(trigger = { TopBarPick(shown, "To warehouse", it.show) }) { tools ->
        ChoiceSheet("To warehouse", list.asChoices(), field.value, field.onChange, tools.hide)
    }
}

/** Long enough to notice a wrong tap. */
private const val UNDO_TIME = 6_000L

/** "Ali Workshop removed · Undo", for a few seconds after a row is taken away. */
@Composable
private fun FormScope.UndoBar(people: List<Person>) {
    val gone = watch<RemovedRow?>(F.Removed) ?: return
    LaunchedEffect(gone) {
        delay(UNDO_TIME)
        setValue(F.Removed, null)
    }
    if (gone.row in watch<List<String>>(F.Rows)) return
    val name = if (isCashRow(gone.row)) tr("Bought with cash") else people.firstOrNull { it.id == gone.row }?.name.orEmpty()
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(rounded(14)).background(Wy.Text)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$name ${tr("removed")}", Modifier.weight(1f), style = ts(14, 500, Wy.Card), maxLines = 1, overflow = TextOverflow.Ellipsis)
        LinkText("Undo", { form.undoRemove() }, Modifier.padding(horizontal = 10.dp), color = Wy.Card)
    }
}

/** The weight and the money so far (a tap shows how it is made up), and the one button, which says what is missing. */
@Composable
private fun FormScope.TotalAndSave(people: List<Person>, needRate: Boolean, save: () -> Unit, button: Modifier) {
    val total = live { total(people) }
    if (total.purchases.isNotEmpty()) Overlay(trigger = { tools ->
        Column(Modifier.widthIn(max = 180.dp).then(if (needRate) Modifier.press(onClick = tools.show) else Modifier)) {
            Text(inUnit(total.kg, watch(F.Unit)), style = WyType.Muted)
            if (needRate) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.rs(total.cost), style = ts(18, 700))
                WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Primary700, modifier = Modifier.rotate(180f))
            }
        }
    }) { tools -> TotalSheet(total, people, tools.hide) }
    val label = when {
        total.purchases.isEmpty() -> "Type a weight to save"
        needRate && total.purchases.any { it.ratePerMunn <= 0 } -> "Add rate"
        else -> "Save"
    }
    PrimaryButton(label, save, button, enabled = total.purchases.isNotEmpty(), loading = loading)
}

/** The weight the way it is being typed. */
private fun inUnit(kg: Double, unit: WeightUnit) = when (unit) {
    WeightUnit.Kg -> Fmt.kg(kg)
    WeightUnit.Munn -> Fmt.munn(kg)
    WeightUnit.Mixed -> Fmt.munnAndKg(kg)
}

/** Everything that must be there before saving. A missing rate or payment opens its own sheet. */
private fun FormScope.checkRun(people: List<Person>, needRate: Boolean): Boolean {
    errors.clear()
    if (watch<String>(F.Warehouse).isBlank()) form.setError(F.Warehouse, "Choose a warehouse")
    val purchases = form.purchases(people)
    if (purchases.isEmpty()) form.setError(F.Rows, "Type the weight")
    if (errors.isNotEmpty()) return false
    val unclear = purchases.firstOrNull { needRate && (it.ratePerMunn <= 0 || !it.paymentIsClear) } ?: return true
    setValue(F.Asking, unclear.id)
    return false
}

/** The rate and payment of the row in [F.Asking]: opened by its text button, or by Save when something is missing there. */
@Composable
private fun FormScope.AskedRateSheet(people: List<Person>) {
    val row = watch<String>(F.Asking)
    val close = { setValue(F.Asking, "") }
    SheetHost(row.ifEmpty { null }, portal = true) { asked ->
        val workshop = people.firstOrNull { it.id == asked }
        RateSheet(workshop?.name ?: "Bought with cash", form.purchase(asked, workshop), workshop, onDone = { form.set(asked, it) }, onClose = close)
    }
}
