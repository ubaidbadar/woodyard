package app.woodyard

import app.woodyard.data.PaymentDraft
import app.woodyard.data.Postings
import app.woodyard.data.StockInDraft
import app.woodyard.data.UserError
import app.woodyard.data.WagesDraft
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.blendAverage
import app.woodyard.data.model.owedByMe
import org.junit.Assert.assertEquals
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
            listOf(Pickup("p1", "bashir", "ali", 50.0 * 40, 350)), emptyList(), emptyList(), "",
        )
        val p = Postings.stockIn(draft, people, lahore, 40.0)
        assertEquals(-17_500L, p.people.getValue("ali").balance)
        assertEquals(17_500L, p.people.getValue("ali").advanceUsed)
        assertEquals(1_000L, p.people.getValue("bashir").wagesEarned)
        assertEquals(2_000.0, p.stock.getValue("lahore"), 0.0)
        assertEquals(2_000.0, p.month.getValue("byCity.Lahore"), 0.0)
        assertEquals(-17_500L, p.amount)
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

    @Test fun stockInSetsAverageCostFromWorkshopBills() {
        val empty = lahore.copy(stockKg = 0.0)
        val draft = StockInDraft(
            "lahore", LocalDate.of(2026, 12, 19), listOf("bashir"),
            listOf(Pickup("p1", "bashir", "ali", 100.0 * 40, 400)), emptyList(), emptyList(), "",
        )
        assertEquals(400L, Postings.stockIn(draft, people, empty, 40.0).average.getValue("lahore"))
        // 100 munn at 400 already there, 100 more at 500 -> 450
        val more = draft.copy(pickups = listOf(Pickup("p1", "bashir", "ali", 100.0 * 40, 500)))
        assertEquals(450L, Postings.stockIn(more, people, empty.copy(stockKg = 4_000.0, avgCostPerMunn = 400), 40.0).average.getValue("lahore"))
    }

    @Test fun truckProfitUsesAverageCost() {
        val w = lahore.copy(avgCostPerMunn = 400)
        val d = app.woodyard.data.TruckDraft(
            "lahore", "LES-1", "", "", 60.0 * 40, listOf(app.woodyard.data.model.TruckDrop("madina", 60.0 * 40, 600)),
            0, 0, app.woodyard.data.model.RentBy.Me, emptyList(), emptyList(), LocalDate.now(),
        )
        val t = Postings.newTruck("t1", d, w)
        assertEquals(24_000L, t.sawdustCost)
        assertEquals(12_000L, t.profit)
    }

    @Test fun moveBlendsSourceAverageAndCost() {
        val from = lahore.copy(avgCostPerMunn = 400)
        val to = Warehouse("fsd", "Faisalabad", "Faisalabad", 0.0)
        // 10 munn at 400 + Rs 1,000 transport = 500 per munn
        assertEquals(500L, Postings.move(from, to, 400.0, null, 1_000).average.getValue("fsd"))
        assertEquals(400L, blendAverage(4_000.0, 400, 400.0, 0.0))
    }

    @Test fun toGiveCountsLabourersWorkshopsAndBuyers() {
        assertEquals(1_500L, bashir.copy(balance = 1_500).owedByMe)
        assertEquals(3_000L, ali.copy(balance = -3_000).owedByMe)
        assertEquals(0L, ali.owedByMe)
    }
}
