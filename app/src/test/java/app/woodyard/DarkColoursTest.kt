package app.woodyard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test

/** Words can be read and layers can be told apart, in light and in dark. */
class DarkColoursTest {
    @After fun light() { Wy.dark = false }

    private fun contrast(a: Color, b: Color): Float {
        val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (high + 0.05f) / (low + 0.05f)
    }

    private fun atLeast(least: Double, vararg pairs: Triple<String, Color, Color>) = pairs.forEach { (name, a, b) ->
        assertTrue("$name: ${contrast(a, b)} is under $least (dark=${Wy.dark})", contrast(a, b) >= least)
    }

    @Test fun wordsCanBeRead() = listOf(false, true).forEach { dark ->
        Wy.dark = dark
        listOf("page" to Wy.Page, "card" to Wy.Card, "raised" to Wy.Raised).forEach { (on, bg) ->
            atLeast(4.5, Triple("text on $on", Wy.Text, bg), Triple("label on $on", Wy.Label, bg), Triple("muted on $on", Wy.Muted, bg), Triple("green on $on", Wy.Primary700, bg))
        }
        listOf("workshop" to Tones.Workshop, "buyer" to Tones.Buyer, "labour" to Tones.Labour, "green" to Tones.Green, "danger" to Tones.Danger, "off" to Tones.Off)
            .forEach { (name, tone) -> atLeast(4.5, Triple(name, tone.fg, tone.bg)) }
    }

    /** Shadows do not show in the dark, so the colours alone must keep the layers apart. */
    @Test fun layersAreApartInTheDark() {
        Wy.dark = true
        atLeast(1.1, Triple("card on page", Wy.Card, Wy.Page))
        atLeast(1.2, Triple("bar on card", Wy.Raised, Wy.Card), Triple("line on card", Wy.LineSoft, Wy.Card))
        atLeast(1.9, Triple("edge of the bar", Wy.Border, Wy.Raised), Triple("edge of a box", Wy.Border, Wy.Card))
        atLeast(1.25, Triple("edge of a card on the page", Wy.Edge, Wy.Page), Triple("edge of a card on the card", Wy.Edge, Wy.Card))
        atLeast(4.5, Triple("placeholder in a box", Wy.Faint, Wy.Card))
    }
}
