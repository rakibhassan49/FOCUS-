package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.remote.FirestoreOfflineHelper
import com.example.domain.gwen.AppActivityObserver
import com.example.domain.gwen.GwenDailyQuotaManager
import com.example.domain.gwen.GwenPointIqEngine
import com.example.domain.time.BangladeshTime
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * কেন্দ্রীয় রিয়েল-টাইম G.W.E.N গ্লোবাল ব্রেইন রিপোজিটরি (Cloud Firestore):
 * - gwen_brain/meta (ভার্সন, কোটা, গ্লোবাল IQ ও কাউন্টার)
 * - gwen_dictionary (সবার জন্য রিয়েল-টাইম শব্দভাণ্ডার)
 * - gwen_dialogues (অনুমোদিত হলোগ্রাম ট্যাপ ও পরিস্থিতিভিত্তিক সংলাপ)
 * - gwen_rules (IF -> THEN ও ব্যাকরণ নিয়ম)
 * - gwen_verification_queue (অ্যাডমিন-অনলি ভেরিফিকেশন কিউ)
 * - gwen_user_telemetry & gwen_activity_logs (প্রাইভেসি-নিরাপদ রিয়েল-টাইম অবজারভার ডেটা)
 */
class GwenCentralBrainRepository(context: Context) {

    private val appContext = context.applicationContext

    private val db: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId).also {
                FirestoreOfflineHelper.configurePersistentCache(it)
            }
        }.getOrNull()
    }

    data class GlobalBrainMeta(
        val brainVersion: Long = 1L,
        val lastTrainedAtBdt: String = "",
        val lastTrainedByUid: String = "",
        val dailyApiLimit: Int = GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT,
        val todayApiUsed: Int = 0,
        val autoBudget: Int = GwenDailyQuotaManager.computeAutoBudget(GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT),
        val quotaDateBdt: String = BangladeshTime.todayIso(),
        val iqScore: Double = 0.0,
        val totalPoints: Double = 0.0,
        val wordsLearnedCount: Long = 0L,
        val sentencesLearnedCount: Long = 0L,
        val selfApprovedCount: Long = 0L,
        val selfRejectedCount: Long = 0L,
        val sentNotificationsCount: Long = 0L,
        val successfulNotificationsCount: Long = 0L,
        val bufferSuccessCount: Long = 0L,
        val dismissedMuteCount: Long = 0L,
        val ignoredCount: Long = 0L,
        val successRatePct: Double = 0.0,
        val resetEpochVersion: Long = 0L,
        val hologramConfig: HologramConfig = HologramConfig()
    )

    data class HologramConfig(
        val lightIntensity: Float = 1.0f,
        val lightHeight: Float = 1.0f,
        val beamStartWidth: Float = 1.0f,
        val beamEndWidth: Float = 1.0f,
        val lightTransparency: Float = 1.0f,
        val circleSize: Float = 1.0f,
        val gwenScale: Float = 1.0f
    ) {
        fun clamped(): HologramConfig = copy(
            lightIntensity = lightIntensity.coerceIn(0f, 2f),
            lightHeight = lightHeight.coerceIn(0.4f, 1.4f),
            beamStartWidth = beamStartWidth.coerceIn(0.4f, 2f),
            beamEndWidth = beamEndWidth.coerceIn(0.4f, 2f),
            lightTransparency = lightTransparency.coerceIn(0.1f, 1f),
            circleSize = circleSize.coerceIn(0.5f, 2f),
            gwenScale = gwenScale.coerceIn(0.6f, 1.8f)
        )
    }

    data class CentralDictionaryWord(
        val id: String = "",
        val word: String = "",
        val role: String = "phrase",
        val mood: String = "Normal",
        val usage: String = "",
        val meaningHint: String = "",
        val contextTag: String = "GENERAL",
        val source: String = "ADMIN",
        val isApproved: Boolean = true
    )

    data class CentralDialogue(
        val id: String = "",
        val text: String = "",
        val mood: String = "Normal",
        val allowedSituations: List<String> = emptyList(),
        val reusable: Boolean = true,
        val targetRoute: String = "",
        val kind: String = "TAP", // TAP, SITUATIONAL, NOTIFICATION, EASTER_EGG
        val status: String = "approved", // approved, pending, rejected
        val createdBy: String = "ADMIN",
        val updatedAtMs: Long = 0L,
        val timeSlotBdt: String = "ANY",
        val reasonBn: String = ""
    )

    data class CentralRule(
        val id: String = "",
        val title: String = "",
        val ruleType: String = "IF_THEN",
        val condition: String = "",
        val action: String = "",
        val pattern: String = "",
        val mood: String = "Normal",
        val priority: Int = 50,
        val isActive: Boolean = true,
        val createdBy: String = "ADMIN"
    )

    data class VerificationItem(
        val id: String = "",
        val text: String = "",
        val mood: String = "Normal",
        val allowedSituations: List<String> = emptyList(),
        val reusable: Boolean = true,
        val targetRoute: String = "",
        val kind: String = "SITUATIONAL",
        val status: String = "pending", // pending, approved, rejected
        val reason: String = "",
        val createdBy: String = "GWEN",
        val createdDateBdt: String = BangladeshTime.todayIso()
    )

    data class UserTelemetryRecord(
        val userId: String = "",
        val userName: String = "",
        val designation: String = "",
        val dateBdt: String = "",
        val followUpDoneCount: Long = 0L,
        val followUpDueCount: Long = 0L,
        val checkInCompletedCount: Long = 0L,
        val checkInMissedCount: Long = 0L,
        val lastCheckInTimeBdt: String = "",
        val statusCounts: Map<String, Long> = emptyMap(),
        val notifOnTimeCount: Long = 0L,
        val notifBufferCount: Long = 0L,
        val notifIgnoredCount: Long = 0L,
        val notifDismissedOrMutedCount: Long = 0L,
        val gwenTapCount: Long = 0L,
        val gwenMaxTapStreak: Long = 0L,
        val gwenMoodShifts: Long = 0L,
        val errorCount: Long = 0L,
        val gwenHelpScorePct: Double = 0.0,
        val gwenFrictionDetected: Boolean = false
    )

    // --- Real-time listeners ---

    fun observeBrainMeta(): Flow<GlobalBrainMeta?> = callbackFlow {
        val listener = runCatching {
            db?.collection(COL_BRAIN)?.document(DOC_META)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeBrainMeta error", err)
                        return@addSnapshotListener
                    }
                    if (snap == null || !snap.exists()) {
                        trySend(null)
                        return@addSnapshotListener
                    }
                    trySend(
                        GlobalBrainMeta(
                            brainVersion = snap.getLong("brainVersion") ?: 1L,
                            lastTrainedAtBdt = snap.getString("lastTrainedAtBdt").orEmpty(),
                            lastTrainedByUid = snap.getString("lastTrainedByUid").orEmpty(),
                            dailyApiLimit = (snap.getLong("dailyApiLimit") ?: GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT.toLong()).toInt(),
                            todayApiUsed = (snap.getLong("todayApiUsed") ?: 0L).toInt(),
                            autoBudget = (snap.getLong("autoBudget") ?: GwenDailyQuotaManager.computeAutoBudget(GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT).toLong()).toInt(),
                            quotaDateBdt = snap.getString("quotaDateBdt").orEmpty(),
                            iqScore = snap.getDouble("iqScore") ?: 0.0,
                            totalPoints = snap.getDouble("totalPoints") ?: 0.0,
                            wordsLearnedCount = snap.getLong("wordsLearnedCount") ?: 0L,
                            sentencesLearnedCount = snap.getLong("sentencesLearnedCount") ?: 0L,
                            selfApprovedCount = snap.getLong("selfApprovedCount") ?: 0L,
                            selfRejectedCount = snap.getLong("selfRejectedCount") ?: 0L,
                            sentNotificationsCount = snap.getLong("sentNotificationsCount") ?: 0L,
                            successfulNotificationsCount = snap.getLong("successfulNotificationsCount") ?: 0L,
                            bufferSuccessCount = snap.getLong("bufferSuccessCount") ?: 0L,
                            dismissedMuteCount = snap.getLong("dismissedMuteCount") ?: 0L,
                            ignoredCount = snap.getLong("ignoredCount") ?: 0L,
                            successRatePct = snap.getDouble("successRatePct") ?: 0.0,
                            resetEpochVersion = snap.getLong("resetEpochVersion") ?: 0L,
                            hologramConfig = HologramConfig(
                                lightIntensity = (snap.getDouble("holoLightIntensity") ?: 1.0).toFloat(),
                                lightHeight = (snap.getDouble("holoLightHeight") ?: 1.0).toFloat(),
                                beamStartWidth = (snap.getDouble("holoBeamStartWidth") ?: 1.0).toFloat(),
                                beamEndWidth = (snap.getDouble("holoBeamEndWidth") ?: 1.0).toFloat(),
                                lightTransparency = (snap.getDouble("holoLightTransparency") ?: 1.0).toFloat(),
                                circleSize = (snap.getDouble("holoCircleSize") ?: 1.0).toFloat(),
                                gwenScale = (snap.getDouble("holoGwenScale") ?: 1.0).toFloat()
                            ).clamped()
                        )
                    )
                }
        }.getOrNull()
        awaitClose { listener?.remove() }
    }

    fun observeHologramConfig(): Flow<HologramConfig?> = callbackFlow {
        val listener = runCatching {
            db?.collection(COL_BRAIN)?.document(DOC_HOLOGRAM_CONFIG)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeHologramConfig error", err)
                        return@addSnapshotListener
                    }
                    if (snap == null || !snap.exists()) {
                        trySend(null)
                        return@addSnapshotListener
                    }
                    trySend(
                        HologramConfig(
                            lightIntensity = (snap.getDouble("holoLightIntensity") ?: 1.0).toFloat(),
                            lightHeight = (snap.getDouble("holoLightHeight") ?: 1.0).toFloat(),
                            beamStartWidth = (snap.getDouble("holoBeamStartWidth") ?: 1.0).toFloat(),
                            beamEndWidth = (snap.getDouble("holoBeamEndWidth") ?: 1.0).toFloat(),
                            lightTransparency = (snap.getDouble("holoLightTransparency") ?: 1.0).toFloat(),
                            circleSize = (snap.getDouble("holoCircleSize") ?: 1.0).toFloat(),
                            gwenScale = (snap.getDouble("holoGwenScale") ?: 1.0).toFloat()
                        ).clamped()
                    )
                }
        }.getOrNull()
        awaitClose { listener?.remove() }
    }

    fun observeDictionary(): Flow<List<CentralDictionaryWord>> = callbackFlow {
        val listener = runCatching {
            db?.collection(COL_DICTIONARY)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeDictionary error", err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents.orEmpty().mapNotNull { doc ->
                        val word = doc.getString("word").orEmpty()
                        if (word.isBlank()) return@mapNotNull null
                        CentralDictionaryWord(
                            id = doc.getString("id") ?: doc.id,
                            word = word,
                            role = doc.getString("role") ?: "phrase",
                            mood = doc.getString("mood") ?: "Normal",
                            usage = doc.getString("usage").orEmpty(),
                            meaningHint = doc.getString("meaningHint").orEmpty(),
                            contextTag = doc.getString("contextTag") ?: "GENERAL",
                            source = doc.getString("source") ?: "ADMIN",
                            isApproved = doc.getBoolean("isApproved") ?: true
                        )
                    }
                    trySend(list)
                }
        }.getOrNull()
        awaitClose { listener?.remove() }
    }

    fun observeDialogues(): Flow<List<CentralDialogue>> = callbackFlow {
        val listener = runCatching {
            db?.collection(COL_DIALOGUES)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeDialogues error", err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents.orEmpty().mapNotNull { doc ->
                        val text = doc.getString("text").orEmpty()
                        if (text.isBlank()) return@mapNotNull null
                        @Suppress("UNCHECKED_CAST")
                        val sits = (doc.get("allowedSituations") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                        val tsMs = doc.getLong("updatedAtMs")
                            ?: doc.getTimestamp("updatedAt")?.toDate()?.time
                            ?: 0L
                        CentralDialogue(
                            id = doc.getString("id") ?: doc.id,
                            text = text,
                            mood = doc.getString("mood") ?: "Normal",
                            allowedSituations = sits,
                            reusable = doc.getBoolean("reusable") ?: true,
                            targetRoute = doc.getString("targetRoute").orEmpty(),
                            kind = doc.getString("kind") ?: "TAP",
                            status = doc.getString("status") ?: "approved",
                            createdBy = doc.getString("createdBy") ?: "ADMIN",
                            updatedAtMs = tsMs,
                            timeSlotBdt = doc.getString("timeSlotBdt").orEmpty().ifBlank { "ANY" },
                            reasonBn = doc.getString("reasonBn").orEmpty()
                        )
                    }.sortedByDescending { it.updatedAtMs }
                    trySend(list)
                }
        }.getOrNull()
        awaitClose { listener?.remove() }
    }

    fun observeRules(): Flow<List<CentralRule>> = callbackFlow {
        val listener = runCatching {
            db?.collection(COL_RULES)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeRules error", err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents.orEmpty().mapNotNull { doc ->
                        val title = doc.getString("title").orEmpty()
                        val pattern = doc.getString("pattern").orEmpty()
                        if (title.isBlank() || pattern.isBlank()) return@mapNotNull null
                        CentralRule(
                            id = doc.getString("id") ?: doc.id,
                            title = title,
                            ruleType = doc.getString("ruleType") ?: "IF_THEN",
                            condition = doc.getString("condition").orEmpty(),
                            action = doc.getString("action").orEmpty(),
                            pattern = pattern,
                            mood = doc.getString("mood") ?: "Normal",
                            priority = (doc.getLong("priority") ?: 50L).toInt(),
                            isActive = doc.getBoolean("isActive") ?: true,
                            createdBy = doc.getString("createdBy") ?: "ADMIN"
                        )
                    }.sortedByDescending { it.priority }
                    trySend(list)
                }
        }.getOrNull()
        awaitClose { listener?.remove() }
    }

    fun observeVerificationQueue(): Flow<List<VerificationItem>> = callbackFlow {
        val listener = runCatching {
            db?.collection(COL_VERIFICATION_QUEUE)
                ?.orderBy("updatedAt", Query.Direction.DESCENDING)
                ?.limit(100)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeVerificationQueue error", err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents.orEmpty().mapNotNull { doc ->
                        val text = doc.getString("text").orEmpty()
                        if (text.isBlank()) return@mapNotNull null
                        @Suppress("UNCHECKED_CAST")
                        val sits = (doc.get("allowedSituations") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                        VerificationItem(
                            id = doc.getString("id") ?: doc.id,
                            text = text,
                            mood = doc.getString("mood") ?: "Normal",
                            allowedSituations = sits,
                            reusable = doc.getBoolean("reusable") ?: true,
                            targetRoute = doc.getString("targetRoute").orEmpty(),
                            kind = doc.getString("kind") ?: "SITUATIONAL",
                            status = doc.getString("status") ?: "pending",
                            reason = doc.getString("reason").orEmpty(),
                            createdBy = doc.getString("createdBy") ?: "GWEN",
                            createdDateBdt = doc.getString("createdDateBdt").orEmpty()
                        )
                    }
                    trySend(list)
                }
        }.getOrNull()
        awaitClose { listener?.remove() }
    }

    fun observeAllUserTelemetry(): Flow<List<UserTelemetryRecord>> = callbackFlow {
        val listener = runCatching {
            db?.collection(COL_USER_TELEMETRY)
                ?.addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeAllUserTelemetry error", err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents.orEmpty().map { doc ->
                        @Suppress("UNCHECKED_CAST")
                        val rawStatus = (doc.get("statusCounts") as? Map<*, *>)
                            ?.mapNotNull { (k, v) ->
                                val key = k as? String ?: return@mapNotNull null
                                val value = (v as? Number)?.toLong() ?: return@mapNotNull null
                                key to value
                            }?.toMap().orEmpty()
                        UserTelemetryRecord(
                            userId = doc.getString("userId") ?: doc.id,
                            userName = doc.getString("userName").orEmpty(),
                            designation = doc.getString("designation").orEmpty(),
                            dateBdt = doc.getString("dateBdt").orEmpty(),
                            followUpDoneCount = doc.getLong("followUpDoneCount") ?: 0L,
                            followUpDueCount = doc.getLong("followUpDueCount") ?: 0L,
                            checkInCompletedCount = doc.getLong("checkInCompletedCount") ?: 0L,
                            checkInMissedCount = doc.getLong("checkInMissedCount") ?: 0L,
                            lastCheckInTimeBdt = doc.getString("lastCheckInTimeBdt").orEmpty(),
                            statusCounts = rawStatus,
                            notifOnTimeCount = doc.getLong("notifOnTimeCount") ?: 0L,
                            notifBufferCount = doc.getLong("notifBufferCount") ?: 0L,
                            notifIgnoredCount = doc.getLong("notifIgnoredCount") ?: 0L,
                            notifDismissedOrMutedCount = doc.getLong("notifDismissedOrMutedCount") ?: 0L,
                            gwenTapCount = doc.getLong("gwenTapCount") ?: 0L,
                            gwenMaxTapStreak = doc.getLong("gwenMaxTapStreak") ?: 0L,
                            gwenMoodShifts = doc.getLong("gwenMoodShifts") ?: 0L,
                            errorCount = doc.getLong("errorCount") ?: 0L,
                            gwenHelpScorePct = doc.getDouble("gwenHelpScorePct") ?: 0.0,
                            gwenFrictionDetected = doc.getBoolean("gwenFrictionDetected") ?: false
                        )
                    }
                    trySend(list)
                }
        }.getOrNull()
        awaitClose { listener?.remove() }
    }

    // --- Telemetry Sync (any signed-in user writes own telemetry) ---

    suspend fun flushTelemetryToFirestore() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val firestore = db ?: return
        val snap = AppActivityObserver.getCurrentSnapshot()
        val data = hashMapOf<String, Any>(
            "userId" to uid,
            "userName" to snap.userName.take(120),
            "designation" to snap.designation.take(20),
            "dateBdt" to snap.dateBdt,
            "screenVisits" to snap.screenVisits,
            "screenDurationsSec" to snap.screenDurationsSec,
            "followUpDoneCount" to snap.followUpDoneCount,
            "followUpDueCount" to snap.followUpDueCount,
            "checkInCompletedCount" to snap.checkInCompletedCount,
            "checkInMissedCount" to snap.checkInMissedCount,
            "lastCheckInTimeBdt" to snap.lastCheckInTimeBdt.take(40),
            "statusCounts" to snap.statusCounts,
            "notifOnTimeCount" to snap.notifOnTimeCount,
            "notifBufferCount" to snap.notifBufferCount,
            "notifIgnoredCount" to snap.notifIgnoredCount,
            "notifDismissedOrMutedCount" to snap.notifDismissedOrMutedCount,
            "gwenTapCount" to snap.gwenTapCount,
            "gwenMaxTapStreak" to snap.gwenMaxTapStreak,
            "gwenMoodShifts" to snap.gwenMoodShifts,
            "effectiveDialogueTypes" to snap.effectiveDialogueTypes,
            "errorCount" to snap.errorCount,
            "recentErrors" to snap.recentErrors.take(20),
            "gwenHelpScorePct" to snap.gwenHelpScorePct,
            "gwenFrictionDetected" to snap.gwenFrictionDetected,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        runCatching {
            firestore.collection(COL_USER_TELEMETRY).document(uid)
                .set(data, SetOptions.merge())
                .await()
        }.onFailure { Log.w(TAG, "flushTelemetry summary failed", it) }

        val logs = AppActivityObserver.drainPendingLogs()
        if (logs.isNotEmpty()) {
            runCatching {
                val batch = firestore.batch()
                logs.takeLast(20).forEach { log ->
                    val logData = hashMapOf<String, Any>(
                        "id" to log.id,
                        "userId" to uid,
                        "eventType" to log.eventType,
                        "route" to log.route,
                        "durationSec" to log.durationSec,
                        "reactionType" to log.reactionType,
                        "mood" to log.mood,
                        "dialogueType" to log.dialogueType,
                        "summary" to log.summary,
                        "dateBdt" to log.dateBdt,
                        "timeBdt" to log.timeBdt,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(firestore.collection(COL_ACTIVITY_LOGS).document(log.id), logData)
                }
                batch.commit().await()
            }.onFailure { Log.w(TAG, "flushTelemetry logs failed", it) }
        }
    }

    suspend fun fetchTelemetrySummaryForTraining(): String {
        val firestore = db ?: return ""
        return runCatching {
            val users = firestore.collection(COL_USER_TELEMETRY).limit(50).get().await()
            val logs = firestore.collection(COL_ACTIVITY_LOGS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .get()
                .await()
            val sb = StringBuilder()
            sb.append("মোট টেলিমেট্রি ইউজার: ${users.size()}\n")
            users.documents.take(15).forEach { d ->
                val name = d.getString("userName").orEmpty().ifBlank { "ব্যবহারকারী" }
                val fuDone = d.getLong("followUpDoneCount") ?: 0L
                val fuDue = d.getLong("followUpDueCount") ?: 0L
                val onTime = d.getLong("notifOnTimeCount") ?: 0L
                val buf = d.getLong("notifBufferCount") ?: 0L
                val ign = d.getLong("notifIgnoredCount") ?: 0L
                val dis = d.getLong("notifDismissedOrMutedCount") ?: 0L
                val help = d.getDouble("gwenHelpScorePct") ?: 0.0
                val friction = d.getBoolean("gwenFrictionDetected") ?: false
                sb.append("- $name: ফলোআপ সম্পন্ন=$fuDone, বাকি=$fuDue, নোটিফ অনটাইম=$onTime/বাফার=$buf/ইগনোর=$ign/মিউট=$dis, সহায়তা=${help.toInt()}%, বাধা=$friction\n")
            }
            sb.append("সাম্প্রতিক লগ: ${logs.size()} টি\n")
            logs.documents.take(15).forEach { l ->
                val evt = l.getString("eventType").orEmpty()
                val sum = l.getString("summary").orEmpty()
                sb.append("  * [$evt] $sum\n")
            }
            sb.toString()
        }.getOrDefault("")
    }

    // --- Admin writes (global brain, dictionary, dialogues, rules, verification queue) ---

    private fun sanitizeDocId(raw: String, prefix: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "${prefix}_${UUID.randomUUID().toString().take(10)}" }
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

    suspend fun pushBrainMetaFromLocal(incrementVersion: Boolean = false): Result<Unit> {
        val authUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            ?: return Result.failure(SecurityException("Not signed in"))
        val uid = authUser.uid
        val quota = GwenDailyQuotaManager.getInstance(appContext).getSnapshot()
        val iq = GwenPointIqEngine.getInstance(appContext).refresh()
        return ensureAdminAndWrite { firestore ->
            val docRef = firestore.collection(COL_BRAIN).document(DOC_META)
            val currentVersion = runCatching {
                docRef.get().await().getLong("brainVersion") ?: 1L
            }.getOrDefault(1L)
            val nextVersion = if (incrementVersion) currentVersion + 1L else currentVersion.coerceAtLeast(1L)
            val data = hashMapOf<String, Any>(
                "brainVersion" to nextVersion,
                "lastTrainedAt" to FieldValue.serverTimestamp(),
                "lastTrainedAtBdt" to quota.lastAutoTrainTimeBdt.ifBlank { "${BangladeshTime.todayIso()} ${BangladeshTime.formatNowTimeBn()}" }.take(60),
                "lastTrainedByUid" to uid,
                "dailyApiLimit" to quota.dailyApiLimit.coerceIn(1, 5000),
                "todayApiUsed" to quota.todayApiUsed.coerceAtLeast(0),
                "autoBudget" to quota.autoBudget.coerceAtLeast(0),
                "quotaDateBdt" to quota.dateBdt.take(20),
                "iqScore" to iq.iqScore.coerceIn(0.0, 160.0),
                "totalPoints" to iq.totalPoints.coerceAtLeast(0.0),
                "wordsLearnedCount" to 0L,
                "sentencesLearnedCount" to iq.sentencesLearnedCount.coerceAtLeast(0L),
                "selfApprovedCount" to iq.selfApprovedCount.coerceAtLeast(0L),
                "selfRejectedCount" to iq.selfRejectedCount.coerceAtLeast(0L),
                "sentNotificationsCount" to iq.sentNotificationsCount.coerceAtLeast(0L),
                "successfulNotificationsCount" to iq.successfulNotificationsCount.coerceAtLeast(0L),
                "bufferSuccessCount" to iq.bufferSuccessCount.coerceAtLeast(0L),
                "dismissedMuteCount" to iq.dismissedMuteCount.coerceAtLeast(0L),
                "ignoredCount" to iq.ignoredCount.coerceAtLeast(0L),
                "successRatePct" to iq.successRatePct.coerceIn(0.0, 100.0),
                "resetEpochVersion" to GwenPointIqEngine.CLEAN_RESET_VERSION,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(data, SetOptions.merge()).await()
        }
    }

    /**
     * অ্যাডমিনের মাধ্যমে কেবল একবার (resetEpochVersion < targetVersion হলে) গ্লোবাল সংলাপ,
     * ডিকশনারি, টেমপ্লেট ও ভেরিফিকেশন কিউ মুছে IQ ০ থেকে নতুন শুরু করে।
     * একবার সম্পন্ন হলে resetEpochVersion = 2 সেট হয়, তাই ভবিষ্যতে অ্যাপ আপডেটে আর কখনো রিসেট হবে না।
     */
    suspend fun performOneTimeGlobalCleanResetIfNeeded(
        targetVersion: Long = GwenPointIqEngine.CLEAN_RESET_VERSION
    ): Result<Boolean> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val metaRef = firestore.collection(COL_BRAIN).document(DOC_META)
        val cloudVersion = runCatching {
            metaRef.get().await().getLong("resetEpochVersion") ?: 0L
        }.getOrDefault(0L)
        if (cloudVersion >= targetVersion) {
            return Result.success(false)
        }
        val res = ensureAdminAndWrite { fs ->
            val collectionsToClear = listOf(
                COL_DIALOGUES,
                COL_DICTIONARY,
                COL_VERIFICATION_QUEUE,
                "gwen_templates"
            )
            collectionsToClear.forEach { col ->
                val snap = fs.collection(col).get().await()
                if (snap.documents.isNotEmpty()) {
                    snap.documents.chunked(400).forEach { chunk ->
                        val batch = fs.batch()
                        chunk.forEach { batch.delete(it.reference) }
                        batch.commit().await()
                    }
                }
            }
            val resetData = hashMapOf<String, Any>(
                "resetEpochVersion" to targetVersion,
                "iqScore" to 0.0,
                "totalPoints" to 0.0,
                "wordsLearnedCount" to 0L,
                "sentencesLearnedCount" to 0L,
                "selfApprovedCount" to 0L,
                "selfRejectedCount" to 0L,
                "sentNotificationsCount" to 0L,
                "successfulNotificationsCount" to 0L,
                "bufferSuccessCount" to 0L,
                "dismissedMuteCount" to 0L,
                "ignoredCount" to 0L,
                "successRatePct" to 0.0,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            fs.collection(COL_BRAIN).document(DOC_META).set(resetData, SetOptions.merge()).await()
        }
        return res.map { true }
    }

    private fun roundHolo(v: Float): Double =
        kotlin.math.round(v.toDouble() * 100.0) / 100.0

    suspend fun saveHologramConfig(config: HologramConfig): Result<Unit> {
        val safe = config.clamped()
        return ensureAdminAndWrite { firestore ->
            val docRef = firestore.collection(COL_BRAIN).document(DOC_HOLOGRAM_CONFIG)
            val data = hashMapOf<String, Any>(
                "holoLightIntensity" to roundHolo(safe.lightIntensity),
                "holoLightHeight" to roundHolo(safe.lightHeight),
                "holoBeamStartWidth" to roundHolo(safe.beamStartWidth),
                "holoBeamEndWidth" to roundHolo(safe.beamEndWidth),
                "holoLightTransparency" to roundHolo(safe.lightTransparency),
                "holoCircleSize" to roundHolo(safe.circleSize),
                "holoGwenScale" to roundHolo(safe.gwenScale),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(data).await()
        }
    }

    suspend fun saveDictionaryWord(word: CentralDictionaryWord): Result<Unit> {
        val id = sanitizeDocId(word.id, "w")
        val safeWord = word.word.trim().take(120)
        if (safeWord.isBlank()) return Result.failure(IllegalArgumentException("শব্দ খালি রাখা যাবে না"))
        return ensureAdminAndWrite { firestore ->
            val data = hashMapOf<String, Any>(
                "id" to id,
                "word" to safeWord,
                "role" to word.role.trim().ifBlank { "phrase" }.take(40),
                "mood" to word.mood.trim().ifBlank { "Normal" }.take(40),
                "usage" to word.usage.trim().take(300),
                "meaningHint" to word.meaningHint.trim().take(300),
                "contextTag" to word.contextTag.trim().ifBlank { "GENERAL" }.take(60),
                "source" to word.source.trim().ifBlank { "ADMIN" }.take(60),
                "isApproved" to word.isApproved,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.collection(COL_DICTIONARY).document(id).set(data, SetOptions.merge()).await()
        }
    }

    suspend fun deleteDictionaryWord(wordId: String): Result<Unit> {
        val id = sanitizeDocId(wordId, "w")
        return ensureAdminAndWrite { firestore ->
            firestore.collection(COL_DICTIONARY).document(id).delete().await()
        }
    }

    suspend fun saveDialogue(dialogue: CentralDialogue): Result<Unit> {
        val id = sanitizeDocId(dialogue.id, "dlg")
        val safeText = dialogue.text.trim().take(2000)
        if (safeText.isBlank()) return Result.failure(IllegalArgumentException("সংলাপ খালি রাখা যাবে না"))
        val status = dialogue.status.lowercase().let { if (it in setOf("approved", "pending", "rejected")) it else "approved" }
        val kind = dialogue.kind.uppercase().let { if (it in setOf("TAP", "SITUATIONAL", "NOTIFICATION", "EASTER_EGG")) it else "TAP" }
        return ensureAdminAndWrite { firestore ->
            val data = hashMapOf<String, Any>(
                "id" to id,
                "text" to safeText,
                "mood" to dialogue.mood.trim().ifBlank { "Normal" }.take(40),
                "allowedSituations" to dialogue.allowedSituations.take(20),
                "reusable" to dialogue.reusable,
                "targetRoute" to dialogue.targetRoute.trim().take(80),
                "kind" to kind,
                "status" to status,
                "createdBy" to dialogue.createdBy.trim().ifBlank { "ADMIN" }.take(60),
                "timeSlotBdt" to dialogue.timeSlotBdt.trim().ifBlank { "ANY" }.take(40),
                "reasonBn" to dialogue.reasonBn.trim().take(500),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.collection(COL_DIALOGUES).document(id).set(data, SetOptions.merge()).await()
        }
    }

    suspend fun deleteDialogue(dialogueId: String): Result<Unit> {
        val id = sanitizeDocId(dialogueId, "dlg")
        return ensureAdminAndWrite { firestore ->
            firestore.collection(COL_DIALOGUES).document(id).delete().await()
        }
    }

    suspend fun saveRule(rule: CentralRule): Result<Unit> {
        val id = sanitizeDocId(rule.id, "rule")
        val safeTitle = rule.title.trim().take(160)
        val safePattern = rule.pattern.trim().take(1000)
        if (safeTitle.isBlank() || safePattern.isBlank()) {
            return Result.failure(IllegalArgumentException("শিরোনাম ও প্যাটার্ন খালি রাখা যাবে না"))
        }
        return ensureAdminAndWrite { firestore ->
            val data = hashMapOf<String, Any>(
                "id" to id,
                "title" to safeTitle,
                "ruleType" to rule.ruleType.trim().ifBlank { "IF_THEN" }.take(40),
                "condition" to rule.condition.trim().take(500),
                "action" to rule.action.trim().take(500),
                "pattern" to safePattern,
                "mood" to rule.mood.trim().ifBlank { "Normal" }.take(40),
                "priority" to rule.priority.coerceIn(0, 100),
                "isActive" to rule.isActive,
                "createdBy" to rule.createdBy.trim().ifBlank { "ADMIN" }.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.collection(COL_RULES).document(id).set(data, SetOptions.merge()).await()
        }
    }

    suspend fun deleteRule(ruleId: String): Result<Unit> {
        val id = sanitizeDocId(ruleId, "rule")
        return ensureAdminAndWrite { firestore ->
            firestore.collection(COL_RULES).document(id).delete().await()
        }
    }

    suspend fun enqueueVerificationItem(item: VerificationItem): Result<Unit> {
        val id = sanitizeDocId(item.id, "vq")
        val safeText = item.text.trim().take(2000)
        if (safeText.isBlank()) return Result.failure(IllegalArgumentException("টেক্সট খালি রাখা যাবে না"))
        val kind = item.kind.uppercase().let { if (it in setOf("TAP", "SITUATIONAL", "NOTIFICATION", "EASTER_EGG")) it else "SITUATIONAL" }
        return ensureAdminAndWrite { firestore ->
            val data = hashMapOf<String, Any>(
                "id" to id,
                "text" to safeText,
                "mood" to item.mood.trim().ifBlank { "Normal" }.take(40),
                "allowedSituations" to item.allowedSituations.take(20),
                "reusable" to item.reusable,
                "targetRoute" to item.targetRoute.trim().take(80),
                "kind" to kind,
                "status" to "pending",
                "reason" to item.reason.trim().take(500),
                "createdBy" to item.createdBy.trim().ifBlank { "GWEN" }.take(60),
                "createdDateBdt" to item.createdDateBdt.ifBlank { BangladeshTime.todayIso() }.take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.collection(COL_VERIFICATION_QUEUE).document(id).set(data, SetOptions.merge()).await()
        }
    }

    suspend fun updateVerificationItemText(item: VerificationItem, newText: String, newMood: String = item.mood): Result<Unit> {
        val id = sanitizeDocId(item.id, "vq")
        return ensureAdminAndWrite { firestore ->
            firestore.collection(COL_VERIFICATION_QUEUE).document(id).set(
                hashMapOf<String, Any>(
                    "text" to newText.trim().take(2000),
                    "mood" to newMood.trim().ifBlank { "Normal" }.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }
    }

    suspend fun approveVerificationItem(item: VerificationItem, editedText: String = item.text): Result<Unit> {
        val safeItemId = sanitizeDocId(item.id, "vq")
        val finalText = editedText.trim().ifBlank { item.text.trim() }.take(2000)
        if (finalText.isBlank()) return Result.failure(IllegalArgumentException("টেক্সট খালি রাখা যাবে না"))
        val res = ensureAdminAndWrite { firestore ->
            val dlgId = sanitizeDocId("dlg_$safeItemId", "dlg")
            val dlgData = hashMapOf<String, Any>(
                "id" to dlgId,
                "text" to finalText,
                "mood" to item.mood.trim().ifBlank { "Normal" }.take(40),
                "allowedSituations" to item.allowedSituations.take(20),
                "reusable" to item.reusable,
                "targetRoute" to item.targetRoute.trim().take(80),
                "kind" to item.kind.uppercase().let { if (it in setOf("TAP", "SITUATIONAL", "NOTIFICATION", "EASTER_EGG")) it else "SITUATIONAL" },
                "status" to "approved",
                "createdBy" to item.createdBy.trim().ifBlank { "GWEN" }.take(60),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = firestore.batch()
            batch.set(firestore.collection(COL_DIALOGUES).document(dlgId), dlgData, SetOptions.merge())
            batch.set(
                firestore.collection(COL_VERIFICATION_QUEUE).document(safeItemId),
                hashMapOf<String, Any>(
                    "text" to finalText,
                    "status" to "approved",
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            batch.commit().await()
        }
        if (res.isSuccess) {
            GwenPointIqEngine.getInstance(appContext).recordSelfSentenceApproved()
            pushBrainMetaFromLocal(incrementVersion = true)
        }
        return res
    }

    suspend fun rejectVerificationItem(item: VerificationItem, reason: String = ""): Result<Unit> {
        val safeItemId = sanitizeDocId(item.id, "vq")
        val res = ensureAdminAndWrite { firestore ->
            firestore.collection(COL_VERIFICATION_QUEUE).document(safeItemId).set(
                hashMapOf<String, Any>(
                    "status" to "rejected",
                    "reason" to reason.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }
        if (res.isSuccess) {
            GwenPointIqEngine.getInstance(appContext).recordSelfSentenceRejected()
            pushBrainMetaFromLocal(incrementVersion = false)
        }
        return res
    }

    suspend fun deleteVerificationItem(itemId: String): Result<Unit> {
        val safeItemId = sanitizeDocId(itemId, "vq")
        return ensureAdminAndWrite { firestore ->
            firestore.collection(COL_VERIFICATION_QUEUE).document(safeItemId).delete().await()
        }
    }

    companion object {
        private const val TAG = "GwenCentralBrainRepo"
        const val COL_BRAIN = "gwen_brain"
        const val DOC_META = "meta"
        const val DOC_HOLOGRAM_CONFIG = "hologram_config"
        const val COL_DICTIONARY = "gwen_dictionary"
        const val COL_DIALOGUES = "gwen_dialogues"
        const val COL_RULES = "gwen_rules"
        const val COL_VERIFICATION_QUEUE = "gwen_verification_queue"
        const val COL_USER_TELEMETRY = "gwen_user_telemetry"
        const val COL_ACTIVITY_LOGS = "gwen_activity_logs"
    }
}
