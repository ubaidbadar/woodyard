package app.woodyard.platform

import android.net.Uri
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

/** Returns a function that opens the photo picker; [onPicked] gets the photo's uri as text. */
@Composable
fun usePhotoPicker(onPicked: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) onPicked(uri.toString())
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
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
 * Returns a function that opens the phone's Google account picker (Credential Manager) and gives
 * back a Google ID token for Firebase Auth, or null if the person closed the picker.
 * The web client id comes from `google-services.json` (string `default_web_client_id`).
 */
@android.annotation.SuppressLint("DiscouragedApi")
@Composable
fun useGoogleIdToken(): suspend () -> String? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    return androidx.compose.runtime.remember(context, resources) {
        suspend {
            val res = resources.getIdentifier("default_web_client_id", "string", context.packageName)
            if (res == 0) throw IllegalStateException("Google sign-in is not set up yet (add google-services.json).")
            val option = com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(resources.getString(res)).build()
            val request = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build()
            try {
                val credential = androidx.credentials.CredentialManager.create(context).getCredential(context, request).credential
                if (credential is androidx.credentials.CustomCredential &&
                    credential.type == com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(credential.data).idToken
                else throw IllegalStateException("Google sign-in did not work. Try again.")
            } catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) {
                null
            }
        }
    }
}

/** Returns a function that copies [text] to the phone's clipboard. */
@Composable
fun useCopyText(): (String) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    return { text ->
        context.getSystemService(android.content.ClipboardManager::class.java)
            ?.setPrimaryClip(android.content.ClipData.newPlainText("WoodYard", text))
    }
}
