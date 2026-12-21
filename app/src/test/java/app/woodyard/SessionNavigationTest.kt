package app.woodyard

import app.woodyard.app.sessionRedirect
import app.woodyard.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionNavigationTest {
    @Test fun revokedSessionReturnsToLoginEvenWithWorkspaceSelected() {
        assertEquals(Route.Login, sessionRedirect(Route.Home, false, true))
        assertEquals(Route.Login, sessionRedirect(Route.SetUpBusiness, false, false))
    }

    @Test fun removedWorkspaceReturnsToBusinessPicker() {
        assertEquals(Route.ChooseBusiness, sessionRedirect(Route.Home, true, false))
        assertNull(sessionRedirect(Route.SetUpBusiness, true, false))
    }

    @Test fun publicAndValidRoutesRemainAccessible() {
        assertNull(sessionRedirect(Route.CreateAccount, false, false))
        assertNull(sessionRedirect(Route.ResetPassword("code"), false, false))
        assertNull(sessionRedirect(Route.Home, true, true))
    }
}
