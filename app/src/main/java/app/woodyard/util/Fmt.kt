package app.woodyard.util

import app.woodyard.app.AppLanguage
import java.time.ZoneId
import java.time.LocalDateTime
import java.time.Instant
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** Number, money, weight and date formats used in the design ("Rs 184,500", "120.55 munn", "19 Dec"). */
object Fmt {
    /** Half goes up, as everyone counts and as the web portal does; Java by itself makes 0.125 into 0.12. */
    private fun shape(pattern: String) = DecimalFormat(pattern).apply { roundingMode = RoundingMode.HALF_UP }
    /** 103.2375 as it reads, not the 103.23749999 a computer keeps for it. */
    private fun asTyped(v: Double) = BigDecimal.valueOf(v).setScale(8, RoundingMode.HALF_UP)
    private val whole = shape("#,##0")
    private val dec = shape("#,##0.##")
    private val exact = shape("#,##0.###")
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val full = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    private val month = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
    private val monthShort = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
    private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    const val KG_PER_MUNN = 40.0

    fun num(v: Double): String = dec.format(asTyped(if (abs(v) < 0.005) 0.0 else v))
    fun int(v: Long): String = whole.format(v)
    /** "18000" → "18,000", for digits as they are typed. */
    fun grouped(digits: String): String = digits.reversed().chunked(3).joinToString(",").reversed()
    fun rs(v: Long): String = "Rs ${whole.format(abs(v))}"
    /** Rs with a minus sign when below zero (cash in hand can go negative). */
    fun rsMinus(v: Long): String = ltr((if (v < 0) "−" else "") + rs(v))

    /** "1 workshop", "3 workshops". */
    fun count(n: Int, word: String, plural: String = word + "s"): String = "$n " + if (n == 1) word else plural

    fun signedRs(v: Long): String = ltr(sign(v >= 0) + rs(v))

    /** Keeps "−Rs 500" in that order inside right-to-left (Urdu) text. */
    private fun ltr(s: String) = if (AppLanguage.urdu) "\u2066$s\u2069" else s

    /** Weight is kept in kg inside; shown in munn. */
    fun munn(kg: Double, unit: Boolean = true): String = num(kg / KG_PER_MUNN) + if (unit) " munn" else ""

    /** Full munns in a weight: 4,015 kg has 100. */
    fun wholeMunn(kg: Double): Double = floor(kg / KG_PER_MUNN + 1e-9)

    /** "100 munn 15 kg", the way a weight is said. Under one munn it is "0.75 munn". */
    fun munnAndKg(kg: Double): String {
        val whole = wholeMunn(kg)
        val rest = kg - whole * KG_PER_MUNN
        return if (whole < 1 || rest < 0.005) munn(kg) else "${num(whole)} munn ${num(rest)} kg"
    }

    fun kg(kg: Double): String = num(kg) + " kg"

    /** Munn for a printed record, to three places, so 35 kg reads 0.875 and agrees with its charge. */
    fun munnExact(kg: Double): String = exact.format(asTyped(if (abs(kg / KG_PER_MUNN) < 0.0005) 0.0 else kg / KG_PER_MUNN))

    fun dayMonth(d: LocalDate): String = dayMonth.format(d)
    fun date(d: LocalDate): String = full.format(d)
    /** "25 Dec", with the year only when it is another one: "5 Jan 2027". */
    fun shortDate(d: LocalDate): String = if (d.year == LocalDate.now().year) dayMonth(d) else date(d)
    fun monthYear(m: YearMonth): String = monthYear.format(m)
    /** "December" and "Dec". */
    fun month(m: YearMonth): String = month.format(m)
    fun monthShort(m: YearMonth): String = monthShort.format(m)
    fun weekday(d: LocalDate): String = weekday.format(d)
    /** "Tuesday, 22 Dec 2026". */
    fun dayTitle(d: LocalDate): String = weekday(d) + ", " + date(d)
    /** When something happened, for reading later: "today 4:05 PM", "yesterday 4:05 PM", else "20 Dec 2026, 4:05 PM". */
    fun stamp(at: LocalDateTime, today: LocalDate = LocalDate.now()): String {
        val day = when (at.toLocalDate()) {
            today -> "today"
            today.minusDays(1) -> "yesterday"
            else -> date(at.toLocalDate()) + ","
        }
        return day + " " + clock.format(at)
    }
    /** The same for a moment in milliseconds, in the phone's time zone. */
    fun stamp(millis: Long): String = stamp(LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()))
    /** The time now as entries record it, "4:05 PM". */
    fun timeNow(): String = clock.format(LocalTime.now())
    fun sign(positive: Boolean): String = if (positive) "+" else "\u2212"

    fun initials(name: String): String =
        name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
}
