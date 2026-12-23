package app.woodyard.ui.theme

import app.woodyard.app.AppLanguage
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** True when the app should draw dark: the Settings choice, or the phone's setting on Auto. */
@Composable
fun isAppDark(): Boolean = when (AppTheme.mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** App theme. Light or dark (see [AppTheme]); [rtl] flips the whole screen for Urdu. */
@Composable
fun WoodYardTheme(
    rtl: Boolean = AppLanguage.urdu,
    dark: Boolean = isAppDark(),
    content: @Composable () -> Unit,
) {
    // Wy colours are plain getters that read Wy.dark, so the whole app follows this one switch.
    if (Snapshot.withoutReadObservation { Wy.dark } != dark) Wy.dark = dark
    val scheme = remember(dark) {
        if (dark) {
            darkColorScheme(
                primary = Wy.Primary, onPrimary = Color.White, background = Wy.Page,
                surface = Wy.Card, onSurface = Wy.Text, error = Wy.MoneyOut,
            )
        } else {
            lightColorScheme(
                primary = Wy.Primary, onPrimary = Color.White, background = Wy.Page,
                surface = Wy.Card, onSurface = Wy.Text, error = Wy.MoneyOut,
            )
        }
    }
    val selection = remember(dark) { TextSelectionColors(Wy.Primary, Wy.Primary200) }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalTextStyle provides WyType.BodyRegular,
            LocalTextSelectionColors provides selection,
            LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            content = content,
        )
    }
}
