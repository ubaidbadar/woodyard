package app.woodyard

import app.woodyard.data.LoginId
import app.woodyard.data.Landing
import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.data.sample.SampleRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a login leads: no business = setup, one = Home with it open, several = the list. */
class LandingTest {
    @Test fun loginKnowsItsFirstScreen(): Unit = runBlocking {
        val repo = SampleRepository()
        assertEquals(Landing.ChooseBusiness, repo.login("03001234567", "secret123", true))
        assertNull(repo.business.value)
        repo.logout()
        assertEquals(Landing.SetUp, repo.createAccount("Rehan", LoginId.parse("03017654321")!!, "secret123"))
        repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
        repo.logout()
        assertNull(repo.business.value)
        assertEquals(Landing.Home, repo.login("03017654321", "secret123", true))
        assertEquals("Test Yard", repo.business.value?.name)
    }
}
