package com.example.domain.gwen

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.format.DateTimeFormatter
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * ৮০/২০ দৈনিক API কোটা ম্যানেজার (বাংলাদেশ তারিখ Asia/Dhaka অনুযায়ী):
 * - Admin Settings থেকে `dailyApiLimit` সেট করা যায়।
 * - অটোমেটিক ট্রেনিং বাজেট = `floor(dailyApiLimit * 0.80)` (সর্বোচ্চ ৮০%)।
 * - বাকি ২০% কেবল অ্যাডমিনের ম্যানুয়াল ট্রেনিং ও ডিরেক্ট জেমিনি চ্যাটের জন্য সংরক্ষিত।
 * - `todayApiUsed >= autoBudget` হলে অটোমেটিক ট্রেনিং নিজে থেকেই থেমে যাবে।
 * - নতুন BDT দিনে `todayApiUsed`, `todayNewWords`, `todayNewSentences` স্বয়ংক্রিয়ভাবে ০ থেকে শুরু হয়।
 */
data class GwenDailyQuotaSnapshot(
    val dateBdt: String = BangladeshTime.todayIso(),
    val dailyApiLimit: Int = GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT,
    val autoBudget: Int = floor(GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT * 0.80).toInt(),
    val manualReserve: Int = GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT - floor(GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT * 0.80).toInt(),
    val todayApiUsed: Int = 0,
    val todayNewWords: Int = 0,
    val todayNewSentences: Int = 0,
    val lastAutoTrainTimeBdt: String = "",
    val lastAutoTrainError: String = "",
    val autoTrainingEnabled: Boolean = true
) {
    val autoRemaining: Int get() = (autoBudget - todayApiUsed).coerceAtLeast(0)
    val totalRemaining: Int get() = (dailyApiLimit - todayApiUsed).coerceAtLeast(0)
    val canRunAuto: Boolean get() = autoTrainingEnabled && todayApiUsed < autoBudget
    val canRunManualOrChat: Boolean get() = todayApiUsed < dailyApiLimit
}

class GwenDailyQuotaManager(
    private val prefs: SharedPreferences? = null,
    private val todayIsoProvider: () -> String = { BangladeshTime.todayIso() },
    private val nowTimeBdtProvider: () -> String = {
        BangladeshTime.nowZoned().format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a")) + " BDT"
    }
) {
    private val lock = Any()
    private val _snapshot = MutableStateFlow(loadOrResetLocked())
    val snapshot: StateFlow<GwenDailyQuotaSnapshot> = _snapshot.asStateFlow()

    fun getSnapshot(): GwenDailyQuotaSnapshot = synchronized(lock) {
        val fresh = loadOrResetLocked()
        _snapshot.value = fresh
        fresh
    }

    fun setDailyApiLimit(newLimit: Int): GwenDailyQuotaSnapshot = synchronized(lock) {
        val clamped = newLimit.coerceIn(MIN_DAILY_LIMIT, MAX_DAILY_LIMIT)
        val current = loadOrResetLocked()
        val autoBudget = computeAutoBudget(clamped)
        val updated = current.copy(
            dailyApiLimit = clamped,
            autoBudget = autoBudget,
            manualReserve = clamped - autoBudget
        )
        persistLocked(updated)
        _snapshot.value = updated
        updated
    }

    fun setAutoTrainingEnabled(enabled: Boolean): GwenDailyQuotaSnapshot = synchronized(lock) {
        val current = loadOrResetLocked()
        val updated = current.copy(autoTrainingEnabled = enabled)
        persistLocked(updated)
        _snapshot.value = updated
        updated
    }

    fun isAutoTrainingEnabled(): Boolean = getSnapshot().autoTrainingEnabled

    fun canRunAutoTraining(): Boolean = getSnapshot().canRunAuto

    fun canRunManualOrChat(): Boolean = getSnapshot().canRunManualOrChat

    fun recordSuccessfulApiCall(
        isAutoTraining: Boolean = false,
        addedWords: Int = 0,
        addedSentences: Int = 0
    ): GwenDailyQuotaSnapshot = synchronized(lock) {
        val current = loadOrResetLocked()
        val updated = current.copy(
            todayApiUsed = current.todayApiUsed + 1,
            todayNewWords = current.todayNewWords + addedWords.coerceAtLeast(0),
            todayNewSentences = current.todayNewSentences + addedSentences.coerceAtLeast(0),
            lastAutoTrainTimeBdt = if (isAutoTraining) nowTimeBdtProvider() else current.lastAutoTrainTimeBdt,
            lastAutoTrainError = if (isAutoTraining) "" else current.lastAutoTrainError
        )
        persistLocked(updated)
        _snapshot.value = updated
        updated
    }

    fun recordAutoTrainError(errorMessage: String): GwenDailyQuotaSnapshot = synchronized(lock) {
        val current = loadOrResetLocked()
        val updated = current.copy(
            lastAutoTrainTimeBdt = nowTimeBdtProvider(),
            lastAutoTrainError = errorMessage.trim()
        )
        persistLocked(updated)
        _snapshot.value = updated
        updated
    }

    fun recordAutoTrainSkipped(reason: String): GwenDailyQuotaSnapshot = synchronized(lock) {
        val current = loadOrResetLocked()
        val updated = current.copy(
            lastAutoTrainError = reason.trim()
        )
        persistLocked(updated)
        _snapshot.value = updated
        updated
    }

    private fun loadOrResetLocked(): GwenDailyQuotaSnapshot {
        val today = todayIsoProvider()
        val p = prefs ?: run {
            val prev = _snapshot?.value
            return if (prev != null && prev.dateBdt == today) {
                prev
            } else {
                val limit = prev?.dailyApiLimit ?: DEFAULT_DAILY_LIMIT
                val budget = computeAutoBudget(limit)
                GwenDailyQuotaSnapshot(
                    dateBdt = today,
                    dailyApiLimit = limit,
                    autoBudget = budget,
                    manualReserve = limit - budget
                )
            }
        }
        val limit = p.getInt(KEY_DAILY_LIMIT, DEFAULT_DAILY_LIMIT).coerceIn(MIN_DAILY_LIMIT, MAX_DAILY_LIMIT)
        val budget = computeAutoBudget(limit)
        val savedDate = p.getString(KEY_DATE_BDT, "").orEmpty()
        val lastAutoTime = p.getString(KEY_LAST_AUTO_TIME, "").orEmpty()
        val lastAutoErr = p.getString(KEY_LAST_AUTO_ERR, "").orEmpty()
        val autoEnabled = p.getBoolean(KEY_AUTO_TRAINING_ENABLED, true)
        if (savedDate != today) {
            val reset = GwenDailyQuotaSnapshot(
                dateBdt = today,
                dailyApiLimit = limit,
                autoBudget = budget,
                manualReserve = limit - budget,
                todayApiUsed = 0,
                todayNewWords = 0,
                todayNewSentences = 0,
                lastAutoTrainTimeBdt = lastAutoTime,
                lastAutoTrainError = "",
                autoTrainingEnabled = autoEnabled
            )
            persistLocked(reset)
            return reset
        }
        return GwenDailyQuotaSnapshot(
            dateBdt = today,
            dailyApiLimit = limit,
            autoBudget = budget,
            manualReserve = limit - budget,
            todayApiUsed = p.getInt(KEY_TODAY_USED, 0).coerceAtLeast(0),
            todayNewWords = p.getInt(KEY_TODAY_WORDS, 0).coerceAtLeast(0),
            todayNewSentences = p.getInt(KEY_TODAY_SENTENCES, 0).coerceAtLeast(0),
            lastAutoTrainTimeBdt = lastAutoTime,
            lastAutoTrainError = lastAutoErr,
            autoTrainingEnabled = autoEnabled
        )
    }

    private fun persistLocked(s: GwenDailyQuotaSnapshot) {
        prefs?.edit()
            ?.putString(KEY_DATE_BDT, s.dateBdt)
            ?.putInt(KEY_DAILY_LIMIT, s.dailyApiLimit)
            ?.putInt(KEY_TODAY_USED, s.todayApiUsed)
            ?.putInt(KEY_TODAY_WORDS, s.todayNewWords)
            ?.putInt(KEY_TODAY_SENTENCES, s.todayNewSentences)
            ?.putString(KEY_LAST_AUTO_TIME, s.lastAutoTrainTimeBdt)
            ?.putString(KEY_LAST_AUTO_ERR, s.lastAutoTrainError)
            ?.putBoolean(KEY_AUTO_TRAINING_ENABLED, s.autoTrainingEnabled)
            ?.apply()
    }

    companion object {
        const val PREFS_NAME = "focus_gwen_daily_quota"
        const val MIN_DAILY_AUTO_TRAINING_TARGET = 30
        const val DEFAULT_DAILY_LIMIT = 40 // ৮০% অটো বাজেট = ৩২ (দৈনিক ন্যূনতম ৩০ বার ট্রেনিং নিশ্চিত করে)
        const val MIN_DAILY_LIMIT = 5
        const val MAX_DAILY_LIMIT = 500
        const val AUTO_BUDGET_RATIO = 0.80

        private const val KEY_DATE_BDT = "quota_date_bdt"
        private const val KEY_DAILY_LIMIT = "daily_api_limit"
        private const val KEY_TODAY_USED = "today_api_used"
        private const val KEY_TODAY_WORDS = "today_new_words"
        private const val KEY_TODAY_SENTENCES = "today_new_sentences"
        private const val KEY_LAST_AUTO_TIME = "last_auto_train_time_bdt"
        private const val KEY_LAST_AUTO_ERR = "last_auto_train_error"
        private const val KEY_AUTO_TRAINING_ENABLED = "auto_training_enabled"

        fun computeAutoBudget(dailyApiLimit: Int): Int =
            floor(dailyApiLimit.coerceAtLeast(0) * AUTO_BUDGET_RATIO).toInt()

        @Volatile
        private var instance: GwenDailyQuotaManager? = null

        fun getInstance(context: Context): GwenDailyQuotaManager {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    GwenDailyQuotaManager(prefs).also { instance = it }
                }
            }
        }
    }
}

/**
 * নতুন আসল IQ পয়েন্ট সিস্টেম (শুরু 0.0, সর্বোচ্চ 160.0):
 * - বয়স অনুযায়ী সর্বোচ্চ IQ:
 *   * ১২ বছর পর্যন্ত: 100.0
 *   * ১৫ বছর পর্যন্ত: 140.0
 *   * ১৬+ বছর: 160.0
 * - পয়েন্ট নিয়ম:
 *   * নতুন বাক্য শেখা: +0.05
 *   * গোয়েনের নিজের তৈরি বাক্য অ্যাডমিন অনুমোদন: +0.15 | বাতিল: -0.05
 *   * নোটিফিকেশন/মোটিভেশন সফল (সময়ের মধ্যে): +0.20 | বাফার টাইমে: +0.10 | ইগনোর: -0.02 | বারবার ডিসমিস/মিউট: -0.02
 *   (শেখা শব্দ ভিত্তিক পয়েন্ট সম্পূর্ণ বাদ দেওয়া হয়েছে।)
 * - কনভার্সন ফর্মুলা: `IQ = (totalPoints * 0.1).coerceIn(0.0, maxIqForAge(ageYears))`
 * - Success Rate (%): `(সফল কাজ ÷ মোট পাঠানো নোটিফিকেশন) × 100`
 * - স্থায়িত্ব: `resetEpochVersion` অনুযায়ী একবারই ক্লিন রিসেট হবে; এরপর যতবার অ্যাপ আপডেট বা রিইন্সটল হোক, IQ কখনোই ০ হবে না (ক্লাউড Firestore `gwen_brain/meta` থেকেও রিস্টোর হবে)।
 */
data class GwenPointIqSnapshot(
    val totalPoints: Double = 0.0,
    val iqScore: Double = 0.0,
    val ageYears: Int = GwenAvatarProgressionPolicy.BASE_AGE_YEARS,
    val maxIqForAge: Double = 100.0,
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
    val resetEpochVersion: Long = GwenPointIqEngine.CLEAN_RESET_VERSION
)

class GwenPointIqEngine(
    private val prefs: SharedPreferences? = null,
    private val ageYearsProvider: () -> Int = { GwenAvatarProgressionPolicy.BASE_AGE_YEARS }
) {
    private val lock = Any()
    private val _snapshot = MutableStateFlow(initAndLoadLocked(ageYearsProvider()))
    val snapshot: StateFlow<GwenPointIqSnapshot> = _snapshot.asStateFlow()

    private fun initAndLoadLocked(ageYears: Int): GwenPointIqSnapshot {
        val p = prefs
        if (p != null) {
            val storedVersion = p.getLong(KEY_RESET_VERSION, 0L)
            if (storedVersion < CLEAN_RESET_VERSION) {
                val cleared = GwenPointIqSnapshot(
                    totalPoints = 0.0,
                    iqScore = 0.0,
                    ageYears = ageYears,
                    maxIqForAge = maxIqForAge(ageYears),
                    resetEpochVersion = CLEAN_RESET_VERSION
                )
                persistLocked(cleared)
                return cleared
            }
        }
        return loadLocked(ageYears)
    }

    fun refresh(ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot = synchronized(lock) {
        val snap = loadLocked(ageYears)
        _snapshot.value = snap
        snap
    }

    /**
     * শেখা শব্দ সম্পর্কিত পয়েন্ট ও কাউন্টার সম্পূর্ণ বাদ দেওয়া হয়েছে।
     * ব্যাকওয়ার্ড-কম্প্যাটিবিলিটির জন্য মেথডটি রাখা হয়েছে তবে এটি কোনো পরিবর্তন করে না।
     */
    fun recordWordsLearned(count: Int, ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot =
        refresh(ageYears)

    fun recordSentencesLearned(count: Int, ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot {
        if (count <= 0) return refresh(ageYears)
        return mutate(ageYears) { cur ->
            val delta = count * POINTS_NEW_SENTENCE
            cur.copy(
                totalPoints = roundFour(max(0.0, cur.totalPoints + delta)),
                sentencesLearnedCount = cur.sentencesLearnedCount + count.toLong()
            )
        }
    }

    fun recordSelfSentenceApproved(ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot =
        mutate(ageYears) { cur ->
            cur.copy(
                totalPoints = roundFour(max(0.0, cur.totalPoints + POINTS_SELF_APPROVED)),
                selfApprovedCount = cur.selfApprovedCount + 1L
            )
        }

    fun recordSelfSentenceRejected(ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot =
        mutate(ageYears) { cur ->
            cur.copy(
                totalPoints = roundFour(max(0.0, cur.totalPoints + POINTS_SELF_REJECTED)),
                selfRejectedCount = cur.selfRejectedCount + 1L
            )
        }

    fun recordNotificationSent(count: Int = 1, ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot {
        if (count <= 0) return refresh(ageYears)
        return mutate(ageYears) { cur ->
            cur.copy(sentNotificationsCount = cur.sentNotificationsCount + count.toLong())
        }
    }

    fun recordNotificationOutcomeOnTime(ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot =
        mutate(ageYears) { cur ->
            cur.copy(
                totalPoints = roundFour(max(0.0, cur.totalPoints + POINTS_NOTIF_ON_TIME)),
                successfulNotificationsCount = cur.successfulNotificationsCount + 1L
            )
        }

    fun recordNotificationOutcomeBuffer(ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot =
        mutate(ageYears) { cur ->
            cur.copy(
                totalPoints = roundFour(max(0.0, cur.totalPoints + POINTS_NOTIF_BUFFER)),
                successfulNotificationsCount = cur.successfulNotificationsCount + 1L,
                bufferSuccessCount = cur.bufferSuccessCount + 1L
            )
        }

    fun recordNotificationIgnored(ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot =
        mutate(ageYears) { cur ->
            cur.copy(
                totalPoints = roundFour(max(0.0, cur.totalPoints + POINTS_NOTIF_IGNORED)),
                ignoredCount = cur.ignoredCount + 1L
            )
        }

    fun recordNotificationDismissedOrMuted(ageYears: Int = ageYearsProvider()): GwenPointIqSnapshot =
        mutate(ageYears) { cur ->
            cur.copy(
                totalPoints = roundFour(max(0.0, cur.totalPoints + POINTS_NOTIF_DISMISS_MUTE)),
                dismissedMuteCount = cur.dismissedMuteCount + 1L
            )
        }

    /**
     * ক্লাউড Firestore `gwen_brain/meta` থেকে IQ ও কাউন্টার রিস্টোর করে,
     * যাতে অ্যাপ আপডেট বা রিইন্সটল করলেও IQ কখনোই ০ না হয়ে যায়।
     * শুধু একই `resetEpochVersion`-এ ক্লাউডে বেশি অগ্রগতি থাকলে লোকাল আপডেট করে।
     */
    fun syncFromCloudMeta(
        cloudResetVersion: Long,
        cloudTotalPoints: Double,
        cloudSentencesLearned: Long,
        cloudSelfApproved: Long,
        cloudSelfRejected: Long,
        cloudSentNotifs: Long,
        cloudOkNotifs: Long,
        cloudBufferOk: Long,
        cloudDismissedMute: Long,
        cloudIgnored: Long = 0L,
        ageYears: Int = ageYearsProvider()
    ): GwenPointIqSnapshot = synchronized(lock) {
        if (cloudResetVersion != CLEAN_RESET_VERSION) {
            return@synchronized loadLocked(ageYears)
        }
        val local = loadLocked(ageYears)
        val cloudActivity = cloudSentNotifs + cloudSentencesLearned + cloudSelfApproved + cloudSelfRejected
        val localActivity = local.sentNotificationsCount + local.sentencesLearnedCount + local.selfApprovedCount + local.selfRejectedCount
        val shouldRestore = cloudTotalPoints > local.totalPoints + 0.0001 ||
            (local.totalPoints == 0.0 && cloudTotalPoints > 0.0) ||
            cloudActivity > localActivity
        if (!shouldRestore) return@synchronized local
        val safePts = cloudTotalPoints.takeIf { it.isFinite() }?.coerceIn(0.0, MAX_TOTAL_POINTS_AT_FACTOR) ?: local.totalPoints
        val nextSent = max(local.sentNotificationsCount, cloudSentNotifs.coerceAtLeast(0L))
        val nextOk = max(local.successfulNotificationsCount, cloudOkNotifs.coerceAtLeast(0L))
        val restored = GwenPointIqSnapshot(
            totalPoints = roundFour(safePts),
            iqScore = roundTwo(computeIqFromPoints(safePts, ageYears)),
            ageYears = ageYears,
            maxIqForAge = maxIqForAge(ageYears),
            wordsLearnedCount = 0L,
            sentencesLearnedCount = max(local.sentencesLearnedCount, cloudSentencesLearned.coerceAtLeast(0L)),
            selfApprovedCount = max(local.selfApprovedCount, cloudSelfApproved.coerceAtLeast(0L)),
            selfRejectedCount = max(local.selfRejectedCount, cloudSelfRejected.coerceAtLeast(0L)),
            sentNotificationsCount = nextSent,
            successfulNotificationsCount = nextOk,
            bufferSuccessCount = max(local.bufferSuccessCount, cloudBufferOk.coerceAtLeast(0L)),
            dismissedMuteCount = max(local.dismissedMuteCount, cloudDismissedMute.coerceAtLeast(0L)),
            ignoredCount = max(local.ignoredCount, cloudIgnored.coerceAtLeast(0L)),
            successRatePct = roundOne(computeSuccessRatePct(nextOk, nextSent)),
            resetEpochVersion = CLEAN_RESET_VERSION
        )
        persistLocked(restored)
        _snapshot.value = restored
        restored
    }

    fun forceResetAll(
        newResetVersion: Long = CLEAN_RESET_VERSION,
        ageYears: Int = ageYearsProvider()
    ): GwenPointIqSnapshot = synchronized(lock) {
        val cleared = GwenPointIqSnapshot(
            totalPoints = 0.0,
            iqScore = 0.0,
            ageYears = ageYears,
            maxIqForAge = maxIqForAge(ageYears),
            wordsLearnedCount = 0L,
            resetEpochVersion = newResetVersion
        )
        persistLocked(cleared)
        _snapshot.value = cleared
        cleared
    }

    private fun mutate(ageYears: Int, transform: (GwenPointIqSnapshot) -> GwenPointIqSnapshot): GwenPointIqSnapshot =
        synchronized(lock) {
            val base = loadLocked(ageYears)
            val changed = transform(base)
            val maxIq = maxIqForAge(ageYears)
            val clampedPoints = changed.totalPoints.coerceIn(0.0, MAX_TOTAL_POINTS_AT_FACTOR)
            val computedIq = computeIqFromPoints(clampedPoints, ageYears)
            val rate = computeSuccessRatePct(changed.successfulNotificationsCount, changed.sentNotificationsCount)
            val finalSnap = changed.copy(
                totalPoints = roundFour(clampedPoints),
                iqScore = roundTwo(computedIq),
                ageYears = ageYears,
                maxIqForAge = maxIq,
                wordsLearnedCount = 0L,
                successRatePct = roundOne(rate),
                resetEpochVersion = CLEAN_RESET_VERSION
            )
            persistLocked(finalSnap)
            _snapshot.value = finalSnap
            finalSnap
        }

    private fun loadLocked(ageYears: Int): GwenPointIqSnapshot {
        val maxIq = maxIqForAge(ageYears)
        val p = prefs ?: run {
            val cur = _snapshot?.value ?: GwenPointIqSnapshot()
            val pts = cur.totalPoints.coerceIn(0.0, MAX_TOTAL_POINTS_AT_FACTOR)
            return cur.copy(
                totalPoints = roundFour(pts),
                iqScore = roundTwo(computeIqFromPoints(pts, ageYears)),
                ageYears = ageYears,
                maxIqForAge = maxIq,
                wordsLearnedCount = 0L,
                successRatePct = roundOne(computeSuccessRatePct(cur.successfulNotificationsCount, cur.sentNotificationsCount)),
                resetEpochVersion = CLEAN_RESET_VERSION
            )
        }
        val pts = java.lang.Double.longBitsToDouble(p.getLong(KEY_TOTAL_POINTS_BITS, java.lang.Double.doubleToRawLongBits(0.0)))
            .takeIf { it.isFinite() }?.coerceIn(0.0, MAX_TOTAL_POINTS_AT_FACTOR) ?: 0.0
        val sent = p.getLong(KEY_SENT_NOTIFS, 0L).coerceAtLeast(0L)
        val ok = p.getLong(KEY_OK_NOTIFS, 0L).coerceAtLeast(0L)
        return GwenPointIqSnapshot(
            totalPoints = roundFour(pts),
            iqScore = roundTwo(computeIqFromPoints(pts, ageYears)),
            ageYears = ageYears,
            maxIqForAge = maxIq,
            wordsLearnedCount = 0L,
            sentencesLearnedCount = p.getLong(KEY_SENTENCES_COUNT, 0L).coerceAtLeast(0L),
            selfApprovedCount = p.getLong(KEY_SELF_APPROVED, 0L).coerceAtLeast(0L),
            selfRejectedCount = p.getLong(KEY_SELF_REJECTED, 0L).coerceAtLeast(0L),
            sentNotificationsCount = sent,
            successfulNotificationsCount = ok,
            bufferSuccessCount = p.getLong(KEY_BUFFER_OK, 0L).coerceAtLeast(0L),
            dismissedMuteCount = p.getLong(KEY_DISMISS_MUTE, 0L).coerceAtLeast(0L),
            ignoredCount = p.getLong(KEY_IGNORED_COUNT, 0L).coerceAtLeast(0L),
            successRatePct = roundOne(computeSuccessRatePct(ok, sent)),
            resetEpochVersion = p.getLong(KEY_RESET_VERSION, CLEAN_RESET_VERSION)
        )
    }

    private fun persistLocked(s: GwenPointIqSnapshot) {
        prefs?.edit()
            ?.putLong(KEY_RESET_VERSION, s.resetEpochVersion)
            ?.putLong(KEY_TOTAL_POINTS_BITS, java.lang.Double.doubleToRawLongBits(s.totalPoints))
            ?.putLong(KEY_WORDS_COUNT, 0L)
            ?.putLong(KEY_SENTENCES_COUNT, s.sentencesLearnedCount)
            ?.putLong(KEY_SELF_APPROVED, s.selfApprovedCount)
            ?.putLong(KEY_SELF_REJECTED, s.selfRejectedCount)
            ?.putLong(KEY_SENT_NOTIFS, s.sentNotificationsCount)
            ?.putLong(KEY_OK_NOTIFS, s.successfulNotificationsCount)
            ?.putLong(KEY_BUFFER_OK, s.bufferSuccessCount)
            ?.putLong(KEY_DISMISS_MUTE, s.dismissedMuteCount)
            ?.putLong(KEY_IGNORED_COUNT, s.ignoredCount)
            ?.apply()
    }

    companion object {
        const val PREFS_NAME = "focus_gwen_iq_points"
        const val CLEAN_RESET_VERSION = 2L
        const val GLOBAL_MAX_IQ = 160.0
        const val POINT_TO_IQ_FACTOR = 0.1
        const val MAX_TOTAL_POINTS_AT_FACTOR = GLOBAL_MAX_IQ / POINT_TO_IQ_FACTOR // 1600.0 points => 160.0 IQ

        const val POINTS_NEW_WORD = 0.0
        const val POINTS_NEW_SENTENCE = 0.05
        const val POINTS_SELF_APPROVED = 0.15
        const val POINTS_SELF_REJECTED = -0.05
        const val POINTS_NOTIF_ON_TIME = 0.20
        const val POINTS_NOTIF_BUFFER = 0.10
        const val POINTS_NOTIF_IGNORED = -0.02
        const val POINTS_NOTIF_DISMISS_MUTE = -0.02

        private const val KEY_RESET_VERSION = "iq_reset_epoch_version"
        private const val KEY_TOTAL_POINTS_BITS = "total_points_bits"
        private const val KEY_WORDS_COUNT = "words_learned_count"
        private const val KEY_SENTENCES_COUNT = "sentences_learned_count"
        private const val KEY_SELF_APPROVED = "self_approved_count"
        private const val KEY_SELF_REJECTED = "self_rejected_count"
        private const val KEY_SENT_NOTIFS = "sent_notifications_count"
        private const val KEY_OK_NOTIFS = "successful_notifications_count"
        private const val KEY_BUFFER_OK = "buffer_success_count"
        private const val KEY_DISMISS_MUTE = "dismissed_mute_count"
        private const val KEY_IGNORED_COUNT = "ignored_count"

        /**
         * বয়স অনুযায়ী সর্বোচ্চ IQ সীমা:
         * - ১২ বছর পর্যন্ত: 100.0
         * - ১৫ বছর পর্যন্ত: 140.0
         * - ১৬+ বছর: 160.0
         */
        fun maxIqForAge(ageYears: Int): Double = when {
            ageYears <= 12 -> 100.0
            ageYears <= 15 -> 140.0
            else -> GLOBAL_MAX_IQ
        }

        fun computeIqFromPoints(totalPoints: Double, ageYears: Int): Double {
            val safePts = max(0.0, totalPoints)
            val ageMax = maxIqForAge(ageYears)
            return min(ageMax, (safePts * POINT_TO_IQ_FACTOR).coerceIn(0.0, GLOBAL_MAX_IQ))
        }

        fun computeSuccessRatePct(successfulActions: Long, totalSentNotifications: Long): Double {
            if (totalSentNotifications <= 0L) return 0.0
            return ((successfulActions.toDouble() / totalSentNotifications.toDouble()) * 100.0)
                .coerceIn(0.0, 100.0)
        }

        private fun roundOne(v: Double): Double = (v * 10.0).roundToLong() / 10.0
        private fun roundTwo(v: Double): Double = (v * 100.0).roundToLong() / 100.0
        private fun roundFour(v: Double): Double = (v * 10_000.0).roundToLong() / 10_000.0

        @Volatile
        private var instance: GwenPointIqEngine? = null

        fun getInstance(context: Context): GwenPointIqEngine {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    GwenPointIqEngine(prefs).also { instance = it }
                }
            }
        }
    }
}

