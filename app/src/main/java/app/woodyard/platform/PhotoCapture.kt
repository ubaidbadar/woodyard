package app.woodyard.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import app.woodyard.util.CropSquare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/* Every picture the person adds goes through this file: pick or take, turn upright, size, encode. */

/** What a picture is for. It decides how it is cropped, sized and encoded. */
enum class PhotoKind {
    /** Slips, bills, receipts, CNIC: the whole picture, big enough to read the writing. */
    Document,
    /** Warehouse, workshop and person photos: square, at most 300 px, lossless. */
    Portrait,
    /** Business logo: made like [Portrait]; only the words on screen differ. */
    Logo;

    val square: Boolean get() = this != Document
}

/** A picked picture waiting for the person to frame it. */
class CropRequest(val image: ImageBitmap, val confirm: (CropSquare) -> Unit, val cancel: () -> Unit)

/** [camera] and [gallery] open the phone's screens; [crop] is set while a square picture is framed. */
class PhotoCapture(val camera: () -> Unit, val gallery: () -> Unit, val crop: CropRequest?)

private const val DOCUMENT_SIDE = 1280
private const val CROP_SOURCE_SIDE = 2048
private const val SQUARE_SIDE = 300
private const val MAX_BYTES = 700_000 // Firestore allows 1 MB a document.

/** Decodes the picture the right way up, with its long side at most [maxSide]. */
private fun decodeUpright(context: Context, uri: Uri, maxSide: Int): Bitmap? {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder turns the picture by its EXIF tag itself.
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val (w, h) = info.size.width to info.size.height
            val scale = minOf(1f, maxSide.toFloat() / maxOf(w, h))
            decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val exif = resolver.openInputStream(uri)?.use { ExifInterface(it) }
    val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
    val upright = Matrix().apply {
        if (exif?.isFlipped == true) postScale(-1f, 1f)
        postRotate((exif?.rotationDegrees ?: 0).toFloat())
        postScale(scale, scale)
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, upright, true)
}

private fun Bitmap.encoded(format: Bitmap.CompressFormat, quality: Int): ByteArray? =
    ByteArrayOutputStream().use { output ->
        if (compress(format, quality, output)) output.toByteArray().takeIf { it.isNotEmpty() } else null
    }

/** Cuts out [crop] and shrinks it to 300 x 300 if it is bigger (never enlarges). Lossless. */
private fun encodeSquare(source: Bitmap, crop: CropSquare): ByteArray? {
    var square = Bitmap.createBitmap(source, crop.left, crop.top, crop.side, crop.side)
    // Halving first keeps thin lines and letters clean; one big jump makes them jagged.
    while (square.width >= SQUARE_SIDE * 2) {
        square = Bitmap.createScaledBitmap(square, square.width / 2, square.width / 2, true)
    }
    if (square.width > SQUARE_SIDE) square = Bitmap.createScaledBitmap(square, SQUARE_SIDE, SQUARE_SIDE, true)
    // Lossless WebP arrived with Android 11; before that PNG is the lossless choice.
    val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.PNG
    return square.encoded(format, 100)?.takeIf { it.size <= MAX_BYTES }
}

/** JPEG about 70%: a slip stays readable at about 150 KB. */
private fun encodeDocument(bitmap: Bitmap): ByteArray? {
    var quality = 72
    var out: ByteArray?
    do {
        out = bitmap.encoded(Bitmap.CompressFormat.JPEG, quality)
        quality -= 12
    } while (out != null && out.size > MAX_BYTES && quality > 30)
    return out
}

/** Camera and gallery for one photo box. [onSaved] gets the saved photo's id. */
@Composable
fun usePhotoCapture(
    kind: PhotoKind,
    onSaving: (Boolean) -> Unit = {},
    onFailed: () -> Unit = {},
    onSaved: (String) -> Unit,
): PhotoCapture {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onSaved)
    val saving by rememberUpdatedState(onSaving)
    val failed by rememberUpdatedState(onFailed)
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    // A saved string, so the crop screen comes back if Android rebuilds the screen.
    var cropping by rememberSaveable { mutableStateOf<String?>(null) }
    var source by remember { mutableStateOf<Bitmap?>(null) }

    fun save(encode: () -> ByteArray?) {
        saving(true)
        scope.launch {
            try {
                val id = withContext(Dispatchers.IO) {
                    runCatching {
                        encode()?.let { bytes ->
                            val id = PhotoFiles.newId()
                            PhotoFiles.write(id, bytes)
                            id.takeIf { !kind.square || PhotoFiles.read(id)?.isNotEmpty() == true }
                        }
                    }.getOrNull()
                }
                if (id != null) latest(id) else failed()
            } finally {
                saving(false)
            }
        }
    }

    fun picked(uri: Uri) {
        if (kind.square) {
            saving(true)
            cropping = uri.toString()
        } else {
            save { decodeUpright(context, uri, DOCUMENT_SIDE)?.let(::encodeDocument) }
        }
    }

    fun close() {
        cropping = null
        source = null
    }

    LaunchedEffect(cropping) {
        val uri = cropping?.toUri() ?: return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            runCatching { decodeUpright(context, uri, CROP_SOURCE_SIDE) }.getOrNull()
        }
        if (bitmap != null) {
            source = bitmap
        } else {
            close()
            saving(false)
            failed()
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) picked(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        shot?.let { if (ok) picked(it.toUri()) }
        shot = null
    }
    val image = remember(source) { source?.asImageBitmap() }
    val crop = image?.let {
        CropRequest(
            it,
            confirm = { square ->
                val bitmap = source
                if (bitmap != null) {
                    close()
                    save { encodeSquare(bitmap, square) }
                }
            },
            cancel = {
                close()
                saving(false)
            },
        )
    }

    return PhotoCapture(
        camera = {
            val file = File(context.cacheDir, "camera").apply { mkdirs() }.let { File(it, "shot.jpg") }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
            shot = uri.toString()
            camera.launch(uri)
        },
        gallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        crop = crop,
    )
}
