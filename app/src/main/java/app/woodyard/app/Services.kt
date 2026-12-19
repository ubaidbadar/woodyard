package app.woodyard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import app.woodyard.data.AuthRepository
import app.woodyard.data.BusinessRepository

/** The data sources the screens use. Swap the sample ones for Firebase ones in [MainActivity]. */
class Services(val auth: AuthRepository, val data: BusinessRepository)

val LocalServices = staticCompositionLocalOf<Services> { error("No Services provided") }

/** `val repo = useRepo()` inside any screen. */
@Composable
@ReadOnlyComposable
fun useRepo(): BusinessRepository = LocalServices.current.data

@Composable
@ReadOnlyComposable
fun useAuth(): AuthRepository = LocalServices.current.auth
