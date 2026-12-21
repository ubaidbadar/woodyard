package app.woodyard.data

import app.woodyard.data.model.Role
import app.woodyard.data.model.Business
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull

/** A sawdust yard is one business: a login owns at most one. It may still work as staff in others. */
internal const val ONE_BUSINESS = "You already have a business."

internal fun List<Business>.hasOwnBusiness() = any { it.role == Role.Owner }

/** A missing profile and an empty local cache are not proof of an empty account. */
internal fun <T> businessSnapshot(uid: String, profileUid: String?, cached: Boolean, rows: List<T>): List<T>? =
    rows.takeIf { uid == profileUid && (!cached || it.isNotEmpty()) }

/** The source is a replaying profile state. Only the initial read has a deadline. */
internal fun <T> Flow<List<T>?>.readyBusinesses(timeoutMillis: Long = 15_000): Flow<List<T>> = flow {
    val ready = this@readyBusinesses.filterNotNull()
    val first = withTimeoutOrNull(timeoutMillis) { ready.first() }
        ?: throw UserError("Could not load businesses. Try again.")
    emit(first)
    emitAll(ready)
}.distinctUntilChanged()
