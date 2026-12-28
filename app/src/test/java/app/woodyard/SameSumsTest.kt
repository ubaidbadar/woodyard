package app.woodyard

import app.woodyard.data.with
import app.woodyard.data.sale
import app.woodyard.data.take
import app.woodyard.data.Taken
import app.woodyard.data.SaleDraft
import app.woodyard.data.Lot
import app.woodyard.data.ExpenseDraft
import app.woodyard.data.NOT_RECORDED
import app.woodyard.data.PaymentDraft
import app.woodyard.data.PersonDelta
import app.woodyard.data.Posting
import app.woodyard.data.Postings
import app.woodyard.data.StockInDraft
import app.woodyard.data.StockInRecord
import app.woodyard.data.StockShareOptions
import app.woodyard.data.TruckDraft
import app.woodyard.data.WagesDraft
import app.woodyard.data.buildStockReport
import app.woodyard.data.byDate
import app.woodyard.data.export.Exports
import app.woodyard.data.export.Report
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.HALF
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.blendAverage
import app.woodyard.data.model.settled
import app.woodyard.data.paid
import app.woodyard.data.partnerRows
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * The app and the web portal must say the same, everywhere. same_sums.txt was written by the portal's own code
 * (all_sums.test.ts, which checks it against a plain notebook): months of made-up entries, some of them changed or cancelled,
 * and after them every balance, the cash, the stock with its cost, the month's profit, and every figure of every PDF.
 * This makes the same entries with the app's rules.
 */
class SameSumsTest {
    private val today = LocalDate.now()

    /** One saved entry, or a truck with its two. */
    private class Saved(val postings: List<Posting>, val truck: Truck? = null, val stockIn: StockInDraft? = null)

    private inner class Business {
        val saved = LinkedHashMap<Int, Saved>()
        /** In the order they were saved; a changed truck keeps its place among the trucks, but its lines are new. */
        val truckOrder = mutableListOf<Int>()
        val lines = mutableListOf<Triple<Int, String, LedgerLine>>()
        val raw = LinkedHashMap<String, Person>()
        val stock = linkedMapOf("w1" to (0.0 to 0.0), "w2" to (0.0 to 0.0))
        val month = HashMap<String, Double>()
        var cash = 0L
        /** Whose sawdust is where, as the real repository keeps it. */
        val lots = LinkedHashMap<String, Lot>()
        private val made = java.util.IdentityHashMap<Posting, List<String>>()
        var count = 0

        init {
            listOf("ali", "rana", "noor").forEach { raw[it] = Person(it, it, PersonType.Workshop, "lhr", rate = "Rs 400 per munn") }
            listOf("madina", "ghazi").forEach { raw[it] = Person(it, it, PersonType.Buyer, "lhr") }
            listOf("imran", "bilal", "sajid").forEach { raw[it] = Person(it, it, PersonType.Labourer, "lhr", rate = "Rs 20 per munn") }
            raw["karim"] = Person("karim", "karim", PersonType.TruckOwner, "lhr")
            raw["usman"] = Person("usman", "usman", PersonType.Partner, "lhr", partnerRole = PartnerRole.Collect)
            raw["kamran"] = Person("kamran", "kamran", PersonType.Partner, "lhr", partnerRole = PartnerRole.Supply)
        }

        fun trucks() = truckOrder.mapNotNull { saved[it]?.truck }.asReversed()
        fun people(): Map<String, Person> {
            val all = raw.values.map { it.settled() }
            val paid = trucks().paid(all)
            return all.associate { p -> p.id to p.copy(waiting = if (p.type == PersonType.Partner) p.partnerRows(trucks(), paid).sumOf { it.waiting } else 0) }
        }
        fun warehouse(id: String) = stock.getValue(id).let { (kg, average) -> Warehouse(id, id, "lhr", kg, avgCostPerMunn = average) }

        /** The same as the real repository does with a posting. */
        private fun apply(p: Posting, sign: Int) {
            p.lots.forEach { (id, d) -> lots[id] = lots.getValue(id).let { it.copy(kg = it.kg + sign * d.kg, cost = it.cost + sign * d.cost) } }
            if (sign > 0) made[p] = p.newLots.mapIndexed { i, lot -> "$count-$i".also { lots[it] = lot.copy(id = it, order = count.toLong()) } }
            else made.getValue(p).forEachIndexed { i, id -> lots[id] = lots.getValue(id).let { it.copy(kg = it.kg - p.newLots[i].kg, cost = it.cost - p.newLots[i].cost) } }
            p.people.forEach { (id, d) -> raw[id] = raw.getValue(id).plus(if (sign > 0) d else -d) }
            p.stock.forEach { (id, kg) ->
                val (now, average) = stock.getValue(id)
                stock[id] = now + sign * kg to if (sign < 0 || kg > 0 || p.exact) blendAverage(now, average, sign * kg, sign * (p.cost[id] ?: 0.0)) else average
            }
            cash += sign * p.cash
            p.month.forEach { (k, v) -> month.merge(k, sign * v, Double::plus) }
        }

        private fun Person.plus(d: PersonDelta) = copy(
            balance = balance + d.balance, advanceGiven = advanceGiven + d.advanceGiven, advanceUsed = advanceUsed + d.advanceUsed,
            wagesEarned = wagesEarned + d.wagesEarned, wagesSettled = wagesSettled + d.wagesSettled, sold = sold + d.sold, received = received + d.received,
        )

        fun save(id: Int, what: Saved) {
            what.postings.forEach { p ->
                apply(p, 1)
                val entry = count++
                p.ledger.forEach { l -> lines += Triple(id, l.personId, LedgerLine("$entry", l.title, l.detail, l.change, 0, p.date, balanceLabel = l.measure.label, paid = l.paid, entryId = "$entry")) }
            }
            saved[id] = what
            if (what.truck != null && id !in truckOrder) truckOrder += id
        }

        fun takeBack(id: Int) {
            saved.remove(id)!!.postings.forEach { apply(it, -1) }
            lines.removeAll { it.first == id }
        }

        fun ledger(p: Person) = lines.filter { it.second == p.id }.map { it.third }.asReversed().byDate(p)
        fun entries() = saved.values.flatMap { s -> s.postings.map { Entry("", it.kind, it.title, it.detail, it.amount, it.weightKg, it.date, warehouseId = it.warehouseId, status = EntryStatus.Done, cash = it.cash) } }
        fun stockIns() = saved.values.mapNotNull { s -> s.stockIn?.let {
            val wages = s.postings.first().people.filterKeys { id -> id in it.labourerIds }.mapValues { (_, d) -> d.wagesEarned }
            StockInRecord("", it.date, it.labourerIds, it.pickups, it.warehouseId, it.costs, wages, truckId = s.truck?.id)
        } }
    }

    private fun day(back: String) = today.minusDays(back.toLong())
    private fun costs(text: String) = text.split(';').filter { it.isNotEmpty() }.map { it.split(',').let { (label, amount) -> Cost(label, amount.toLong()) } }
    private fun pickups(text: String) = text.split(';').filter { it.isNotEmpty() }.mapIndexed { i, one ->
        val (id, kg, rate, cash, part) = one.split(',')
        val (seller, partner, share) = one.split(',').drop(5)
        Pickup("$i", id, kg.toDouble(), rate.toLong(), seller = seller.takeIf { it != "-" }, paidCash = cash == "1", paidPart = part.toLongOrNull(), partnerId = partner.ifEmpty { null }, partnerShare = share.toLongOrNull() ?: HALF)
    }

    private fun Business.make(op: Int, f: List<String>) {
        val people = people()
        when (f[0]) {
            "stockIn" -> StockInDraft(f[1], day(f[2]), f[3].split(',').filter { it.isNotEmpty() }, pickups(f[4]), costs(f[5]), emptyList(), "").let {
                save(op, Saved(listOf(Postings.stockIn(it, people, warehouse(f[1]), 40.0)), stockIn = it))
            }
            "truck" -> {
                val id = f[1].toIntOrNull()
                val from = f[2].ifEmpty { null }?.let(::warehouse)
                val draft = TruckDraft(
                    f[2], "T", "", null, f[4].toDouble(), f[5].split(';').map { it.split(',').let { (b, kg, rate, less) -> TruckDrop(b, kg.toDouble(), rate.toLong(), less = less.toLong()) } },
                    f[6].toLong(), f[7].toLong(), RentBy.valueOf(f[8]), costs(f[9]), emptyList(), day(f[3]), pickups = pickups(f[10]), collectCost = f[11].toLong(), insideRate = f[12].toLong(), supplyPartnerId = f[13].ifEmpty { null }, supplyShare = f[14].toLong(),
                )
                val old = id?.let { saved.getValue(it).truck!! }
                val had = id?.let { saved.getValue(it).postings.last().lots }.orEmpty()
                val base = if (from != null && old?.warehouseId == from.id) from.with(old) else from
                val taken = base?.let { b -> lots.values.map { l -> had[l.id]?.let { l.copy(kg = l.kg - it.kg, cost = l.cost - it.cost) } ?: l }.take(b, draft.stockKg) } ?: Taken.None
                val truck = if (old == null) Postings.newTruck("$op", draft, base, taken) else Postings.changedTruck(old, draft, base, taken)
                if (id != null) takeBack(id)
                val bought = if (truck.pickups.isNotEmpty()) Postings.purchaseOf(truck) else null
                val sale = Postings.truck(truck, people, from?.copy(stockKg = Double.MAX_VALUE), taken)
                save(id ?: op, Saved(listOfNotNull(bought?.let { Postings.stockIn(it, people, null, 40.0, truck) }, sale), truck, bought))
            }
            "sell" -> {
                val from = warehouse(f[1])
                val draft = SaleDraft(f[1], day(f[2]), f[3].toDouble(), f[4].toLong(), f[5] == "1", "b2", "Trading", "x1")
                val taken = lots.values.toList().take(from, draft.kg)
                val sold = Postings.sale("$op", draft, from, taken, "")
                raw.getOrPut("biz-b2") { Person("biz-b2", "Trading", PersonType.Buyer, "lhr") }
                save(op, Saved(listOf(Postings.truck(sold, people(), from, taken)), sold))
            }
            "pay" -> save(op, Saved(listOf(Postings.payment(PaymentDraft(f[1], f[2] == "1", f[3].toLong(), PayMethod.valueOf(f[4]), f[5] == "1", null, emptyList(), day(f[6])), people.getValue(f[1])))))
            "wages" -> save(op, Saved(listOf(Postings.wages(WagesDraft(f[1], f[2].toLong(), f[3].toLong()), people.getValue(f[1])))))
            "expense" -> save(op, Saved(listOf(Postings.expense(
                ExpenseDraft(typeId = "tea", amount = f[1].toLong(), warehouseId = f[2].ifEmpty { null }, truckId = null, paidNow = f[3] == "1", paidToId = f.getOrNull(5)?.ifEmpty { null }, photos = emptyList(), date = day(f[4])),
                "Tea", people[f.getOrNull(5).orEmpty()],
            ))))
            "move" -> save(op, Saved(listOf(Postings.move(warehouse(f[1]), warehouse(f[2]), f[3].toDouble(), null, f[4].toLong(), lots.values.toList().take(warehouse(f[1]), f[3].toDouble())))))
            "cancel" -> takeBack(f[1].toInt())
        }
    }

    private fun Report.figures() = (totals + if (chipsList) emptyList() else chips).joinToString("|") { "${it.first}=${it.second}" }
    private fun Report.numbers(from: Int) = rows.joinToString(";") { it.drop(from).joinToString("|") }

    private fun Business.says(f: List<String>): List<String> {
        val people = people()
        val p = people[f.getOrNull(1)]
        fun month(k: String) = "${Math.round(month[k] ?: 0.0)}"
        return when (f[0]) {
            "person" -> listOf(p!!.balance, p.advanceGiven, p.advanceUsed, p.wagesEarned, p.wagesSettled, p.sold, p.received, p.waiting).map { "$it" }
            "ledger" -> Exports.ledger("Yard", p!!, ledger(p)).let { listOf(it.figures(), it.numbers(2).replace("\u2212", ""), it.totalsRow.drop(2).joinToString("|")) }
            "partner" -> Exports.partner("Yard", p!!, p.partnerRows(trucks(), trucks().paid(people.values.toList()), stockIns().asReversed()), people).let { r ->
                listOf(r.figures(), r.numbers(2), r.totalsRow.drop(2).joinToString("|"), r.extras.joinToString(";") { x -> x.rows.joinToString("|") { "${it.first}=${it.second}" } })
            }
            "business" -> Exports.report("Yard", today.minusYears(1), today, entries(), emptyList(), emptySet()).let { listOf(it.figures(), it.totalsRow.drop(2).joinToString("|")) }
            "months" -> listOf("profit", "sales", "shares", "wages", "expenses", "bought", "costs").map(::month)
            "cash" -> listOf("$cash")
            "stock" -> stock.getValue(f[1]).let { (kg, average) -> listOf("%.3f".format(kg), "%.2f".format(average)) }
            "stockReport" -> buildStockReport(today.minusYears(1), today, stockIns(), people, people.mapValues { ledger(it.value) }).let { r ->
                Exports.stockReport("Yard", r, "", StockShareOptions()).let { x ->
                    listOf(x.figures(), x.rows.joinToString(";") { row -> (listOf(row[0].substringBefore('\n')) + row.drop(1)).joinToString("|") }, x.totalsRow.joinToString("|"), x.chips.map { "${it.first.replace(NOT_RECORDED, "Labourer not recorded")}|${it.second}" }.sorted().joinToString(";"))
                }
            }
            else -> error(f[0])
        }
    }

    @Test fun theAppSaysWhatThePortalSays() {
        var b = Business()
        var checked = 0
        javaClass.getResourceAsStream("/same_sums.txt")!!.bufferedReader().forEachLine { line ->
            val f = line.split('\t')
            when (f[0]) {
                "start" -> b = Business()
                "do" -> try { b.make(f[1].toInt(), f.drop(2)) } catch (e: Exception) { throw AssertionError(line, e) }
                "is" -> {
                    val named = f[1] in setOf("person", "ledger", "partner", "stock")
                    val expected = f.drop(if (named) 3 else 2).let { x -> if (f[1] == "stock") listOf("%.3f".format(x[0].toDouble()), "%.2f".format(x[1].toDouble())) else x }
                    assertEquals("${f[1]} ${if (named) f[2] else ""} after $checked", expected.joinToString("\n"), b.says(f.drop(1)).joinToString("\n"))
                    checked++
                }
            }
        }
        assertEquals(510, checked)
    }
}
