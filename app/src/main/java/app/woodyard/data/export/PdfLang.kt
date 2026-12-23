package app.woodyard.data.export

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
        val MONTHS = listOf("جنوری", "فروری", "مارچ", "اپریل", "مئی", "جون", "جولائی", "اگست", "ستمبر", "اکتوبر", "نومبر", "دسمبر")
        val WEEKDAYS = listOf("پیر", "منگل", "بدھ", "جمعرات", "جمعہ", "ہفتہ", "اتوار")

        /** Words the PDFs need; they win over the app's own labels so the wording matches the design. */
        private val OWN = mapOf(
            "munn" to "من",
            "STATEMENT OF ACCOUNT" to "کھاتے کا گوشوارہ",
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
            "Opening balance" to "ابتدائی بیلنس",
            "Closing balance" to "آخری بیلنس",
            "Added" to "اضافہ",
            "Reduced" to "کمی",
            "Balance" to "بیلنس",
            "Description" to "تفصیل",
            "Date" to "تاریخ",
            "Money in" to "آنے والی رقم",
            "Money out" to "جانے والی رقم",
            "Net cash" to "کل نقد",
            "Bought" to "خریدا",
            "Sold" to "بیچا",
            "In stock now" to "اب گودام میں",
            "Business report" to "کاروبار کی رپورٹ",
            "Stock report" to "مال کی رپورٹ",
            "Munn collected" to "جمع کیا ہوا مال",
            "Charged" to "ورکشاپ کا بل",
            "Workshops" to "ورکشاپس",
            "Workshop" to "ورکشاپ",
            "Labourers" to "مزدور",
            "Labourer" to "مزدور",
            "Munn" to "من",
            "Rate per munn" to "ریٹ فی من",
            "Advance left" to "پیشگی باقی",
            "Collected by labourer" to "مزدور کے حساب سے",
            "By workshop" to "ورکشاپ کے حساب سے",
            "By labourer" to "مزدور کے حساب سے",
            "All warehouses" to "تمام گودام",
            "entry" to "اندراج",
            "entries" to "اندراج",
            "line" to "اندراج",
            "lines" to "اندراج",
            "workshop" to "ورکشاپ",
            "workshops" to "ورکشاپس",
            "labourer" to "مزدور",
            "labourers" to "مزدور",
            "(cancelled)" to "(منسوخ)",
            "Not recorded" to "درج نہیں",
            "Labourer not recorded" to "مزدور درج نہیں",
            "Weight" to "وزن",
            "Truck owner" to "ٹرک مالک",
            "Driver" to "ڈرائیور",
            "Staff" to "عملہ",
            "Other" to "دیگر",
            "Buyer" to "خریدار",
        )
    }
}
