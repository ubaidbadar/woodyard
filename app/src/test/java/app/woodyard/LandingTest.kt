package app.woodyard

import app.woodyard.data.sample.SampleData
import app.woodyard.data.UserError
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
        assertEquals(Landing.SetUp, repo.createAccount("Rehan", LoginId.phone("03017654321")!!, LoginId.email("rehan@example.com")!!, "secret123"))
        repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
        repo.logout()
        assertNull(repo.business.value)
        assertEquals(Landing.Home, repo.login("03017654321", "secret123", true))
        assertEquals("Test Yard", repo.business.value?.name)
        // The email of the same account opens it too.
        repo.logout()
        assertEquals(Landing.Home, repo.login("Rehan@example.com", "secret123", true))
        assertEquals("0301 7654321", repo.session.value?.phone)
    }

    @Test fun aNewGoogleAccountAddsItsPhoneFirst(): Unit = runBlocking {
        val repo = SampleRepository()
        assertEquals(Landing.AddPhone, repo.signInWithGoogle("newer"))
        repo.addPhone(LoginId.phone("0301 7654321")!!)
        assertEquals(Landing.SetUp, Landing.of(emptyList(), repo.session.value))
        // So does an email login whose records are gone.
        assertEquals(Landing.AddPhone, Landing.of(emptyList(), repo.session.value?.copy(google = false, phone = "")))
        // One that already has a business is left alone.
        assertEquals(Landing.Home, Landing.of(SampleData.businesses.take(1), repo.session.value?.copy(phone = "")))
    }

    @Test fun aPhoneAndAnEmailBelongToOneAccount(): Unit = runBlocking {
        val repo = SampleRepository()
        repo.createAccount("A", LoginId.phone("03017654321")!!, LoginId.email("a@example.com")!!, "secret123")
        fun field(phone: String, email: String) = runCatching { runBlocking { repo.createAccount("B", LoginId.phone(phone)!!, LoginId.email(email)!!, "secret123") } }
            .exceptionOrNull().let { (it as UserError).field }
        assertEquals("phone", field("0301 7654321", "b@example.com"))
        assertEquals("email", field("0302 7654321", "a@example.com"))
    }
}
