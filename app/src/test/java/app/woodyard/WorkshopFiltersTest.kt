package app.woodyard

import app.woodyard.data.BalanceFilter
import app.woodyard.data.WorkshopSort
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.workshopView
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkshopFiltersTest {
    private val all = listOf(
        Person("a", "Ali", PersonType.Workshop, "Lahore", balance = 37_737),
        Person("b", "Bilal", PersonType.Workshop, "Faisalabad", balance = -4_500),
        Person("c", "Chand", PersonType.Workshop, " lahore ", balance = 0),
        Person("d", "Dawood", PersonType.Workshop, "Faisalabad", balance = 12_000),
        Person("e", "Ehsan", PersonType.Workshop, "Multan", balance = -9_000),
    )

    private fun ids(b: BalanceFilter = BalanceFilter.All, cities: List<String> = emptyList(), s: WorkshopSort = WorkshopSort.Name) =
        all.workshopView(b, cities, s).map { it.id }

    @Test fun balanceChipsSplitAdvanceOwedAndSettled() {
        assertEquals(listOf("a", "b", "c", "d", "e"), ids())
        assertEquals(listOf("a", "d"), ids(BalanceFilter.AdvanceLeft))
        assertEquals(listOf("b", "e"), ids(BalanceFilter.YouOwe))
        assertEquals(listOf("c"), ids(BalanceFilter.Settled))
    }

    @Test fun citiesCombineWithBalanceAndIgnoreCaseAndSpaces() {
        assertEquals(listOf("a", "c"), ids(cities = listOf("Lahore")))
        assertEquals(listOf("b", "d", "e"), ids(cities = listOf("faisalabad", "Multan")))
        assertEquals(listOf("d"), ids(BalanceFilter.AdvanceLeft, listOf("Faisalabad")))
        assertEquals(emptyList<String>(), ids(BalanceFilter.Settled, listOf("Multan")))
    }

    @Test fun sortPutsTheBiggestAdvanceOrDebtFirst() {
        assertEquals(listOf("a", "d", "c", "b", "e"), ids(s = WorkshopSort.MostAdvance))
        assertEquals(listOf("e", "b", "c", "d", "a"), ids(s = WorkshopSort.MostOwed))
    }
}
