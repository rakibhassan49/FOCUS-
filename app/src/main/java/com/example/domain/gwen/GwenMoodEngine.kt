package com.example.domain.gwen

import com.example.R
import com.example.data.model.AttendanceRecord
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.domain.time.BangladeshTime
import java.time.LocalDate

/**
 * হলোগ্রাম গোয়েনের ভাব (Mood), নোটিফিকেশন ইমোশন ও হাতে থাকা নোটপ্যাডের ডাইনামিক বাংলা লেখা নির্ধারক ইঞ্জিন।
 * গোয়েনের ভাব কখনোই নিজের কষ্ট থেকে নয় — কেবল ব্যবহারকারীর বাস্তব কাজ ও আচরণ অনুযায়ী বদলায়।
 */
object GwenMoodEngine {

    enum class GwenMood(val labelBn: String) {
        HAPPY("খুশি"),
        NORMAL("স্বাভাবিক"),
        SERIOUS("মনোযোগী"),
        ANGRY("বিরক্ত"),
        THINKING("চিন্তাশীল"),
        ENCOURAGING("উৎসাহী"),
        CURIOUS("কৌতূহলী"),
        PLAYFUL("চঞ্চল"),
        ANNOYED("বিরক্ত"),
        SULKY("অভিমানী"),
        PROUD("গর্বিত")
    }

    data class MoodState(
        val mood: GwenMood,
        val notepadTextBn: String,
        val bubbleHintBn: String
    )

    /**
     * প্রতিটি মুডের সাথে সংযুক্ত ৫টি ট্রান্সপারেন্ট PNG ছবির একক রেজলভার।
     */
    fun drawableForMood(mood: GwenMood): Int = when (mood) {
        GwenMood.HAPPY,
        GwenMood.PROUD -> R.drawable.gwen_mood_happy
        GwenMood.ENCOURAGING,
        GwenMood.PLAYFUL -> R.drawable.gwen_mood_encouraging
        GwenMood.SERIOUS -> R.drawable.gwen_mood_serious
        GwenMood.ANGRY,
        GwenMood.ANNOYED,
        GwenMood.SULKY -> R.drawable.gwen_mood_angry
        GwenMood.NORMAL,
        GwenMood.THINKING,
        GwenMood.CURIOUS -> R.drawable.gwen_mood_normal
    }

    /**
     * তীব্র বিরক্ত/অভিমানী মুডে প্রজেকশন আলোর রং লাল হবে কিনা নির্ধারণ করে।
     */
    fun isRedProjectionMood(mood: GwenMood): Boolean =
        mood == GwenMood.ANGRY || mood == GwenMood.ANNOYED || mood == GwenMood.SULKY

    /**
     * নোটিফিকেশন পোর্ট্রেট বর্ডার ও গ্লোয়ের জন্য মুডভিত্তিক ARGB কালার।
     */
    fun moodAccentColorArgb(mood: GwenMood): Int = when (mood) {
        GwenMood.HAPPY,
        GwenMood.PROUD -> 0xFF10B981.toInt()
        GwenMood.ENCOURAGING,
        GwenMood.PLAYFUL -> 0xFF38BDF8.toInt()
        GwenMood.SERIOUS -> 0xFFF59E0B.toInt()
        GwenMood.ANGRY,
        GwenMood.ANNOYED,
        GwenMood.SULKY -> 0xFFEF4444.toInt()
        GwenMood.THINKING,
        GwenMood.CURIOUS -> 0xFF6366F1.toInt()
        GwenMood.NORMAL -> 0xFFA855F7.toInt()
    }

    fun resolveEmotionForNotification(item: NotificationItem): GwenMood =
        resolveEmotionForNotification(
            type = item.type,
            triggerType = item.targetId,
            title = item.title,
            body = item.body
        )

    /**
     * যেকোনো নোটিফিকেশন বা রিমাইন্ডারের ধরন, ট্রিগার, বাস্তব সংখ্যা ও বার্তার ভাষার ওপর ভিত্তি করে
     * গোয়েনের সঠিক ইমোশন নির্ধারণ করে।
     */
    fun resolveEmotionForNotification(
        type: String,
        triggerType: String = "",
        title: String = "",
        body: String = "",
        dueCount: Int = 0,
        isCheckedIn: Boolean = true,
        overdueDays: Int = 0,
        spamTapCount: Int = 0
    ): GwenMood {
        if (spamTapCount >= 3 || overdueDays >= 3 || (!isCheckedIn && dueCount >= 3) || dueCount >= 5) {
            return GwenMood.ANGRY
        }

        val normType = type.uppercase().trim()
        val normTrigger = triggerType.uppercase().trim()
        val combined = "${title.lowercase()} ${body.lowercase()}"

        when {
            normTrigger in setOf("ANGRY", "OVERDUE_CRITICAL", "MISSED_CHECKIN_STREAK", "SPAM_TAP") ->
                return GwenMood.ANGRY
            normTrigger in setOf("HAPPY", "GOAL_ACHIEVED", "CUSTOMER_CONVERTED", "APPRECIATION") ->
                return GwenMood.HAPPY
            normTrigger in setOf("ENCOURAGING", "READING_REMINDER", "DAILY_MOTIVATION") ->
                return GwenMood.ENCOURAGING
            normTrigger in setOf("THINKING", "ADMIN_ANALYSIS", "DAILY_REPORT") ->
                return GwenMood.THINKING
            normTrigger in setOf("SERIOUS", "FOLLOWUP_DUE", "CHECKIN_PUSH", "CLOSING_REMINDER", "PROSPECT_GAP") ->
                return if (dueCount >= 5 || overdueDays >= 3) GwenMood.ANGRY else GwenMood.SERIOUS
        }

        val angryKeywords = listOf(
            "রাগ", "বিরক্ত", "থামুন", "বারবার", "জরুরি সতর্কতা", "অবহেলা",
            "কোনো কাজ নেই", "অতি বকেয়া", "অতি বকেয়া", "০%", "0%",
            "angry", "critical", "severe", "missed streak", "urgent warning", "spam"
        )
        if (angryKeywords.any { it in combined }) return GwenMood.ANGRY

        if (normType == "SCHOOL_TIP") return GwenMood.ENCOURAGING

        val happyKeywords = listOf(
            "অভিনন্দন", "দারুণ", "অসাধারণ", "সফল", "সম্পন্ন", "খুশি",
            "লক্ষ্য অর্জন", "বিজয়", "বিজয়", "স্বাগতম", "চমৎকার",
            "congrats", "congratulations", "great", "awesome", "completed", "achieved", "welcome", "happy"
        )
        if (happyKeywords.any { it in combined }) return GwenMood.HAPPY

        val encouragingKeywords = listOf(
            "নতুন টিপস", "টিপস", "বই পড়", "বই পড়", "শিখুন", "কৌশল",
            "এগিয়ে", "এগিয়ে", "উৎসাহ", "শুভ সকাল", "পারবেন", "প্রশংসনীয়", "প্রশংসনীয়",
            "keep going", "school tip", "learn", "motivat", "encourag", "good morning"
        )
        if (encouragingKeywords.any { it in combined }) return GwenMood.ENCOURAGING

        val seriousKeywords = listOf(
            "সতর্ক", "বকেয়া", "বকেয়া", "বাকি", "চেক-ইন", "দেরি", "ফলোআপ",
            "ক্লোজিং", "ওভারডিউ", "সময় শেষ", "সময় শেষ", "অবশ্যই",
            "warning", "overdue", "due", "pending", "closing", "deadline", "action required", "urgent"
        )
        if (seriousKeywords.any { it in combined }) return GwenMood.SERIOUS

        val thinkingKeywords = listOf(
            "রিপোর্ট", "বিশ্লেষণ", "পর্যালোচনা", "হিসাব", "সারাংশ",
            "report", "analysis", "review", "audit", "summary"
        )
        if (thinkingKeywords.any { it in combined }) return GwenMood.THINKING

        return when (normType) {
            "SCHOOL_TIP", "CHALLENGE", "MEETING" -> GwenMood.ENCOURAGING
            "ADMIN_ALERT", "UPDATE", "CLOSING", "FOLLOWUP_REMINDER" -> GwenMood.SERIOUS
            "APPOINTMENT", "ACHIEVEMENT" -> GwenMood.HAPPY
            else -> GwenMood.NORMAL
        }
    }

    fun evaluateFromUserActivity(
        userName: String,
        userGender: String,
        gwenAgeYears: Int,
        gwenLevel: Int,
        activeRoute: String,
        prospects: List<Prospect>,
        todayAttendance: AttendanceRecord?,
        todayReadingMinutes: Int,
        recentSpamTapCount: Int = 0,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): MoodState {
        val todayIso = todayDate.toString()
        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, userGender, gwenLevel)

        // বারবার স্প্যাম/বিরক্ত করলে কেবল তখনই Angry ভাব
        if (recentSpamTapCount >= 3) {
            return MoodState(
                mood = GwenMood.ANGRY,
                notepadTextBn = "",
                bubbleHintBn = "থামুন $salutation! আমি আপনার কাজের নোট করছি, বারবার খোঁচা দেবেন না।"
            )
        }

        val addedToday = prospects.count { it.createdDateBdt == todayIso }
        val completedFollowUpToday = prospects.count {
            it.lastCallDateBdt == todayIso || it.lastCommentDateBdt == todayIso
        }
        val dueToday = prospects.count {
            it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso &&
                it.status != "CUSTOMER" && it.lastCallDateBdt != todayIso && it.lastCommentDateBdt != todayIso
        }
        val customerToday = prospects.count { it.status == "CUSTOMER" && it.convertedDateBdt == todayIso }
        val isCheckedIn = todayAttendance?.isCheckedIn == true

        // লক্ষ্য অর্জন / নতুন পলিসি / বড় অগ্রগতি -> HAPPY
        if (customerToday > 0 || (addedToday >= 2 && completedFollowUpToday >= 2)) {
            return MoodState(
                mood = GwenMood.HAPPY,
                notepadTextBn = "",
                bubbleHintBn = "অসাধারণ $salutation! আজকের অগ্রগতি দারুণ—এই গতি ধরে রাখুন।"
            )
        }

        // নতুন প্রস্পেক্ট বা ফলোআপ সম্পন্ন বা বই পড়া -> ENCOURAGING
        if (addedToday > 0 || completedFollowUpToday > 0 || todayReadingMinutes >= 10) {
            return MoodState(
                mood = GwenMood.ENCOURAGING,
                notepadTextBn = "",
                bubbleHintBn = "$salutation, আপনার চেষ্টা প্রশংসনীয়! আর ১টি ফলোআপ সেরে ফেলুন।"
            )
        }

        // বকেয়া ফলোআপ বেশি ও চেক-ইন না থাকলে -> SERIOUS
        if (dueToday > 0 && !isCheckedIn) {
            val dueBn = BangladeshTime.toBengaliDigits(dueToday.toString())
            return MoodState(
                mood = GwenMood.SERIOUS,
                notepadTextBn = "",
                bubbleHintBn = "$salutation, আজ $dueBn টি ফলোআপ বাকি—চেক-ইন দিয়ে শুরু করুন।"
            )
        }

        val moodByRoute = when {
            activeRoute == "school" || activeRoute == "personal_dashboard" || activeRoute.startsWith("admin") -> GwenMood.THINKING
            dueToday > 0 -> GwenMood.SERIOUS
            else -> GwenMood.NORMAL
        }

        val bubble = when {
            dueToday > 0 -> "$salutation, আজ ${BangladeshTime.toBengaliDigits(dueToday.toString())}টি ফলোআপ বাকি আছে।"
            !isCheckedIn -> "$salutation, আজকের ফিল্ড কাজ শুরু করতে চেক-ইন দিন।"
            prospects.isEmpty() -> "$salutation, প্রথম প্রস্পেক্ট যুক্ত করলেই নোট সাজাব।"
            else -> "$salutation, আমি ব্যাকগ্রাউন্ডে আপনার অগ্রগতি দেখছি।"
        }

        return MoodState(
            mood = moodByRoute,
            notepadTextBn = "",
            bubbleHintBn = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(bubble)
        )
    }

    /**
     * হলোগ্রাম স্পর্শে সংক্ষিপ্ত ১–২ লাইনের প্রতিক্রিয়া (cooldown ও spam count সহ, বয়স উল্লেখ ছাড়াই)।
     */
    fun buildBubbleTapReaction(
        userName: String,
        userGender: String,
        gwenAgeYears: Int,
        gwenLevel: Int,
        tapStreak: Int,
        dueFollowUpCount: Int,
        addedTodayCount: Int
    ): Pair<GwenMood, String> {
        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, userGender, gwenLevel)
        val raw = when {
            tapStreak >= 4 -> GwenMood.ANGRY to
                "এতবার ট্যাপ করবেন না $salutation! আমি আপনার ফলোআপ নোট করছি।"
            tapStreak == 3 -> GwenMood.SERIOUS to
                "$salutation, একটু থামুন—কাজে মনোযোগ দিই, টার্গেট পূরণ করি।"
            addedTodayCount > 0 -> GwenMood.HAPPY to
                "দারুণ $salutation! আজ ${BangladeshTime.toBengaliDigits(addedTodayCount.toString())} জন নতুন প্রস্পেক্ট যোগ হয়েছে।"
            dueFollowUpCount > 0 -> GwenMood.ENCOURAGING to
                "$salutation, আজ ${BangladeshTime.toBengaliDigits(dueFollowUpCount.toString())}টি ফলোআপ কল বাকি।"
            else -> GwenMood.NORMAL to
                "$salutation, আমি পাশে আছি—নতুন প্রস্পেক্ট বা ফলোআপ দিয়ে শুরু করুন।"
        }
        return raw.first to GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.second)
    }
}
