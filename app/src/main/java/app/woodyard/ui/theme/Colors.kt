package app.woodyard.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** System | Light | Dark. System follows the phone setting. */
enum class ThemeMode { System, Light, Dark }

/** The chosen theme mode. Saved on the phone by the platform layer. */
object AppTheme {
    var mode by mutableStateOf(ThemeMode.System)

    /** How many screens with a green top are drawn (two while one slides over the other). */
    var greenTops by mutableIntStateOf(0)
}

/** Picks the light or dark value. */
private fun c(light: Long, dark: Long) = if (Wy.dark) Color(dark) else Color(light)

/** The light-mode colours that the screens and the PDFs (always light) both use, written once. */
object Brand {
    const val Green = 0xFF689F38
    const val GreenDark = 0xFF3E6E22
    const val GreenSoft = 0xFFF3F9EC
    const val GreenBand = 0xFFE3F0D6
    const val Red = 0xFFB42318
    const val RedSoft = 0xFFFEE4E2
    const val Ink = 0xFF101828
    const val Muted = 0xFF5B6270
    const val Rule = 0xFFE4E7EC
}

/**
 * Design system colours (Design system board, section 02). One green for fills, dark green only for text.
 * Every colour is a getter so the whole app switches when [dark] changes.
 */
object Wy {
    /** Set by [WoodYardTheme]. */
    var dark by mutableStateOf(false)

    val Primary get() = Color(Brand.Green)
    val Primary700 get() = c(Brand.GreenDark, 0xFF9CCC65)
    val Primary900 get() = c(0xFF1F4A12, 0xFFCFE5B8)
    val Primary300 get() = c(0xFFA5CC7E, 0xFF4E7A2A)
    val Primary200 get() = c(0xFFCFE5B8, 0xFF3A5A22)
    val Primary100 get() = c(Brand.GreenBand, 0xFF2A4020)
    val Primary50 get() = c(Brand.GreenSoft, 0xFF1F2A1B)

    val Page get() = c(0xFFF3F4F6, 0xFF0D110E)
    val Card get() = c(0xFFFFFFFF, 0xFF1A211B)
    /** What lies over cards or the page: the bottom bars. See `Modifier.raised`. */
    val Raised get() = c(0xFFFFFFFF, 0xFF2A332B)
    val Line get() = c(0xFFEAECF0, 0xFF353F36)
    val LineSoft get() = c(0xFFF2F4F7, 0xFF303A31)
    val Border get() = c(0xFFD0D5DD, 0xFF5A6859)
    val BarBorder get() = c(Brand.Rule, 0xFF353F36)
    /** The thin edge of every card on a dark page, where a shadow does not show. */
    val Edge = Color(0xFF2C352D)

    val Text get() = c(Brand.Ink, 0xFFEFF3ED)
    val Label get() = c(0xFF344054, 0xFFCED6CD)
    val Muted get() = c(Brand.Muted, 0xFF9DA89C)
    val Nav get() = c(0xFF475467, 0xFFB3BDB2)
    /** Grey icons. */
    val Icon get() = c(0xFF667085, 0xFF96A195)
    /** Placeholder / very soft text. */
    val Faint get() = c(0xFF98A2B3, 0xFF8B968A)

    val MoneyIn get() = c(0xFF15803D, 0xFF4ADE80)
    val MoneyOut get() = c(Brand.Red, 0xFFF97066)
    val OnDanger get() = c(0xFFFFFFFF, 0xFF0D110E)
    val Warning get() = c(0xFF92400E, 0xFFFBBF24)
    /** What is shared with a partner, beside the green of what is yours. For fills, never for words. */
    val Shared get() = c(0xFFF5B73D, 0xFFFBBF24)
    val Online get() = c(0xFF1E6B45, 0xFF4ADE80)
    val ToGive get() = c(0xFFA8261B, 0xFFF97066)

    /** Soft text on the green banners. Same in light and dark. */
    val OnBanner get() = Color(0xFFF3F9EC)

    val Scrim get() = c(0x73101828, 0x99000000)
    val PhotoOverlay = Color(0xCC101828)
    val BannerShadow = Color(0x4D3E6E22)
    val PanelShadow = Color(0x2E101828)
    val BarShadow = Color(0x14101828)
    val TileShadow = Color(0x121E3A8A)
    val ThumbShadow = Color(0x40101828)
    val ShadowNear = Color(0x0F101828)
    val ShadowFar = Color(0x14101828)

    private val BannerLight = Brush.linearGradient(
        0f to Color(0xFF376621),
        0.55f to Color(0xFF2E5E1B),
        1f to Color(0xFF1F4A12),
    )
    private val BannerDark = Brush.linearGradient(
        0f to Color(0xFF3B6E25),
        0.55f to Color(0xFF30601D),
        1f to Color(0xFF234A14),
    )
    val Banner get() = if (dark) BannerDark else BannerLight
}

/** Soft colour pair (background + text) for avatars and tags. */
data class Tone(val bg: Color, val fg: Color)

private fun t(lb: Long, lf: Long, db: Long, df: Long) =
    if (Wy.dark) Tone(Color(db), Color(df)) else Tone(Color(lb), Color(lf))

object Tones {
    val Workshop get() = t(0xFFFEF3C7, 0xFF92400E, 0xFF3A2C10, 0xFFFCD34D)
    val Buyer get() = t(0xFFCFFAFE, 0xFF155E75, 0xFF0E3540, 0xFF67E8F9)
    val Labour get() = t(0xFFEDE9FE, 0xFF5B21B6, 0xFF2C2350, 0xFFC4B5FD)
    val Truck get() = t(0xFFE2E8F0, 0xFF334155, 0xFF2A323D, 0xFFCBD5E1)
    val DefaultBadge get() = Tone(Wy.Primary100, if (Wy.dark) Wy.Primary700 else Color(0xFF33691E))
    val Green get() = Tone(Wy.Primary100, Wy.Primary700)
    val Success get() = t(0xFFDCFAE6, 0xFF166534, 0xFF14351F, 0xFF4ADE80)
    val Danger get() = t(Brand.RedSoft, Brand.Red, 0xFF3D1A17, 0xFFF97066)
    val Warn get() = Workshop
    val Off get() = t(0xFFF2F4F7, 0xFF475467, 0xFF2F372F, 0xFFC4CCC3)
    /** Plain grey icon on white (settings rows). */
    val Plain get() = Tone(Wy.Card, Wy.Label)
}

/** Background, outline and foreground for notices. */
data class NoticeColors(val bg: Color, val border: Color, val fg: Color)

object Notices {
    val Info get() = NoticeColors(Wy.Primary50, Wy.Primary300, Wy.Primary900)
    val Success get() = NoticeColors(c(0xFFECFDF3, 0xFF12301D), c(0xFF6CE9A6, 0xFF2F7A4C), c(0xFF166534, 0xFF6CE9A6))
    val Warning get() = NoticeColors(c(0xFFFFFAEB, 0xFF33280E), c(0xFFFEC84B, 0xFF8A6A1C), c(0xFF93370D, 0xFFFEC84B))
    val Error get() = NoticeColors(c(0xFFFEF3F2, 0xFF3A1916), c(0xFFFDA29B, 0xFF8A3A33), c(0xFFB42318, 0xFFFDA29B))
}
