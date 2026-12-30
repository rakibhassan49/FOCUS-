package com.example.domain.gwen

import com.example.domain.time.BangladeshTime
import java.time.LocalDate

/**
 * অ্যাডমিন স্কুল টিপসকে ব্যবহারকারীদের বাস্তব কর্মদক্ষতা ও বাংলাদেশ সময় (BDT) অনুযায়ী
 * কখন এবং কাকে পাঠানো সবচেয়ে কার্যকর তা নির্ধারণের ইঞ্জিন।
 * - লাইভ Gemini API পাওয়া গেলে জেমিনিই শিখিয়ে দেয়; আর অফলাইন/কী না থাকলে
 *   বাস্তব অ্যানালিটিক্স স্কোরিং দিয়ে গোয়েন নিজেই নিরাপদ সূচি তৈরি করে (কোনো ডেমো ডেটা নয়)।
 */
object GwenSmartTipScheduler {

    data class TipUserContext(
        val uid: String,
        val name: String,
        val gender: String = "",
        val joiningDateBdt: String = "",
        val activeMonths: Int = 0,
        val followUpRatePct: Double = 0.0,
        val readingConsistencyPct: Double = 0.0,
        val attendanceRatePct: Double = 0.0,
        val overallSuccessPct: Double = 0.0,
        val hasTrackedData: Boolean = false
    )

    data class TipDispatchDecision(
        val uid: String,
        val deliveryDateBdt: String,
        val sendHourBdt: Int,
        val reasonBn: String
    )

    data class TipSchedulePlan(
        val plannedBy: String, // "GEMINI_TAUGHT" or "GWEN_ANALYTICS"
        val summaryBn: String,
        val decisions: List<TipDispatchDecision>
    ) {
        val datesByUid: Map<String, String>
            get() = decisions.associate { it.uid to it.deliveryDateBdt }

        val hoursByUid: Map<String, Int>
            get() = decisions.associate { it.uid to it.sendHourBdt }

        val reasonsByUid: Map<String, String>
            get() = decisions.associate { it.uid to it.reasonBn }
    }

    enum class TipTopic(val labelBn: String, val preferredHourBdt: Int) {
        FOLLOWUP("ফলোআপ ও গ্রাহক যোগাযোগ", 14),
        READING("বই পড়া ও বীমা জ্ঞান", 19),
        CHECKIN("চেক-ইন ও ফিল্ড শৃঙ্খলা", 9),
        PROSPECT("নতুন প্রস্পেক্ট সংগ্রহ", 11),
        TEAM("টিম নেতৃত্ব ও প্রশিক্ষণ", 16),
        GENERAL("সাধারণ পেশাগত পরামর্শ", 10)
    }

    fun detectTopic(title: String, details: String): TipTopic {
        val combined = "$title $details".lowercase()
        return when {
            combined.containsAny("ফলোআপ", "follow", "কল", "গ্রাহক", "পলিসি ক্লোজ", "কাস্টমার", "কথা বল") ->
                TipTopic.FOLLOWUP
            combined.containsAny("বই", "পড়া", "পড়া", "ম্যানুয়াল", "ম্যানুয়াল", "প্ল্যান", "শেখ", "স্কুল", "book", "reading", "manual") ->
                TipTopic.READING
            combined.containsAny("চেক-ইন", "চেকইন", "হাজিরা", "উপস্থিতি", "সকাল", "সময়", "শৃঙ্খলা", "check", "attendance") ->
                TipTopic.CHECKIN
            combined.containsAny("প্রস্পেক্ট", "লিস্ট", "তালিকা", "নতুন", "লিড", "prospect", "lead") ->
                TipTopic.PROSPECT
            combined.containsAny("টিম", "লিডার", "ডাউনলাইন", "মিটিং", "রিক্রুট", "নেতৃত্ব", "team", "leader", "meeting") ->
                TipTopic.TEAM
            else -> TipTopic.GENERAL
        }
    }

    /**
     * বাস্তব ইউজার অ্যানালিটিক্স ও টিপসের বিষয়বস্তু বিশ্লেষণ করে অগ্রাধিকারভিত্তিক সূচি তৈরি করে।
     * যে ব্যবহারকারীর ওই বিষয়ে ঘাটতি বেশি, সে আগে টিপস পাবে।
     */
    fun buildAnalyticsPlan(
        title: String,
        details: String,
        baseDateIso: String,
        users: List<TipUserContext>,
        maxSpreadDays: Int = 14
    ): TipSchedulePlan {
        val cleanUsers = users.filter { it.uid.isNotBlank() }.distinctBy { it.uid }
        if (cleanUsers.isEmpty()) {
            return TipSchedulePlan(
                plannedBy = "GWEN_ANALYTICS",
                summaryBn = "কোনো সক্রিয় প্রাপক পাওয়া যায়নি; প্রাপক যুক্ত হলে গোয়েন সূচি সাজাবে।",
                decisions = emptyList()
            )
        }
        val baseDate = runCatching {
            if (baseDateIso.length == 10) LocalDate.parse(baseDateIso) else null
        }.getOrNull() ?: BangladeshTime.todayDate()
        val topic = detectTopic(title, details)

        // ঘাটতি অনুযায়ী অগ্রাধিকার স্কোর (বেশি স্কোর = আগে টিপস পাবে)
        val ranked = cleanUsers.sortedByDescending { u ->
            val needScore = when (topic) {
                TipTopic.FOLLOWUP -> 100.0 - u.followUpRatePct
                TipTopic.READING -> 100.0 - u.readingConsistencyPct
                TipTopic.CHECKIN -> 100.0 - u.attendanceRatePct
                TipTopic.PROSPECT -> (100.0 - u.overallSuccessPct) + if (u.activeMonths <= 2) 15.0 else 0.0
                TipTopic.TEAM -> if (u.activeMonths >= 3) 80.0 + (100.0 - u.overallSuccessPct) * 0.2 else 40.0
                TipTopic.GENERAL -> 100.0 - u.overallSuccessPct
            }
            needScore + if (!u.hasTrackedData) 12.0 else 0.0
        }

        val spread = maxSpreadDays.coerceAtLeast(1)
        val decisions = ranked.mapIndexed { idx, u ->
            val dayOffset = (idx % spread).toLong()
            val sendDate = baseDate.plusDays(dayOffset).toString()
            val hour = computeBestHourForUser(topic, u, idx)
            val reason = when (topic) {
                TipTopic.FOLLOWUP -> if (u.hasTrackedData) {
                    "ফলোআপ হার ${BangladeshTime.toBengaliDigits(u.followUpRatePct.toInt().toString())}% — তাই ${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT-তে অগ্রাধিকার"
                } else "ফলোআপ অভ্যাস গড়তে ${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT-তে নির্ধারিত"
                TipTopic.READING -> if (u.hasTrackedData) {
                    "বই পড়া ${BangladeshTime.toBengaliDigits(u.readingConsistencyPct.toInt().toString())}% — সন্ধ্যার পাঠ-সময়ে (${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT) নির্ধারিত"
                } else "বীমা জ্ঞান বাড়াতে ${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT-তে নির্ধারিত"
                TipTopic.CHECKIN -> if (u.hasTrackedData) {
                    "উপস্থিতি ${BangladeshTime.toBengaliDigits(u.attendanceRatePct.toInt().toString())}% — সকালের চেক-ইন সময়ে নির্ধারিত"
                } else "নিয়মিত শুরু করতে সকাল ${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT-তে নির্ধারিত"
                TipTopic.PROSPECT -> "নতুন প্রস্পেক্ট সংগ্রহে ${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT-তে নির্ধারিত"
                TipTopic.TEAM -> "টিম সমন্বয়ের জন্য ${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT-তে নির্ধারিত"
                TipTopic.GENERAL -> "বাস্তব অগ্রগতি অনুযায়ী ${BangladeshTime.toBengaliDigits(hour.toString())}:০০ BDT-তে নির্ধারিত"
            }
            TipDispatchDecision(
                uid = u.uid,
                deliveryDateBdt = sendDate,
                sendHourBdt = hour,
                reasonBn = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(reason)
            )
        }

        val summary = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(
            "বিষয়: ${topic.labelBn} • ${BangladeshTime.toBengaliDigits(decisions.size.toString())} জন ব্যবহারকারীর জন্য ঘাটতিভিত্তিক BDT সূচি তৈরি হয়েছে (প্রথম পাঠানো: ${BangladeshTime.toBengaliDigits(topic.preferredHourBdt.toString())}:০০ BDT)।"
        )
        return TipSchedulePlan(
            plannedBy = "GWEN_ANALYTICS",
            summaryBn = summary,
            decisions = decisions
        )
    }

    /**
     * জেমিনি থেকে পাওয়া সূচি যাচাই করে: কোনো অজানা UID, অবৈধ তারিখ বা রাতের সময় অনুমোদিত নয়।
     */
    fun mergeValidatedGeminiDecisions(
        rawDecisions: List<TipDispatchDecision>,
        summaryFromGemini: String,
        title: String,
        details: String,
        baseDateIso: String,
        users: List<TipUserContext>
    ): TipSchedulePlan {
        val fallback = buildAnalyticsPlan(title, details, baseDateIso, users)
        if (rawDecisions.isEmpty()) return fallback
        val validUids = users.map { it.uid }.toSet()
        val baseDate = runCatching { LocalDate.parse(baseDateIso) }.getOrNull() ?: BangladeshTime.todayDate()
        val fallbackByUid = fallback.decisions.associateBy { it.uid }
        val validatedMap = linkedMapOf<String, TipDispatchDecision>()

        rawDecisions.forEach { d ->
            if (d.uid !in validUids) return@forEach
            val parsedDate = runCatching { LocalDate.parse(d.deliveryDateBdt) }.getOrNull()
            val safeDate = if (parsedDate != null && !parsedDate.isBefore(baseDate)) {
                parsedDate.toString()
            } else {
                fallbackByUid[d.uid]?.deliveryDateBdt ?: baseDate.toString()
            }
            val safeHour = d.sendHourBdt.coerceIn(7, 21)
            val safeReason = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(
                d.reasonBn.trim().ifBlank { fallbackByUid[d.uid]?.reasonBn ?: "জেমিনি নির্ধারিত উপযুক্ত সময়" }
            ).take(180)
            validatedMap[d.uid] = TipDispatchDecision(
                uid = d.uid,
                deliveryDateBdt = safeDate,
                sendHourBdt = safeHour,
                reasonBn = safeReason
            )
        }
        // বাদ পড়া যেকোনো ব্যবহারকারীকে বাস্তব অ্যানালিটিক্স দিয়ে যুক্ত করা
        fallback.decisions.forEach { fb ->
            if (fb.uid !in validatedMap) {
                validatedMap[fb.uid] = fb
            }
        }
        val safeSummary = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(
            summaryFromGemini.trim().ifBlank { fallback.summaryBn }
        ).take(260)
        return TipSchedulePlan(
            plannedBy = "GEMINI_TAUGHT",
            summaryBn = safeSummary,
            decisions = validatedMap.values.toList()
        )
    }

    private fun computeBestHourForUser(topic: TipTopic, user: TipUserContext, rankIdx: Int): Int {
        val base = topic.preferredHourBdt
        val offset = when (topic) {
            TipTopic.READING -> if (rankIdx % 2 == 0) 0 else 1 // 19 or 20
            TipTopic.CHECKIN -> if (user.attendanceRatePct < 50.0) -1 else 0 // 8 or 9
            TipTopic.FOLLOWUP -> if (rankIdx % 3 == 0) 0 else if (rankIdx % 3 == 1) 1 else 2 // 14..16
            else -> rankIdx % 2
        }
        return (base + offset).coerceIn(7, 21)
    }

    private fun String.containsAny(vararg words: String): Boolean =
        words.any { this.contains(it, ignoreCase = true) }
}
