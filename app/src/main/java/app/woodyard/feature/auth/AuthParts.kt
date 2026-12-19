package app.woodyard.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.platform.NastaliqUrdu
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.icons.WyLogo
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/** English | اردو tabs. Changes the whole app's language right away. */
@Composable
fun LanguageTabs(modifier: Modifier = Modifier.width(190.dp)) {
    SegmentedTabs(
        options = Language.entries.map { it to it.label },
        selected = AppLanguage.current,
        onSelect = { AppLanguage.current = it },
        modifier = modifier,
        fontSize = 15,
        labelStyle = { if (it == Language.Urdu) TextStyle(fontFamily = NastaliqUrdu, fontSize = 17.sp) else null },
    )
}

/** Logo + green "WoodYard" word mark. */
@Composable
fun BrandRow(size: Int = 52, textSize: Int = 26) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        WyLogo(size.dp)
        Text("WoodYard", style = ts(textSize, 800, Wy.Primary700))
    }
}

/** Big page title with a grey line under it ("Log in" / "Use your username..."). */
@Composable
fun PageTitle(title: String, body: String) {
    Column {
        Text(title, style = ts(30, 800, lineHeight = 1.15.em))
        Text(body, Modifier.padding(top = 6.dp), style = ts(16, 400, Wy.Muted))
    }
}

/** Body paragraph at 16 px, used on the recovery screens. */
@Composable
fun Lead(text: String) = Text(text, style = ts(16, 400, Wy.Label, lineHeight = 1.5.em))
