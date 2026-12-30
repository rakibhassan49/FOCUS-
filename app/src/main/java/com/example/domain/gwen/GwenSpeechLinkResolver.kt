package com.example.domain.gwen

import com.example.data.model.Prospect
import com.example.domain.time.BangladeshTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * গোয়েনের ডায়নামিক ক্লিকেবল কথার লিংক রেজলভার:
 * - অ্যাপের আসল প্রস্পেক্ট ও কাজের অবস্থা থেকে বাস্তব নাম ও আইডি দিয়ে বার্তা তৈরি করে।
 * - কোনো ভুয়া বা ডেমো নাম ব্যবহার করে না।
 * - যেখানে লিংক প্রয়োজন নেই (যেমন সরাসরি হলোগ্রাম ট্যাপ), সেখানে targetRoute ও targetId খালি থাকে।
 */
object GwenSpeechLinkResolver {

    data class LinkedSpeech(
        val textBn: String,
        val mood: GwenMoodEngine.GwenMood,
        val targetRoute: String = "",
        val targetId: String = ""
    )

    fun buildDynamicProactiveSpeech(
        prospects: List<Prospect>,
        isCheckedIn: Boolean,
        dueFollowUpCount: Int,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): LinkedSpeech? {
        val todayIso = todayDate.toString()

        // ১) প্ল্যান দেখেছে কিন্তু এখনো পলিসি করেনি -> সরাসরি ওই প্রস্পেক্টের বিস্তারিত পেজে লিংক
        val planShownProspect = prospects.firstOrNull { p ->
            p.id.isNotBlank() &&
                p.namePrimary.isNotBlank() &&
                p.status.equals("PLAN_SHOWN", ignoreCase = true) &&
                p.lastCallDateBdt != todayIso &&
                p.lastCommentDateBdt != todayIso
        }
        if (planShownProspect != null) {
            return LinkedSpeech(
                textBn = "${planShownProspect.namePrimary.trim()} প্রস্পেক্ট প্ল্যান দেখেছে কিন্তু এখনো পলিসি করেনি। আজকে ওনার খবর নিন।",
                mood = GwenMoodEngine.GwenMood.ENCOURAGING,
                targetRoute = "prospect_detail",
                targetId = planShownProspect.id
            )
        }

        // ২) অনেকদিন যোগাযোগ করা হয়নি এমন প্রস্পেক্ট -> সরাসরি ওই প্রস্পেক্টের বিস্তারিত পেজে লিংক
        val staleProspect = prospects
            .filter { p ->
                p.id.isNotBlank() &&
                    p.namePrimary.isNotBlank() &&
                    !p.status.equals("CUSTOMER", ignoreCase = true) &&
                    !p.status.equals("LOST", ignoreCase = true)
            }
            .mapNotNull { p ->
                val refDateStr = listOf(p.lastCallDateBdt, p.lastCommentDateBdt, p.createdDateBdt)
                    .firstOrNull { it.length == 10 } ?: return@mapNotNull null
                val refDate = runCatching { LocalDate.parse(refDateStr) }.getOrNull() ?: return@mapNotNull null
                val days = ChronoUnit.DAYS.between(refDate, todayDate)
                if (days >= 3L) p to days else null
            }
            .maxByOrNull { it.second }
            ?.first

        if (staleProspect != null) {
            return LinkedSpeech(
                textBn = "${staleProspect.namePrimary.trim()} প্রস্পেক্টের সাথে অনেকদিন যাবত যোগাযোগ করা হয়নি, আজকে একটু যোগাযোগ করুন।",
                mood = GwenMoodEngine.GwenMood.SERIOUS,
                targetRoute = "prospect_detail",
                targetId = staleProspect.id
            )
        }

        // ৩) আজকের ফলোআপ বাকি থাকলে ফলোআপ/প্রস্পেক্ট তালিকার লিংক
        if (dueFollowUpCount > 0) {
            val dueBn = BangladeshTime.toBengaliDigits(dueFollowUpCount.toString())
            return LinkedSpeech(
                textBn = "আজকে আপনার $dueBn টি ফলোআপ বাকি আছে, তালিকা দেখে কাজ শুরু করুন।",
                mood = GwenMoodEngine.GwenMood.SERIOUS,
                targetRoute = "prospects",
                targetId = ""
            )
        }

        // ৪) চেক-ইন না করা থাকলে হোম/চেক-ইন পেজের লিংক
        if (!isCheckedIn) {
            return LinkedSpeech(
                textBn = "আজকের ফিল্ড কাজ শুরু করতে চেক-ইন সম্পন্ন করুন।",
                mood = GwenMoodEngine.GwenMood.ENCOURAGING,
                targetRoute = "home",
                targetId = ""
            )
        }

        return null
    }

    /**
     * নিরাপদ রুট রেজলভার: যেকোনো targetRoute ও targetId থেকে আসল Navigation route তৈরি করে।
     */
    fun resolveNavRoute(targetRoute: String, targetId: String): String? {
        val cleanRoute = targetRoute.trim().lowercase()
        val cleanId = targetId.trim()
        if (cleanRoute.isBlank()) return null
        return when (cleanRoute) {
            "prospect_detail", "prospect" -> if (cleanId.isNotBlank()) "prospect_detail/$cleanId" else "prospects"
            "prospects", "followup", "followups", "followup_list" -> "prospects"
            "add_prospect" -> "add_prospect"
            "calculator", "calc" -> "calculator"
            "home", "check_in", "checkin" -> "home"
            "team" -> "team"
            "school" -> "school"
            "challenge" -> "challenge"
            "personal_dashboard", "dashboard" -> "personal_dashboard"
            "messages" -> "messages"
            "profile" -> "profile"
            "policy_search" -> "policy_search"
            "inventory" -> "inventory"
            "news" -> "news"
            else -> if (cleanRoute.startsWith("prospect_detail/") && cleanRoute.length > "prospect_detail/".length) {
                cleanRoute
            } else null
        }
    }
}
