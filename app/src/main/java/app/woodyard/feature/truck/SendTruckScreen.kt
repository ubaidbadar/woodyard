package app.woodyard.feature.truck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.Query
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Permission
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.priceOf
import app.woodyard.data.startBuyers
import app.woodyard.data.useLive
import app.woodyard.feature.common.FooterTotal
import app.woodyard.feature.common.MoreDetails
import app.woodyard.feature.common.OtherCosts
import app.woodyard.feature.common.PhotosField
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.UndoBar
import app.woodyard.feature.common.UnitTabs
import app.woodyard.feature.common.WarehousePick
import app.woodyard.feature.common.WeightRow
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.rateLabel
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.ChoiceSheet
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.LabelRow
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TopBarDate
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.LocalImeDone
import app.woodyard.ui.form.live
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** How many trucks used lately wait under the number box. */
private const val LAST_TRUCKS = 6

/**
 * Send truck = sawdust sold out of one warehouse to one or more buyers. One page, like Stock in: the truck, a weight
 * for each buyer, one button. The usual buyers and their rates are already there. With [truck] it changes that truck;
 * [buyerId] puts that buyer first.
 */
@Composable
fun SendTruckScreen(truck: Truck? = null, buyerId: String? = null) {
    val repo = useRepo()
    val router = LocalRouter.current
    val access = LocalAccess.current
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val people = useLive { repo.people() }
    val trucks = useLive { repo.trucks() }
    // Not being able to read old trucks is no reason to stop a new one.
    val last = trucks.data ?: emptyList<Truck>().takeIf { trucks.error != null }
    val ready = remember(people.data, last, access) {
        val all = people.data
        if (all == null || last == null) null
        else TruckPeople(all, access.visible(all).filter { it.type == PersonType.Buyer }, last, truck)
    }

    Form(
        defaultValues = remember { truckValues(truck) },
        onSubmit = {
            val sent = repo.sendTruck(data.draft(ready!!, truck?.id))
            // A changed truck goes back to its own page, which already shows the new figures.
            if (truck != null) router.back()
            else router.replace(
                Route.Saved(
                    body = "The truck is on the road. The buyers' balances are updated.",
                    rows = listOfNotNull(
                        "Truck" to sent.number,
                        "Weight" to Fmt.munnAndKg(sent.kg),
                        "Buyers" to "${sent.drops.size}",
                        ("Sale" to Fmt.rs(sent.sale)).takeIf { access.can(Permission.SeeRates) },
                        ("Profit" to Fmt.rs(sent.profit)).takeIf { access.can(Permission.SeeProfit) },
                    ),
                    again = "Open truck" to Route.TruckDetail(sent.id),
                ),
            )
        },
    ) {
        TruckPage(warehouses, Query(ready == null, people.error, ready, people.refetch), truck, buyerId)
        ready?.let { AskedRateSheet(it) }
    }
}

@Composable
private fun FormScope.TruckPage(warehouses: List<Warehouse>, people: Query<TruckPeople>, truck: Truck?, buyerId: String?) {
    val router = LocalRouter.current
    val needRate = can(Permission.SeeRates)
    val ready = people.data
    val save: () -> Unit = { if (ready != null && checkTruck(ready, needRate)) submit() }
    Screen(
        top = {
            TopBar(if (truck == null) "Send truck" else "Edit truck", onBack = { router.back() }) {
                TopBarDate(register(T.Date))
                WarehousePick(warehouses, "From warehouse")
            }
        },
        bottom = {
            Column {
                UndoBar { ready?.name(it).orEmpty() }
                FormErrorNotice(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), summarizeFields = true)
                SaveBar { if (ready != null) TotalAndSend(ready, warehouses, truck, needRate, save, Modifier.weight(1f)) }
            }
        },
    ) {
        // Keyboard Next on the last box sends, after the same checks as the button.
        CompositionLocalProvider(LocalImeDone provides save) {
            QueryView(people) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    TruckNumber(it.trucks, suggest = truck == null)
                    Buyers(it, truck == null, buyerId)
                }
            }
            PhotosField("Weighbridge slip", "Add slip photo")
            TruckMore(ready)
        }
    }
}

// ---------- The truck ----------

/** The number, and the trucks used lately: one tap fills the number, the driver and the owner. */
@Composable
private fun FormScope.TruckNumber(trucks: List<Truck>, suggest: Boolean) {
    val number = register<String>(T.Number)
    val last = remember(trucks) { trucks.filter { it.number.isNotBlank() }.distinctBy { it.number }.take(LAST_TRUCKS) }
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        TextInput(number, "Truck number", placeholder = "LES-4521")
        if (suggest && last.isNotEmpty()) ScrollRow {
            last.forEach { t ->
                Chip(t.number, number.value.trim().equals(t.number, ignoreCase = true), {
                    number.onChange(t.number); setValue(T.Driver, t.driver); setValue(T.Owner, t.ownerId.orEmpty())
                })
            }
        }
    }
}

// ---------- Who buys it ----------

@Composable
private fun FormScope.Buyers(people: TruckPeople, new: Boolean, buyerId: String?) {
    var started by remember { mutableStateOf(!new) }
    LaunchedEffect(Unit) {
        if (new && watch<List<String>>(RowField.Rows).isEmpty()) people.trucks.startBuyers(people.buyers, buyerId).forEach { form.addBuyer(it) }
        started = true
    }
    val rows = watch<List<String>>(RowField.Rows)
    Column {
        LabelRow("Who buys it") { AddBuyer(people, rows) { EndIconButton(WyIcons.Plus, "Add buyer", it) } }
        UnitTabs()
        Spacer(Modifier.height(WySize.LabelGap))
        if (rows.isNotEmpty()) Card {
            Rows(rows, { it }) { row, last ->
                WeightRow(row, people.name(row), last) { drop(row, people).let { rateLabel(it.ratePerMunn, it.kg) } }
            }
        } else if (started) AddBuyer(people, rows) { open ->
            Card(onClick = open) { ListRow("No buyer yet", subtitle = "Tap to choose who buys it", last = true) }
        }
    }
}

/** Opens the other buyers, or a new one. The new row takes the cursor. */
@Composable
private fun FormScope.AddBuyer(people: TruckPeople, rows: List<String>, trigger: @Composable (open: () -> Unit) -> Unit) {
    Overlay(trigger = { trigger(it.show) }) { tools ->
        ChoiceSheet(
            "Choose the buyer", people.buyers.filterNot { it.id in rows }.asChoices(), selected = null,
            onPick = { setValue(RowField.Added, form.addBuyer(it)) }, onClose = tools.hide,
            searchHint = "Search factory or brick kiln",
            addLabel = "New buyer".takeIf { can(Permission.EditPeople) },
            addForm = { choose -> QuickPersonForm(PersonType.Buyer) { choose(it.id) } },
        )
    }
}

/** The rate of the row in [RowField.Asking]: opened by its text button, or by the main button when it is missing. */
@Composable
private fun FormScope.AskedRateSheet(people: TruckPeople) {
    val close = { setValue(RowField.Asking, "") }
    SheetHost(watch<String>(RowField.Asking).ifEmpty { null }, portal = true) { row ->
        RateSheet(people.name(row), form.drop(row, people), people.usualRate(row), onDone = { setValue(rateCell(row), it) }, onClose = close)
    }
}

/** Nothing changes on the page until "Done". */
@Composable
private fun RateSheet(name: String, drop: TruckDrop, usual: Long, onDone: (String) -> Unit, onClose: () -> Unit) {
    Sheet("Rate", onClose) {
        Form(
            defaultValues = mapOf("rate" to (drop.ratePerMunn.takeIf { it > 0 }?.toString() ?: "")),
            schema = schema { positive("rate", "Type the rate") },
            onSubmit = { onDone(data.string("rate")); onClose() },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
                Text(name, style = WyType.Section)
                MoneyInput(
                    register("rate"), "Rate per munn",
                    hint = if (usual > 0) "${tr("Usual rate")} ${Fmt.rs(usual)}. ${tr("A new rate is kept for next time.")}" else null,
                )
                Bill(drop.kg)
                PrimaryButton("Done", submit, Modifier.fillMaxWidth(), size = ButtonSize.Block)
            }
        }
    }
}

/** Weight times rate, live while typing. On its own, so typing redraws only this row. */
@Composable
private fun FormScope.Bill(kg: Double) {
    val bill = priceOf(kg, form.read("rate").number("rate").toLong())
    if (bill > 0) InfoRow("Bill", Fmt.rs(bill), bold = true)
}

// ---------- Driver, rent and the rest ----------

@Composable
private fun FormScope.TruckMore(people: TruckPeople?) {
    val driver = live { read(T.Driver).string(T.Driver) }
    val spent = live {
        val v = read(T.Loading, T.Rent, T.Costs)
        v.number(T.Loading).toLong() + v.number(T.Rent).toLong() + v.get<List<Cost>>(T.Costs).sumOf { it.amount }
    }
    MoreDetails(
        listOfNotNull(driver.ifEmpty { null }, money(Permission.SeeRates, Fmt.rs(spent)).takeIf { spent > 0 }),
        empty = "Driver, truck rent, loading, other costs",
    ) {
        val owners = people?.all.orEmpty().filter { it.type == PersonType.TruckOwner }
        TextInput(register(T.Driver), "Driver")
        SelectField(register<String>(T.Owner), "Truck owner", "Truck owner", owners.asChoices())
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            MoneyInput(register(T.Loading), "Loading labour", Modifier.weight(1f))
            MoneyInput(register(T.Rent), "Truck rent", Modifier.weight(1f))
        }
        val rent = live { read(T.Rent).number(T.Rent) > 0 }
        if (rent) LabeledField("Who pays the rent") { SegmentedTabs(register<RentBy>(T.RentBy), RentBy.entries.map { it to it.label }) }
        OtherCosts()
        WeightInput(register(T.Munn), "Total weight on truck", hint = "Only when it is more than the buyers get")
    }
}

// ---------- Total and save ----------

/** The weight and the sale so far (a tap shows the profit), and the one button, which says what is missing. */
@Composable
private fun FormScope.TotalAndSend(people: TruckPeople, warehouses: List<Warehouse>, truck: Truck?, needRate: Boolean, save: () -> Unit, button: Modifier) {
    val warehouseId = watch<String>(T.Warehouse)
    // A truck being changed keeps the cost it was sent at.
    val average = truck?.takeIf { it.warehouseId == warehouseId }?.avgCostPerMunn
        ?: warehouses.firstOrNull { it.id == warehouseId }?.avgCostPerMunn ?: 0
    val total = live { truckTotal(people, average) }
    if (total.drops.isNotEmpty()) Overlay(trigger = { FooterTotal(total.kg, total.sale, it.show) }) { tools -> SaleSheet(total, people, tools.hide) }
    val label = when {
        total.drops.isEmpty() -> "Type a weight to send"
        needRate && total.drops.any { it.ratePerMunn <= 0 } -> "Add rate"
        truck != null -> "Save"
        else -> "Send truck"
    }
    PrimaryButton(label, save, button, enabled = total.drops.isNotEmpty(), loading = loading)
}

/** How the sale is made up, and what is left of it. */
@Composable
private fun SaleSheet(total: TruckTotal, people: TruckPeople, onClose: () -> Unit) {
    Sheet("Total sale", onClose) {
        SumLine("Total weight", "${Fmt.kg(total.kg)} = ${Fmt.munnAndKg(total.kg)}")
        total.drops.forEach { d -> SumLine(people.name(d.buyerId), Fmt.rs(d.amount), "${Fmt.munnAndKg(d.kg)} × ${Fmt.rs(d.ratePerMunn)}") }
        SumLine("Sale", Fmt.rs(total.sale))
        if (can(Permission.SeeProfit)) {
            SumLine("Cost of sawdust", "− ${Fmt.rs(total.sawdust)}", "${Fmt.munnAndKg(total.kg)} × ${Fmt.rs(total.averageCost)}")
            if (total.loading > 0) SumLine("Loading labour", "− ${Fmt.rs(total.loading)}")
            if (total.rent > 0) SumLine("Truck rent", "− ${Fmt.rs(total.rent)}")
            total.costs.forEach { SumLine(it.label, "− ${Fmt.rs(it.amount)}") }
            ProfitTotal(total.profit)
        }
    }
}

/** Everything that must be there before sending. A missing rate opens its own sheet. */
private fun FormScope.checkTruck(people: TruckPeople, needRate: Boolean): Boolean {
    errors.clear()
    val total = form.truckTotal(people, 0)
    if (watch<String>(T.Warehouse).isBlank()) form.setError(T.Warehouse, "Choose a warehouse")
    if (watch<String>(T.Number).isBlank()) form.setError(T.Number, "Type the truck number")
    if (total.drops.isEmpty()) form.setError(RowField.Rows, "Type the weight")
    if (total.sold > total.kg + 0.01) form.setError(T.Munn, "Buyers get more than is on the truck")
    if (errors.isNotEmpty()) return false
    val unclear = watch<List<String>>(RowField.Rows).firstOrNull { row -> needRate && form.drop(row, people).let { it.kg > 0 && it.ratePerMunn <= 0 } } ?: return true
    setValue(RowField.Asking, unclear)
    return false
}
