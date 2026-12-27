package app.woodyard

import app.woodyard.data.Postings
import app.woodyard.data.SaleDraft
import app.woodyard.data.StockInDraft
import app.woodyard.data.StockInRecord
import app.woodyard.data.StockSum
import app.woodyard.data.UserError
import app.woodyard.data.Whose
import app.woodyard.data.partOf
import app.woodyard.data.pickupsOf
import app.woodyard.data.whose
import app.woodyard.data.mineAndShared
import app.woodyard.data.owners
import app.woodyard.data.model.Cost
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.data.sample.SampleRepository
import app.woodyard.data.take
import app.woodyard.data.wageIn
import app.woodyard.feature.stockin.savedValues
import app.woodyard.feature.stockin.costs
import app.woodyard.feature.stockin.purchases
import app.woodyard.ui.form.FormValues
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** A saved stock in is changed: everything counts once, also when some of it was already sold. And what is yours apart from what is shared. */
class StockInChangeTest {
    private val repo = SampleRepository(latency = 0)
    private val today = LocalDate.now()
    private var yard = ""
    private var usman = ""

    @Before fun open() = runBlocking {
        repo.login("0300 1234567", "secret123", true)
        repo.openBusiness(repo.businesses().first().first().id)
        yard = repo.saveWarehouse(Warehouse("", "New yard", "Lahore", 0.0), 0.0).id
        usman = repo.savePerson(Person("", "Usman", PersonType.Partner, "Lahore", partnerRole = PartnerRole.Collect, sharePercent = 40), setOf(PersonType.Partner), 0).id
    }

    private fun cash(munn: Int, rate: Long, by: String? = null) = Pickup("c", "", munn * 40.0, rate, seller = "", paidCash = true, partnerId = by, partnerShare = 40)
    private fun draft(vararg from: Pickup) = StockInDraft(yard, today, emptyList(), from.toList(), emptyList(), emptyList(), "")
    private fun save(d: StockInDraft) = runBlocking { repo.saveStockIn(d).id }
    private fun yard() = runBlocking { repo.warehouses().first().first { it.id == yard } }
    private fun who(id: String) = runBlocking { repo.person(id).first()!! }
    private fun inYard() = runBlocking { repo.stockList().first().filter { it.warehouseId == yard } }
    private fun sell(munn: Int) = runBlocking { repo.sellStock(SaleDraft(yard, today, munn * 40.0, 600, true, "b9", "Trading", "x")) }
    private fun cashInHand() = runBlocking { repo.home().first().cashInHand }

    @Test fun moreLabourAndCostsAreAddedAndCountOnce() {
        val hand = cashInHand(); val ali = who("ali").balance; val bashir = who("bashir").balance
        val d = draft(Pickup("1", "ali", 2_400.0, 350), cash(20, 300))
        val first = save(d)
        val changed = d.copy(labourerIds = listOf("bashir"), costs = listOf(Cost("Loader rickshaw rent", 1_200)), changes = first)
        val second = save(changed)
        val r = inYard().single()
        assertEquals(second, r.id)
        assertEquals(EntryStatus.Cancelled, runBlocking { repo.entry(first).first() }!!.status)
        val wage = who("bashir").wageFor(3_200.0)
        assertTrue(wage > 0)
        assertEquals(listOf(3_200.0, 21_000 + 6_000 + 1_200 + wage), listOf(yard().stockKg, r.total))
        assertEquals(r.total / 80.0, yard().avgCostPerMunn, 0.001)
        assertEquals(listOf(ali - 21_000, bashir + wage, hand - 7_200), listOf(who("ali").balance, who("bashir").balance, cashInHand()))
        // Saved once more with nothing changed, nothing moves.
        save(changed.copy(changes = second))
        assertEquals(listOf(ali - 21_000, bashir + wage, hand - 7_200), listOf(who("ali").balance, who("bashir").balance, cashInHand()))
        assertEquals(r.total / 80.0, yard().avgCostPerMunn, 0.001)
        assertThrows(UserError::class.java) { save(changed.copy(changes = first)) }
    }

    @Test fun whatWasSoldStaysSoldFromTheSameStock() {
        val own = draft(cash(40, 400))
        val first = save(own)
        save(draft(cash(20, 600, usman)))
        assertEquals(listOf(null), sell(10).parts.map { it.partnerId })
        val worth = yard().let { it.stockKg / 40 * it.avgCostPerMunn }
        save(own.copy(costs = listOf(Cost("Food", 1_000)), changes = first))
        // 50 munn are left, worth what they were and the new cost.
        assertEquals(2_000.0, yard().stockKg, 0.001)
        assertEquals(worth + 1_000, yard().let { it.stockKg / 40 * it.avgCostPerMunn }, 0.1)
        // Still the 30 munn of your own first, and all 20 of the shared ones after them.
        val left = runBlocking { repo.lots().first() }.take(yard(), 2_000.0)
        assertEquals(listOf(null to 1_200.0, usman to 800.0), left.parts.map { it.partnerId to it.kg })
        assertEquals(12_000L, left.parts.last().cost)
        // The banner says the same: what is there now, whose it is, and what it cost.
        val (mine, shared) = runBlocking { repo.lots().first() }.owners(yard())
        assertEquals(listOf(1_200.0, 800.0), listOf(mine.kg, shared.kg))
        assertEquals(listOf(Math.round(worth) + 1_000 - 12_000, 12_000L), listOf(mine.cost, shared.cost))
        // What has left cannot be taken out of it, but it can be made smaller down to that.
        val now = inYard().first { r -> r.pickups.all { it.partnerId == null } }.id
        assertThrows(UserError::class.java) { save(draft(cash(9, 400)).copy(changes = now)) }
        save(draft(cash(30, 400)).copy(changes = now))
        assertEquals(1_600.0, yard().stockKg, 0.001)
    }

    @Test fun aCashPurchaseBecomesSharedAndIsHisWhenItIsSold() {
        val first = save(draft(cash(40, 400)))
        save(draft(cash(40, 400, usman)).copy(changes = first))
        val sale = sell(40)
        assertEquals(listOf(usman), sale.parts.map { it.partnerId })
        // Rs 24,000 less 16,000: 40% of 8,000.
        assertEquals(3_200, who(usman).balance)
    }

    @Test fun whatWasAgreedStays() {
        val bashir = Person("b", "Bashir", PersonType.Labourer, "Lahore", rate = "Rs 30 per munn")
        val old = StockInRecord("e", today, listOf("b"), listOf(Pickup("1", "w", 4_000.0, 350)), wages = mapOf("b" to 2_000L))
        // Saved at Rs 20 a munn; his rate is 30 now.
        assertEquals(listOf(2_000L, 1_000L, 1_500L), listOf(bashir.wageIn(old, 4_000.0), bashir.wageIn(old, 2_000.0), bashir.wageIn(null, 2_000.0)))
        assertEquals(3_000, bashir.wageIn(old.copy(wages = emptyMap()), 4_000.0))
        // The workshop's usual rate went up since: an old stock in with a new labourer does not bring the old rate back.
        val people = mapOf("w" to Person("w", "W", PersonType.Workshop, "Lahore", rate = "Rs 400 per munn"))
        val d = StockInDraft("y", today, emptyList(), old.pickups, emptyList(), emptyList(), "")
        assertEquals(emptyMap<String, Long>(), Postings.newRates(d, people, old))
        assertEquals(mapOf("w" to 360L), Postings.newRates(d.copy(pickups = old.pickups.map { it.copy(ratePerMunn = 360) }), people, old))
    }

    @Test fun mineAndPartnershipAreAllOfIt() {
        val mixed = StockInRecord("a", today, emptyList(), listOf(cash(10, 400), cash(20, 500, usman)), costs = listOf(Cost("Food", 1_000)))
        val own = StockInRecord("b", today, emptyList(), listOf(cash(5, 300)))
        assertEquals(StockSum(600.0, 4_333 + 1_500) to StockSum(800.0, 10_667), listOf(mixed, own).mineAndShared())
        assertEquals(StockSum(0.0, 0) to StockSum(0.0, 0), emptyList<StockInRecord>().mineAndShared())
        // Under a tab each row counts only that part of it, so the rows add up to the card on top.
        assertEquals(listOf(Whose.All, Whose.Mine), listOf(mixed.whose, own.whose))
        assertEquals(listOf(StockSum(400.0, 4_333), StockSum(800.0, 10_667)), listOf(Whose.Mine, Whose.Shared).map { mixed.partOf(it) })
        assertEquals(listOf(listOf(20 * 40.0), emptyList()), listOf(mixed, own).map { r -> r.pickupsOf(Whose.Shared).map { it.kg } })
    }

    @Test fun thePageStartsWithEverythingAsItWasSaved() {
        val s = StockInRecord(
            "e", today.minusDays(3), listOf("bashir"),
            listOf(Pickup("1", "ali", 2_410.5, 350, paidPart = 500), Pickup("2", "ali", 40.0, 300), Pickup("3", "p7", 1_055.2, 480, seller = "Akram", sellerPhone = "0300", partnerId = usman, partnerShare = 40), cash(3, 410)),
            yard, listOf(Cost("Food", 300), Cost("Loader rickshaw rent", 1_500)), note = "Wet", photos = listOf("x"),
        )
        val v = FormValues(savedValues(s))
        fun Pickup.kept() = listOf(if (isDirect) "" else workshopId, kg, ratePerMunn, seller, sellerPhone, paidCash, paidPart, chosen)
        assertEquals(s.pickups.map { it.copy(chosen = it.partnerId ?: "mine").kept() }, v.purchases(emptyList<Person>()).map { it.kept() })
        assertEquals(s.costs.toSet(), v.costs().toSet())
        assertEquals(listOf(s.date, s.labourerIds, s.note, s.photos, yard), listOf("date", "labourerIds", "note", "photos", "warehouseId").map { v.get<Any>(it) })
    }
}
