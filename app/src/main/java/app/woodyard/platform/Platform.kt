package app.woodyard.platform

import android.content.ClipData
import app.woodyard.data.RecentSearches
import java.util.Locale
import java.security.MessageDigest
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import android.os.CancellationSignal
import android.location.LocationManager
import android.content.pm.PackageManager
import android.annotation.SuppressLint
import app.woodyard.data.DeviceLock
import app.woodyard.app.tr
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.GetCredentialRequest
import androidx.credentials.CustomCredential
import androidx.credentials.CredentialOption
import androidx.credentials.CredentialManager
import androidx.core.location.LocationManagerCompat
import androidx.compose.ui.platform.LocalResources
import androidx.compose.runtime.remember
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.biometric.BiometricManager
import androidx.biometric.AuthenticationResult
import androidx.biometric.AuthenticationRequest
import androidx.core.content.edit
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.widget.Toast
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.woodyard.R

/*
 * Android APIs stay in this `platform` package. Everything else in the app is plain Compose,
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
 * The file name stays `.jpg` for old photos; the bytes can be JPEG, PNG or WebP.
 */
object PhotoFiles {
    private var dir: File? = null

    fun init(context: Context) {
        dir = File(context.filesDir, "photos").apply { mkdirs() }
    }

    fun read(id: String): ByteArray? = dir?.let { File(it, "$id.jpg") }?.takeIf { it.exists() }?.readBytes()
    fun write(id: String, bytes: ByteArray) { dir?.let { File(it, "$id.jpg").writeBytes(bytes) } }
    /** Shared disk-first image loading for thumbnails and document exports. */
    suspend fun load(id: String, remote: suspend (String) -> ByteArray?): ByteArray? =
        withContext(Dispatchers.IO) {
            read(id)?.takeIf { it.isNotEmpty() }
                ?: remote(id)?.takeIf { it.isNotEmpty() }?.also { write(id, it) }
        }

    fun newId() = "ph_" + UUID.randomUUID().toString().replace("-", "").take(20)
}

/** JPEG, PNG or WebP bytes to a picture for Compose. */
fun decodePhoto(bytes: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

/**
 * Returns a function that opens the phone's own contact list; [onPicked] gets the chosen name and number.
 * The phone shares only that one contact, so no permission is asked.
 */
@Composable
fun useContactPicker(onPicked: (name: String, phone: String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val contact = result.data?.data ?: return@rememberLauncherForActivityResult
        context.contentResolver.query(contact, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
            if (it.moveToFirst()) picked(it.getString(0).orEmpty(), it.getString(1).orEmpty())
        }
    }
    return {
        try {
            launcher.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
        } catch (_: ActivityNotFoundException) {
            showToast(context, "This phone has no contacts app.")
        }
    }
}

/** A short message over the page, for something the phone itself could not do. */
fun showToast(context: Context, text: String) = Toast.makeText(context, tr(text), Toast.LENGTH_LONG).show()

/** Returns a function that opens the phone's share menu (WhatsApp, SMS...) with [text]. */
@Composable
fun useShareText(): (String) -> Unit {
    val context = LocalContext.current
    return { text ->
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null))
    }
}

/**
 * Google one tap. The returned function opens Google's account sheet at once and gives back an
 * ID token for Firebase Auth, or null if the person closed it.
 *
 * Order: accounts already used here are offered first; otherwise every Google account on the
 * phone; if Google offers none, the full "Sign in with Google" screen opens. Nobody is signed in
 * without tapping an account (no auto-select), so the sheet can be closed to use phone or email.
 * With [silent] it only offers the used-before accounts and never shows an error (used when Log
 * in opens). The web client id comes from `google-services.json`.
 */
@SuppressLint("DiscouragedApi")
@Composable
fun useGoogleIdToken(silent: Boolean = false): suspend () -> String? {
    val context = LocalContext.current
    val resources = LocalResources.current
    val clientId = remember(resources) {
        resources.getIdentifier("default_web_client_id", "string", context.packageName).takeIf { it != 0 }?.let(resources::getString)
            // The google-services plugin does not always generate default_web_client_id
            // (CI builds missed it, breaking Google sign-in). The web client id is public
            // client config, same value as in google-services.json.
            ?: "279778828871-22cm93s65fufjh22od39tiig2kbq4e6m.apps.googleusercontent.com"
    }
    return remember(context, clientId, silent) {
        suspend {
            val manager = CredentialManager.create(context)
            suspend fun ask(option: CredentialOption): String? {
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val credential = manager.getCredential(context, request).credential
                return if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) GoogleIdTokenCredential.createFrom(credential.data).idToken
                else throw IllegalStateException("Google sign-in did not work. Try again.")
            }
            fun oneTap(usedBefore: Boolean) = GetGoogleIdOption.Builder()
                .setServerClientId(clientId)
                .setFilterByAuthorizedAccounts(usedBefore)
                .setAutoSelectEnabled(false)
                .build()
            try {
                try {
                    ask(oneTap(usedBefore = true))
                } catch (e: NoCredentialException) {
                    if (silent) throw e
                    try {
                        ask(oneTap(usedBefore = false))
                    } catch (_: NoCredentialException) {
                        ask(GetSignInWithGoogleOption.Builder(clientId).build())
                    }
                }
            } catch (_: GetCredentialCancellationException) {
                null
            } catch (e: NoCredentialException) {
                if (silent) null else throw IllegalStateException("No Google account on this phone. Add one in the phone's Settings, then try again.")
            } catch (e: GetCredentialException) {
                if (silent) null else throw IllegalStateException("Google sign-in did not open: ${e.message ?: e.type}")
            }
        }
    }
}

/** The phone's PIN, kept as a salted SHA-256 hash in the app's private settings. */
class PrefsDeviceLock(context: Context) : DeviceLock {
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
        MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
}

/** Recent searches in the app's private settings, one line per search. */
class PrefsRecentSearches(context: Context) : RecentSearches {
    private val prefs = context.getSharedPreferences("woodyard-device", Context.MODE_PRIVATE)
    private fun owner(userId: String) = "search:$userId:"

    override fun read(userId: String, businessId: String) =
        prefs.getString(owner(userId) + businessId, null)?.lines()?.filter { it.isNotBlank() }.orEmpty()

    override fun write(userId: String, businessId: String, searches: List<String>) =
        prefs.edit { putString(owner(userId) + businessId, searches.joinToString("\n")) }

    override fun forget(userId: String) =
        prefs.edit { prefs.all.keys.filter { it.startsWith(owner(userId)) }.forEach(::remove) }
}

/**
 * Returns a function that shows the phone's fingerprint / face prompt, or null if the phone
 * has none set up. [onSuccess] runs only when the person is recognised.
 */
@Composable
fun useBiometricUnlock(onSuccess: () -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onSuccess)
    val launcher = rememberAuthenticationLauncher { result ->
        if (result is AuthenticationResult.Success) latest()
    }
    val available = BiometricManager.from(context)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    if (!available) return null
    return {
        launcher.launch(
            AuthenticationRequest.biometricRequest(
                "Unlock WoodYard", AuthenticationRequest.Biometric.Fallback.CustomOption("Use PIN"),
            ) { setMinStrength(AuthenticationRequest.Biometric.Strength.Class2) },
        )
    }
}

/** WhatsApp and WhatsApp Business. The manifest names them too, so the phone tells us whether they are installed. */
private val WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * What opens for a file: the chat of [whatsapp] (a number like 923001234567) with the file in it, or the share menu when
 * there is no number or no WhatsApp. With both WhatsApps on the phone ([installed]) it asks which one.
 */
internal fun shareIntent(send: Intent, title: String, whatsapp: String?, installed: List<String>): Intent {
    val chats = if (whatsapp == null) emptyList() else installed.map { Intent(send).setPackage(it).putExtra("jid", "$whatsapp@s.whatsapp.net") }
    return when (chats.size) {
        0 -> Intent.createChooser(send, title)
        1 -> chats.single()
        else -> Intent.createChooser(chats.first(), title).putExtra(Intent.EXTRA_INITIAL_INTENTS, chats.drop(1).toTypedArray())
    }
}

/**
 * Returns a function that saves the bytes as a file and hands it over (see [shareIntent]): to one person's
 * WhatsApp, or to the share menu (WhatsApp, Gmail, Drive, Files...) so it can be sent or kept.
 */
@Composable
fun useShareFile(): (name: String, mime: String, bytes: ByteArray, whatsapp: String?) -> Unit {
    val context = LocalContext.current
    return { name, mime, bytes, whatsapp ->
        val file = File(context.cacheDir, "exports").apply { mkdirs() }.let { File(it, name) }
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
        val send = Intent(Intent.ACTION_SEND).setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        val installed = WHATSAPP.filter { Intent(send).setPackage(it).resolveActivity(context.packageManager) != null }
        try {
            context.startActivity(shareIntent(send, name, whatsapp, installed))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(shareIntent(send, name, null, emptyList()))
        }
    }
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
        val lm = context.getSystemService(LocationManager::class.java)
        val granted = ContextCompatGranted(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ||
            ContextCompatGranted(context, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        if (lm == null || !granted) { latest(null); return }
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { lm.isProviderEnabled(it) } ?: run { latest(null); return }
        try {
            LocationManagerCompat.getCurrentLocation(
                lm, provider, null as CancellationSignal?, ContextCompat.getMainExecutor(context),
            ) { loc -> latest(loc?.let { "%.6f,%.6f".format(Locale.US, it.latitude, it.longitude) }) }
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
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
