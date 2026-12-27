package app.woodyard

import org.junit.Assert.assertTrue
import app.woodyard.data.model.Cost
import app.woodyard.data.PaymentDraft
import app.woodyard.data.PersonDelta
import app.woodyard.data.paidDrops
import app.woodyard.data.Postings
import app.woodyard.data.StockInDraft
import app.woodyard.data.UserError
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.TruckDraft
import app.woodyard.data.WagesDraft
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.blendAverage
import app.woodyard.data.model.owedByMe
import app.woodyard.data.model.ratePerMunnText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import app.woodyard.data.model.EntryKind
import org.junit.Test
import java.time.LocalDate

class PostingsTest {
    private val ali = Person("ali", "Ali Workshop", PersonType.Workshop, "Lahore", advanceGiven = 50_000, balance = 50_000)
    private val bashir = Person("bashir", "Bashir", PersonType.Labourer, "Lahore", rate = "Rs 20 per munn", advanceGiven = 2_000)
    private val lahore = Warehouse("lahore", "Lahore warehouse", "Lahore", 4_000.0)
    private val people = listOf(ali, bashir).associateBy { it.id }

    @Test fun stockInTakesBillFromAdvanceAndAddsWages() {
        val draft = StockInDraft(
            "lahore", LocalDate.of(2026, 12, 19), listOf("bashir"),
            listOf(Pickup("p1", "ali", 50.0 * 40, 350)), emptyList(), emptyList(), "",
        )
        val p = Postings.stockIn(draft, people, lahore, 40.0)
        assertEquals(-17_500L, p.people.getValue("ali").balance)
        assertEquals(17_500L, p.people.getValue("ali").advanceUsed)
        assertEquals(1_000L, p.people.getValue("bashir").wagesEarned)
        assertEquals(2_000.0, p.stock.getValue("lahore"), 0.0)
        assertEquals(2_000.0, p.month.getValue("byCity.lahore"), 0.0)
        assertEquals(-17_500L, p.amount)
    }

    @Test fun labourersCollectingTogetherShareTheWeight() {
        val akram = bashir.copy(id = "akram", name = "Akram")
        val draft = StockInDraft(
            "lahore", LocalDate.of(2026, 12, 19), listOf("bashir", "akram"),
            listOf(Pickup("p1", "ali", 50.0 * 40, 350)), emptyList(), emptyList(), "",
        )
        val p = Postings.stockIn(draft, people + (akram.id to akram), lahore, 40.0)
        assertEquals(500L, p.people.getValue("bashir").wagesEarned)
        assertEquals(500L, p.people.getValue("akram").wagesEarned)
        assertEquals(17_500L, p.people.getValue("ali").advanceUsed)
        assertEquals(2_000.0, p.stock.getValue("lahore"), 0.0)
    }

    @Test fun initialWorkshopAdvanceUsesOneNormalCashPosting() {
        val workshop = ali.copy(id = "new-workshop", balance = 0, advanceGiven = 0)
        val posting = requireNotNull(Postings.initialWorkshopAdvance(workshop, 50_000))
        assertEquals(EntryKind.Advance, posting.kind)
        assertEquals(-50_000L, posting.amount)
        assertEquals(-50_000L, posting.cash)
        assertEquals(50_000L, posting.people.getValue(workshop.id).balance)
        assertEquals(50_000L, posting.people.getValue(workshop.id).advanceGiven)
        assertEquals(workshop.id, posting.ledger.single().personId)
        assertEquals(50_000L, posting.ledger.single().change)
        assertNull(Postings.initialWorkshopAdvance(workshop, 0))
    }

    @Test(expected = UserError::class) fun invalidInitialAdvanceIsRejectedBeforeSaving() {
        Postings.initialWorkshopAdvance(ali, Postings.MAX_AMOUNT)
    }

    @Test fun aRateIsStoredInTheWordsItIsReadFrom() {
        assertNull(ratePerMunnText(""))
        assertEquals(20L, ali.copy(rate = ratePerMunnText("20")).ratePerMunn)
    }

    @Test fun cashPaymentMovesCash() {
        val p = Postings.payment(PaymentDraft("ali", false, 20_000, PayMethod.Cash, true, null, emptyList(), LocalDate.now()), ali)
        assertEquals(20_000L, p.people.getValue("ali").advanceGiven)
        assertEquals(-20_000L, p.cash)
    }

    @Test(expected = UserError::class) fun wagesCannotUseMoreAdvanceThanLeft() {
        Postings.wages(WagesDraft("bashir", fromAdvance = 5_000, cash = 0), bashir)
    }

    @Test fun cancellingUndoesExactly() {
        val p = Postings.payment(PaymentDraft("ali", true, 9_000, PayMethod.Cash, false, null, emptyList(), LocalDate.now()), ali)
        val delta = p.people.getValue("ali")
        assertEquals(emptyMap<String, Long>(), (delta + -delta).asMap())
    }

    @Test fun stockInCostsTheBillsTheWagesAndEverythingElse() {
        val empty = lahore.copy(stockKg = 0.0)
        val draft = StockInDraft(
            "lahore", LocalDate.of(2026, 12, 19), listOf("bashir"),
            listOf(Pickup("p1", "ali", 100.0 * 40, 400)), listOf(Cost("Rickshaw", 1_000)), emptyList(), "",
        )
        val p = Postings.stockIn(draft, people, empty, 40.0)
        val cost = 40_000.0 + p.month.getValue("wages") + 1_000
        assertTrue(p.month.getValue("wages") > 0)
        assertEquals(mapOf("lahore" to cost), p.cost)
        assertEquals(cost / 100, blendAverage(0.0, 0.0, 4_000.0, cost), 0.0001)
        // 100 munn at 400 already there, 100 more at 500 -> 450; taken back, 400 again.
        assertEquals(450.0, blendAverage(4_000.0, 400.0, 4_000.0, 50_000.0), 0.0)
        assertEquals(400.0, blendAverage(8_000.0, 450.0, -4_000.0, -50_000.0), 0.0)
    }

    private val kiln = Person("kiln", "Kiln", PersonType.Buyer, "Kasur", rate = "Rs 500 per munn")
    private fun truck(vararg drops: TruckDrop) = TruckDraft(
        warehouseId = "lahore", number = "les-1", driver = "", ownerId = null, kg = drops.sumOf { it.kg }, drops = drops.toList(),
        loadingLabour = 0, rent = 1_000, rentBy = RentBy.Me, otherCosts = emptyList(), slipPhotos = listOf("new"), date = LocalDate.of(2026, 12, 24),
    )

    @Test fun twoDropsForOneBuyerCountTogether() {
        val t = Postings.newTruck("t", truck(TruckDrop("kiln", 400.0, 500), TruckDrop("kiln", 800.0, 550)), lahore)
        val p = Postings.truck(t, mapOf("kiln" to kiln), lahore)
        assertEquals(16_000L, p.people.getValue("kiln").balance)
        assertEquals(16_000.0, p.month.getValue("topBuyers.Kiln"), 0.0)
        assertEquals(mapOf("kiln" to 550L), Postings.newRates(t, mapOf("kiln" to kiln)))
    }

    @Test fun changingAnOldTruckDoesNotBringBackItsOldRate() {
        val old = Postings.newTruck("t", truck(TruckDrop("kiln", 400.0, 500)), lahore)
        // The kiln's usual rate has moved on since.
        val now = mapOf("kiln" to kiln.copy(rate = "Rs 600 per munn"))
        assertEquals(emptyMap<String, Long>(), Postings.newRates(old, now, old))
        val changed = Postings.newTruck("t", truck(TruckDrop("kiln", 400.0, 650)), lahore)
        assertEquals(mapOf("kiln" to 650L), Postings.newRates(changed, now, old))
    }

    @Test fun whatTheBuyerGivesWithTheTruckIsCash() {
        // 10 munn at 500 with 2,000 given, and 20 at 550 with more than its bill.
        val t = Postings.newTruck("t", truck(TruckDrop("kiln", 400.0, 500, paid = 2_000), TruckDrop("kiln", 800.0, 550, paid = 99_999)).copy(number = ""), lahore)
        val p = Postings.truck(t, emptyMap(), lahore)
        assertEquals("Truck", p.title)
        assertEquals(PersonDelta(balance = 3_000, sold = 16_000, received = 13_000), p.people["kiln"])
        assertEquals(listOf(3_000L to 2_000L, 0L to 11_000L), p.ledger.map { it.change to it.paid })
        assertEquals(13_000 - t.money.sendCosts, p.cash)
        // It is for this truck, also when an older one is still open; the rest of what he owes stands on the newest first.
        val older = t.copy(id = "o", date = t.date.minusDays(1), drops = listOf(TruckDrop("kiln", 400.0, 500)))
        fun paid(balance: Long) = listOf(t, older).paidDrops(listOf(Person("kiln", "kiln", PersonType.Buyer, "Lahore", balance = balance)))
        assertEquals(mapOf("t" to listOf(2_000L, 11_000L), "o" to listOf(0L)), paid(8_000))
        assertEquals(mapOf("t" to listOf(2_000L, 11_000L), "o" to listOf(5_000L)), paid(3_000))
    }

    @Test fun aChangedTruckKeepsWhatWasNotTyped() {
        val old = Postings.newTruck("t", truck(TruckDrop("kiln", 400.0, 500)), lahore.copy(avgCostPerMunn = 300.0))
            .copy(step = TruckStep.Delivered, time = "1:40 PM", photos = listOf("old"))
        val new = Postings.changedTruck(old, truck(TruckDrop("kiln", 800.0, 500)), lahore.copy(avgCostPerMunn = 400.0))
        assertEquals(listOf("old", "new"), new.photos)
        assertEquals(listOf("t", "1:40 PM", 300L, TruckStep.Delivered, 800.0), listOf(new.id, new.time, new.avgCostPerMunn, new.step, new.kg))
        assertEquals(EntryStatus.Done, Postings.truck(new, mapOf("kiln" to kiln), lahore).status)
    }

    @Test fun truckProfitUsesAverageCost() {
        val w = lahore.copy(avgCostPerMunn = 400.0)
        val d = app.woodyard.data.TruckDraft(
            "lahore", "LES-1", "", "", 60.0 * 40, listOf(app.woodyard.data.model.TruckDrop("madina", 60.0 * 40, 600)),
            0, 0, app.woodyard.data.model.RentBy.Me, emptyList(), emptyList(), LocalDate.now(),
        )
        val t = Postings.newTruck("t1", d, w)
        assertEquals(24_000L, t.sawdustCost)
        assertEquals(12_000L, t.profit)
    }

    @Test fun moveBlendsSourceAverageAndCost() {
        val from = lahore.copy(avgCostPerMunn = 400.0)
        val to = Warehouse("fsd", "Faisalabad", "Faisalabad", 0.0)
        // 10 munn at 400 + Rs 1,000 transport = 500 per munn
        val p = Postings.move(from, to, 400.0, null, 1_000)
        assertEquals(mapOf("lahore" to -4_000.0, "fsd" to 5_000.0), p.cost)
        assertEquals(500.0, blendAverage(0.0, 0.0, 400.0, p.cost.getValue("fsd")), 0.0)
        assertEquals(400.0, blendAverage(4_000.0, 400.0, 400.0, 0.0), 0.0)
    }

    @Test fun toGiveCountsLabourersWorkshopsAndBuyers() {
        assertEquals(1_500L, bashir.copy(balance = 1_500).owedByMe)
        assertEquals(3_000L, ali.copy(balance = -3_000).owedByMe)
        assertEquals(0L, ali.owedByMe)
    }

    // ---- QA report P0: money signs, one rule for every person type ----

    private fun pay(p: Person, amount: Long, moneyIn: Boolean = false, advance: Boolean = false, date: LocalDate = LocalDate.now()) =
        Postings.payment(PaymentDraft(p.id, moneyIn, amount, PayMethod.Cash, advance, null, emptyList(), date), p)

    @Test fun payingAWorkshopWeOweLowersWhatWeOwe() {
        val owed = ali.copy(balance = -6_000) // we owe the workshop Rs 6,000
        val p = pay(owed, 2_000)
        assertEquals(2_000L, p.people.getValue("ali").balance) // -6,000 -> -4,000
        assertEquals(4_000L, owed.copy(balance = owed.balance + p.people.getValue("ali").balance).owedByMe)
        assertEquals(-2_000L, p.cash)
    }

    @Test fun payingALabourerOrSupplierLowersWhatWeOwe() {
        assertEquals(-1_500L, pay(bashir.copy(balance = 5_000), 1_500).people.getValue("bashir").balance)
        val supplier = Person("s", "Supplier", PersonType.Other, "Lahore", balance = 1_000)
        assertEquals(-300L, pay(supplier, 300).people.getValue("s").balance)
    }

    @Test fun labourAdvanceIsNotAddedToToGive() {
        val d = pay(bashir.copy(advanceGiven = 0), 1_000, advance = true).people.getValue("bashir")
        assertEquals(-1_000L, d.balance)
        assertEquals(1_000L, d.advanceGiven)
        assertEquals(0L, bashir.copy(balance = d.balance).owedByMe)
    }

    @Test fun workshopAdvanceRaisesWhatTheyHold() {
        assertEquals(5_000L, pay(ali, 5_000, advance = true).people.getValue("ali").balance)
    }

    @Test fun buyerMoneyInLowersWhatTheyOwe() {
        val buyer = Person("b", "Buyer", PersonType.Buyer, "Kasur", balance = 6_000)
        val d = pay(buyer, 2_500, moneyIn = true).people.getValue("b")
        assertEquals(-2_500L, d.balance)
        assertEquals(2_500L, d.received)
    }

    @Test fun payLaterExpenseRaisesWhatWeOweForEveryType() {
        fun later(p: Person) = Postings.expense(
            app.woodyard.data.ExpenseDraft("t", 250, null, null, p.id, false, emptyList(), LocalDate.now()), "Tea", p,
        ).people.getValue(p.id).balance
        assertEquals(250L, later(Person("s", "Supplier", PersonType.Other, "Lahore", balance = 1_000)))
        assertEquals(-250L, later(ali)) // a workshop: below zero = we owe them
        assertEquals(250L, later(bashir))
    }

    @Test fun moveNamesTheWarehouseItWentTo() {
        val from = app.woodyard.data.model.Warehouse("a", "A", "Lahore", stockKg = 4_000.0)
        val to = app.woodyard.data.model.Warehouse("b", "B", "Kasur", 0.0)
        assertEquals("b", Postings.move(from, to, 400.0, null, 0).payload["toWarehouseId"])
    }

    /** Developer report P1: pay later with nobody named used to save and then vanish from "To give". */
    @Test(expected = UserError::class) fun payLaterExpenseNeedsAPerson() {
        Postings.expense(app.woodyard.data.ExpenseDraft("t", 2_000, null, null, null, false, emptyList(), LocalDate.now()), "Truck rent", null)
    }

    @Test fun wagesCutFromAdvanceOnlyMoveCash() {
        // earned 2,000, advance 1,000 already taken off: he is owed 1,000
        val owed = bashir.copy(wagesEarned = 2_000, advanceGiven = 1_000, balance = 1_000)
        val d = Postings.wages(WagesDraft("bashir", fromAdvance = 1_000, cash = 1_000), owed).people.getValue("bashir")
        assertEquals(-1_000L, d.balance)
        assertEquals(1_000L, d.advanceUsed)
        assertEquals(2_000L, d.wagesSettled)
    }

    @Test(expected = UserError::class) fun futureDatesAreRefused() {
        pay(ali, 10, date = LocalDate.now().plusDays(1))
    }

    @Test(expected = UserError::class) fun hugeAmountsAreRefused() {
        pay(ali, 999_999_999)
    }

    @Test(expected = UserError::class) fun samePhoneTwiceIsRefused() {
        Postings.checkDuplicate(Person("", "Other name", PersonType.Buyer, "Multan", phone = "0300 111 2222"),
            listOf(Person("x", "QA Buyer", PersonType.Buyer, "Multan", phone = "03001112222")))
    }

    @Test(expected = UserError::class) fun sameNameAndCityTwiceIsRefused() {
        Postings.checkDuplicate(Person("", "qa buyer", PersonType.Buyer, "Multan"), listOf(Person("x", "QA Buyer", PersonType.Buyer, "Multan")))
    }

    private fun cashPurchase(seller: String, paidCash: Boolean, workshopId: String = "") = StockInDraft(
        "lahore", LocalDate.of(2026, 12, 19), emptyList(),
        listOf(Pickup("p1", workshopId, 100.0 * 40, 400, seller = seller, paidCash = paidCash)), emptyList(), emptyList(), "",
    )

    @Test fun cashPurchasePaidNowTakesCashAndOwesNobody() {
        val (draft, added) = Postings.resolveSellers(cashPurchase("Akram", paidCash = true), people.values, lahore) { "new" }
        val p = Postings.stockIn(draft, people, lahore, 40.0)
        assertEquals(0, added.size)
        assertEquals(-40_000L, p.cash)
        assertEquals(-40_000L, p.amount)
        assertEquals(4_000.0, p.stock.getValue("lahore"), 0.0)
        assertEquals(emptyMap<String, Any>(), p.people)
        assertEquals("Lahore \u00b7 1 cash purchase", p.detail)
    }

    @Test fun cashPurchasePaidLaterSavesTheSellerAndOwesThem() {
        val (draft, added) = Postings.resolveSellers(cashPurchase("Akram", paidCash = false), people.values, lahore) { "new" }
        val akram = added.single()
        assertEquals(PersonType.Other, akram.type)
        val p = Postings.stockIn(draft, people + (akram.id to akram), lahore, 40.0)
        assertEquals(40_000L, p.people.getValue("new").balance)
        assertEquals(0L, p.people.getValue("new").advanceUsed)
        assertEquals(0L, p.cash)
        assertEquals(40_000L, akram.copy(balance = 40_000).owedByMe)
        // The next time, the same name is the same person.
        val again = Postings.resolveSellers(cashPurchase("akram ", paidCash = false), people.values + akram, lahore) { "other" }
        assertEquals(0, again.second.size)
        assertEquals("new", again.first.pickups.single().workshopId)
    }

    @Test(expected = UserError::class) fun payingLaterNeedsTheSellersName() {
        Postings.resolveSellers(cashPurchase(" ", paidCash = false), people.values, lahore) { "new" }
    }

    @Test fun workshopPaidInCashKeepsItsAdvance() {
        val draft = StockInDraft(
            "lahore", LocalDate.of(2026, 12, 19), emptyList(),
            listOf(Pickup("p1", "ali", 50.0 * 40, 350, paidCash = true)), emptyList(), emptyList(), "",
        )
        val p = Postings.stockIn(draft, people, lahore, 40.0)
        assertEquals(0L, p.people.getValue("ali").balance)
        assertEquals(0L, p.people.getValue("ali").advanceUsed)
        assertEquals(-17_500L, p.cash)
        assertEquals(17_500L, p.ledger.single().paid)
        assertEquals(0L, p.ledger.single().change)
        assertEquals(listOf("ali"), p.personIds)
    }

    private fun partPaid(pickup: Pickup) = StockInDraft("lahore", LocalDate.of(2026, 12, 19), listOf("bashir"), listOf(pickup), emptyList(), emptyList(), "")

    @Test fun partCashCutsOnlyTheRestFromTheAdvance() {
        val p = Postings.stockIn(partPaid(Pickup("p1", "ali", 100.0 * 40, 400, paidPart = 10_000)), people, lahore, 40.0)
        assertEquals(-30_000L, p.people.getValue("ali").balance)
        assertEquals(30_000L, p.people.getValue("ali").advanceUsed)
        assertEquals(-10_000L, p.cash)
        assertEquals(-40_000L, p.amount)
        val line = p.ledger.first { it.personId == "ali" }
        assertEquals(-30_000L, line.change)
        assertEquals(10_000L, line.paid)
        assertEquals("1 labourer \u00b7 part paid in cash", line.detail)
    }

    @Test fun partCashToASellerOwesTheRest() {
        val (draft, added) = Postings.resolveSellers(partPaid(Pickup("p1", "", 100.0 * 40, 400, seller = "Akram", paidPart = 10_000)), people.values, lahore) { "new" }
        val p = Postings.stockIn(draft, people + (added.single().id to added.single()), lahore, 40.0)
        assertEquals(30_000L, p.people.getValue("new").balance)
        assertEquals(-10_000L, p.cash)
    }

    @Test(expected = UserError::class) fun partCashMustBeLessThanTheBill() {
        Postings.stockIn(partPaid(Pickup("p1", "ali", 100.0 * 40, 400, paidPart = 40_000)), people, lahore, 40.0)
    }
}
