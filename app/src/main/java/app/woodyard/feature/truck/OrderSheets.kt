package app.woodyard.feature.truck

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import app.woodyard.data.model.Returned
import app.woodyard.data.paidOn
import app.woodyard.data.useLive
import app.woodyard.ui.overlay.PickMenu
import java.time.LocalDate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.DropWeight
import app.woodyard.data.Postings
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.WeightUnit
import app.woodyard.feature.common.weightKg
import app.woodyard.feature.common.weightTexts
import app.woodyard.ui.components.ChipField
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SubmitButton
import app.woodyard.ui.components.SubmitTop
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.live
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/*
 * What happens to a truck after it was sent: the factory weighs it, the order is completed for the amount
 * that is really taken, and the owner can open a completed one again.
 */

private fun munnBox(i: Int) = "munn:$i"
private fun kgBox(i: Int) = "kg:$i"
private fun byBox(i: Int) = "byFactory:$i"

/** What was typed for [d]; left empty, the factory weighed the same. */
private fun FormValues.weightOf(i: Int, d: TruckDrop): DropWeight {
    val typed = weightKg(WeightUnit.Mixed, number(munnBox(i)), number(kgBox(i)))
    return DropWeight(if (typed > 0) typed else d.kg, get(byBox(i)))
}

/** "Reached factory": their weight for each buyer, and whether he pays for it or for what was sent. The bill changes while it is typed. */
@Composable
internal fun FactoryWeightSheet(t: Truck, people: Map<String, Person>, onClose: () -> Unit) {
    val repo = useRepo()
    val start = remember(t.id) {
        t.drops.flatMapIndexed { i, d ->
            val (munn, kg) = d.receivedKg?.let { weightTexts(it, WeightUnit.Mixed) } ?: ("" to "")
            listOf(munnBox(i) to munn, kgBox(i) to kg, byBox(i) to (d.receivedKg == null || d.byFactory))
        }.toMap()
    }
    Sheet("Reached factory", onClose, gap = 14.dp, maxHeight = 640.dp) {
        Form(defaultValues = start, onSubmit = {
            repo.saveFactoryWeight(t.id, t.drops.mapIndexed { i, d -> data.weightOf(i, d) })
            onClose()
        }) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                t.drops.forEachIndexed { i, d -> FactoryWeight(i, d, people[d.buyerId]?.name.takeIf { t.drops.size > 1 }) }
                error?.let { Text(it, style = ts(13, 600, Wy.MoneyOut)) }
                SubmitButton("Save", submit, loading = loading)
            }
        }
    }
}

@Composable
private fun FormScope.FactoryWeight(i: Int, d: TruckDrop, name: String?) {
    val weight = live { read(munnBox(i), kgBox(i), byBox(i)).weightOf(i, d) }
    val now = d.copy(receivedKg = weight.kg, byFactory = weight.byFactory)
    Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        if (name != null) Text(name, style = WyType.Section)
        LabeledField("Weight at factory") {
            Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                WeightInput(register(munnBox(i)), null, Modifier.weight(1f))
                WeightInput(register(kgBox(i)), null, Modifier.weight(1f), unit = "kg")
            }
            Text("${tr("You sent")} ${Fmt.munnAndKg(d.kg)} · ${weightChange(weight.kg - d.kg)}", style = WyType.Muted)
        }
        if (can(Permission.SeeRates)) {
            LabeledField("Buyer pays for") { SegmentedTabs(register<Boolean>(byBox(i)), listOf(true to "Factory weight", false to "Sent weight")) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val change = now.bill - d.sentBill
                SumLine("Bill when sent", Fmt.rs(d.sentBill))
                if (change != 0L) SumLine("Difference", (if (change < 0) "− " else "+ ") + Fmt.rs(change))
                Total("New bill", now.bill)
            }
        }
    }
}

/** The last line of a sum, larger. */
@Composable
private fun Total(label: String, amount: Long) = Row(Modifier.lineAbove(Wy.Line)) {
    Text(label, Modifier.weight(1f), style = WyType.BodyStrong)
    Text(Fmt.rs(amount), style = ts(18, 800))
}

/** "Complete order": the net amount that is accepted for the bill. What is still missing of it is taken now, and the rest is let go. */
@Composable
internal fun CompleteSheet(t: Truck, people: Map<String, Person>, paid: List<Long>, onClose: () -> Unit) {
    val repo = useRepo()
    val start = remember(t.id) { t.drops.mapIndexed { i, d -> Postings.netField(i) to d.amount.toString() }.toMap() + ("method" to PayMethod.Cash) }
    Sheet("Complete order", onClose, gap = 14.dp, maxHeight = 640.dp) {
        Form(defaultValues = start, onSubmit = {
            repo.completeTruck(t.id, t.drops.indices.map { data.number(Postings.netField(it)).toLong() }, data.get("method"))
            onClose()
        }) {
            Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
                t.drops.forEachIndexed { i, d -> NetAmount(i, d, paid.getOrElse(i) { 0 }, people[d.buyerId]?.name.takeIf { t.drops.size > 1 }) }
                val now = live { t.drops.indices.sumOf { i -> (read(Postings.netField(i)).number(Postings.netField(i)).toLong() - paid.getOrElse(i) { 0 }).coerceAtLeast(0) } }
                Total("Receiving now", now)
                if (now > 0) ChipField(register<PayMethod>("method"), "Paid by", PayMethod.entries.map { it to it.label })
                Text("After this, the weight, rate, bill and payments of this order are locked.", style = WyType.Muted)
                error?.let { Text(it, style = ts(13, 600, Wy.MoneyOut)) }
                SubmitButton("Complete order", submit, loading = loading)
            }
        }
    }
}

@Composable
private fun FormScope.NetAmount(i: Int, d: TruckDrop, paid: Long, name: String?) {
    val field = Postings.netField(i)
    val letGo = live { d.bill - read(field).number(field).toLong() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (name != null) Text(name, style = WyType.Section)
        SumLine("Bill", Fmt.rs(d.bill))
        SumLine("Received before", Fmt.rs(paid))
        MoneyInput(register(field), "Net amount you accept")
        if (letGo > 0) Text("${Fmt.rs(letGo)} ${tr("will be let go")}", style = WyType.Muted)
    }
}

/** "Truck returned": how much came back, all of it unless less is typed, and what the way back cost. It becomes your own stock. */
@Composable
internal fun ReturnSheet(t: Truck, people: Map<String, Person>, onClose: () -> Unit) {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val start = remember(t.id) {
        t.drops.flatMapIndexed { i, d -> weightTexts(d.receivedKg ?: d.kg, WeightUnit.Mixed).let { (munn, kg) -> listOf(munnBox(i) to munn, kgBox(i) to kg) } }.toMap() + mapOf("rent" to "", "into" to t.warehouseId)
    }
    Sheet("Truck returned", onClose, gap = 14.dp, maxHeight = 640.dp) {
        Form(defaultValues = start, onSubmit = {
            repo.returnTruck(t.id, t.drops.indices.map(data::backKg), data.number("rent").toLong(), data.string("into"))
            onClose()
        }) {
            // A truck filled at the workshops was in none of them: it goes into the first.
            LaunchedEffect(warehouses) { if (warehouses.none { it.id == watch<String>("into") }) warehouses.firstOrNull()?.let { setValue("into", it.id) } }
            Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
                t.drops.forEachIndexed { i, d -> CameBack(i, d, people[d.buyerId]?.name.takeIf { t.drops.size > 1 }) }
                MoneyInput(register("rent"), "Return rent")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (warehouses.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Goes into", Modifier.weight(1f), style = WyType.BodyRegular)
                        PickMenu("Goes into", warehouses.map { it.id to it.name }, watch<String>("into"), { setValue("into", it) })
                    } else SumLine("Goes into", tr("My stock"))
                    if (can(Permission.SeeRates)) AfterReturn(t)
                }
                error?.let { Text(it, style = ts(13, 600, Wy.MoneyOut)) }
                SubmitButton("Save", submit, loading = loading)
            }
        }
    }
}

private fun FormValues.backKg(i: Int) = weightKg(WeightUnit.Mixed, number(munnBox(i)), number(kgBox(i)))

@Composable
private fun FormScope.CameBack(i: Int, d: TruckDrop, name: String?) {
    val sent = d.receivedKg ?: d.kg
    val keeps = live { sent - read(munnBox(i), kgBox(i)).backKg(i) }
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        if (name != null) Text(name, style = WyType.Section)
        LabeledField("Weight that came back") {
            Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                WeightInput(register(munnBox(i)), null, Modifier.weight(1f))
                WeightInput(register(kgBox(i)), null, Modifier.weight(1f), unit = "kg")
            }
            Text("${tr("You sent")} ${Fmt.munnAndKg(d.kg)} · ${if (keeps < 0.005) tr("all of it") else "${tr("he keeps")} ${Fmt.munnAndKg(keeps)}"}", style = WyType.Muted)
        }
    }
}

/** The bill, the buyer's money and the profit as they will be, live. */
@Composable
private fun FormScope.AfterReturn(t: Truck) {
    val new = live {
        val v = read("rent", *t.drops.indices.flatMap { listOf(munnBox(it), kgBox(it)) }.toTypedArray())
        t.copy(drops = t.drops.mapIndexed { i, d -> d.copy(backKg = v.backKg(i)) }, returned = Returned(LocalDate.now(), v.number("rent").toLong(), ""))
    }
    val given = t.drops.sumOf(t::paidOn)
    SumLine("Bill when sent", Fmt.rs(t.sale))
    SumLine("New bill", Fmt.rs(new.sale))
    if (given > new.sale) SumLine("His advance with you", Fmt.rs(given - new.sale)) else if (new.sale > 0) SumLine("Left to take", Fmt.rs(new.sale - given))
    if (can(Permission.SeeProfit)) ProfitTotal(new.money.whole)
}

/** Only the owner sees this. */
@Composable
internal fun ReopenSheet(t: Truck, onClose: () -> Unit) {
    val repo = useRepo()
    Sheet("Reopen this order?", onClose, closeButton = false, gap = 14.dp) {
        Text("You can change it again. The money you received stays, and what you let go is owed again.", style = WyType.BodyLabel)
        Form(onSubmit = { repo.reopenTruck(t.id); onClose() }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                error?.let { Text(it, style = ts(13, 600, Wy.MoneyOut)) }
                Row(SubmitTop, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton("Keep it closed", onClose, Modifier.weight(1f), padding = 10.dp)
                    PrimaryButton("Reopen", submit, Modifier.weight(1f), loading = loading, padding = 10.dp)
                }
            }
        }
    }
}
