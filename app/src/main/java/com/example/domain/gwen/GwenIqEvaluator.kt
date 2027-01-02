package com.example.domain.gwen

import com.example.data.model.GwenDailyRun
import com.example.data.model.GwenFeedbackEntry
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * সক্ষমতা-ভিত্তিক IQ মূল্যায়ন ইঞ্জিন (নির্দিষ্ট ৭-ফ্যাক্টর ওয়েটেড সূত্র):
 * - রান সংখ্যা, ইউজার সংখ্যা বা কাঁচা ডেটার পরিমাণ দিয়ে IQ কখনো বাড়ায় না।
 * - ৭টি ওয়েটেড ফ্যাক্টর (প্রতিটি ০..১০০):
 *   1. ডিকশনারি/টেমপ্লেট বৈচিত্র্য ও গভীরতা: 0.20
 *   2. কাজের দক্ষতা ও ধারাবাহিকতা: 0.20
 *   3. নতুন শেখার ডেল্টা (একই ডেটায় ০): 0.15
 *   4. ইন্টেন্ট/বানান-ভুল বোঝার হার: 0.15
 *   5. সীমা/ফলব্যাক গুণমান: 0.10
 *   6. রিগ্রেশন পেনাল্টি (গুণমান স্কোর ১০০ - পেনাল্টি%): 0.10
 *   7. ধাপ/ক্লিক সাশ্রয়: 0.10
 * - `RawIQ = round(clamp(weightedScore * 1.6, 1.0, 160.0))`
 * - বয়স ক্যাপ (৭ → ২৪ মাসে ২০ → ২০-এর পর প্রতি বছর +১): `FinalIQ = min(RawIQ, ageCap)`
 * - সফট ড্রপ: প্রতি আপডেটে সর্বোচ্চ ১০% (ন্যূনতম ১.০ পয়েন্ট)।
 */
object GwenIqEvaluator {

    const val MAX_IQ = 160.0
    const val MIN_IQ = 1.0
    const val MAX_DROP_RATIO = 0.10
    const val MIN_DROP_FLOOR = 1.0

    /**
     * ৮০/২০ ওয়েটেড সূত্র:
     * - ৮০% গোয়েনের নিজের জ্ঞান, বোঝার ক্ষমতা ও নির্ভরযোগ্যতা:
     *   1. ডিকশনারি/টেমপ্লেট বৈচিত্র্য ও গভীরতা: 0.25
     *   2. নতুন শেখার ডেল্টা (একই ডেটায় ০): 0.20
     *   3. ইন্টেন্ট/বানান-ভুল বোঝার হার (ফিডব্যাকভিত্তিক): 0.20
     *   4. সীমা/ফলব্যাক ও রিগ্রেশন-স্বাস্থ্য (নির্ভরযোগ্যতা): 0.15 (7.5% fallback + 7.5% regressionHealth)
     * - ২০% পরামর্শ মেনে চলার বাস্তব প্রভাব (কাঁচা সেলস/উপস্থিতি নয়):
     *   5. পরামর্শ প্রতিক্রিয়া হার (`notifReactedCount / notifSentCount`): 0.20
     */
    const val WEIGHT_DICTIONARY_DIVERSITY = 0.25
    const val WEIGHT_ADVICE_IMPACT = 0.20
    const val WEIGHT_WORK_EFFICIENCY = WEIGHT_ADVICE_IMPACT // backward compatibility alias
    const val WEIGHT_LEARNING_DELTA = 0.20
    const val WEIGHT_INTENT_COMPREHENSION = 0.20
    const val WEIGHT_LIMIT_FALLBACK = 0.075
    const val WEIGHT_REGRESSION_PENALTY = 0.075
    const val WEIGHT_STEP_SAVINGS = 0.0

    data class CapabilityBreakdown(
        val topicDiversityScore: Double,
        val workEfficiencyScore: Double,
        val newLearningDeltaScore: Double,
        val intentComprehensionScore: Double,
        val limitFallbackScore: Double,
        val regressionPenalty: Double,
        val stepSavingScore: Double,
        val weightedScore100: Double,
        val rawCapabilityTarget: Double,
        val ageCap: Double,
        val finalIq: Double,
        val iqDelta: Double,
        val dataSignature: String,
        val isDuplicateDataRun: Boolean
    )

    /**
     * বয়স অনুযায়ী সর্বোচ্চ IQ ক্যাপ:
     * - শুরুতে ৭ বছর: ১০০
     * - ২৪ মাসে ২০ বছর: ১৪৫
     * - ২০ বছরের পর প্রতি বছর +১ করে বাড়লে সর্বোচ্চ ১৬০ আনলক হয়
     */
    fun iqCapForAgeYears(ageYears: Int): Double {
        val safeAge = ageYears.coerceAtLeast(GwenAvatarProgressionPolicy.BASE_AGE_YEARS)
        return when {
            safeAge <= GwenAvatarProgressionPolicy.BASE_AGE_YEARS -> 100.0
            safeAge < GwenAvatarProgressionPolicy.AGE_AT_TWO_YEARS -> {
                val progress = (safeAge - GwenAvatarProgressionPolicy.BASE_AGE_YEARS).toDouble() /
                    GwenAvatarProgressionPolicy.AGE_SPAN_TO_TWENTY.toDouble()
                roundOneDecimal(100.0 + progress * 45.0)
            }
            else -> {
                val yearsPast20 = (safeAge - GwenAvatarProgressionPolicy.AGE_AT_TWO_YEARS).coerceAtLeast(0)
                roundOneDecimal(min(MAX_IQ, 145.0 + yearsPast20 * 3.0))
            }
        }
    }

    /**
     * বর্তমান ডেটার SHA-256 সিগনেচার হ্যাশ (একই ডেটায় রি-রান করলে বৃদ্ধি অবশ্যই ০)।
     */
    fun computeDataSignature(
        templates: List<GwenTemplate>,
        analytics: List<GwenUserAnalytics>,
        feedback: List<GwenFeedbackEntry>,
        lexiconCount: Int = 0,
        lexiconHashSeed: String = ""
    ): String {
        val tplPart = GwenLexiconAndFileStore.deduplicateTemplates(templates)
            .sortedBy { it.id.ifBlank { it.docId } }
            .joinToString("|") {
                "${it.kind}:${it.triggerType}:${it.targetGender}:${it.isVerified}:${GwenDedupHasher.canonicalTemplateHash(it)}"
            }
        val analyticsPart = analytics
            .sortedBy { it.uid }
            .joinToString("|") {
                "${it.uid}:${it.followUpRatePct.toInt()}:${it.readingConsistencyPct.toInt()}:${it.attendanceRatePct.toInt()}:${it.notifSentCount}:${it.notifReactedCount}"
            }
        val fbPart = feedback
            .sortedBy { it.id.ifBlank { it.docId } }
            .joinToString("|") { "${it.verdict}:${it.note.trim().hashCode()}" }
        return GwenDedupHasher.sha256Hex("$tplPart#$analyticsPart#$fbPart#LEX:$lexiconCount:$lexiconHashSeed", 24)
    }

    fun evaluateCapabilityIq(
        currentIq: Double,
        ageYears: Int,
        previousDataSignature: String,
        templates: List<GwenTemplate>,
        analytics: List<GwenUserAnalytics>,
        feedback: List<GwenFeedbackEntry>,
        recentRuns: List<GwenDailyRun> = emptyList(),
        intentAccuracyPct: Double? = null,
        stepSavingPct: Double? = null,
        lexiconEntries: List<GwenLexiconEntry> = emptyList()
    ): CapabilityBreakdown {
        val clampedCurrent = currentIq.coerceIn(0.0, MAX_IQ)
        val ageCap = iqCapForAgeYears(ageYears)
        val lexSeed = lexiconEntries.sortedBy { it.contentHash }.joinToString(",") { it.contentHash.take(8) }
        val signature = computeDataSignature(
            templates = templates,
            analytics = analytics,
            feedback = feedback,
            lexiconCount = lexiconEntries.size,
            lexiconHashSeed = lexSeed
        )

        // একই ডেটা সিগনেচারে রি-রান করলে বৃদ্ধি অবশ্যই ০
        if (previousDataSignature.isNotBlank() && signature == previousDataSignature) {
            return CapabilityBreakdown(
                topicDiversityScore = 0.0,
                workEfficiencyScore = 0.0,
                newLearningDeltaScore = 0.0,
                intentComprehensionScore = 0.0,
                limitFallbackScore = 0.0,
                regressionPenalty = 0.0,
                stepSavingScore = 0.0,
                weightedScore100 = 0.0,
                rawCapabilityTarget = clampedCurrent,
                ageCap = ageCap,
                finalIq = roundOneDecimal(min(clampedCurrent, ageCap)),
                iqDelta = 0.0,
                dataSignature = signature,
                isDuplicateDataRun = true
            )
        }

        val dedupTemplates = GwenLexiconAndFileStore.deduplicateTemplates(templates)
            .filter { it.isActive && it.body.isNotBlank() }

        // ১. ডিকশনারি/টেমপ্লেট বৈচিত্র্য ও গভীরতা (০..১০০) -> ওজন ০.২০
        val distinctTriggers = dedupTemplates.map { it.triggerType.uppercase() }.distinct().size
        val distinctGenders = dedupTemplates.map { it.targetGender.uppercase() }.distinct().size
        val distinctKinds = dedupTemplates.map { it.kind.uppercase() }.distinct().size
        val distinctLexWords = lexiconEntries.map { GwenDedupHasher.normalizeCanonical(it.word) }.distinct().size
        val distinctLexContexts = lexiconEntries.map { it.contextTag.uppercase() }.distinct().size
        val avgDepthWords = if (dedupTemplates.isEmpty()) 0.0 else {
            dedupTemplates.map { it.body.trim().split(Regex("\\s+")).size }.average()
        }
        val depthRatio = ((avgDepthWords - 4.0) / 18.0).coerceIn(0.0, 1.0)
        val verifiedRatio = if (dedupTemplates.isEmpty()) 0.0 else {
            dedupTemplates.count { it.isVerified }.toDouble() / dedupTemplates.size.toDouble()
        }
        val lexiconScore = (min(distinctLexWords / 25.0, 1.0) * 0.70 + min(distinctLexContexts / 5.0, 1.0) * 0.30)
        val diversityScore100 = (
            min(distinctTriggers / 6.0, 1.0) * 28.0 +
                min(distinctGenders / 3.0, 1.0) * 10.0 +
                min(distinctKinds / 2.0, 1.0) * 10.0 +
                depthRatio * 14.0 +
                verifiedRatio * 13.0 +
                lexiconScore * 25.0
            ).coerceIn(0.0, 100.0)

        // ২. পরামর্শ মেনে চলার বাস্তব প্রভাব (০..১০০) -> ওজন ০.২০ (কাঁচা সেলস/উপস্থিতি থেকে সম্পূর্ণ আলাদা)
        val tracked = analytics.filter { GwenAvatarProgressionPolicy.hasRealAnalyticsData(it) }
        val totalSentAll = tracked.sumOf { it.notifSentCount }
        val totalReactedAll = tracked.sumOf { it.notifReactedCount }
        val adviceImpact100 = if (totalSentAll > 0L) {
            (totalReactedAll * 100.0 / totalSentAll.toDouble()).coerceIn(0.0, 100.0)
        } else {
            0.0
        }

        // ৩. নতুন শেখার ডেল্টা (০..১০০) -> ওজন ০.২০
        val uniqueNormalizedBodies = dedupTemplates
            .map { GwenDedupHasher.normalizeCanonical(it.body) }
            .distinct()
            .size
        val noveltySignal = if (templates.isEmpty() && lexiconEntries.isEmpty()) 0.0 else {
            val tplNovelty = if (templates.isEmpty()) 0.0 else {
                (uniqueNormalizedBodies.toDouble() / max(1, templates.size)) * min(uniqueNormalizedBodies / 12.0, 1.0)
            }
            val lexNovelty = min(distinctLexWords / 20.0, 1.0)
            (tplNovelty * 0.65 + lexNovelty * 0.35).coerceIn(0.0, 1.0)
        }
        val learningDelta100 = (noveltySignal * 100.0).coerceIn(0.0, 100.0)

        // ৪. ইন্টেন্ট/বানান-ভুল বোঝার হার (০..১০০) -> ওজন ০.২০ (গোয়েনের নিজস্ব নির্ভুলতা ও ফিডব্যাক)
        val rightFb = feedback.count { it.verdict.equals("CORRECT", ignoreCase = true) }
        val wrongFb = feedback.count { it.verdict.equals("WRONG", ignoreCase = true) }
        val totalFb = rightFb + wrongFb
        val intentScore100 = intentAccuracyPct?.coerceIn(0.0, 100.0) ?: when {
            totalFb > 0 -> (rightFb * 100.0 / totalFb)
            dedupTemplates.isNotEmpty() -> (verifiedRatio * 100.0).coerceIn(0.0, 100.0)
            else -> 0.0
        }

        // ৫. সীমা/ফলব্যাক গুণমান (০..১০০) -> ওজন ০.০৭৫
        val failedCount = recentRuns.count { it.status.equals("FAILED", ignoreCase = true) }
        val limitFallback100 = if (recentRuns.isEmpty()) {
            50.0
        } else {
            (((recentRuns.size - failedCount).toDouble() / recentRuns.size.toDouble()) * 100.0)
                .coerceIn(0.0, 100.0)
        }

        // ৬. রিগ্রেশন পেনাল্টি (০..১০০ পেনাল্টি; স্কোরে ১০০ - পেনাল্টি) -> ওজন ০.০৭৫
        val regressionPenalty100 = if (wrongFb == 0) {
            0.0
        } else {
            ((wrongFb.toDouble() / max(1, totalFb).toDouble()) * 100.0).coerceIn(0.0, 100.0)
        }
        val regressionHealth100 = (100.0 - regressionPenalty100).coerceIn(0.0, 100.0)

        // ৭. ধাপ/ক্লিক সাশ্রয় (তথ্যের জন্য সংরক্ষিত; ৮০/২০ সূত্রে সরাসরি ওজন ০)
        val stepSaving100 = stepSavingPct?.coerceIn(0.0, 100.0) ?: run {
            if (dedupTemplates.isEmpty()) 0.0
            else (dedupTemplates.count { it.targetRoute.isNotBlank() } * 100.0 / dedupTemplates.size)
        }

        val weightedScore = (
            diversityScore100 * WEIGHT_DICTIONARY_DIVERSITY +
                learningDelta100 * WEIGHT_LEARNING_DELTA +
                intentScore100 * WEIGHT_INTENT_COMPREHENSION +
                limitFallback100 * WEIGHT_LIMIT_FALLBACK +
                regressionHealth100 * WEIGHT_REGRESSION_PENALTY +
                adviceImpact100 * WEIGHT_ADVICE_IMPACT
            ).coerceIn(0.0, 100.0)

        val workEfficiency100 = adviceImpact100

        // নির্ধারিত সূত্র: RawIQ = round(clamp(weightedScore * 1.6, 1.0, 160.0))
        val rawIq = (weightedScore * 1.6).coerceIn(MIN_IQ, MAX_IQ).roundToInt().toDouble()

        // বয়স ক্যাপ প্রয়োগ: FinalIQ = min(RawIQ, ageCap)
        val cappedTarget = min(rawIq, ageCap)

        // সফট ড্রপ: প্রতি আপডেটে সর্বোচ্চ ১০% (ন্যূনতম ১.০ পয়েন্ট)
        val finalIq = if (clampedCurrent > 0.0 && cappedTarget < clampedCurrent) {
            val maxAllowedDrop = max(clampedCurrent * MAX_DROP_RATIO, MIN_DROP_FLOOR)
            max(MIN_IQ, max(cappedTarget, clampedCurrent - maxAllowedDrop))
        } else {
            min(ageCap, cappedTarget)
        }
        val roundedFinal = roundOneDecimal(finalIq.coerceIn(MIN_IQ, MAX_IQ))
        val roundedDelta = roundOneDecimal(roundedFinal - clampedCurrent)

        return CapabilityBreakdown(
            topicDiversityScore = roundOneDecimal(diversityScore100),
            workEfficiencyScore = roundOneDecimal(workEfficiency100),
            newLearningDeltaScore = roundOneDecimal(learningDelta100),
            intentComprehensionScore = roundOneDecimal(intentScore100),
            limitFallbackScore = roundOneDecimal(limitFallback100),
            regressionPenalty = roundOneDecimal(regressionPenalty100),
            stepSavingScore = roundOneDecimal(stepSaving100),
            weightedScore100 = roundOneDecimal(weightedScore),
            rawCapabilityTarget = rawIq,
            ageCap = ageCap,
            finalIq = roundedFinal,
            iqDelta = roundedDelta,
            dataSignature = signature,
            isDuplicateDataRun = false
        )
    }

    private fun roundOneDecimal(v: Double): Double = (v * 10.0).roundToLong() / 10.0
}
