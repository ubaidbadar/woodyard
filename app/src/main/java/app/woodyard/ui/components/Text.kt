package app.woodyard.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import app.woodyard.app.tr
import app.woodyard.platform.NastaliqUrdu
import app.woodyard.ui.theme.forText
import app.woodyard.ui.theme.withLatinWords

/** Whether texts are crossed out here, see [CrossedOut]. */
private val LocalCrossedOut = staticCompositionLocalOf { false }

private val crossedOut: TextDecoration? @Composable get() = TextDecoration.LineThrough.takeIf { LocalCrossedOut.current }

/** Puts a line through every text of a cancelled entry: its name, its details and its amount. */
@Composable
internal fun CrossedOut(on: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalCrossedOut provides on, content = content)

/**
 * The app's Text: Material's Text, but every label is looked up in the Urdu list when Urdu is on.
 * Names, numbers and anything not in the list show as they are. Use it instead of material3.Text.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val shown = tr(text)
    val fitted = style.forText(shown)
    // One font and nothing to report: Android's lighter kind of text. Urdu needs the rich one, for its Latin words.
    if (fitted.fontFamily != NastaliqUrdu && onTextLayout == null) androidx.compose.material3.Text(
        text = shown, modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
        fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration ?: crossedOut,
        textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
        minLines = minLines, style = fitted,
    ) else Text(
        text = AnnotatedString(shown), modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
        fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration ?: crossedOut,
        textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
        minLines = minLines, onTextLayout = onTextLayout ?: {}, style = style,
    )
}

/**
 * One line of text in a colour that is moving (the name on a sliding tab): [color] is asked only while drawing.
 * [translate] is false for a label that is already in its own language and font.
 */
@Composable
internal fun MovingText(text: String, style: TextStyle, modifier: Modifier = Modifier, translate: Boolean = true, color: () -> Color) {
    val shown = if (translate) tr(text) else text
    val fitted = if (translate) style.forText(shown) else style
    val parts = remember(shown, fitted.fontFamily) {
        AnnotatedString(shown).let { if (translate && fitted.fontFamily == NastaliqUrdu) withLatinWords(it) else it }
    }
    BasicText(parts, modifier.urduLine(fitted), fitted, maxLines = 1, color = { color() })
}

/** Rich text (coloured parts) is shown as built; translate its parts with `tr` when building it. */
@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    inlineContent: Map<String, InlineTextContent> = mapOf(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    val fitted = style.forText(text.text)
    // Numbers and English words inside Urdu keep the Latin font.
    val parts = remember(text, fitted.fontFamily) { if (fitted.fontFamily == NastaliqUrdu) withLatinWords(text) else text }
    androidx.compose.material3.Text(
        text = parts, modifier = modifier.urduLine(fitted), color = color, fontSize = fontSize, fontStyle = fontStyle,
        fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration ?: crossedOut,
        textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
        minLines = minLines, inlineContent = inlineContent, onTextLayout = onTextLayout, style = fitted,
    )
}

/** How far the baseline is under the middle of a line, in letter sizes: the place a browser gives both fonts. */
private const val BASELINE = 0.408f

/**
 * Puts Urdu in the middle of its line. Nastaliq's own box is 2.5 times the letter size, nearly all of it above the letters,
 * and Android adds back whatever a shorter line height takes away, so in a button or a row the words end up too low.
 * This measures the text and keeps only the line height that was asked for, with the baseline where the Latin font has it.
 * The tall letters may stand out of the line; nothing is cut off.
 */
internal fun Modifier.urduLine(style: TextStyle): Modifier = if (style.fontFamily != NastaliqUrdu) this else layout { measurable, constraints ->
    val letter = style.fontSize.toPx()
    val line = if (style.lineHeight.isEm) style.lineHeight.value * letter else style.lineHeight.toPx()
    val tall = if (constraints.hasBoundedHeight) constraints.maxHeight + letter.roundToInt() else Constraints.Infinity
    val text = measurable.measure(constraints.copy(minHeight = 0, maxHeight = tall))
    val first = text[FirstBaseline]
    if (first == AlignmentLine.Unspecified) return@layout layout(text.width, text.height) { text.place(0, 0) }
    val above = (line / 2 + BASELINE * letter).roundToInt()
    val below = (line / 2 - BASELINE * letter).roundToInt()
    layout(text.width, constraints.constrainHeight(above + text[LastBaseline] - first + below)) { text.place(0, above - first) }
}
