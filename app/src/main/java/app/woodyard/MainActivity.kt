package app.woodyard

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.app.startRoute
import app.woodyard.data.firebase.FirebaseAuthRepository
import app.woodyard.data.firebase.FirestoreBusinessRepository
import app.woodyard.data.sample.SampleRepository

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val services = AppServices.get(applicationContext)
        setContent { WoodYardApp(services, start = startRoute(services.auth)) }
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
            Services(auth, FirestoreBusinessRepository(context, auth))
        } else {
            SampleRepository().let { Services(it, it) }
        }
}
