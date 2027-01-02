package com.example.domain.gwen

import androidx.annotation.DrawableRes
import com.example.R
import com.example.data.model.GwenUserAnalytics
import com.example.data.model.UserProfile
import com.example.domain.time.BangladeshTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * গোয়েনের ৪টি লেভেলের অবতার, দ্বি-শর্ত ভিত্তিক আপগ্রেড নীতি,
 * ব্যবহারকারীর জেন্ডার অনুযায়ী সম্বোধন এবং স্ব-তুলনামূলক আনলিমিটেড লক্ষ্য নির্ধারণের নীতি।
 */
object GwenAvatarProgressionPolicy {

    const val GWEN_NAME_BN = "গোয়েন"
    const val GWEN_FULL_FORM_TITLE = "G.W.E.N — Guidance • Willpower • Empowerment • Nurture"
    const val GWEN_MEANING_BN =
        "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের কাজে আপনাকে দিকনির্দেশনা দেওয়া, কাজের ইচ্ছা ও মনোবল জাগানো, আত্মবিশ্বাসী করা এবং সম্পর্ক ও ফলোআপ এগিয়ে নেওয়ার সঙ্গী।"

    const val BASE_AGE_YEARS = 7
    const val AGE_AT_TWO_YEARS = 20
    const val AGE_SPAN_TO_TWENTY = 13 // ২০ - ৭ = ১৩ বছর
    const val TWO_YEARS_DAYS = 730L // ২ বছর = ৭৩০ দিন (৩৬৫ x ২)
    const val ONE_YEAR_DAYS = 365L

    /** গ্লোবাল গোয়েন রিসেট শুরুর তারিখ: ০১/০১/২০২৭ বাংলাদেশ সময় (সকল ব্যবহারকারীর জন্য এক) */
    val GWEN_RESET_START_DATE: LocalDate = LocalDate.of(2027, 1, 1)
    val GWEN_RESET_START_EPOCH_MS: Long = GWEN_RESET_START_DATE
        .atStartOfDay(BangladeshTime.BD_ZONE)
        .toInstant()
        .toEpochMilli()

    fun effectiveGlobalStartEpochMs(startedAtMs: Long): Long =
        maxOf(startedAtMs, GWEN_RESET_START_EPOCH_MS)

    data class ReconciledTeamSuccessMetrics(
        val trackedUsersCount: Int,
        val avgContinuityPct: Double,
        val avgFollowUpPct: Double,
        val avgReadingPct: Double,
        val avgAttendancePct: Double,
        val avgSuccessPct: Double,
        val hasAnyData: Boolean
    )

    /**
     * গার্ডিয়ান লাইফ ইন্স্যুরেন্সে গোয়েনের ৪টি স্তরের বিস্তারিত তথ্য।
     */
    data class GwenLevelDescriptor(
        val level: Int,
        val roleTitleBn: String,
        val titleBn: String,
        val personaSubtitleBn: String,
        val minMonths: Int,
        val minIq: Double,
        val minSuccessPct: Double,
        @DrawableRes val drawableRes: Int
    )

    /**
     * ব্যবহারকারীর পূর্ববর্তী রেকর্ডের তুলনায় স্ব-তুলনামূলক পরবর্তী লক্ষ্যমাত্রা।
     */
    data class PersonalGoalTargets(
        val stage: Long,
        val nextIncomeTargetBdt: Long,
        val nextTeamTargetCount: Long,
        val followUpTargetPerDay: Int,
        val newProspectTargetPerDay: Int,
        val readingTargetMinutes: Int
    )

    private val LEVEL_DESCRIPTORS = listOf(
        GwenLevelDescriptor(
            level = 1,
            roleTitleBn = "জুনিয়র সহকারী",
            titleBn = "জুনিয়র সহকারী",
            personaSubtitleBn = "দিকনির্দেশনা ও নতুন কাজের ইচ্ছা জাগানো সঙ্গী",
            minMonths = 0,
            minIq = 0.0,
            minSuccessPct = 0.0,
            drawableRes = R.drawable.gwen_level_1
        ),
        GwenLevelDescriptor(
            level = 2,
            roleTitleBn = "ফিল্ড সহকারী",
            titleBn = "ফিল্ড সহকারী",
            personaSubtitleBn = "মনোবল ও ফলোআপের গতি বাড়ানো সহকারী",
            minMonths = 3,
            minIq = 40.0,
            minSuccessPct = 40.0,
            drawableRes = R.drawable.gwen_level_2
        ),
        GwenLevelDescriptor(
            level = 3,
            roleTitleBn = "সিনিয়র সহকারী",
            titleBn = "সিনিয়র সহকারী",
            personaSubtitleBn = "আত্মবিশ্বাস ও সম্পর্ক যত্নে দক্ষ কৌশলবিদ",
            minMonths = 9,
            minIq = 70.0,
            minSuccessPct = 60.0,
            drawableRes = R.drawable.gwen_level_3
        ),
        GwenLevelDescriptor(
            level = 4,
            roleTitleBn = "সিনিয়র মেন্টর",
            titleBn = "সিনিয়র মেন্টর",
            personaSubtitleBn = "Guidance, Willpower, Empowerment ও Nurture-এ পরিপক্ব লিডার",
            minMonths = 15,
            minIq = 100.0,
            minSuccessPct = 85.0,
            drawableRes = R.drawable.gwen_level_4
        )
    )

    /**
     * শুরুর সময় থেকে ঠিক ২ বছরে (৭৩০ দিনে) গোয়েনের বয়স ৭ বছর থেকে ২০ বছরে পৌঁছায়
     * এবং ২০ বছর হওয়ার পর প্রতি বছর স্বাভাবিক নিয়মে (+১ বছর/বছর) বাড়তে থাকে (২১, ২২, ২৩...)।
     */
    fun computeGwenAgeYears(
        startedAtMs: Long,
        ageMonthsFallback: Long = 0L,
        nowMs: Long = BangladeshTime.nowEpochMs()
    ): Int {
        val globalStartMs = effectiveGlobalStartEpochMs(startedAtMs)
        return if (globalStartMs > 0L) {
            if (nowMs <= globalStartMs) {
                BASE_AGE_YEARS
            } else {
                val startDate = BangladeshTime.epochToZoned(globalStartMs).toLocalDate()
                val nowDate = BangladeshTime.epochToZoned(nowMs).toLocalDate()
                val elapsedDays = ChronoUnit.DAYS.between(startDate, nowDate).coerceAtLeast(0L)
                if (elapsedDays <= TWO_YEARS_DAYS) {
                    val fraction = elapsedDays.toDouble() / TWO_YEARS_DAYS.toDouble()
                    (BASE_AGE_YEARS + kotlin.math.floor(AGE_SPAN_TO_TWENTY * fraction).toInt())
                        .coerceIn(BASE_AGE_YEARS, AGE_AT_TWO_YEARS)
                } else {
                    val extraYears = ((elapsedDays - TWO_YEARS_DAYS) / ONE_YEAR_DAYS).toInt()
                    AGE_AT_TWO_YEARS + extraYears.coerceAtLeast(0)
                }
            }
        } else {
            val safeMonths = ageMonthsFallback.coerceAtLeast(0L)
            if (safeMonths <= 24L) {
                val fraction = safeMonths.toDouble() / 24.0
                (BASE_AGE_YEARS + kotlin.math.floor(AGE_SPAN_TO_TWENTY * fraction).toInt())
                    .coerceIn(BASE_AGE_YEARS, AGE_AT_TWO_YEARS)
            } else {
                val extraYears = ((safeMonths - 24L) / 12L).toInt()
                AGE_AT_TWO_YEARS + extraYears.coerceAtLeast(0)
            }
        }
    }

    /**
     * গোয়েনের প্রদর্শিত বয়স বাংলায় ফরম্যাট করে (শুরুতে ৭ বছর, ২ বছরে ২০ বছর, এরপর প্রতি বছর +১ বছর)।
     */
    fun formatGwenAgeBn(
        startedAtMs: Long,
        ageMonths: Long = 0L,
        nowMs: Long = BangladeshTime.nowEpochMs()
    ): String {
        val years = computeGwenAgeYears(startedAtMs, ageMonths, nowMs)
        return "${BangladeshTime.toBengaliDigits(years.toString())} বছর"
    }

    fun formatGwenAgeBn(ageMonths: Long): String {
        val years = computeGwenAgeYears(startedAtMs = 0L, ageMonthsFallback = ageMonths)
        return "${BangladeshTime.toBengaliDigits(years.toString())} বছর"
    }

    /**
     * ব্যবহারকারীর কাছে কোনো নোটিফিকেশন, টিপস বা হলোগ্রাম সংলাপে গোয়েনের বয়স (যেমন ৭ বছর বা কোনো বয়স)
     * কখনোই যেন প্রকাশিত না হয় তা নিশ্চিত করে।
     */
    fun sanitizeNoAgeForUser(text: String): String {
        if (text.isBlank()) return text
        var cleaned = text
        // বন্ধনীতে থাকা বয়স যেমন (৭ বছর), (৭ বছর বয়সে), (বয়স ৭ বছর)
        cleaned = cleaned.replace(
            Regex("\\(\\s*(?:ব[য়য়]স\\s*)?[০-৯0-9]+\\s*বছর(?:ের)?(?:\\s*অভিজ্ঞতা[য়য়]|\\s*ব[য়য়]সে)?\\s*\\)"),
            ""
        )
        // সরাসরি বাক্যে থাকা "৭ বছরের অভিজ্ঞতায় বলছি:" বা "বয়স ৭ বছর" বা "বয়স ৭"
        cleaned = cleaned.replace(
            Regex("[০-৯0-9]+\\s*বছরের\\s*অভিজ্ঞতা[য়য়](?:\\s*বলছি)?\\s*[:,-]?"),
            ""
        )
        cleaned = cleaned.replace(
            Regex("•?\\s*ব[য়য়]স\\s*[:\\-]?\\s*[০-৯0-9]+(?:\\s*বছর)?\\s*•?"),
            " "
        )
        cleaned = cleaned.replace(
            Regex("আমি\\s+[০-৯0-9]+\\s*বছরের"),
            "আমি"
        )
        cleaned = cleaned.replace(
            Regex("আমার\\s+ব[য়য়]স\\s+[০-৯0-9]+(?:\\s*বছর)?"),
            ""
        )
        return cleaned
            .replace(Regex("\\s{2,}"), " ")
            .replace(Regex("\\s+([,.!?—:])"), "$1")
            .trim()
    }

    /**
     * IQ স্কোর এবং ডেইলি রানের ইতিহাসের মধ্যে শূন্য গরমিল নিশ্চিত করে (Single Source of Truth)।
     */
    fun reconcileIqFromDailyRuns(runs: List<com.example.data.model.GwenDailyRun>): Double {
        val completedRuns = runs.filter { it.status.equals("COMPLETED", ignoreCase = true) }
        if (completedRuns.isEmpty()) return 0.0
        val total = completedRuns.sumOf { it.iqDelta }.coerceIn(0.0, GwenIqEvaluator.MAX_IQ)
        return (total * 10.0).roundToLong() / 10.0
    }

    fun hasRealAnalyticsData(analytics: GwenUserAnalytics): Boolean {
        return analytics.hasTrackedData ||
            analytics.continuityScorePct > 0.0 ||
            analytics.followUpRatePct > 0.0 ||
            analytics.readingConsistencyPct > 0.0 ||
            analytics.attendanceRatePct > 0.0 ||
            analytics.overallSuccessPct > 0.0
    }

    fun computeReconciledTeamMetrics(allAnalytics: List<GwenUserAnalytics>): ReconciledTeamSuccessMetrics {
        val tracked = allAnalytics.filter { hasRealAnalyticsData(it) }
        if (tracked.isEmpty()) {
            return ReconciledTeamSuccessMetrics(
                trackedUsersCount = 0,
                avgContinuityPct = 0.0,
                avgFollowUpPct = 0.0,
                avgReadingPct = 0.0,
                avgAttendancePct = 0.0,
                avgSuccessPct = 0.0,
                hasAnyData = false
            )
        }
        fun avgRounded(selector: (GwenUserAnalytics) -> Double): Double {
            val raw = tracked.map(selector).average().takeIf { !it.isNaN() } ?: 0.0
            return (raw.coerceIn(0.0, 100.0) * 10.0).roundToLong() / 10.0
        }
        return ReconciledTeamSuccessMetrics(
            trackedUsersCount = tracked.size,
            avgContinuityPct = avgRounded { it.continuityScorePct },
            avgFollowUpPct = avgRounded { it.followUpRatePct },
            avgReadingPct = avgRounded { it.readingConsistencyPct },
            avgAttendancePct = avgRounded { it.attendanceRatePct },
            avgSuccessPct = avgRounded { it.overallSuccessPct },
            hasAnyData = true
        )
    }

    fun formatMetricPctOrNoDataBn(pct: Double, hasData: Boolean): String {
        if (!hasData) return "তথ্য নেই / গণনাধীন"
        val rounded = (pct.coerceIn(0.0, 100.0) * 10.0).roundToLong() / 10.0
        val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else "%.1f".format(rounded)
        return "${BangladeshTime.toBengaliDigits(text)}%"
    }

    /**
     * ব্যবহারকারীদের জন্য IQ সর্বদা ২-অঙ্কের পূর্ণ সংখ্যা (দশমিক ছাড়া), যেমন: 0.23 -> ০০, 5.8 -> ০৫, 12.4 -> ১২।
     */
    fun formatIqForUserBn(iqScore: Double): String {
        val whole = kotlin.math.floor(iqScore.coerceIn(0.0, GwenIqEvaluator.MAX_IQ)).toInt().coerceAtLeast(0)
        val padded = java.lang.String.format(java.util.Locale.US, "%02d", whole)
        return BangladeshTime.toBengaliDigits(padded)
    }

    /**
     * অ্যাডমিন IQ পেজের জন্য সঠিক দশমিক মান (যেমন: ০.২৩)।
     */
    fun formatIqAdminDecimalBn(iqScore: Double): String {
        val clamped = iqScore.coerceIn(0.0, GwenIqEvaluator.MAX_IQ)
        val text = java.lang.String.format(java.util.Locale.US, "%.2f", clamped)
        return BangladeshTime.toBengaliDigits(text)
    }

    fun formatIqBadgeTextBn(iqScore: Double): String {
        return "IQ ${formatIqForUserBn(iqScore)}"
    }

    /**
     * দ্বি-শর্ত (সময়/মাস + IQ এবং সফলতার হার) যাচাই করে গোয়েনের বর্তমান লেভেল (১-৪) নির্ধারণ করে।
     * যেকোনো একটি শর্ত পূরণ না হলে গোয়েন আগের লেভেলেই থাকবে।
     */
    fun evaluateLevel(
        ageMonths: Int,
        iqScore: Double,
        successRatePct: Double
    ): Int {
        return when {
            ageMonths >= 15 && iqScore >= 100.0 && successRatePct >= 85.0 -> 4
            ageMonths >= 9 && iqScore >= 70.0 && successRatePct >= 60.0 -> 3
            ageMonths >= 3 && iqScore >= 40.0 && successRatePct >= 40.0 -> 2
            else -> 1
        }
    }

    /**
     * নির্দিষ্ট লেভেলের বিবরণ ও অবতার ছবি প্রদান করে।
     */
    fun descriptorForLevel(level: Int): GwenLevelDescriptor {
        val clamped = level.coerceIn(1, 4)
        return LEVEL_DESCRIPTORS.first { it.level == clamped }
    }

    @DrawableRes
    fun avatarDrawableForLevel(level: Int): Int = descriptorForLevel(level).drawableRes

    /**
     * শুরু হওয়ার তারিখ (startedAtMs) বা ব্যবহারকারীর জয়েনিং তারিখ থেকে BDT অনুযায়ী পূর্ণ মাস গণনা করে।
     */
    fun computeAgeMonthsFromEpoch(startedAtMs: Long, nowMs: Long = BangladeshTime.nowEpochMs()): Int {
        val globalStartMs = effectiveGlobalStartEpochMs(startedAtMs)
        if (nowMs <= globalStartMs) return 0
        val startDate = BangladeshTime.epochToZoned(globalStartMs).toLocalDate()
        val nowDate = BangladeshTime.epochToZoned(nowMs).toLocalDate()
        return ChronoUnit.MONTHS.between(startDate, nowDate).toInt().coerceAtLeast(0)
    }

    fun computeActiveMonthsFromJoining(
        joiningDateBdt: String,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): Int {
        val joinDate = BangladeshTime.parseIsoDate(joiningDateBdt) ?: return 0
        if (joinDate.isAfter(todayDate)) return 0
        return ChronoUnit.MONTHS.between(joinDate, todayDate).toInt().coerceAtLeast(0)
    }

    /**
     * ১ মাস বা তার বেশি সময় ধরে সক্রিয় থাকা ব্যবহারকারীদের ফিল্টার করে।
     */
    fun filterUsersOverOneMonth(
        analytics: List<GwenUserAnalytics>,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): List<GwenUserAnalytics> {
        return analytics.filter { entry ->
            val computedMonths = if (entry.joiningDateBdt.length == 10) {
                maxOf(entry.activeMonths.toInt(), computeActiveMonthsFromJoining(entry.joiningDateBdt, todayDate))
            } else {
                entry.activeMonths.toInt()
            }
            computedMonths >= 1
        }.sortedByDescending { it.overallSuccessPct }
    }

    /**
     * ব্যবহারকারীর জেন্ডার অনুযায়ী বাংলা সম্বোধন এবং সুর নির্ধারণ করে।
     */
    fun normalizeGender(rawGender: String): String = when (rawGender.trim().uppercase()) {
        "MALE", "পুরুষ" -> "MALE"
        "FEMALE", "নারী", "মহিলা" -> "FEMALE"
        else -> ""
    }

    fun resolveUserSalutation(userName: String, gender: String, level: Int): String {
        val firstName = userName.trim().split(" ").firstOrNull()?.takeIf { it.isNotBlank() } ?: "বন্ধু"
        return when (normalizeGender(gender)) {
            "MALE" -> when {
                level >= 4 -> "$firstName সাহেব"
                level == 3 -> "$firstName ভাই"
                else -> "$firstName ভাইয়া"
            }
            "FEMALE" -> when {
                level >= 4 -> "$firstName ম্যাডাম"
                level == 3 -> "$firstName আপু"
                else -> "$firstName আপু"
            }
            else -> firstName
        }
    }

    /**
     * কারও সাথে তুলনা না করে ব্যবহারকারীর নিজস্ব পূর্ববর্তী রেকর্ড ছাড়িয়ে যাওয়ার জন্য
     * আনলিমিটেড স্ব-তুলনামূলক পরবর্তী লক্ষ্যমাত্রা হিসাব করে।
     */
    fun computeNextPersonalGoals(
        currentMonthlyIncomeBdt: Double,
        currentTeamCount: Int,
        avgDailyFollowUps: Double,
        avgDailyProspects: Double,
        avgReadingMinutes: Double
    ): PersonalGoalTargets {
        // আয় মাইলফলক: ৫০,০০০ -> ৭০,০০০ -> ১,০০,০০০ -> ১,৫০,০০০ -> ২,০০,০০০ ... এরপর প্রতি ধাপে +৩০% (আনলিমিটেড)
        val incomeMilestones = listOf(50_000L, 70_000L, 100_000L, 150_000L, 200_000L, 300_000L, 500_000L)
        val nextIncome = incomeMilestones.firstOrNull { currentMonthlyIncomeBdt < it }
            ?: run {
                val stepped = (currentMonthlyIncomeBdt * 1.25 / 10_000.0).roundToLong() * 10_000L
                maxOf(stepped, currentMonthlyIncomeBdt.roundToLong() + 50_000L)
            }

        // টিম মাইলফলক: ১০ -> ১৫ -> ২৫ -> ৫০ -> ১০০ -> ১৫০ ... এরপর প্রতি ধাপে +২৫% (আনলিমিটেড)
        val teamMilestones = listOf(10L, 15L, 25L, 50L, 100L, 150L, 250L)
        val nextTeam = teamMilestones.firstOrNull { currentTeamCount < it }
            ?: maxOf((currentTeamCount * 1.25).roundToLong(), currentTeamCount + 25L)

        val stage = when {
            nextIncome >= 500_000L || nextTeam >= 150L -> 6L
            nextIncome >= 200_000L || nextTeam >= 100L -> 5L
            nextIncome >= 150_000L || nextTeam >= 50L -> 4L
            nextIncome >= 100_000L || nextTeam >= 25L -> 3L
            nextIncome >= 70_000L || nextTeam >= 15L -> 2L
            else -> 1L
        }

        val followUpGoal = maxOf(5, (avgDailyFollowUps + 1.5).roundToLong().toInt())
        val prospectGoal = maxOf(3, (avgDailyProspects + 1.0).roundToLong().toInt())
        val readingGoal = maxOf(20, ((avgReadingMinutes + 5.0) / 5.0).roundToLong().toInt() * 5).coerceAtMost(90)

        return PersonalGoalTargets(
            stage = stage,
            nextIncomeTargetBdt = nextIncome,
            nextTeamTargetCount = nextTeam,
            followUpTargetPerDay = followUpGoal,
            newProspectTargetPerDay = prospectGoal,
            readingTargetMinutes = readingGoal
        )
    }

    /**
     * সিস্টেমের মোট সংগ্রহ ও গড় দক্ষতার ওপর ভিত্তি করে সিম্পল লিভ-লেভেল বর্ণনা।
     */
    fun isUserProfileMatched(profile: UserProfile, uid: String): Boolean =
        profile.uid == uid || profile.id == uid
}
