package app.woodyard.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Language(val label: String) { English("English"), Urdu("اردو") }

/**
 * App language. Urdu flips the whole screen right to left and uses Noto Nastaliq Urdu.
 * Names people type stay as typed; only labels are translated.
 */
object AppLanguage {
    var current by mutableStateOf(Language.English)
    val urdu get() = current == Language.Urdu

    private val ur = mapOf(
        "WoodYard" to "ووڈ یارڈ",
        "All saved" to "سب محفوظ ہے",
        "Offline" to "آف لائن",
        "Total sawdust in stock" to "گودام میں کل بُرا",
        "munn" to "من",
        "Cash in hand" to "ہاتھ میں نقد",
        "Advance given" to "آرے والوں کے پاس پیشگی",
        "To take (buyers)" to "لینے ہیں",
        "To give (wages, rent)" to "دینے ہیں",
        "Stock in" to "مال آمد",
        "Send truck" to "ٹرک بھیجیں",
        "Payment" to "ادائیگی",
        "Expense" to "خرچہ",
        "Today" to "آج",
        "Day book" to "روزنامچہ",
        "Home" to "ہوم",
        "Warehouses" to "گودام",
        "People" to "لوگ",
        "Reports" to "رپورٹس",
        "Lahore" to "لاہور",
        "Faisalabad" to "فیصل آباد",
        "Gujranwala" to "گوجرانوالہ",
    )

    fun tr(en: String): String = if (urdu) ur[en] ?: urduStrings[en] ?: en else en
}

/** Translate a label: `tr("Stock in")`. */
fun tr(en: String) = AppLanguage.tr(en)
