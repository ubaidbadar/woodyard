package app.woodyard

import app.woodyard.app.screenDirection
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.ui.form.FormState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class StateAndMotionTest {
    @Test fun sheetsKeepTheirScreenAndBackReversesForwardMotion() {
        val router = Router(Route.Home)
        val home = router.screenVisit
        router.push(Route.NewEntry)
        assertSame(home, router.screenVisit)
        router.replace(Route.StockIn())
        val form = router.screenVisit
        assertEquals(1, screenDirection(home, form))
        router.replace(Route.Saved("Saved"))
        val saved = router.screenVisit
        assertEquals(0, screenDirection(form, saved))
        router.back()
        assertEquals(-1, screenDirection(saved, router.screenVisit))
        router.reset(Route.More)
        assertEquals(0, screenDirection(home, router.screenVisit))
    }

    @Test fun resetPreservesRegisteredFieldsAndRestoresExactDefaults() {
        val defaults = mapOf("amount" to "12", "note" to null)
        val form = FormState(defaults)
        val amount = form.register<String>("amount")
        assertSame(amount, form.register<String>("amount"))
        form.setError("amount", "Invalid")
        form.setError("note", "Required")
        amount.value = "54"
        assertNull(amount.error)
        assertEquals("Required", form.register<String?>("note").error)
        form.setValue("extra", null)
        assertEquals(defaults + ("amount" to "54") + ("extra" to null), form.snapshot().map)
        assertEquals(mapOf("amount" to "54"), form.read("amount").map)
        form.reset()
        assertEquals(defaults, form.snapshot().map)
        assertEquals("12", amount.value)
    }
}
