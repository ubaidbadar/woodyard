package app.woodyard.data.export

import java.time.YearMonth
import app.woodyard.app.urduStrings
import app.woodyard.util.Fmt
import java.time.LocalDate

/** The two looks of a PDF: a formal A5 statement, or one long phone-width page. */
enum class PdfLook(val label: String) { Statement("Statement"), Phone("Phone page") }

/** The language a PDF is made in, chosen when sharing. It does not depend on the app's own language. */
enum class PdfLanguage(val label: String) { English("English"), Urdu("اردو") }

/** Words and formats of one PDF in its language. Names people typed are never translated. */
class PdfWords(val language: PdfLanguage) {
    val urdu get() = language == PdfLanguage.Urdu

    /** Translate a label; anything without a translation stays as it is. */
    fun t(en: String): String = if (!urdu) en else OWN[en] ?: urduStrings[en] ?: en

    /** Keeps "−Rs 500" and numbers in that order inside right-to-left text. */
    fun isolate(s: String): String = if (urdu && s.isNotEmpty()) "\u2066$s\u2069" else s

    fun rs(v: Long): String = isolate(Fmt.rs(v))
    fun plusRs(v: Long): String = isolate("+" + Fmt.rs(v))
    fun minusRs(v: Long): String = isolate("\u2212" + Fmt.rs(v))
    /** Money with a minus only when below zero. */
    fun rsSigned(v: Long): String = isolate((if (v < 0) "\u2212" else "") + Fmt.rs(v))
    /** Money with + or − by sign, and nothing for zero. */
    fun rsFlow(v: Long): String = if (v >= 0) plusRs(v) else minusRs(-v)

    fun munn(kg: Double, unit: Boolean = true): String = Fmt.munnExact(kg) + if (unit) " " + t("munn") else ""

    fun count(n: Int, one: String, many: String): String = "$n " + t(if (n == 1) one else many)

    fun dayMonth(d: LocalDate): String = if (!urdu) Fmt.dayMonth(d) else "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"
    fun date(d: LocalDate): String = if (!urdu) Fmt.date(d) else "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]} ${d.year}"
    fun weekdayDate(d: LocalDate): String =
        if (!urdu) Fmt.dayTitle(d) else WEEKDAYS[d.dayOfWeek.value - 1] + "، " + date(d)

    /** "1 Dec – 22 Dec 2026", or one day with its weekday. */
    fun period(from: LocalDate, to: LocalDate): String =
        if (from == to) weekdayDate(from) else "${dayMonthYearless(from, to)} \u2013 ${date(to)}"

    private fun dayMonthYearless(from: LocalDate, to: LocalDate) = if (from.year == to.year) dayMonth(from) else date(from)

    companion object {
        private val MONTHS = (1..12).map { urduStrings.getValue(Fmt.month(YearMonth.of(2000, it))) }
        private val WEEKDAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").map(urduStrings::getValue)

        /** Words only the PDFs use, or word differently; they win over the app's own labels so the wording matches the design. */
        private val OWN = mapOf(
            "STATEMENT OF ACCOUNT" to "کھاتے کا گوشوارہ",
            "RECEIPT" to "رسید",
            "BUSINESS REPORT" to "کاروبار کی رپورٹ",
            "STOCK REPORT" to "مال کی رپورٹ",
            "Printed on" to "پرنٹ کی تاریخ",
            "This statement is made by the WoodYard app and needs no signature." to "یہ گوشوارہ ووڈ یارڈ ایپ نے بنایا ہے، دستخط کی ضرورت نہیں۔",
            "Made with WoodYard" to "ووڈ یارڈ سے بنایا گیا",
            "Page" to "صفحہ",
            "of" to "از",
            "Continued on the next page" to "اگلے صفحے پر جاری",
            "continued" to "جاری",
            "Totals" to "میزان",
            "STOCK IN" to "مال آمد",
            "Sawdust" to "برادہ",
            "Collected from" to "کہاں سے اٹھایا",
            "Labourers and expenses" to "مزدور اور خرچے",
            "No wage" to "مزدوری نہیں",
            "Opening balance" to "ابتدائی بیلنس",
            "Advance given" to "پیشگی دی",
            "Used in bills" to "بلوں میں لگی",
            "Left to pay" to "ادائیگی باقی",
            "Sold" to "بیچا",
            "Sale, less truck costs" to "فروخت، ٹرک کے خرچ کے بعد",
            "Came back" to "واپس آیا",
            "Received" to "وصول",
            "Earned" to "کمائی",
            "Paid" to "ادا کیا",
            "Total bill" to "کل بل",
            "Bill" to "بل",
            "Given" to "دیا",
            "Used" to "استعمال",
            "Left" to "باقی",
            "Balance" to "بیلنس",
            "Description" to "تفصیل",
            "Money in" to "آنے والی رقم",
            "Money out" to "جانے والی رقم",
            "Net money" to "باقی رقم",
            "In stock now" to "اب گودام میں",
            "Munn collected" to "جمع کیا ہوا مال",
            "Charged" to "ورکشاپ کا بل",
            "Workshops" to "ورکشاپس",
            "Workshop" to "ورکشاپ",
            "Advance left" to "پیشگی باقی",
            "Collected by labourer" to "مزدور کے حساب سے",
            "entry" to "اندراج",
            "entries" to "اندراج",
            "line" to "اندراج",
            "lines" to "اندراج",
            "workshop" to "ورکشاپ",
            "workshops" to "ورکشاپس",
            "labourer" to "مزدور",
            "labourers" to "مزدور",
            "Not recorded" to "درج نہیں",
            "Labourer not recorded" to "مزدور درج نہیں",
        )
    }
}
