package app.woodyard.data.firebase

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.tasks.await

/** All business images use the same private, offline-capable Firestore photo collection. */
internal suspend fun readBusinessPhoto(business: DocumentReference, id: String): ByteArray? =
    business.collection("photos").document(id).get().await().getBlob("data")?.toBytes()

internal fun WriteBatch.putBusinessPhoto(business: DocumentReference, id: String, bytes: ByteArray) {
    set(business.collection("photos").document(id), mapOf(
        "data" to Blob.fromBytes(bytes),
        "createdAt" to FieldValue.serverTimestamp(),
    ))
}
