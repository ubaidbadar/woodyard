package app.woodyard.feature.common

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import app.woodyard.ui.components.Card
import androidx.compose.foundation.layout.wrapContentSize
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.form.PhotoState
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.form.FormScope
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.woodyard.ui.theme.WySize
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
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.Tones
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
    val words = kind.words
    Overlay(trigger = { trigger(it.show) }) { tools ->
        Sheet(words.sheet, tools.hide) {
            MenuRow(WyIcons.Camera, "Take photo", "Use the camera", { tools.hide(); capture.camera() }, padding = WySize.SheetRow)
            MenuRow(WyIcons.Slip, "Choose from gallery", onClick = { tools.hide(); capture.gallery() }, last = onRemove == null, padding = WySize.SheetRow)
            if (onRemove != null) {
                MenuRow(WyIcons.Trash, words.remove, onClick = { tools.hide(); onRemove() },
                    last = true, tone = Tones.Danger, titleColor = Wy.MoneyOut, padding = WySize.SheetRow)
            }
        }
    }
    capture.crop?.let { CropScreen(it) }
}

/** [AddPhoto] for the field [name] of a form: Save waits until the picture is ready, and stops when it could not be read. */
@Composable
fun FormScope.AddFormPhoto(
    name: String, onAdded: (String) -> Unit, kind: PhotoKind = PhotoKind.Document, onRemove: (() -> Unit)? = null,
    trigger: @Composable (open: () -> Unit) -> Unit,
) = AddPhoto(
    onAdded, kind,
    onSaving = { if (it) form.photos[name] = PhotoState.Preparing else form.photos.remove(name, PhotoState.Preparing) },
    onFailed = { form.photos[name] = PhotoState.Failed },
    onRemove, trigger,
)

/** Red line when the last picture chosen for the field [name] could not be read. */
@Composable
fun FormScope.PhotoError(name: String, kind: PhotoKind = PhotoKind.Document) {
    if (form.photos[name] == PhotoState.Failed) FieldError(kind.words.failed)
}

private class PhotoWords(val sheet: String, val add: String, val change: String, val remove: String, val preparing: String, val failed: String)

private val photoWords = PhotoWords("Add photo", "Add photo", "Change photo", "Remove photo", "Preparing photo…", "Could not read the photo. Choose it again.")
private val logoWords = PhotoWords("Business logo (optional)", "Add logo", "Change logo", "Remove logo", "Preparing logo…", "Could not read the logo. Choose it again.")
private val PhotoKind.words get() = if (this == PhotoKind.Logo) logoWords else photoWords

/**
 * The one picture of a form (person, workshop, warehouse, business logo): round, at the start of its card, with a small + or
 * pencil on it and [beside] ("Workshop photo") and the words next to it. All of it is one button. Everything about it lives
 * here: the words, "Preparing…", a picture that cannot be read, and taking it away.
 */
@Composable
fun FormScope.PhotoField(name: String = "photo", kind: PhotoKind = PhotoKind.Portrait, beside: String) {
    val photo = register<String?>(name)
    val id = photo.value
    val words = kind.words
    val preparing = form.photos[name] == PhotoState.Preparing
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(WySize.LabelGap), Alignment.CenterHorizontally) {
        AddFormPhoto(name, photo.onChange, kind, onRemove = if (id == null) null else ({ photo.value = null; form.photos.remove(name) })) { show ->
            val button = Modifier.testTag("photo-field").press(enabled = !loading && !preparing, onClick = show)
            val what = if (preparing) words.preparing else if (id == null) words.add else words.change
            Row(button.fillMaxWidth(), Arrangement.spacedBy(WySize.CardGap), Alignment.CenterVertically) {
                Face(id)
                Column {
                    Text(beside, style = WyType.RowTitle)
                    Text(what, style = WyType.Link)
                }
            }
        }
        PhotoError(name, kind)
    }
}

/** The round picture, or a camera, with a small plus or pencil in its corner. A white ring sets that apart. */
@Composable
private fun Face(id: String?) = Box {
    if (id == null) IconCircle(WyIcons.Camera, Tones.Green, 56.dp, 24.dp) else PhotoThumb(id, Modifier.size(56.dp), CircleShape)
    WyIcon(
        if (id == null) WyIcons.Plus else WyIcons.Edit, 13.dp, Color.White, 2.4f,
        Modifier.align(Alignment.BottomEnd).size(26.dp).background(Wy.Card, CircleShape).padding(3.dp).background(Wy.Primary, CircleShape).wrapContentSize(),
    )
}

/** A small tappable picture, or a light green square with a camera until there is one. [label] is what a screen reader says. */
@Composable
fun PhotoTile(id: String?, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 20.dp, radius: Int = 14) {
    val shape = rounded(radius)
    val tile = modifier.semantics { contentDescription = tr(label) }.press(onClick = onClick)
    if (id != null) PhotoThumb(id, tile, shape, iconSize)
    else WyIcon(WyIcons.Camera, iconSize, Wy.Primary700, modifier = tile.clip(shape).background(Wy.Primary100).wrapContentSize())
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

/** Shared image cache and renderer. [remote] reads a picture that is not on this phone yet. */
@Composable
internal fun PhotoImage(
    id: String?,
    modifier: Modifier = Modifier,
    shape: Shape = rounded(12),
    cacheKey: Any? = null,
    remote: suspend (String) -> ByteArray?,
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
            Image(picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else fallback()
    }
}

/** Tap a thumbnail to see its photos large, one under the other. */
@Composable
fun PhotoViewer(ids: List<String>, title: String, trigger: @Composable (open: () -> Unit) -> Unit) {
    Overlay(trigger = { trigger(it.show) }) { tools ->
        Sheet(title, tools.hide, maxHeight = 720.dp) {
            ids.forEach { PhotoThumb(it, Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 600.dp), rounded(16), 40.dp) }
        }
    }
}

/** How many photos stand beside each other. */
private const val PHOTOS = 4

/** The slips of an entry in one card; a tap shows one large. */
@Composable
fun PhotosCard(ids: List<String>, title: String) = Card(padding = WySize.PagePadding, spacing = WySize.LabelGap) {
    ids.chunked(PHOTOS).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
            row.forEach { id -> PhotoViewer(listOf(id), title) { open -> PhotoThumb(id, Modifier.weight(1f).aspectRatio(1f).press(onClick = open)) } }
            repeat(PHOTOS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The photos of a form (slips, bills, receipts): a camera at the end of the label, and the small photos under it. */
@Composable
fun FormScope.PhotosField(label: String, add: String) {
    val photos = register<List<String>>("photos")
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        LabelRow(label) {
            AddFormPhoto(photos.name, { photos.value = photos.value + it }) { show -> EndIconButton(WyIcons.Camera, add, show) }
        }
        PhotoStrip(photos.value, onRemove = { photos.value = photos.value - it })
        PhotoError(photos.name)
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
                WyIcon(
                    WyIcons.Close, 14.dp, Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(22.dp).clip(CircleShape)
                        .background(Wy.PhotoOverlay).press(onClick = { onRemove(id) }).wrapContentSize(),
                )
            }
        }
    }
}
