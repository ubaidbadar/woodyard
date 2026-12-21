package app.woodyard.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.press
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

/** Shared identity row from the workshop/person detail page. The leading photo or icon is supplied by the caller. */
@Composable
internal fun DetailIdentity(
    name: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    onSubtitleClick: (() -> Unit)? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(name, style = ts(20, 800))
            if (subtitle.isNotBlank()) Text(
                subtitle,
                if (onSubtitleClick != null) Modifier.press(onClick = onSubtitleClick) else Modifier,
                style = WyType.Muted,
            )
        }
    }
}
