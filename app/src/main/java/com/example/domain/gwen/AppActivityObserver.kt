package com.example.domain.gwen

import android.util.Log
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToLong

/**
 * প্রাইভেসি-নিরাপদ রিয়েল-টাইম অ্যাক্টিভিটি অবজারভার (`AppActivityObserver`):
 * - ব্যবহারকারীর কোনো প্রস্পেক্টের নাম বা ফোন নম্বর কখনোই সংগ্রহ বা পাঠায় না।
 * - স্ক্রিন ভিজিট সংখ্যা ও সময়, ফলোআপ সংখ্যা, চেক-ইন সম্পন্ন/মিসড, প্রস্পেক্ট স্ট্যাটাস কাউন্ট,
 *   নোটিফিকেশন রিঅ্যাকশন, গোয়েন ইন্টারঅ্যাকশন এবং অ্যাপ এরর সামারি সংগ্রহ করে।
 * - বাংলাদেশ তারিখ (Asia/Dhaka) অনুযায়ী প্রতিদিন রিসেট হয়।
 */
object AppActivityObserver {

    private const val TAG = "AppActivityObserver"
    private const val MAX_ERRORS = 15
    private const val MAX_PENDING_LOGS = 40

    private val BD_PHONE_REGEX = Regex("(\\+?88)?01[3-9][0-9\\-\\s]{8,11}")
    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

    data class TelemetrySnapshot(
        val userId: String = "",
        val userName: String = "",
        val designation: String = "",
        val dateBdt: String = BangladeshTime.todayIso(),
        val screenVisits: Map<String, Long> = emptyMap(),
        val screenDurationsSec: Map<String, Long> = emptyMap(),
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
        val effectiveDialogueTypes: Map<String, Long> = emptyMap(),
        val errorCount: Long = 0L,
        val recentErrors: List<String> = emptyList(),
        val gwenHelpScorePct: Double = 0.0,
        val gwenFrictionDetected: Boolean = false
    )

    data class ActivityTelemetryLog(
        val id: String,
        val userId: String,
        val eventType: String,
        val route: String = "",
        val durationSec: Long = 0L,
        val reactionType: String = "",
        val mood: String = "",
        val dialogueType: String = "",
        val summary: String = "",
        val dateBdt: String = BangladeshTime.todayIso(),
        val timeBdt: String = BangladeshTime.formatNowTimeBn()
    )

    @Volatile
    private var currentDateBdt: String = BangladeshTime.todayIso()

    @Volatile
    private var activeUserId: String = ""

    @Volatile
    private var activeUserName: String = ""

    @Volatile
    private var activeDesignation: String = ""

    @Volatile
    private var currentRoute: String = ""

    @Volatile
    private var currentRouteEnterMs: Long = 0L

    private val screenVisits = ConcurrentHashMap<String, AtomicLong>()
    private val screenDurationsSec = ConcurrentHashMap<String, AtomicLong>()
    private val statusCounts = ConcurrentHashMap<String, AtomicLong>()
    private val effectiveDialogueTypes = ConcurrentHashMap<String, AtomicLong>()
    private val recentErrors = ArrayDeque<String>()
    private val pendingLogs = ArrayDeque<ActivityTelemetryLog>()

    private val followUpDoneCount = AtomicLong(0L)
    private val followUpDueCount = AtomicLong(0L)
    private val checkInCompletedCount = AtomicLong(0L)
    private val checkInMissedCount = AtomicLong(0L)
    @Volatile private var lastCheckInTimeBdt: String = ""

    private val notifOnTimeCount = AtomicLong(0L)
    private val notifBufferCount = AtomicLong(0L)
    private val notifIgnoredCount = AtomicLong(0L)
    private val notifDismissedOrMutedCount = AtomicLong(0L)

    private val gwenTapCount = AtomicLong(0L)
    private val gwenMaxTapStreak = AtomicInteger(0)
    private val gwenMoodShifts = AtomicLong(0L)
    private val errorCount = AtomicLong(0L)

    private val _snapshotFlow = MutableStateFlow(TelemetrySnapshot())
    val snapshotFlow: StateFlow<TelemetrySnapshot> = _snapshotFlow.asStateFlow()

    @Synchronized
    fun bindUser(userId: String, userName: String = "", designation: String = "") {
        ensureSameDayLocked()
        activeUserId = userId.trim()
        if (userName.isNotBlank()) activeUserName = userName.trim().take(120)
        if (designation.isNotBlank()) activeDesignation = designation.trim().take(20)
        publishSnapshotLocked()
    }

    @Synchronized
    fun onScreenEntered(route: String, nowMs: Long = BangladeshTime.nowEpochMs()) {
        ensureSameDayLocked()
        val clean = route.trim().ifBlank { "home" }.take(80)
        if (currentRoute.isNotBlank() && currentRouteEnterMs > 0L && currentRoute != clean) {
            val elapsedSec = ((nowMs - currentRouteEnterMs) / 1000L).coerceIn(0L, 3600L)
            if (elapsedSec > 0L) {
                screenDurationsSec.getOrPut(currentRoute) { AtomicLong(0L) }.addAndGet(elapsedSec)
                enqueueLogLocked(
                    eventType = "SCREEN_DURATION",
                    route = currentRoute,
                    durationSec = elapsedSec,
                    summary = "স্ক্রিনে সময়: $currentRoute (${elapsedSec}সে)"
                )
            }
        }
        currentRoute = clean
        currentRouteEnterMs = nowMs
        screenVisits.getOrPut(clean) { AtomicLong(0L) }.incrementAndGet()
        enqueueLogLocked(
            eventType = "SCREEN_VISIT",
            route = clean,
            summary = "স্ক্রিন ভিজিট: $clean"
        )
        publishSnapshotLocked()
    }

    @Synchronized
    fun updateProspectStatusCounts(counts: Map<String, Int>, followUpDue: Int, followUpDoneToday: Int) {
        ensureSameDayLocked()
        statusCounts.clear()
        counts.forEach { (k, v) ->
            val safeKey = k.trim().uppercase().take(40)
            if (safeKey.isNotBlank() && v >= 0) {
                statusCounts[safeKey] = AtomicLong(v.toLong())
            }
        }
        followUpDueCount.set(followUpDue.coerceAtLeast(0).toLong())
        followUpDoneCount.set(followUpDoneToday.coerceAtLeast(0).toLong())
        publishSnapshotLocked()
    }

    @Synchronized
    fun recordFollowUpDone() {
        ensureSameDayLocked()
        followUpDoneCount.incrementAndGet()
        enqueueLogLocked(eventType = "FOLLOW_UP_DONE", summary = "ফলোআপ সম্পন্ন")
        publishSnapshotLocked()
    }

    @Synchronized
    fun recordCheckIn(completed: Boolean, timeBdt: String = BangladeshTime.formatNowTimeBn()) {
        ensureSameDayLocked()
        if (completed) {
            checkInCompletedCount.incrementAndGet()
            lastCheckInTimeBdt = timeBdt.take(40)
            enqueueLogLocked(eventType = "CHECK_IN_COMPLETED", summary = "চেক-ইন সম্পন্ন: $lastCheckInTimeBdt")
        } else {
            checkInMissedCount.incrementAndGet()
            enqueueLogLocked(eventType = "CHECK_IN_MISSED", summary = "চেক-ইন মিসড")
        }
        publishSnapshotLocked()
    }

    @Synchronized
    fun recordNotificationReaction(reactionType: String, dialogueType: String = "NOTIFICATION") {
        ensureSameDayLocked()
        val normalized = when (reactionType.trim().uppercase()) {
            "ON_TIME" -> {
                notifOnTimeCount.incrementAndGet()
                "ON_TIME"
            }
            "BUFFER" -> {
                notifBufferCount.incrementAndGet()
                "BUFFER"
            }
            "IGNORED" -> {
                notifIgnoredCount.incrementAndGet()
                "IGNORED"
            }
            "DISMISSED_OR_MUTED", "DISMISSED", "MUTED" -> {
                notifDismissedOrMutedCount.incrementAndGet()
                "DISMISSED_OR_MUTED"
            }
            else -> ""
        }
        if (normalized.isNotBlank()) {
            if (normalized == "ON_TIME" || normalized == "BUFFER") {
                val cleanDlg = dialogueType.trim().ifBlank { "NOTIFICATION" }.take(60)
                effectiveDialogueTypes.getOrPut(cleanDlg) { AtomicLong(0L) }.incrementAndGet()
            }
            enqueueLogLocked(
                eventType = "NOTIF_REACTION",
                reactionType = normalized,
                dialogueType = dialogueType.take(60),
                summary = "নোটিফিকেশন রিঅ্যাকশন: $normalized"
            )
        }
        publishSnapshotLocked()
    }

    @Synchronized
    fun recordGwenInteraction(
        tapStreak: Int,
        mood: String,
        moodShifted: Boolean = false,
        dialogueType: String = "TAP"
    ) {
        ensureSameDayLocked()
        gwenTapCount.incrementAndGet()
        if (tapStreak > gwenMaxTapStreak.get()) {
            gwenMaxTapStreak.set(tapStreak)
        }
        if (moodShifted) {
            gwenMoodShifts.incrementAndGet()
        }
        val cleanDlg = dialogueType.trim().ifBlank { "TAP" }.take(60)
        effectiveDialogueTypes.getOrPut(cleanDlg) { AtomicLong(0L) }.incrementAndGet()
        enqueueLogLocked(
            eventType = "GWEN_INTERACTION",
            mood = mood.take(40),
            dialogueType = cleanDlg,
            summary = "গোয়েন ট্যাপ স্ট্রিক=$tapStreak, মুড=$mood"
        )
        publishSnapshotLocked()
    }

    @Synchronized
    fun recordError(errorSummary: String) {
        ensureSameDayLocked()
        val safe = sanitizePrivacy(errorSummary)
        if (safe.isBlank()) return
        errorCount.incrementAndGet()
        recentErrors.addLast(safe)
        while (recentErrors.size > MAX_ERRORS) recentErrors.removeFirst()
        enqueueLogLocked(eventType = "APP_ERROR", summary = safe)
        publishSnapshotLocked()
    }

    /**
     * প্রাইভেসি স্যানিটাইজার: ফোন নম্বর, ইমেইল, API কি এবং ব্যক্তিগত বিবরণ মুছে দেয়।
     */
    fun sanitizePrivacy(raw: String): String {
        if (raw.isBlank()) return ""
        val noSecrets = FocusAiStateSnapshotEngine.sanitizeText(raw)
        return BD_PHONE_REGEX.replace(noSecrets, "[PHONE]")
            .let { EMAIL_REGEX.replace(it, "[EMAIL]") }
            .trim()
            .take(240)
    }

    @Synchronized
    fun getCurrentSnapshot(): TelemetrySnapshot {
        ensureSameDayLocked()
        return buildSnapshotLocked()
    }

    @Synchronized
    fun drainPendingLogs(): List<ActivityTelemetryLog> {
        val out = pendingLogs.toList()
        pendingLogs.clear()
        return out
    }

    @Synchronized
    fun resetForTest() {
        currentDateBdt = BangladeshTime.todayIso()
        activeUserId = ""
        activeUserName = ""
        activeDesignation = ""
        currentRoute = ""
        currentRouteEnterMs = 0L
        screenVisits.clear()
        screenDurationsSec.clear()
        statusCounts.clear()
        effectiveDialogueTypes.clear()
        recentErrors.clear()
        pendingLogs.clear()
        followUpDoneCount.set(0L)
        followUpDueCount.set(0L)
        checkInCompletedCount.set(0L)
        checkInMissedCount.set(0L)
        lastCheckInTimeBdt = ""
        notifOnTimeCount.set(0L)
        notifBufferCount.set(0L)
        notifIgnoredCount.set(0L)
        notifDismissedOrMutedCount.set(0L)
        gwenTapCount.set(0L)
        gwenMaxTapStreak.set(0)
        gwenMoodShifts.set(0L)
        errorCount.set(0L)
        _snapshotFlow.value = TelemetrySnapshot()
    }

    private fun ensureSameDayLocked() {
        val today = BangladeshTime.todayIso()
        if (today != currentDateBdt) {
            currentDateBdt = today
            screenVisits.clear()
            screenDurationsSec.clear()
            effectiveDialogueTypes.clear()
            recentErrors.clear()
            followUpDoneCount.set(0L)
            checkInCompletedCount.set(0L)
            checkInMissedCount.set(0L)
            notifOnTimeCount.set(0L)
            notifBufferCount.set(0L)
            notifIgnoredCount.set(0L)
            notifDismissedOrMutedCount.set(0L)
            gwenTapCount.set(0L)
            gwenMaxTapStreak.set(0)
            gwenMoodShifts.set(0L)
            errorCount.set(0L)
        }
    }

    private fun enqueueLogLocked(
        eventType: String,
        route: String = currentRoute,
        durationSec: Long = 0L,
        reactionType: String = "",
        mood: String = "",
        dialogueType: String = "",
        summary: String = ""
    ) {
        if (activeUserId.isBlank()) return
        val log = ActivityTelemetryLog(
            id = "tel_${UUID.randomUUID().toString().take(12)}",
            userId = activeUserId,
            eventType = eventType.take(60),
            route = route.take(80),
            durationSec = durationSec.coerceIn(0L, 86400L),
            reactionType = reactionType.take(40),
            mood = mood.take(40),
            dialogueType = dialogueType.take(60),
            summary = sanitizePrivacy(summary),
            dateBdt = currentDateBdt,
            timeBdt = BangladeshTime.formatNowTimeBn()
        )
        pendingLogs.addLast(log)
        while (pendingLogs.size > MAX_PENDING_LOGS) pendingLogs.removeFirst()
    }

    private fun buildSnapshotLocked(): TelemetrySnapshot {
        val onTime = notifOnTimeCount.get()
        val buffer = notifBufferCount.get()
        val ignored = notifIgnoredCount.get()
        val dismissed = notifDismissedOrMutedCount.get()
        val totalReactions = onTime + buffer + ignored + dismissed
        val helpScore = if (totalReactions > 0L) {
            val weighted = (onTime * 1.0 + buffer * 0.65) / totalReactions.toDouble()
            ((weighted * 100.0).coerceIn(0.0, 100.0) * 10.0).roundToLong() / 10.0
        } else {
            val fuDone = followUpDoneCount.get()
            val fuDue = followUpDueCount.get()
            if (fuDone + fuDue > 0L) {
                (((fuDone.toDouble() / (fuDone + fuDue).toDouble()) * 100.0).coerceIn(0.0, 100.0) * 10.0).roundToLong() / 10.0
            } else 0.0
        }
        val friction = (dismissed >= 2L) || (totalReactions >= 3L && (ignored + dismissed) > (onTime + buffer))

        return TelemetrySnapshot(
            userId = activeUserId,
            userName = activeUserName,
            designation = activeDesignation,
            dateBdt = currentDateBdt,
            screenVisits = screenVisits.entries.associate { it.key to it.value.get() },
            screenDurationsSec = screenDurationsSec.entries.associate { it.key to it.value.get() },
            followUpDoneCount = followUpDoneCount.get(),
            followUpDueCount = followUpDueCount.get(),
            checkInCompletedCount = checkInCompletedCount.get(),
            checkInMissedCount = checkInMissedCount.get(),
            lastCheckInTimeBdt = lastCheckInTimeBdt,
            statusCounts = statusCounts.entries.associate { it.key to it.value.get() },
            notifOnTimeCount = onTime,
            notifBufferCount = buffer,
            notifIgnoredCount = ignored,
            notifDismissedOrMutedCount = dismissed,
            gwenTapCount = gwenTapCount.get(),
            gwenMaxTapStreak = gwenMaxTapStreak.get().toLong(),
            gwenMoodShifts = gwenMoodShifts.get(),
            effectiveDialogueTypes = effectiveDialogueTypes.entries.associate { it.key to it.value.get() },
            errorCount = errorCount.get(),
            recentErrors = recentErrors.toList(),
            gwenHelpScorePct = helpScore,
            gwenFrictionDetected = friction
        )
    }

    private fun publishSnapshotLocked() {
        runCatching {
            _snapshotFlow.value = buildSnapshotLocked()
        }.onFailure { Log.w(TAG, "publishSnapshot failed", it) }
    }
}
