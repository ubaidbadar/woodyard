package app.woodyard.platform

import androidx.core.content.edit
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.woodyard.R

/*
 * The only file that touches Android APIs. Everything else in the app is plain Compose,
 * so the screens can also be previewed and tested on a desktop JVM.
 */

val JakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
)

val NastaliqUrdu = FontFamily(
    Font(R.font.noto_nastaliq_urdu_regular, FontWeight.Normal),
    Font(R.font.noto_nastaliq_urdu_semibold, FontWeight.SemiBold),
)

@Composable
fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

/**
 * Photos are kept as small encoded images on the phone (`files/photos/<id>.jpg`), so they show at
 * once and offline. The repository also copies them to the database (see `PhotoThumb`).
 */
object PhotoFiles {
    private var dir: File? = null

    fun init(context: Context) {
        dir = File(context.filesDir, "photos").apply { mkdirs() }
    }

    fun read(id: String): ByteArray? = dir?.let { File(it, "$id.jpg") }?.takeIf { it.exists() }?.readBytes()
    fun write(id: String, bytes: ByteArray) { dir?.let { File(it, "$id.jpg").writeBytes(bytes) } }
    fun newId() = "ph_" + UUID.randomUUID().toString().replace("-", "").take(20)
}

/** JPEG or PNG bytes to a picture for Compose. */
fun decodePhoto(bytes: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

/** Longest side 1280 px, JPEG ~70%: a slip stays readable at about 150 KB (Firestore allows 1 MB). */
private fun shrink(context: Context, uri: Uri, logo: Boolean = false): ByteArray? = runCatching {
    val maxSide = if (logo) LOGO_SIDE else MAX_SIDE
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val (w, h) = info.size.width to info.size.height
            val scale = minOf(1f, maxSide.toFloat() / maxOf(w, h))
            decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
    }
    if (logo) return@runCatching encodeBusinessLogo(bitmap)
    var quality = 72
    var out: ByteArray
    do {
        out = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        quality -= 12
    } while (out.size > 700_000 && quality > 30)
    out
}.getOrNull()

private const val MAX_SIDE = 1280
private const val LOGO_SIDE = 384

/** Keep logo proportions, edges and transparency. At 384px PNG stays below Firestore's limit. */
internal fun encodeBusinessLogo(bitmap: Bitmap): ByteArray? {
    val scale = minOf(1f, LOGO_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
    val resized = if (scale == 1f) bitmap else Bitmap.createScaledBitmap(
        bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1), true,
    )
    return ByteArrayOutputStream().use { output ->
        if (resized.compress(Bitmap.CompressFormat.PNG, 100, output)) {
            output.toByteArray().takeIf { it.isNotEmpty() && it.size <= 700_000 }
        } else null
    }
}

/** Shrinks the picked photo, saves it on the phone and hands back its id. */
@Composable
private fun rememberSavePhoto(
    logo: Boolean = false,
    onSaving: (Boolean) -> Unit = {},
    onFailed: () -> Unit = {},
    onSaved: (String) -> Unit,
): (Uri) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onSaved)
    val saving by rememberUpdatedState(onSaving)
    val failed by rememberUpdatedState(onFailed)
    return { uri ->
        saving(true)
        scope.launch {
            try {
                val id = withContext(Dispatchers.IO) {
                    runCatching {
                        shrink(context, uri, logo)?.let { bytes ->
                            val id = PhotoFiles.newId()
                            PhotoFiles.write(id, bytes)
                            id.takeIf { !logo || PhotoFiles.read(id)?.isNotEmpty() == true }
                        }
                    }.getOrNull()
                }
                if (id != null) latest(id) else failed()
            } finally {
                saving(false)
            }
        }
    }
}

/** Returns a function that opens the phone's photo picker; [onPicked] gets the saved photo's id. */
@Composable
fun usePhotoPicker(
    logo: Boolean = false,
    onSaving: (Boolean) -> Unit = {},
    onFailed: () -> Unit = {},
    onPicked: (String) -> Unit,
): () -> Unit {
    val save = rememberSavePhoto(logo, onSaving, onFailed, onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) save(uri)
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Returns a function that opens the camera; [onTaken] gets the saved photo's id. */
@Composable
fun useCamera(onTaken: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val save = rememberSavePhoto(onSaved = onTaken)
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        pending?.let { if (ok) save(it.toUri()) }
        pending = null
    }
    return {
        val file = File(context.cacheDir, "camera").apply { mkdirs() }.let { File(it, "shot.jpg") }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
        pending = uri.toString()
        launcher.launch(uri)
    }
}

/** Returns a function that opens the phone's share menu (WhatsApp, SMS...) with [text]. */
@Composable
fun useShareText(): (String) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    return { text ->
        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, text)
        context.startActivity(android.content.Intent.createChooser(send, null))
    }
}

/**
 * Google one tap. The returned function opens Google's account sheet at once and gives back an
 * ID token for Firebase Auth, or null if the person closed it.
 *
 * Order: an account already used here signs in with one tap (auto-select); otherwise every
 * Google account on the phone is offered; if Google offers none, the full "Sign in with Google"
 * screen opens. With [silent] it only tries the one-tap account and never shows an error
 * (used when Log in opens). The web client id comes from `google-services.json`.
 */
@android.annotation.SuppressLint("DiscouragedApi")
@Composable
fun useGoogleIdToken(silent: Boolean = false): suspend () -> String? {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val clientId = androidx.compose.runtime.remember(resources) {
        resources.getIdentifier("default_web_client_id", "string", context.packageName).takeIf { it != 0 }?.let(resources::getString)
            // The google-services plugin does not always generate default_web_client_id
            // (CI builds missed it, breaking Google sign-in). The web client id is public
            // client config, same value as in google-services.json.
            ?: "279778828871-22cm93s65fufjh22od39tiig2kbq4e6m.apps.googleusercontent.com"
    }
    return androidx.compose.runtime.remember(context, clientId, silent) {
        suspend {
            if (clientId == null) {
                if (silent) null
                else throw IllegalStateException("Google sign-in is not set up in Firebase yet: turn on Google in Authentication, add the app's SHA-1, then download google-services.json again.")
            } else {
                val manager = androidx.credentials.CredentialManager.create(context)
                suspend fun ask(option: androidx.credentials.CredentialOption): String? {
                    val request = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build()
                    val credential = manager.getCredential(context, request).credential
                    return if (credential is androidx.credentials.CustomCredential &&
                        credential.type == com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(credential.data).idToken
                    else throw IllegalStateException("Google sign-in did not work. Try again.")
                }
                fun oneTap(usedBefore: Boolean) = com.google.android.libraries.identity.googleid.GetGoogleIdOption.Builder()
                    .setServerClientId(clientId)
                    .setFilterByAuthorizedAccounts(usedBefore)
                    .setAutoSelectEnabled(usedBefore)
                    .build()
                try {
                    try {
                        ask(oneTap(usedBefore = true))
                    } catch (e: androidx.credentials.exceptions.NoCredentialException) {
                        if (silent) throw e
                        try {
                            ask(oneTap(usedBefore = false))
                        } catch (_: androidx.credentials.exceptions.NoCredentialException) {
                            ask(com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(clientId).build())
                        }
                    }
                } catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) {
                    null
                } catch (e: androidx.credentials.exceptions.NoCredentialException) {
                    if (silent) null else throw IllegalStateException("No Google account on this phone. Add one in the phone's Settings, then try again.")
                } catch (e: androidx.credentials.exceptions.GetCredentialException) {
                    if (silent) null else throw IllegalStateException("Google sign-in did not open: ${e.message ?: e.type}")
                }
            }
        }
    }
}

/** The phone's PIN, kept as a salted SHA-256 hash in the app's private settings. */
class PrefsDeviceLock(context: Context) : app.woodyard.data.DeviceLock {
    private val prefs = context.getSharedPreferences("woodyard-device", Context.MODE_PRIVATE)
    override val pinOn get() = prefs.getBoolean("pinOn", false) && prefs.contains("pinHash")

    override fun setPin(pin: String?) {
        if (pin == null) {
            prefs.edit { putBoolean("pinOn", false).remove("pinHash").remove("pinSalt") }
            return
        }
        val salt = UUID.randomUUID().toString()
        prefs.edit { putBoolean("pinOn", true).putString("pinSalt", salt).putString("pinHash", hash(salt, pin)) }
    }

    override fun check(pin: String): Boolean {
        val salt = prefs.getString("pinSalt", null) ?: return false
        return prefs.getString("pinHash", null) == hash(salt, pin)
    }

    private fun hash(salt: String, pin: String) =
        java.security.MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
}

/**
 * Returns a function that shows the phone's fingerprint / face prompt, or null if the phone
 * has none set up. [onSuccess] runs only when the person is recognised.
 */
@Composable
fun useBiometricUnlock(onSuccess: () -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onSuccess)
    val launcher = androidx.biometric.compose.rememberAuthenticationLauncher { result ->
        if (result is androidx.biometric.AuthenticationResult.Success) latest()
    }
    val available = androidx.biometric.BiometricManager.from(context)
        .canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
    if (!available) return null
    return {
        launcher.launch(
            androidx.biometric.AuthenticationRequest.biometricRequest(
                "Unlock WoodYard", androidx.biometric.AuthenticationRequest.Biometric.Fallback.CustomOption("Use PIN"),
            ) { setMinStrength(androidx.biometric.AuthenticationRequest.Biometric.Strength.Class2) },
        )
    }
}

/**
 * Returns a function that saves [bytes] as a file and opens the share menu (WhatsApp, Gmail,
 * Drive, Files...) so the person can send or keep it.
 */
@Composable
fun useShareFile(): (name: String, mime: String, bytes: ByteArray) -> Unit {
    val context = LocalContext.current
    return { name, mime, bytes ->
        val file = File(context.cacheDir, "exports").apply { mkdirs() }.let { File(it, name) }
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType(mime)
            .putExtra(android.content.Intent.EXTRA_STREAM, uri)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(android.content.Intent.createChooser(send, name))
    }
}

/** Draws a [app.woodyard.data.export.Report] on A4 pages with the phone's own PDF maker. */
fun renderPdf(report: app.woodyard.data.export.Report): ByteArray {
    val doc = android.graphics.pdf.PdfDocument()
    val w = 595; val h = 842; val margin = 40f
    val title = android.graphics.Paint().apply { textSize = 16f; isFakeBoldText = true; isAntiAlias = true }
    val body = android.graphics.Paint().apply { textSize = 9.5f; isAntiAlias = true }
    val bold = android.graphics.Paint(body).apply { isFakeBoldText = true }
    val grey = android.graphics.Paint(body).apply { color = 0xFF5B6270.toInt() }
    val line = android.graphics.Paint().apply { color = 0xFFE4E7EC.toInt(); strokeWidth = 0.8f }
    // Column x positions: date, entry (wraps), weight, amount (right aligned).
    val cols = floatArrayOf(margin, margin + 48f, w - margin - 150f, w - margin)
    var pageNo = 0
    var page: android.graphics.pdf.PdfDocument.Page? = null
    var y = 0f
    fun newPage() {
        page?.let(doc::finishPage)
        pageNo++
        page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(w, h, pageNo).create())
        y = margin
        page!!.canvas.drawText("WoodYard · page $pageNo", margin, h - 20f, grey)
    }
    fun wrap(text: String, paint: android.graphics.Paint, width: Float): List<String> {
        val out = mutableListOf<String>(); var cur = ""
        text.split(" ").forEach { word ->
            val next = if (cur.isEmpty()) word else "$cur $word"
            if (paint.measureText(next) > width && cur.isNotEmpty()) { out += cur; cur = word } else cur = next
        }
        if (cur.isNotEmpty()) out += cur
        return out.ifEmpty { listOf("") }
    }
    newPage()
    var c = page!!.canvas
    wrap(report.title, title, w - 2 * margin).forEach { c.drawText(it, margin, y + 16f, title); y += 20f }
    c.drawText(report.subtitle, margin, y + 10f, grey); y += 24f
    report.totals.forEach { (k, v) -> c.drawText(k, margin, y + 10f, grey); c.drawText(v, margin + 110f, y + 10f, bold); y += 15f }
    y += 12f
    fun header() {
        c = page!!.canvas
        report.header.forEachIndexed { i, t ->
            if (i == report.header.lastIndex) c.drawText(t, cols[3] - bold.measureText(t), y + 10f, bold) else c.drawText(t, cols[i], y + 10f, bold)
        }
        y += 16f; c.drawLine(margin, y, w - margin, y, line); y += 4f
    }
    header()
    report.rows.forEach { row ->
        val lines = wrap(row.getOrElse(1) { "" }, body, cols[2] - cols[1] - 8f)
        val rowH = 13f * lines.size + 4f
        if (y + rowH > h - margin) { newPage(); header() }
        c = page!!.canvas
        c.drawText(row.getOrElse(0) { "" }, cols[0], y + 10f, body)
        lines.forEachIndexed { i, t -> c.drawText(t, cols[1], y + 10f + 13f * i, body) }
        c.drawText(row.getOrElse(2) { "" }, cols[2], y + 10f, body)
        val amount = row.getOrElse(3) { "" }
        c.drawText(amount, cols[3] - body.measureText(amount), y + 10f, body)
        y += rowH; c.drawLine(margin, y, w - margin, y, line); y += 3f
    }
    page?.let(doc::finishPage)
    return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
}

/**
 * Returns a function that asks for location permission once, then gives "lat,lng" of where the
 * phone is now (or null if it could not find it). Used to pin a warehouse on the map.
 */
@Composable
fun useCurrentLocation(onFound: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onFound)
    fun find() {
        val lm = context.getSystemService(android.location.LocationManager::class.java)
        val granted = ContextCompatGranted(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ||
            ContextCompatGranted(context, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        if (lm == null || !granted) { latest(null); return }
        val provider = listOf(android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER)
            .firstOrNull { lm.isProviderEnabled(it) } ?: run { latest(null); return }
        try {
            androidx.core.location.LocationManagerCompat.getCurrentLocation(
                lm, provider, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(context),
            ) { loc -> latest(loc?.let { "%.6f,%.6f".format(java.util.Locale.US, it.latitude, it.longitude) }) }
        } catch (_: SecurityException) {
            latest(null)
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { find() }
    return {
        ask.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

private fun ContextCompatGranted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
