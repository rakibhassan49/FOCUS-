package com.example.domain.gwen

import android.content.Context
import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.GwenSystemState
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.behavior.BehaviorCoachStore
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.time.BangladeshTime
import com.google.firebase.Timestamp
import java.time.temporal.ChronoUnit
import java.util.Date
import kotlin.math.roundToLong

/**
 * গোয়েন শিক্ষার্থী ইঞ্জিন — প্রতিটি ব্যবহারকারীর নিজস্ব ডিভাইসে লোকালি চলে।
 * সাধারণ ব্যবহারকারীর ডিভাইসে জেমিনি API-তে কোনো কল করে না এবং কোনো চ্যাট উইন্ডো তৈরি করে না;
 * কেবল ফায়ারস্টোরে সংরক্ষিত জেমিনির প্রশিক্ষিত টেমপ্লেট ও লেভেল অনুযায়ী কাজ করে ও নোটিফিকেশন পাঠায়।
 */
class GwenStudentBackgroundEngine(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * ব্যবহারকারীর প্রস্পেক্ট, ফলোআপ, বই পড়া, উপস্থিতি এবং টিম/আয় থেকে বাস্তব অ্যানালিটিক্স তৈরি করে।
     */
    fun computeUserAnalyticsSnapshot(
        profile: UserProfile,
        existingAnalytics: GwenUserAnalytics?,
        prospects: List<Prospect>,
        activityLogs: List<ActivityLog>,
        attendanceHistory: List<AttendanceRecord>,
        teamSizeCount: Int,
        monthlyIncomeBdt: Double
    ): GwenUserAnalytics {
        val todayDate = BangladeshTime.todayDate()
        val todayIso = todayDate.toString()
        val last14StartIso = todayDate.minusDays(13L).toString()

        val activeMonths = GwenAvatarProgressionPolicy.computeActiveMonthsFromJoining(
            joiningDateBdt = profile.joiningDateBdt,
            todayDate = todayDate
        ).toLong()

        val dueProspects = prospects.filter {
            it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso && it.status != "CUSTOMER"
        }
        val callsRecent14 = activityLogs.count { it.dateBdt in last14StartIso..todayIso && (it.type == "CALL" || it.type == "FOLLOW_UP") }
        val followUpRate = if (dueProspects.isEmpty() && callsRecent14 == 0) {
            0.0
        } else {
            ((callsRecent14.toDouble() / (dueProspects.size + callsRecent14).coerceAtLeast(1)) * 100.0)
                .coerceIn(0.0, 100.0)
        }

        val readingDaysRecent14 = activityLogs
            .filter { it.type == "BOOK_READING" && it.dateBdt in last14StartIso..todayIso }
            .map { it.dateBdt }
            .distinct()
            .size
        val readingConsistency = ((readingDaysRecent14 / 14.0) * 100.0).coerceIn(0.0, 100.0)

        val attendanceDaysRecent14 = attendanceHistory
            .filter { it.dateBdt in last14StartIso..todayIso && (it.firstCheckInTimeBdt.isNotBlank() || it.totalMinutes > 0L) }
            .map { it.dateBdt }
            .distinct()
            .size
        val attendanceRate = ((attendanceDaysRecent14 / 14.0) * 100.0).coerceIn(0.0, 100.0)

        val continuityScore = (followUpRate * 0.40 + attendanceRate * 0.35 + readingConsistency * 0.25)
            .coerceIn(0.0, 100.0)

        val conversions = prospects.count { it.status == "CUSTOMER" || it.status == "TEAM_MEMBER" }
        val conversionBonus = if (prospects.isNotEmpty()) {
            ((conversions * 100.0) / prospects.size).coerceIn(0.0, 100.0) * 0.25
        } else 0.0
        val overallSuccess = (continuityScore * 0.75 + conversionBonus).coerceIn(0.0, 100.0)

        val avgDailyFollowUps = callsRecent14 / 14.0
        val newProspects14 = prospects.count { it.createdDateBdt in last14StartIso..todayIso }
        val avgDailyProspects = newProspects14 / 14.0
        val avgReadingMinutes = activityLogs
            .filter { it.type == "BOOK_READING" && it.dateBdt in last14StartIso..todayIso }
            .sumOf { it.minutes } / 14.0

        val personalGoals = GwenAvatarProgressionPolicy.computeNextPersonalGoals(
            currentMonthlyIncomeBdt = monthlyIncomeBdt,
            currentTeamCount = teamSizeCount,
            avgDailyFollowUps = avgDailyFollowUps,
            avgDailyProspects = avgDailyProspects,
            avgReadingMinutes = avgReadingMinutes
        )

        val hasAnyRealRecords = prospects.isNotEmpty() ||
            activityLogs.isNotEmpty() ||
            attendanceHistory.any { it.firstCheckInTimeBdt.isNotBlank() || it.totalMinutes > 0L }

        val existing = existingAnalytics ?: GwenUserAnalytics(uid = profile.uid)
        return existing.copy(
            uid = profile.uid,
            userName = profile.name,
            gender = GwenAvatarProgressionPolicy.normalizeGender(profile.gender),
            joiningDateBdt = profile.joiningDateBdt,
            activeMonths = activeMonths,
            continuityScorePct = (continuityScore * 10).roundToLong() / 10.0,
            followUpRatePct = (followUpRate * 10).roundToLong() / 10.0,
            readingConsistencyPct = (readingConsistency * 10).roundToLong() / 10.0,
            attendanceRatePct = (attendanceRate * 10).roundToLong() / 10.0,
            overallSuccessPct = (overallSuccess * 10).roundToLong() / 10.0,
            personalGoalStage = personalGoals.stage,
            nextIncomeTarget = personalGoals.nextIncomeTargetBdt,
            nextTeamTarget = personalGoals.nextTeamTargetCount,
            hasTrackedData = hasAnyRealRecords,
            gwenNote = buildLocalInsightNote(
                salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(profile.name, profile.gender, 2),
                dueFollowUpCount = dueProspects.size,
                readingDays14 = readingDaysRecent14,
                nextIncomeTarget = personalGoals.nextIncomeTargetBdt,
                nextTeamTarget = personalGoals.nextTeamTargetCount
            )
        )
    }

    /**
     * ব্যবহারকারীর অবস্থা ও বর্তমান BDT সময় দেখে একটি উপযুক্ত গোয়েন নোটিফিকেশন নির্বাচন ও ডিসপ্যাচ করে।
     * দৈনিক সর্বোচ্চ ২টি গোয়েন কোচিং নোটিফিকেশন পাঠায় (৪ ঘণ্টার ব্যবধানে) যাতে বিরক্তি না হয়।
     */
    fun evaluateAndDispatchGwenNotification(
        profile: UserProfile,
        systemState: GwenSystemState,
        templates: List<GwenTemplate>,
        analytics: GwenUserAnalytics,
        dueFollowUpCount: Int,
        todayBookReadMinutes: Long,
        isCheckedInToday: Boolean,
        prospects: List<Prospect> = emptyList(),
        todayActivityCount: Int = 0
    ): NotificationItem? {
        if (profile.uid.isBlank() || !profile.isActive) return null

        // স্কোর-ভিত্তিক প্রায়োরিটি প্রস্পেক্ট রিমাইন্ডার (A+ / >= ৯৫ অথবা PLAN_SHOWN, ১/২/৩/৭ দিনের কুলডাউনসহ)
        if (prospects.isNotEmpty()) {
            val priorityNotif = GwenPriorityProspectReminderPolicy.evaluateAndDispatchIfDue(
                context = appContext,
                profile = profile,
                prospects = prospects,
                gwenLevel = systemState.level.toInt().coerceIn(1, 4),
                todayActivityCount = todayActivityCount
            )
            if (priorityNotif != null) {
                runCatching { GwenPointIqEngine.getInstance(appContext).recordNotificationSent(1) }
                return priorityNotif
            }
        }

        val todayIso = BangladeshTime.todayIso()
        val nowMs = BangladeshTime.nowEpochMs()
        val sentTodayKey = "gwen_sent_count_${profile.uid}_$todayIso"
        val lastSentMsKey = "gwen_last_sent_ms_${profile.uid}"
        val sentToday = prefs.getInt(sentTodayKey, 0)
        val lastSentMs = prefs.getLong(lastSentMsKey, 0L)

        // দৈনিক সর্বোচ্চ ২টি ও ন্যূনতম ৪ ঘণ্টার ব্যবধান
        if (sentToday >= 2 || (lastSentMs > 0L && nowMs - lastSentMs < 4 * 60 * 60 * 1000L)) {
            return null
        }

        val currentHourBdt = BangladeshTime.nowZoned().hour
        // রাত ১১টা থেকে সকাল ৭টা পর্যন্ত অপ্রয়োজনীয় নোটিফিকেশন পাঠাবে না
        if (currentHourBdt !in 7..22) return null

        val slot = when (currentHourBdt) {
            in 7..11 -> "MORNING"
            in 12..17 -> "AFTERNOON"
            else -> "EVENING"
        }
        val level = systemState.level.toInt().coerceIn(1, 4)
        val normGender = GwenAvatarProgressionPolicy.normalizeGender(profile.gender)
        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(profile.name, normGender, level)

        val effectiveCheckedInToday = isCheckedInToday ||
            BehaviorCoachStore(appContext).hasCheckedInTodayPersisted(profile.uid, todayIso)
        val preferredTrigger = when {
            !effectiveCheckedInToday && currentHourBdt in 8..13 -> "CHECKIN_PUSH"
            dueFollowUpCount > 0 -> "FOLLOWUP_DUE"
            todayBookReadMinutes < 15L && currentHourBdt >= 18 -> "READING_REMINDER"
            else -> "PROSPECT_GAP"
        }

        val matchingTemplates = templates.filter { tpl ->
            tpl.isActive &&
                tpl.isVerified &&
                tpl.kind.equals("NOTIFICATION", ignoreCase = true) &&
                tpl.body.isNotBlank() &&
                level in tpl.minLevel.toInt()..tpl.maxLevel.toInt() &&
                (tpl.targetGender.uppercase() == "ALL" || (normGender.isNotBlank() && tpl.targetGender.uppercase() == normGender)) &&
                (tpl.timeSlotBdt.uppercase() == "ANY" || tpl.timeSlotBdt.uppercase() == slot)
        }

        val pickedTemplate = matchingTemplates.firstOrNull {
            it.triggerType.equals(preferredTrigger, ignoreCase = true)
        } ?: matchingTemplates.firstOrNull()

        val defaultTitle = when (preferredTrigger) {
            "CHECKIN_PUSH" -> "চেক-ইন রিমাইন্ডার"
            "FOLLOWUP_DUE" -> "ফলোআপ সতর্কতা"
            "READING_REMINDER" -> "বই পড়া রিমাইন্ডার"
            else -> "নতুন প্রস্পেক্ট তাগিদ"
        }
        val title = pickedTemplate?.title
            ?.replace("• গার্ডিয়ান কোচ", "")
            ?.replace("গার্ডিয়ান কোচ", "")
            ?.replace("গার্জিয়ান কোচ", "")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.contains("লেভেল") }
            ?: defaultTitle
        cacheCurrentGwenLevel(appContext, level)
        val body = pickedTemplate?.body?.replace("{name}", salutation)?.trim()
            ?: fallbackNotificationBody(
                salutation = salutation,
                preferredTrigger = preferredTrigger,
                dueFollowUpCount = dueFollowUpCount,
                nextIncomeTarget = analytics.nextIncomeTarget,
                nextTeamTarget = analytics.nextTeamTarget
            )
        val targetRoute = pickedTemplate?.targetRoute ?: when (preferredTrigger) {
            "FOLLOWUP_DUE", "PROSPECT_GAP" -> "prospects"
            "READING_REMINDER" -> "school"
            else -> "home"
        }

        val notifId = "gwen_${profile.uid}_${todayIso}_${sentToday + 1}"
        val notification = NotificationItem(
            id = notifId,
            recipientUid = profile.uid,
            senderUid = "gwen_student",
            senderName = "গোয়েন",
            type = "GWEN_COACH",
            title = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(title),
            body = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(body),
            targetRoute = targetRoute,
            targetId = pickedTemplate?.id.orEmpty().ifBlank { preferredTrigger },
            isRead = false,
            createdAt = Timestamp(Date(nowMs))
        )

        val resolvedMood = GwenMoodEngine.resolveEmotionForNotification(
            type = notification.type,
            triggerType = preferredTrigger,
            title = notification.title,
            body = notification.body,
            dueCount = dueFollowUpCount,
            isCheckedIn = isCheckedInToday
        )
        BehaviorCoachStore(appContext).injectExternalNotifications(profile.uid, listOf(notification))
        FocusNotificationHelper.notifyNewUnread(
            context = appContext,
            notifications = listOf(notification),
            explicitMoodById = mapOf(notifId to resolvedMood)
        )
        runCatching { GwenPointIqEngine.getInstance(appContext).recordNotificationSent(1) }

        prefs.edit()
            .putInt(sentTodayKey, sentToday + 1)
            .putLong(lastSentMsKey, nowMs)
            .apply()

        return notification
    }

    /**
     * ব্যবহারকারী গোয়েনের কোনো নোটিফিকেশনে ক্লিক/রিঅ্যাক্ট করলে তা লোকাল কাউন্টারে নথিভুক্ত করে।
     */
    fun recordNotificationReaction(uid: String) {
        if (uid.isBlank()) return
        val key = "gwen_reacted_pending_$uid"
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    fun consumePendingReactions(uid: String): Int {
        if (uid.isBlank()) return 0
        val key = "gwen_reacted_pending_$uid"
        val count = prefs.getInt(key, 0)
        if (count > 0) prefs.edit().remove(key).apply()
        return count
    }

    private fun buildLocalInsightNote(
        salutation: String,
        dueFollowUpCount: Int,
        readingDays14: Int,
        nextIncomeTarget: Long,
        nextTeamTarget: Long
    ): String {
        val incText = BangladeshTime.formatBdCurrency(nextIncomeTarget.toDouble())
        val teamText = BangladeshTime.formatBdInteger(nextTeamTarget)
        val fText = BangladeshTime.formatBdInteger(dueFollowUpCount.toLong())
        val rText = BangladeshTime.formatBdInteger(readingDays14.toLong())
        return "$salutation, বকেয়া ফলোআপ $fText টি এবং গত ১৪ দিনে বই পড়া $rText দিন। স্ব-লক্ষ্য: আয় $incText ও টিম $teamText জন।"
    }

    private fun fallbackNotificationBody(
        salutation: String,
        preferredTrigger: String,
        dueFollowUpCount: Int,
        nextIncomeTarget: Long,
        nextTeamTarget: Long
    ): String {
        val inc = BangladeshTime.formatBdCurrency(nextIncomeTarget.toDouble())
        val team = BangladeshTime.formatBdInteger(nextTeamTarget)
        return when (preferredTrigger) {
            "CHECKIN_PUSH" -> "$salutation, শুভ সকাল! আজকের ফিল্ড কাজ শুরু করতে এখনই চেক-ইন দিন ও পরবর্তী $inc আয়ের পথে এগিয়ে যান।"
            "FOLLOWUP_DUE" -> "$salutation, আজ আপনার $dueFollowUpCount টি ফলোআপ অপেক্ষা করছে—সঠিক সময়ে কল দিলে কনভার্শন বাড়বে।"
            "READING_REMINDER" -> "$salutation, স্কুলে আজ অন্তত ২০ মিনিট বই পড়লে বিক্রয় দক্ষতা আরও শাণিত হবে!"
            else -> "$salutation, নিজের পূর্ববর্তী রেকর্ড ছাড়িয়ে যেতে আজ নতুন প্রস্পেক্ট যোগ করুন—পরবর্তী টিম লক্ষ্য $team জন!"
        }
    }

    companion object {
        private const val PREFS_NAME = "focus_gwen_student_local"
        private const val KEY_CACHED_GWEN_LEVEL = "cached_gwen_level"
        private const val KEY_CACHED_UID = "cached_uid"
        private const val KEY_CACHED_NAME = "cached_name"
        private const val KEY_CACHED_GENDER = "cached_gender"
        private const val KEY_CACHED_JOINING = "cached_joining_date"
        private const val KEY_CACHED_ACTIVE = "cached_active"
        private const val KEY_CACHED_ADMIN = "cached_is_admin"

        data class CachedGwenUserContext(
            val uid: String,
            val name: String,
            val gender: String,
            val joiningDateBdt: String,
            val isActive: Boolean,
            val isAdmin: Boolean
        )

        fun cacheCurrentGwenLevel(context: Context, level: Int) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_CACHED_GWEN_LEVEL, level.coerceIn(1, 4))
                .apply()
        }

        fun getCachedGwenLevel(context: Context): Int =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_CACHED_GWEN_LEVEL, 1)
                .coerceIn(1, 4)

        fun cacheUserContext(context: Context, profile: UserProfile, isAdmin: Boolean) {
            if (profile.uid.isBlank()) return
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_UID, profile.uid)
                .putString(KEY_CACHED_NAME, profile.name.ifBlank { "ব্যবহারকারী" })
                .putString(KEY_CACHED_GENDER, GwenAvatarProgressionPolicy.normalizeGender(profile.gender))
                .putString(KEY_CACHED_JOINING, profile.joiningDateBdt)
                .putBoolean(KEY_CACHED_ACTIVE, profile.isActive)
                .putBoolean(KEY_CACHED_ADMIN, isAdmin)
                .apply()
            runCatching {
                GwenMasterEngine.syncScheduleForUserRole(context, isAdmin = isAdmin, isActive = profile.isActive)
            }
        }

        fun getCachedUserContext(context: Context): CachedGwenUserContext? {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val uid = prefs.getString(KEY_CACHED_UID, "").orEmpty()
            if (uid.isBlank()) return null
            return CachedGwenUserContext(
                uid = uid,
                name = prefs.getString(KEY_CACHED_NAME, "ব্যবহারকারী").orEmpty().ifBlank { "ব্যবহারকারী" },
                gender = prefs.getString(KEY_CACHED_GENDER, "").orEmpty(),
                joiningDateBdt = prefs.getString(KEY_CACHED_JOINING, "").orEmpty(),
                isActive = prefs.getBoolean(KEY_CACHED_ACTIVE, false),
                isAdmin = prefs.getBoolean(KEY_CACHED_ADMIN, false)
            )
        }

        /**
         * ব্যাকগ্রাউন্ড অটো-স্টার্ট (বুট/শিডিউল্ড জব/প্রসেস স্টার্ট) থেকে অফলাইন বা অনলাইনে
         * গোয়েন শিক্ষার্থী ও এডমিন দৈনিক লোকাল শিক্ষক ট্রেনিং স্বয়ংক্রিয়ভাবে চালায়।
         */
        suspend fun runAutonomousLocalBackgroundEvaluation(context: Context) {
            val appCtx = context.applicationContext
            val cachedUser = getCachedUserContext(appCtx) ?: return
            if (!cachedUser.isActive) return

            val gwenRepo = com.example.data.repository.GwenRepository(appCtx)
            val studentEngine = GwenStudentBackgroundEngine(appCtx)
            val systemState = gwenRepo.getSystemStateOnce()
            val templates = gwenRepo.getTemplatesOnce()
            val allAnalytics = gwenRepo.getAllUserAnalyticsOnce()
            val todayIso = BangladeshTime.todayIso()

            // ১. এডমিন হলে BDT দিন অনুযায়ী দৈনিক লোকাল শিক্ষক ট্রেনিং স্বয়ংক্রিয়ভাবে সম্পন্ন করা
            if (cachedUser.isAdmin) {
                val todayRun = gwenRepo.getDailyRunOnce(todayIso)
                if (GeminiQuotaCalibrator.shouldRunDailyTeacher(systemState, todayRun, todayIso)) {
                    val keyStore = com.example.data.local.GwenLocalKeyStore(appCtx)
                    val teacherService = com.example.data.remote.GwenGeminiTeacherService(
                        backupKeyProvider = { keyStore.getBackupApiKey() }
                    )
                    val feedback = gwenRepo.getRecentFeedbackOnce()
                    runCatching {
                        val result = teacherService.runDailyTeacherAnalysis(
                            systemState = systemState,
                            userAnalytics = allAnalytics,
                            recentFeedback = feedback,
                            todayIsoBdt = todayIso
                        )
                        gwenRepo.commitDailyTeacherOutcome(
                            actorUid = cachedUser.uid,
                            todayIsoBdt = todayIso,
                            currentState = systemState,
                            allAnalytics = allAnalytics,
                            totalCollectedRecords = systemState.totalCollectedRecords.coerceAtLeast(allAnalytics.size.toLong()),
                            iqDelta = result.iqDelta,
                            ruleSummaryBn = result.ruleSummaryBn,
                            trainingSummaryBn = result.trainingSummaryBn,
                            generatedTemplates = result.templates,
                            hit429 = result.hit429
                        )
                    }
                }
            }

            // ২. লোকাল শিক্ষার্থী মূল্যায়ন ও সময়ানুযায়ী কোচিং নোটিফিকেশন ডিসপ্যাচ
            val refreshedState = gwenRepo.getSystemStateOnce()
            val refreshedTemplates = gwenRepo.getTemplatesOnce().ifEmpty { templates }
            val userAnalytics = allAnalytics.firstOrNull { it.uid == cachedUser.uid }
                ?: GwenUserAnalytics(
                    uid = cachedUser.uid,
                    userName = cachedUser.name,
                    gender = cachedUser.gender,
                    joiningDateBdt = cachedUser.joiningDateBdt
                )
            val profile = UserProfile(
                id = cachedUser.uid,
                uid = cachedUser.uid,
                name = cachedUser.name,
                gender = cachedUser.gender,
                joiningDateBdt = cachedUser.joiningDateBdt,
                isActive = cachedUser.isActive
            )
            val dispatched = studentEngine.evaluateAndDispatchGwenNotification(
                profile = profile,
                systemState = refreshedState,
                templates = refreshedTemplates,
                analytics = userAnalytics,
                dueFollowUpCount = 0,
                todayBookReadMinutes = 0L,
                isCheckedInToday = false
            )
            if (dispatched != null) {
                gwenRepo.upsertUserAnalytics(
                    userAnalytics.copy(notifSentCount = userAnalytics.notifSentCount + 1L)
                )
                gwenRepo.logAuditEvent(
                    what = "${cachedUser.name}-কে অটো-স্টার্ট গোয়েন নোটিফিকেশন প্রেরণ",
                    why = dispatched.title,
                    count = 1L,
                    actor = "GWEN",
                    targetUid = cachedUser.uid
                )
            }
        }
    }
}
