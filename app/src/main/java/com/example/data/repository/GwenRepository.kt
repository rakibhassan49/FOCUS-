package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.R
import com.example.data.model.GwenAdminChatMessage
import com.example.data.model.GwenAuditLog
import com.example.data.model.GwenDailyRun
import com.example.data.model.GwenFeedbackEntry
import com.example.data.model.GwenSystemState
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.data.remote.FirestoreOfflineHelper
import com.example.domain.gwen.GeminiQuotaCalibrator
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.gwen.GwenIqEvaluator
import com.example.domain.gwen.GwenLexiconAndFileStore
import com.example.domain.time.BangladeshTime
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * গোয়েন ও জেমিনি শিক্ষক-শিক্ষার্থী সিস্টেমের লোকাল-ফার্স্ট ও ফায়ারস্টোর সিঙ্ক ডেটা রিপোজিটরি।
 * প্রতিটি ফোনেই লোকাল SharedPreferences ও রিয়েল-টাইম ফ্লো-তে ডাটা সংরক্ষিত হয় যাতে ইন্টারনেট বা
 * ক্লাউড পারমিশন ছাড়াই সব ফিচার ফোনে কাজ করে, এবং অনলাইন থাকলে ফায়ারস্টোরেও সিঙ্ক হয়।
 */
class GwenRepository(context: Context) {

    private val appContext = context.applicationContext
    private val store: LocalGwenStore by lazy { LocalGwenStore.getInstance(appContext) }

    private val db: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId).also {
                FirestoreOfflineHelper.configurePersistentCache(it)
            }
        }.getOrNull()
    }

    private fun sanitizeDocId(raw: String, prefix: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "${prefix}_${UUID.randomUUID().toString().take(8)}" }
    }

    private suspend fun ensureAdminAndWrite(block: suspend (FirebaseFirestore) -> Unit): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val authUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            ?: return Result.failure(SecurityException("অ্যাডমিন অ্যাকাউন্টে লগইন নেই। পুনরায় সাইন-ইন করে চেষ্টা করুন।"))
        return runCatching {
            if (authUser.email.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) {
                runCatching {
                    firestore.collection("admins").document(authUser.uid).set(
                        mapOf(
                            "uid" to authUser.uid,
                            "email" to (authUser.email ?: UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL),
                            "createdAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }
            try {
                block(firestore)
            } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    runCatching { authUser.getIdToken(true).await() }
                    block(firestore)
                } else {
                    throw e
                }
            }
            Unit
        }
    }

    private fun buildTemplatePayload(tpl: GwenTemplate, cleanId: String, dateBdt: String): Map<String, Any> {
        val safeKind = tpl.kind.trim().uppercase().let { if (it in setOf("NOTIFICATION", "EASTER_EGG")) it else "NOTIFICATION" }
        val safeGender = tpl.targetGender.trim().uppercase().let { if (it in setOf("ALL", "MALE", "FEMALE")) it else "ALL" }
        val safeMin = tpl.minLevel.coerceIn(1L, 4L)
        val safeMax = tpl.maxLevel.coerceIn(safeMin, 4L)
        val safeBody = tpl.body.trim().ifBlank { "-" }.take(8000)
        return mapOf(
            "id" to cleanId,
            "kind" to safeKind,
            "minLevel" to safeMin,
            "maxLevel" to safeMax,
            "targetGender" to safeGender,
            "triggerType" to tpl.triggerType.trim().ifBlank { "FOLLOWUP_DUE" }.take(60),
            "timeSlotBdt" to tpl.timeSlotBdt.trim().ifBlank { "ANY" }.take(40),
            "title" to tpl.title.trim().ifBlank { "গোয়েন" }.take(180),
            "body" to safeBody,
            "targetRoute" to tpl.targetRoute.trim().ifBlank { "home" }.take(80),
            "easterStage" to tpl.easterStage.coerceIn(0L, 20L),
            "mood" to tpl.mood.trim().ifBlank { "NORMAL" }.uppercase().take(32),
            "reasonBn" to tpl.reasonBn.trim().take(500),
            "createdDateBdt" to dateBdt.ifBlank { BangladeshTime.todayIso() }.take(20),
            "isActive" to tpl.isActive,
            "isVerified" to tpl.isVerified,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    suspend fun clearAllTemplatesForCleanReset() {
        store.clearAllTemplates()
        val firestore = db ?: return
        runCatching {
            val snap = firestore.collection(COL_TEMPLATES).get().await()
            if (snap.documents.isNotEmpty()) {
                snap.documents.chunked(400).forEach { chunk ->
                    val batch = firestore.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
        }.onFailure { Log.w(TAG, "clearAllTemplatesForCleanReset remote failed", it) }
    }

    /**
     * গোয়েনের গ্লোবাল বুদ্ধিমত্তা, বয়স, লেভেল ও কোটার রিয়েল-টাইম অবস্থা পর্যবেক্ষণ করে।
     */
    fun observeSystemState(): Flow<GwenSystemState> = callbackFlow {
        val localJob = launch {
            store.systemState.collectLatest { trySend(it) }
        }
        val listener = runCatching {
            db?.collection(COL_SYSTEM)?.document(DOC_GLOBAL_STATE)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeSystemState listener error", err)
                        return@addSnapshotListener
                    }
                    val parsed = snap?.toObject(GwenSystemState::class.java) ?: return@addSnapshotListener
                    if (parsed.lastRunDateBdt.isNotBlank() || parsed.startedAtMs > 0L) {
                        val local = store.systemState.value
                        val fromServer = snap.metadata?.isFromCache == false
                        if (fromServer || parsed.lastRunDateBdt >= local.lastRunDateBdt || local.lastRunDateBdt.isBlank()) {
                            store.saveSystemState(parsed)
                        }
                    }
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    /**
     * গোয়েনের প্রশিক্ষিত নোটিফিকেশন ও ইস্টার এগ টেমপ্লেটগুলো পর্যবেক্ষণ করে।
     */
    fun observeTemplates(): Flow<List<GwenTemplate>> = callbackFlow {
        val localJob = launch {
            store.templates.collectLatest { trySend(it) }
        }
        val listener = runCatching {
            db?.collection(COL_TEMPLATES)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeTemplates listener error", err)
                        return@addSnapshotListener
                    }
                    val items = snap?.toObjects(GwenTemplate::class.java).orEmpty()
                    val fromServer = snap?.metadata?.isFromCache == false
                    if (fromServer) {
                        store.replaceTemplates(items)
                    } else if (items.isNotEmpty()) {
                        store.mergeTemplates(items)
                    }
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    /**
     * কেবল নিজের ব্যবহারকারীর অ্যানালিটিক্স ও ইস্টার এগ অবস্থা পর্যবেক্ষণ করে।
     */
    fun observeOwnAnalytics(uid: String): Flow<GwenUserAnalytics?> = callbackFlow {
        if (uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val localJob = launch {
            store.userAnalytics.collectLatest { map -> trySend(map[uid]) }
        }
        val listener = runCatching {
            db?.collection(COL_USER_ANALYTICS)?.document(uid)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeOwnAnalytics listener error", err)
                        return@addSnapshotListener
                    }
                    val parsed = snap?.toObject(GwenUserAnalytics::class.java)
                    if (parsed != null && parsed.uid.isNotBlank()) {
                        store.upsertAnalytics(parsed)
                    }
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    /**
     * এডমিন ড্যাশবোর্ডের জন্য সকল ব্যবহারকারীর অ্যানালিটিক্স পর্যবেক্ষণ করে।
     */
    fun observeAllUserAnalytics(): Flow<List<GwenUserAnalytics>> = callbackFlow {
        val localJob = launch {
            store.userAnalytics.collectLatest { map ->
                trySend(map.values.sortedByDescending { it.overallSuccessPct })
            }
        }
        val listener = runCatching {
            db?.collection(COL_USER_ANALYTICS)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeAllUserAnalytics listener error", err)
                        return@addSnapshotListener
                    }
                    val items = snap?.toObjects(GwenUserAnalytics::class.java).orEmpty()
                    if (items.isNotEmpty()) {
                        items.forEach { if (it.uid.isNotBlank()) store.upsertAnalytics(it) }
                    }
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    fun observeDailyRuns(): Flow<List<GwenDailyRun>> = callbackFlow {
        val localJob = launch {
            store.dailyRuns.collectLatest { list ->
                trySend(list.sortedByDescending { it.runDateBdt })
            }
        }
        val listener = runCatching {
            db?.collection(COL_DAILY_RUNS)
                ?.orderBy("runDateBdt", Query.Direction.DESCENDING)
                ?.limit(45)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeDailyRuns listener error", err)
                        return@addSnapshotListener
                    }
                    val items = snap?.toObjects(GwenDailyRun::class.java).orEmpty()
                    if (items.isNotEmpty()) store.mergeDailyRuns(items)
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    fun observeFeedback(): Flow<List<GwenFeedbackEntry>> = callbackFlow {
        val localJob = launch {
            store.feedbackList.collectLatest { trySend(it) }
        }
        val listener = runCatching {
            db?.collection(COL_FEEDBACK)
                ?.orderBy("createdAt", Query.Direction.DESCENDING)
                ?.limit(100)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeFeedback listener error", err)
                        return@addSnapshotListener
                    }
                    val items = snap?.toObjects(GwenFeedbackEntry::class.java).orEmpty()
                    if (items.isNotEmpty()) store.mergeFeedback(items)
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    fun observeAuditLogs(): Flow<List<GwenAuditLog>> = callbackFlow {
        val localJob = launch {
            store.auditLogs.collectLatest { trySend(it) }
        }
        val listener = runCatching {
            db?.collection(COL_AUDIT_LOGS)
                ?.orderBy("createdAt", Query.Direction.DESCENDING)
                ?.limit(200)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeAuditLogs listener error", err)
                        return@addSnapshotListener
                    }
                    val items = snap?.toObjects(GwenAuditLog::class.java).orEmpty()
                        .filter { it.actor.equals("GEMINI", true) || it.actor.equals("GWEN", true) }
                    if (items.isNotEmpty()) {
                        val cutoffMs = store.getAuditClearCutoffMs()
                        val filtered = if (cutoffMs > 0L) {
                            items.filter { log ->
                                val tsMs = log.createdAt?.toDate()?.time ?: 0L
                                tsMs > cutoffMs
                            }
                        } else items
                        if (filtered.isNotEmpty()) store.mergeAuditLogs(filtered)
                    }
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    /**
     * অ্যাডমিনের দৈনিক কাজের সম্পূর্ণ ইতিহাস নিরাপদভাবে শূন্য (০) করে (লোকাল + ফায়ারস্টোর)।
     */
    suspend fun clearAuditLogs(): Int {
        val nowMs = System.currentTimeMillis()
        store.clearAuditLogs(nowMs)
        var deletedCount = 0
        runCatching {
            val firestore = db ?: return@runCatching
            val snap = firestore.collection(COL_AUDIT_LOGS).limit(200).get().await()
            if (snap.documents.isNotEmpty()) {
                val batch = firestore.batch()
                snap.documents.forEach { doc ->
                    batch.delete(doc.reference)
                    deletedCount++
                }
                batch.commit().await()
            }
        }.onFailure { err ->
            Log.w(TAG, "clearAuditLogs firestore cleanup skipped", err)
        }
        return deletedCount
    }

    fun observeAdminChat(): Flow<List<GwenAdminChatMessage>> = callbackFlow {
        val localJob = launch {
            store.adminChat.collectLatest { trySend(it) }
        }
        val listener = runCatching {
            db?.collection(COL_ADMIN_CHAT)
                ?.orderBy("createdAt", Query.Direction.ASCENDING)
                ?.limit(100)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeAdminChat listener error", err)
                        return@addSnapshotListener
                    }
                    val items = snap?.toObjects(GwenAdminChatMessage::class.java).orEmpty()
                    if (items.isNotEmpty()) store.mergeAdminChat(items)
                }
        }.getOrNull()
        awaitClose {
            localJob.cancel()
            listener?.remove()
        }
    }

    suspend fun getSystemStateOnce(): GwenSystemState {
        val local = store.systemState.value
        val remote = runCatching {
            db?.collection(COL_SYSTEM)?.document(DOC_GLOBAL_STATE)?.get()?.await()
                ?.toObject(GwenSystemState::class.java)
        }.getOrNull()
        return if (remote != null && remote.lastRunDateBdt >= local.lastRunDateBdt && remote.lastRunDateBdt.isNotBlank()) {
            store.saveSystemState(remote)
            remote
        } else {
            local
        }
    }

    suspend fun getDailyRunOnce(runId: String): GwenDailyRun? {
        if (runId.isBlank()) return null
        val local = store.dailyRuns.value.firstOrNull { it.runId == runId || it.runDateBdt == runId }
        if (local != null) return local
        val snap = runCatching {
            db?.collection(COL_DAILY_RUNS)?.document(runId)?.get()?.await()
        }.getOrNull()
        return snap?.toObject(GwenDailyRun::class.java)
    }

    suspend fun getAllUserAnalyticsOnce(): List<GwenUserAnalytics> {
        val remote = runCatching {
            db?.collection(COL_USER_ANALYTICS)?.get()?.await()
                ?.toObjects(GwenUserAnalytics::class.java)
        }.getOrNull().orEmpty()
        remote.forEach { if (it.uid.isNotBlank()) store.upsertAnalytics(it) }
        return store.userAnalytics.value.values.toList()
    }

    suspend fun getRecentFeedbackOnce(): List<GwenFeedbackEntry> {
        val remote = runCatching {
            db?.collection(COL_FEEDBACK)
                ?.orderBy("createdAt", Query.Direction.DESCENDING)
                ?.limit(30)
                ?.get()
                ?.await()
                ?.toObjects(GwenFeedbackEntry::class.java)
        }.getOrNull().orEmpty()
        if (remote.isNotEmpty()) store.mergeFeedback(remote)
        return store.feedbackList.value.take(30)
    }

    suspend fun getTemplatesOnce(): List<GwenTemplate> {
        val local = store.templates.value
        if (local.isNotEmpty()) return local
        val remote = runCatching {
            db?.collection(COL_TEMPLATES)
                ?.get()
                ?.await()
                ?.toObjects(GwenTemplate::class.java)
        }.getOrNull().orEmpty()
        if (remote.isNotEmpty()) store.mergeTemplates(remote)
        return store.templates.value
    }

    suspend fun verifyTemplate(templateId: String, verified: Boolean, actorUid: String = "ADMIN") {
        val target = store.templates.value.firstOrNull { it.id == templateId || it.docId == templateId } ?: return
        val updated = target.copy(isVerified = verified)
        saveTemplate(updated, logAudit = false, actorUid = actorUid)
    }

    suspend fun saveTemplate(template: GwenTemplate, logAudit: Boolean = true, actorUid: String = "ADMIN") {
        val cleanId = sanitizeDocId(template.id.ifBlank { template.docId }, "tpl")
        val dateBdt = template.createdDateBdt.ifBlank { BangladeshTime.todayIso() }.take(20)
        val safeKind = template.kind.trim().uppercase().let { if (it in setOf("NOTIFICATION", "EASTER_EGG")) it else "NOTIFICATION" }
        val safeGender = template.targetGender.trim().uppercase().let { if (it in setOf("ALL", "MALE", "FEMALE")) it else "ALL" }
        val safeMin = template.minLevel.coerceIn(1L, 4L)
        val safeMax = template.maxLevel.coerceIn(safeMin, 4L)
        val normalized = template.copy(
            docId = cleanId,
            id = cleanId,
            kind = safeKind,
            targetGender = safeGender,
            minLevel = safeMin,
            maxLevel = safeMax,
            createdDateBdt = dateBdt
        )
        store.mergeTemplates(listOf(normalized))
        val res = ensureAdminAndWrite { firestore ->
            firestore.collection(COL_TEMPLATES).document(cleanId).set(
                buildTemplatePayload(normalized, cleanId, dateBdt),
                SetOptions.merge()
            ).await()
        }
        res.getOrThrow()
    }

    suspend fun deleteTemplate(templateId: String, actorUid: String = "ADMIN") {
        val existing = store.templates.value.firstOrNull { it.id == templateId || it.docId == templateId }
        val cleanId = sanitizeDocId(existing?.id?.ifBlank { existing.docId } ?: templateId, "tpl")
        if (cleanId.isBlank()) return
        store.removeTemplate(existing?.id?.ifBlank { existing.docId } ?: templateId)
        val res = ensureAdminAndWrite { firestore ->
            firestore.collection(COL_TEMPLATES).document(cleanId).delete().await()
        }
        res.getOrThrow()
    }

    suspend fun reconcileSystemStateMetrics(
        allAnalytics: List<GwenUserAnalytics>,
        totalCollectedRecords: Long? = null
    ): GwenSystemState {
        val current = store.systemState.value
        val startedMs = GwenAvatarProgressionPolicy.effectiveGlobalStartEpochMs(current.startedAtMs)
        val ageMonths = GwenAvatarProgressionPolicy.computeAgeMonthsFromEpoch(startedMs).toLong()
        val ageYears = GwenAvatarProgressionPolicy.computeGwenAgeYears(startedMs, ageMonths)
        val iqCap = GwenIqEvaluator.iqCapForAgeYears(ageYears)
        val reconciledIq = current.iqScore.coerceIn(0.0, iqCap)
        val teamMetrics = GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(allAnalytics)
        val usersOver1m = GwenAvatarProgressionPolicy.filterUsersOverOneMonth(allAnalytics).size.toLong()
        val nextLevel = GwenAvatarProgressionPolicy.evaluateLevel(
            ageMonths = ageMonths.toInt(),
            iqScore = reconciledIq,
            successRatePct = teamMetrics.avgSuccessPct
        ).toLong()
        val updated = current.copy(
            level = nextLevel,
            ageMonths = ageMonths,
            iqScore = reconciledIq,
            successRatePct = teamMetrics.avgSuccessPct,
            totalTrackedUsers = allAnalytics.size.toLong(),
            totalCollectedRecords = totalCollectedRecords ?: current.totalCollectedRecords,
            usersOver1MonthCount = usersOver1m,
            startedAtMs = startedMs
        )
        store.saveSystemState(updated)
        ensureAdminAndWrite { firestore ->
            firestore.collection(COL_SYSTEM).document(DOC_GLOBAL_STATE).set(
                mapOf(
                    "level" to updated.level.coerceIn(1L, 4L),
                    "ageMonths" to updated.ageMonths.coerceAtLeast(0L),
                    "iqScore" to updated.iqScore.coerceIn(0.0, 160.0),
                    "successRatePct" to updated.successRatePct.coerceIn(0.0, 100.0),
                    "totalTrackedUsers" to updated.totalTrackedUsers.coerceAtLeast(0L),
                    "totalCollectedRecords" to updated.totalCollectedRecords.coerceAtLeast(0L),
                    "usersOver1MonthCount" to updated.usersOver1MonthCount.coerceAtLeast(0L),
                    "startedAtMs" to updated.startedAtMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }.onFailure { Log.w(TAG, "Remote reconcileSystemStateMetrics skipped", it) }
        return updated
    }

    /**
     * ব্যবহারকারীর অ্যানালিটিক্স, স্ব-তুলনামূলক লক্ষ্য এবং ইস্টার এগ মেমোরি লোকালি ও ফায়ারস্টোনে সংরক্ষণ করে।
     */
    suspend fun upsertUserAnalytics(analytics: GwenUserAnalytics) {
        if (analytics.uid.isBlank()) return
        store.upsertAnalytics(analytics)

        val data = mapOf(
            "uid" to analytics.uid,
            "userName" to analytics.userName,
            "gender" to GwenAvatarProgressionPolicy.normalizeGender(analytics.gender),
            "joiningDateBdt" to analytics.joiningDateBdt,
            "activeMonths" to analytics.activeMonths,
            "continuityScorePct" to analytics.continuityScorePct,
            "followUpRatePct" to analytics.followUpRatePct,
            "readingConsistencyPct" to analytics.readingConsistencyPct,
            "attendanceRatePct" to analytics.attendanceRatePct,
            "overallSuccessPct" to analytics.overallSuccessPct,
            "personalGoalStage" to analytics.personalGoalStage,
            "nextIncomeTarget" to analytics.nextIncomeTarget,
            "nextTeamTarget" to analytics.nextTeamTarget,
            "seenEasterIds" to analytics.seenEasterIds.takeLast(50),
            "easterTapDateBdt" to analytics.easterTapDateBdt,
            "easterTapCountToday" to analytics.easterTapCountToday,
            "lastEasterEpochMs" to analytics.lastEasterEpochMs,
            "notifSentCount" to analytics.notifSentCount,
            "notifReactedCount" to analytics.notifReactedCount,
            "gwenNote" to analytics.gwenNote,
            "hasTrackedData" to analytics.hasTrackedData,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        runCatching {
            db?.collection(COL_USER_ANALYTICS)?.document(analytics.uid)
                ?.set(data, SetOptions.merge())
                ?.await()
        }.onFailure { Log.w(TAG, "Remote upsertUserAnalytics skipped (saved locally)", it) }
    }

    /**
     * এডমিন ব্যবহারকারীর লগে "সঠিক" বা "ভুল" ফিডব্যাক জমা দিলে তা লোকালি ও ফায়ারস্টোনে সেভ করে।
     */
    suspend fun submitAdminFeedback(
        adminUid: String,
        targetUid: String,
        targetUserName: String,
        verdict: String,
        note: String,
        contextSummary: String
    ) {
        val cleanVerdict = if (verdict.uppercase() == "WRONG") "WRONG" else "CORRECT"
        val docId = "fb_${UUID.randomUUID().toString().take(12)}"
        val todayIso = BangladeshTime.todayIso()
        val entry = GwenFeedbackEntry(
            docId = docId,
            id = docId,
            targetUid = targetUid,
            targetUserName = targetUserName,
            verdict = cleanVerdict,
            note = note.trim().take(300),
            contextSummary = contextSummary.trim().take(400),
            dateBdt = todayIso,
            adminUid = adminUid
        )
        store.addFeedback(entry)

        val entryData = mapOf(
            "id" to docId,
            "targetUid" to targetUid,
            "targetUserName" to targetUserName,
            "verdict" to cleanVerdict,
            "note" to entry.note,
            "contextSummary" to entry.contextSummary,
            "dateBdt" to todayIso,
            "adminUid" to adminUid,
            "createdAt" to FieldValue.serverTimestamp()
        )
        ensureAdminAndWrite { firestore ->
            firestore.collection(COL_FEEDBACK).document(docId).set(entryData).await()
        }.onFailure { Log.w(TAG, "Remote submitAdminFeedback skipped (saved locally)", it) }
    }

    /**
     * গোয়েন বা জেমিনির প্রতিটি দৈনিক কাজ অডিট লগে (তারিখ ও BDT সময়সহ) সংরক্ষণ করে।
     */
    suspend fun logAuditEvent(
        what: String,
        why: String,
        count: Long,
        actor: String,
        targetUid: String
    ) {
        val upperActor = actor.trim().uppercase()
        // গোয়েন ও জেমিনির ইতিহাসে কখনোই ADMIN-এর কোনো কাজ জমা হবে না
        if (upperActor == "ADMIN" || (upperActor != "GEMINI" && upperActor != "GWEN")) return
        val docId = "aud_${UUID.randomUUID().toString().take(12)}"
        val todayIso = BangladeshTime.todayIso()
        val timeNow = BangladeshTime.formatNowTimeBn()
        val cleanActor = upperActor
        val logEntry = GwenAuditLog(
            docId = docId,
            id = docId,
            dateBdt = todayIso,
            timeBdt = timeNow,
            what = what.trim().take(240),
            why = why.trim().take(320),
            count = count.coerceAtLeast(0L),
            actor = cleanActor,
            targetUid = targetUid
        )
        store.addAuditLog(logEntry)

        val data = mapOf(
            "id" to docId,
            "dateBdt" to todayIso.take(10),
            "timeBdt" to timeNow.take(40),
            "what" to logEntry.what.ifBlank { "গোয়েন কার্যক্রম" }.take(500),
            "why" to logEntry.why.ifBlank { "স্বয়ংক্রিয় আপডেট" }.take(800),
            "count" to logEntry.count.coerceAtLeast(0L),
            "actor" to cleanActor,
            "targetUid" to targetUid.take(128),
            "createdAt" to FieldValue.serverTimestamp()
        )
        ensureAdminAndWrite { firestore ->
            firestore.collection(COL_AUDIT_LOGS).document(docId).set(data).await()
        }.onFailure { Log.w(TAG, "Remote logAuditEvent skipped (saved locally)", it) }
    }

    /**
     * এডমিন-জেমিনি ডিরেক্ট চ্যাট মেসেজ লোকালি ও ফায়ারস্টোনে সংরক্ষণ করে।
     */
    suspend fun saveAdminChatMessage(sender: String, text: String) {
        if (text.isBlank()) return
        val docId = "chat_${UUID.randomUUID().toString().take(12)}"
        val cleanSender = if (sender.equals("GEMINI", ignoreCase = true)) "GEMINI" else "ADMIN"
        val todayIso = BangladeshTime.todayIso()
        val timeBn = BangladeshTime.formatNowTimeBn()
        val msg = GwenAdminChatMessage(
            docId = docId,
            id = docId,
            sender = cleanSender,
            text = text.trim(),
            dateBdt = todayIso,
            timeBdt = timeBn
        )
        store.addAdminChatMessage(msg)

        val data = mapOf(
            "id" to docId,
            "sender" to cleanSender,
            "text" to msg.text.take(30000),
            "dateBdt" to todayIso.take(20),
            "timeBdt" to timeBn.take(40),
            "createdAt" to FieldValue.serverTimestamp()
        )
        ensureAdminAndWrite { firestore ->
            firestore.collection(COL_ADMIN_CHAT).document(docId).set(data).await()
        }.onFailure { Log.w(TAG, "Remote saveAdminChatMessage skipped (saved locally)", it) }
    }

    /**
     * জেমিনি শিক্ষক ট্রেনিং শেষ হওয়ার পর সিস্টেম স্টেট, নতুন টেমপ্লেট, ডেইলি রান এবং অডিট লগ একসাথে আপডেট করে।
     */
    fun getLastTrainingAttemptEpochMs(): Long = store.getLastTrainingAttemptEpochMs()

    fun setLastTrainingAttemptEpochMs(epochMs: Long) = store.setLastTrainingAttemptEpochMs(epochMs)

    fun getLastDataSignature(): String = store.getLastDataSignature()

    fun setLastDataSignature(signature: String) = store.setLastDataSignature(signature)

    suspend fun commitDailyTeacherOutcome(
        actorUid: String,
        todayIsoBdt: String,
        currentState: GwenSystemState,
        allAnalytics: List<GwenUserAnalytics>,
        totalCollectedRecords: Long,
        iqDelta: Double,
        ruleSummaryBn: String,
        trainingSummaryBn: String,
        generatedTemplates: List<GwenTemplate>,
        hit429: Boolean,
        usedLiveApi: Boolean = false,
        allTemplatesForIq: List<GwenTemplate> = emptyList(),
        recentFeedbackForIq: List<GwenFeedbackEntry> = emptyList()
    ): GwenSystemState {
        val startedMs = GwenAvatarProgressionPolicy.effectiveGlobalStartEpochMs(currentState.startedAtMs)
        val ageMonths = GwenAvatarProgressionPolicy.computeAgeMonthsFromEpoch(startedMs).toLong()
        val ageYears = GwenAvatarProgressionPolicy.computeGwenAgeYears(startedMs, ageMonths)
        val usersOver1m = GwenAvatarProgressionPolicy.filterUsersOverOneMonth(allAnalytics).size.toLong()
        val teamMetrics = GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(allAnalytics)
        val avgSuccess = teamMetrics.avgSuccessPct

        // কেবল লাইভ API সফল হলেই দৈনিক কোটা বাড়াবে — ব্যর্থতা বা লোকাল ফলব্যাকে কখনো বাড়াবে না
        val quotaUpdated = if (usedLiveApi) {
            GeminiQuotaCalibrator.recordApiOutcome(
                state = currentState,
                todayIsoBdt = todayIsoBdt,
                hit429 = hit429
            )
        } else {
            currentState
        }
        val timeNowBn = BangladeshTime.formatNowTimeBn()

        // সক্ষমতা-ভিত্তিক IQ মূল্যায়ন (রান সংখ্যা/ইউজার সংখ্যা/কাঁচা ডেটার পরিমাণ দিয়ে বাড়ে না)
        val lexStore = GwenLexiconAndFileStore.getInstance(appContext)
        val combinedTemplates = GwenLexiconAndFileStore.deduplicateTemplates(
            allTemplatesForIq.ifEmpty { store.templates.value } + generatedTemplates
        )
        val iqEval = GwenIqEvaluator.evaluateCapabilityIq(
            currentIq = currentState.iqScore,
            ageYears = ageYears,
            previousDataSignature = store.getLastDataSignature(),
            templates = combinedTemplates,
            analytics = allAnalytics,
            feedback = recentFeedbackForIq.ifEmpty { store.feedbackList.value },
            recentRuns = store.dailyRuns.value,
            lexiconEntries = lexStore.lexicon.value
        )
        if (ruleSummaryBn.isNotBlank()) {
            lexStore.recordRuleHashIfNew(ruleSummaryBn)
        }
        store.setLastDataSignature(iqEval.dataSignature)
        store.setLastTrainingAttemptEpochMs(BangladeshTime.nowEpochMs())

        val nextIq = iqEval.finalIq
        val effectiveDelta = iqEval.iqDelta
        val nextLevel = GwenAvatarProgressionPolicy.evaluateLevel(
            ageMonths = ageMonths.toInt(),
            iqScore = nextIq,
            successRatePct = avgSuccess
        ).toLong()

        val dailyRun = GwenDailyRun(
            docId = todayIsoBdt,
            runId = todayIsoBdt,
            runDateBdt = todayIsoBdt,
            executedAtBdt = "$todayIsoBdt $timeNowBn",
            status = "COMPLETED",
            actorUid = actorUid,
            apiCallsUsed = if (usedLiveApi) quotaUpdated.dailyCallCount else currentState.dailyCallCount,
            templatesGenerated = generatedTemplates.size.toLong(),
            iqDelta = effectiveDelta,
            summary = if (iqEval.isDuplicateDataRun) {
                "$trainingSummaryBn (একই ডেটা হওয়ায় IQ পরিবর্তন: ০)"
            } else {
                trainingSummaryBn
            },
            errorMessage = ""
        )

        val finalState = quotaUpdated.copy(
            level = nextLevel,
            ageMonths = ageMonths,
            iqScore = nextIq,
            successRatePct = avgSuccess,
            totalTrackedUsers = allAnalytics.size.toLong(),
            totalCollectedRecords = totalCollectedRecords,
            usersOver1MonthCount = usersOver1m,
            lastRunDateBdt = todayIsoBdt,
            lastRunId = todayIsoBdt,
            lastRunTimeBdt = timeNowBn,
            lastTrainingSummary = dailyRun.summary.ifBlank { currentState.lastTrainingSummary },
            activeRulesSummary = ruleSummaryBn.ifBlank { currentState.activeRulesSummary },
            startedAtMs = startedMs
        )

        // ১. আগে ফোনের লোকাল স্টোরেজ আপডেট (অফলাইন/লোকাল-ফার্স্ট গ্যারান্টি)
        store.saveSystemState(finalState)
        store.upsertDailyRun(dailyRun)
        store.mergeTemplates(generatedTemplates)
        val auditId = "aud_${UUID.randomUUID().toString().take(12)}"
        store.addAuditLog(
            GwenAuditLog(
                docId = auditId,
                id = auditId,
                dateBdt = todayIsoBdt,
                timeBdt = timeNowBn,
                what = "জেমিনি দৈনিক ট্রেনিং ও ${generatedTemplates.size}টি নতুন পাঠ তৈরি",
                why = trainingSummaryBn.take(260).ifBlank { "দৈনিক লোকাল শিক্ষক পাঠ" },
                count = generatedTemplates.size.toLong(),
                actor = "GEMINI",
                targetUid = actorUid
            )
        )

        // ২. অনলাইন ও ফায়ারস্টোর সংযুক্ত থাকলে ক্লাউডেও তাৎক্ষণিক সিঙ্ক করা (একটি টেমপ্লেটে সমস্যা থাকলেও মূল স্টেট হারবে না)
        ensureAdminAndWrite { firestore ->
            val stateBatch = firestore.batch()
            val stateMap = mapOf(
                "level" to nextLevel.coerceIn(1L, 4L),
                "ageMonths" to ageMonths.coerceAtLeast(0L),
                "iqScore" to nextIq.coerceIn(0.0, 160.0),
                "successRatePct" to avgSuccess.coerceIn(0.0, 100.0),
                "totalTrackedUsers" to allAnalytics.size.toLong().coerceAtLeast(0L),
                "totalCollectedRecords" to totalCollectedRecords.coerceAtLeast(0L),
                "usersOver1MonthCount" to usersOver1m.coerceAtLeast(0L),
                "lastRunDateBdt" to todayIsoBdt.take(20),
                "lastRunId" to todayIsoBdt.take(40),
                "lastRunTimeBdt" to timeNowBn.take(40),
                "lastTrainingSummary" to finalState.lastTrainingSummary.take(2000),
                "activeRulesSummary" to finalState.activeRulesSummary.take(3000),
                "dailyCallCount" to quotaUpdated.dailyCallCount.coerceAtLeast(0L),
                "quotaDateBdt" to quotaUpdated.quotaDateBdt.take(20),
                "detectedDailyLimit" to quotaUpdated.detectedDailyLimit.coerceAtLeast(0L),
                "safeDailyTarget" to quotaUpdated.safeDailyTarget.coerceAtLeast(0L),
                "quotaHistory" to quotaUpdated.quotaHistory.take(60),
                "startedAtMs" to startedMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            stateBatch.set(firestore.collection(COL_SYSTEM).document(DOC_GLOBAL_STATE), stateMap, SetOptions.merge())

            val runMap = mapOf(
                "runId" to todayIsoBdt.take(40),
                "runDateBdt" to todayIsoBdt.take(10),
                "executedAtBdt" to "$todayIsoBdt $timeNowBn".take(40),
                "status" to "COMPLETED",
                "actorUid" to actorUid.ifBlank { "ADMIN" }.take(128),
                "apiCallsUsed" to dailyRun.apiCallsUsed.coerceAtLeast(0L),
                "templatesGenerated" to generatedTemplates.size.toLong().coerceAtLeast(0L),
                "iqDelta" to effectiveDelta,
                "summary" to dailyRun.summary.take(2000),
                "errorMessage" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            stateBatch.set(firestore.collection(COL_DAILY_RUNS).document(sanitizeDocId(todayIsoBdt, "run")), runMap, SetOptions.merge())

            val auditRef = firestore.collection(COL_AUDIT_LOGS).document(auditId)
            stateBatch.set(
                auditRef,
                mapOf(
                    "id" to auditId,
                    "dateBdt" to todayIsoBdt.take(10),
                    "timeBdt" to timeNowBn.take(40),
                    "what" to "জেমিনি দৈনিক ট্রেনিং ও ${generatedTemplates.size}টি নতুন পাঠ তৈরি".take(500),
                    "why" to trainingSummaryBn.trim().ifBlank { "দৈনিক শিক্ষক পাঠ" }.take(800),
                    "count" to generatedTemplates.size.toLong().coerceAtLeast(0L),
                    "actor" to "GEMINI",
                    "targetUid" to actorUid.take(128),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            stateBatch.commit().await()

            if (generatedTemplates.isNotEmpty()) {
                val tplBatch = firestore.batch()
                generatedTemplates.forEach { tpl ->
                    val tplId = sanitizeDocId(tpl.id.ifBlank { tpl.docId }, todayIsoBdt)
                    tplBatch.set(
                        firestore.collection(COL_TEMPLATES).document(tplId),
                        buildTemplatePayload(tpl, tplId, todayIsoBdt),
                        SetOptions.merge()
                    )
                }
                tplBatch.commit().await()
            }
        }.onFailure { Log.w(TAG, "Remote commitDailyTeacherOutcome skipped (saved locally)", it) }

        return finalState
    }

    /**
     * জেমিনি কল ব্যর্থ হলে বা কোটা অতিক্রম করলে তা রান হিস্ট্রি ও অডিট লগে স্পষ্টভাবে রেকর্ড করে।
     */
    suspend fun recordDailyTeacherFailureOrQuotaSkip(
        actorUid: String,
        todayIsoBdt: String,
        currentState: GwenSystemState,
        status: String,
        errorMessage: String,
        hit429: Boolean
    ) {
        // ব্যর্থতায় dailyCallCount কখনো বাড়াবে না
        val quotaUpdated = currentState
        val timeNowBn = BangladeshTime.formatNowTimeBn()
        store.setLastTrainingAttemptEpochMs(BangladeshTime.nowEpochMs())

        store.saveSystemState(quotaUpdated)
        store.upsertDailyRun(
            GwenDailyRun(
                docId = todayIsoBdt,
                runId = todayIsoBdt,
                runDateBdt = todayIsoBdt,
                executedAtBdt = "$todayIsoBdt $timeNowBn",
                status = status,
                actorUid = actorUid,
                apiCallsUsed = quotaUpdated.dailyCallCount,
                summary = errorMessage.take(240),
                errorMessage = errorMessage.take(360)
            )
        )
        logAuditEvent(
            what = if (status == "SKIPPED_QUOTA") "৮০% নিরাপদ কোটা পূর্ণ হওয়ায় অটো-রান বিরতি" else "জেমিনি দৈনিক ট্রেনিং ব্যর্থ",
            why = errorMessage.take(240),
            count = quotaUpdated.dailyCallCount,
            actor = "GEMINI",
            targetUid = actorUid
        )

        ensureAdminAndWrite { firestore ->
            firestore.collection(COL_SYSTEM).document(DOC_GLOBAL_STATE).set(
                mapOf(
                    "level" to quotaUpdated.level.coerceIn(1L, 4L),
                    "ageMonths" to quotaUpdated.ageMonths.coerceAtLeast(0L),
                    "iqScore" to quotaUpdated.iqScore.coerceIn(0.0, 160.0),
                    "successRatePct" to quotaUpdated.successRatePct.coerceIn(0.0, 100.0),
                    "dailyCallCount" to quotaUpdated.dailyCallCount.coerceAtLeast(0L),
                    "quotaDateBdt" to quotaUpdated.quotaDateBdt.take(20),
                    "detectedDailyLimit" to quotaUpdated.detectedDailyLimit.coerceAtLeast(0L),
                    "safeDailyTarget" to quotaUpdated.safeDailyTarget.coerceAtLeast(0L),
                    "quotaHistory" to quotaUpdated.quotaHistory.take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            val safeStatus = if (status in setOf("COMPLETED", "SKIPPED_QUOTA", "FAILED")) status else "FAILED"
            firestore.collection(COL_DAILY_RUNS).document(sanitizeDocId(todayIsoBdt, "run")).set(
                mapOf(
                    "runId" to todayIsoBdt.take(40),
                    "runDateBdt" to todayIsoBdt.take(10),
                    "executedAtBdt" to "$todayIsoBdt $timeNowBn".take(40),
                    "status" to safeStatus,
                    "actorUid" to actorUid.ifBlank { "ADMIN" }.take(128),
                    "apiCallsUsed" to quotaUpdated.dailyCallCount.coerceAtLeast(0L),
                    "summary" to errorMessage.take(2000),
                    "errorMessage" to errorMessage.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }.onFailure { Log.w(TAG, "Remote failure log skipped (saved locally)", it) }
    }

    /**
     * এডমিনের ডিরেক্ট চ্যাট কলের কোটা হিসাব সংরক্ষণ করে।
     */
    suspend fun recordAdminChatApiUsage(currentState: GwenSystemState, hit429: Boolean) {
        val todayIso = BangladeshTime.todayIso()
        val updated = GeminiQuotaCalibrator.recordApiOutcome(currentState, todayIso, hit429 = hit429)
        store.saveSystemState(updated)
        ensureAdminAndWrite { firestore ->
            firestore.collection(COL_SYSTEM).document(DOC_GLOBAL_STATE).set(
                mapOf(
                    "level" to updated.level.coerceIn(1L, 4L),
                    "ageMonths" to updated.ageMonths.coerceAtLeast(0L),
                    "iqScore" to updated.iqScore.coerceIn(0.0, 160.0),
                    "successRatePct" to updated.successRatePct.coerceIn(0.0, 100.0),
                    "dailyCallCount" to updated.dailyCallCount.coerceAtLeast(0L),
                    "quotaDateBdt" to updated.quotaDateBdt.take(20),
                    "detectedDailyLimit" to updated.detectedDailyLimit.coerceAtLeast(0L),
                    "safeDailyTarget" to updated.safeDailyTarget.coerceAtLeast(0L),
                    "quotaHistory" to updated.quotaHistory.take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }.onFailure { Log.w(TAG, "Remote quota update skipped (saved locally)", it) }
    }

    private class LocalGwenStore(appContext: Context) {
        private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val systemState = MutableStateFlow(loadSystemState())
        val templates = MutableStateFlow(loadTemplates())
        val userAnalytics = MutableStateFlow(loadAnalytics())
        val dailyRuns = MutableStateFlow(loadDailyRuns())
        val feedbackList = MutableStateFlow(loadFeedback())
        val auditLogs = MutableStateFlow(loadAuditLogs())
        val adminChat = MutableStateFlow(loadAdminChat())

        fun getLastTrainingAttemptEpochMs(): Long = prefs.getLong(KEY_LAST_ATTEMPT_MS, 0L)
        fun setLastTrainingAttemptEpochMs(epochMs: Long) {
            prefs.edit().putLong(KEY_LAST_ATTEMPT_MS, epochMs).apply()
        }
        fun getLastDataSignature(): String = prefs.getString(KEY_LAST_DATA_SIG, "").orEmpty()
        fun setLastDataSignature(signature: String) {
            prefs.edit().putString(KEY_LAST_DATA_SIG, signature).apply()
        }

        @Synchronized
        fun saveSystemState(state: GwenSystemState) {
            systemState.value = state
            val obj = JSONObject().apply {
                put("level", state.level)
                put("ageMonths", state.ageMonths)
                put("iqScore", state.iqScore)
                put("successRatePct", state.successRatePct)
                put("totalTrackedUsers", state.totalTrackedUsers)
                put("totalCollectedRecords", state.totalCollectedRecords)
                put("usersOver1MonthCount", state.usersOver1MonthCount)
                put("lastRunDateBdt", state.lastRunDateBdt)
                put("lastRunId", state.lastRunId)
                put("lastRunTimeBdt", state.lastRunTimeBdt)
                put("lastTrainingSummary", state.lastTrainingSummary)
                put("activeRulesSummary", state.activeRulesSummary)
                put("dailyCallCount", state.dailyCallCount)
                put("quotaDateBdt", state.quotaDateBdt)
                put("detectedDailyLimit", state.detectedDailyLimit)
                put("safeDailyTarget", state.safeDailyTarget)
                put("startedAtMs", state.startedAtMs)
            }
            prefs.edit().putString(KEY_SYSTEM_STATE, obj.toString()).apply()
        }

        private fun loadSystemState(): GwenSystemState {
            val raw = prefs.getString(KEY_SYSTEM_STATE, null) ?: return GwenSystemState()
            return runCatching {
                val o = JSONObject(raw)
                GwenSystemState(
                    level = o.optLong("level", 1L),
                    ageMonths = o.optLong("ageMonths", 0L),
                    iqScore = o.optDouble("iqScore", 0.0),
                    successRatePct = o.optDouble("successRatePct", 0.0),
                    totalTrackedUsers = o.optLong("totalTrackedUsers", 0L),
                    totalCollectedRecords = o.optLong("totalCollectedRecords", 0L),
                    usersOver1MonthCount = o.optLong("usersOver1MonthCount", 0L),
                    lastRunDateBdt = o.optString("lastRunDateBdt"),
                    lastRunId = o.optString("lastRunId"),
                    lastRunTimeBdt = o.optString("lastRunTimeBdt"),
                    lastTrainingSummary = o.optString("lastTrainingSummary"),
                    activeRulesSummary = o.optString("activeRulesSummary"),
                    dailyCallCount = o.optLong("dailyCallCount", 0L),
                    quotaDateBdt = o.optString("quotaDateBdt"),
                    detectedDailyLimit = o.optLong("detectedDailyLimit", 50L),
                    safeDailyTarget = o.optLong("safeDailyTarget", 40L),
                    startedAtMs = o.optLong("startedAtMs", 0L)
                )
            }.getOrDefault(GwenSystemState())
        }

        @Synchronized
        fun mergeTemplates(incoming: List<GwenTemplate>) {
            val byId = (templates.value + incoming)
                .filter { it.id.isNotBlank() || it.docId.isNotBlank() }
                .associateBy { it.id.ifBlank { it.docId } }
                .values
                .toList()
            val merged = GwenLexiconAndFileStore.deduplicateTemplates(byId)
                .takeLast(80)
            persistTemplates(merged)
        }

        @Synchronized
        fun replaceTemplates(incoming: List<GwenTemplate>) {
            val clean = incoming
                .filter { it.id.isNotBlank() || it.docId.isNotBlank() }
                .associateBy { it.id.ifBlank { it.docId } }
                .values
                .toList()
            val merged = GwenLexiconAndFileStore.deduplicateTemplates(clean)
                .takeLast(80)
            persistTemplates(merged)
        }

        private fun persistTemplates(merged: List<GwenTemplate>) {
            templates.value = merged
            val arr = JSONArray()
            merged.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("id", t.id.ifBlank { t.docId })
                        put("kind", t.kind)
                        put("minLevel", t.minLevel)
                        put("maxLevel", t.maxLevel)
                        put("targetGender", t.targetGender)
                        put("triggerType", t.triggerType)
                        put("timeSlotBdt", t.timeSlotBdt)
                        put("title", t.title)
                        put("body", t.body)
                        put("targetRoute", t.targetRoute)
                        put("easterStage", t.easterStage)
                        put("mood", t.mood)
                        put("reasonBn", t.reasonBn)
                        put("createdDateBdt", t.createdDateBdt)
                        put("isActive", t.isActive)
                        put("isVerified", t.isVerified)
                    }
                )
            }
            prefs.edit().putString(KEY_TEMPLATES, arr.toString()).apply()
        }

        @Synchronized
        fun removeTemplate(templateId: String) {
            val remaining = templates.value.filterNot { it.id == templateId || it.docId == templateId }
            persistTemplates(remaining)
        }

        @Synchronized
        fun clearAllTemplates() {
            templates.value = emptyList()
            prefs.edit().remove(KEY_TEMPLATES).apply()
        }

        private fun loadTemplates(): List<GwenTemplate> {
            val raw = prefs.getString(KEY_TEMPLATES, null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        add(
                            GwenTemplate(
                                docId = id,
                                id = id,
                                kind = o.optString("kind", "NOTIFICATION"),
                                minLevel = o.optLong("minLevel", 1L),
                                maxLevel = o.optLong("maxLevel", 4L),
                                targetGender = o.optString("targetGender", "ALL"),
                                triggerType = o.optString("triggerType", "FOLLOWUP_DUE"),
                                timeSlotBdt = o.optString("timeSlotBdt", "ANY"),
                                title = o.optString("title", "গোয়েন"),
                                body = o.optString("body"),
                                targetRoute = o.optString("targetRoute", "home"),
                                easterStage = o.optLong("easterStage", 0L),
                                mood = o.optString("mood", "NORMAL").ifBlank { "NORMAL" },
                                reasonBn = o.optString("reasonBn"),
                                createdDateBdt = o.optString("createdDateBdt"),
                                isActive = o.optBoolean("isActive", true),
                                isVerified = o.optBoolean("isVerified", false)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        @Synchronized
        fun upsertAnalytics(a: GwenUserAnalytics) {
            if (a.uid.isBlank()) return
            val map = userAnalytics.value.toMutableMap()
            map[a.uid] = a
            userAnalytics.value = map
            val arr = JSONArray()
            map.values.forEach { u ->
                arr.put(
                    JSONObject().apply {
                        put("uid", u.uid)
                        put("userName", u.userName)
                        put("gender", u.gender)
                        put("joiningDateBdt", u.joiningDateBdt)
                        put("activeMonths", u.activeMonths)
                        put("continuityScorePct", u.continuityScorePct)
                        put("followUpRatePct", u.followUpRatePct)
                        put("readingConsistencyPct", u.readingConsistencyPct)
                        put("attendanceRatePct", u.attendanceRatePct)
                        put("overallSuccessPct", u.overallSuccessPct)
                        put("personalGoalStage", u.personalGoalStage)
                        put("nextIncomeTarget", u.nextIncomeTarget)
                        put("nextTeamTarget", u.nextTeamTarget)
                        put("seenEasterIds", JSONArray(u.seenEasterIds.takeLast(50)))
                        put("easterTapDateBdt", u.easterTapDateBdt)
                        put("easterTapCountToday", u.easterTapCountToday)
                        put("lastEasterEpochMs", u.lastEasterEpochMs)
                        put("notifSentCount", u.notifSentCount)
                        put("notifReactedCount", u.notifReactedCount)
                        put("gwenNote", u.gwenNote)
                        put("hasTrackedData", u.hasTrackedData)
                    }
                )
            }
            prefs.edit().putString(KEY_ANALYTICS, arr.toString()).apply()
        }

        private fun loadAnalytics(): Map<String, GwenUserAnalytics> {
            val raw = prefs.getString(KEY_ANALYTICS, null) ?: return emptyMap()
            return runCatching {
                val arr = JSONArray(raw)
                val map = linkedMapOf<String, GwenUserAnalytics>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uid = o.optString("uid")
                    if (uid.isBlank()) continue
                    val seenArr = o.optJSONArray("seenEasterIds") ?: JSONArray()
                    val seen = buildList {
                        for (j in 0 until seenArr.length()) {
                            seenArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    map[uid] = GwenUserAnalytics(
                        docId = uid,
                        uid = uid,
                        userName = o.optString("userName"),
                        gender = o.optString("gender"),
                        joiningDateBdt = o.optString("joiningDateBdt"),
                        activeMonths = o.optLong("activeMonths", 0L),
                        continuityScorePct = o.optDouble("continuityScorePct", 0.0),
                        followUpRatePct = o.optDouble("followUpRatePct", 0.0),
                        readingConsistencyPct = o.optDouble("readingConsistencyPct", 0.0),
                        attendanceRatePct = o.optDouble("attendanceRatePct", 0.0),
                        overallSuccessPct = o.optDouble("overallSuccessPct", 0.0),
                        personalGoalStage = o.optLong("personalGoalStage", 1L),
                        nextIncomeTarget = o.optLong("nextIncomeTarget", 50_000L),
                        nextTeamTarget = o.optLong("nextTeamTarget", 10L),
                        seenEasterIds = seen,
                        easterTapDateBdt = o.optString("easterTapDateBdt"),
                        easterTapCountToday = o.optLong("easterTapCountToday", 0L),
                        lastEasterEpochMs = o.optLong("lastEasterEpochMs", 0L),
                        notifSentCount = o.optLong("notifSentCount", 0L),
                        notifReactedCount = o.optLong("notifReactedCount", 0L),
                        gwenNote = o.optString("gwenNote"),
                        hasTrackedData = o.optBoolean("hasTrackedData", false)
                    )
                }
                map
            }.getOrDefault(emptyMap())
        }

        @Synchronized
        fun upsertDailyRun(run: GwenDailyRun) {
            mergeDailyRuns(listOf(run))
        }

        @Synchronized
        fun mergeDailyRuns(incoming: List<GwenDailyRun>) {
            val merged = (dailyRuns.value + incoming)
                .associateBy { it.runDateBdt.ifBlank { it.runId } }
                .values
                .sortedByDescending { it.runDateBdt }
                .take(45)
            dailyRuns.value = merged
            val arr = JSONArray()
            merged.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("runId", r.runId)
                        put("runDateBdt", r.runDateBdt)
                        put("executedAtBdt", r.executedAtBdt)
                        put("status", r.status)
                        put("actorUid", r.actorUid)
                        put("apiCallsUsed", r.apiCallsUsed)
                        put("templatesGenerated", r.templatesGenerated)
                        put("iqDelta", r.iqDelta)
                        put("summary", r.summary)
                        put("errorMessage", r.errorMessage)
                    }
                )
            }
            prefs.edit().putString(KEY_DAILY_RUNS, arr.toString()).apply()
        }

        private fun loadDailyRuns(): List<GwenDailyRun> {
            val raw = prefs.getString(KEY_DAILY_RUNS, null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val rid = o.optString("runId")
                        add(
                            GwenDailyRun(
                                docId = rid,
                                runId = rid,
                                runDateBdt = o.optString("runDateBdt"),
                                executedAtBdt = o.optString("executedAtBdt"),
                                status = o.optString("status", "COMPLETED"),
                                actorUid = o.optString("actorUid"),
                                apiCallsUsed = o.optLong("apiCallsUsed", 0L),
                                templatesGenerated = o.optLong("templatesGenerated", 0L),
                                iqDelta = o.optDouble("iqDelta", 0.0),
                                summary = o.optString("summary"),
                                errorMessage = o.optString("errorMessage")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        @Synchronized
        fun addFeedback(entry: GwenFeedbackEntry) {
            mergeFeedback(listOf(entry))
        }

        @Synchronized
        fun mergeFeedback(incoming: List<GwenFeedbackEntry>) {
            val merged = (incoming + feedbackList.value)
                .distinctBy { it.id.ifBlank { "${it.dateBdt}_${it.targetUid}_${it.verdict}_${it.note}" } }
                .take(100)
            feedbackList.value = merged
            val arr = JSONArray()
            merged.forEach { f ->
                arr.put(
                    JSONObject().apply {
                        put("id", f.id)
                        put("targetUid", f.targetUid)
                        put("targetUserName", f.targetUserName)
                        put("verdict", f.verdict)
                        put("note", f.note)
                        put("contextSummary", f.contextSummary)
                        put("dateBdt", f.dateBdt)
                        put("adminUid", f.adminUid)
                    }
                )
            }
            prefs.edit().putString(KEY_FEEDBACK, arr.toString()).apply()
        }

        private fun loadFeedback(): List<GwenFeedbackEntry> {
            val raw = prefs.getString(KEY_FEEDBACK, null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        add(
                            GwenFeedbackEntry(
                                docId = id,
                                id = id,
                                targetUid = o.optString("targetUid"),
                                targetUserName = o.optString("targetUserName"),
                                verdict = o.optString("verdict", "CORRECT"),
                                note = o.optString("note"),
                                contextSummary = o.optString("contextSummary"),
                                dateBdt = o.optString("dateBdt"),
                                adminUid = o.optString("adminUid")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        @Synchronized
        fun addAuditLog(entry: GwenAuditLog) {
            mergeAuditLogs(listOf(entry))
        }

        @Synchronized
        fun mergeAuditLogs(incoming: List<GwenAuditLog>) {
            val merged = (incoming + auditLogs.value)
                .filter { it.actor.equals("GEMINI", true) || it.actor.equals("GWEN", true) }
                .distinctBy { it.id.ifBlank { "${it.dateBdt}_${it.timeBdt}_${it.what}_${it.actor}" } }
                .take(200)
            auditLogs.value = merged
            val arr = JSONArray()
            merged.forEach { a ->
                arr.put(
                    JSONObject().apply {
                        put("id", a.id)
                        put("dateBdt", a.dateBdt)
                        put("timeBdt", a.timeBdt)
                        put("what", a.what)
                        put("why", a.why)
                        put("count", a.count)
                        put("actor", a.actor)
                        put("targetUid", a.targetUid)
                    }
                )
            }
            prefs.edit().putString(KEY_AUDIT_LOGS, arr.toString()).apply()
        }

        @Synchronized
        fun clearAuditLogs(cutoffEpochMs: Long = System.currentTimeMillis()) {
            auditLogs.value = emptyList()
            prefs.edit()
                .putString(KEY_AUDIT_LOGS, "[]")
                .putLong(KEY_AUDIT_CLEAR_CUTOFF_MS, cutoffEpochMs)
                .putBoolean(KEY_AUDIT_BASELINE_CLEARED_V12, true)
                .apply()
        }

        fun getAuditClearCutoffMs(): Long = prefs.getLong(KEY_AUDIT_CLEAR_CUTOFF_MS, 0L)

        private fun loadAuditLogs(): List<GwenAuditLog> {
            // v1.0.12: পূর্ববর্তী জমে থাকা দৈনিক কাজের ইতিহাস একবার শূন্য (০) করে পরিষ্কার শুরু নিশ্চিত করে
            if (!prefs.getBoolean(KEY_AUDIT_BASELINE_CLEARED_V12, false)) {
                prefs.edit()
                    .putString(KEY_AUDIT_LOGS, "[]")
                    .putLong(KEY_AUDIT_CLEAR_CUTOFF_MS, System.currentTimeMillis())
                    .putBoolean(KEY_AUDIT_BASELINE_CLEARED_V12, true)
                    .apply()
                return emptyList()
            }
            val raw = prefs.getString(KEY_AUDIT_LOGS, null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        val actorRaw = o.optString("actor", "GWEN").uppercase()
                        if (actorRaw != "GEMINI" && actorRaw != "GWEN") continue
                        add(
                            GwenAuditLog(
                                docId = id,
                                id = id,
                                dateBdt = o.optString("dateBdt"),
                                timeBdt = o.optString("timeBdt"),
                                what = o.optString("what"),
                                why = o.optString("why"),
                                count = o.optLong("count", 0L),
                                actor = actorRaw,
                                targetUid = o.optString("targetUid")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        @Synchronized
        fun addAdminChatMessage(msg: GwenAdminChatMessage) {
            mergeAdminChat(listOf(msg))
        }

        @Synchronized
        fun mergeAdminChat(incoming: List<GwenAdminChatMessage>) {
            val merged = (adminChat.value + incoming)
                .distinctBy { it.id.ifBlank { "${it.dateBdt}_${it.timeBdt}_${it.sender}_${it.text}" } }
                .takeLast(100)
            adminChat.value = merged
            val arr = JSONArray()
            merged.forEach { c ->
                arr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("sender", c.sender)
                        put("text", c.text)
                        put("dateBdt", c.dateBdt)
                        put("timeBdt", c.timeBdt)
                    }
                )
            }
            prefs.edit().putString(KEY_ADMIN_CHAT, arr.toString()).apply()
        }

        private fun loadAdminChat(): List<GwenAdminChatMessage> {
            val raw = prefs.getString(KEY_ADMIN_CHAT, null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        add(
                            GwenAdminChatMessage(
                                docId = id,
                                id = id,
                                sender = o.optString("sender", "ADMIN"),
                                text = o.optString("text"),
                                dateBdt = o.optString("dateBdt"),
                                timeBdt = o.optString("timeBdt")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        companion object {
            private const val PREFS_NAME = "focus_gwen_local_cache"
            private const val KEY_SYSTEM_STATE = "system_state_json"
            private const val KEY_TEMPLATES = "templates_json"
            private const val KEY_ANALYTICS = "analytics_json"
            private const val KEY_DAILY_RUNS = "daily_runs_json"
            private const val KEY_FEEDBACK = "feedback_json"
            private const val KEY_AUDIT_LOGS = "audit_logs_json"
            private const val KEY_AUDIT_CLEAR_CUTOFF_MS = "audit_clear_cutoff_ms"
            private const val KEY_AUDIT_BASELINE_CLEARED_V12 = "audit_baseline_cleared_v12"
            private const val KEY_ADMIN_CHAT = "admin_chat_json"
            private const val KEY_LAST_ATTEMPT_MS = "last_training_attempt_ms"
            private const val KEY_LAST_DATA_SIG = "last_training_data_sig"

            @Volatile
            private var instance: LocalGwenStore? = null

            fun getInstance(appContext: Context): LocalGwenStore =
                instance ?: synchronized(this) {
                    instance ?: LocalGwenStore(appContext).also { instance = it }
                }
        }
    }

    companion object {
        private const val TAG = "GwenRepository"
        const val COL_SYSTEM = "gwen_system"
        const val DOC_GLOBAL_STATE = "global_state"
        const val COL_TEMPLATES = "gwen_templates"
        const val COL_DAILY_RUNS = "gwen_daily_runs"
        const val COL_USER_ANALYTICS = "gwen_user_analytics"
        const val COL_FEEDBACK = "gwen_feedback"
        const val COL_AUDIT_LOGS = "gwen_audit_logs"
        const val COL_ADMIN_CHAT = "gwen_admin_chat"
    }
}
