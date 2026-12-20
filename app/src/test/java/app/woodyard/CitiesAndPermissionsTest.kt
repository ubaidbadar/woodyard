package app.woodyard

import app.woodyard.data.UserError
import app.woodyard.data.checkNewCity
import app.woodyard.data.cityList
import app.woodyard.data.inCities
import app.woodyard.data.model.City
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Role
import app.woodyard.data.model.Warehouse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CitiesAndPermissionsTest {
    private val people = listOf(
        Person("w1", "Ali Workshop", PersonType.Workshop, "Lahore"),
        Person("w2", "Hamid Furniture", PersonType.Workshop, "faisalabad "),
        Person("b1", "Bashir", PersonType.Labourer, "Lahore"),
    )
    private val warehouses = listOf(Warehouse("l", "Lahore warehouse", "Lahore", 0.0))

    @Test fun listHasSavedAndUsedCitiesWithCounts() {
        val list = cityList(listOf(City("c1", "Faisalabad"), City("c2", "Multan", hidden = true)), people, warehouses)
        assertEquals(listOf("Faisalabad", "Lahore", "Multan"), list.map { it.name })
        val lahore = list.first { it.name == "Lahore" }
        assertEquals(Triple(1, 1, 1), Triple(lahore.workshops, lahore.people, lahore.warehouses))
        assertNull(lahore.id)
        assertEquals(1, list.first { it.name == "Faisalabad" }.workshops) // case and spaces ignored
    }

    @Test(expected = UserError::class) fun sameCityTwiceIsRefused() {
        checkNewCity(" lahore", cityList(emptyList(), people, warehouses))
    }

    @Test fun hiddenCityComesBack() {
        val same = checkNewCity("Multan", listOf(City("c2", "Multan", hidden = true)))
        assertEquals("c2", same?.id)
    }

    @Test fun staffSeeOnlyTheirCities() {
        assertEquals(listOf("w1", "b1"), people.inCities(listOf("Lahore")).map { it.id })
        assertEquals(3, people.inCities(emptyList()).size)
    }

    @Test fun presetsMatchTheWeb() {
        assertEquals(setOf(Permission.AddStockIn, Permission.SendTrucks, Permission.AddMoney, Permission.AddExpenses), Permission.defaultsFor(Role.Assistant))
        assertEquals(Permission.entries.toSet() - Permission.ManageStaff, Permission.defaultsFor(Role.Manager))
        assertEquals(Role.Manager, Permission.presetOf(Permission.defaultsFor(Role.Manager)))
        assertNull(Permission.presetOf(Permission.defaultsFor(Role.Assistant) + Permission.SeeRates))
        assertEquals(15, Permission.entries.size)
    }
}
