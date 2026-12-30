package com.example.domain.gwen

import java.text.Normalizer
import kotlin.math.roundToInt

/**
 * কঠোর মুড-লকিং, ডুপ্লিকেট-নরমালাইজার ও বেন-১০ গোয়েন স্টাইলের পার্পল ম্যাজিক গ্লো প্রোফাইল।
 */
object GwenMoodAndDedupRules {

    val ANGRY_MOODS = setOf("ANNOYED", "SULKY", "ANGRY")
    val PROUD_OR_HAPPY_MOODS = setOf("PROUD", "HAPPY")
    val COMPLETION_SITUATIONS = setOf("FOLLOWUP_DONE", "TASK_COMPLETED", "CALL_COMPLETED", "GOAL_ACHIEVED")

    // রাগ/বিরক্তি/অভিমানের সময় এই শব্দ বা বাক্যাংশগুলো কোনোভাবেই ব্যবহার করা যাবে না
    val FORBIDDEN_IN_ANGRY_MOOD = listOf(
        "সাবাস",
        "শাবাশ",
        "হাই-ফাইভ",
        "হাইফাইভ",
        "হাই ফাইভ",
        "আমি জানতাম তুমি পারবে",
        "তুমি পারবে",
        "বাহ",
        "দারুণ",
        "দারুন",
        "অভিনন্দন",
        "অসাধারণ",
        "চমৎকার",
        "খুব ভালো",
        "ভালো করেছ",
        "হুররে",
        "high-five",
        "highfive",
        "high five",
        "bravo",
        "awesome",
        "well done",
        "great job"
    )

    // কেবল কাজ/ফলোআপ সম্পন্ন + PROUD/HAPPY মুডে ব্যবহারযোগ্য প্রশংসামূলক ক্যাচফ্রেজ
    val PRAISE_ONLY_TOKENS = listOf(
        "হাই-ফাইভ",
        "হাইফাইভ",
        "হাই ফাইভ",
        "সাবাস",
        "শাবাশ",
        "high-five",
        "highfive",
        "high five",
        "bravo"
    )

    /**
     * শূন্য ডুপ্লিকেট নিশ্চিত করতে টেক্সট ক্যানোনিকাল ফর্মে রূপান্তর:
     * Unicode NFC + জিরো-উইডথ ক্যারেক্টার বাদ + ছোট হাতের + অতিরিক্ত স্পেস ও দাঁড়ি/যতিচিহ্ন বাদ।
     */
    fun normalizeStrict(text: String): String {
        if (text.isBlank()) return ""
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
        return nfc
            .trim()
            .lowercase()
            .replace(Regex("[\\u200B\\u200C\\u200D\\uFEFF]+"), "")
            .replace(Regex("[.,!?;:\"'`()\\[\\]{}।॥—–\\-_/\\\\]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun containsProudOrEncouragementPhrase(text: String): Boolean {
        val norm = normalizeStrict(text)
        if (norm.isBlank()) return false
        val padded = " $norm "
        return FORBIDDEN_IN_ANGRY_MOOD.any { token ->
            val t = normalizeStrict(token)
            if (t.isBlank()) return@any false
            // ছোট শব্দ যেমন "বাহ" যেন অন্য শব্দের ভেতরে ভুল ম্যাচ না করে
            if (t.length <= 3) padded.contains(" $t ") else norm.contains(t)
        }
    }

    fun isPraiseOnlyPhrase(text: String): Boolean {
        val norm = normalizeStrict(text)
        if (norm.isBlank()) return false
        return PRAISE_ONLY_TOKENS.any { token ->
            val t = normalizeStrict(token)
            t.isNotBlank() && norm.contains(t)
        }
    }

    fun sanitizeAllowedSituations(raw: List<String>, fallbackSituation: String): List<String> {
        val cleaned = raw
            .map { it.uppercase().trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (cleaned.isNotEmpty()) return cleaned
        return listOf(fallbackSituation.uppercase().trim().ifBlank { "GENERAL" })
    }

    fun defaultAllowedSituationsForMood(mood: String, primarySituation: String): List<String> {
        val normMood = mood.uppercase().trim()
        val normSit = primarySituation.uppercase().trim().ifBlank { "GENERAL" }
        return when {
            normMood == "ANNOYED" -> listOf("TAP_ANNOYED").let { if (normSit in it) it else (it + normSit).distinct() }
            normMood == "SULKY" -> listOf("TAP_SULKY").let { if (normSit in it) it else (it + normSit).distinct() }
            normMood == "ANGRY" -> listOf("TAP_ANNOYED", "TAP_SULKY").let { if (normSit in it) it else (it + normSit).distinct() }
            normMood == "PROUD" -> listOf("FOLLOWUP_DONE", "TASK_COMPLETED").let { if (normSit in it) it else (it + normSit).distinct() }
            else -> listOf(normSit)
        }
    }

    /**
     * কঠোর Mood-Locking যাচাই:
     * - ANNOYED / SULKY / ANGRY মুডে শুধুই সেই মুডের কথা এবং কোনো PROUD/encouragement শব্দ থাকতে পারবে না।
     * - "হাই-ফাইভ!" বা "সাবাস!" শুধুই FOLLOWUP_DONE / TASK_COMPLETED + PROUD / HAPPY হলে অনুমোদিত।
     * - প্রতিটি আইটেমের allowedSituations-এ অবশ্যই বর্তমান situation থাকতে হবে।
     */
    fun isDialogueAllowedForMoodAndSituation(
        textBn: String,
        itemMood: String,
        allowedSituations: List<String>,
        activeMood: String,
        activeSituation: String
    ): Boolean {
        val normItemMood = itemMood.uppercase().trim()
        val normActiveMood = activeMood.uppercase().trim()
        val normSit = activeSituation.uppercase().trim()
        val normAllowed = allowedSituations.map { it.uppercase().trim() }.filter { it.isNotBlank() }

        // ১) প্রশংসামূলক ক্যাচফ্রেজ কেবল কাজ/ফলোআপ শেষ + PROUD/HAPPY মুডে
        if (isPraiseOnlyPhrase(textBn)) {
            if (normSit !in COMPLETION_SITUATIONS || normActiveMood !in PROUD_OR_HAPPY_MOODS) {
                return false
            }
        }

        // ২) রাগ/বিরক্তি/অভিমানের কঠোর লক
        if (normActiveMood in ANGRY_MOODS) {
            if (normItemMood !in ANGRY_MOODS) return false
            if (containsProudOrEncouragementPhrase(textBn)) return false
            if (normAllowed.isNotEmpty() && normSit !in normAllowed && "ANY" !in normAllowed) {
                return false
            }
            return true
        }

        // ৩) অন্যান্য মুডে বিপরীত (রাগের) কথা ঢোকা নিষিদ্ধ
        if (normItemMood in ANGRY_MOODS) return false

        // ৪) allowedSituations ম্যাচ করতে হবে
        if (normAllowed.isNotEmpty() && normSit !in normAllowed) {
            return false
        }

        // ৫) কঠোর মুড ম্যাচ
        return when (normActiveMood) {
            "PROUD" -> normItemMood == "PROUD" || normItemMood == "HAPPY"
            "HAPPY" -> normItemMood == "HAPPY" || normItemMood == "PROUD"
            "PLAYFUL" -> normItemMood == "PLAYFUL"
            "CURIOUS" -> normItemMood == "CURIOUS"
            "SERIOUS" -> normItemMood == "SERIOUS" || normItemMood == "THINKING"
            "ENCOURAGING" -> normItemMood == "ENCOURAGING" || normItemMood == "PROUD"
            "THINKING" -> normItemMood == "THINKING" || normItemMood == "SERIOUS"
            else -> normItemMood == normActiveMood || normItemMood == "NORMAL" || normItemMood == "ANY"
        }
    }

    /**
     * ইনকামিং যেকোনো ডায়ালগ/শব্দ সেভ করার আগেই মুড-কনফ্লিক্ট আটকায়।
     */
    fun isSafeForDeclaredMood(textBn: String, declaredMood: String): Boolean {
        val m = declaredMood.uppercase().trim()
        if (m in ANGRY_MOODS && containsProudOrEncouragementPhrase(textBn)) {
            return false
        }
        if (isPraiseOnlyPhrase(textBn) && m !in PROUD_OR_HAPPY_MOODS) {
            return false
        }
        return true
    }

    data class MagicGlowProfile(
        val ageYears: Int,
        val iqScore: Double,
        val auraIntensity: Float,
        val auraRadiusFactor: Float,
        val sparkCount: Int,
        val handGlowIntensity: Float,
        val showHandGlow: Boolean
    )

    /**
     * গোয়েন (বেন-১০ গোয়েন মানা ম্যাজিক স্টাইল)-এর পার্পল ম্যাজিক গ্লো:
     * - ৭ বছর (কম IQ): পেছনে মাত্র কয়েকটি হালকা পার্পল ছিঁটেফোঁটা, হাতে গ্লো নেই।
     * - ৮ বছর: মাঝে মাঝে হাতের কাছে সূক্ষ্ম পার্পল গ্লো দেখা যাবে।
     * - ৯–১৯ বছর: বয়স ও IQ বাড়ার সাথে সাথে পেছনের আভা, কণা ও হাতের ম্যাজিক গ্লো ধারাবাহিকভাবে বাড়বে।
     * - ২০+ বছর (বা সর্বোচ্চ IQ 160): পেছন জুড়ে পূর্ণ প্রাণবন্ত পার্পল ম্যাজিক আভা।
     */
    fun computeMagicGlowProfile(
        ageYears: Int,
        iqScore: Double
    ): MagicGlowProfile {
        val safeAge = ageYears.coerceAtLeast(GwenAvatarProgressionPolicy.BASE_AGE_YEARS)
        val ageProgress = ((safeAge - GwenAvatarProgressionPolicy.BASE_AGE_YEARS).toDouble() /
            GwenAvatarProgressionPolicy.AGE_SPAN_TO_TWENTY.toDouble()).coerceIn(0.0, 1.0)
        val iqProgress = (iqScore.coerceIn(0.0, 160.0) / 160.0)

        // বয়সের ৭০% ও আইকিউ-এর ৩০% মিলিয়ে ম্যাজিক তীব্রতা
        val combined = (ageProgress * 0.70 + iqProgress * 0.30).coerceIn(0.0, 1.0)

        val auraIntensity = (0.14 + combined * 0.86).toFloat().coerceIn(0.14f, 1.0f)
        val auraRadiusFactor = (0.45 + combined * 0.65).toFloat().coerceIn(0.45f, 1.10f)
        val sparkCount = (4 + (combined * 24.0).roundToInt()).coerceIn(4, 28)

        // ৮ বছর বয়স থেকেই মাঝে মাঝে হাতের কাছে পার্পল গ্লো শুরু, ৯+ এ আরও স্পষ্ট
        val showHandGlow = safeAge >= 8 || iqScore >= 25.0
        val handGlowIntensity = if (!showHandGlow) {
            0f
        } else {
            val handAgeProgress = ((safeAge - 7).toDouble() / 13.0).coerceIn(0.12, 1.0)
            (0.18 + handAgeProgress * 0.62 + iqProgress * 0.20).toFloat().coerceIn(0.18f, 1.0f)
        }

        return MagicGlowProfile(
            ageYears = safeAge,
            iqScore = iqScore.coerceIn(0.0, 160.0),
            auraIntensity = auraIntensity,
            auraRadiusFactor = auraRadiusFactor,
            sparkCount = sparkCount,
            handGlowIntensity = handGlowIntensity,
            showHandGlow = showHandGlow
        )
    }
}
