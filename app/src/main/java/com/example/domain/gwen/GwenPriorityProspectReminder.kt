package com.example.domain.gwen

import android.content.Context
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.behavior.BehaviorCoachStore
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.prospect.ProspectPriorityGrade
import com.example.domain.prospect.ProspectPriorityScoreResult
import com.example.domain.prospect.ProspectPriorityScorer
import com.example.domain.time.BangladeshTime
import com.google.firebase.Timestamp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Date

/**
 * স্কোর-ভিত্তিক প্রস্পেক্ট প্রায়োরিটি রিমাইন্ডার ইঞ্জিন (গোয়েন)।
 *
 * নিয়ম:
 * - প্রস্পেক্টের স্কোর যত বেশি, গোয়েন তাকে তত বেশি গুরুত্ব দেবে।
 * - যেসব প্রস্পেক্টের মোট স্কোর >= ৯৫.০ (A+) অথবা স্ট্যাটাস == PLAN_SHOWN
 *   এবং স্ট্যাটাস CUSTOMER / TEAM_MEMBER নয় — তাদের জন্য যোগাযোগের রিমাইন্ডার দেয়।
 * - প্রতিদিন নয় এবং দিনে একাধিকবার নয়: ১, ২, ৩ বা ৭ দিনের ডায়নামিক কুলডাউন মেনে চলে
 *   এবং ব্যবহারকারীর ফ্রি/কম কাজের সময়ে বার্তা পাঠাতে অগ্রাধিকার দেয়।
 */
object GwenPriorityProspectReminderPolicy {

    const val PREFS_NAME = "focus_gwen_priority_reminders"
    const val PLAN_SHOWN_STATUS = "PLAN_SHOWN"
    val EXCLUDED_STATUSES = setOf("CUSTOMER", "TEAM_MEMBER")
    val COOLDOWN_INTERVALS_DAYS = listOf(1, 2, 3, 7)

    /**
     * Deterministic cycle covering all 4 approved intervals (2 -> 3 -> 7 -> 1 days)
     * so reminders never repeat consecutively on a daily cadence at start.
     */
    fun nextIntervalDays(previousReminderCount: Int): Int {
        val safeCount = previousReminderCount.coerceAtLeast(0)
        return when (safeCount % 4) {
            0 -> 2
            1 -> 3
            2 -> 7
            else -> 1
        }
    }

    data class PersistedReminderState(
        val lastRemindedDateBdt: String = "",
        val nextIntervalDays: Int = 2,
        val reminderCount: Int = 0
    )

    data class RankedPriorityCandidate(
        val prospect: Prospect,
        val scoreResult: ProspectPriorityScoreResult,
        val isPlanShown: Boolean,
        val state: PersistedReminderState
    )

    fun isStatusEligible(status: String): Boolean =
        status.trim().uppercase() !in EXCLUDED_STATUSES

    fun isEligibleForReminder(prospect: Prospect, scoreResult: ProspectPriorityScoreResult): Boolean {
        if (!isStatusEligible(prospect.status)) return false
        val isPlanShown = prospect.status.trim().equals(PLAN_SHOWN_STATUS, ignoreCase = true)
        val isHotScore = scoreResult.isValid && scoreResult.totalScore >= ProspectPriorityScorer.HOT_SCORE_THRESHOLD
        return isHotScore || isPlanShown
    }

    fun canRemindToday(
        state: PersistedReminderState,
        todayDate: LocalDate
    ): Boolean {
        if (state.lastRemindedDateBdt.isBlank()) return true
        val lastDate = BangladeshTime.parseIsoDate(state.lastRemindedDateBdt) ?: return true
        if (!todayDate.isAfter(lastDate)) return false // never twice same BDT day or backwards
        val elapsedDays = ChronoUnit.DAYS.between(lastDate, todayDate)
        val requiredGap = state.nextIntervalDays.takeIf { it in COOLDOWN_INTERVALS_DAYS } ?: 2
        return elapsedDays >= requiredGap
    }

    fun isUserFreeOrLowActivity(currentHourBdt: Int, todayActivityCount: Int): Boolean {
        if (currentHourBdt !in 9..21) return false
        if (todayActivityCount < 3) return true
        return currentHourBdt in 14..16 || currentHourBdt in 19..21
    }

    fun selectTopCandidate(
        prospects: List<Prospect>,
        agentAge: Int,
        todayDate: LocalDate,
        lastGlobalReminderDateBdt: String,
        currentHourBdt: Int,
        todayActivityCount: Int,
        stateProvider: (prospectId: String) -> PersistedReminderState
    ): RankedPriorityCandidate? {
        // দিনে সর্বোচ্চ ১টি প্রায়োরিটি প্রস্পেক্ট রিমাইন্ডার
        if (lastGlobalReminderDateBdt == BangladeshTime.formatDateIso(todayDate)) return null
        // ফ্রি/কম কাজের সময় না হলে বিরক্ত করবে না
        if (!isUserFreeOrLowActivity(currentHourBdt, todayActivityCount)) return null

        return prospects
            .asSequence()
            .filter { it.id.isNotBlank() && isStatusEligible(it.status) }
            .map { p -> p to ProspectPriorityScorer.scoreProspect(p, agentAge) }
            .filter { (p, res) -> isEligibleForReminder(p, res) }
            .map { (p, res) ->
                RankedPriorityCandidate(
                    prospect = p,
                    scoreResult = res,
                    isPlanShown = p.status.trim().equals(PLAN_SHOWN_STATUS, ignoreCase = true),
                    state = stateProvider(p.id)
                )
            }
            .filter { canRemindToday(it.state, todayDate) }
            .sortedWith(
                compareByDescending<RankedPriorityCandidate> { if (it.scoreResult.isValid) it.scoreResult.totalScore else -9999.0 }
                    .thenByDescending { it.isPlanShown }
                    .thenBy { it.state.lastRemindedDateBdt }
            )
            .firstOrNull()
    }

    fun buildReminderContent(
        salutation: String,
        candidate: RankedPriorityCandidate
    ): Pair<String, String> {
        val prospectName = candidate.prospect.namePrimary.ifBlank { candidate.prospect.nameSecondary }.ifBlank { "প্রস্পেক্ট" }
        val scoreResult = candidate.scoreResult
        val scoreStr = if (scoreResult.isValid) ProspectPriorityScorer.formatScoreBn(scoreResult.totalScore) else "—"
        val gradeCode = scoreResult.grade?.code ?: if (candidate.isPlanShown) "প্ল্যান শো" else "—"
        val nextGap = nextIntervalDays(candidate.state.reminderCount)

        val title = when {
            scoreResult.isValid && scoreResult.grade == ProspectPriorityGrade.A_PLUS ->
                "অগ্রাধিকার $gradeCode প্রস্পেক্ট: $prospectName"
            candidate.isPlanShown ->
                "প্ল্যান শো ফলোআপ: $prospectName"
            else ->
                "গুরুত্বপূর্ণ প্রস্পেক্ট: $prospectName"
        }

        val incomeSnippet = if (candidate.prospect.monthlyIncome > 0.0) {
            "মাসিক আয় ${BangladeshTime.formatBdCurrency(candidate.prospect.monthlyIncome)}"
        } else {
            "পারিবারিক দায়িত্ব (${scoreResult.familyOption.labelBn})"
        }
        val meetingSnippet = "সাক্ষাৎ: ${scoreResult.meetingOption.labelBn}"
        val statusSnippet = if (candidate.isPlanShown) "প্ল্যান ইতিমধ্যে দেখানো হয়েছে" else "উচ্চ স্কোরের কারণে শীর্ষ অগ্রাধিকার"
        val encouragement = when {
            scoreResult.isValid && scoreResult.totalScore >= 95.0 ->
                "সাবাস! এমন শক্তিশালী প্রস্পেক্ট ($scoreStr স্কোর) আপনার তালিকায় থাকা দারুণ অর্জন।"
            candidate.isPlanShown ->
                "প্ল্যান শো সম্পন্ন করেছেন—এটি একটি বড় ধাপ! এখন আন্তরিক ফলোআপে ক্লোজিংয়ের সম্ভাবনা অনেক বেশি।"
            else ->
                "সঠিক সময়ে যোগাযোগ করলে এই প্রস্পেক্ট দ্রুত সফল কনভার্শনে রূপ নিতে পারে।"
        }

        val body = "$salutation, আপনার ফ্রি সময়ে '$prospectName'-এর সাথে যোগাযোগ করার পরামর্শ দিচ্ছি ($gradeCode • স্কোর: $scoreStr)। " +
            "বিশ্লেষণ: $statusSnippet, $incomeSnippet, $meetingSnippet। " +
            "$encouragement (পরবর্তী রিমাইন্ডার: ${BangladeshTime.toBengaliDigits(nextGap.toString())} দিন পর)"

        return title to body
    }

    fun evaluateAndDispatchIfDue(
        context: Context,
        profile: UserProfile,
        prospects: List<Prospect>,
        gwenLevel: Int,
        todayActivityCount: Int
    ): NotificationItem? {
        if (profile.uid.isBlank() || !profile.isActive || prospects.isEmpty()) return null
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayDate = BangladeshTime.todayDate()
        val todayIso = BangladeshTime.formatDateIso(todayDate)
        val nowHour = BangladeshTime.nowZoned().hour
        val globalKey = "last_any_priority_date_${profile.uid}"
        val lastGlobal = prefs.getString(globalKey, "").orEmpty()

        val candidate = selectTopCandidate(
            prospects = prospects,
            agentAge = profile.age.toInt(),
            todayDate = todayDate,
            lastGlobalReminderDateBdt = lastGlobal,
            currentHourBdt = nowHour,
            todayActivityCount = todayActivityCount,
            stateProvider = { prospectId ->
                PersistedReminderState(
                    lastRemindedDateBdt = prefs.getString("last_date_${profile.uid}_$prospectId", "").orEmpty(),
                    nextIntervalDays = prefs.getInt("next_gap_${profile.uid}_$prospectId", 2),
                    reminderCount = prefs.getInt("count_${profile.uid}_$prospectId", 0)
                )
            }
        ) ?: return null

        val normGender = GwenAvatarProgressionPolicy.normalizeGender(profile.gender)
        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(
            profile.name,
            normGender,
            gwenLevel.coerceIn(1, 4)
        )
        val (title, body) = buildReminderContent(salutation, candidate)
        val nowMs = BangladeshTime.nowEpochMs()
        val notifId = "gwen_prio_${profile.uid}_${candidate.prospect.id}_$todayIso"

        val notification = NotificationItem(
            id = notifId,
            recipientUid = profile.uid,
            senderUid = "gwen_student",
            senderName = "গোয়েন",
            type = "GWEN_COACH",
            title = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(title),
            body = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(body),
            targetRoute = "prospect_detail/${candidate.prospect.id}",
            targetId = candidate.prospect.id,
            isRead = false,
            createdAt = Timestamp(Date(nowMs))
        )

        BehaviorCoachStore(appCtx).injectExternalNotifications(profile.uid, listOf(notification))
        FocusNotificationHelper.notifyNewUnread(
            context = appCtx,
            notifications = listOf(notification),
            explicitMoodById = mapOf(notifId to GwenMoodEngine.GwenMood.PROUD)
        )

        val nextGap = nextIntervalDays(candidate.state.reminderCount)
        prefs.edit()
            .putString(globalKey, todayIso)
            .putString("last_date_${profile.uid}_${candidate.prospect.id}", todayIso)
            .putInt("next_gap_${profile.uid}_${candidate.prospect.id}", nextGap)
            .putInt("count_${profile.uid}_${candidate.prospect.id}", candidate.state.reminderCount + 1)
            .apply()

        return notification
    }
}
