package app.woodyard

import app.woodyard.data.model.Warehouse
import app.woodyard.data.movedTo
import app.woodyard.data.take
import app.woodyard.data.SaleDraft
import app.woodyard.data.StockPart
import app.woodyard.data.LotDelta
import app.woodyard.data.Lot
import app.woodyard.data.PartnerRow
import app.woodyard.data.PaymentDraft
import app.woodyard.data.StockInDraft
import app.woodyard.data.TruckDraft
import app.woodyard.data.export.Exports
import app.woodyard.data.export.Report
import app.woodyard.data.model.Cost
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.TruckStep
import app.woodyard.data.UserError
import app.woodyard.data.paid
import app.woodyard.data.partnerRows
import app.woodyard.data.readyNow
import app.woodyard.data.readyPart
import app.woodyard.data.sample.SampleRepository
import app.woodyard.data.sharedBy
import app.woodyard.data.splitBy
import app.woodyard.data.stockShares
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Who gets what of a truck. The same cases, and the same sums, as the web portal's truck_money.test.ts and repo.test.ts. */
class TruckMoneyTest {
    private fun pick(munn: Int, rate: Long, partner: String? = null) = Pickup("p", "w", munn * 40.0, rate, partnerId = partner)

    private fun truck(
        sell: Long, less: Long = 0, pickups: List<Pickup> = listOf(pick(60, 400, "usman"), pick(40, 400)), supplier: String? = "kamran",
        inside: Long = 550, collect: Long = 3_000, rent: Long = 4_000, rentBy: RentBy = RentBy.Me,
    ) = pickups.sumOf { it.kg }.let { kg ->
        Truck("t", "LES-1", "", null, "", kg, listOf(TruckDrop("b", kg, sell, less = less)), 0, rent, rentBy, emptyList(), 0, TruckStep.OnRoad, LocalDate.now(),
            pickups = pickups, collectCost = collect, insideRate = inside, supplyPartnerId = supplier)
    }

    /** You, the collecting partner, the supply partner. */
    private fun Truck.parts() = listOf(profit) + PartnerRole.entries.map { role -> money.shares.filter { it.role == role }.sumOf { it.amount } }

    @Test fun asAgreed() {
        assertEquals(listOf(16_400L, 3_600L, 8_000L), truck(750).parts())
        assertEquals(listOf(13_900L, 3_600L, 5_500L), truck(750, less = 5_000).parts())
        assertEquals(listOf(7_400L, 3_600L, 0L), truck(580).parts())
        assertEquals(listOf(4_000L, 0L, 8_000L), truck(750, pickups = listOf(pick(100, 560, "usman"))).parts())
        // All yours without partners, and half to one of them when only he shares.
        assertEquals(listOf(28_000L, 0L, 0L), truck(750, pickups = listOf(pick(100, 400)), supplier = null).parts())
        assertEquals(listOf(20_000L, 0L, 8_000L), truck(750, pickups = listOf(pick(100, 400))).parts())
    }

    @Test fun neverLosesOrMakesARupee() {
        // The same numbers every time.
        var seed = 7L
        fun any(from: Int, to: Int): Int { seed = seed * 16_807 % 2_147_483_647; return from + (seed % (to - from + 1)).toInt() }
        repeat(20_000) {
            val pickups = List(any(1, 6)) { pick(0, any(200, 700).toLong(), listOf(null, "usman", "bilal")[any(0, 2)]).copy(kg = any(1, 900_000) / 100.0) }
            val t = truck(
                any(400, 1_100).toLong(), if (any(0, 3) > 0) 0 else any(0, 500).toLong(), pickups, if (any(0, 1) > 0) "kamran" else null,
                any(300, 800).toLong(), any(0, 9_000).toLong(), any(0, 30_000).toLong(), RentBy.entries[any(0, 2)],
            )
            val m = t.money
            val cash = m.sale - t.pickups.sumOf { it.bill } - m.costs
            assertEquals("$t", cash, m.profit + m.shared)
            if (m.partners) assertEquals("$t", cash, m.collectProfit + m.supply)
            m.shares.forEach { s ->
                assertTrue("$t", s.amount >= 0)
                // Paid in parts, his share comes to the same, and never goes back.
                var before = 0L
                var paid = 0L
                while (paid < m.sale) {
                    val now = readyPart(s.amount, paid, m.sale)
                    assertTrue("$t", now in before..s.amount)
                    before = now
                    paid += any(1, m.sale.toInt().coerceAtLeast(1))
                }
                assertEquals(s.amount, readyPart(s.amount, m.sale, m.sale))
            }
        }
    }

    @Test fun aCostDividedByWeightAddsUp() {
        assertEquals(listOf(1_800L, 1_200L), splitBy(3_000, listOf(2_400.0, 1_600.0)))
        assertEquals(listOf(33L, 34L, 33L), splitBy(100, listOf(1.0, 1.0, 1.0)))
        assertEquals(listOf(0L), splitBy(0, listOf(5.0)))
    }

    // ---------- Saved, paid, changed and cancelled ----------

    private val repo = SampleRepository(latency = 0)
    private lateinit var usman: String
    private lateinit var kamran: String
    private fun who(id: String) = runBlocking { repo.person(id).first() }!!
    private fun trucks() = runBlocking { repo.trucks().first() }
    private fun rows(id: String): List<PartnerRow> = who(id).partnerRows(trucks(), trucks().paid(runBlocking { repo.people().first() }), runBlocking { repo.stockList().first() })
    private fun sums(id: String) = rows(id).map { listOf(it.share.amount, it.ready, it.due) }
    private fun pay(id: String, moneyIn: Boolean, amount: Long) = runBlocking { repo.savePayment(PaymentDraft(id, moneyIn, amount, PayMethod.Cash, false, null, emptyList(), LocalDate.now())) }

    private fun partner(name: String, role: PartnerRole) =
        runBlocking { repo.savePerson(Person("", name, PersonType.Partner, "Lahore", partnerRole = role), setOf(PersonType.Partner), 0).id }

    private fun draft(sell: Long = 750) = TruckDraft(
        warehouseId = "", number = "LES-1", driver = "", ownerId = null, kg = 4_000.0, drops = listOf(TruckDrop("sharif", 4_000.0, sell)), loadingLabour = 0,
        rent = 4_000, rentBy = RentBy.Me, otherCosts = emptyList(), slipPhotos = emptyList(), date = LocalDate.now(),
        pickups = listOf(Pickup("1", "ali", 2_400.0, 400, partnerId = usman), Pickup("2", "noor-ww", 1_600.0, 400)), collectCost = 3_000, insideRate = 550, supplyPartnerId = kamran,
    )

    private fun start() {
        usman = partner("Usman", PartnerRole.Collect)
        kamran = partner("Kamran", PartnerRole.Supply)
        // Sharif owes only for this truck.
        who("sharif").balance.let { if (it > 0) pay("sharif", true, it) }
    }

    private fun totals() = runBlocking { repo.people().first() }.map { listOf(it.id, it.balance, it.advanceUsed, it.wagesEarned, it.wagesSettled, it.sold) }

    @Test fun everyBalanceMovesOnceAndCancelPutsItBack() = runBlocking {
        start()
        val before = totals()
        val stock = repo.warehouses().first().map { it.stockKg }
        val ali = who("ali").advanceLeft
        val sent = repo.sendTruck(draft())
        assertEquals(16_400, sent.profit)
        assertEquals(ali - 24_000, who("ali").advanceLeft)
        assertEquals(-16_000, who("noor-ww").balance)
        assertEquals(75_000, who("sharif").balance)
        assertEquals(listOf(3_600L, 8_000L), listOf(usman, kamran).map { who(it).balance })
        assertEquals(stock, repo.warehouses().first().map { it.stockKg })
        assertEquals(550L, repo.insideRate().first())
        val saved = repo.entries().first().filter { it.refId == sent.id }
        assertEquals(setOf(EntryKind.Truck, EntryKind.StockIn), saved.map { it.kind }.toSet())
        // The purchase is in the lists of what was bought, and knows its truck.
        assertEquals(sent.id, repo.stockList().first().first { it.kg == 4_000.0 }.truckId)

        // Cancelled from either of its two entries, both go.
        repo.cancelEntry(saved.first { it.kind == EntryKind.StockIn }.id, "Wrong")
        assertEquals(before, totals())
        assertTrue(repo.entries().first().filter { it.refId == sent.id }.all { it.status == EntryStatus.Cancelled })
        assertTrue(repo.truck(sent.id).first()!!.cancelled)
        assertEquals(emptyList<Any>(), rows(usman))
    }

    @Test fun aShareIsReadyAsFarAsTheBuyerHasPaid() = runBlocking {
        start()
        val first = repo.sendTruck(draft())
        assertEquals(0, who(usman).readyNow)
        assertEquals(listOf(listOf(3_600L, 0L, 0L)), sums(usman))
        pay("sharif", true, 37_500)
        assertEquals(1_800, who(usman).readyNow)
        assertEquals(4_000, who(kamran).readyNow)
        // A second truck does not take the money of the first.
        repo.sendTruck(draft().copy(number = "LES-2"))
        assertEquals(1_800, who(usman).readyNow)
        assertEquals(5_400, who(usman).waiting)
        assertEquals(listOf(listOf(3_600L, 0L, 0L), listOf(3_600L, 1_800L, 1_800L)), sums(usman))
        pay(usman, false, 1_800)
        assertEquals(1_800, who(usman).wagesSettled)
        assertEquals(listOf(listOf(3_600L, 0L, 0L), listOf(3_600L, 1_800L, 0L)), sums(usman))
        // Changed so that he gets nothing of it: what he was paid is cut from his next share.
        repo.sendTruck(draft().copy(id = first.id, pickups = draft().pickups.map { it.copy(ratePerMunn = 600) }))
        assertEquals(-1_800, who(usman).readyNow)
        pay("sharif", true, 200_000)
        assertEquals(1_800, who(usman).readyNow)
    }

    @Test fun theInsidePriceIsOnlyAskedWhenSomeoneShares() {
        start()
        assertThrows(UserError::class.java) { runBlocking { repo.sendTruck(draft().copy(insideRate = 0)) } }
        val mine = draft().let { d -> d.copy(insideRate = 0, supplyPartnerId = null, pickups = d.pickups.map { it.copy(partnerId = null) }) }
        assertEquals(28_000, runBlocking { repo.sendTruck(mine) }.profit)
        runBlocking { repo.shareWorkshops(usman, listOf("noor-ww")) }
        assertEquals(usman, who("noor-ww").partnerId)
        runBlocking { repo.shareWorkshops(usman, emptyList()) }
        assertEquals(null, who("noor-ww").partnerId)
    }

    @Test fun eachPartnerHasHisOwnPercentage() {
        val shared = stockShares(listOf(pick(100, 400, "usman").copy(partnerShare = 40), pick(50, 345)), 4_500, 550).single()
        assertEquals(listOf(55_000L, 3_000L, 12_000L, 4_800L), listOf(shared.inside, shared.labour, shared.profit, shared.amount))
        // A loss is not his.
        assertEquals(0L, stockShares(listOf(pick(100, 400, "usman")), 0, 390).single().amount)
        start()
        runBlocking { repo.savePerson(who(usman).copy(sharePercent = 40), setOf(PersonType.Partner), 0) }
        runBlocking { repo.shareWorkshops(usman, listOf("ali")) }
        val people = runBlocking { repo.people().first() }.associateBy { it.id }
        val ali = Pickup("1", "ali", 2_400.0, 400)
        assertEquals(usman to 40L, ali.sharedBy(people).let { it.partnerId to it.partnerShare })
        // What was saved keeps what was agreed then.
        assertEquals(usman to 50L, ali.sharedBy(people, draft().pickups).let { it.partnerId to it.partnerShare })
        assertEquals(null, Pickup("2", "noor-ww", 1.0, 1).sharedBy(people).partnerId)
        runBlocking { repo.sendTruck(draft().let { d -> d.copy(supplyShare = 25, pickups = d.pickups.map { it.sharedBy(people) }) }) }
        assertEquals(listOf(2_880L, 4_000L), listOf(usman, kamran).map { who(it).balance })
    }

    @Test fun aShareComesWhenTheSawdustIsSold() = runBlocking {
        start()
        val id = repo.saveWarehouse(Warehouse("", "New yard", "Lahore", 0.0), 0.0).id
        val stock = { kg: Double, rate: Long, by: String? -> runBlocking {
            repo.saveStockIn(StockInDraft(id, LocalDate.now(), emptyList(), listOf(Pickup("1", "ali", kg, rate, partnerId = by)), listOf(Cost("Loader rickshaw rent", 1_200)), emptyList(), ""))
        } }
        val sell = { kg: Double, paid: Boolean -> runBlocking { repo.sellStock(SaleDraft(id, LocalDate.now(), kg, 550, paid, "b9", "Trading", "x")) } }
        // 60 munn shared at 400, with 1,200 to bring it, then 60 munn of his own at 345: nobody gets anything yet.
        stock(2_400.0, 400, usman)
        stock(2_400.0, 345, null)
        assertEquals(0, who(usman).balance)

        // 100 munn go: the 60 shared ones first, then 40 of the others.
        val first = sell(4_000.0, true)
        assertEquals(listOf(listOf(usman, 60L, 25_200L), listOf(null, 40L, 14_600L)), first.parts.map { listOf(it.partnerId, (it.kg / 40).toLong(), it.cost) })
        // Rs 33,000 for the shared part leaves 7,800, half of it his; the rest brings 7,400.
        assertEquals(listOf(3_900L, 11_300L), listOf(first.money.shared, first.profit))
        assertEquals(3_900, who(usman).readyNow)
        assertEquals(0, who("biz-b9").balance)
        assertEquals("Sold to Trading", first.title)

        // What is left costs what it cost: 20 munn at 365.
        val left = repo.warehouses().first().first { it.id == id }
        assertEquals(800.0, left.stockKg, 0.001)
        assertEquals(365.0, left.avgCostPerMunn, 0.01)

        // Cancelled, all of it is back, also whose it was.
        repo.cancelEntry(repo.entries().first().first { it.refId == first.id }.id, "Wrong")
        assertEquals(0, who(usman).balance)
        val again = sell(2_400.0, false)
        assertEquals(listOf(usman), again.parts.map { it.partnerId })
        // Not paid yet: it stands on Trading, and his share waits.
        assertEquals(33_000, who("biz-b9").balance)
        assertEquals(listOf(0L, 3_900L), listOf(who(usman).readyNow, who(usman).waiting))
        assertThrows(UserError::class.java) { sell(40_000.0, true) }
        // On paper: what it was sold for, what it had cost, and his percentage.
        val paper = Exports.partner("Yard", who(usman), rows(usman), repo.people().first().associateBy { it.id })
        val part = paper.extras.first().rows.toMap()
        assertEquals(listOf("Rs 33,000", "Rs 25,200", "Rs 7,800", "Rs 3,900"), listOf("Sold", "Workshop and labour", "Profit", "Your share, 50%").map { part[it] })
    }

    @Test fun theOldestGoesFirstAndNothingIsLostInRounding() {
        val yard = Warehouse("w", "Yard", "Lahore", 1_000.0, avgCostPerMunn = 400.0)
        fun lot(id: String, day: Int, kg: Double, cost: Long, by: String?) = Lot(id, "w", LocalDate.of(2026, 1, day), 0, by, 50, kg, cost)
        // 100 kg are from before there were lots: they are the oldest, and yours.
        val lots = listOf(lot("c", 3, 400.0, 0, null), lot("a", 1, 300.0, 3_001, "usman"), lot("b", 2, 200.0, 2_000, "ahmad"))
        assertEquals(listOf("", "a"), lots.take(yard, 200.0).pieces.map { it.id })
        val all = lots.take(yard, 1_000.0)
        assertEquals(listOf("", "a", "b", "c"), all.pieces.map { it.id })
        assertEquals(10_000L, all.parts.sumOf { it.cost })
        val third = lots.take(yard, 200.0).lots.getValue("a")
        assertEquals(LotDelta(-100.0, -1_000), third)
        // Weighed and found to be less: what is missing went from the oldest.
        assertEquals(listOf("b"), lots.take(yard.copy(stockKg = 600.0), 200.0).pieces.map { it.id })
        // While nothing there is shared, it all goes at the average as before.
        assertEquals(emptyList<StockPart>(), listOf(lot("c", 3, 400.0, 0, null)).take(yard, 500.0).parts)
        // A move keeps the age and adds what it cost to bring it.
        val moved = lots.take(yard, 600.0).movedTo("x", 600)
        assertEquals(listOf(null, "usman", "ahmad"), moved.map { it.partnerId })
        assertEquals(listOf(0L, 3_301L, 2_200L), moved.map { it.cost })
    }

    @Test fun aPartnersPaperHoldsOnlyHisSide() = runBlocking {
        start()
        repo.sendTruck(draft())
        pay("sharif", true, 37_500)
        val named = repo.people().first().associateBy { it.id }
        fun Report.words() = (rows.flatten() + totals.flatMap { it.toList() } + extras.flatMap { x -> x.rows.flatMap { it.toList() } }).joinToString("\n")
        val collects = Exports.partner("Yard", who(usman), rows(usman), named)
        assertEquals(listOf("Rs 1,800", "Rs 1,800", "Rs 3,600", "Rs 0"), collects.totals.map { it.second })
        assertEquals("Rs 7,200", collects.extras.single().rows.first { it.first == "Profit" }.second)
        assertFalse("750" in collects.words() || "75,000" in collects.words() || "Sharif" in collects.words())
        val sells = Exports.partner("Yard", who(kamran), rows(kamran), named)
        assertEquals("Rs 16,000", sells.extras.single().rows.first { it.first == "Profit" }.second)
        assertFalse("400" in sells.words().replace("Rs 4,000", "") || "Ali" in sells.words())
        assertTrue(Exports.partner("Yard", who(kamran), rows(kamran), named, details = false).extras.isEmpty())
    }
}
