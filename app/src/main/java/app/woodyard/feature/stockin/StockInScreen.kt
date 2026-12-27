package app.woodyard.feature.stockin

import app.woodyard.data.model.PartnerRole
import app.woodyard.ui.form.FormSaveBar
import app.woodyard.feature.common.FooterTotal
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.UndoBar
import app.woodyard.feature.common.WarehousePick
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.data.mostUsedFirst
import app.woodyard.data.recentStockIns
import app.woodyard.data.sharedBy
import app.woodyard.data.useLive
import app.woodyard.data.useQuery
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TopBarDate
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.LocalImeDone
import app.woodyard.ui.form.live
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.util.Fmt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** People this person may choose from, the ones used most first, what the last stock ins were like, and the one being [changing]. */
@Stable
internal class RunPeople(val all: List<Person>, val labourers: List<Person>, val workshops: List<Person>, val runs: List<StockInRecord>, val changing: StockInRecord? = null) {
    val byId = all.associateBy { it.id }
    val partners = all.filter { it.partnerRole == PartnerRole.Collect }
    /** Someone collects with you, so each purchase says whose its profit is. */
    val shares = partners.isNotEmpty()

    fun workshop(row: String) = byId[workshopOf(row)]

    /** With who shares in it. What was agreed on a saved stock in stays. */
    fun shared(p: Pickup) = p.sharedBy(byId, changing?.pickups.orEmpty())

    /** The workshop of a row as if the stock in being changed had never been saved, so its bill is not cut from the advance twice. */
    fun before(row: String): Person? = workshop(row)?.let { w ->
        val owed = changing?.pickups.orEmpty().filter { it.workshopId == w.id }.sumOf { it.onAccount }
        w.copy(balance = w.balance + owed, advanceUsed = w.advanceUsed - owed)
    }

    companion object { val None = RunPeople(emptyList(), emptyList(), emptyList(), emptyList()) }
}

/** Long enough for a good connection; without one the page starts with the plain lists. */
private const val HISTORY_WAIT = 1_500L

/**
 * Stock in = sawdust brought to one warehouse, from workshops or bought for cash, with the labourers who
 * collected it. The usual things are already chosen, so most days only the weights are typed:
 * one page, one form, one save. With [stock] it changes that one.
 */
@Composable
fun StockInScreen(workshopId: String? = null, stock: StockInRecord? = null) {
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
                runs, stock,
            )
        }
    }

    Form(
        defaultValues = remember { if (stock != null) savedValues(stock) else startValues() },
        onSubmit = {
            val pickups = data.purchases(ready!!)
            val draft = StockInDraft(
                warehouseId = data.get(F.Warehouse),
                date = data.get(F.Date),
                labourerIds = data.get(F.Labourers),
                pickups = pickups,
                costs = data.costs(),
                slipPhotos = data.get(F.Photos),
                note = data.string(F.Note),
                changes = stock?.id,
            )
            val entry = repo.saveStockIn(draft)
            if (stock != null) {
                // The page under this one is of the entry that was replaced: the new one takes its place.
                router.back()
                router.replace(Route.StockInDetail(entry.id))
                return@Form
            }
            val total = RunTotal(pickups, wagesOf(pickups, draft.labourerIds, ready).values.toList(), draft.costs)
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
        StockInPage(warehouses, Query(ready == null, people.error, ready, people.refetch), workshopId, stock != null)
        ready?.let { AskedRateSheet(it) }
    }
}

@Composable
private fun FormScope.StockInPage(warehouses: List<Warehouse>, people: Query<RunPeople>, workshopId: String?, changing: Boolean) {
    val router = LocalRouter.current
    val all = people.data ?: RunPeople.None
    val needRate = can(Permission.SeeRates)
    val save: () -> Unit = { if (checkRun(all, needRate)) submit() }
    Screen(
        top = {
            TopBar(if (changing) "Edit stock in" else "Stock in", onBack = { router.back() }) {
                TopBarDate(register(F.Date))
                WarehousePick(warehouses, "To warehouse")
            }
        },
        bottom = {
            FormSaveBar(above = { UndoBar { row -> if (isCashRow(row)) tr("Bought with cash") else all.workshop(row)?.name.orEmpty() } }) { TotalAndSave(all, needRate, save, Modifier.weight(1f)) }
        },
    ) {
        // Keyboard Next on the last box saves, after the same checks as the button.
        CompositionLocalProvider(LocalImeDone provides save) {
            QueryView(people) { StockInRows(it, workshopId) }
            StockInMore()
        }
    }
}

/** The weight and the money so far (a tap shows how it is made up), and the one button, which says what is missing. */
@Composable
private fun FormScope.TotalAndSave(people: RunPeople, needRate: Boolean, save: () -> Unit, button: Modifier) {
    val total = live { total(people) }
    if (total.purchases.isNotEmpty()) Overlay(trigger = { tools ->
        FooterTotal(total.kg, total.cost, onClick = tools.show)
    }) { tools -> TotalSheet(total, people.byId, tools.hide) }
    val label = when {
        total.purchases.isEmpty() -> "Type a weight to save"
        needRate && (total.purchases.any { it.ratePerMunn <= 0 }) -> "Add rate"
        else -> "Save"
    }
    PrimaryButton(label, save, button, enabled = total.purchases.isNotEmpty(), loading = loading)
}

/** Everything that must be there before saving. A missing rate or payment opens its own sheet. */
private fun FormScope.checkRun(people: RunPeople, needRate: Boolean): Boolean {
    errors.clear()
    if (watch<String>(F.Warehouse).isBlank()) form.setError(F.Warehouse, "Choose a warehouse")
    val purchases = form.purchases(people)
    if (purchases.isEmpty()) form.setError(RowField.Rows, "Type the weight")
    if (errors.isNotEmpty()) return false
    if (!needRate) return true
    val unclear = purchases.firstOrNull { it.ratePerMunn <= 0 || !it.paymentIsClear }?.id ?: return true
    setValue(RowField.Asking, unclear)
    return false
}

/** The rate and payment of the row in [RowField.Asking]: opened by its text button, or by Save when something is missing there. */
@Composable
private fun FormScope.AskedRateSheet(people: RunPeople) {
    val row = watch<String>(RowField.Asking)
    val close = { setValue(RowField.Asking, "") }
    SheetHost(row.ifEmpty { null }, portal = true) { asked ->
        val workshop = people.before(asked)
        RateSheet(workshop?.name ?: "Bought with cash", people.shared(form.purchase(asked, workshop)), workshop, people.partners, onDone = { form.set(asked, it) }, onClose = close)
    }
}
