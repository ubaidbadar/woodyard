package app.woodyard

import app.woodyard.data.PaymentDraft
import app.woodyard.data.TruckDraft
import app.woodyard.data.UserError
import app.woodyard.data.missingNumbers
import app.woodyard.data.nextNumber
import app.woodyard.data.numbered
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
import app.woodyard.data.sample.SampleRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import app.woodyard.data.StockInDraft
import app.woodyard.data.DropWeight
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Your own stock and workshops on one truck, a truck that comes back, and which of a buyer's trucks it is. The portal has the same cases (truck_return.test.ts). */
class TruckReturnTest {
    private val repo = SampleRepository(latency = 0)
    private fun who(id: String) = runBlocking { repo.person(id).first() }!!
    private fun trucks() = runBlocking { repo.trucks().first() }
    private fun truck(id: String) = trucks().first { it.id == id }
    private fun yard() = runBlocking { repo.warehouses().first() }.first { it.id == "lahore" }
    private fun value() = yard().let { it.stockKg / 40 * it.avgCostPerMunn }
    private fun cash() = runBlocking { repo.home().first() }.cashInHand
    private fun live(truckId: String) = runBlocking { repo.entries().first() }.filter { it.refId == truckId && it.status != EntryStatus.Cancelled }
    private val all = 7_005.0

    /** 100 munn out of the warehouse, 50 munn 5 kg from Ali and 25 munn from Noor, all to Sharif for Rs 600. */
    private fun draft(paid: Long = 0, partner: String? = null) = TruckDraft(
        warehouseId = "lahore", number = "LES-4521", driver = "", ownerId = null, kg = all, drops = listOf(TruckDrop("sharif", all, 600, paid = paid)),
        loadingLabour = 0, rent = 5_000, rentBy = RentBy.Me, otherCosts = emptyList(), slipPhotos = emptyList(), date = LocalDate.now(),
        pickups = listOf(Pickup("1", "ali", 2_005.0, 550, partnerId = partner, partnerShare = 40), Pickup("2", "noor-ww", 1_000.0, 490)), collectCost = 1_500,
        insideRate = if (partner == null) 0 else 590,
    )
    private fun send(d: TruckDraft = draft()): Truck = runBlocking { repo.sendTruck(d) }
    private fun back(id: String, kg: Double, rent: Long = 3_000) = runBlocking { repo.returnTruck(id, listOf(kg), rent, "lahore") }

    @Test fun myStockAndWorkshopsGoOnOneTruck() {
        val stock = yard().stockKg
        val average = yard().avgCostPerMunn
        val ali = who("ali").advanceLeft
        val sent = send()
        assertEquals(4_000.0, sent.stockKg, 0.001)
        assertEquals(stock - 4_000, yard().stockKg, 0.001)
        assertEquals(ali - 27_569, who("ali").advanceLeft)
        assertEquals(105_075, sent.sale)
        assertEquals(Math.round(100 * average.toDouble()) + 27_569 + 12_250, sent.sawdustCost)
        assertEquals(sent.sale - sent.sawdustCost - 6_500, sent.profit)
        // The sale and the purchase; cancelled together everything is as before.
        assertEquals(setOf(EntryKind.Truck, EntryKind.StockIn), live(sent.id).map { it.kind }.toSet())
        assertEquals(-4_000.0, live(sent.id).first { it.kind == EntryKind.Truck }.movedKg, 0.001)
        runBlocking { repo.cancelEntry(live(sent.id).first().id, "Wrong") }
        assertEquals(stock, yard().stockKg, 0.001)
        assertEquals(ali, who("ali").advanceLeft)
        assertEquals(emptyList<Any>(), live(sent.id))
    }

    @Test fun moreThanThereIsCannotGo() {
        val tooMuch = yard().stockKg + 100
        assertThrows(UserError::class.java) { send(draft().copy(kg = tooMuch + 3_005, drops = listOf(TruckDrop("sharif", tooMuch + 3_005, 600)))) }
    }

    /** The whole load is my stock again at what it had cost; the workshops keep their bills, and what the buyer gave is his advance. */
    @Test fun allOfItCameBack() {
        val owed = who("sharif").balance
        val worth = value()
        val sent = send(draft(paid = 20_000))
        val ali = who("ali").advanceLeft
        val stock = yard().stockKg
        val had = cash()
        back(sent.id, all)
        val t = truck(sent.id)
        assertTrue(t.allBack)
        assertEquals(listOf(0L, 0L, -9_500L), listOf(t.bill, t.sawdustCost, t.profit))
        assertEquals(owed - 20_000, who("sharif").balance)
        assertEquals(ali, who("ali").advanceLeft)
        assertEquals(stock + all, yard().stockKg, 0.001)
        assertEquals(worth + 27_569 + 12_250, value(), 100.0)
        assertEquals(had - 3_000, cash())
        assertEquals("Returned from ${who("sharif").name} #${t.serial}", live(sent.id).first { it.returned }.title)
        // Nothing of it is changed any more.
        assertThrows(UserError::class.java) { send(draft().copy(id = sent.id)) }
        assertThrows(UserError::class.java) { back(sent.id, 10.0) }
        assertThrows(UserError::class.java) { runBlocking { repo.completeTruck(sent.id, listOf(0), PayMethod.Cash) } }
    }

    @Test fun someOfItCameBackAndTheRestIsCompleted() {
        val owed = who("sharif").balance
        val sent = send(draft(paid = 20_000))
        val cost = sent.sawdustCost
        val stock = yard().stockKg
        assertThrows(UserError::class.java) { back(sent.id, all + 1) }
        back(sent.id, 3_005.0)
        val t = truck(sent.id)
        assertEquals(60_000, t.bill)
        assertEquals(owed + 40_000, who("sharif").balance)
        near(cost - Math.round(cost * 3_005 / all), t.sawdustCost, 2)
        assertEquals(60_000 - t.sawdustCost - 9_500, t.profit)
        assertEquals(stock + 3_005, yard().stockKg, 0.001)
        runBlocking { repo.completeTruck(sent.id, listOf(59_000), PayMethod.Cash) }
        assertEquals(59_000, truck(sent.id).sale)
        // What came back stays there.
        assertEquals(stock + 3_005, yard().stockKg, 0.001)
        assertEquals(1, live(sent.id).count { it.returned })
    }

    private fun near(expected: Long, actual: Long, by: Long) = assertTrue("$actual is not near $expected", Math.abs(expected - actual) <= by)

    @Test fun cancellingTheReturnSendsItOutAgain() {
        val sent = send()
        val before = listOf(who("sharif").balance, cash())
        val stock = yard().stockKg
        back(sent.id, all)
        val entry = live(sent.id).first { it.returned }
        runBlocking { repo.cancelEntry(entry.id, "Wrong") }
        assertNull(truck(sent.id).returned)
        assertEquals(before, listOf(who("sharif").balance, cash()))
        assertEquals(stock, yard().stockKg, 0.001)
        assertEquals(sent.profit, truck(sent.id).profit)
        // Gone since: it cannot go out a second time.
        back(sent.id, all)
        val left = yard().stockKg
        send(draft().copy(kg = left, pickups = emptyList(), collectCost = 0, drops = listOf(TruckDrop("sharif", left, 600))))
        assertThrows(UserError::class.java) { runBlocking { repo.cancelEntry(live(sent.id).first { it.returned }.id, "Wrong") } }
    }

    /** Bought in partnership: what came back belongs to both, and he gets his share when it is sold. */
    @Test fun returnedSawdustStaysShared() = runBlocking {
        val usman = repo.savePerson(Person("", "Usman", PersonType.Partner, "Lahore", partnerRole = PartnerRole.Collect, sharePercent = 40), setOf(PersonType.Partner), 0).id
        val sent = send(draft(partner = usman))
        assertTrue(who(usman).balance > 0)
        back(sent.id, all)
        assertEquals(0, who(usman).balance)
        val lot = repo.lots().first().single { it.partnerId == usman }
        assertEquals(2_005.0, lot.kg, 0.001)
        assertEquals(listOf(27_569L, 40L), listOf(lot.cost, lot.percent))
        val left = yard().stockKg
        send(draft().copy(kg = left, pickups = emptyList(), collectCost = 0, rent = 0, drops = listOf(TruckDrop("sharif", left, 700))))
        near(Math.floorDiv((Math.round(2_005 / 40.0 * 700) - 27_569) * 40, 100L), who(usman).balance, 1)
    }

    @Test fun everyTruckToABuyerHasItsOwnNumber() {
        val start = trucks().filter { it.drops.firstOrNull()?.buyerId == "sharif" }.maxOfOrNull { it.serial } ?: 0
        val first = send()
        val second = send()
        assertEquals(listOf(start + 1, start + 2), listOf(first.serial, second.serial))
        assertEquals("${who("sharif").name} #${second.serial}", second.name(mapOf("sharif" to who("sharif"))))
        // Changed, it stays the same truck; cancelled, its number is not used again.
        assertEquals(first.serial, send(draft().copy(id = first.id)).serial)
        runBlocking { repo.cancelEntry(live(second.id).first().id, "Wrong") }
        assertEquals(start + 3, send().serial)
        assertEquals(start + 3, who("sharif").trucks)
    }

    @Test fun olderTrucksAndTwoPhones() {
        fun t(id: String, day: Long, serial: Int = 0, buyer: String = "a") = send().copy(id = id, date = LocalDate.of(2026, 1, 1).plusDays(day), serial = serial, drops = listOf(TruckDrop(buyer, 1.0, 1)))
        // Newest saved first.
        assertEquals(mapOf("x" to 1, "y" to 2, "z" to 3, "b" to 1), listOf(t("z", 5), t("b", 4, buyer = "b"), t("y", 3), t("x", 1)).missingNumbers())
        // Both phones gave 4: the later one is the next.
        val both = listOf(t("late", 9, 4), t("early", 9, 4), t("old", 1, 3))
        assertEquals(mapOf("late" to 5), both.missingNumbers())
        assertEquals(6, both.nextNumber("a", 4))
        assertEquals(emptyMap<String, Int>(), both.numbered().missingNumbers())
    }

    @Test fun moneyTakenLaterStaysWithTheBuyer() {
        val owed = who("sharif").balance
        val sent = send()
        runBlocking { repo.savePayment(PaymentDraft("sharif", true, 30_000, PayMethod.Cash, false, null, emptyList(), LocalDate.now())) }
        back(sent.id, all, rent = 0)
        assertEquals(owed - 30_000, who("sharif").balance)
    }

    /** 100 munn go out, then 100 munn come in dearer: what the truck cost stays with the truck, however often it is saved. */
    @Test fun savingATruckAgainLeavesTheCostOfWhatStayed() = runBlocking {
        val mine = draft().copy(kg = 4_000.0, pickups = emptyList(), collectCost = 0, drops = listOf(TruckDrop("sharif", 4_000.0, 700)))
        val sent = send(mine)
        repo.saveStockIn(StockInDraft("lahore", LocalDate.now(), emptyList(), listOf(Pickup("1", "ali", 4_000.0, 900)), emptyList(), emptyList(), ""))
        val before = value()
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(3_900.0)))
        assertEquals(before, value(), 1.0)
        repo.completeTruck(sent.id, listOf(68_000), PayMethod.Cash)
        repo.reopenTruck(sent.id)
        assertEquals(before, value(), 1.0)
        send(mine.copy(id = sent.id, rent = 6_000))
        assertEquals(before, value(), 1.0)
    }

    /** What it was filled from was cancelled since: its sawdust still left, so its weight can be typed. */
    @Test fun aTruckIsSavedAgainWithNothingInStock() = runBlocking {
        val left = yard().stockKg
        val came = repo.saveStockIn(StockInDraft("lahore", LocalDate.now(), emptyList(), listOf(Pickup("1", "ali", 4_000.0, 500)), emptyList(), emptyList(), ""))
        val sent = send(draft().copy(kg = left + 4_000, pickups = emptyList(), collectCost = 0, drops = listOf(TruckDrop("sharif", left + 4_000, 700))))
        repo.cancelEntry(came.id, "Wrong")
        assertEquals(-4_000.0, yard().stockKg, 0.001)
        repo.saveFactoryWeight(sent.id, listOf(DropWeight(left)))
        assertEquals(left, truck(sent.id).drops.single().receivedKg!!, 0.001)
        assertEquals(-4_000.0, yard().stockKg, 0.001)
    }
}
