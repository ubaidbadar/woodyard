package app.woodyard.data

import app.woodyard.data.model.City
import androidx.compose.runtime.Immutable
import app.woodyard.app.AppLanguage
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.Person
import app.woodyard.data.model.Warehouse
import app.woodyard.util.hasUrdu
import java.text.Normalizer

/** A city's or workshop's name as typed, in English, Urdu or both. Same rules as the web's data/names.ts. */
@Immutable
data class Names(val en: String = "", val ur: String = "") {
    val isBlank get() = en.isBlank() && ur.isBlank()

    /** The name to show: in the chosen language, or the other one when that is blank. */
    fun shown(urdu: Boolean = AppLanguage.urdu) = if (urdu) ur.ifBlank { en } else en.ifBlank { ur }

    /** The name in the other language, for places that show both; "" when there is only one. */
    fun alsoCalled(urdu: Boolean = AppLanguage.urdu) = if (en.isBlank() || ur.isBlank()) "" else if (urdu) en else ur

    fun tidy() = Names(en.trim(), ur.trim())

    /** The same in either language. */
    fun sameAs(other: Names) = same(en, other.en) || same(ur, other.ur)

    /** For search boxes: [words] in either name. */
    fun has(words: String) = fold(words).let { it in fold(en) || it in fold(ur) }

    private fun same(a: String, b: String) = fold(a).let { it.isNotEmpty() && it == fold(b) }

    companion object {
        /** One word typed in a search box, put in the right language. */
        fun of(typed: String) = if (hasUrdu(typed)) Names(ur = typed.trim()) else Names(en = typed.trim())

        /** For comparing: no capitals, extra spaces or Urdu marks, and one shape for letters that keyboards write in two ways. */
        fun fold(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFKC)
            .replace(marks, "")
            .replace(yeh, "\u06CC").replace('\u0643', '\u06A9').replace(alef, "\u0627").replace(heh, "\u06C1")
            .replace(spaces, " ").trim()

        private val marks = Regex("[\u064B-\u065F\u0670\u0640]")
        private val yeh = Regex("[\u064A\u0649]")
        private val alef = Regex("[\u0623\u0625\u0671]")
        private val heh = Regex("[\u0629\u06C3\u0647]")
        private val spaces = Regex("\\s+")
    }
}

/*
 * Records keep the id of a city and both names of a workshop. These put the names of the chosen language in `name` and
 * `city`, so every screen, search and message only ever reads those two.
 */

fun Person.inLanguage(urdu: Boolean) = copy(name = names.shown(urdu), city = cityNames.shown(urdu))
fun Warehouse.inLanguage(urdu: Boolean) = copy(city = cityNames.shown(urdu))
/** The names of each city by its id. */
fun List<City>.byId() = associate { it.id to it.names }
fun Person.placed(cities: Map<String, Names>, urdu: Boolean) = copy(cityNames = cities[cityId] ?: cityNames).inLanguage(urdu)
fun Warehouse.placed(cities: Map<String, Names>, urdu: Boolean) = copy(cityNames = cities[cityId] ?: cityNames).inLanguage(urdu)

/** Keeps a name in one piece inside a line of the other language, where it would trade places with the words and numbers beside it. */
private fun apart(name: String, line: String) = if (hasUrdu(name) || hasUrdu(line)) "\u2068$name\u2069" else name

/** " #4" out of "Alghani #4 +1": which of his trucks it was. */
private fun truckNumber(title: String) = Regex(" #\\d+").find(title)?.value.orEmpty()

/** An entry keeps the words of the day it was saved. The names in them follow the person, the warehouse and the language. */
fun Entry.inWords(people: Map<String, Person>, warehouses: Map<String, Warehouse>, urdu: Boolean): Entry {
    fun words(en: String, ur: String, name: String) = (if (urdu) ur else en).let { it.replace("{}", apart(name, it)) }
    val who = personIds.firstOrNull()?.let(people::get)?.names?.shown(urdu)
    fun cityOf(id: String?) = id?.let(warehouses::get)?.cityNames?.shown(urdu)?.ifBlank { null }
    val to = cityOf(toWarehouseId)
    val into = cityOf(warehouseId)
    return when {
        kind == EntryKind.MoneyIn && who != null -> copy(title = words("Payment from {}", "{} سے وصولی", who))
        kind == EntryKind.MoneyOut && who != null -> copy(title = words("Payment to {}", "{} کو ادائیگی", who))
        kind == EntryKind.Advance && who != null -> copy(title = words("Advance to {}", "{} کو پیشگی", who))
        kind == EntryKind.Truck && title.startsWith("Sold to ") && who != null -> copy(title = words("Sold to {}", "{} کو بیچا", who))
        // A truck is called by its buyers; one that was saved as "Truck LES-4521" keeps its number in the line under them.
        kind == EntryKind.Truck && !title.startsWith("Sold to ") -> personIds.mapNotNull(people::get).filter { it.type != PersonType.Partner }.let { buyers ->
            val number = if (title.startsWith("Truck")) title.removePrefix("Truck").trim() else ""
            if (buyers.isEmpty()) this
            else copy(title = buyers.first().names.shown(urdu) + truckNumber(title) + if (buyers.size > 1) " +${buyers.size - 1}" else "", detail = if (number.isEmpty()) detail else "$number · $detail")
        }
        returned && who != null -> copy(title = words("Returned from {}", "{} سے واپس", who + truckNumber(title)))
        kind == EntryKind.Move && to != null -> copy(title = words("Moved to {}", "{} منتقل کیا", to))
        // "Lahore · 2 workshops · Imran": the city comes first.
        kind == EntryKind.StockIn && into != null && " · " in detail -> copy(detail = apart(into, detail) + " · " + detail.substringAfter(" · "))
        else -> this
    }
}
