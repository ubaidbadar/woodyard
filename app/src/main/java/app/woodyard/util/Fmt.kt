package app.woodyard.util

import java.text.DecimalFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Number, money, weight and date formats used in the design ("Rs 184,500", "120.55 munn", "19 Dec"). */
object Fmt {
    private val whole = DecimalFormat("#,##0")
    private val dec = DecimalFormat("#,##0.##")
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val full = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    private val weekday = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

    const val KG_PER_MUNN = 40.0

    fun num(v: Double): String = dec.format(v)
    fun int(v: Long): String = whole.format(v)
    fun rs(v: Long): String = "Rs ${whole.format(abs(v))}"
    fun signedRs(v: Long): String = (if (v >= 0) "+" else "−") + rs(v)

    /** Weight is kept in kg inside; shown in munn. */
    fun munn(kg: Double, unit: Boolean = true): String = num(kg / KG_PER_MUNN) + if (unit) " munn" else ""

    fun dayMonth(d: LocalDate): String = dayMonth.format(d)
    fun date(d: LocalDate): String = full.format(d)
    fun monthYear(m: YearMonth): String = monthYear.format(m)
    fun weekday(d: LocalDate): String = weekday.format(d)

    fun initials(name: String): String =
        name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
}
