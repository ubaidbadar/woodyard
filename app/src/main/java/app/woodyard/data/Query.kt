package app.woodyard.data

import app.woodyard.data.model.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll

/** Result of a fetch: the same `{ loading, error, data }` shape as a React data hook. */
@Immutable
data class Query<T>(
    val loading: Boolean = true,
    val error: String? = null,
    val data: T? = null,
    val refetch: () -> Unit = {},
)

/**
 * Hook 1: fetch once. Runs [fetch] when the composable mounts and again when any [keys] change.
 * Use it for one-off reads (a report, a search).
 *
 * ```
 * val (loading, error, report) = useQuery(month) { repo.monthReport(month) }
 * ```
 */
@Composable
fun <T> useQuery(vararg keys: Any?, fetch: suspend () -> T): Query<T> {
    var state by remember(*keys) { mutableStateOf(Query<T>()) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(*keys, tick) {
        state = state.copy(loading = true, error = null)
        state = try {
            Query(loading = false, data = fetch())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Query(loading = false, error = e.message ?: "Could not load")
        }
    }
    return remember(state) { state.copy(refetch = { tick++ }) }
}

/**
 * Hook 2: live data. Subscribes to [subscribe] (a Firestore snapshot listener, as a Flow)
 * and updates every time the data changes, also while offline.
 *
 * ```
 * val (loading, error, warehouses) = useLive { repo.warehouses() }
 * ```
 */
@Composable
fun <T> useLive(vararg keys: Any?, subscribe: () -> Flow<T>): Query<T> {
    return useLiveState(*keys, subscribe = subscribe).value
}

/** Share a listener without subscribing its parent composable to every emission. */
@Composable
internal fun <T> useLiveState(vararg keys: Any?, subscribe: () -> Flow<T>): State<Query<T>> {
    var tick by remember { mutableIntStateOf(0) }
    val retry = remember { { tick += 1 } }
    val state = remember(*keys, tick) { mutableStateOf(Query<T>(refetch = retry)) }
    LaunchedEffect(*keys, tick) {
        flow { emitAll(subscribe()) }
            .catch { e -> state.value = state.value.copy(loading = false, error = e.message ?: "Could not load") }
            .collect { state.value = Query(loading = false, data = it, refetch = retry) }
    }
    return state
}

/** Everyone by id, worked out once for the same list; nobody while they load. */
@Composable
internal fun rememberById(people: List<Person>?): Map<String, Person> = remember(people) { people.orEmpty().associateBy { it.id } }
