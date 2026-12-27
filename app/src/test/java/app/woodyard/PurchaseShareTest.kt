package app.woodyard

import app.woodyard.data.lotsOf
import app.woodyard.data.model.ONLY_MINE
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.sharedBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Whose profit one purchase is: chosen on it, or else what its workshop says. */
class PurchaseShareTest {
    private val people = listOf(
        Person("usman", "Usman", PersonType.Partner, "Sargodha", partnerRole = PartnerRole.Collect, sharePercent = 40),
        Person("w", "Workshop", PersonType.Workshop, "Sargodha", partnerId = "usman"),
    ).associateBy { it.id }

    private val bought = Pickup("p", "w", 400.0, 500)
    private val cash = Pickup("c", "", 400.0, 500, seller = "", paidCash = true)

    private fun Pickup.whose() = sharedBy(people).let { it.partnerId to it.partnerShare }

    @Test fun aWorkshopFollowsItsSettingUntilSomethingElseIsChosen() {
        assertEquals("usman" to 40L, bought.whose())
        assertNull(bought.copy(chosen = ONLY_MINE).sharedBy(people).partnerId)
    }

    @Test fun aCashPurchaseIsSharedOnlyWhenChosen() {
        assertNull(cash.sharedBy(people).partnerId)
        assertEquals("usman" to 40L, cash.copy(chosen = "usman").whose())
    }

    @Test fun aChangedTruckKeepsWhatWasAgreed() {
        val agreed = listOf(cash.copy(partnerId = "usman", partnerShare = 30))
        // A new cash purchase does not take over the share of an old one.
        assertNull(cash.sharedBy(people, agreed).partnerId)
        assertEquals(30L, cash.copy(chosen = "usman").sharedBy(people, agreed).partnerShare)
    }

    @Test fun aSharedCashPurchaseHasItsOwnLot() {
        val lots = lotsOf(listOf(cash.copy(chosen = "usman"), cash).map { it.sharedBy(people) }, 1_000, "wh", LocalDate.now())
        assertEquals(listOf("usman" to 5_500L, null to 0L), lots.map { it.partnerId to it.cost })
    }
}
