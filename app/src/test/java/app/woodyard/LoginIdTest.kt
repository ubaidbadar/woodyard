package app.woodyard

import app.woodyard.data.whatsappNumber
import app.woodyard.data.LoginId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoginIdTest {
    @Test fun phoneInAnyShapeBecomesTheSameLogin() {
        val expected = LoginId.Phone("923001234567")
        listOf("0300 1234567", "0300-1234567", "+92 300 1234567", "923001234567", "3001234567", "00923001234567")
            .forEach { assertEquals(it, expected, LoginId.parse(it)) }
    }

    @Test fun phoneBecomesPrivateEmailAndBack() {
        val id = LoginId.parse("0300 1234567")!!
        assertEquals("923001234567@phone.woodyard.app", id.authEmail)
        assertEquals("0300 1234567", id.display)
        assertEquals(id, LoginId.fromAuthEmail(id.authEmail))
    }

    @Test fun emailIsKeptLowerCase() {
        assertEquals(LoginId.Email("rehan@gmail.com"), LoginId.parse(" Rehan@Gmail.com "))
    }

    @Test fun nonsenseIsRejected() {
        listOf("", "rehan786", "12345", "a@b", "0300 12345").forEach { assertNull(it, LoginId.parse(it)) }
    }

    @Test fun whatsappNumberOfAPerson() {
        fun person(phone: String, whatsapp: Boolean = true) =
            app.woodyard.data.model.Person("a", "Ali", app.woodyard.data.model.PersonType.Workshop, "Lahore", phone = phone, whatsapp = whatsapp)
        assertEquals("923001112233", person("0300 1112233").whatsappNumber)
        assertEquals("923001112233", person("+92 300 1112233").whatsappNumber)
        assertNull(person("").whatsappNumber)
        assertNull(person("12345").whatsappNumber)
        // "Same number on WhatsApp" is off.
        assertNull(person("0300 1112233", whatsapp = false).whatsappNumber)
    }
}
