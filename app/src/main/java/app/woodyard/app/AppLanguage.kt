package app.woodyard.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Language(val label: String) { English("English"), Urdu("اردو") }

/**
 * App language. Urdu flips the whole screen right to left and uses Noto Nastaliq Urdu.
 * People, workshops and cities show the name saved for the language (Names.kt); only labels are translated.
 */
object AppLanguage {
    var current by mutableStateOf(Language.English)
    val urdu get() = current == Language.Urdu

    fun tr(en: String): String = if (urdu) urduStrings[en] ?: urduLine(en) else en
}

/** Translate a label: `tr("Stock in")`. */
fun tr(en: String) = AppLanguage.tr(en)
