package app.woodyard

import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.data.ONE_BUSINESS
import app.woodyard.data.sample.SampleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneBusinessTest {
    @Test fun ownerCannotCreateASecondBusiness() = runBlocking {
        val repo = SampleRepository()
        repo.login("03001234567", "secret123", true)
        val before = repo.businesses().first()
        val error = runCatching { repo.createBusiness(NewBusiness("Second yard", Names("Lahore"), "Main road")) }.exceptionOrNull()
        assertEquals(ONE_BUSINESS, error?.message)
        assertEquals(before, repo.businesses().first())
    }

    @Test fun newBusinessStartsWithItsCityAndNoWarehouse() = runBlocking {
        val repo = SampleRepository()
        repo.signInWithGoogle("new")
        repo.createBusiness(NewBusiness(" Test Yard ", Names("Kasur"), "Main road"))
        assertEquals("Test Yard", repo.business.value?.name)
        assertTrue(repo.warehouses().first().isEmpty())
        assertEquals(listOf("Kasur"), repo.cities().first().map { it.name })
    }
}
