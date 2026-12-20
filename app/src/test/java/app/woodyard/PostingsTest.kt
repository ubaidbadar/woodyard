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
}
