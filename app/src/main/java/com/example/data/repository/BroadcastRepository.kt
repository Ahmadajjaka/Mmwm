package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.core.notifications.LocalAlertNotifier
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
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
import java.util.concurrent.TimeUnit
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

    private val notifiedLock = Any()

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

    /**
     * One-shot fetch strictly from the server for background WorkManager polling.
     */
    suspend fun fetchLatestBroadcastsOnce(limit: Long = 10L): List<AppBroadcast> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = db.collection(COLLECTION_BROADCASTS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .get(Source.SERVER)
                .await()
            snapshot.documents.mapNotNull { doc ->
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
            }
        }.getOrDefault(emptyList())
    }

    fun getNotifiedIds(): Set<String> = synchronized(notifiedLock) {
        prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet())?.toSet().orEmpty()
    }

    fun markBroadcastsNotified(ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(notifiedLock) {
            val current = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
            current.addAll(ids)
            val trimmed = current.toList().takeLast(MAX_TRACKED_IDS).toSet()
            prefs.edit()
                .putStringSet(KEY_NOTIFIED_IDS, trimmed)
                .putBoolean(KEY_NOTIFIED_SEEDED, true)
                .apply()
        }
    }

    /**
     * Deduplicates and posts real Android system notifications for unseen owner broadcasts.
     * On first run, notifies at most the single newest recent broadcast (<= 7 days) so
     * fresh installs are not flooded with historical announcements.
     */
    fun processAndNotifyNewBroadcasts(
        notifier: LocalAlertNotifier,
        fetched: List<AppBroadcast>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int = synchronized(notifiedLock) {
        processAndNotifyNewBroadcastsWithPrefs(prefs, notifier, fetched, nowMillis)
    }

    fun dismissBroadcast(broadcastId: String) {
        if (broadcastId.isBlank()) return
        val updated = (_dismissedIds.value + broadcastId).take(MAX_TRACKED_IDS).toSet()
        _dismissedIds.value = updated
        prefs.edit().putStringSet(KEY_DISMISSED_IDS, updated).apply()
    }

    fun markAllBroadcastsSeen(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val updated = (_dismissedIds.value + ids).toList().takeLast(MAX_TRACKED_IDS).toSet()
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
            // Avoid buzzing the owner's own device for the announcement they just sent
            markBroadcastsNotified(listOf(docId))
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
        internal fun processAndNotifyNewBroadcastsWithPrefs(
            prefs: SharedPreferences,
            notifier: LocalAlertNotifier,
            fetched: List<AppBroadcast>,
            nowMillis: Long = System.currentTimeMillis()
        ): Int {
            if (fetched.isEmpty()) return 0
            val seeded = prefs.getBoolean(KEY_NOTIFIED_SEEDED, false)
            val alreadyNotified = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet())?.toSet().orEmpty()
            val unseen = fetched.filter { it.id !in alreadyNotified }
            if (unseen.isEmpty()) {
                if (!seeded) {
                    prefs.edit().putBoolean(KEY_NOTIFIED_SEEDED, true).apply()
                }
                return 0
            }
            val recentCutoff = nowMillis - TimeUnit.DAYS.toMillis(7)
            val toNotify = if (!seeded) {
                unseen.firstOrNull { (it.createdAtMillis ?: nowMillis) >= recentCutoff }?.let(::listOf).orEmpty()
            } else {
                unseen.take(MAX_NOTIFY_PER_BATCH)
            }
            val merged = (alreadyNotified + fetched.map { it.id }).toList().takeLast(MAX_TRACKED_IDS).toSet()
            prefs.edit()
                .putStringSet(KEY_NOTIFIED_IDS, merged)
                .putBoolean(KEY_NOTIFIED_SEEDED, true)
                .apply()

            toNotify.asReversed().forEach { bc ->
                notifier.notifyOwnerBroadcast(
                    broadcastId = bc.id,
                    title = bc.title,
                    message = bc.message,
                    isImportant = bc.severity != BroadcastSeverity.INFO
                )
            }
            return toNotify.size
        }

        const val COLLECTION_BROADCASTS = "app_broadcasts"
        internal const val PREFS_NAME = "mamo_broadcast_prefs"
        internal const val KEY_NOTIFIED_IDS = "notified_ids"
        private const val KEY_DISMISSED_IDS = "dismissed_ids"
        private const val KEY_NOTIFIED_SEEDED = "notified_seeded"
        private const val MAX_TRACKED_IDS = 120
        private const val MAX_NOTIFY_PER_BATCH = 3
    }
}
