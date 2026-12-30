package com.example.domain.gwen

import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.domain.time.BangladeshTime

/**
 * গোয়েনের অবতারে ডাবল-ক্লিক ইস্টার এগ রিঅ্যাকশন ইঞ্জিন।
 * এটি ব্যবহারকারী-ভিত্তিক পুনরাবৃত্তি রোধ করে, পড়াশোনার বিরতিতে বিরক্তি দেখায়
 * এবং লেভেল ও জেন্ডার অনুযায়ী জীবন্ত বাংলা সংলাপ প্রদান করে।
 */
object GwenEasterEggEngine {

    /**
     * পড়াশোনার সময় ঘন ঘন ডাবল-ক্লিক শনাক্ত করার কুলডাউন (৯০ সেকেন্ড)।
     */
    const val STUDYING_COOLDOWN_MS = 90_000L

    data class EasterEggResult(
        val reactionText: String,
        val stageLabelBn: String,
        val templateId: String,
        val isStudyingCooldown: Boolean,
        val updatedAnalytics: GwenUserAnalytics
    )

    private data class BuiltInEgg(
        val id: String,
        val minLevel: Int,
        val maxLevel: Int,
        val targetGender: String, // ALL, MALE, FEMALE
        val stage: Int,
        val text: String
    )

    private val BUILT_IN_EGGS = listOf(
        // লেভেল ১: কৌতূহলী ও জুনিয়র সহকারী
        BuiltInEgg(
            id = "builtin_l1_starter",
            minLevel = 1,
            maxLevel = 2,
            targetGender = "ALL",
            stage = 1,
            text = "হ্যালো! আমি গোয়েন। আমি এখন গার্ডিয়ান লাইফ ইন্স্যুরেন্সের কাজ আর আপনার ডেইলি ফলোআপ শিখছি—একসাথে এগোবো!"
        ),
        BuiltInEgg(
            id = "builtin_l1_male_work",
            minLevel = 1,
            maxLevel = 2,
            targetGender = "MALE",
            stage = 2,
            text = "ভাইয়া, আজকের প্রস্পেক্ট লিস্ট আর কলগুলো গুছিয়ে রাখুন তো! ছোট ছোট ধাপেই বড় কমিশন আর এমডিআরটি তৈরি হয়।"
        ),
        BuiltInEgg(
            id = "builtin_l1_female_work",
            minLevel = 1,
            maxLevel = 2,
            targetGender = "FEMALE",
            stage = 2,
            text = "আপু, আপনার আত্মবিশ্বাসই আপনার আসল শক্তি! আজ নতুন ২ জন প্রস্পেক্টের সাথে সুন্দরভাবে কথা বললে দারুণ ফল আসবে।"
        ),
        BuiltInEgg(
            id = "builtin_l1_book",
            minLevel = 1,
            maxLevel = 2,
            targetGender = "ALL",
            stage = 3,
            text = "আমি আজ নোটবুক নিয়ে বসেছি! আপনি যদি স্কুলে ২০ মিনিট বই পড়েন, তাহলে আমার কৌশলগুলো আরও দ্রুত কাজ করবে।"
        ),

        // লেভেল ২: প্রাণবন্ত ও কাজের গতি বাড়ানো সহকারী
        BuiltInEgg(
            id = "builtin_l2_speed",
            minLevel = 2,
            maxLevel = 3,
            targetGender = "ALL",
            stage = 2,
            text = "আরে! শুধু আমার ছবিতে ট্যাপ না করে চলুন পেন্ডিং ফলোআপগুলো সেরে ফেলি—আজকের লিডগুলো কিন্তু গরম আছে!"
        ),
        BuiltInEgg(
            id = "builtin_l2_male_push",
            minLevel = 2,
            maxLevel = 3,
            targetGender = "MALE",
            stage = 3,
            text = "ভাইয়া, আগের মাসের নিজের রেকর্ডটা এবার ভাঙতেই হবে! আজ অন্তত ১টা প্ল্যান শো কমপ্লিট করার টার্গেট নিন।"
        ),
        BuiltInEgg(
            id = "builtin_l2_female_push",
            minLevel = 2,
            maxLevel = 3,
            targetGender = "FEMALE",
            stage = 3,
            text = "আপু, আপনার টিম ও ক্লায়েন্ট ফলোআপের ছন্দটা দারুণ! আরেকটু ধারাবাহিক হলেই আপনার পরের ইনকাম মাইলফলক ছুঁয়ে ফেলবেন।"
        ),

        // লেভেল ৩: সিনিয়র ও জেন্ডার-সংবেদনশীল পরামর্শদাতা (কাজই সর্বাগ্রে)
        BuiltInEgg(
            id = "builtin_l3_male_care",
            minLevel = 3,
            maxLevel = 4,
            targetGender = "MALE",
            stage = 2,
            text = "ভাই, সারাদিনের কাজের চাপে নিজেকে ভুলে যাবেন না যেন—সময়মতো পানি খাবেন, আর হ্যাঁ, দুপুরের পরের ফলোআপটাও কিন্তু সেরে নেবেন!"
        ),
        BuiltInEgg(
            id = "builtin_l3_female_care",
            minLevel = 3,
            maxLevel = 4,
            targetGender = "FEMALE",
            stage = 2,
            text = "আপু, পরিবার ও পেশা দুটো সামলে আপনি যেভাবে এগোচ্ছেন তা সত্যিই অনুপ্রেরণাদায়ক। নিজের যত্ন নিন এবং আজকের মূল কলগুলো শেষ করুন।"
        ),
        BuiltInEgg(
            id = "builtin_l3_strategy",
            minLevel = 3,
            maxLevel = 4,
            targetGender = "ALL",
            stage = 3,
            text = "আমি আপনার গত কয়েকমাসের প্যাটার্ন দেখেছি—চেক-ইন আর ডেইলি বই পড়া ঠিক রাখলে আপনার কনভার্শন রেট দ্বিগুণ হতে পারে।"
        ),

        // লেভেল ৪: মাস্টার এক্সিকিউটিভ মেন্টর
        BuiltInEgg(
            id = "builtin_l4_firm",
            minLevel = 4,
            maxLevel = 4,
            targetGender = "ALL",
            stage = 1,
            text = "গার্ডিয়ান লাইফে শীর্ষ পর্যায়ে থাকতে চাইলে প্রতিটি প্রস্পেক্টের প্রতিশ্রুতি ও ফলোআপ সময়ের মতো নিখুঁত হতে হবে—অজুহাত নয়, অ্যাকশন চাই।"
        ),
        BuiltInEgg(
            id = "builtin_l4_male_master",
            minLevel = 4,
            maxLevel = 4,
            targetGender = "MALE",
            stage = 2,
            text = "সাহেব, আপনার নেতৃত্ব এখন অনেক মানুষের অনুপ্রেরণা। টিমের দুর্বল সদস্যদের পাশে দাঁড়ান ও বড় পলিসি ক্লোজিংয়ে মনোযোগ দিন।"
        ),
        BuiltInEgg(
            id = "builtin_l4_female_master",
            minLevel = 4,
            maxLevel = 4,
            targetGender = "FEMALE",
            stage = 2,
            text = "ম্যাডাম, আপনার প্রফেশনাল শৃঙ্খলাই আপনাকে অনন্য উচ্চতায় নিয়ে যাবে। আজ টিম মিটিং ও হাই-ভ্যালু ক্লায়েন্ট প্রপোজালে নেতৃত্ব দিন।"
        ),
        BuiltInEgg(
            id = "builtin_l4_legacy",
            minLevel = 4,
            maxLevel = 4,
            targetGender = "ALL",
            stage = 3,
            text = "আপনি গতকাল যা ছিলেন, আজ তার চেয়ে ভালো হতে হবে—কারও সাথে প্রতিযোগিতা নয়, নিজের সেরা সংস্করণ গড়াই আমাদের লক্ষ্য।"
        )
    )

    private val PHOTO_TOUCH_LINES = listOf(
        "আমার সুরসুরি লাগছে!",
        "আমি বাচ্চা দেখে আপনি আমাকে খোঁচা দিচ্ছেন?",
        "আমার ছবিতে খোঁচা দেওয়া আমার পছন্দ না!",
        "আপনি আমাকে কেন ক্ষমা চাচ্ছেন?",
        "এই, বারবার খোঁচা দেবেন না তো—কাজে মন দিন!"
    )

    /**
     * ছবিতে ১-ট্যাপ বা ডাবল-ট্যাপ করলে গোয়েনের স্পর্শ-সংবেদনশীল, খুনসুটি বা হালকা রাগের সংলাপ দেখায়।
     */
    fun triggerPhotoReaction(
        analytics: GwenUserAnalytics,
        userName: String,
        userGender: String,
        gwenLevel: Int,
        gwenAgeYears: Int = GwenAvatarProgressionPolicy.computeGwenAgeYears(0L, ((gwenLevel - 1) * 5).toLong()),
        geminiEasterTemplates: List<GwenTemplate> = emptyList(),
        todayIsoBdt: String = BangladeshTime.todayIso(),
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): EasterEggResult {
        val isSameDay = analytics.easterTapDateBdt == todayIsoBdt
        val tapCountToday = if (isSameDay) analytics.easterTapCountToday + 1L else 1L
        val idx = ((tapCountToday - 1L) % PHOTO_TOUCH_LINES.size.toLong()).toInt().coerceIn(0, PHOTO_TOUCH_LINES.lastIndex)
        val line = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(PHOTO_TOUCH_LINES[idx])
        val updated = analytics.copy(
            easterTapDateBdt = todayIsoBdt,
            easterTapCountToday = tapCountToday,
            lastEasterEpochMs = nowEpochMs
        )
        return EasterEggResult(
            reactionText = line,
            stageLabelBn = "গোয়েন • স্পর্শ প্রতিক্রিয়া",
            templateId = "photo_touch_$idx",
            isStudyingCooldown = idx >= 2,
            updatedAnalytics = updated
        )
    }

    /**
     * ব্যবহারকারীর গোয়েন অবতারে ট্যাপ করলে বয়স (৭..২০+) ও জেন্ডার অনুযায়ী অপুনরাবৃত্ত প্রতিক্রিয়া তৈরি করে।
     */
    fun triggerDoubleTap(
        analytics: GwenUserAnalytics,
        userName: String,
        userGender: String,
        gwenLevel: Int,
        geminiEasterTemplates: List<GwenTemplate>,
        todayIsoBdt: String = BangladeshTime.todayIso(),
        nowEpochMs: Long = BangladeshTime.nowEpochMs(),
        gwenAgeYears: Int = GwenAvatarProgressionPolicy.computeGwenAgeYears(0L, ((gwenLevel - 1) * 5).toLong())
    ): EasterEggResult {
        val level = gwenLevel.coerceIn(1, 4)
        val safeAge = gwenAgeYears.coerceAtLeast(GwenAvatarProgressionPolicy.BASE_AGE_YEARS)
        val ageBn = BangladeshTime.toBengaliDigits(safeAge.toString())
        val normalizedGender = GwenAvatarProgressionPolicy.normalizeGender(userGender)
        val isSameDay = analytics.easterTapDateBdt == todayIsoBdt
        val tapCountToday = if (isSameDay) analytics.easterTapCountToday + 1L else 1L
        val elapsedSinceLast = if (analytics.lastEasterEpochMs > 0L && nowEpochMs >= analytics.lastEasterEpochMs) {
            nowEpochMs - analytics.lastEasterEpochMs
        } else {
            Long.MAX_VALUE
        }
        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, normalizedGender, level)

        // ঘন ঘন ট্যাপ করলে (বা পড়াশোনার সময় বিরক্ত করলে) জেন্ডার অনুযায়ী রাগ/আবেগী সংলাপ (বয়স উল্লেখ ছাড়াই)
        if (isSameDay && elapsedSinceLast in 1L until STUDYING_COOLDOWN_MS && tapCountToday >= 2L) {
            val studyingLines = when {
                safeAge <= 11 -> "$salutation! বারবার আমার ছবিতে খোঁচা দিচ্ছেন কেন? আমি এখন নোটবুক খুলে আপনার ফলোআপ আর বীমা পাঠ পড়ছি—কাজে মন দিন!"
                safeAge in 12..16 -> when (normalizedGender) {
                    "FEMALE" -> "$salutation, একটু থামুন তো! আমি এখন আপনার আগামীকালের কল-লিস্ট সাজাচ্ছি—ট্যাপ না করে একজন সম্ভাব্য গ্রাহককে কল দিন!"
                    else -> "$salutation, এই যে! বিরক্ত করলে কিন্তু আমি কথা বলব না—আমি আপনার টার্গেট হিসাব করছি, এখন কাজে ঝাঁপিয়ে পড়ুন!"
                }
                safeAge in 17..19 -> "আরেহ $salutation, একটু অপেক্ষা করুন—আমি আপনার আগামীকালের ফলোআপ আর সম্পর্ক-নোট তৈরি করছি!"
                else -> "দয়া করে এখন ডিস্টার্ব করবেন না $salutation—আমি গার্ডিয়ান লাইফের কেস স্টাডি ও টিমের পারফরম্যান্স বিশ্লেষণ করছি!"
            }
            val updated = analytics.copy(
                easterTapDateBdt = todayIsoBdt,
                easterTapCountToday = tapCountToday,
                lastEasterEpochMs = nowEpochMs
            )
            return EasterEggResult(
                reactionText = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(studyingLines),
                stageLabelBn = "গোয়েন • বিরক্তি সতর্কতা",
                templateId = "studying_cooldown",
                isStudyingCooldown = true,
                updatedAnalytics = updated
            )
        }

        val seenSet = analytics.seenEasterIds.toSet()

        // ১) কেবল অনুমোদিত (isVerified == true) ও সক্রিয় জেমিনি-প্রশিক্ষিত EASTER_EGG টেমপ্লেট খুঁজবে
        val geminiCandidates = geminiEasterTemplates.filter { tpl ->
            tpl.isActive &&
                tpl.isVerified &&
                tpl.kind.equals("EASTER_EGG", ignoreCase = true) &&
                tpl.body.isNotBlank() &&
                level in tpl.minLevel.toInt()..tpl.maxLevel.toInt() &&
                genderMatches(tpl.targetGender, normalizedGender)
        }
        val unseenGemini = geminiCandidates.filterNot { it.id in seenSet || it.docId in seenSet }

        val targetStage = if (tapCountToday <= 1L) 1L else 2L
        val selectedGemini = unseenGemini.firstOrNull { it.easterStage == targetStage }
            ?: unseenGemini.firstOrNull()

        val roleTitle = GwenAvatarProgressionPolicy.descriptorForLevel(level).roleTitleBn

        if (selectedGemini != null) {
            val key = selectedGemini.id.ifBlank { selectedGemini.docId }
            val updatedSeen = (analytics.seenEasterIds + key).distinct().takeLast(50)
            val updated = analytics.copy(
                seenEasterIds = updatedSeen,
                easterTapDateBdt = todayIsoBdt,
                easterTapCountToday = tapCountToday,
                lastEasterEpochMs = nowEpochMs
            )
            val body = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(
                selectedGemini.body.replace("{name}", salutation).trim()
            )
            return EasterEggResult(
                reactionText = body,
                stageLabelBn = "গোয়েন • $roleTitle",
                templateId = key,
                isStudyingCooldown = false,
                updatedAnalytics = updated
            )
        }

        // ২) লেভেল ও জেন্ডার অনুযায়ী বিল্ট-ইন G.W.E.N সংলাপ (আবেগ, রাগ, মনোবল ও সম্পর্ক — বয়স উল্লেখ ছাড়াই)
        val builtInMatching = BUILT_IN_EGGS.filter { egg ->
            level in egg.minLevel..egg.maxLevel && genderMatches(egg.targetGender, normalizedGender)
        }
        val unseenBuiltIn = builtInMatching.filterNot { it.id in seenSet }

        val lastSeenId = analytics.seenEasterIds.lastOrNull()
        val chosenBuiltIn = if (unseenBuiltIn.isNotEmpty()) {
            unseenBuiltIn.firstOrNull { it.stage == targetStage.toInt() } ?: unseenBuiltIn.first()
        } else {
            val resetPool = builtInMatching.filterNot { it.id == lastSeenId }.ifEmpty { builtInMatching }
            resetPool.firstOrNull { it.stage == targetStage.toInt() } ?: resetPool.first()
        }

        val nextSeenIds = if (unseenBuiltIn.isNotEmpty()) {
            (analytics.seenEasterIds + chosenBuiltIn.id).distinct().takeLast(50)
        } else {
            listOf(chosenBuiltIn.id)
        }

        val flavorPrefix = when {
            safeAge <= 11 -> "$salutation, "
            safeAge in 12..16 -> "$salutation (মনোযোগ দিন!), "
            safeAge in 17..19 -> "$salutation, আত্মবিশ্বাসের সাথে বলি: "
            else -> "$salutation, অভিজ্ঞতা থেকে বলছি: "
        }
        val rawBody = chosenBuiltIn.text
        val finalText = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(
            if (rawBody.startsWith("ভাইয়া") || rawBody.startsWith("আপু") || rawBody.startsWith("সাহেব") || rawBody.startsWith("ম্যাডাম")) {
                rawBody
            } else {
                "$flavorPrefix$rawBody"
            }
        )

        val updated = analytics.copy(
            seenEasterIds = nextSeenIds,
            easterTapDateBdt = todayIsoBdt,
            easterTapCountToday = tapCountToday,
            lastEasterEpochMs = nowEpochMs
        )
        return EasterEggResult(
            reactionText = finalText,
            stageLabelBn = "গোয়েন • $roleTitle",
            templateId = chosenBuiltIn.id,
            isStudyingCooldown = false,
            updatedAnalytics = updated
        )
    }

    private fun genderMatches(targetGender: String, userGender: String): Boolean {
        val normTarget = targetGender.trim().uppercase()
        if (normTarget.isBlank() || normTarget == "ALL") return true
        if (userGender.isBlank()) return false
        return normTarget == userGender.uppercase()
    }
}
