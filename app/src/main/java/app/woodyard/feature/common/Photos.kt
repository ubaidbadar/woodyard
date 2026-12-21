package app.woodyard.feature.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.useQuery
import app.woodyard.platform.PhotoFiles
import app.woodyard.platform.decodePhoto
import app.woodyard.platform.useCamera
import app.woodyard.platform.usePhotoPicker
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.components.rounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Take photo" or "Choose from gallery" in a small sheet. [trigger] gets the function that
 * opens the sheet; [onAdded] gets the saved photo's id. Camera and picker state live here.
 */
@Composable
fun AddPhoto(onAdded: (String) -> Unit, trigger: @Composable (open: () -> Unit) -> Unit) {
    // Registered here, not inside the sheet: the sheet closes before the camera answers.
    val camera = useCamera { onAdded(it) }
    val gallery = usePhotoPicker { onAdded(it) }
    Overlay(trigger = { trigger(it.show) }) { tools ->
        Sheet("Add photo", tools.hide) {
            MenuRow(WyIcons.Camera, "Take photo", "Use the camera", { tools.hide(); camera() })
            MenuRow(WyIcons.Slip, "Choose from gallery", "A photo already on the phone", { tools.hide(); gallery() }, last = true)
        }
    }
}

/**
 * Shows one photo by id: from the phone if it is here, otherwise read once from the database
 * and kept on the phone. A grey slip icon while it loads or when there is none.
 */
@Composable
fun PhotoThumb(id: String?, modifier: Modifier = Modifier, shape: Shape = rounded(12), iconSize: Dp = 26.dp) {
    val repo = useRepo()
    PhotoImage(id, modifier, shape, remote = { repo.photo(it) }) {
        WyIcon(WyIcons.Slip, iconSize, Wy.Icon, 1.6f)
    }
}

/** Shared image cache and renderer; callers choose the correct workspace or local-only preview. */
@Composable
internal fun PhotoImage(
    id: String?,
    modifier: Modifier = Modifier,
    shape: Shape = rounded(12),
    contentScale: ContentScale = ContentScale.Crop,
    cacheKey: Any? = null,
    remote: suspend (String) -> ByteArray? = { null },
    fallback: @Composable () -> Unit,
) {
    val picture = useQuery(id, cacheKey) {
        if (id == null) null else withContext(Dispatchers.IO) {
            val bytes = PhotoFiles.read(id) ?: remote(id)?.also { PhotoFiles.write(id, it) }
            bytes?.let(::decodePhoto)
        }
    }.data
    Box(modifier.clip(shape).background(Wy.LineSoft).border(1.dp, Wy.Line, shape), contentAlignment = Alignment.Center) {
        if (picture != null) {
            Image(picture, null, Modifier.matchParentSize(), contentScale = contentScale)
        } else fallback()
    }
}

/** Tap a thumbnail to see the photo large. */
@Composable
fun PhotoViewer(id: String, title: String, trigger: @Composable (open: () -> Unit) -> Unit) {
    Overlay(trigger = { trigger(it.show) }) { tools ->
        Sheet(title, tools.hide, maxHeight = 720.dp) {
            PhotoThumb(id, Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 600.dp), rounded(16), 40.dp)
        }
    }
}

/** Row of small photos just added to a form, each with a round × to take it off. */
@Composable
fun PhotoStrip(ids: List<String>, onRemove: (String) -> Unit) {
    if (ids.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ids.forEach { id ->
            Box {
                PhotoThumb(id, Modifier.size(64.dp), iconSize = 20.dp)
                Box(
                    Modifier.align(Alignment.TopEnd).padding(2.dp).size(22.dp).clip(CircleShape)
                        .background(Wy.PhotoOverlay).press(onClick = { onRemove(id) }),
                    contentAlignment = Alignment.Center,
                ) { WyIcon(WyIcons.Close, 14.dp, Color.White) }
            }
        }
    }
}
