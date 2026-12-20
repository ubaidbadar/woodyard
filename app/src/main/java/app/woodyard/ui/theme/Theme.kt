package app.woodyard.ui.theme

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val Scheme = lightColorScheme(
    primary = Wy.Primary,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    background = Wy.Page,
    surface = Wy.Card,
    onSurface = Wy.Text,
    error = Wy.MoneyOut,
)

/** App theme. Always light: the design has no dark pages. [rtl] flips the whole screen for Urdu. */
@Composable
fun WoodYardTheme(rtl: Boolean = app.woodyard.app.AppLanguage.urdu, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme) {
        CompositionLocalProvider(
            LocalTextStyle provides ts(14),
            LocalTextSelectionColors provides TextSelectionColors(Wy.Primary, Wy.Primary200),
            LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            content = content,
        )
    }
}
