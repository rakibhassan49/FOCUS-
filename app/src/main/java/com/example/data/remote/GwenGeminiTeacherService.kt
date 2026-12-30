package com.example.data.remote

import android.util.Log
import com.example.data.model.GwenAdminChatMessage
import com.example.data.model.GwenAuditLog
import com.example.data.model.GwenFeedbackEntry
import com.example.data.model.GwenSystemState
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.gwen.GwenBrainBehaviorRule
import com.example.domain.gwen.GwenBrainDialogue
import com.example.domain.gwen.GwenBrainGrammarPattern
import com.example.domain.gwen.GwenBrainNotification
import com.example.domain.gwen.GwenBrainPayload
import com.example.domain.gwen.GwenBrainWord
import com.example.domain.gwen.GwenDedupHasher
import com.example.domain.gwen.GwenIqEvaluator
import com.example.domain.gwen.GwenLexiconEntry
import com.example.domain.gwen.GwenLocalBrainStore
import com.example.domain.gwen.GwenMoodAndDedupRules
import com.example.domain.gwen.GwenSmartTipScheduler
import com.example.domain.gwen.GwenTapPhrase
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * জেমিনি (শিক্ষক) সার্ভিস:
 * - লাইভ Gemini API ব্যর্থ হলে চুপচাপ লোকাল বিশ্লেষকে বদলাবে না; প্রকৃত এরর দেখাবে।
 * - টাইমআউট ৩০–৪৫ সেকেন্ড (42s) এবং 429 / 503 / নেটওয়ার্ক এররে সর্বোচ্চ ২ বার রিট্রাই।
 * - লোকাল বিশ্লেষক কেবল আলাদা ঐচ্ছিক বাটন থেকে ব্যবহৃত হবে।
 * - ফাইল অ্যাটাচমেন্ট বিশ্লেষণ ও স্ট্রাকচার্ড অ্যাডমিন অ্যাকশন সাপোর্ট করে।
 */
class GwenGeminiTeacherService(
    private val backupKeyProvider: () -> String = { "" },
    private val httpClient: OkHttpClient = defaultHttpClient
) {

    enum class ErrorKind {
        NO_API_KEY,
        OFFLINE,
        INVALID_API_KEY,
        QUOTA_EXCEEDED,
        SERVER_BUSY,
        TIMEOUT,
        NETWORK,
        UNKNOWN
    }

    class GeminiApiException(
        val kind: ErrorKind,
        val httpCode: Int = 0,
        override val message: String
    ) : IOException(message) {
        val hit429: Boolean get() = kind == ErrorKind.QUOTA_EXCEEDED || httpCode == 429
    }

    data class ChatAttachment(
        val fileName: String,
        val mimeType: String,
        val textContent: String = "",
        val base64Data: String = ""
    )

    data class GwenAiAction(
        val type: String, // READ_REPORT, IDENTIFY_WEAK_FUNNEL, NAVIGATE_SCREEN, CREATE_DRAFT_TEMPLATE, UPDATE_CORE_RULE, DELETE_USER_DATA
        val labelBn: String,
        val payloadJson: String = "",
        val targetRoute: String = "",
        val templateTitle: String = "",
        val templateBody: String = "",
        val templateKind: String = "NOTIFICATION",
        val requiresAdminConfirmation: Boolean = false
    )

    data class LiveChatResponse(
        val text: String,
        val actions: List<GwenAiAction> = emptyList(),
        val usedLiveApi: Boolean = true
    )

    data class TeacherBatchResult(
        val iqDelta: Double,
        val ruleSummaryBn: String,
        val trainingSummaryBn: String,
        val templates: List<GwenTemplate>,
        val hit429: Boolean,
        val usedLiveApi: Boolean = false,
        val lexiconEntries: List<GwenLexiconEntry> = emptyList(),
        val tapPhrases: List<GwenTapPhrase> = emptyList()
    )

    suspend fun runDailyTeacherAnalysis(
        systemState: GwenSystemState,
        userAnalytics: List<GwenUserAnalytics>,
        recentFeedback: List<GwenFeedbackEntry>,
        todayIsoBdt: String = BangladeshTime.todayIso(),
        isOnline: Boolean = true,
        allowLocalFallback: Boolean = false
    ): TeacherBatchResult = withContext(Dispatchers.IO) {
        val optionalKey = FocusAiService.sanitizeBackupKey(backupKeyProvider())
        if (optionalKey.isBlank()) {
            if (allowLocalFallback) {
                return@withContext buildLocalTeacherBatch(
                    systemState = systemState,
                    userAnalytics = userAnalytics,
                    recentFeedback = recentFeedback,
                    todayIsoBdt = todayIsoBdt
                )
            }
            throw GeminiApiException(
                kind = ErrorKind.NO_API_KEY,
                message = "লাইভ Gemini API Key সেট করা নেই। সেটিংস থেকে API Key যুক্ত করুন অথবা ঐচ্ছিক লোকাল ট্রেনিং চালান।"
            )
        }
        if (!isOnline) {
            if (allowLocalFallback) {
                return@withContext buildLocalTeacherBatch(
                    systemState = systemState,
                    userAnalytics = userAnalytics,
                    recentFeedback = recentFeedback,
                    todayIsoBdt = todayIsoBdt
                )
            }
            throw GeminiApiException(
                kind = ErrorKind.OFFLINE,
                message = "ইন্টারনেট সংযোগ নেই (অফলাইন)। অনলাইনে এসে Retry করুন।"
            )
        }

        val metrics = GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(userAnalytics)
        val totalSent = userAnalytics.sumOf { it.notifSentCount }
        val totalReacted = userAnalytics.sumOf { it.notifReactedCount }
        val reactionRatePct = if (totalSent > 0L) (totalReacted * 100.0 / totalSent) else 0.0

        val feedbackSummary = recentFeedback.take(15).joinToString("\n") { fb ->
            "- [${fb.dateBdt}] ব্যবহারকারী: ${fb.targetUserName} | এডমিনের মূল্যায়ন: ${fb.verdict} | নোট: ${fb.note.ifBlank { fb.contextSummary }}"
        }.ifBlank { "এখনো এডমিনের নতুন ফিডব্যাক পাওয়া যায়নি।" }

        val userDeficits = userAnalytics.sortedBy { it.overallSuccessPct }.take(10).joinToString("\n") { u ->
            "- ${u.userName} (জেন্ডার: ${u.gender.ifBlank { "অনির্দিষ্ট" }}, বয়স: ${u.activeMonths} মাস) | ফলোআপ: ${u.followUpRatePct.toInt()}%, বই পড়া: ${u.readingConsistencyPct.toInt()}%, উপস্থিতি: ${u.attendanceRatePct.toInt()}%"
        }.ifBlank { "এখনো সক্রিয় ব্যবহারকারীর ডাটা সংগৃহীত হয়নি।" }

        val prompt = """
            আজকের বাংলাদেশ তারিখ: $todayIsoBdt (BDT)
            গোয়েনের বর্তমান অবস্থা:
            - লেভেল: ${systemState.level}, বয়স: ${GwenAvatarProgressionPolicy.formatGwenAgeBn(systemState.startedAtMs, systemState.ageMonths)}, IQ: ${"%.1f".format(systemState.iqScore)} / ${GwenIqEvaluator.MAX_IQ.toInt()}
            - ট্র্যাকড ইউজার: ${userAnalytics.size} জন
            - গড় ফলোআপ: ${"%.1f".format(metrics.avgFollowUpPct)}% | গড় বই পড়া: ${"%.1f".format(metrics.avgReadingPct)}% | গড় উপস্থিতি: ${"%.1f".format(metrics.avgAttendancePct)}% | গড় সফলতা: ${"%.1f".format(metrics.avgSuccessPct)}%
            - রিঅ্যাকশন রেট: $totalReacted / $totalSent (${"%.1f".format(reactionRatePct)}%)

            এডমিনের ফিডব্যাক:
            $feedbackSummary

            ব্যবহারকারীদের ঘাটতি:
            $userDeficits

            নির্দেশনা: বাস্তব ডাটা অনুযায়ী বাংলায় JSON উত্তর দিন।
            গুরুত্বপূর্ণ নিয়ম: ব্যবহারকারীর জন্য কোনো নোটিফিকেশন, টিপস বা হলোগ্রাম সংলাপে (hologramLines) কখনোই গোয়েনের বয়স (যেমন ৭ বছর বা কোনো বয়স) উল্লেখ করবেন না।
            {"ruleSummaryBn": string, "trainingSummaryBn": string, "templates": [{"kind":"NOTIFICATION|EASTER_EGG","minLevel":1,"maxLevel":4,"targetGender":"ALL|MALE|FEMALE","triggerType":"FOLLOWUP_DUE|CHECKIN_PUSH|PROSPECT_GAP|READING_REMINDER|CELEBRATION|EASTER","timeSlotBdt":"MORNING|AFTERNOON|EVENING|ANY","title":string,"body":string,"targetRoute":"home|prospects|school|personal_dashboard","easterStage":0}], "lexicon": [{"word":string,"meaningBn":string,"usageExampleBn":string,"contextTag":"FOLLOWUP|CHECKIN|READING|TEAM|GENERAL"}], "hologramLines": [{"textBn":"সংক্ষিপ্ত ১-২ লাইনের বাংলা সংলাপ, প্রয়োজনে {name}, {due}, {added} ব্যবহার করতে পারেন","mood":"ANY|HAPPY|ENCOURAGING|SERIOUS|NORMAL|THINKING","routeTag":"all|home|prospects|school|team|personal_dashboard|challenge","timeSlotBdt":"ANY|MORNING|AFTERNOON|EVENING"}]}
        """.trimIndent()

        val jsonText = callRestTeacherWithRetry(optionalKey, prompt)
        if (jsonText.isBlank()) {
            throw GeminiApiException(
                kind = ErrorKind.UNKNOWN,
                message = "লাইভ Gemini API থেকে খালি উত্তর এসেছে। পুনরায় চেষ্টা করুন।"
            )
        }
        parseTeacherBatchResult(jsonText, todayIsoBdt, hit429 = false).copy(usedLiveApi = true)
    }

    /**
     * গোয়েন (G.W.E.N)-এর রাইটেবল লোকাল ব্রেইনের জন্য কঠোর ৫-কী JSON ট্রেনিং।
     * `responseMimeType = "application/json"` এবং স্পষ্ট `systemInstruction` ব্যবহার করে
     * `new_words`, `grammar_patterns`, `dialogues` (reusable সহ), `notifications`, `behavior_rules` রিটার্ন করে।
     */
    suspend fun trainGwenBrainWithGemini(
        situationSummary: String,
        adminInstruction: String = "",
        systemState: GwenSystemState = GwenSystemState(),
        todayIsoBdt: String = BangladeshTime.todayIso(),
        isOnline: Boolean = true
    ): GwenBrainPayload = withContext(Dispatchers.IO) {
        if (!isOnline) {
            throw GeminiApiException(
                kind = ErrorKind.OFFLINE,
                message = "ইন্টারনেট সংযোগ নেই (অফলাইন)। অনলাইনে এসে আবার ট্রেনিং চালান।"
            )
        }
        val apiKey = FocusAiService.sanitizeBackupKey(backupKeyProvider())
        if (apiKey.isBlank()) {
            throw GeminiApiException(
                kind = ErrorKind.NO_API_KEY,
                message = "লোকাল Gemini API Key সেট করা নেই। সেটিং থেকে বৈধ API Key যুক্ত করুন।"
            )
        }

        val cleanSituation = situationSummary.trim().ifBlank {
            "আজকের বাংলাদেশ তারিখ: $todayIsoBdt (BDT) | বর্তমান প্রস্পেক্ট/ফলোআপ সারাংশ এখনো আপডেট হয়নি।"
        }
        val instructionSection = if (adminInstruction.isNotBlank()) {
            "\nঅ্যাডমিনের বিশেষ ট্রেনিং নির্দেশনা (অবশ্যই মেনে চলো):\n$adminInstruction\n"
        } else {
            ""
        }

        val prompt = """
            আজকের বাংলাদেশ তারিখ: $todayIsoBdt (Asia/Dhaka, BDT)
            অ্যাসিস্ট্যান্টের বাধ্যতামূলক নাম: বাংলায় "গোয়েন", ইংরেজিতে "G.W.E.N"।
            ব্যক্তিত্ব: গার্ডিয়ান লাইফ ইন্স্যুরেন্সের ব্যবহারকারীর কাজের ধরন ও প্রস্পেক্টের অবস্থা বুঝে তাকে সফল হতে অনুপ্রাণিত করা। সব কথা হবে একদম স্বাভাবিক, প্রাণবন্ত বাংলায় (রোবোটিক নয়)।

            বর্তমান বাস্তব প্রস্পেক্ট ও ফলোআপ পরিস্থিতি:
            $cleanSituation
            $instructionSection
            কাজ: উপরের বাস্তব পরিস্থিতি অনুযায়ী গোয়েন (G.W.E.N)-এর লোকাল ব্রেইন সমৃদ্ধ করার জন্য ১টি মাত্র বড় ব্যাচে শুধু একটি বৈধ JSON অবজেক্ট রিটার্ন করো। কোনো markdown বা অতিরিক্ত লেখা লিখবে না।
            বড় ব্যাচ সংখ্যা (অবশ্যই মেনে চলো):
            - "dialogues": ১৫–২০টি পরিস্থিতিভিত্তিক প্রাণবন্ত সংলাপ (প্রতিটিতে অবশ্যই "mood" এবং "allowedSituations" থাকবে!)
            - "notifications": ৫–৮টি বাস্তবসম্মত নোটিফিকেশন
            - "behavior_rules": ৫–৮টি স্পষ্ট "IF ... THEN ..." আচরণ নিয়ম
            - "grammar_patterns": ৫–৮টি স্বাভাবিক বাংলা বাক্যের কাঠামো
            (ডিকশনারি/শব্দভান্ডার আর শেখাবে না — "new_words" খালি [] রাখো।)

            কঠোর মুড-লকিং ও ডুপ্লিকেটমুক্ত নিয়ম (সবচেয়ে জরুরি):
            - ব্যবহারকারীর জন্য লেখা কোনো সংলাপ বা নোটিফিকেশনে কখনোই গোয়েনের বয়স উল্লেখ করবে না।
            - ANNOYED, SULKY বা ANGRY মুডের কোনো সংলাপ/শব্দে কখনোই "সাবাস", "শাবাশ", "হাই-ফাইভ", "আমি জানতাম তুমি পারবে", "বাহ", "দারুণ", "অভিনন্দন", "অসাধারণ" বা "চমৎকার" লিখবে না!
            - "হাই-ফাইভ!", "সাবাস!" বা "আমি জানতাম তুমি পারবে!" শুধুই situation = "FOLLOWUP_DONE" এবং allowedSituations = ["FOLLOWUP_DONE", "TASK_COMPLETED"] ও mood = "PROUD" হলে দেওয়া যাবে।
            - সাধারণ সংলাপে "reusable": false রাখো; শুধু ছোট ও জনপ্রিয় ক্যাচফ্রেজে "reusable": true দাও।
            - প্রতিটি আইটেম সম্পূর্ণ ইউনিক হতে হবে (একই অর্থের ডুপ্লিকেট লাইন দেবে না)।
            - situation মানগুলোর উদাহরণ: TAP_CURIOUS, TAP_PLAYFUL, TAP_ANNOYED, TAP_SULKY, RETURN_AFTER_IDLE, DRAG_DROP, AUTO_DODGE, FOLLOWUP_DUE, FOLLOWUP_DONE, MORNING_NO_CHECKIN, LONG_SILENCE।
            - mood মানগুলোর উদাহরণ: CURIOUS, PLAYFUL, ANNOYED, SULKY, PROUD, HAPPY, ENCOURAGING, SERIOUS, NORMAL, THINKING।
            - প্রয়োজনে {name}, {due}, {added}, {minutes} প্লেসহোল্ডার ব্যবহার করতে পারো।

            অবশ্যই এই JSON ফরম্যাট মেনে চলো:
            {
              "new_words": [],
              "grammar_patterns": [
                {"template": "শব্দ বিন্যাসের কাঠামো", "exampleBn": "স্বাভাবিক বাংলা উদাহরণ", "mood": "CURIOUS", "allowedSituations": ["RETURN_AFTER_IDLE"]}
              ],
              "dialogues": [
                {"textBn": "প্রাণবন্ত সংক্ষিপ্ত সংলাপ", "mood": "PLAYFUL", "situation": "TAP_PLAYFUL", "allowedSituations": ["TAP_PLAYFUL"], "reusable": false}
              ],
              "notifications": [
                {"title": "সংক্ষিপ্ত শিরোনাম", "body": "বাস্তবসম্মত ও অনুপ্রেরণামূলক বার্তা", "situation": "FOLLOWUP_DUE", "allowedSituations": ["FOLLOWUP_DUE"], "mood": "SERIOUS"}
              ],
              "behavior_rules": [
                {"situation": "SITUATION_TAG", "allowedSituations": ["SITUATION_TAG"], "reactionBn": "IF পরিস্থিতি THEN গোয়েন কীভাবে প্রতিক্রিয়া দেখাবে", "mood": "PROUD"}
              ]
            }
        """.trimIndent()

        val systemInstruction = "তুমি Gemini — গার্ডিয়ান লাইফ ইন্স্যুরেন্সের FOCUS অ্যাপের অ্যাসিস্ট্যান্ট গোয়েন (ইংরেজিতে G.W.E.N)-এর ভাষা ও ব্যক্তিত্বের শিক্ষক। " +
            "তোমার একমাত্র কাজ হলো ১টি বড় ব্যাচে একদম স্বাভাবিক, প্রাণবন্ত, ডুপ্লিকেটমুক্ত বাংলায় শুধু বৈধ JSON আউটপুট দেওয়া। " +
            "কঠোর মুড-লকিং মানো: ANNOYED/SULKY মুডে কখনোই সাবাস/হাই-ফাইভ/বাহ/দারুণ/প্রশংসা দেবে না। " +
            "কখনোই গোয়েনের বয়স প্রকাশ করবে না। ডিকশনারি শব্দ শেখাবে না (new_words খালি [] রাখো)। " +
            "JSON-এ অবশ্যই grammar_patterns, dialogues (15-20, allowedSituations সহ), notifications (5-8), এবং behavior_rules (5-8, IF->THEN) থাকবে।"

        val rawJson = callRestTeacherWithRetry(
            apiKey = apiKey,
            prompt = prompt,
            customSystemInstruction = systemInstruction
        )
        if (rawJson.isBlank()) {
            throw GeminiApiException(
                kind = ErrorKind.UNKNOWN,
                message = "লাইভ Gemini API থেকে খালি JSON উত্তর এসেছে। আবার চেষ্টা করুন।"
            )
        }
        val payload = parseBrainPayloadJson(rawJson, todayIsoBdt)
        if (payload.totalIncoming == 0) {
            throw GeminiApiException(
                kind = ErrorKind.UNKNOWN,
                message = "Gemini API থেকে বৈধ ব্রেইন ডেটা (dialogues/notifications ইত্যাদি) পাওয়া যায়নি।"
            )
        }
        payload
    }

    /**
     * জেমিনি গোয়েনকে নতুন হলোগ্রাম ট্যাপ সংলাপ শেখায় (বয়স উল্লেখ সম্পূর্ণ নিষিদ্ধ)।
     */
    suspend fun teachHologramTapPhrases(
        systemState: GwenSystemState,
        userAnalytics: List<GwenUserAnalytics>,
        todayIsoBdt: String = BangladeshTime.todayIso(),
        isOnline: Boolean = true,
        focusHint: String = ""
    ): List<GwenTapPhrase> = withContext(Dispatchers.IO) {
        if (!isOnline) {
            throw GeminiApiException(ErrorKind.OFFLINE, message = "ইন্টারনেট সংযোগ নেই (অফলাইন)।")
        }
        val apiKey = FocusAiService.sanitizeBackupKey(backupKeyProvider())
        if (apiKey.isBlank()) {
            throw GeminiApiException(
                ErrorKind.NO_API_KEY,
                message = "লাইভ Gemini API Key সেট করা নেই। সেটিংস থেকে API Key যুক্ত করুন।"
            )
        }
        val metrics = GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(userAnalytics)
        val prompt = """
            আজকের বাংলাদেশ তারিখ: $todayIsoBdt (BDT)
            তুমি Gemini — Guardian Life Insurance-এর FOCUS অ্যাপের সহচর "গোয়েন"-এর শিক্ষক।
            ব্যবহারকারী যখন স্ক্রিনের হলোগ্রাম গোয়েনের ওপর ক্লিক/ট্যাপ করবে, তখন গোয়েন কী বলবে এমন ৮–১০টি সংক্ষিপ্ত (১–২ লাইন) স্বাভাবিক বাংলা সংলাপ শেখাও।
            টিমের বাস্তব গড়: ফলোআপ ${"%.1f".format(metrics.avgFollowUpPct)}%, বই পড়া ${"%.1f".format(metrics.avgReadingPct)}%, উপস্থিতি ${"%.1f".format(metrics.avgAttendancePct)}%।
            ${if (focusHint.isNotBlank()) "অ্যাডমিনের বিশেষ নির্দেশনা: $focusHint" else ""}
            কঠোর নিয়ম:
            - কখনোই গোয়েনের বয়স (যেমন ৭ বছর বা কোনো বয়স) উল্লেখ করবে না।
            - প্রয়োজনে প্লেসহোল্ডার {name} (সম্বোধন), {due} (বকেয়া ফলোআপ সংখ্যা), {added} (আজকের নতুন প্রস্পেক্ট সংখ্যা) ব্যবহার করতে পারো।
            শুধু JSON উত্তর দাও:
            {"hologramLines":[{"textBn":"...","mood":"HAPPY|ENCOURAGING|SERIOUS|NORMAL|THINKING|ANY","routeTag":"all|home|prospects|school|team|personal_dashboard|challenge","timeSlotBdt":"ANY|MORNING|AFTERNOON|EVENING"}]}
        """.trimIndent()
        val jsonText = callRestTeacherWithRetry(apiKey, prompt)
        if (jsonText.isBlank()) {
            throw GeminiApiException(ErrorKind.UNKNOWN, message = "Gemini থেকে খালি উত্তর এসেছে।")
        }
        val root = JSONObject(jsonText)
        parseTapPhrasesJson(root.optJSONArray("hologramLines"), todayIsoBdt)
    }

    /**
     * অ্যাডমিন স্কুল টিপস যুক্ত করলে বাস্তব ইউজার ডেটা দেখে কোন টিপস কখন কাকে পাঠানো উচিত
     * তা জেমিনি নির্ধারণ করে গোয়েনকে শিখিয়ে দেয়।
     */
    suspend fun planSchoolTipDelivery(
        title: String,
        details: String,
        baseDateIso: String,
        users: List<GwenSmartTipScheduler.TipUserContext>,
        isOnline: Boolean
    ): GwenSmartTipScheduler.TipSchedulePlan = withContext(Dispatchers.IO) {
        val cleanUsers = users.filter { it.uid.isNotBlank() }.distinctBy { it.uid }
        if (cleanUsers.isEmpty()) {
            return@withContext GwenSmartTipScheduler.buildAnalyticsPlan(title, details, baseDateIso, emptyList())
        }
        val apiKey = FocusAiService.sanitizeBackupKey(backupKeyProvider())
        if (!isOnline || apiKey.isBlank()) {
            return@withContext GwenSmartTipScheduler.buildAnalyticsPlan(title, details, baseDateIso, cleanUsers)
        }
        val compactUsers = cleanUsers.take(80).joinToString("\n") { u ->
            "uid=${u.uid} | name=${u.name} | months=${u.activeMonths} | followUp=${u.followUpRatePct.toInt()}% | reading=${u.readingConsistencyPct.toInt()}% | attendance=${u.attendanceRatePct.toInt()}% | success=${u.overallSuccessPct.toInt()}%"
        }
        val prompt = """
            বাংলাদেশ তারিখ শুরু (BDT): $baseDateIso
            অ্যাডমিন একটি নতুন স্কুল টিপস যুক্ত করেছেন:
            শিরোনাম: $title
            বিস্তারিত: ${details.take(1200)}

            ব্যবহারকারীদের বাস্তব তথ্য:
            $compactUsers

            কাজ: কোন ব্যবহারকারীকে কোন তারিখে (YYYY-MM-DD, $baseDateIso বা তার পরে) এবং বাংলাদেশ সময় কোন ঘণ্টায় (৭..২১) এই টিপস পাঠানো সবচেয়ে কার্যকর হবে তা নির্ধারণ করো, যাতে যাদের এই বিষয়ে ঘাটতি বেশি তারা আগে পায়। কোনো ব্যবহারকারীর কাছে গোয়েনের বয়স উল্লেখ করবে না।
            শুধু JSON উত্তর দাও:
            {"summaryBn":"সংক্ষিপ্ত বাংলা সারাংশ","decisions":[{"uid":"...","deliveryDateBdt":"YYYY-MM-DD","sendHourBdt":9,"reasonBn":"সংক্ষিপ্ত বাংলা কারণ"}]}
        """.trimIndent()
        return@withContext runCatching {
            val jsonText = callRestTeacherWithRetry(apiKey, prompt)
            if (jsonText.isBlank()) throw IOException("Empty tip schedule response")
            val root = JSONObject(jsonText)
            val summary = root.optString("summaryBn").trim()
            val arr = root.optJSONArray("decisions") ?: JSONArray()
            val rawDecisions = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uid = o.optString("uid").trim()
                    val date = o.optString("deliveryDateBdt").trim()
                    val hour = o.optInt("sendHourBdt", 9)
                    val reason = o.optString("reasonBn").trim()
                    if (uid.isNotBlank()) {
                        add(
                            GwenSmartTipScheduler.TipDispatchDecision(
                                uid = uid,
                                deliveryDateBdt = date,
                                sendHourBdt = hour,
                                reasonBn = reason
                            )
                        )
                    }
                }
            }
            GwenSmartTipScheduler.mergeValidatedGeminiDecisions(
                rawDecisions = rawDecisions,
                summaryFromGemini = summary,
                title = title,
                details = details,
                baseDateIso = baseDateIso,
                users = cleanUsers
            )
        }.getOrElse {
            GwenSmartTipScheduler.buildAnalyticsPlan(title, details, baseDateIso, cleanUsers)
        }
    }

    /**
     * লাইভ Gemini API চ্যাট — ব্যর্থ হলে চুপচাপ লোকাল উত্তর দেবে না, বরং প্রকৃত GeminiApiException ছুড়ে দেবে।
     */
    suspend fun sendLiveAdminChat(
        userMessage: String,
        historyMessages: List<GwenAdminChatMessage>,
        systemSnapshotJson: String,
        isOnline: Boolean,
        attachment: ChatAttachment? = null,
        attachments: List<ChatAttachment> = emptyList()
    ): LiveChatResponse = withContext(Dispatchers.IO) {
        if (!isOnline) {
            throw GeminiApiException(
                kind = ErrorKind.OFFLINE,
                message = "ইন্টারনেট সংযোগ নেই (অফলাইন)। নেটওয়ার্ক চালু করে Retry চাপুন।"
            )
        }
        val apiKey = FocusAiService.sanitizeBackupKey(backupKeyProvider())
        if (apiKey.isBlank()) {
            throw GeminiApiException(
                kind = ErrorKind.NO_API_KEY,
                message = "লোকাল Gemini API Key যুক্ত করা নেই। সেটিং থেকে API Key সেভ করুন।"
            )
        }

        val combinedAttachments = buildList {
            if (attachment != null) add(attachment)
            addAll(attachments)
        }.take(MAX_CHAT_ATTACHMENTS)

        val attachmentNote = if (combinedAttachments.isEmpty()) {
            ""
        } else {
            buildString {
                append("\n\nসংযুক্ত অস্থায়ী ফাইল (মোট ${combinedAttachments.size}টি — ডিস্কে সংরক্ষিত নয়):")
                combinedAttachments.forEachIndexed { idx, att ->
                    if (att.textContent.isNotBlank()) {
                        append("\n[${idx + 1}] ${att.fileName}:\n${att.textContent.take(10_000)}")
                    } else {
                        append("\n[${idx + 1}] ${att.fileName} (${att.mimeType})")
                    }
                }
            }
        }

        val actionBlockGuide = """
            স্ট্রাকচার্ড অ্যাকশন নির্দেশনা (ডায়ালগ, নোটিফিকেশন ও রিমাইন্ডারে পূর্ণ তৈরি/দেখা/ডিলিট ক্ষমতা):
            কোনো রিপোর্ট, ডায়ালগ, নোটিফিকেশন বা রিমাইন্ডার তৈরি, দেখা বা ডিলিট করার প্রয়োজন হলে উত্তরের শেষে এই ফরম্যাটে একটি ব্লক দিতে পারেন (ঐচ্ছিক):
            ```focus_actions
            [{"type":"NAVIGATE_SCREEN|READ_REPORT|IDENTIFY_WEAK_FUNNEL|CREATE_DRAFT_TEMPLATE|RUN_GWEN_TRAINING|LIST_DIALOGUES|SAVE_CENTRAL_DIALOGUE|DELETE_DIALOGUE|LIST_NOTIFICATIONS|SAVE_CENTRAL_NOTIFICATION|CREATE_LIVE_NOTIFICATION|DELETE_NOTIFICATION|LIST_REMINDERS|CREATE_REMINDER|DELETE_REMINDER|SAVE_MEMORY_NOTE|UPDATE_CORE_RULE|DELETE_CENTRAL_ITEM|DELETE_USER_DATA","labelBn":"...","targetRoute":"home|prospects|team|school|personal_dashboard|admin_advance|admin_gwen","templateTitle":"...","templateBody":"...","templateKind":"NOTIFICATION|EASTER_EGG","targetId":"...","dueDateBdt":"YYYY-MM-DD","mood":"Normal|Happy|Serious|Encouraging|Playful|Curious|Annoyed|Sulky","situation":"..."}]
            ```
        """.trimIndent()

        val promptWithSnapshot = """
            সিস্টেমের বর্তমান পূর্ণাঙ্গ JSON স্ন্যাপশট (BDT, জেমিনি ও গোয়েন-এর যৌথ অ্যাক্সেস):
            $systemSnapshotJson

            এডমিনের প্রশ্ন / নির্দেশ:
            $userMessage$attachmentNote

            $actionBlockGuide
        """.trimIndent()

        val rawReply = callRestChatWithRetry(
            apiKey = apiKey,
            prompt = promptWithSnapshot,
            historyMessages = historyMessages,
            attachments = combinedAttachments
        )
        if (rawReply.isBlank()) {
            throw GeminiApiException(
                kind = ErrorKind.UNKNOWN,
                message = "Gemini API থেকে কোনো উত্তর পাওয়া যায়নি। Retry করুন।"
            )
        }
        parseLiveChatResponse(rawReply)
    }

    /**
     * ব্যাকওয়ার্ড-কম্প্যাটিবল Flow র‍্যাপার — কোনো নীরব লোকাল ফলব্যাক নেই।
     */
    fun streamAdminChatReply(
        userMessage: String,
        historyMessages: List<GwenAdminChatMessage>,
        systemSnapshotText: String,
        isOnline: Boolean = true,
        attachment: ChatAttachment? = null,
        attachments: List<ChatAttachment> = emptyList()
    ): Flow<LiveChatResponse> = flow {
        emit(
            sendLiveAdminChat(
                userMessage = userMessage,
                historyMessages = historyMessages,
                systemSnapshotJson = systemSnapshotText,
                isOnline = isOnline,
                attachment = attachment,
                attachments = attachments
            )
        )
    }.flowOn(Dispatchers.IO).catch { err ->
        if (err is CancellationException && err !is TimeoutCancellationException) throw err
        Log.e(TAG, "এডমিন লাইভ Gemini চ্যাট ব্যর্থ", err)
        throw err
    }

    private suspend fun callRestTeacherWithRetry(
        apiKey: String,
        prompt: String,
        customSystemInstruction: String = ""
    ): String {
        val systemText = customSystemInstruction.ifBlank {
            "আপনি 'জেমিনি' — গার্ডিয়ান লাইফ ইন্স্যুরেন্সের FOCUS অ্যাপের AI শিক্ষক ও কৌশল নির্ধারক। " +
                "অ্যাসিস্ট্যান্টের নাম বাংলায় 'গোয়েন', ইংরেজিতে 'G.W.E.N'। " +
                "সর্বদা বাংলাদেশ সময় (BDT, UTC+6) অনুযায়ী প্রদত্ত বাস্তব ডাটার ভিত্তিতে স্বাভাবিক বাংলায় শুধু বৈধ JSON আউটপুট দিন।"
        }
        val bodyJson = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("maxOutputTokens", 8192)
            )
        }.toString()
        return executeRestWithRetryAndModelFallback(apiKey, bodyJson)
    }

    private suspend fun callRestChatWithRetry(
        apiKey: String,
        prompt: String,
        historyMessages: List<GwenAdminChatMessage>,
        attachments: List<ChatAttachment>
    ): String {
        val systemText = "আপনি 'জেমিনি' — FOCUS অ্যাপের অ্যাডমিনের সরাসরি AI শিক্ষক ও সিস্টেম বিশ্লেষক। " +
            "বাস্তব JSON স্ন্যাপশট ও সংযুক্ত ফাইলের ভিত্তিতে সম্পূর্ণ সৎ, স্পষ্ট ও স্বাভাবিক বাংলায় উত্তর দিন। " +
            "ডেটায় যা নেই তা কখনোই মনগড়া বানাবেন না।"
        val contentsArray = JSONArray()
        historyMessages.takeLast(8).forEach { msg ->
            if (msg.text.isNotBlank()) {
                val role = if (msg.sender.equals("GEMINI", ignoreCase = true)) "model" else "user"
                contentsArray.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                )
            }
        }
        val userParts = JSONArray().put(JSONObject().put("text", prompt))
        attachments.take(MAX_CHAT_ATTACHMENTS).forEach { attachment ->
            if (attachment.base64Data.isNotBlank() && attachment.mimeType.isNotBlank()) {
                userParts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", attachment.mimeType)
                            .put("data", attachment.base64Data)
                    )
                )
            }
        }
        contentsArray.put(
            JSONObject()
                .put("role", "user")
                .put("parts", userParts)
        )
        val bodyJson = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            put("contents", contentsArray)
        }.toString()
        return executeRestWithRetryAndModelFallback(apiKey, bodyJson)
    }

    private suspend fun executeRestWithRetryAndModelFallback(apiKey: String, bodyJson: String): String {
        if (!geminiCircuitBreaker.allowRequest()) {
            val waitSec = geminiCircuitBreaker.remainingCooldownSeconds().coerceAtLeast(1L)
            throw GeminiApiException(
                kind = ErrorKind.SERVER_BUSY,
                message = "Gemini API সাময়িকভাবে বিরতিতে আছে (সার্কিট ব্রেকার)। ${waitSec} সেকেন্ড পর আবার চেষ্টা করুন।"
            )
        }
        val models = listOf(FocusAiService.PRIMARY_MODEL, FocusAiService.FALLBACK_MODEL)
        var lastException: GeminiApiException? = null

        for (modelId in models) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
            val req = Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .addHeader("x-goog-api-key", apiKey)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            for (attempt in 0..MAX_RETRIES) {
                try {
                    val resultText = withTimeout(REQUEST_TIMEOUT_MS) {
                        httpClient.newCall(req).execute().use { res ->
                            val raw = res.body?.string().orEmpty()
                            if (res.isSuccessful) {
                                val text = FocusAiService.extractRestCandidateText(raw)
                                if (text.isNotBlank()) {
                                    return@use text
                                }
                                throw GeminiApiException(
                                    kind = ErrorKind.UNKNOWN,
                                    httpCode = res.code,
                                    message = "Gemini API সফল হলেও কোনো উত্তর দেয়নি।"
                                )
                            }
                            throw mapHttpError(res.code, raw)
                        }
                    }
                    geminiCircuitBreaker.recordSuccess()
                    return resultText
                } catch (timeout: TimeoutCancellationException) {
                    val ex = GeminiApiException(
                        kind = ErrorKind.TIMEOUT,
                        message = "রিকোয়েস্ট টাইমআউট হয়েছে (৪২ সেকেন্ড)। নেটওয়ার্ক যাচাই করে Retry করুন।"
                    )
                    lastException = ex
                    if (attempt < MAX_RETRIES) {
                        delay(RETRY_DELAYS_MS.getOrElse(attempt) { 2_000L })
                        continue
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (apiEx: GeminiApiException) {
                    lastException = apiEx
                    // ইনভ্যালিড কী বা ৪xx (429 ছাড়া) হলে রিট্রাই না করে সরাসরি ফেরত দেবে
                    if (apiEx.kind == ErrorKind.INVALID_API_KEY) {
                        throw apiEx
                    }
                    val retryable = apiEx.kind == ErrorKind.QUOTA_EXCEEDED ||
                        apiEx.kind == ErrorKind.SERVER_BUSY ||
                        apiEx.kind == ErrorKind.NETWORK
                    if (retryable && attempt < MAX_RETRIES) {
                        delay(RETRY_DELAYS_MS.getOrElse(attempt) { 2_000L })
                        continue
                    }
                    break
                } catch (ioEx: IOException) {
                    lastException = GeminiApiException(
                        kind = ErrorKind.NETWORK,
                        message = "নেটওয়ার্ক ত্রুটি: সার্ভারের সাথে সংযোগ বিচ্ছিন্ন হয়েছে। (${ioEx.localizedMessage ?: "IO Error"})"
                    )
                    if (attempt < MAX_RETRIES) {
                        delay(RETRY_DELAYS_MS.getOrElse(attempt) { 2_000L })
                        continue
                    }
                }
            }
        }
        geminiCircuitBreaker.recordFailure()
        throw lastException ?: GeminiApiException(
            kind = ErrorKind.UNKNOWN,
            message = "Gemini API থেকে উত্তর পাওয়া যায়নি।"
        )
    }

    private fun mapHttpError(code: Int, rawBody: String): GeminiApiException {
        val serverMsg = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val lower = serverMsg.lowercase()
        return when {
            code == 401 || (code == 403 && ("key" in lower || "api" in lower || "invalid" in lower)) ||
                (code == 400 && "api key" in lower) ->
                GeminiApiException(
                    kind = ErrorKind.INVALID_API_KEY,
                    httpCode = code,
                    message = "API Key সঠিক নয় বা অনুমতি নেই (HTTP $code)। সেটিংস থেকে বৈধ Gemini API Key দিন।"
                )
            code == 429 || "quota" in lower || "resource_exhausted" in lower ->
                GeminiApiException(
                    kind = ErrorKind.QUOTA_EXCEEDED,
                    httpCode = code,
                    message = "Gemini API কোটা সীমা শেষ বা রেট-লিমিট (HTTP 429)। কিছুক্ষণ পর Retry করুন।"
                )
            code == 503 || code == 500 || code == 502 || code == 504 ->
                GeminiApiException(
                    kind = ErrorKind.SERVER_BUSY,
                    httpCode = code,
                    message = "Gemini সার্ভার সাময়িকভাবে ব্যস্ত (HTTP $code)। একটু পর Retry করুন।"
                )
            else ->
                GeminiApiException(
                    kind = ErrorKind.UNKNOWN,
                    httpCode = code,
                    message = "Gemini API ত্রুটি (HTTP $code)${if (serverMsg.isNotBlank()) ": ${serverMsg.take(160)}" else ""}"
                )
        }
    }

    companion object {
        private const val TAG = "GwenGeminiTeacher"
        const val MAX_CHAT_ATTACHMENTS = 10
        private const val REQUEST_TIMEOUT_MS = 42_000L
        private const val MAX_RETRIES = 2
        private val RETRY_DELAYS_MS = longArrayOf(1_000L, 2_500L)
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ACTION_BLOCK_REGEX = Regex("```focus_actions\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

        private val geminiCircuitBreaker = ApiCircuitBreaker(failureThreshold = 4, openCooldownMs = 60_000L)

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun parseLiveChatResponse(rawReply: String): LiveChatResponse {
            val match = ACTION_BLOCK_REGEX.find(rawReply)
            val actions = if (match != null) {
                parseActionsJson(match.groupValues[1].trim())
            } else {
                emptyList()
            }
            val cleanedText = ACTION_BLOCK_REGEX.replace(rawReply, "").trim()
            return LiveChatResponse(
                text = cleanedText.ifBlank { rawReply.trim() },
                actions = actions,
                usedLiveApi = true
            )
        }

        fun parseActionsJson(rawJson: String): List<GwenAiAction> {
            return runCatching {
                val arr = JSONArray(rawJson)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val type = o.optString("type").uppercase().trim()
                        if (type !in setOf(
                                "READ_REPORT",
                                "IDENTIFY_WEAK_FUNNEL",
                                "NAVIGATE_SCREEN",
                                "CREATE_DRAFT_TEMPLATE",
                                "RUN_GWEN_TRAINING",
                                "LIST_DIALOGUES",
                                "SAVE_CENTRAL_DIALOGUE",
                                "DELETE_DIALOGUE",
                                "LIST_NOTIFICATIONS",
                                "SAVE_CENTRAL_NOTIFICATION",
                                "CREATE_LIVE_NOTIFICATION",
                                "DELETE_NOTIFICATION",
                                "LIST_REMINDERS",
                                "CREATE_REMINDER",
                                "DELETE_REMINDER",
                                "SAVE_MEMORY_NOTE",
                                "UPDATE_CORE_RULE",
                                "DELETE_CENTRAL_ITEM",
                                "DELETE_USER_DATA"
                            )
                        ) continue
                        val sensitive = type == "UPDATE_CORE_RULE" ||
                            type == "DELETE_USER_DATA"
                        val label = o.optString("labelBn").trim().ifBlank {
                            when (type) {
                                "READ_REPORT" -> "রিপোর্ট দেখুন"
                                "IDENTIFY_WEAK_FUNNEL" -> "দুর্বল ফানেল দেখুন"
                                "NAVIGATE_SCREEN" -> "স্ক্রিনে যান"
                                "CREATE_DRAFT_TEMPLATE" -> "খসড়া টেমপ্লেট তৈরি করুন"
                                "RUN_GWEN_TRAINING" -> "গোয়েনকে ট্রেনিং করান"
                                "LIST_DIALOGUES" -> "সব সংলাপ দেখুন"
                                "SAVE_CENTRAL_DIALOGUE" -> "সংলাপ ব্রেইনে সেভ করুন"
                                "DELETE_DIALOGUE" -> "সংলাপ ডিলিট করুন"
                                "LIST_NOTIFICATIONS" -> "সব নোটিফিকেশন দেখুন"
                                "SAVE_CENTRAL_NOTIFICATION" -> "নোটিফিকেশন টেমপ্লেট সেভ করুন"
                                "CREATE_LIVE_NOTIFICATION" -> "লাইভ নোটিফিকেশন তৈরি করুন"
                                "DELETE_NOTIFICATION" -> "নোটিফিকেশন ডিলিট করুন"
                                "LIST_REMINDERS" -> "সব রিমাইন্ডার দেখুন"
                                "CREATE_REMINDER" -> "রিমাইন্ডার তৈরি করুন"
                                "DELETE_REMINDER" -> "রিমাইন্ডার ডিলিট করুন"
                                "SAVE_MEMORY_NOTE" -> "যৌথ ফাইলে সেভ করুন"
                                "UPDATE_CORE_RULE" -> "মূল নিয়ম পরিবর্তন (নিশ্চিতকরণ)"
                                "DELETE_CENTRAL_ITEM" -> "আইটেম ডিলিট করুন"
                                "DELETE_USER_DATA" -> "ইউজার ডেটা ডিলিট (নিশ্চিতকরণ)"
                                else -> type
                            }
                        }
                        add(
                            GwenAiAction(
                                type = type,
                                labelBn = label,
                                payloadJson = o.toString(),
                                targetRoute = o.optString("targetRoute").trim(),
                                templateTitle = o.optString("templateTitle").trim(),
                                templateBody = o.optString("templateBody").trim(),
                                templateKind = o.optString("templateKind", "NOTIFICATION").uppercase(),
                                requiresAdminConfirmation = sensitive
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        /**
         * এডমিন চ্যাটের জন্য রিয়েল-টাইম সিস্টেম স্ন্যাপশট টেক্সট তৈরি করে।
         */
        fun buildHonestSystemSnapshot(
            systemState: GwenSystemState,
            analytics: List<GwenUserAnalytics>,
            feedback: List<GwenFeedbackEntry>,
            auditLogs: List<GwenAuditLog>
        ): String {
            val wrongCount = feedback.count { it.verdict.equals("WRONG", ignoreCase = true) }
            val rightCount = feedback.count { it.verdict.equals("CORRECT", ignoreCase = true) }
            val ageText = GwenAvatarProgressionPolicy.formatGwenAgeBn(systemState.startedAtMs, systemState.ageMonths)
            val recentLogs = auditLogs.take(8).joinToString("\n") { l ->
                "• [${l.dateBdt} ${l.timeBdt}] (${l.actor}): ${l.what} — ${l.why} [সংখ্যা: ${l.count}]"
            }.ifBlank { "কোনো সাম্প্রতিক অডিট লগ নেই।" }

            val topWeak = analytics.sortedBy { it.overallSuccessPct }.take(3).joinToString("; ") { u ->
                "${u.userName} (সফলতা ${u.overallSuccessPct.toInt()}%, ফলোআপ ${u.followUpRatePct.toInt()}%)"
            }.ifBlank { "এখনো ইউজার ডাটা নেই" }

            return """
                - গোয়েন লেভেল: ${systemState.level} | বয়স: $ageText | IQ: ${"%.1f".format(systemState.iqScore)} / ${GwenIqEvaluator.MAX_IQ.toInt()} | সফলতার হার: ${"%.1f".format(systemState.successRatePct)}%
                - মোট ট্র্যাকড ইউজার: ${analytics.size} | ১+ মাস বয়সী ইউজার: ${systemState.usersOver1MonthCount}
                - শেষ ট্রেনিং রান: ${systemState.lastRunDateBdt.ifBlank { "হয়নি" }} (${systemState.lastRunTimeBdt.ifBlank { "--" }})
                - আজকের কোটা: ${systemState.dailyCallCount} / নিরাপদ টার্গেট ${systemState.safeDailyTarget}
                - এডমিন ফিডব্যাক: সঠিক $rightCount টি, ভুল $wrongCount টি
                - অগ্রাধিকার সহায়তা প্রয়োজন: $topWeak
                - সক্রিয় রুলস: ${systemState.activeRulesSummary.ifBlank { "ডিফল্ট গার্ডিয়ান ফলোআপ নীতি" }}
                - সাম্প্রতিক কাজের লগ:
                $recentLogs
            """.trimIndent()
        }

        /**
         * কেবল অ্যাডমিন স্পষ্টভাবে আলাদা ঐচ্ছিক "লোকাল বিশ্লেষক" বাটনে ক্লিক করলে এই ফাংশন ব্যবহৃত হবে।
         */
        fun buildLocalTeacherBatch(
            systemState: GwenSystemState,
            userAnalytics: List<GwenUserAnalytics>,
            recentFeedback: List<GwenFeedbackEntry>,
            todayIsoBdt: String = BangladeshTime.todayIso()
        ): TeacherBatchResult {
            val teamMetrics = GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(userAnalytics)
            val avgFollowUp = teamMetrics.avgFollowUpPct
            val avgReading = teamMetrics.avgReadingPct
            val avgAttendance = teamMetrics.avgAttendancePct
            val avgSuccess = teamMetrics.avgSuccessPct
            val rightFeedback = recentFeedback.count { it.verdict.equals("CORRECT", ignoreCase = true) }
            val wrongFeedback = recentFeedback.count { it.verdict.equals("WRONG", ignoreCase = true) }

            val weakestMetric = listOf(
                "FOLLOWUP" to avgFollowUp,
                "READING" to avgReading,
                "ATTENDANCE" to avgAttendance
            ).minByOrNull { it.second }?.first ?: "FOLLOWUP"

            val weakestLabelBn = when (weakestMetric) {
                "READING" -> "বই পড়া ও জ্ঞান চর্চা (${BangladeshTime.toBengaliDigits(avgReading.toInt().toString())}%)"
                "ATTENDANCE" -> "নিয়মিত চেক-ইন ও ফিল্ড উপস্থিতি (${BangladeshTime.toBengaliDigits(avgAttendance.toInt().toString())}%)"
                else -> "সময়মতো প্রস্পেক্ট ফলোআপ (${BangladeshTime.toBengaliDigits(avgFollowUp.toInt().toString())}%)"
            }

            val ruleSummaryBn = "প্রাথমিক অগ্রাধিকার: $weakestLabelBn। " +
                "প্রতিদিন সকাল ৮:০০–১১:০০ BDT-তে চেক-ইন, বকেয়া ফলোআপ কল ও নতুন প্রস্পেক্ট যুক্ত করার উপর গুরুত্ব দেওয়া হচ্ছে।"

            val trainingSummaryBn = "[$todayIsoBdt] ঐচ্ছিক লোকাল শিক্ষক সম্পন্ন • " +
                "ট্র্যাকড: ${BangladeshTime.toBengaliDigits(userAnalytics.size.toString())}জন | " +
                "ফলোআপ: ${BangladeshTime.toBengaliDigits(avgFollowUp.toInt().toString())}% | " +
                "পড়া: ${BangladeshTime.toBengaliDigits(avgReading.toInt().toString())}% | " +
                "উপস্থিতি: ${BangladeshTime.toBengaliDigits(avgAttendance.toInt().toString())}% | " +
                "ফিডব্যাক: সঠিক $rightFeedback / ভুল $wrongFeedback।"

            val templates = listOf(
                GwenTemplate(
                    docId = "local_${todayIsoBdt}_n1",
                    id = "local_${todayIsoBdt}_n1",
                    kind = "NOTIFICATION",
                    minLevel = 1L,
                    maxLevel = 4L,
                    targetGender = "ALL",
                    triggerType = "CHECKIN_PUSH",
                    timeSlotBdt = "MORNING",
                    title = "সকালের ফিল্ড প্রস্তুতি",
                    body = "{name}, শুভ সকাল! আজকের ফিল্ড কাজ ও গার্ডিয়ান লাইফ প্রস্পেক্টিং শুরু করতে এখনই চেক-ইন দিন।",
                    targetRoute = "home",
                    createdDateBdt = todayIsoBdt,
                    isActive = true,
                    isVerified = false
                ),
                GwenTemplate(
                    docId = "local_${todayIsoBdt}_n2",
                    id = "local_${todayIsoBdt}_n2",
                    kind = "NOTIFICATION",
                    minLevel = 1L,
                    maxLevel = 4L,
                    targetGender = "ALL",
                    triggerType = "FOLLOWUP_DUE",
                    timeSlotBdt = "AFTERNOON",
                    title = "বকেয়া ফলোআপ তাগিদ",
                    body = "{name}, আপনার বকেয়া ফলোআপগুলো আজ কল দিয়ে সেরে ফেলুন—নিয়মিত ফলোআপ থেকেই পলিসি আসে।",
                    targetRoute = "prospects",
                    createdDateBdt = todayIsoBdt,
                    isActive = true,
                    isVerified = false
                ),
                GwenTemplate(
                    docId = "local_${todayIsoBdt}_e1",
                    id = "local_${todayIsoBdt}_e1",
                    kind = "EASTER_EGG",
                    minLevel = 1L,
                    maxLevel = 4L,
                    targetGender = "ALL",
                    triggerType = "EASTER",
                    timeSlotBdt = "ANY",
                    title = "গোয়েনের পরামর্শ",
                    body = "{name}, গার্ডিয়ান লাইফের প্রতিটি সৎ আলোচনা একটি পরিবারের নিরাপত্তা তৈরি করে—আজকের প্রথম ফলোআপ দিয়েই এগিয়ে যান!",
                    targetRoute = "home",
                    easterStage = 1L,
                    createdDateBdt = todayIsoBdt,
                    isActive = true,
                    isVerified = false
                )
            )

            return TeacherBatchResult(
                iqDelta = 0.0, // সক্ষমতা-ভিত্তিক IQ মূল্যায়ন আলাদা ইঞ্জিন থেকে নির্ধারিত হবে
                ruleSummaryBn = ruleSummaryBn,
                trainingSummaryBn = trainingSummaryBn,
                templates = templates,
                hit429 = false,
                usedLiveApi = false
            )
        }

        /**
         * কেবল অ্যাডমিন আলাদা "লোকাল বিশ্লেষকের উত্তর দেখুন" বাটনে ক্লিক করলে ব্যবহৃত হয়।
         */
        fun buildLocalAdminChatReply(
            userMessage: String,
            systemSnapshotText: String,
            historyMessages: List<GwenAdminChatMessage> = emptyList()
        ): String {
            val cleanLines = systemSnapshotText.lines().map { it.trim() }.filter { it.isNotBlank() }
            return buildString {
                appendLine("লোকাল ঐচ্ছিক বিশ্লেষণ (লাইভ Gemini API নয়):")
                appendLine()
                appendLine("আপনার প্রশ্ন: $userMessage")
                appendLine()
                appendLine("সংগৃহীত বর্তমান বাস্তব অবস্থা:")
                cleanLines.take(10).forEach { appendLine("• ${it.take(200)}") }
                appendLine()
                appendLine("পরামর্শ: লাইভ বিশ্লেষণের জন্য বৈধ Gemini API Key ও ইন্টারনেট সংযোগ দিয়ে Retry করুন।")
            }.trim()
        }

        fun parseTeacherBatchResult(
            jsonText: String,
            todayIsoBdt: String,
            hit429: Boolean
        ): TeacherBatchResult {
            val root = JSONObject(jsonText)
            val iqDelta = root.optDouble("iqDelta", 0.0)
            val ruleSummary = root.optString("ruleSummaryBn").trim()
            val trainingSummary = root.optString("trainingSummaryBn").trim()
            val arr = root.optJSONArray("templates") ?: JSONArray()
            val templates = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val body = obj.optString("body").trim()
                    if (body.isBlank()) continue
                    val kind = obj.optString("kind", "NOTIFICATION").uppercase().let {
                        if (it == "EASTER_EGG") "EASTER_EGG" else "NOTIFICATION"
                    }
                    val minLvl = obj.optInt("minLevel", 1).coerceIn(1, 4).toLong()
                    val maxLvl = obj.optInt("maxLevel", 4).coerceIn(minLvl.toInt(), 4).toLong()
                    val gender = obj.optString("targetGender", "ALL").uppercase().let {
                        if (it in setOf("ALL", "MALE", "FEMALE")) it else "ALL"
                    }
                    val slot = obj.optString("timeSlotBdt", "ANY").uppercase().let {
                        if (it in setOf("MORNING", "AFTERNOON", "EVENING", "ANY")) it else "ANY"
                    }
                    val route = obj.optString("targetRoute", "home").let {
                        if (it in setOf("home", "prospects", "school", "personal_dashboard")) it else "home"
                    }
                    val titleSafe = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(
                        obj.optString("title", "গোয়েন").ifBlank { "গোয়েন" }
                    )
                    val bodySafe = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(body)
                    val tplId = "gemini_${todayIsoBdt}_${kind.lowercase()}_${i + 1}"
                    add(
                        GwenTemplate(
                            docId = tplId,
                            id = tplId,
                            kind = kind,
                            minLevel = minLvl,
                            maxLevel = maxLvl,
                            targetGender = gender,
                            triggerType = obj.optString("triggerType", "FOLLOWUP_DUE").ifBlank { "FOLLOWUP_DUE" },
                            timeSlotBdt = slot,
                            title = titleSafe,
                            body = bodySafe,
                            targetRoute = route,
                            easterStage = obj.optInt("easterStage", if (kind == "EASTER_EGG") 1 else 0).toLong(),
                            createdDateBdt = todayIsoBdt,
                            isActive = true,
                            isVerified = false
                        )
                    )
                }
            }
            val lexArr = root.optJSONArray("lexicon") ?: JSONArray()
            val lexiconEntries = buildList {
                for (i in 0 until lexArr.length()) {
                    val o = lexArr.optJSONObject(i) ?: continue
                    val word = o.optString("word").trim()
                    val meaning = o.optString("meaningBn").trim()
                    if (word.isBlank() || meaning.isBlank()) continue
                    val ctx = o.optString("contextTag", "GENERAL").uppercase().ifBlank { "GENERAL" }
                    val hash = GwenDedupHasher.canonicalLexiconHash(word, ctx)
                    add(
                        GwenLexiconEntry(
                            id = "lex_${hash.take(12)}",
                            word = word,
                            meaningBn = meaning,
                            usageExampleBn = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("usageExampleBn").trim()),
                            contextTag = ctx,
                            taughtByGemini = true,
                            createdAtBdt = "$todayIsoBdt ${BangladeshTime.formatNowTimeBn()}",
                            contentHash = hash
                        )
                    )
                }
            }
            val tapPhrases = parseTapPhrasesJson(root.optJSONArray("hologramLines"), todayIsoBdt)
            return TeacherBatchResult(
                iqDelta = iqDelta,
                ruleSummaryBn = ruleSummary,
                trainingSummaryBn = trainingSummary,
                templates = templates,
                hit429 = hit429,
                lexiconEntries = lexiconEntries,
                tapPhrases = tapPhrases
            )
        }

        fun extractJsonObjectString(raw: String): String {
            var trimmed = raw.trim()
            if (trimmed.startsWith("```")) {
                trimmed = trimmed
                    .removePrefix("```json")
                    .removePrefix("```JSON")
                    .removePrefix("```gwen_brain")
                    .removePrefix("```")
                    .trim()
                if (trimmed.endsWith("```")) {
                    trimmed = trimmed.removeSuffix("```").trim()
                }
            }
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
        }

        private fun readAllowedSituations(arr: JSONArray?, mood: String, primarySit: String): List<String> {
            val raw = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotBlank()) add(s.uppercase())
                    }
                }
            }
            return if (raw.isNotEmpty()) {
                GwenMoodAndDedupRules.sanitizeAllowedSituations(raw, primarySit)
            } else {
                GwenMoodAndDedupRules.defaultAllowedSituationsForMood(mood, primarySit)
            }
        }

        fun parseBrainPayloadJson(rawJson: String, todayIsoBdt: String = BangladeshTime.todayIso()): GwenBrainPayload {
            val cleanJson = extractJsonObjectString(rawJson)
            val root = runCatching { JSONObject(cleanJson) }.getOrNull()
                ?: throw GeminiApiException(
                    kind = ErrorKind.UNKNOWN,
                    message = "Gemini API-এর JSON উত্তর পার্স করা যায়নি।"
                )

            val seenWords = mutableSetOf<String>()
            val newWords = buildList {
                val arr = root.optJSONArray("new_words") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val word = o.optString("word").trim()
                    if (word.isBlank()) continue
                    val usage = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("usage").trim())
                    val mood = GwenLocalBrainStore.normalizeMoodName(o.optString("mood", "ANY"), "ANY")
                    if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$word $usage", mood)) continue
                    val key = GwenMoodAndDedupRules.normalizeStrict(word)
                    if (!seenWords.add(key)) continue
                    val allowed = readAllowedSituations(o.optJSONArray("allowedSituations"), mood, "GENERAL")
                    add(
                        GwenBrainWord(
                            id = "",
                            word = word,
                            usage = usage,
                            mood = mood,
                            allowedSituations = allowed,
                            addedDateBdt = todayIsoBdt
                        )
                    )
                }
            }

            val seenGrammar = mutableSetOf<String>()
            val grammarPatterns = buildList {
                val arr = root.optJSONArray("grammar_patterns") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val template = o.optString("template").trim()
                    val example = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("exampleBn").trim())
                    if (template.isBlank() && example.isBlank()) continue
                    val mood = GwenLocalBrainStore.normalizeMoodName(o.optString("mood", "ANY"), "ANY")
                    if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$template $example", mood)) continue
                    val key = "${GwenMoodAndDedupRules.normalizeStrict(template)}|${GwenMoodAndDedupRules.normalizeStrict(example)}"
                    if (!seenGrammar.add(key)) continue
                    val allowed = readAllowedSituations(o.optJSONArray("allowedSituations"), mood, "GENERAL")
                    add(
                        GwenBrainGrammarPattern(
                            id = "",
                            template = template.ifBlank { example },
                            exampleBn = example,
                            mood = mood,
                            allowedSituations = allowed,
                            addedDateBdt = todayIsoBdt
                        )
                    )
                }
            }

            val seenDialogues = mutableSetOf<String>()
            val dialogues = buildList {
                val arr = root.optJSONArray("dialogues") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("textBn").trim())
                    if (text.isBlank()) continue
                    val mood = GwenLocalBrainStore.normalizeMoodName(o.optString("mood", "NORMAL"), "NORMAL")
                    val situation = o.optString("situation", "GENERAL").uppercase().trim().ifBlank { "GENERAL" }
                    if (!GwenMoodAndDedupRules.isSafeForDeclaredMood(text, mood)) continue
                    if (GwenMoodAndDedupRules.isPraiseOnlyPhrase(text) && situation !in GwenMoodAndDedupRules.COMPLETION_SITUATIONS) continue
                    val key = "$situation|${GwenMoodAndDedupRules.normalizeStrict(text)}"
                    if (!seenDialogues.add(key)) continue
                    val allowed = readAllowedSituations(o.optJSONArray("allowedSituations"), mood, situation)
                    val reusable = o.optBoolean("reusable", false)
                    val targetRoute = o.optString("targetRoute").trim()
                    val targetId = o.optString("targetId").trim().ifBlank { o.optString("prospectId").trim() }
                    add(
                        GwenBrainDialogue(
                            id = "",
                            textBn = text,
                            mood = mood,
                            situation = situation,
                            allowedSituations = allowed,
                            reusable = reusable,
                            addedDateBdt = todayIsoBdt,
                            targetRoute = targetRoute,
                            targetId = targetId
                        )
                    )
                }
            }

            val seenNotifs = mutableSetOf<String>()
            val notifications = buildList {
                val arr = root.optJSONArray("notifications") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("title").trim())
                    val body = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("body").trim())
                    if (title.isBlank() && body.isBlank()) continue
                    val situation = o.optString("situation", "FOLLOWUP_DUE").uppercase().trim().ifBlank { "FOLLOWUP_DUE" }
                    val mood = GwenLocalBrainStore.normalizeMoodName(o.optString("mood", "SERIOUS"), "SERIOUS")
                    if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$title $body", mood)) continue
                    val key = "${GwenMoodAndDedupRules.normalizeStrict(title)}|${GwenMoodAndDedupRules.normalizeStrict(body)}"
                    if (!seenNotifs.add(key)) continue
                    val allowed = readAllowedSituations(o.optJSONArray("allowedSituations"), mood, situation)
                    add(
                        GwenBrainNotification(
                            id = "",
                            title = title.ifBlank { "গোয়েন" },
                            body = body,
                            situation = situation,
                            allowedSituations = allowed,
                            mood = mood,
                            addedDateBdt = todayIsoBdt
                        )
                    )
                }
            }

            val seenRules = mutableSetOf<String>()
            val behaviorRules = buildList {
                val arr = root.optJSONArray("behavior_rules") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val reaction = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("reactionBn").trim())
                    if (reaction.isBlank()) continue
                    val situation = o.optString("situation", "GENERAL").uppercase().trim().ifBlank { "GENERAL" }
                    val mood = GwenLocalBrainStore.normalizeMoodName(o.optString("mood", "NORMAL"), "NORMAL")
                    val key = "$situation|${GwenMoodAndDedupRules.normalizeStrict(reaction)}"
                    if (!seenRules.add(key)) continue
                    val allowed = readAllowedSituations(o.optJSONArray("allowedSituations"), mood, situation)
                    add(
                        GwenBrainBehaviorRule(
                            id = "",
                            situation = situation,
                            reactionBn = reaction,
                            mood = mood,
                            allowedSituations = allowed,
                            addedDateBdt = todayIsoBdt
                        )
                    )
                }
            }

            return GwenBrainPayload(
                newWords = newWords,
                grammarPatterns = grammarPatterns,
                dialogues = dialogues,
                notifications = notifications,
                behaviorRules = behaviorRules,
                rawSummaryBn = root.optString("trainingSummaryBn").trim()
            )
        }

        fun parseTapPhrasesJson(arr: JSONArray?, todayIsoBdt: String): List<GwenTapPhrase> {
            if (arr == null) return emptyList()
            val validMoods = setOf(
                "ANY", "HAPPY", "ENCOURAGING", "SERIOUS", "ANGRY", "NORMAL", "THINKING",
                "CURIOUS", "PLAYFUL", "ANNOYED", "SULKY", "PROUD"
            )
            val validSlots = setOf("ANY", "MORNING", "AFTERNOON", "EVENING")
            val seen = mutableSetOf<String>()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("textBn").trim())
                    if (text.isBlank()) continue
                    val mood = o.optString("mood", "ANY").uppercase().let { if (it in validMoods) it else "ANY" }
                    if (!GwenMoodAndDedupRules.isSafeForDeclaredMood(text, mood)) continue
                    val route = o.optString("routeTag", "all").lowercase().ifBlank { "all" }
                    val slot = o.optString("timeSlotBdt", "ANY").uppercase().let { if (it in validSlots) it else "ANY" }
                    val hash = GwenDedupHasher.canonicalTapPhraseHash(text, mood, route)
                    if (!seen.add(hash)) continue
                    add(
                        GwenTapPhrase(
                            id = "tap_${hash.take(12)}",
                            textBn = text,
                            mood = mood,
                            routeTag = route,
                            timeSlotBdt = slot,
                            taughtByGemini = true,
                            createdAtBdt = "$todayIsoBdt ${BangladeshTime.formatNowTimeBn()}",
                            contentHash = hash
                        )
                    )
                }
            }
        }
    }
}
