package app.woodyard.data

import app.woodyard.data.model.Entry
import app.woodyard.data.model.Person
import kotlin.math.abs

private val notDigits = Regex("[,\\s]|rs", RegexOption.IGNORE_CASE)

/**
 * Entries with [text] in their words, of a person called that, or of that amount ("75,000", "75000" and "Rs 75000" are the same).
 * A stock in does not name its workshops, so people are found by who the entry is about.
 */
fun List<Entry>.matching(text: String, people: Collection<Person>): List<Entry> {
    val words = text.trim()
    if (words.isEmpty()) return emptyList()
    val amount = words.replace(notDigits, "").takeIf { it.length >= 2 && it.all(Char::isDigit) }
    // One or two letters are in nearly every name.
    val who = if (words.length < 3) emptySet() else people.filter { it.names.has(words) }.map { it.id }.toSet()
    return filter { e ->
        e.title.contains(words, true) || e.detail.contains(words, true) || (amount != null && amount in abs(e.amount).toString()) || e.personIds.any(who::contains)
    }
}
