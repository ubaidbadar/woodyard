package app.woodyard.feature.truck

import app.woodyard.ui.theme.WySize
import app.woodyard.data.model.Permission
import app.woodyard.app.money
import androidx.compose.runtime.CompositionLocalProvider
import app.woodyard.ui.form.LocalImeDone
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.TruckDraft
import app.woodyard.data.model.Cost
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.rentShare
import app.woodyard.data.useLive
import app.woodyard.feature.common.SlipPhotoButton
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.stockin.AddCostSheet
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChipButton
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

private val titles = listOf("Truck and warehouse", "Who buys it", "Costs and profit")

private fun FormValues.truckKg() = number("munn") * Fmt.KG_PER_MUNN
private fun FormScope.truckKg() = form.read("munn").truckKg()

/** Send truck: from which warehouse, to which buyers (one truck can serve several), costs and profit. */
@Composable
fun SendTruckScreen(draft: TruckDraft? = null, startStep: Int = 1) {
    val repo = useRepo()
    val router = LocalRouter.current
    var step by rememberSaveable { mutableIntStateOf(startStep) }

    Form(
        defaultValues = mapOf(
            "warehouseId" to (draft?.warehouseId ?: ""),
            "number" to (draft?.number ?: ""),
            "driver" to (draft?.driver ?: ""),
            "ownerId" to (draft?.ownerId ?: ""),
            "photos" to (draft?.slipPhotos ?: emptyList<String>()),
            "munn" to (draft?.let { Fmt.num(it.kg / Fmt.KG_PER_MUNN) } ?: ""),
            "drops" to (draft?.drops ?: emptyList<TruckDrop>()),
            "loading" to (draft?.loadingLabour?.toString() ?: ""),
            "rent" to (draft?.rent?.toString() ?: ""),
            "rentBy" to (draft?.rentBy ?: RentBy.Me),
            "costs" to (draft?.otherCosts ?: emptyList<Cost>()),
        ),
        onSubmit = {
            val d = TruckDraft(
                warehouseId = data.get("warehouseId"),
                number = data.string("number").uppercase(),
                driver = data.string("driver"),
                ownerId = data.string("ownerId").ifBlank { null },
                kg = data.truckKg(),
                drops = data.get("drops"),
                loadingLabour = data.number("loading").toLong(),
                rent = data.number("rent").toLong(),
                rentBy = data.get("rentBy"),
                otherCosts = data.get("costs"),
                slipPhotos = data.get("photos"),
                date = LocalDate.now(),
            )
            val truck = repo.sendTruck(d)
            router.replace(
                Route.Saved(
                    body = "Truck ${truck.number} is on the road. Buyers' balances are updated.",
                    rows = listOf(
                        "Truck" to truck.number,
                        "Weight" to Fmt.munn(truck.kg),
                        "Buyers" to "${truck.drops.size}",
                        "Profit" to Fmt.rs(truck.profit),
                    ),
                    again = "Open truck" to Route.TruckDetail(truck.id),
                ),
            )
        },
    ) {
        app.woodyard.platform.SystemBackHandler(step > 1 && router.current is Route.SendTruck) { step-- }
        Screen(
            step = step,
            top = {
                Column {
                    TopBar("Send truck", onBack = { if (step > 1) step-- else router.back() })
                    StepHeader(step, 3, titles[step - 1])
                }
            },
            bottom = {
                SaveBar {
                    if (step > 1) ChipButton("Back", { step-- })
                    if (step == 2) {
                        val owe = watch<List<TruckDrop>>("drops").sumOf { it.amount }
                        Text("Buyers will owe ${Fmt.rs(owe)}", Modifier.weight(1f), style = WyType.Muted)
                    } else Spacer(Modifier.weight(1f))
                    if (step < 3) PrimaryButton("Next", { if (checkStep(step)) step++ })
                    else PrimaryButton("Send truck", submit, loading = loading)
                }
            },
        ) {
            // Keyboard Next on the last box of a step goes to the next step; on step 3 it saves.
            CompositionLocalProvider(LocalImeDone provides { if (step < 3) { if (checkStep(step)) step++ } else submit() }) {
                when (step) {
                    1 -> TruckStep()
                    2 -> BuyersStep()
                    else -> CostsStep()
                }
            }
        }
    }
}

private fun FormScope.checkStep(step: Int): Boolean {
    errors.clear()
    if (step == 1) {
        if (watch<String>("warehouseId").isBlank()) form.setError("warehouseId", "Choose a warehouse")
        if (watch<String>("number").isBlank()) form.setError("number", "Type the truck number")
        if (truckKg() <= 0) form.setError("munn", "Type the weight")
    }
    if (step == 2) {
        val drops = watch<List<TruckDrop>>("drops")
        if (drops.isEmpty()) form.setError("drops", "Add at least one buyer")
        else if (drops.sumOf { it.kg } > truckKg() + 0.01) form.setError("drops", "Buyers get more than is on the truck")
    }
    return errors.isEmpty()
}

// ---------- Step 1 ----------

@Composable
private fun FormScope.TruckStep() {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val owners = useLive { repo.people() }.data.orEmpty().filter { it.type == PersonType.TruckOwner }
    val warehouse = register<String>("warehouseId")
    LaunchedEffect(warehouses) { if (warehouse.value.isBlank() && warehouses.isNotEmpty()) warehouse.value = warehouses.first().id }

    val router = LocalRouter.current
    SelectField(warehouse, "From warehouse", "From warehouse", warehouses.asChoices(), addLabel = "New warehouse", onAdd = { router.push(Route.AddWarehouse) })
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        TextInput(register("number"), "Truck number", Modifier.weight(1f), placeholder = "LES-4521")
        TextInput(register("driver"), "Driver", Modifier.weight(1f))
    }
    SelectField(register<String>("ownerId"), "Truck owner", "Truck owner", owners.asChoices { "Truck owner · ${it.city}" })
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Weighbridge slip")
        SlipPhotoButton(register("photos"))
        Text("Weigh the truck and type the slip weight below.", style = WyType.Muted)
    }
    WeightInput(register("munn"), "Total weight on truck")
}

// ---------- Step 2 ----------

@Composable
private fun FormScope.BuyersStep() {
    val repo = useRepo()
    val people = useLive { repo.people() }.data.orEmpty()
    val drops = register<List<TruckDrop>>("drops")
    val onTruck = truckKg()
    val given = drops.value.sumOf { it.kg }

    Card(padding = PaddingValues(horizontal = WySize.Gutter, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("On truck", Modifier.weight(1f), style = WyType.BodyRegular)
            Text(
                "${Fmt.munn(given, unit = false)} of ${Fmt.munn(onTruck)}",
                style = ts(14, 700, if (given == onTruck) Wy.MoneyIn else Wy.Text),
            )
        }
    }
    drops.error?.let { FieldError(it) }
    drops.value.forEachIndexed { i, drop ->
        val buyer = people.firstOrNull { it.id == drop.buyerId }
        Overlay(trigger = { tools ->
            Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), spacing = 10.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(Fmt.initials(buyer?.name.orEmpty()), Tones.Buyer, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(buyer?.name.orEmpty(), style = ts(15, 600))
                        Text("${buyer?.city.orEmpty()} · owes you ${Fmt.rs(buyer?.balance?.coerceAtLeast(0) ?: 0)}", style = WyType.Muted)
                    }
                    IconButton(WyIcons.Edit, "Change", tools.show, color = Wy.Icon, iconSize = 18.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStat("Weight", Fmt.munn(drop.kg), Modifier.weight(1f))
                    MiniStat("Rate", money(Permission.SeeRates, Fmt.rs(drop.ratePerMunn)), Modifier.weight(1f))
                    MiniStat("Amount", Fmt.int(drop.amount), Modifier.weight(1f))
                }
            }
        }) { tools ->
            DropSheet(
                drop, people, (onTruck - given + drop.kg).coerceAtLeast(0.0),
                onSave = { d -> drops.value = drops.value.toMutableList().also { it[i] = d } },
                onRemove = { drops.value = drops.value.filterIndexed { j, _ -> j != i } },
                onClose = tools.hide,
            )
        }
    }
    Overlay(trigger = { DashedButton(if (drops.value.isEmpty()) "+ Add buyer" else "+ Add another buyer", it.show, height = 48.dp) }) { tools ->
        DropSheet(null, people, (onTruck - given).coerceAtLeast(0.0), onSave = { drops.value = drops.value + it }, onRemove = {}, onClose = tools.hide)
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(Wy.Page, rounded(10)).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(label, style = WyType.Muted)
        Text(value, style = WyType.Section)
    }
}

// ---------- Step 3 ----------

@Composable
private fun FormScope.CostsStep() {
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        MoneyInput(register("loading"), "Loading labour", Modifier.weight(1f))
        MoneyInput(register("rent"), "Truck rent", Modifier.weight(1f))
    }
    SegmentedTabs(register<RentBy>("rentBy"), RentBy.entries.map { it to it.label })
    OtherCosts()
    ProfitCard()
}

@Composable
private fun FormScope.OtherCosts() {
    val costs = register<List<Cost>>("costs")
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Other costs")
        costs.value.forEach { c ->
            Card(Modifier.height(52.dp), padding = PaddingValues(horizontal = WySize.Gutter)) {
                Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.label, Modifier.weight(1f), style = WyType.BodyRegular)
                    Text(Fmt.rs(c.amount), style = WyType.BodyStrong)
                }
            }
        }
        Overlay(trigger = {
            DashedButton("+ Add cost", it.show, height = 44.dp, color = Wy.Label, border = Wy.Border, weight = 600, gap = if (costs.value.isEmpty()) 0.dp else WySize.AddGap)
        }) { tools -> AddCostSheet(onAdd = { c -> costs.value = costs.value + c }, onClose = tools.hide) }
    }
}

/** Sale minus sawdust cost (warehouse average) minus labour, rent and tax. Live as you type. */
@Composable
private fun FormScope.ProfitCard() {
    val repo = useRepo()
    val warehouseId = watch<String>("warehouseId")
    val avg = useLive { repo.warehouses() }.data?.firstOrNull { it.id == warehouseId }?.avgCostPerMunn ?: 0
    val v = form.read("munn", "drops", "loading", "rent", "rentBy", "costs")
    val kg = v.truckKg()
    val sale = v.get<List<TruckDrop>>("drops").sumOf { it.amount }
    val sawdust = Math.round(kg / Fmt.KG_PER_MUNN * avg)
    val costs = v.number("loading").toLong() + rentShare(v.number("rent").toLong(), v.get("rentBy")) +
        v.get<List<Cost>>("costs").sumOf { it.amount }
    val profit = sale - sawdust - costs

    Card(padding = WySize.PagePadding, spacing = 6.dp) {
        ProfitLine("Sale", Fmt.rs(sale), 14, Wy.Text)
        ProfitLine("Sawdust cost (Rs $avg avg × ${Fmt.munn(kg, unit = false)})", "− ${Fmt.int(sawdust)}", 13, Wy.Muted)
        ProfitLine("Labour, rent and tax", "− ${Fmt.int(costs)}", 13, Wy.Muted)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Wy.Line))
        Row(Modifier.padding(top = 2.dp)) {
            Text(if (profit >= 0) "Profit" else "Loss", Modifier.weight(1f), style = WyType.Button)
            Text(Fmt.rs(profit), style = ts(16, 700, if (profit >= 0) Wy.MoneyIn else Wy.MoneyOut))
        }
    }
}

@Composable
private fun ProfitLine(label: String, value: String, size: Int, color: androidx.compose.ui.graphics.Color) {
    Row {
        Text(label, Modifier.weight(1f), style = ts(size, 400, color))
        Text(value, style = ts(size, 400, color))
    }
}
