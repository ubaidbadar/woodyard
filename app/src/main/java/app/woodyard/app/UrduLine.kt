package app.woodyard.app

/** Words that only stand in a line that is put together, or mean something else there. */
private val own = mapOf(
    "Mon" to "پیر", "Tue" to "منگل", "Wed" to "بدھ", "Thu" to "جمعرات", "Fri" to "جمعہ", "Sat" to "ہفتہ", "Sun" to "اتوار",
    "Payment taken" to "رقم وصول", "Payment given" to "رقم دی", "Advance given" to "پیشگی دی", "stock in" to "مال آمد", "bank" to "بینک", "Correction" to "درستی",
    "on road" to "راستے میں", "delivered" to "پہنچ گیا", "pay later" to "بعد میں ادا", "paid in cash" to "نقد ادا", "part paid in cash" to "کچھ نقد ادا", "to be paid" to "ادا ہونا باقی",
    "cut from advance" to "پیشگی سے کاٹا", "after weighing" to "تولنے کے بعد", "before the app" to "ایپ سے پہلے",
    "labourer" to "مزدور", "labourers" to "مزدور", "buyer" to "خریدار", "buyers" to "خریدار", "cash purchase" to "نقد خریداری", "cash purchases" to "نقد خریداری",
)
private val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private fun word(one: String) = own[one] ?: urduStrings[one] ?: one

/** One kind of line: how it looks, and how it is said. An empty answer leaves the line as it is. */
private class Shape(look: String, val say: (List<String>) -> String) { val look = Regex(look) }

private val shapes: List<Shape> = listOf(
    // "28 Dec", "28 Dec 2026", "Monday, 28 Dec"
    Shape("(?:([A-Z][a-z]{2})[a-z]*,? )?(\\d{1,2}) ([A-Z][a-z]{2})(?: (\\d{4}))?") { (_, day, date, month, year) ->
        val name = months.firstOrNull { it.startsWith(month) }
        if (name == null) "" else (if (day.isEmpty()) "" else "${own[day] ?: day}، ") + "$date ${word(name)}" + if (year.isEmpty()) "" else " $year"
    },
    Shape("(\\d{1,2} [A-Z][a-z]{2}) to (\\d{1,2} [A-Z][a-z]{2}(?: \\d{4})?)") { (_, from, to) -> "${partByPart(from)} ${word("to")} ${partByPart(to)}" },
    Shape("([A-Z][a-z]+) (\\d{4})") { (_, month, year) -> if (month in months) "${word(month)} $year" else "" },
    Shape("([\\d,.]+) munn ([\\d,.]+) kg") { (_, munn, kg) -> "$munn ${word("munn")} $kg ${word("kg")}" },
    Shape("([\\d,.]+) munn to (\\d+) buyers?") { (_, munn, count) -> "$count خریداروں کو $munn ${word("munn")}" },
    Shape("([\\d,.]+) munn came back") { (_, munn) -> "$munn ${word("munn")} واپس آیا" },
    // "150 munn", "2 workshops": only words that are known, so "5 Star" stays a name.
    Shape("([+\u2212]?[\\d,.]+) ([a-z][a-z -]*)") { (_, count, what) -> if (word(what) == what) "" else "$count ${word(what)}" },
    Shape("([\\d.]+)% of (Rs [\\d,]+)") { (_, part, of) -> "\u2066$of\u2069 کا $part%" },
    Shape("truck (.+)") { (_, number) -> "${word("truck")} $number" },
    Shape("Correction: sawdust ([a-z]+)") { (_, why) -> "${word("Correction")}: ${word(why.replaceFirstChar(Char::uppercase))}" },
    // A phone number keeps its order: "0300 1234567".
    Shape("(\\+?\\d[\\d -]{6,})") { (_, number) -> "\u2066$number\u2069" },
)

/**
 * Lines that are put together, such as "Stock in · 150 munn", "28 Dec · 3 labourers" or "Monday, 28 Dec 2026", are in no
 * list of words. This reads them part by part; a part it does not know, such as a name, stays as it is.
 * The portal has the same rules (urdu_line.ts).
 */
internal fun urduLine(text: String): String = partByPart(text).let {
    // A line with both languages is read from the right, also when it begins with "3:09 PM" or an English name.
    val first = it.indexOfFirst(Char::isLetter)
    if (first >= 0 && it[first] in 'A'..'z' && !it.startsWith('\u200f') && it.any { letter -> letter in '\u0600'..'\u06ff' }) "\u200f$it" else it
}

private fun partByPart(text: String): String {
    if (" · " in text) return text.split(" · ").joinToString(" · ") { own[it] ?: urduStrings[it] ?: partByPart(it) }
    own[text]?.let { return it }
    // Every line below has a number in it or begins with one of these two, so a name is not tried against them all.
    if (text.none(Char::isDigit) && !text.startsWith("truck ") && !text.startsWith("Correction: ")) return text
    shapes.forEach { shape -> shape.look.matchEntire(text)?.let { return shape.say(it.groupValues).ifEmpty { text } } }
    return text
}
