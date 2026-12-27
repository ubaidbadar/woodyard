package app.woodyard.feature.truck

import app.woodyard.data.model.Person
import app.woodyard.data.sourceName
import app.woodyard.data.Lot
import app.woodyard.data.paidOn
import app.woodyard.data.take
import app.woodyard.data.wholeAverage
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.ChipField
import app.woodyard.feature.stockin.set
import app.woodyard.feature.stockin.purchase
import app.woodyard.feature.stockin.isCashRow
import app.woodyard.feature.stockin.RateSheet as PurchaseSheet
import app.woodyard.data.model.rentShare
import app.woodyard.app.tr
import app.woodyard.feature.common.AddRowsSheet
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.woodyard.ui.components.SubmitButton
import app.woodyard.ui.form.FormSaveBar
import app.woodyard.feature.common.RateInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.useRepo
import app.woodyard.data.Query
import app.woodyard.data.model.Permission
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.priceOf
import app.woodyard.data.startBuyers
import app.woodyard.data.useLive
import app.woodyard.feature.common.FooterTotal
import app.woodyard.feature.common.MoreDetails
import app.woodyard.feature.common.OtherCosts
import app.woodyard.feature.common.PhotosField
import app.woodyard.feature.common.INSIDE
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.RowsCard
import app.woodyard.feature.common.UndoBar
import app.woodyard.feature.common.WarehousePick
import app.woodyard.feature.common.WeightRow
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.otherCosts
import app.woodyard.feature.common.rateLabel
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.LabelRow
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.components.TopBarDate
import app.woodyard.ui.components.underHeader
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.Form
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
 * Send truck = sawdust sold out of one warehouse to one or more buyers. One page, like Stock in: a weight for each buyer, what
 * they pay now, one button. The truck's number is not needed, so it waits in "More details". The usual buyers and their rates
 * are already there. With [truck] it changes that truck;
 * [buyerId] puts that buyer first.
 */
@Composable
fun SendTruckScreen(truck: Truck? = null, buyerId: String? = null) {
    val repo = useRepo()
    val router = LocalRouter.current
    val access = LocalAccess.current
    val warehouses = useLive { repo.warehouses() }.data
    val lots = useLive { repo.lots() }.data.orEmpty()
    val people = useLive { repo.people() }
    val trucks = useLive { repo.trucks() }
    // Not being able to read old trucks is no reason to stop a new one.
    val last = trucks.data ?: emptyList<Truck>().takeIf { trucks.error != null }
    val inside = useLive { repo.insideRate() }
    val ready = remember(people.data, last, inside.data, access) {
        val all = people.data
        if (all == null || last == null || inside.loading) null
        else TruckPeople(all, access.visible(all), last.filter { it.soldTo == null }, inside.data ?: 0, truck)
    }

    Form(
        defaultValues = remember { truckValues(truck) },
        onSubmit = {
            val sent = repo.sendTruck(data.draft(ready!!, truck?.id))
            val paid = sent.drops.sumOf(sent::paidOn)
            // A changed truck goes back to its own page, which already shows the new figures.
            if (truck != null) router.back()
            else router.replace(
                Route.Saved(
                    body = "The truck is on the road. The buyers' balances are updated.",
                    rows = listOfNotNull(
                        ("Truck" to sent.number).takeIf { sent.number.isNotEmpty() },
                        "Weight" to Fmt.munnAndKg(sent.kg),
                        "Buyers" to "${sent.drops.size}",
                        ("Sale" to Fmt.rs(sent.sale)).takeIf { access.can(Permission.SeeRates) },
                        ("Buyer paid" to Fmt.rs(paid)).takeIf { paid > 0 && access.can(Permission.SeeRates) },
                        ((if (sent.money.partners) "Your profit" else "Profit") to Fmt.rsMinus(sent.profit)).takeIf { access.can(Permission.SeeProfit) },
                    ),
                    again = "Open truck" to Route.TruckDetail(sent.id),
                ),
            )
        },
    ) {
        TruckPage(warehouses.orEmpty(), lots, Query(ready == null || warehouses == null, people.error, ready.takeIf { warehouses != null }, people.refetch), truck, buyerId)
        ready?.let { AskedRateSheet(it, truck == null) }
    }
}

@Composable
private fun FormScope.TruckPage(warehouses: List<Warehouse>, lots: List<Lot>, people: Query<TruckPeople>, truck: Truck?, buyerId: String?) {
    val router = LocalRouter.current
    val needRate = can(Permission.SeeRates)
    val ready = people.data
    val takes = needRate && can(Permission.AddMoney)
    val save: () -> Unit = { if (ready != null && checkTruck(ready, needRate, takes)) submit() }
    Screen(
        top = {
            TopBar(if (truck == null) "Send truck" else "Edit truck", onBack = { router.back() }) {
                TopBarDate(register(T.Date))
                // A new truck starts the way the last one was filled, and at the workshops when there is no stock. One that was filled there stays so.
                if (truck?.straight != true) WarehousePick(
                    warehouses, "From",
                    first = if (ready == null) null else if (ready.trucks.firstOrNull()?.straight == true || warehouses.none { it.stockKg > 0 }) WORKSHOPS else warehouses.first().id,
                    other = (WORKSHOPS to "Workshops").takeIf { truck == null },
                )
            }
        },
        bottom = {
            FormSaveBar(above = { UndoBar { if (isCashRow(it)) tr("Bought with cash") else ready?.name(it).orEmpty() } }) {
                if (ready != null) TotalAndSend(ready, warehouses, lots, truck, needRate, save, Modifier.weight(1f))
            }
        },
    ) {
        // Keyboard Next on the last box sends, after the same checks as the button.
        CompositionLocalProvider(LocalImeDone provides save) {
            QueryView(people) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (watch<String>(T.Warehouse)) {
                        "" -> SkeletonList(3)
                        WORKSHOPS -> StraightRows(it, truck == null, buyerId)
                        else -> Buyers(it, truck == null, buyerId)
                    }
                }
            }
            PhotosField("Weighbridge slip", "Add slip photo")
            TruckMore(ready, truck == null)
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
    val started = started(new) { people.trucks.startBuyers(people.buyers, buyerId).forEach { form.addBuyer(it) } }
    val rows = watch<List<String>>(RowField.Rows)
    Column {
        LabelRow("Who buys it", Modifier.underHeader()) { AddBuyer(people, rows) { EndIconButton(WyIcons.Plus, "Add buyer", it) } }
        RowsCard(rows, empty = {
            if (started) AddBuyer(people, rows) { ListRow("No buyer yet", subtitle = "Tap to choose who buys it", last = true, onClick = it) }
        }) { row, last ->
            WeightRow(row, people.name(row), last) { drop(row, people).let { rateLabel(it.ratePerMunn, it.kg) } }
        }
    }
    // A buyer without a weight is not on the truck.
    BuyersPay(people, live { watch<List<String>>(RowField.Rows).filter { drop(it, people).kg > 0 } }) { drop(it, people) }
}

/** Fills the list of a new truck with the usual rows, also after another place was chosen at the top; true once that is done. */
@Composable
internal fun FormScope.started(new: Boolean, fill: () -> Unit): Boolean {
    var done by remember { mutableStateOf(!new) }
    LaunchedEffect(Unit) {
        if (!new) return@LaunchedEffect
        setValue(RowField.Removed, null)
        setValue(RowField.Rows, emptyList<String>())
        fill()
        done = true
    }
    return done
}

/** Opens the other buyers, or a new one. */
@Composable
private fun FormScope.AddBuyer(people: TruckPeople, rows: List<String>, trigger: @Composable (open: () -> Unit) -> Unit) {
    Overlay(trigger = { trigger(it.show) }) { tools ->
        AddRowsSheet(
            "Choose buyers", "buyer", people.buyers.filterNot { it.id in rows }.asChoices(), { form.addBuyer(it) }, tools.hide,
            searchHint = "Search factory or brick kiln",
            addLabel = "New buyer".takeIf { can(Permission.EditPeople) },
            addForm = { choose -> QuickPersonForm(PersonType.Buyer) { choose(it.id) } },
        )
    }
}

/** The rate of the row in [RowField.Asking]: opened by its text button, or by the main button when it is missing. */
@Composable
private fun FormScope.AskedRateSheet(people: TruckPeople, new: Boolean) {
    val close = { setValue(RowField.Asking, "") }
    SheetHost(watch<String>(RowField.Asking).ifEmpty { null }, portal = true) { row ->
        when {
            watch<String>(T.Warehouse) != WORKSHOPS -> form.drop(row, people).let { d ->
                RateSheet(people.name(row), d.kg, d.ratePerMunn, people.usualRate(row), onDone = { setValue(rateCell(row), it) }, onClose = close)
            }
            row == SALE || row == INSIDE -> SideRateSheet(row, people, new, close)
            else -> people.byId[row].let { workshop ->
                PurchaseSheet(workshop?.name ?: "Bought with cash", people.shared(form.purchase(row, workshop)), workshop, people.partners, onDone = { form.set(row, it) }, onClose = close)
            }
        }
    }
}

/** Nothing changes on the page until "Done". */
@Composable
internal fun RateSheet(name: String, kg: Double, rate: Long, usual: Long, onDone: (String) -> Unit, onClose: () -> Unit) {
    Sheet("Rate", onClose) {
        Form(
            defaultValues = mapOf("rate" to (rate.takeIf { it > 0 }?.toString() ?: "")),
            schema = schema { positive("rate", "Type the rate") },
            onSubmit = { onDone(data.string("rate")); onClose() },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
                Text(name, style = WyType.Section)
                RateInput(usual.takeIf { it > 0 })
                Bill(kg)
                SubmitButton("Done", submit)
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
private fun FormScope.TruckMore(people: TruckPeople?, new: Boolean) {
    val straight = watch<String>(T.Warehouse) == WORKSHOPS
    val number = live { read(T.Number).string(T.Number).uppercase() }
    val driver = live { read(T.Driver).string(T.Driver) }
    val less = live { read(T.Less).number(T.Less).toLong() }.takeIf { straight } ?: 0
    val spent = live {
        val v = read(T.Loading, T.Rent, T.Costs)
        // Truck rent has its own box on the page of a truck filled at the workshops.
        (if (straight) 0 else v.number(T.Loading).toLong() + v.number(T.Rent).toLong()) + v.otherCosts().sumOf { it.amount }
    }
    MoreDetails(
        listOfNotNull(
            number.ifEmpty { null }, driver.ifEmpty { null }, money(Permission.SeeRates, Fmt.rs(spent)).takeIf { spent > 0 },
            "${tr("Buyer pays less")} ${money(Permission.SeeRates, Fmt.rs(less))}".takeIf { less > 0 },
        ),
        empty = if (straight) "Truck number, driver, other costs" else "Truck number, driver, rent, other costs",
    ) {
        TruckNumber(people?.trucks.orEmpty(), suggest = new)
        val suppliers = people?.suppliers.orEmpty()
        if (straight && suppliers.isNotEmpty()) ChipField(register<String>(T.Supply), "Who sells it with you", suppliers.map { it.id to it.name } + ("" to "Only me"))
        val owners = people?.all.orEmpty().filter { it.type == PersonType.TruckOwner }
        TextInput(register(T.Driver), "Driver")
        SelectField(register<String>(T.Owner), "Truck owner", "Truck owner", owners.asChoices())
        if (!straight) Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            MoneyInput(register(T.Loading), "Loading labour", Modifier.weight(1f))
            MoneyInput(register(T.Rent), "Truck rent", Modifier.weight(1f))
        }
        val rent = live { read(T.Rent).number(T.Rent) > 0 }
        if (rent) LabeledField("Who pays the rent") { SegmentedTabs(register<RentBy>(T.RentBy), RentBy.entries.map { it to it.label }) }
        OtherCosts()
        if (!straight) WeightInput(register(T.Munn), "Total weight on truck", hint = "Only when it is more than the buyers get")
        else if (can(Permission.SeeRates)) MoneyInput(register(T.Less), "Buyer pays less by", hint = "When you let some of the bill go")
    }
}

// ---------- Total and save ----------

/** The weight and the sale so far, or your profit once a truck has partners (a tap shows how it is made up), and the one button, which says what is missing. */
@Composable
private fun FormScope.TotalAndSend(people: TruckPeople, warehouses: List<Warehouse>, lots: List<Lot>, truck: Truck?, needRate: Boolean, save: () -> Unit, button: Modifier) {
    val warehouseId = watch<String>(T.Warehouse)
    // A truck being changed keeps the cost it was sent at.
    val average = truck?.takeIf { it.warehouseId == warehouseId }?.avgCostPerMunn
        ?: warehouses.firstOrNull { it.id == warehouseId }.wholeAverage
    // What a truck being changed took is back before it leaves again; its parts stay as they are while its weight does.
    val from = warehouses.firstOrNull { it.id == warehouseId }
    val now = live { truck(people, average) { kg -> if (truck != null && truck.warehouseId == warehouseId && truck.kg == kg) truck.parts else from?.let { lots.take(it, minOf(kg, it.stockKg)).parts }.orEmpty() } }
    // Not "drops": a truck filled at the workshops can have a weight before it has a buyer.
    val filled = now.straight || now.drops.isNotEmpty()
    val profit = warehouseId == WORKSHOPS && can(Permission.SeeProfit) && can(Permission.SeeRates)
    val priced = now.priced
    if (filled) Overlay(trigger = {
        when {
            !profit -> FooterTotal(now.kg, now.sale, onClick = it.show)
            !priced -> FooterTotal(now.kg, now.totalCost, "Total cost", onClick = it.show)
            else -> FooterTotal(now.kg, now.profit, if (now.profit < 0) "Loss" else if (now.money.partners) "Your profit" else "Profit", profit = true, onClick = it.show)
        }
    }) { tools ->
        if (profit && priced && now.money.partners) Sheet("Who gets what", tools.hide) {
            ShareLines(now, people.byId)
            SideLines(now, people.byId)
        } else SaleSheet(now, people, tools.hide)
    }
    val label = when {
        !filled -> "Type a weight to send"
        needRate && live { unclear(people, truck(people, average)) != null } -> "Add rate"
        truck != null -> "Save"
        else -> "Send truck"
    }
    PrimaryButton(label, save, button, enabled = filled, loading = loading)
}

/** Every rate is there, so a sale and a profit can be said. */
private val Truck.priced get() = drops.isNotEmpty() && drops.all { it.ratePerMunn > 0 } && pickups.all { it.ratePerMunn > 0 }

/** The sawdust and everything spent on bringing it to the buyer. */
private val Truck.totalCost get() = sawdustCost + money.costs

/** What it cost, as on Stock in, then what each buyer pays, and what is left. */
@Composable
private fun SaleSheet(t: Truck, people: TruckPeople, onClose: () -> Unit) {
    val costs = can(Permission.SeeProfit)
    Sheet("Total sale", onClose) {
        SumLine("Total weight", "${Fmt.kg(t.kg)} = ${Fmt.munnAndKg(t.kg)}")
        if (costs) {
            if (t.straight) PickupLines(t, people.byId)
            else SumLine("Cost of sawdust", Fmt.rs(t.sawdustCost), if (t.parts.isNotEmpty()) null else "${Fmt.munnAndKg(t.kg)} × ${Fmt.rs(t.avgCostPerMunn)}")
            if (t.collectCost > 0) SumLine("Labour, rickshaw", Fmt.rs(t.collectCost))
            if (t.loadingLabour > 0) SumLine("Loading labour", Fmt.rs(t.loadingLabour))
            rentShare(t.rent, t.rentBy).let { if (it > 0) SumLine("Truck rent", Fmt.rs(it)) }
            t.otherCosts.forEach { SumLine(it.label, Fmt.rs(it.amount)) }
            Row(Modifier.lineAbove()) {
                Text("Total cost", Modifier.weight(1f), style = WyType.BodyRegular)
                Text(Fmt.rs(t.totalCost), style = WyType.BodyStrong)
            }
        }
        t.drops.forEach { d ->
            val rated = d.ratePerMunn > 0
            SumLine(
                people.name(d.buyerId), if (rated) Fmt.rs(d.amount) else tr("Add rate"),
                if (!rated) Fmt.munnAndKg(d.kg) else "${Fmt.munnAndKg(d.kg)} × ${Fmt.rs(d.ratePerMunn)}" + if (d.less > 0) " − ${Fmt.rs(d.less)}" else "",
            )
        }
        if (!t.priced) return@Sheet
        if (!costs || t.drops.size > 1) SumLine("Sale", Fmt.rs(t.sale))
        if (costs) {
            ProfitTotal(t.money.whole)
            t.money.shares.forEach { s -> SumLine("${people.byId[s.partnerId]?.name ?: tr("Partner")} ${tr("gets")} ${s.percent}%", "− ${Fmt.rs(s.amount)}", "${tr("Shared sawdust")} ${Fmt.munn(s.kg)}") }
            if (t.money.partners) SumLine("You keep", Fmt.rsMinus(t.profit))
        }
    }
}

/** Each workshop of a truck filled at them, with what it cost, as on Stock in. */
@Composable
internal fun PickupLines(t: Truck, people: Map<String, Person>) = t.pickups.forEach { p ->
    SumLine(tr(p.sourceName(people)), Fmt.rs(p.bill), "${Fmt.munnAndKg(p.kg)} × ${Fmt.rs(p.ratePerMunn)}")
}

/** Everything that must be there before sending. A missing rate opens its own sheet. */
private fun FormScope.checkTruck(people: TruckPeople, needRate: Boolean, takes: Boolean): Boolean {
    errors.clear()
    val t = form.truck(people, 0)
    if (watch<String>(T.Warehouse).isBlank()) form.setError(T.Warehouse, "Choose a warehouse")
    if (!t.straight && t.drops.isEmpty()) form.setError(RowField.Rows, "Type the weight")
    if (t.straight && t.drops.isEmpty()) form.setError(T.Buyer, "Choose who buys it")
    if (t.straight && t.drops.any { it.less > 0 && it.amount <= 0 && it.ratePerMunn > 0 }) form.setError(T.Less, "It must be less than the bill")
    if (takes) {
        val paying = if (t.straight) t.drops.map { it.buyerId to it } else watch<List<String>>(RowField.Rows).map { it to form.drop(it, people) }
        paying.forEach { (row, d) -> form.payProblem(row, d)?.let { form.setError(partCell(row), it) } }
    }
    if (t.drops.sumOf { it.kg } > t.kg + 0.01) form.setError(T.Munn, "Buyers get more than is on the truck")
    if (errors.isNotEmpty()) return false
    val missing = form.unclear(people, t)?.takeIf { needRate } ?: return true
    setValue(RowField.Asking, missing)
    return false
}
