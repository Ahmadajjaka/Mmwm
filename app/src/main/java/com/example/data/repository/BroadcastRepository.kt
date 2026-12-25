package com.example.data.repository

import android.content.Context
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class BroadcastSeverity(val labelAr: String) {
    INFO("معلومة"),
    WARNING("تنبيه"),
    IMPORTANT("هام جداً");

    companion object {
        fun fromRaw(raw: String?): BroadcastSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INFO
    }
}

data class AppBroadcast(
    val id: String,
    val title: String,
    val message: String,
    val severity: BroadcastSeverity = BroadcastSeverity.INFO,
    val createdAtMillis: Long? = null,
    val createdBy: String = ""
)

@Singleton
class BroadcastRepository @Inject constructor(
    private val db: FirebaseFirestore,
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _dismissedIds = MutableStateFlow<Set<String>>(loadDismissedIds())
    val dismissedIds: StateFlow<Set<String>> = _dismissedIds.asStateFlow()

    fun observeBroadcasts(limit: Long = 20L): Flow<List<AppBroadcast>> = callbackFlow {
        val registration = db.collection(COLLECTION_BROADCASTS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    val title = doc.getString("title")?.trim().orEmpty()
                    val message = doc.getString("message")?.trim().orEmpty()
                    if (title.isEmpty() || message.isEmpty()) return@mapNotNull null
                    AppBroadcast(
                        id = doc.id,
                        title = title,
                        message = message,
                        severity = BroadcastSeverity.fromRaw(doc.getString("severity")),
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
                        createdBy = doc.getString("createdBy").orEmpty()
                    )
                }.orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    fun dismissBroadcast(broadcastId: String) {
        if (broadcastId.isBlank()) return
        val updated = (_dismissedIds.value + broadcastId).take(100).toSet()
        _dismissedIds.value = updated
        prefs.edit().putStringSet(KEY_DISMISSED_IDS, updated).apply()
    }

    fun markAllBroadcastsSeen(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val updated = (_dismissedIds.value + ids).toList().takeLast(100).toSet()
        _dismissedIds.value = updated
        prefs.edit().putStringSet(KEY_DISMISSED_IDS, updated).apply()
    }

    suspend fun publishBroadcast(
        title: String,
        message: String,
        severity: BroadcastSeverity,
        actorEmail: String
    ): Result<AppBroadcast> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title.trim()
            val cleanMsg = message.trim()
            require(cleanTitle.length in 2..120) { "عنوان الإشعار يجب أن يكون بين حرفين و120 حرفاً" }
            require(cleanMsg.length in 2..600) { "نص الإشعار يجب أن يكون بين حرفين و600 حرف" }
            require(actorEmail.isNotBlank()) { "يلزم توثيق حساب المالك أولاً" }

            val docId = "bc_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
            val payload = mapOf(
                "title" to cleanTitle,
                "message" to cleanMsg,
                "severity" to severity.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "createdBy" to actorEmail
            )
            db.collection(COLLECTION_BROADCASTS).document(docId).set(payload).await()
            AppBroadcast(
                id = docId,
                title = cleanTitle,
                message = cleanMsg,
                severity = severity,
                createdAtMillis = System.currentTimeMillis(),
                createdBy = actorEmail
            )
        }
    }

    suspend fun deleteBroadcast(broadcastId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(broadcastId.isNotBlank()) { "معرّف الإشعار غير صالح" }
            db.collection(COLLECTION_BROADCASTS).document(broadcastId).delete().await()
            Unit
        }
    }

    private fun loadDismissedIds(): Set<String> =
        prefs.getStringSet(KEY_DISMISSED_IDS, emptySet())?.toSet().orEmpty()

    companion object {
        const val COLLECTION_BROADCASTS = "app_broadcasts"
        private const val PREFS_NAME = "mamo_broadcast_prefs"
        private const val KEY_DISMISSED_IDS = "dismissed_ids"
    }
}
