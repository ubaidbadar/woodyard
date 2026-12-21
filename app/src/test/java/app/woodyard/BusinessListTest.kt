package app.woodyard

import app.woodyard.data.UserError
import app.woodyard.data.businessSnapshot
import app.woodyard.data.readyBusinesses
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessListTest {
    @Test fun onlyMatchingResolvedProfilesCanFinishLoading() {
        val rows = listOf("A")
        assertNull(businessSnapshot("u", null, false, rows))
        assertNull(businessSnapshot("u", "other", false, rows))
        assertNull(businessSnapshot("u", "u", true, emptyList<String>()))
        assertEquals(rows, businessSnapshot("u", "u", true, rows))
        assertEquals(emptyList<String>(), businessSnapshot("u", "u", false, emptyList<String>()))
    }

    @Test fun stalledProfileCanRetryAndLoad() = runBlocking {
        val profile = MutableStateFlow<List<String>?>(null)
        val source = profile.readyBusinesses(100)
        assertTrue(runCatching { source.first() }.exceptionOrNull() is UserError)
        profile.value = listOf("A")
        assertEquals(listOf("A"), source.first())
    }
}
