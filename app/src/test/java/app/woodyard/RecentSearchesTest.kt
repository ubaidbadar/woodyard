package app.woodyard

import app.woodyard.data.MemoryRecentSearches
import app.woodyard.data.withSearch
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentSearchesTest {
    @Test fun newestFirstWithoutRepeats() {
        val list = emptyList<String>().withSearch("Bashir").withSearch("LES-4521").withSearch(" bashir ")
        assertEquals(listOf("bashir", "LES-4521"), list)
    }

    @Test fun aHalfTypedWordMakesWayForTheWholeOne() {
        assertEquals(listOf("Bashir", "Ali"), listOf("Bas", "Ali").withSearch("Bashir"))
        // An older search that happens to start the same is a search of its own.
        assertEquals(listOf("Ali Workshop", "Bashir", "Ali"), listOf("Bashir", "Ali").withSearch("Ali Workshop"))
    }

    @Test fun oneLetterIsNotKeptAndTheListStaysShort() {
        assertEquals(listOf("Ali"), listOf("Ali").withSearch("B"))
        assertEquals(8, (1..20).fold(emptyList<String>()) { l, i -> l.withSearch("truck $i") }.size)
    }

    @Test fun everyLoginAndBusinessHasItsOwn() {
        val store = MemoryRecentSearches()
        store.write("a", "yard", listOf("Ali"))
        assertEquals(emptyList<String>(), store.read("b", "yard"))
        assertEquals(emptyList<String>(), store.read("a", "other"))
        store.forget("a")
        assertEquals(emptyList<String>(), store.read("a", "yard"))
    }
}
