package app.woodyard

import app.woodyard.app.urduLine
import org.junit.Assert.assertEquals
import org.junit.Test

/** The same lines as urdu_line.test.ts of the portal. */
class UrduLineTest {
    @Test fun `lines that are put together are read part by part`() {
        mapOf(
            "Stock in · 150 munn" to "مال آمد · 150 من",
            "Payment taken · cash" to "رقم وصول · نقد",
            "Wages paid · Bashir" to "مزدوری دی · Bashir",
            "28 Dec · 3 labourers" to "28 دسمبر · 3 مزدور",
            "LES-4521 · 300 munn to 2 buyers · on road" to "\u200fLES-4521 · 2 خریداروں کو 300 من · راستے میں",
            "3:09 PM · Depot · 2 workshops" to "\u200f3:09 PM · Depot · 2 آرے",
            "\u2068Ali\u2069 کو ادائیگی" to "\u200f\u2068Ali\u2069 کو ادائیگی",
            "100 munn 15 kg" to "100 من 15 کلو",
            "Monday, 28 Dec 2026" to "پیر، 28 دسمبر 2026",
            "15 Dec to 20 Dec 2026" to "15 دسمبر تا 20 دسمبر 2026",
            "December 2026" to "دسمبر 2026",
            "Correction: sawdust dried" to "درستی: سوکھ گیا",
            "30% of Rs 5,000" to "\u200f\u2066Rs 5,000\u2069 کا 30%",
            "0300 1234567" to "\u20660300 1234567\u2069",
        ).forEach { (english, urdu) -> assertEquals(urdu, urduLine(english)) }
    }

    @Test fun `a name stays as it is`() {
        listOf("Ali Workshop", "5 Star Bricks", "12 Ravi Road, Lahore", "LES-4521", "Bashir, Bilal", "Mar 3 Traders", "").forEach { assertEquals(it, urduLine(it)) }
    }
}
