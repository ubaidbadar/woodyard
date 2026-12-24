package app.woodyard.feature.common

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.form.Field
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.LabelRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.components.ScrollRow
import app.woodyard.app.useRepo
import app.woodyard.app.tr
import app.woodyard.data.useQuery
import app.woodyard.platform.PhotoFiles
import app.woodyard.platform.decodePhoto
import app.woodyard.platform.PhotoKind
import app.woodyard.platform.usePhotoCapture
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.dashedBorder
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.ts
import app.woodyard.ui.components.rounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Take photo" or "Choose from gallery" in a small sheet. [trigger] gets the function that
 * opens the sheet; [onAdded] gets the saved photo's id. Camera and picker state live here.
 */
@Composable
fun AddPhoto(
    onAdded: (String) -> Unit,
    kind: PhotoKind = PhotoKind.Document,
    onSaving: (Boolean) -> Unit = {},
    onFailed: () -> Unit = {},
    onRemove: (() -> Unit)? = null,
    trigger: @Composable (open: () -> Unit) -> Unit,
) {
    // Registered here, not inside the sheet: the sheet closes before the camera answers.
    val capture = usePhotoCapture(kind, onSaving, onFailed, onAdded)
    val logo = kind == PhotoKind.Logo
    Overlay(trigger = { trigger(it.show) }) { tools ->
        Sheet(if (logo) "Business logo (optional)" else "Add photo", tools.hide) {
            MenuRow(WyIcons.Camera, "Take photo", "Use the camera", { tools.hide(); capture.camera() })
            MenuRow(WyIcons.Slip, "Choose from gallery", onClick = { tools.hide(); capture.gallery() }, last = onRemove == null)
            if (onRemove != null) {
                MenuRow(WyIcons.Trash, if (logo) "Remove logo" else "Remove photo", onClick = { tools.hide(); onRemove() },
                    last = true, tone = Tones.Danger, titleColor = Wy.MoneyOut)
            }
        }
    }
    capture.crop?.let { CropScreen(it) }
}

/** The centered photo button used by workshops, people and business setup. */
@Composable
internal fun PhotoCircle(
    id: String?,
    onPicked: (String) -> Unit,
    modifier: Modifier = Modifier,
    kind: PhotoKind = PhotoKind.Portrait,
    enabled: Boolean = true,
    busy: Boolean = false,
    error: String? = null,
    onSaving: (Boolean) -> Unit = {},
    onFailed: () -> Unit = {},
    onRemove: (() -> Unit)? = null,
    remote: suspend (String) -> ByteArray? = { null },
) {
    val logo = kind == PhotoKind.Logo
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AddPhoto(onPicked, kind, onSaving, onFailed, onRemove.takeIf { id != null }) { open ->
            val action = modifier.size(88.dp)
                .semantics {
                    contentDescription = tr(if (logo) {
                        if (id == null) "Upload logo" else "Change logo"
                    } else {
                        if (id == null) "Add photo" else "Change photo"
                    })
                }
                .press(enabled = enabled && !busy, onClick = open)
            if (id != null) {
                if (logo) {
                    // During setup no business is open yet, so it comes from the phone only.
                    PhotoImage(id, action, CircleShape, remote = remote) {
                        WyIcon(WyIcons.Camera, 26.dp, Wy.Primary700)
                    }
                } else {
                    PhotoThumb(id, action, CircleShape)
                }
            } else {
                Column(
                    action.clip(CircleShape).background(Wy.Card).dashedBorder(Wy.Primary, 44.dp, 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    WyIcon(WyIcons.Camera, 26.dp, Wy.Primary700)
                    Text(if (logo) "Logo" else "Photo", style = ts(13, 600, Wy.Primary700))
                }
            }
        }
        if (busy) Text(if (logo) "Preparing logo…" else "Preparing photo…", style = WyType.BodyMuted)
        error?.let { FieldError(it) }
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
            val bytes = PhotoFiles.load(id, remote)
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

/** The photos of a form: a camera at the end of the label, and the small photos under it. */
@Composable
fun PhotosField(photos: Field<List<String>>, label: String, add: String) {
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        LabelRow(label) {
            AddPhoto({ photos.value = photos.value + it }) { show -> EndIconButton(WyIcons.Camera, add, show, iconSize = 20.dp) }
        }
        PhotoStrip(photos.value, onRemove = { photos.value = photos.value - it })
    }
}

/** Row of small photos just added to a form, each with a round × to take it off. */
@Composable
fun PhotoStrip(ids: List<String>, onRemove: (String) -> Unit) {
    if (ids.isEmpty()) return
    ScrollRow {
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
