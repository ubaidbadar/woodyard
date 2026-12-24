package app.woodyard

import app.woodyard.platform.PrefsRecentSearches
import android.graphics.Color
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import app.woodyard.ui.theme.AppTheme
import app.woodyard.ui.theme.ThemeMode
import app.woodyard.ui.theme.isAppDark
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.app.startRoute
import app.woodyard.navigation.Route
import app.woodyard.platform.PdfFonts
import app.woodyard.platform.PhotoFiles
import app.woodyard.platform.PrefsDeviceLock
import app.woodyard.data.firebase.FirebaseAuthRepository
import app.woodyard.data.firebase.FirestoreBusinessRepository
import app.woodyard.data.sample.SampleRepository

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PhotoFiles.init(applicationContext)
        PdfFonts.init(applicationContext)
        val services = AppServices.get(applicationContext)
        // Firebase account deletion/disablement is not always an immediate AuthState event.
        // Validate on foreground and periodically while visible; never treat offline as logout.
        (services.auth as? FirebaseAuthRepository)?.let { auth ->
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        auth.validateSession()
                        delay(60_000)
                    }
                }
            }
        }
        val start = resetCode(intent)?.let { Route.ResetPassword(it) } ?: startRoute(services)
        val prefs = getSharedPreferences("woodyard-device", MODE_PRIVATE)
        AppTheme.mode = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.System
        setContent {
            val dark = isAppDark()
            // Light or dark status/navigation bar icons to match the app.
            val greenTop = AppTheme.greenTops > 0
            LaunchedEffect(dark, greenTop) {
                fun bars(light: Boolean) =
                    SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { light }
                enableEdgeToEdge(bars(dark || greenTop), bars(dark))
            }
            // Remember the Settings choice for next time.
            LaunchedEffect(Unit) { snapshotFlow { AppTheme.mode }.collect { prefs.edit { putString("theme", it.name) } } }
            WoodYardApp(services, start = start)
        }
    }

    /** The one-time code from a Firebase password reset link, if the app was opened by one. */
    private fun resetCode(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        return uri.getQueryParameter("oobCode")?.takeIf { uri.getQueryParameter("mode") == "resetPassword" }
    }

    override fun onDestroy() {
        if (isFinishing) (AppServices.get(applicationContext).auth as? FirebaseAuthRepository)?.onAppClosed()
        super.onDestroy()
    }
}

/**
 * One set of data sources for the whole app (kept when the screen rotates).
 * With `google-services.json` it uses Firebase; without it, sample data, so the app always runs.
 */
object AppServices {
    @Volatile private var instance: Services? = null

    fun get(context: Context): Services = instance ?: synchronized(this) {
        instance ?: create(context.applicationContext).also { instance = it }
    }

    private fun create(context: Context): Services =
        if (BuildConfig.USE_FIREBASE) {
            val auth = FirebaseAuthRepository(context)
            Services(auth, FirestoreBusinessRepository(context, auth), PrefsDeviceLock(context), PrefsRecentSearches(context))
        } else {
            SampleRepository().let { Services(it, it, PrefsDeviceLock(context), PrefsRecentSearches(context)) }
        }
}
