package com.example.data.remote

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object FirestoreOfflineHelper {
    private const val DISK_CACHE_BYTES = 100L * 1024L * 1024L // 100 MB offline cache

    fun configurePersistentCache(db: FirebaseFirestore) {
        runCatching {
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(
                    PersistentCacheSettings.newBuilder()
                        .setSizeBytes(DISK_CACHE_BYTES)
                        .build()
                )
                .build()
            db.firestoreSettings = settings
        }
    }

    /**
     * Awaits a Firestore write task when online (with a short network timeout safeguard),
     * or returns immediately after local persistent cache enqueue when offline so UI never hangs.
     */
    suspend fun <T> Task<T>.awaitOfflineSafe(isOnline: () -> Boolean) {
        if (isOnline()) {
            withTimeoutOrNull(4500L) {
                this@awaitOfflineSafe.await()
            }
        } else {
            // Firestore already persisted to the local write queue synchronously; give a tiny tick
            withTimeoutOrNull(150L) {
                this@awaitOfflineSafe.await()
            }
        }
    }

    /**
     * Awaits a Firestore write task and returns true if the server confirmed the write within
     * [timeoutMs], or false if offline / timed out while queued in Firestore's local cache.
     * Any real server rejection (e.g. PERMISSION_DENIED, INVALID_ARGUMENT) is thrown immediately.
     */
    suspend fun <T> Task<T>.awaitServerConfirmed(
        isOnline: () -> Boolean,
        timeoutMs: Long = 6500L
    ): Boolean {
        if (!isOnline()) {
            withTimeoutOrNull(150L) {
                this@awaitServerConfirmed.await()
            }
            return false
        }
        var confirmed = false
        withTimeoutOrNull(timeoutMs) {
            this@awaitServerConfirmed.await()
            confirmed = true
        }
        return confirmed
    }
}
