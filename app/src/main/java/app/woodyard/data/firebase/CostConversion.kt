package app.woodyard.data.firebase

import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.blendAverage
import app.woodyard.util.Fmt
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * Before 26 December 2026 the average cost of a warehouse held only the sawdust, not the labour and rickshaw paid to bring it
 * in, and it stayed wrong when a stock in was cancelled. This counts it again from the entries, once, on the owner's phone.
 * The web does the same (data/convert.ts), so it does not matter which of the two comes first.
 */
@Suppress("UNCHECKED_CAST")
internal suspend fun convertCosts(bid: String) {
    val business = Paths.business(bid)
    // From the server: on a new phone the saved copy may hold only some of the entries.
    val warehouses = business.collection("warehouses").get(Source.SERVER).await().documents
    val entries = business.collection("entries").orderBy("createdAt").get(Source.SERVER).await().documents
        .filter { it.getString("status") != EntryStatus.Cancelled.name && it.get("effects.stock") is Map<*, *> }
        .map { it to (it.get("effects.stock") as Map<String, Number>).mapValues { (_, kg) -> kg.toDouble() } }
    class Stock(var kg: Double, var average: Double = 0.0)
    val stock = warehouses.associate { w -> w.id to Stock((w.getDouble("stockKg") ?: 0.0) - entries.sumOf { it.second[w.id] ?: 0.0 }) }
    val updates = mutableListOf<Pair<DocumentReference, Map<String, Any?>>>()
    entries.forEach { (entry, moved) ->
        val kind = entry.getString("kind")
        val amount = (entry.getLong("amount") ?: 0).toDouble()
        val cost = mutableMapOf<String, Double>()
        moved.entries.sortedBy { it.value }.forEach { (id, kg) ->
            val now = stock[id] ?: return@forEach
            when {
                kg < 0 -> cost[id] = kg / Fmt.KG_PER_MUNN * now.average
                kind == EntryKind.StockIn.name ->
                    cost[id] = -amount + (entry.get("effects.people") as? Map<String, Map<String, Any?>>).orEmpty().values.sumOf { (it["wagesEarned"] as? Number)?.toDouble() ?: 0.0 }
                // Moved here: what it was worth there, and what the move cost.
                kind == EntryKind.Move.name -> cost[id] = (cost.values.firstOrNull()?.let { -it }?.takeIf { it > 0 } ?: (kg / Fmt.KG_PER_MUNN * now.average)) - amount
            }
            if (kg > 0) now.average = blendAverage(now.kg, now.average, kg, cost[id] ?: 0.0)
            now.kg += kg
        }
        if (kind != EntryKind.Correction.name && cost.isNotEmpty()) updates += entry.reference to mapOf("effects.cost" to cost)
    }
    warehouses.forEach { w ->
        val average = stock.getValue(w.id).average.takeIf { it > 0 } ?: w.getDouble("avgCostPerMunn") ?: 0.0
        updates += w.reference to mapOf("avgCostPerMunn" to average, "fullCost" to true)
    }
    updates.chunked(PER_BATCH).forEach { some ->
        val batch = Fire.db.batch()
        some.forEach { (ref, data) -> batch.update(ref, data) }
        batch.commit().await()
    }
}
