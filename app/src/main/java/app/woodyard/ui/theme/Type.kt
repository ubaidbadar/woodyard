package app.woodyard.ui.theme

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.woodyard.app.AppLanguage
import app.woodyard.platform.JakartaSans
import app.woodyard.platform.NastaliqUrdu

/**
 * Shorthand for a text style: `ts(14, 600)` reads like the CSS in the design.
 * In Urdu it switches to Noto Nastaliq with the extra line height the design asks for; [forText] then fits it to the words.
 */
fun ts(
    size: Int,
    weight: Int = 400,
    color: androidx.compose.ui.graphics.Color = Wy.Text,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
) = TextStyle(
    fontFamily = if (AppLanguage.urdu) NastaliqUrdu else JakartaSans,
    fontSize = size.sp,
    fontWeight = FontWeight(weight),
    color = color,
    letterSpacing = if (AppLanguage.urdu) TextUnit.Unspecified else letterSpacing,
    lineHeight = if (AppLanguage.urdu) URDU_LINE.em else lineHeight,
    lineHeightStyle = if (AppLanguage.urdu) urduLines(URDU_LINE) else CenteredLines,
)

/** English sits in the middle of its line height. */
val CenteredLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Urdu lines are twice as tall as the letter size, as on the web. */
private const val URDU_LINE = 2f

/**
 * Where Urdu sits in a line of [line] times the letter size. Nastaliq's own box is 2.5 times the letter size and most of
 * it is above the letters (1.904 over, 0.596 under), so sharing the room evenly leaves the words too low. A browser
 * measures the line with the Latin font instead, which puts the baseline 0.408 under the middle; this does the same.
 */
private fun urduLines(line: Float): LineHeightStyle {
    val above = (line / 2 - 0.408f - 0.596f) / (line - 2.5f)
    return LineHeightStyle(LineHeightStyle.Alignment(above.coerceIn(0f, 1f)), LineHeightStyle.Trim.None)
}

private fun Char.isUrdu() = this in '\u0600'..'\u06FF' || this in '\u0750'..'\u077F' || this in '\uFB50'..'\uFDFF' || this in '\uFE70'..'\uFEFF'

/** True when [text] has any Urdu letter in it. */
fun hasUrdu(text: String) = text.any { it.isUrdu() }

/**
 * The style that fits what is written, not the app's language: Urdu words always get Nastaliq and its tall line, also in
 * the English app, and plain numbers or English names keep the Latin font in the Urdu app.
 */
fun TextStyle.forText(text: String): TextStyle {
    val urdu = hasUrdu(text)
    return when {
        urdu && fontFamily != NastaliqUrdu ->
            copy(fontFamily = NastaliqUrdu, lineHeight = URDU_LINE.em, lineHeightStyle = urduLines(URDU_LINE), letterSpacing = TextUnit.Unspecified)
        !urdu && fontFamily == NastaliqUrdu -> copy(fontFamily = JakartaSans, lineHeightStyle = CenteredLines)
        else -> this
    }
}

/** Numbers and English words inside Urdu text, which keep the Latin font, as on the web. */
private val latinWords = Regex("[A-Za-z0-9]+(?:[.,:/-][A-Za-z0-9]+)*")

fun withLatinWords(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    latinWords.findAll(text).forEach { addStyle(SpanStyle(fontFamily = JakartaSans), it.range.first, it.range.last + 1) }
}

/** Type scale from the Design system board, section 03. */
object WyType {
    // These read the language each time, so they are getters.
    val Display get() = ts(36, 800, letterSpacing = (-0.02).em)
    val Amount get() = ts(40, 800, letterSpacing = (-0.02).em)
    val TabTitle get() = ts(22, 800)
    val TopBar get() = ts(20, 700)
    val Section get() = ts(15, 700)
    val BodyRegular get() = ts(14)
    val BodyStrong get() = ts(14, 700)
    val BodyLabel get() = ts(14, 400, Wy.Label)
    val BodyMuted get() = ts(14, 400, Wy.Muted)
    val BannerLabel get() = ts(13, 400, Wy.OnBanner)
    val BannerValue get() = ts(16, 700, androidx.compose.ui.graphics.Color.White)
    val Action get() = ts(13, 700, Wy.Primary700)
    val Body get() = ts(14, 600)
    val Label get() = ts(13, 600, Wy.Label)
    val Muted get() = ts(13, 400, Wy.Muted)
    val Caption get() = ts(12, 400, Wy.Muted)
    val Button get() = ts(16, 700)

    fun languageTab(urdu: Boolean) = TextStyle(
        fontFamily = if (urdu) NastaliqUrdu else JakartaSans,
        fontSize = if (urdu) 16.sp else 15.sp,
        lineHeight = 22.sp,
        lineHeightStyle = if (urdu) urduLines(22f / 16) else CenteredLines,
    )
}
