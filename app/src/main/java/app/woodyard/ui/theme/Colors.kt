package app.woodyard.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Design system colours (Design system board, section 02). One green for fills, dark green only for text. */
object Wy {
    val Primary = Color(0xFF689F38)
    val Primary700 = Color(0xFF3E6E22)
    val Primary800 = Color(0xFF2E5E1B)
    val Primary900 = Color(0xFF1F4A12)
    val Primary300 = Color(0xFFA5CC7E)
    val Primary200 = Color(0xFFCFE5B8)
    val Primary100 = Color(0xFFE3F0D6)
    val Primary50 = Color(0xFFF3F9EC)

    val Page = Color(0xFFF3F4F6)
    val Card = Color.White
    val Line = Color(0xFFEAECF0)
    val LineSoft = Color(0xFFF2F4F7)
    val Border = Color(0xFFD0D5DD)
    val BarBorder = Color(0xFFE4E7EC)

    val Text = Color(0xFF101828)
    val Label = Color(0xFF344054)
    val Muted = Color(0xFF5B6270)
    val Nav = Color(0xFF475467)

    val MoneyIn = Color(0xFF15803D)
    val MoneyOut = Color(0xFFB42318)
    val Warning = Color(0xFF92400E)
    val Online = Color(0xFF1E6B45)
    val ToGive = Color(0xFFA8261B)

    val Scrim = Color(0x59101828)

    val Banner = Brush.linearGradient(
        0f to Color(0xFF376621),
        0.55f to Color(0xFF2E5E1B),
        1f to Color(0xFF1F4A12),
    )
}

/** Soft colour pair (background + text) for avatars and tags. */
data class Tone(val bg: Color, val fg: Color)

object Tones {
    val Workshop = Tone(Color(0xFFFEF3C7), Color(0xFF92400E))
    val Buyer = Tone(Color(0xFFCFFAFE), Color(0xFF155E75))
    val Labour = Tone(Color(0xFFEDE9FE), Color(0xFF5B21B6))
    val Truck = Tone(Color(0xFFE2E8F0), Color(0xFF334155))
    val Green = Tone(Wy.Primary100, Wy.Primary700)
    val Success = Tone(Color(0xFFDCFAE6), Color(0xFF166534))
    val Danger = Tone(Color(0xFFFEE4E2), Color(0xFFB42318))
    val Warn = Tone(Color(0xFFFEF3C7), Color(0xFF92400E))
    val Off = Tone(Color(0xFFF2F4F7), Color(0xFF475467))
    /** Plain grey icon on white (settings rows). */
    val Plain = Tone(Color.White, Color(0xFF344054))
}
