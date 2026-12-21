package app.woodyard.ui.theme

import androidx.compose.ui.text.TextStyle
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
 * In Urdu it switches to Noto Nastaliq with the extra line height the design asks for.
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
    lineHeight = if (AppLanguage.urdu) (size * 2).sp else lineHeight,
    // Nastaliq's tall letters sit low in their line; this keeps text in the middle of tabs and buttons.
    lineHeightStyle = CenteredLines,
)

/** Text sits in the middle of its line height, in both languages. */
val CenteredLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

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
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    )
}
