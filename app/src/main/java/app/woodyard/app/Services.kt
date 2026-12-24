package app.woodyard.app

import app.woodyard.data.MemoryRecentSearches
import app.woodyard.data.RecentSearches
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import app.woodyard.data.AuthRepository
import app.woodyard.data.BusinessRepository
import app.woodyard.data.DeviceLock
import app.woodyard.data.MemoryDeviceLock

/** The data sources the screens use. Swap the sample ones for Firebase ones in [MainActivity]. */
class Services(
    val auth: AuthRepository,
    val data: BusinessRepository,
    val lock: DeviceLock = MemoryDeviceLock(),
    val searches: RecentSearches = MemoryRecentSearches(),
)

val LocalServices = staticCompositionLocalOf<Services> { error("No Services provided") }

/** `val repo = useRepo()` inside any screen. */
@Composable
@ReadOnlyComposable
fun useRepo(): BusinessRepository = LocalServices.current.data

@Composable
@ReadOnlyComposable
fun useLock(): DeviceLock = LocalServices.current.lock

@Composable
@ReadOnlyComposable
fun useSearches(): RecentSearches = LocalServices.current.searches

@Composable
@ReadOnlyComposable
fun useAuth(): AuthRepository = LocalServices.current.auth
