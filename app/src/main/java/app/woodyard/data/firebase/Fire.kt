package app.woodyard.data.firebase

import kotlinx.coroutines.tasks.await
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * The only place that creates Firebase objects. Firestore keeps a copy of everything on the
 * phone (persistent cache), so screens open instantly, work with no internet, and writes made
 * offline are sent later by themselves.
 */
internal object Fire {
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().setSizeBytes(CACHE_BYTES).build())
                .build()
            // Lets offline queries on the cache use indexes, so big lists stay fast without internet.
            persistentCacheIndexManager?.enableIndexAutoCreation()
        }
    }

    private const val CACHE_BYTES = 200L * 1024 * 1024
}

/** Firestore takes 500 writes at once. */
internal const val PER_BATCH = 400

/** Writes them all, part after part: the next one only when the one before is saved. */
internal suspend fun <T> List<T>.inBatches(write: WriteBatch.(T) -> Unit) = chunked(PER_BATCH).forEach { part ->
    val batch = Fire.db.batch()
    part.forEach { batch.write(it) }
    batch.commit().await()
}

/**
 * Firestore layout. Every business is its own workspace, so a business can later be sold as
 * a separate SaaS account and security rules only need "is this user in this business".
 *
 * ```
 * users/{uid}                         name, login, pendingEmail, businesses{bid: {name, role}}
 * logins/{phoneAuthEmail}             uid, authEmail (a phone that added an email; get only)
 * businesses/{bid}                    name, ownerUid, kgPerMunn, cash, entryCount, photoCount, settings{}
 *   staff/{uid}                       name, login, role, warehouseIds[], permissions[]
 *   cities/{id}                       name, urdu, nameLower, hidden
 *   people/{id}, workshops/{id}       name, urdu, type, cityId ... balance, advanceGiven ... (running totals)
 *     lines/{id}                      one ledger line: title, change, measure, createdAt
 *   warehouses/{id}                   name, cityId, stockKg (running), avgCostPerMunn
 *   entries/{id}                      day book: kind, day "2026-12-19", month "2026-12", amount, effects{}
 *   trucks/{id}                       number, drops[], costs, step
 *   lots/{entry}_{n}                  whose sawdust a stock in left in a warehouse: partnerId, percent, kg (left), cost (of it)
 *   months/{yyyy-MM}                  counters for Reports: sales, profit, byCity{}, topBuyers{}...
 *   days/{yyyy-MM-dd}                 cash counters for the Day book: moneyIn, moneyOut
 *   warehouseMonths/{wid}_{yyyy-MM}   inKg, outKg, costs
 *   reminders/{id}, expenseTypes/{id}, units/{id}, changes/{id}
 * ```
 *
 * Totals are kept with `FieldValue.increment` in the same batch as the entry, so screens read
 * one small document instead of adding up hundreds of entries (fewer reads, lower cost).
 */
internal object Paths {
    fun user(uid: String) = Fire.db.collection("users").document(uid)
    fun login(phoneAuthEmail: String) = Fire.db.collection("logins").document(phoneAuthEmail)
    fun business(bid: String) = Fire.db.collection("businesses").document(bid)
}

/** A live query as a Flow. */
internal fun Query.live(metadata: Boolean = false): Flow<QuerySnapshot> = listen { addSnapshotListener(changes(metadata), it) }

/** A live document as a Flow. */
internal fun DocumentReference.live(metadata: Boolean = false): Flow<DocumentSnapshot> = listen { addSnapshotListener(changes(metadata), it) }

private fun changes(metadata: Boolean) = if (metadata) MetadataChanges.INCLUDE else MetadataChanges.EXCLUDE

/** The listener is removed when nobody collects any more. */
private fun <T : Any> listen(add: (EventListener<T>) -> ListenerRegistration): Flow<T> = callbackFlow {
    val registration = add(EventListener { snap, error ->
        if (error != null) close(error) else if (snap != null) trySend(snap)
    })
    awaitClose { registration.remove() }
}
