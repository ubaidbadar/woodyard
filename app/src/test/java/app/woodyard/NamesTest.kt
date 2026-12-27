package app.woodyard

import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.data.Postings
import app.woodyard.data.UserError
import app.woodyard.data.completeCity
import app.woodyard.data.export.Exports
import app.woodyard.data.export.PdfLanguage
import app.woodyard.data.inCities
import app.woodyard.data.inLanguage
import app.woodyard.data.inWords
import app.woodyard.data.knownCities
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import app.woodyard.data.placed
import app.woodyard.data.sample.SampleRepository
import app.woodyard.feature.common.matchingPeople
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NamesTest {
    private val lahore = Names("Lahore", "لاہور")
    private val ali = Person("ali", "Ali Workshop", PersonType.Workshop, "Lahore", names = Names("Ali Workshop", "علی ورکشاپ"), cityNames = lahore)
    private val main = Warehouse("w", "Main", "Lahore", 0.0, cityNames = lahore)

    @Test fun showsTheChosenLanguageOrTheOnlyOne() {
        assertEquals("Lahore", lahore.shown(urdu = false))
        assertEquals("لاہور", lahore.shown(urdu = true))
        assertEquals("Lahore", Names("Lahore").shown(urdu = true))
        assertEquals("لاہور", Names(ur = "لاہور").shown(urdu = false))
        assertEquals("", Names("Lahore").alsoCalled(urdu = false))
        assertEquals("لاہور", lahore.alsoCalled(urdu = false))
    }

    @Test fun sameNameInEitherLanguage() {
        assertTrue(lahore.sameAs(Names(" LAHORE ")))
        assertTrue(lahore.sameAs(Names(ur = "لاهور"))) // the Arabic keyboard's h
        assertFalse(Names("Lahore").sameAs(Names(ur = "لاہور")))
        assertFalse(Names().sameAs(Names()))
        assertTrue(lahore.has("lah")); assertTrue(lahore.has("لا")); assertFalse(lahore.has("kasur"))
    }

    @Test fun wellKnownCitiesHaveBothNames() {
        assertTrue(knownCities.all { it.en.isNotBlank() && it.ur.isNotBlank() })
        assertEquals(lahore, completeCity(Names("lahore")).copy(en = "Lahore"))
        assertEquals("Lahore", completeCity(Names(ur = "لاہور")).en)
        assertEquals(Names("Chak 12"), completeCity(Names("Chak 12")))
        // What the owner typed is never replaced.
        assertEquals("لہور", completeCity(Names("Lahore", "لہور")).ur)
    }

    @Test fun entriesFollowTheLanguageAndTheNameOfToday() {
        val people = mapOf("ali" to ali)
        val warehouses = mapOf("w" to main)
        fun entry(kind: EntryKind, title: String, detail: String = "") =
            Entry("e", kind, title, detail, date = LocalDate.now(), warehouseId = "w", toWarehouseId = "w", personIds = listOf("ali"))
        assertEquals("Advance to Ali Workshop", entry(EntryKind.Advance, "Advance to Old name").inWords(people, warehouses, urdu = false).title)
        assertEquals("\u2068علی ورکشاپ\u2069 کو پیشگی", entry(EntryKind.Advance, "Advance to Ali Workshop").inWords(people, warehouses, urdu = true).title)
        assertEquals("\u2068لاہور\u2069 · 2 workshops", entry(EntryKind.StockIn, "Stock in", "Lahore · 2 workshops").inWords(people, warehouses, urdu = true).detail)
        // Someone who is not in the list any more keeps the saved words.
        // A truck is called by its buyers, also one that was saved with its number as the title. A partner in it is no buyer.
        val buyers = people + mapOf("b" to Person("b", "Alghani", PersonType.Buyer, ""), "c" to Person("c", "Madina", PersonType.Buyer, ""), "p" to Person("p", "Usman", PersonType.Partner, ""))
        val truck = Entry("t", EntryKind.Truck, "Truck LES-4521", "80 munn to 2 buyers · on road", date = LocalDate.now(), personIds = listOf("b", "c", "p"))
        assertEquals("Alghani +1" to "LES-4521 · 80 munn to 2 buyers · on road", truck.inWords(buyers, warehouses, urdu = false).let { it.title to it.detail })
        assertEquals("Truck LES-4521", truck.inWords(emptyMap(), warehouses, urdu = false).title)
        assertEquals("Payment to Gone", entry(EntryKind.MoneyOut, "Payment to Gone").inWords(emptyMap(), warehouses, urdu = true).title)
    }

    @Test fun oldRecordsKeepTheirCityUntilTheOwnerOpensTheApp() {
        val old = ali.copy(cityId = "Lahore", cityNames = Names("Lahore"))
        assertEquals("Lahore", old.placed(mapOf("x1" to Names("Kasur")), urdu = false).city)
        assertEquals(listOf(old), listOf(old).inCities(listOf("Lahore")))
    }

    @Test fun pdfUsesTheNameOfItsOwnLanguage() {
        assertEquals("علی ورکشاپ", Exports.ledger("Biz", ali, emptyList(), language = PdfLanguage.Urdu).title)
        assertEquals("Ali Workshop", Exports.ledger("Biz", ali.inLanguage(true), emptyList()).title)
    }

    @Test fun searchFindsBothNames() {
        assertEquals(listOf(ali), listOf(ali).matchingPeople("علی"))
        assertEquals(listOf(ali), listOf(ali).matchingPeople("لاہور"))
        assertEquals(emptyList<Person>(), listOf(ali).matchingPeople("Bilal"))
    }

    @Test(expected = UserError::class) fun sameWorkshopInUrduIsRefused() {
        Postings.checkDuplicate(Person("", "علی ورکشاپ", PersonType.Workshop, "Lahore", names = Names(ur = "علی ورکشاپ")), listOf(ali))
    }

    @Test fun renamedCityShowsEverywhere() = runBlocking {
        val repo = SampleRepository()
        repo.signInWithGoogle("new")
        repo.createBusiness(NewBusiness("Yard", Names("Kasur"), ""))
        val city = repo.cities().first().single()
        assertEquals(city.id, repo.business.value?.cityId)
        repo.savePerson(Person("", "Noor", PersonType.Workshop, "", cityId = city.id), setOf(PersonType.Workshop), 0)
        repo.renameCity(city, Names("Kasoor", "قصور"))
        assertEquals("Kasoor", repo.people().first().single().city)
        assertEquals("قصور", repo.people().first().single().cityNames.ur)
    }
}
