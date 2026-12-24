package app.woodyard

import app.woodyard.data.UserError
import app.woodyard.data.Names
import app.woodyard.data.checkCity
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
    private val saved = listOf(
        City("lahore", Names("Lahore", "لاہور")), City("faisalabad", Names("Faisalabad")), City("multan", Names("Multan"), hidden = true),
    )
    private val warehouses = listOf(Warehouse("l", "Lahore warehouse", "Lahore", 0.0))

    @Test fun listHasSavedAndUsedCitiesWithCounts() {
        val list = cityList(saved, people, warehouses)
        assertEquals(listOf("Faisalabad", "Lahore", "Multan"), list.map { it.name })
        val lahore = list.first { it.name == "Lahore" }
        assertEquals(Triple(1, 1, 1), Triple(lahore.workshops, lahore.people, lahore.warehouses))
        assertEquals(1, list.first { it.name == "Faisalabad" }.workshops)
        assertEquals(0, list.first { it.name == "Multan" }.run { workshops + people + warehouses })
    }

    @Test(expected = UserError::class) fun sameCityTwiceIsRefused() {
        checkCity(Names(" lahore"), saved)
    }

    @Test(expected = UserError::class) fun sameCityInUrduIsRefused() {
        // Typed with an Arabic keyboard's letters.
        checkCity(Names(ur = "لاهور"), saved)
    }

    @Test fun hiddenCityComesBack() {
        assertEquals("multan", checkCity(Names("Multan"), saved)?.id)
        assertNull(checkCity(Names("Kasur"), saved))
    }

    @Test fun staffSeeOnlyTheirCities() {
        assertEquals(listOf("w1", "b1"), people.inCities(listOf("lahore")).map { it.id })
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
