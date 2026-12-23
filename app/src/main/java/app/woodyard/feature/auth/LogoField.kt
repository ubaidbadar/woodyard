package app.woodyard.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.woodyard.app.tr
import app.woodyard.feature.common.AddPhoto
import app.woodyard.feature.common.PhotoImage
import app.woodyard.platform.PhotoKind
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.Field
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy

/** The business logo while it is being set up: a square picture and one button. [onBusy] is true while a photo is prepared. */
@Composable
internal fun LogoField(logo: Field<String?>, enabled: Boolean, onBusy: (Boolean) -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val id = logo.value
    AddPhoto(
        logo.onChange, PhotoKind.Logo,
        onSaving = { busy = it; onBusy(it); if (it) failed = false },
        onFailed = { failed = true },
        onRemove = if (id == null) null else ({ logo.value = null; failed = false }),
    ) { open ->
        val label = if (id == null) "Add logo" else "Change logo"
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val tile = Modifier.size(64.dp).testTag("business-logo-preview")
                    .semantics { contentDescription = tr(label) }
                    .press(enabled = enabled && !busy, onClick = open)
                if (id == null) CameraTile(tile)
                // No business is open yet, so the picture comes from the phone only.
                else PhotoImage(id, tile, rounded(14)) { CameraTile(Modifier.fillMaxSize()) }
                OutlineButton(if (busy) "Preparing logo…" else label, { if (enabled && !busy) open() }, color = Wy.Text, border = Wy.Border, height = 48.dp)
            }
            if (failed) FieldError("Could not read the logo. Choose it again.")
        }
    }
}

@Composable
private fun CameraTile(modifier: Modifier) {
    Box(modifier.clip(rounded(14)).background(Wy.Banner), contentAlignment = Alignment.Center) {
        WyIcon(WyIcons.Camera, 24.dp, Color.White)
    }
}
