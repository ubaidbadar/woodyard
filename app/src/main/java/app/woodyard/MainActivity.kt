package app.woodyard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.app.startRoute
import app.woodyard.navigation.Route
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
        val services = AppServices.get(applicationContext)
        val start = resetCode(intent)?.let { Route.ResetPassword(it) } ?: startRoute(services)
        setContent { WoodYardApp(services, start = start) }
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
            Services(auth, FirestoreBusinessRepository(context, auth), PrefsDeviceLock(context))
        } else {
            SampleRepository().let { Services(it, it, PrefsDeviceLock(context)) }
        }
}
