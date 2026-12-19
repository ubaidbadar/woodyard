package app.woodyard.feature.common

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.woodyard.platform.usePhotoPicker
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.form.Field
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.WyType

/**
 * Dashed "Add slip photo" button bound to a list of photo uris; shows "2 added".
 * The picker state lives here, so the screen does not re-draw while it is open.
 */
@Composable
fun SlipPhotoButton(field: Field<List<String>>, modifier: Modifier = Modifier, label: String = "Add slip photo") {
    val pick = usePhotoPicker { uri -> field.value = field.value + uri }
    DashedButton(
        label, pick, modifier, height = 48.dp, icon = WyIcons.Camera, fontSize = 14, weight = 600,
        background = Color.White, center = false,
        trailing = { if (field.value.isNotEmpty()) Text("${field.value.size} added", style = WyType.Muted) },
    )
}
