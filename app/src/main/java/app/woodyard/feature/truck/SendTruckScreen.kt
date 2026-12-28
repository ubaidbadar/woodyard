package app.woodyard.feature.truck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.Lot
import app.woodyard.data.Query
import app.woodyard.data.model.Permission
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.priceOf
import app.woodyard.data.model.rentShare
import app.woodyard.data.paidOn
import app.woodyard.data.take
import app.woodyard.data.useLive
import app.woodyard.data.wholeAverage
import app.woodyard.data.with
import app.woodyard.feature.common.FooterTotal
import app.woodyard.feature.common.INSIDE
import app.woodyard.feature.common.MoreDetails
import app.woodyard.feature.common.OtherCosts
import app.woodyard.feature.common.PhotosField
import app.woodyard.feature.common.RateInput
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.UndoBar
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.otherCosts
import app.woodyard.feature.stockin.RateSheet as PurchaseSheet
import app.woodyard.feature.stockin.isCashRow
import app.woodyard.feature.stockin.purchase
import app.woodyard.feature.stockin.set
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.ChipField
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.SubmitButton
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TopBarDate
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormSaveBar
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.LocalImeDone
import app.woodyard.ui.form.live
import app.woodyard.ui.form.schema
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** How many trucks used lately wait under the number box. */
private const val LAST_TRUCKS = 6

/**
 * Send truck = sawdust sold to a buyer: your own stock, what was bought at the workshops for it, or both. One page, like Stock in: a
 * weight for each place it was picked up from, who buys all of it and what he pays now, one button. The truck's number is not needed,
 * so it waits in "More details". The usual workshops and buyer are already there. With [truck] it changes that truck;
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
        else TruckPeople(all, access.visible(all), last.filter { it.soldTo == null }, inside.data ?: 0, truck, buyerId)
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
        TruckPage(warehouses.orEmpty(), lots, Query(ready == null || warehouses == null, people.error, ready.takeIf { warehouses != null }, people.refetch), truck)
        ready?.let { AskedRateSheet(it, truck == null) }
    }
}

@Composable
private fun FormScope.TruckPage(warehouses: List<Warehouse>, lots: List<Lot>, people: Query<TruckPeople>, truck: Truck?) {
    val router = LocalRouter.current
    val needRate = can(Permission.SeeRates)
    val ready = people.data
    // What a truck being changed took is back before it leaves again.
    val places = remember(warehouses, truck) { warehouses.map { if (it.id == truck?.warehouseId) it.with(truck) else it } }
    val takes = needRate && can(Permission.AddMoney)
    val save: () -> Unit = { if (ready != null && checkTruck(ready, needRate, takes)) submit() }
    Screen(
        top = {
            TopBar(if (truck == null) "Send truck" else "Edit truck", onBack = { router.back() }) {
                TopBarDate(register(T.Date))
            }
        },
        bottom = {
            FormSaveBar(above = { UndoBar { if (isCashRow(it)) tr("Bought with cash") else if (it == STOCK) tr("My stock") else ready?.name(it).orEmpty() } }) {
                if (ready != null) TotalAndSend(ready, places, lots, truck, needRate, save, Modifier.weight(1f))
            }
        },
    ) {
        // Keyboard Next on the last box sends, after the same checks as the button.
        CompositionLocalProvider(LocalImeDone provides save) {
            QueryView(people) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PickedUpFrom(it, places, truck == null)
                    SoldTo(it)
                    TripCosts(it)
                }
            }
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

/** The rate of the row in [RowField.Asking]: opened by its text button, or by the main button when it is missing. */
@Composable
private fun FormScope.AskedRateSheet(people: TruckPeople, new: Boolean) {
    val close = { setValue(RowField.Asking, "") }
    SheetHost(watch<String>(RowField.Asking).ifEmpty { null }, portal = true) { row ->
        when {
            row == INSIDE -> RateSheet("Price to my business", form.truck(people).pickedKg, form.insideRate(people), if (new) people.insideRate(0) else 0, { setValue(T.Inside, it) }, close)
            row in watch<List<String>>(RowField.Buyers) -> {
                val kg = form.truck(people).drops.firstOrNull { it.buyerId == buyerOf(row) }?.kg ?: 0.0
                RateSheet(people.name(row), kg, form.saleRate(row, people), people.usualRate(row), { setValue(rateCell(row), it) }, close)
            }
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
    val number = live { read(T.Number).string(T.Number).uppercase() }
    val driver = live { read(T.Driver).string(T.Driver) }
    val spent = live { read(T.Costs).otherCosts().sumOf { it.amount } }
    val photos = watch<List<String>>(T.Photos)
    MoreDetails(
        listOfNotNull(
            number.ifEmpty { null }, driver.ifEmpty { null }, money(Permission.SeeRates, Fmt.rs(spent)).takeIf { spent > 0 },
            "${photos.size} ${tr("photos")}".takeIf { photos.isNotEmpty() },
        ),
        empty = "Truck number, driver, other costs, slip photos",
    ) {
        TruckNumber(people?.trucks.orEmpty(), suggest = new)
        val suppliers = people?.suppliers.orEmpty()
        if (suppliers.isNotEmpty() && live { watch<List<String>>(RowField.Rows).any { it != STOCK } }) ChipField(register<String>(T.Supply), "Who sells it with you", suppliers.map { it.id to it.name } + ("" to "Only me"))
        val owners = people?.all.orEmpty().filter { it.type == PersonType.TruckOwner }
        TextInput(register(T.Driver), "Driver")
        SelectField(register<String>(T.Owner), "Truck owner", "Truck owner", owners.asChoices())
        val rent = live { read(T.Rent).number(T.Rent) > 0 }
        if (rent) LabeledField("Who pays the rent") { SegmentedTabs(register<RentBy>(T.RentBy), RentBy.entries.map { it to it.label }) }
        OtherCosts()
        PhotosField("Slip photos", "Add slip photo")
    }
}

// ---------- Total and save ----------

/** The weight and your profit so far, or the sale for who may not see that (a tap shows how it is made up), and the one button, which says what is missing. */
@Composable
private fun FormScope.TotalAndSend(people: TruckPeople, places: List<Warehouse>, lots: List<Lot>, truck: Truck?, needRate: Boolean, save: () -> Unit, button: Modifier) {
    val warehouseId = watch<String>(T.Warehouse)
    val from = places.firstOrNull { it.id == warehouseId }
    // A truck being changed keeps the cost it was sent at, and its parts while the weight out of the warehouse stays.
    val same = truck?.takeIf { it.warehouseId == warehouseId }
    val average = same?.avgCostPerMunn ?: from.wholeAverage
    val now = live { truck(people, average) { kg -> if (same != null && same.stockKg == kg) same.parts else from?.let { lots.take(it, minOf(kg, it.stockKg)).parts }.orEmpty() } }
    val filled = now.kg > 0
    val profit = can(Permission.SeeProfit) && can(Permission.SeeRates)
    val priced = now.priced
    if (filled) Overlay(trigger = {
        when {
            !profit -> FooterTotal(now.kg, now.sale, onClick = it.show)
            !priced -> FooterTotal(now.kg, now.totalCost, "Total cost", onClick = it.show)
            else -> FooterTotal(now.kg, now.profit, if (now.profit < 0) "Loss" else if (now.money.partners) "Your profit" else "Profit", profit = true, onClick = it.show)
        }
    }) { tools ->
        if (profit && priced && now.money.sides) Sheet("Who gets what", tools.hide) {
            ShareLines(now, people.byId)
            SideLines(now, people.byId)
        } else SaleSheet(now, people, tools.hide)
    }
    val label = when {
        !filled -> "Type a weight to send"
        needRate && live { unclear(people, truck(people)) != null } -> "Add rate"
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
            SawdustLines(t, people.byId)
            if (t.collectCost > 0) SumLine("Labour, rickshaw", Fmt.rs(t.collectCost))
            if (t.loadingLabour > 0) SumLine("Labour, rickshaw", Fmt.rs(t.loadingLabour))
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

/** Everything that must be there before sending. A missing rate opens its own sheet. */
private fun FormScope.checkTruck(people: TruckPeople, needRate: Boolean, takes: Boolean): Boolean {
    errors.clear()
    val t = form.truck(people)
    val buyers = watch<List<String>>(RowField.Buyers)
    if (t.drops.isEmpty()) form.setError(RowField.Buyers, "Choose who buys it")
    if (takes) buyers.forEach { row -> t.drops.firstOrNull { it.buyerId == buyerOf(row) }?.let { form.payProblem(row, it) }?.let { form.setError(partCell(row), it) } }
    if (t.drops.sumOf { it.kg } > t.kg + 0.01) form.setError(RowField.Buyers, "Buyers get more than is on the truck")
    if (errors.isNotEmpty()) return false
    val missing = form.unclear(people, t)?.takeIf { needRate } ?: return true
    setValue(RowField.Asking, missing)
    return false
}
