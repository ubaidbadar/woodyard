package app.woodyard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import app.woodyard.data.inCities
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.Role
import app.woodyard.data.useLive

/**
 * What the person using the phone may see and do in the open business: the owner everything,
 * staff what their switches say (Settings › Staff). Screens hide a button with [can] and a
 * number with [money]. Firestore rules check the same names, so hiding is not the only guard.
 */
@Immutable
data class Access(
    val role: Role,
    val permissions: Set<Permission>,
    /** Cities whose people and workshops they see; empty = all. */
    val cities: List<String> = emptyList(),
) {
    fun can(p: Permission) = role == Role.Owner || p in permissions

    /** People and workshops in their cities only. */
    fun visible(list: List<Person>): List<Person> = if (role == Role.Owner) list else list.inCities(cities)

    companion object {
        val Owner = Access(Role.Owner, Permission.entries.toSet())
    }
}

val LocalAccess = compositionLocalOf { Access.Owner }

/** Reads the open business's role and this login's staff document once, for the whole app. */
@Composable
fun ProvideAccess(content: @Composable () -> Unit) {
    val auth = useAuth()
    val repo = useRepo()
    val business = useLive { auth.business }.data
    val access = when {
        business == null || business.role == Role.Owner -> Access.Owner
        else -> {
            val me = useLive(business.id) { repo.staff() }.data?.firstOrNull { it.isYou }
            Access(business.role, me?.permissions ?: Permission.defaultsFor(business.role), me?.cities.orEmpty())
        }
    }
    CompositionLocalProvider(LocalAccess provides access, content = content)
}

@Composable
fun can(p: Permission): Boolean = LocalAccess.current.can(p)

/** [text] when they may see this money, otherwise dots (the design's "hidden" number). */
@Composable
fun money(p: Permission, text: String): String = if (can(p)) text else HIDDEN

const val HIDDEN = "Rs ••••"
