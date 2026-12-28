package app.woodyard

import app.woodyard.data.DropWeight
import app.woodyard.data.PaymentDraft
import app.woodyard.data.TruckDraft
import app.woodyard.data.UserError
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.TruckStep
import app.woodyard.data.paidDrops
import app.woodyard.data.sample.SampleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The factory weighs a truck, the owner completes the order for a round amount, and opens it again. The web portal has the same test (truck_order.test.ts). */
class TruckOrderTest {
    private val repo = SampleRepository(latency = 0)
    private fun who(id: String) = runBlocking { repo.person(id).first() }!!
    private fun truck(id: String) = runBlocking { repo.truck(id).first() }!!
    private fun paid(id: String) = runBlocking { repo.trucks().first().paidDrops(repo.people().first()).getValue(id) }
    private fun cash() = runBlocking { repo.cashDay(LocalDate.now()).first().closing }
    private fun stock() = runBlocking { repo.warehouses().first().map { it.stockKg } }
    private fun entries(kind: EntryKind) = runBlocking { repo.entries().first() }.filter { it.kind == kind && it.status != EntryStatus.Cancelled }
    private fun pay(amount: Long) = runBlocking { repo.savePayment(PaymentDraft("sharif", true, amount, PayMethod.Cash, false, null, emptyList(), LocalDate.now())) }
    private fun refused(what: suspend () -> Unit) = assertThrows(UserError::class.java) { runBlocking { what() } }.message

    private fun draft(kg: Double = 13_903.0, paid: Long = 0, straight: Boolean = true) = TruckDraft(
        warehouseId = if (straight) "" else "lahore", number = "", driver = "", ownerId = null, kg = kg, drops = listOf(TruckDrop("sharif", kg, 582, paid = paid)), loadingLabour = 0,
        rent = 0, rentBy = RentBy.Me, otherCosts = emptyList(), slipPhotos = emptyList(), date = LocalDate.now(),
        pickups = if (straight) listOf(Pickup("1", "ali", kg, 480)) else emptyList(), collectCost = 0, insideRate = 0, supplyPartnerId = null,
    )

    /** Sharif owes only for this truck. */
    private fun sent(paid: Long = 0, straight: Boolean = true, kg: Double = 13_903.0): Truck = runBlocking {
        who("sharif").balance.let { if (it > 0) pay(it) }
        repo.sendTruck(draft(kg, paid, straight))
    }

    @Test fun theBuyerPaysForWhatTheFactoryWeighed() = runBlocking {
        val sent = sent()
        val (stock, bought) = stock() to who("ali").balance
        assertEquals(202_289, sent.sale)
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(13_783.0)))
        val t = truck(sent.id)
        assertEquals(listOf(200_543L, 200_543L, 13_903.0, 13_783.0, TruckStep.Delivered), listOf(t.sale, who("sharif").balance, t.kg, t.factoryKg, t.step))
        // The profit goes with the bill. What was bought and what is in stock stay.
        assertEquals(sent.profit - 1_746, t.profit)
        assertEquals(stock to bought, stock() to who("ali").balance)
        // It can be more, and the buyer may still pay for what was sent.
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(14_000.0)))
        assertEquals(203_700, who("sharif").balance)
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(14_000.0, byFactory = false)))
        assertEquals(202_289L to 14_000.0, who("sharif").balance to truck(sent.id).factoryKg)
        assertEquals(1, entries(EntryKind.Truck).count { it.refId == sent.id })
    }

    @Test fun outOfAWarehouseTheStockStays() = runBlocking {
        val sent = sent(straight = false, kg = 400.0)
        val stock = stock()
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(380.0)))
        assertEquals(stock, stock())
        assertEquals(5_529, who("sharif").balance)
        repo.completeTruck(sent.id, listOf(5_500), PayMethod.Cash)
        assertEquals(stock, stock())
        assertEquals(0, who("sharif").balance)
    }

    @Test fun whatHePaidAboveTheNewBillIsHisAdvance() = runBlocking {
        val sent = sent(paid = 202_289)
        val cash = cash()
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(13_783.0)))
        assertEquals(listOf(-1_746L, cash), listOf(who("sharif").balance, cash()))
        assertEquals(listOf(200_543L), paid(sent.id))
    }

    @Test fun completedForARoundAmount() = runBlocking {
        val sent = sent()
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(13_783.0)))
        pay(150_000)
        val before = truck(sent.id)
        val cash = cash()
        assertEquals("Rs 150,000 is already received.", refused { repo.completeTruck(sent.id, listOf(140_000), PayMethod.Cash) })
        assertEquals("It cannot be more than the bill.", refused { repo.completeTruck(sent.id, listOf(200_600), PayMethod.Cash) })
        repo.completeTruck(sent.id, listOf(200_000), PayMethod.Cash)
        val t = truck(sent.id)
        assertEquals(listOf(200_543L, 200_000L, 543L, before.profit - 543), listOf(t.bill, t.sale, t.letGo, t.profit))
        // He owes nothing, and what he gave now is money of today.
        assertEquals(listOf(0L, cash + 50_000), listOf(who("sharif").balance, cash()))
        assertEquals(listOf(200_000L), paid(sent.id))
        assertEquals(50_000, entries(EntryKind.MoneyIn).first().amount)

        // Nothing of it can be changed.
        val closed = "This order is completed. Reopen it first."
        assertEquals(closed, refused { repo.sendTruck(draft().copy(id = sent.id)) })
        assertEquals(closed, refused { repo.saveFactoryWeight(sent.id, listOf(DropWeight(1.0))) })
        assertEquals(closed, refused { repo.completeTruck(sent.id, listOf(200_000), PayMethod.Cash) })
        for (kind in listOf(EntryKind.Truck, EntryKind.StockIn)) assertEquals(closed, refused { repo.cancelEntry(entries(kind).first { it.refId == sent.id }.id, "Wrong") })
        assertTrue(refused { repo.cancelEntry(entries(EntryKind.MoneyIn).first().id, "Wrong")}!!.startsWith("This money is in the completed order"))

        // Open again: the money stays, and what was let go is owed.
        repo.reopenTruck(sent.id)
        assertEquals(listOf(543L, cash + 50_000, before.sale), listOf(who("sharif").balance, cash(), truck(sent.id).sale))
        assertEquals(null, truck(sent.id).completed)
        repo.completeTruck(sent.id, listOf(200_543), PayMethod.Bank)
        assertEquals(listOf(0L, cash + 50_000), listOf(who("sharif").balance, cash()))
    }

    @Test fun aCompletedOrderLeavesWhatIsOwedOnTheOthers() = runBlocking {
        val old = sent()
        val new = repo.sendTruck(draft())
        // The newer one is settled first; the older one is still owed.
        repo.completeTruck(new.id, listOf(202_000), PayMethod.Cash)
        assertEquals(202_289, who("sharif").balance)
        assertEquals(listOf(listOf(0L), listOf(202_000L)), listOf(paid(old.id), paid(new.id)))
    }

    @Test fun aTruckIsCalledByItsBuyer() {
        val people = runBlocking { repo.people().first() }.associateBy { it.id }
        val t = sent()
        val name = "${who("sharif").name} #${t.serial}"
        assertEquals(name, t.name(people))
        assertEquals("$name +1", t.copy(drops = t.drops + TruckDrop("madina", 1.0, 1)).name(people))
        assertEquals(name, entries(EntryKind.Truck).first { it.refId == t.id }.title)
    }
}
