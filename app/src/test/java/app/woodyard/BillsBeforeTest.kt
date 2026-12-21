package app.woodyard

import app.woodyard.data.model.Pickup
import app.woodyard.feature.stockin.billsBefore
import org.junit.Assert.assertEquals
import org.junit.Test

class BillsBeforeTest {
    @Test fun laterPickupsFromOneWorkshopSeeTheEarlierBills() {
        val before = billsBefore(
            listOf(
                Pickup("a", "l1", "w1", 400.0, 300),
                Pickup("b", "l1", "w2", 40.0, 500),
                Pickup("c", "l2", "w1", 40.0, 300),
            ),
        )
        assertEquals(mapOf("a" to 0L, "b" to 0L, "c" to 3_000L), before)
    }
}
