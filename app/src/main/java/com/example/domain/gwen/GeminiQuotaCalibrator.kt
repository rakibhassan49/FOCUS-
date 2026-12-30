package com.example.domain.gwen

import com.example.data.model.GwenDailyRun
import com.example.data.model.GwenQuotaHistoryEntry
import com.example.data.model.GwenSystemState
import com.example.domain.time.BangladeshTime
import kotlin.math.floor

/**
 * জেমিনি এপিআই কোটার ৮০% নিরাপদ সীমা (Dynamic 80% Quota Target) এবং
 * বাংলাদেশ সময় (BDT) রাত ১২:০০+ টার পর দৈনিক ১ বার ডুপ্লিকেট-নিরোধক রান যাচাইকারী।
 */
object GeminiQuotaCalibrator {

    const val SAFE_TARGET_RATIO = 0.80
    const val DEFAULT_DETECTED_LIMIT = 50L
    const val MIN_SAFE_DAILY_TARGET = 4L

    data class EffectiveQuotaState(
        val quotaDateBdt: String,
        val dailyCallCount: Long,
        val detectedDailyLimit: Long,
        val safeDailyTarget: Long
    )

    /**
     * রাত ১২:০০+ BDT পার হলে আজকের দৈনিক জেমিনি ট্রেনিং চালানো উচিত কিনা যাচাই করে।
     * ডুপ্লিকেট ঠেকাতে lastRunDateBdt, lastRunId এবং আজকের run রেকর্ড পরীক্ষা করা হয়।
     */
    fun shouldRunDailyTeacher(
        state: GwenSystemState,
        existingRunForToday: GwenDailyRun?,
        todayIsoBdt: String = BangladeshTime.todayIso()
    ): Boolean {
        if (state.lastRunDateBdt == todayIsoBdt || state.lastRunId == todayIsoBdt) {
            return false
        }
        if (existingRunForToday != null && existingRunForToday.runDateBdt == todayIsoBdt) {
            if (existingRunForToday.status == "COMPLETED" || existingRunForToday.status == "SKIPPED_QUOTA") {
                return false
            }
        }
        return true
    }

    /**
     * একই মিনিটে (৬০ সেকেন্ডের মধ্যে) ডুপ্লিকেট ট্রেনিং রান আটকায়।
     */
    fun isDuplicateSameMinuteRun(
        lastAttemptEpochMs: Long,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): Boolean {
        if (lastAttemptEpochMs <= 0L || nowEpochMs < lastAttemptEpochMs) return false
        val sameMinuteWindow = (nowEpochMs - lastAttemptEpochMs) < 60_000L
        if (sameMinuteWindow) return true
        val prevMinute = BangladeshTime.epochToZoned(lastAttemptEpochMs).let {
            "${it.toLocalDate()} ${it.hour}:${it.minute}"
        }
        val currMinute = BangladeshTime.epochToZoned(nowEpochMs).let {
            "${it.toLocalDate()} ${it.hour}:${it.minute}"
        }
        return prevMinute == currMinute
    }

    /**
     * আজকের BDT তারিখ অনুযায়ী কার্যকর কোটা ও কল সংখ্যা রিসলভ করে (নতুন দিন হলে কল কাউন্টার ০ থেকে শুরু হয়)।
     */
    fun resolveDailyCounters(
        state: GwenSystemState,
        todayIsoBdt: String = BangladeshTime.todayIso()
    ): EffectiveQuotaState {
        val detectedLimit = state.detectedDailyLimit.coerceAtLeast(10L)
        val safeTarget = computeSafeTarget(detectedLimit)
        val callsToday = if (state.quotaDateBdt == todayIsoBdt) state.dailyCallCount.coerceAtLeast(0L) else 0L
        return EffectiveQuotaState(
            quotaDateBdt = todayIsoBdt,
            dailyCallCount = callsToday,
            detectedDailyLimit = detectedLimit,
            safeDailyTarget = safeTarget
        )
    }

    /**
     * ৮০% নিরাপদ লক্ষ্যমাত্রা হিসাব: detectedLimit * 0.80 (সর্বনিম্ন ৪)।
     */
    fun computeSafeTarget(detectedDailyLimit: Long): Long {
        val safe = floor(detectedDailyLimit.toDouble() * SAFE_TARGET_RATIO).toLong()
        return safe.coerceAtLeast(MIN_SAFE_DAILY_TARGET)
    }

    /**
     * স্বয়ংক্রিয় কল চালানোর আগে নিরাপদ ৮০% কোটা অবশিষ্ট আছে কিনা যাচাই করে।
     */
    fun hasQuotaRemaining(
        state: GwenSystemState,
        todayIsoBdt: String = BangladeshTime.todayIso()
    ): Boolean {
        val effective = resolveDailyCounters(state, todayIsoBdt)
        return effective.dailyCallCount < effective.safeDailyTarget
    }

    /**
     * প্রতিটি জেমিনি কল শেষ হলে (সফল বা 429 লিমিট হিট) কোটা স্টেট ও ইতিহাস আপডেট করে।
     */
    fun recordApiOutcome(
        state: GwenSystemState,
        todayIsoBdt: String = BangladeshTime.todayIso(),
        hit429: Boolean = false
    ): GwenSystemState {
        val current = resolveDailyCounters(state, todayIsoBdt)
        val newCallsMade = current.dailyCallCount + 1L

        val updatedDetectedLimit = if (hit429) {
            maxOf(newCallsMade, MIN_SAFE_DAILY_TARGET + 1L)
        } else if (newCallsMade > current.detectedDailyLimit) {
            // যদি কোনো 429 ছাড়াই আগের সীমা পার হয়ে যায় তবে নিরাপদে নতুন পর্যবেক্ষিত সীমা বাড়বে
            newCallsMade + 5L
        } else {
            current.detectedDailyLimit
        }
        val updatedSafeTarget = computeSafeTarget(updatedDetectedLimit)

        val history = state.parsedQuotaHistory().toMutableList()
        val entry = GwenQuotaHistoryEntry(
            dateBdt = todayIsoBdt,
            callsMade = newCallsMade.toInt(),
            detectedLimit = updatedDetectedLimit.toInt(),
            safeTarget = updatedSafeTarget.toInt(),
            hit429 = hit429
        )
        val existingIdx = history.indexOfFirst { it.dateBdt == todayIsoBdt }
        if (existingIdx >= 0) {
            val prev = history[existingIdx]
            history[existingIdx] = entry.copy(hit429 = prev.hit429 || hit429)
        } else {
            history.add(entry)
        }
        val trimmedHistory = history.sortedBy { it.dateBdt }.takeLast(30).map { it.toMap() }

        return state.copy(
            quotaDateBdt = todayIsoBdt,
            dailyCallCount = newCallsMade,
            detectedDailyLimit = updatedDetectedLimit,
            safeDailyTarget = updatedSafeTarget,
            quotaHistory = trimmedHistory
        )
    }
}
