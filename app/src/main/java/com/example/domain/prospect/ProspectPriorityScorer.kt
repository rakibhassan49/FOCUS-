package com.example.domain.prospect

import com.example.data.model.Prospect
import com.example.domain.time.BangladeshTime
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class FamilyResponsibilityOption(
    val code: String,
    val labelBn: String,
    val points: Int
) {
    BACHELOR_NO_BURDEN(
        code = "BACHELOR_NO_BURDEN",
        labelBn = "ব্যাচেলর (কোনো বড় দায়িত্ব নেই)",
        points = 4
    ),
    BACHELOR_WITH_FAMILY(
        code = "BACHELOR_WITH_FAMILY",
        labelBn = "ব্যাচেলর (বাবা-মা বা পরিবারের দায়িত্ব আছে)",
        points = 8
    ),
    MARRIED_NO_CHILDREN(
        code = "MARRIED_NO_CHILDREN",
        labelBn = "বিবাহিত (সন্তান নেই)",
        points = 12
    ),
    MARRIED_ONE_CHILD(
        code = "MARRIED_ONE_CHILD",
        labelBn = "বিবাহিত (১টি সন্তান)",
        points = 16
    ),
    MARRIED_TWO_PLUS_CHILDREN(
        code = "MARRIED_TWO_PLUS_CHILDREN",
        labelBn = "বিবাহিত (২ বা ততোধিক সন্তান)",
        points = 20
    );

    companion object {
        fun fromCode(code: String): FamilyResponsibilityOption? =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }

        fun inferFromProspect(prospect: Prospect): FamilyResponsibilityOption {
            fromCode(prospect.familyResponsibilityStatus)?.let { return it }
            val marital = prospect.maritalStatus.trim().uppercase(Locale.US)
            val children = prospect.childrenCount.toInt().coerceAtLeast(0)
            val members = prospect.familyMembers.toInt().coerceAtLeast(1)
            return when {
                marital == "MARRIED" && children >= 2 -> MARRIED_TWO_PLUS_CHILDREN
                marital == "MARRIED" && children == 1 -> MARRIED_ONE_CHILD
                marital == "MARRIED" -> MARRIED_NO_CHILDREN
                children >= 2 -> MARRIED_TWO_PLUS_CHILDREN
                children == 1 -> MARRIED_ONE_CHILD
                members >= 2 -> BACHELOR_WITH_FAMILY
                else -> BACHELOR_NO_BURDEN
            }
        }
    }
}

enum class MeetingAccessibilityOption(
    val code: String,
    val labelBn: String,
    val points: Int
) {
    HARD(code = "HARD", labelBn = "কঠিন", points = 5),
    MEDIUM(code = "MEDIUM", labelBn = "মাঝারি", points = 12),
    EASY(code = "EASY", labelBn = "সহজ", points = 19);

    companion object {
        fun fromCode(code: String): MeetingAccessibilityOption? =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }

        fun inferFromProspect(prospect: Prospect): MeetingAccessibilityOption =
            fromCode(prospect.meetingAccessibility) ?: MEDIUM
    }
}

enum class ProspectPriorityGrade(
    val code: String,
    val titleBn: String,
    val colorHex: Long,
    val sortRank: Int
) {
    A_PLUS(
        code = "A+",
        titleBn = "হট প্রস্পেক্ট (সর্বোচ্চ অগ্রাধিকার)",
        colorHex = 0xFF2E7D32,
        sortRank = 4
    ),
    A(
        code = "A",
        titleBn = "ওয়ার্ম প্রস্পেক্ট (ভালো সম্ভাবনা)",
        colorHex = 0xFF1976D2,
        sortRank = 3
    ),
    B(
        code = "B",
        titleBn = "মাঝারি প্রস্পেক্ট (ফলো-আপ)",
        colorHex = 0xFFEF6C00,
        sortRank = 2
    ),
    C(
        code = "C",
        titleBn = "কোল্ড প্রস্পেক্ট (কম অগ্রাধিকার)",
        colorHex = 0xFFD32F2F,
        sortRank = 1
    );

    companion object {
        fun fromScore(totalScore: Double): ProspectPriorityGrade = when {
            totalScore >= 95.0 -> A_PLUS
            totalScore >= 70.0 -> A
            totalScore >= 40.0 -> B
            else -> C
        }
    }
}

data class ProspectPriorityScoreResult(
    val isValid: Boolean,
    val totalScore: Double = 0.0,
    val grade: ProspectPriorityGrade? = null,
    val incomePoints: Double = 0.0,
    val agePoints: Int = 0,
    val familyPoints: Int = 0,
    val meetingPoints: Int = 0,
    val minIdealAge: Int = 18,
    val maxIdealAge: Int = 55,
    val effectiveAgentAge: Int = 35,
    val familyOption: FamilyResponsibilityOption = FamilyResponsibilityOption.BACHELOR_NO_BURDEN,
    val meetingOption: MeetingAccessibilityOption = MeetingAccessibilityOption.MEDIUM,
    val errorMessageBn: String? = null,
    val warningMessageBn: String? = null,
    val usedDefaultAgentAge: Boolean = false
) {
    val isOutsideIdealAgeRange: Boolean get() = warningMessageBn != null
    val isHotPriorityForGwen: Boolean get() = isValid && totalScore >= ProspectPriorityScorer.HOT_SCORE_THRESHOLD
}

/**
 * প্রস্পেক্ট প্রায়োরিটি স্কোরিং ইঞ্জিন (১০০% রিয়েল সূত্র — কোনো ক্যাপ নেই)।
 *
 * ১. মাসিক আয় (আনলিমিটেড): (মাসিক আয় / ১০০০) × ০.৪০ (০ বা ঋণাত্মক হলে ০)
 * ২. বয়স (১৮–৫৫ সীমা; এজেন্টের বয়স ±১০ বছর আদর্শ সীমা):
 *    - সীমার ভেতরে: (maxAge - prospectAge) + 1
 *    - maxAge-এর বেশি: maxAge - prospectAge (ঋণাত্মক)
 *    - minAge-এর কম: prospectAge - minAge (ঋণাত্মক)
 * ৩. পরিবার ও দায়িত্ব: ৪ / ৮ / ১২ / ১৬ / ২০ পয়েন্ট
 * ৪. সাক্ষাতের সহজলভ্যতা: ৫ (কঠিন) / ১২ (মাঝারি) / ১৯ (সহজ) পয়েন্ট
 *
 * গ্রেডিং:
 * - >= 95.0 : A+ (সবুজ)
 * - 70.0–94.9 : A (নীল)
 * - 40.0–69.9 : B (কমলা)
 * - < 40.0 : C (লাল)
 */
object ProspectPriorityScorer {

    const val MIN_PROSPECT_AGE = 18
    const val MAX_PROSPECT_AGE = 55
    const val AGE_IDEAL_DELTA = 10
    const val DEFAULT_FALLBACK_AGENT_AGE = 35
    const val INCOME_POINTS_PER_1000 = 0.40
    const val HOT_SCORE_THRESHOLD = 95.0

    const val ERROR_INVALID_PROSPECT_AGE_BN = "প্রস্পেক্টের বয়স ১৮ থেকে ৫৫ বছরের মধ্যে হতে হবে।"
    const val WARNING_OUTSIDE_IDEAL_RANGE_BN = "এই প্রস্পেক্ট আপনার আদর্শ বয়সসীমার বাইরে, তাই ঋণাত্মক পয়েন্ট যুক্ত হয়েছে"

    fun computeIncomePoints(monthlyIncomeBdt: Double): Double {
        if (monthlyIncomeBdt <= 0.0) return 0.0
        return (monthlyIncomeBdt / 1000.0) * INCOME_POINTS_PER_1000
    }

    fun computeIdealAgeBounds(agentAge: Int): Pair<Int, Int> {
        val safeAgent = agentAge.coerceIn(18, 65)
        val minAge = max(MIN_PROSPECT_AGE, safeAgent - AGE_IDEAL_DELTA)
        val maxAge = min(MAX_PROSPECT_AGE, safeAgent + AGE_IDEAL_DELTA)
        return minAge to maxAge
    }

    fun computeAgePoints(prospectAge: Int, minAge: Int, maxAge: Int): Int = when {
        prospectAge in minAge..maxAge -> (maxAge - prospectAge) + 1
        prospectAge > maxAge -> maxAge - prospectAge
        else -> prospectAge - minAge
    }

    fun roundOneDecimal(value: Double): Double =
        (value * 10.0).roundToLong() / 10.0

    fun formatScoreBn(score: Double): String {
        val formatted = String.format(Locale.US, "%.1f", roundOneDecimal(score))
        return BangladeshTime.toBengaliDigits(formatted)
    }

    fun formatSignedPointsBn(points: Double): String {
        val rounded = roundOneDecimal(points)
        val str = if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
        val bn = BangladeshTime.toBengaliDigits(str)
        return if (rounded > 0.0) "+$bn" else bn
    }

    fun score(
        agentAge: Int,
        prospectAge: Int,
        monthlyIncomeBdt: Double,
        familyOption: FamilyResponsibilityOption,
        meetingOption: MeetingAccessibilityOption
    ): ProspectPriorityScoreResult {
        val usedDefault = agentAge !in 18..65
        val effectiveAgentAge = if (usedDefault) DEFAULT_FALLBACK_AGENT_AGE else agentAge
        val (minAge, maxAge) = computeIdealAgeBounds(effectiveAgentAge)

        if (prospectAge !in MIN_PROSPECT_AGE..MAX_PROSPECT_AGE) {
            return ProspectPriorityScoreResult(
                isValid = false,
                minIdealAge = minAge,
                maxIdealAge = maxAge,
                effectiveAgentAge = effectiveAgentAge,
                familyOption = familyOption,
                meetingOption = meetingOption,
                errorMessageBn = ERROR_INVALID_PROSPECT_AGE_BN,
                usedDefaultAgentAge = usedDefault
            )
        }

        val incomePts = computeIncomePoints(monthlyIncomeBdt)
        val agePts = computeAgePoints(prospectAge, minAge, maxAge)
        val familyPts = familyOption.points
        val meetingPts = meetingOption.points
        val total = roundOneDecimal(incomePts + agePts + familyPts + meetingPts)
        val grade = ProspectPriorityGrade.fromScore(total)
        val warning = if (prospectAge !in minAge..maxAge) WARNING_OUTSIDE_IDEAL_RANGE_BN else null

        return ProspectPriorityScoreResult(
            isValid = true,
            totalScore = total,
            grade = grade,
            incomePoints = roundOneDecimal(incomePts),
            agePoints = agePts,
            familyPoints = familyPts,
            meetingPoints = meetingPts,
            minIdealAge = minAge,
            maxIdealAge = maxAge,
            effectiveAgentAge = effectiveAgentAge,
            familyOption = familyOption,
            meetingOption = meetingOption,
            errorMessageBn = null,
            warningMessageBn = warning,
            usedDefaultAgentAge = usedDefault
        )
    }

    fun scoreProspect(
        prospect: Prospect,
        agentAge: Int
    ): ProspectPriorityScoreResult {
        val familyOption = FamilyResponsibilityOption.inferFromProspect(prospect)
        val meetingOption = MeetingAccessibilityOption.inferFromProspect(prospect)
        return score(
            agentAge = agentAge,
            prospectAge = prospect.age.toInt(),
            monthlyIncomeBdt = prospect.monthlyIncome,
            familyOption = familyOption,
            meetingOption = meetingOption
        )
    }
}
