package app.woodyard.data.firebase

import app.woodyard.data.Names
import app.woodyard.data.completeCity
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await

/** Firestore takes 500 writes at once. */
internal const val PER_BATCH = 400
private const val BY_CITY = "byCity."
private const val OTHER = "Other"

/**
 * Before December 2026 records held a city's name; now they hold its id. This changes the old ones, once, on the owner's
 * phone. The web does the same (data/convert.ts), so new cities get an id made from their name and it does not matter which
 * of the two comes first, or if both run.
 */
internal suspend fun convertCities(bid: String, uid: String) {
    val business = Paths.business(bid)
    suspend fun all(name: String): List<DocumentSnapshot> = business.collection(name).get().await().documents
    val known = mutableMapOf<String, Names>()
    val created = mutableListOf<Pair<DocumentReference, Map<String, Any?>>>()
    val updates = mutableListOf<Pair<DocumentReference, Map<String, Any?>>>()

    // Well-known cities get their other name too.
    all("cities").forEach { doc ->
        val old = doc.getString("name").orEmpty()
        val names = if (doc.contains("urdu")) Names(old, doc.getString("urdu").orEmpty()) else completeCity(Names.of(old))
        known[doc.id] = names
        if (!doc.contains("urdu")) updates += doc.reference to names.fields()
    }

    /** The id of a city written as a name; "" stays "". */
    fun idOf(text: String): String {
        val names = Names.of(text)
        if (names.isBlank) return ""
        known.entries.firstOrNull { it.value.sameAs(names) }?.let { return it.key }
        val id = "c-" + Names.fold(text).replace(Regex("[^\\p{L}\\p{N}]+"), "-")
        val complete = completeCity(names)
        known[id] = complete
        created += business.collection("cities").document(id) to
            complete.fields() + mapOf("hidden" to false, "createdAt" to FieldValue.serverTimestamp())
        return id
    }

    val home = business.get().await()
    (listOf(home) + all("people") + all("workshops") + all("warehouses")).forEach { doc ->
        val saved = doc.getString("cityId").orEmpty()
        // Saved by someone on the staff before this ran: their form had only the name to give.
        if (!doc.contains("city") && (saved.isEmpty() || saved in known)) return@forEach
        val id = if (saved in known) saved else idOf(saved.ifEmpty { doc.getString("city").orEmpty() })
        updates += doc.reference to mapOf("cityId" to id, "city" to FieldValue.delete())
    }
    all("staff").forEach { doc ->
        val chosen = (doc.get("cities") as? List<*>).orEmpty().filterIsInstance<String>()
        val old = chosen.any { it !in known }
        if (!old && !doc.contains("warehouses")) return@forEach
        updates += doc.reference to buildMap {
            if (old) put("cities", chosen.map { if (it in known) it else idOf(it) })
            put("warehouses", FieldValue.delete())
        }
    }
    // Munn bought per city: in the month's totals, and in each entry, which takes its part back when it is cancelled.
    fun counted(key: String) = if (key == OTHER || key in known) key else idOf(key)
    all("months").forEach { doc ->
        val byCity = (doc.get("byCity") as? Map<*, *>).orEmpty().entries.associate { (k, v) -> "$k" to ((v as? Number)?.toDouble() ?: 0.0) }
        if (byCity.keys.all { it == OTHER || it in known }) return@forEach
        updates += doc.reference to mapOf("byCity" to byCity.entries.groupBy({ counted(it.key) }, { it.value }).mapValues { it.value.sum() })
    }
    business.collection("entries").whereEqualTo("kind", "StockIn").get().await().documents.forEach { doc ->
        val effects = doc.get("effects") as? Map<*, *> ?: return@forEach
        val month = effects["month"] as? Map<*, *> ?: return@forEach
        fun old(key: Any?) = "$key".startsWith(BY_CITY) && "$key".removePrefix(BY_CITY).let { it != OTHER && it !in known }
        if (month.keys.none(::old)) return@forEach
        val next = month.entries.associate { (k, v) -> (if (old(k)) BY_CITY + idOf("$k".removePrefix(BY_CITY)) else "$k") to v }
        updates += doc.reference to mapOf("effects" to effects.entries.associate { (k, v) -> "$k" to if (k == "month") next else v })
    }
    if (uid.isNotEmpty() && home.contains("city")) {
        // First, so a lost connection cannot leave it out: the app chooses this city in every new form.
        updates.add(0, Paths.user(uid) to mapOf(
            "businesses.$bid.cityId" to home.getString("cityId").orEmpty().ifEmpty { idOf(home.getString("city").orEmpty()) },
            // It was "Owner · Lahore".
            "businesses.$bid.detail" to "",
        ))
    }

    // New cities go first: nothing may point at a city that is not there yet.
    created.chunked(PER_BATCH).forEach { part ->
        val batch = Fire.db.batch()
        part.forEach { (ref, data) -> batch.set(ref, data) }
        batch.commit().await()
    }
    updates.chunked(PER_BATCH).forEach { part ->
        val batch = Fire.db.batch()
        part.forEach { (ref, data) -> batch.update(ref, data) }
        batch.commit().await()
    }
}
