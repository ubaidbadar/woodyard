package app.woodyard

import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.data.othersOwned
import app.woodyard.data.sample.SampleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneBusinessTest {
    @Test fun anOwnerCanAddASecondBusiness() = runBlocking {
        val repo = SampleRepository(latency = 0)
        repo.login("03001234567", "secret123", true)
        val before = repo.businesses().first()
        repo.createBusiness(NewBusiness("Trading", Names("Lahore"), "Main road"))
        assertEquals("Trading", repo.business.value?.name)
        assertEquals(before.size + 1, repo.businesses().first().size)
        // The others of the same owner, which stock can be sold to.
        assertTrue(repo.businesses().first().othersOwned(repo.business.value).none { it.name == "Trading" })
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
