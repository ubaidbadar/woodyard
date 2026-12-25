package app.woodyard

import app.woodyard.data.byDate
import app.woodyard.data.export.Exports
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** The page and the PDF say the same, also when entries were saved later for an earlier day. */
class LedgersTest {
    private val shop = Person("h", "Haji Nisar", PersonType.Workshop, "Tandlianwala", balance = 366_300, advanceGiven = 381_480, advanceUsed = 15_180)
    private fun line(id: String, title: String, change: Long, day: Int, cancelled: Boolean = false) =
        LedgerLine(id, title, "", change, 0, LocalDate.of(2026, 12, day), cancelled = cancelled, balanceLabel = "Advance left", entryId = id)

    /** As they were saved, newest first. */
    private val saved = listOf(line("4", "Advance given", 75_000, 23), line("3", "Stock in", -6_600, 24), line("2", "Stock in", -8_580, 20), line("1", "Advance given", 306_480, 25))

    @Test fun balancesFollowTheDates() {
        val lines = saved.byDate(shop)
        assertEquals(listOf("1", "3", "4", "2"), lines.map { it.id })
        assertEquals(listOf(366_300L, 59_820L, 66_420L, -8_580L), lines.map { it.balanceAfter })
    }

    @Test fun thePdfEndsWithWhatThePageShows() {
        val pdf = Exports.ledger("Biz", shop, saved.byDate(shop))
        assertEquals(listOf("Rs 381,480", "\u2212Rs 15,180", "Rs 366,300"), pdf.totals.map { it.second })
        assertEquals(listOf("\u2212Rs 8,580", "Rs 66,420", "Rs 59,820", "Rs 366,300"), pdf.rows.map { it.last() })
        assertEquals("Rs 366,300", pdf.totalsRow.last())
    }

    @Test fun aReceiptForAnEarlierDaySaysWhatIsLeftNow() {
        val receipt = Exports.receipt("Biz", shop, saved.filter { it.entryId == "4" })
        assertEquals(listOf("Advance given" to "Rs 75,000", "Advance left" to "Rs 366,300"), receipt.totals)
    }

    @Test fun eachKindOfPersonHasItsOwnWords() {
        fun words(type: PersonType, balance: Long) = Exports.ledger("Biz", shop.copy(type = type, balance = balance),
            listOf(LedgerLine("2", "b", "", -400, balance, LocalDate.of(2026, 12, 2)), LedgerLine("1", "a", "", 1_000, 1_000, LocalDate.of(2026, 12, 1)))).totals
        assertEquals(listOf("Sold" to "Rs 1,000", "Received" to "\u2212Rs 400", "Left to pay" to "Rs 600"), words(PersonType.Buyer, 600))
        assertEquals(listOf("Earned", "Paid", "Advance left"), words(PersonType.Labourer, -200).map { it.first })
        assertEquals("Left to pay" to "Rs 200", words(PersonType.Workshop, -200).last())
    }

    @Test fun theOpeningBalanceComesFirstAndCancelledLinesCountNothing() {
        val lines = listOf(line("3", "Stock in", -500, 22, cancelled = true), line("2", "Stock in", -1_000, 20), line("1", "Opening balance", 5_000, 25)).byDate(shop.copy(balance = 4_000, advanceGiven = 5_000, advanceUsed = 1_000))
        assertEquals(listOf("3" to 4_000L, "2" to 4_000L, "1" to 5_000L), lines.map { it.id to it.balanceAfter })
    }
}
