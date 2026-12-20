package app.woodyard.feature.common

import app.woodyard.ui.theme.Wy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.form.Field
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.WyType

/**
 * Dashed "Add slip photo" button bound to a list of photo ids; shows "2 added" and the photos.
 * The camera and picker state live here, so the screen does not re-draw while they are open.
 */
@Composable
fun SlipPhotoButton(
    field: Field<List<String>>,
    modifier: Modifier = Modifier,
    label: String = "Add slip photo",
    fontSize: Int = 14,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AddPhoto({ id -> field.value = field.value + id }) { open ->
            DashedButton(
                label, open, height = 48.dp, icon = WyIcons.Camera, fontSize = fontSize, weight = 600,
                background = Wy.Card, center = false,
                trailing = { if (field.value.isNotEmpty()) Text("${field.value.size} added", style = WyType.Muted) },
            )
        }
        PhotoStrip(field.value, onRemove = { id -> field.value = field.value - id })
    }
}
