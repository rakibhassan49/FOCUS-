package com.example

import com.example.data.model.GwenSystemState
import com.example.data.model.GwenUserAnalytics
import com.example.data.remote.FocusAiService
import com.example.data.remote.GwenGeminiTeacherService
import com.example.data.remote.NewsArticle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ফায়ারবেস ছাড়াই ১০০% লোকাল অন-ডিভাইস ইঞ্জিন ও ঐচ্ছিক এডমিন REST কী যাচাইয়ের ইউনিট টেস্ট।
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FocusAiServiceTest {

    @Test
    fun sanitizeBackupKey_ignoresPlaceholdersAndWhitespace() {
        assertEquals("", FocusAiService.sanitizeBackupKey(""))
        assertEquals("", FocusAiService.sanitizeBackupKey("   "))
        assertEquals("", FocusAiService.sanitizeBackupKey("YOUR_GEMINI_API_KEY_HERE"))
        assertEquals("AIzaSample123", FocusAiService.sanitizeBackupKey("  AIzaSample123  "))
    }

    @Test
    fun modelConstants_useFreeSparkModelsOnly() {
        assertEquals("gemini-4-hydrogen", FocusAiService.PRIMARY_MODEL)
        assertEquals("gemini-3.5-flash-lite", FocusAiService.FALLBACK_MODEL)
    }

    @Test
    fun extractRestCandidateText_parsesValidResponse() {
        val raw = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {"text": "আজকের "},
                      {"text": "বিজনেস রিপোর্ট"}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals("আজকের বিজনেস রিপোর্ট", FocusAiService.extractRestCandidateText(raw))
    }

    @Test
    fun mergeEnrichedNews_updatesSummaryAndCategoryWithoutBreakingBengaliTitle() {
        val orig = listOf(
            NewsArticle(
                title = "Guardian Life launches digital service",
                link = "https://example.com/1",
                sourceName = "Financial Express",
                publishedAt = "18 Dec 2026",
                summary = "Short summary.",
                isGuardianRelated = true
            )
        )
        val innerJson = """{"articles":[{"index":0,"titleBn":"গার্ডিয়ান লাইফের নতুন ডিজিটাল বীমা সেবা","summaryBn":"গার্ডিয়ান লাইফ ইন্স্যুরেন্স গ্রাহকদের জন্য নতুন ডিজিটাল সেবা চালু করেছে। এতে দ্রুত ক্লেইম নিষ্পত্তি সম্ভব হবে। প্রিমিয়াম জমা দেওয়াও সহজ হয়েছে।","categoryBn":"গার্ডিয়ান লাইফ"}]}"""
        val result = FocusAiService.mergeEnrichedNews(orig, innerJson)
        assertEquals(1, result.size)
        assertEquals("গার্ডিয়ান লাইফের নতুন ডিজিটাল বীমা সেবা", result[0].title)
        assertEquals("গার্ডিয়ান লাইফ", result[0].categoryLabel)
        assertTrue(result[0].summary.contains("ডিজিটাল সেবা"))
    }

    @Test
    fun generateBusinessReportStream_fallsBackToBackupRestKeyWhenFirebaseUnavailableInTest() = runTest {
        val seenUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                seenUrls += req.url.toString()
                val raw = """{"candidates":[{"content":{"parts":[{"text":"ব্যাকআপ রিপোর্ট প্রস্তুত"}]}}]}"""
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(raw.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val service = FocusAiService(
            backupKeyProvider = { "AIzaBackupTestKey" },
            httpClient = client
        )

        val chunks = service.generateBusinessReportStream("মোট প্রস্পেক্ট: ৫").toList()
        assertEquals(listOf("ব্যাকআপ রিপোর্ট প্রস্তুত"), chunks)
        assertTrue(seenUrls.single().contains("generativelanguage.googleapis.com"))
    }

    @Test
    fun generateBusinessReportStream_runsLocallyOnDeviceWithoutFirebaseOrApiKey() = runTest {
        val service = FocusAiService(backupKeyProvider = { "" })
        val chunks = service.generateBusinessReportStream("মোট প্রস্পেক্ট: ১২, বকেয়া ফলোআপ: ৩").toList()
        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.last().contains("১২") || chunks.last().contains("রিপোর্ট"))
    }

    @Test
    fun gwenTeacherService_runsDailyTrainingAndAdminChatLocallyWithoutFirebase() = runTest {
        val teacher = GwenGeminiTeacherService(backupKeyProvider = { "" })
        val analytics = listOf(
            GwenUserAnalytics(
                uid = "u1",
                userName = "রাফি",
                gender = "MALE",
                followUpRatePct = 65.0,
                readingConsistencyPct = 70.0,
                attendanceRatePct = 80.0,
                overallSuccessPct = 72.0,
                notifSentCount = 5L,
                notifReactedCount = 3L
            )
        )
        var threwNoKey = false
        try {
            teacher.runDailyTeacherAnalysis(
                systemState = GwenSystemState(level = 1L, iqScore = 10.0),
                userAnalytics = analytics,
                recentFeedback = emptyList(),
                todayIsoBdt = "2026-12-18",
                allowLocalFallback = false
            )
        } catch (ex: GwenGeminiTeacherService.GeminiApiException) {
            threwNoKey = ex.kind == GwenGeminiTeacherService.ErrorKind.NO_API_KEY
        }
        assertTrue(threwNoKey)

        val batch = teacher.runDailyTeacherAnalysis(
            systemState = GwenSystemState(level = 1L, iqScore = 10.0),
            userAnalytics = analytics,
            recentFeedback = emptyList(),
            todayIsoBdt = "2026-12-18",
            allowLocalFallback = true
        )
        assertFalse(batch.hit429)
        assertFalse(batch.usedLiveApi)
        assertEquals(0.0, batch.iqDelta, 0.0001)
        assertTrue(batch.templates.size >= 3)
        assertTrue(batch.ruleSummaryBn.isNotBlank())
        assertTrue(batch.trainingSummaryBn.isNotBlank())

        val snapshot = GwenGeminiTeacherService.buildHonestSystemSnapshot(
            systemState = GwenSystemState(level = 1L, iqScore = 12.0),
            analytics = analytics,
            feedback = emptyList(),
            auditLogs = emptyList()
        )
        val finalReply = GwenGeminiTeacherService.buildLocalAdminChatReply(
            userMessage = "গোয়েনের আজকের অবস্থা কী?",
            systemSnapshotText = snapshot
        )
        assertTrue(finalReply.contains("গোয়েন") || finalReply.contains("গোয়েন"))
        assertTrue(finalReply.contains("Gemini API নয়"))
    }

    @Test
    fun focusAiSnapshot_redactsSecretsAndApiKeys() {
        val secretSample = "AIzaSyFakeKey1234567890ABCDEFGH"
        val json = com.example.domain.gwen.FocusAiStateSnapshotEngine.getFullAppStateForAI(
            input = com.example.domain.gwen.FocusAiStateSnapshotEngine.SnapshotInput(
                activeRoute = "admin_gwen",
                pageContext = "admin_gwen",
                isOnline = true,
                isAdmin = true,
                hologramEnabled = true,
                liteModeActive = false,
                gwenMoodLabel = "স্বাভাবিক",
                user = null,
                appSettings = com.example.data.model.AppSettings(),
                todayAttendance = null,
                prospects = emptyList(),
                activityLogs = emptyList(),
                gwenState = GwenSystemState(),
                templates = emptyList(),
                allAnalytics = emptyList(),
                feedback = emptyList(),
                auditLogs = emptyList(),
                recentErrors = listOf("Failed with key $secretSample Bearer secretToken999")
            ),
            forceRefresh = true
        )
        assertFalse(json.contains(secretSample))
        assertFalse(json.contains("secretToken999"))
        assertTrue(json.contains("REDACTED"))
        assertTrue(json.contains("cycleStartBdt"))
        assertTrue(json.contains("cycleEndBdt"))
    }

    @Test
    fun parseLiveChatResponse_extractsActionsAndFlagsSensitiveOnes() {
        val parsed = GwenGeminiTeacherService.parseLiveChatResponse(
            """
            আজকের রিপোর্ট প্রস্তুত।
            ```focus_actions
            [{"type":"UPDATE_CORE_RULE","labelBn":"মূল নিয়ম পরিবর্তন"},{"type":"NAVIGATE_SCREEN","labelBn":"হোমে যান","targetRoute":"home"}]
            ```
            """.trimIndent()
        )
        assertFalse(parsed.text.contains("focus_actions"))
        assertEquals(2, parsed.actions.size)
        assertTrue(parsed.actions[0].requiresAdminConfirmation)
        assertFalse(parsed.actions[1].requiresAdminConfirmation)
    }

    @Test
    fun focusAiSnapshot_includesAllMenusAndUiBoundsFromRegistry() {
        val reg = com.example.domain.gwen.AppStateRegistry
        reg.clearAllForTest()
        reg.registerBound(
            id = "bottom_nav_home",
            rect = androidx.compose.ui.geometry.Rect(10f, 1800f, 200f, 1920f),
            route = "home",
            label = "হোম"
        )
        reg.putSectionSummary("school", mapOf("tips" to "4"))
        val json = com.example.domain.gwen.FocusAiStateSnapshotEngine.getFullAppStateForAI(
            input = com.example.domain.gwen.FocusAiStateSnapshotEngine.SnapshotInput(
                activeRoute = "home",
                pageContext = "home",
                isOnline = true,
                isAdmin = true,
                hologramEnabled = true,
                liteModeActive = false,
                gwenMoodLabel = "স্বাভাবিক",
                user = null,
                appSettings = com.example.data.model.AppSettings(),
                todayAttendance = null,
                prospects = emptyList(),
                activityLogs = emptyList(),
                gwenState = GwenSystemState(),
                templates = emptyList(),
                allAnalytics = emptyList(),
                feedback = emptyList(),
                auditLogs = emptyList()
            ),
            forceRefresh = true
        )
        assertTrue(json.contains("\"allMenus\""))
        assertTrue(json.contains("\"bottom_nav_home\""))
        assertTrue(json.contains("\"readOnlyMode\":false"))
        assertTrue(json.contains("\"fullAccessEnabled\":true"))
        assertTrue(json.contains("\"policy_search\""))
        assertTrue(json.contains("\"inventory\""))
        reg.clearAllForTest()
    }

    @Test
    fun iqFormattingAndObserverPrivacySanitizer_workAccurately() {
        assertEquals("০০", com.example.domain.gwen.GwenAvatarProgressionPolicy.formatIqForUserBn(0.23))
        assertEquals("০৫", com.example.domain.gwen.GwenAvatarProgressionPolicy.formatIqForUserBn(5.89))
        assertEquals("০.২৩", com.example.domain.gwen.GwenAvatarProgressionPolicy.formatIqAdminDecimalBn(0.23))
        assertEquals("IQ ০০", com.example.domain.gwen.GwenAvatarProgressionPolicy.formatIqBadgeTextBn(0.23))
        val sanitized = com.example.domain.gwen.AppActivityObserver.sanitizePrivacy(
            "Call failed for 01712345678 email test@example.com"
        )
        assertFalse(sanitized.contains("01712345678"))
        assertFalse(sanitized.contains("test@example.com"))
    }

    @Test
    fun lexiconAndManagedFiles_supportDedupAndParallelGeminiGwenAccess() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = com.example.domain.gwen.GwenLexiconAndFileStore.getInstance(ctx)
        val e1 = store.upsertLexiconEntry("ফলোআপ", "গ্রাহকের সাথে পুনঃযোগাযোগ", "আজ ফলোআপ করুন", "FOLLOWUP")
        val e2 = store.upsertLexiconEntry("ফলোআপ!", "গ্রাহকের সাথে পুনঃযোগাযোগ", "আজ ফলোআপ করুন", "followup")
        assertEquals(e1?.id, e2?.id)

        val (created, changed1) = store.writeManagedFile("strategy.txt", "প্রথম কৌশল", actor = "GEMINI")
        assertTrue(changed1)
        val (_, changedDup) = store.writeManagedFile("strategy.txt", "প্রথম কৌশল", actor = "GWEN")
        assertFalse(changedDup)
        val (editedByGwen, changed2) = store.writeManagedFile("strategy.txt", "গোয়েন আপডেট", actor = "GWEN", existingId = created.id)
        assertTrue(changed2)
        assertEquals("GWEN", editedByGwen.lastEditor)
        assertEquals(2, editedByGwen.version)
        store.deleteManagedFile(created.id)
    }

    @Test
    fun parseTapPhrasesJson_sanitizesAgeAndDeduplicates() {
        val arr = org.json.JSONArray(
            """
            [
              {"textBn":"{name}, আজ {due}টি ফলোআপ বাকি! আমি (৭ বছর) সাথে আছি।","mood":"ENCOURAGING","routeTag":"home","timeSlotBdt":"MORNING"},
              {"textBn":"{name}, আজ {due}টি ফলোআপ বাকি! আমি সাথে আছি।","mood":"ENCOURAGING","routeTag":"home","timeSlotBdt":"MORNING"}
            ]
            """.trimIndent()
        )
        val parsed = GwenGeminiTeacherService.parseTapPhrasesJson(arr, "2026-12-19")
        assertEquals(1, parsed.size)
        assertFalse(parsed[0].textBn.contains("৭ বছর"))
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = com.example.domain.gwen.GwenLexiconAndFileStore.getInstance(ctx)
        val added = store.upsertTapPhraseBatch(parsed)
        assertEquals(1, added)
        assertEquals(0, store.upsertTapPhraseBatch(parsed))
    }

    @Test
    fun buildMoodPortraitBitmap_renders256pxPortraitForEachMood() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val moods = com.example.domain.gwen.GwenMoodEngine.GwenMood.values()
        moods.forEach { mood ->
            val bmp = com.example.domain.notifications.FocusNotificationHelper.buildMoodPortraitBitmap(ctx, mood)
            assertTrue("Portrait bitmap should be non-null for $mood", bmp != null)
            assertEquals(256, bmp!!.width)
            assertEquals(256, bmp.height)
        }
        val angryColor = com.example.domain.gwen.GwenMoodEngine.moodAccentColorArgb(
            com.example.domain.gwen.GwenMoodEngine.GwenMood.ANGRY
        )
        val happyColor = com.example.domain.gwen.GwenMoodEngine.moodAccentColorArgb(
            com.example.domain.gwen.GwenMoodEngine.GwenMood.HAPPY
        )
        assertTrue(angryColor != happyColor)
    }

    @Test
    fun gwenLocalBrain_mergesAtomicallyWithoutErasingAndParsesAllFiveKeys() {
        val tempFile = kotlin.io.path.createTempFile("gwen_brain_test_", ".json").toFile()
        try {
            val rawGemini = """
                ```json
                {
                  "new_words": [{"word": "প্রাণশক্তি", "usage": "তোমার প্রাণশক্তি দারুণ!", "mood": "PROUD"}],
                  "grammar_patterns": [{"template": "{name}, চলো {task}", "exampleBn": "ভাই, চলো কল দিই", "mood": "ENCOURAGING"}],
                  "dialogues": [
                    {"textBn": "দারুণ এগোচ্ছো! (৭ বছর) আমি জানতাম তুমি পারবে!", "mood": "PROUD", "situation": "FOLLOWUP_DONE", "reusable": false},
                    {"textBn": "শাবাশ!", "mood": "HAPPY", "situation": "FOLLOWUP_DONE", "reusable": true}
                  ],
                  "notifications": [{"title": "ফলোআপ বাকি", "body": "একটা কল দিন।", "situation": "FOLLOWUP_DUE", "mood": "SERIOUS"}],
                  "behavior_rules": [{"situation": "LONG_SILENCE", "reactionBn": "হালকা করে খোঁজ নাও।", "mood": "CURIOUS"}]
                }
                ```
            """.trimIndent()

            val payload = GwenGeminiTeacherService.parseBrainPayloadJson(rawGemini, "2026-12-20")
            assertEquals(1, payload.newWords.size)
            assertEquals(1, payload.grammarPatterns.size)
            assertEquals(2, payload.dialogues.size)
            assertEquals(1, payload.notifications.size)
            assertEquals(1, payload.behaviorRules.size)
            assertFalse(payload.dialogues.first().textBn.contains("৭ বছর"))
            assertTrue(payload.dialogues[1].reusable)

            val nowMs = 1_700_000_000_000L
            val store = com.example.domain.gwen.GwenLocalBrainStore(
                tempFile, prefs = null, clockMs = { nowMs },
                todayIsoProvider = { "2026-12-20" }, timeBdtProvider = { "12:00 AM" }
            )
            val beforeCounts = store.getCounts()
            val merged = store.mergeBrainPayload(payload, source = "UNIT_TEST")
            assertEquals(1, merged.addedWords)
            assertEquals(1, merged.addedGrammarPatterns)
            assertEquals(2, merged.addedDialogues)
            assertEquals(1, merged.addedNotifications)
            assertEquals(1, merged.addedBehaviorRules)
            assertEquals(beforeCounts.totalCount + 6, merged.totalCounts.totalCount)

            val mergedAgain = store.mergeBrainPayload(payload, source = "UNIT_TEST_DUP")
            assertEquals(0, mergedAgain.totalAdded)
            assertEquals(merged.totalCounts.totalCount, mergedAgain.totalCounts.totalCount)

            val reloaded = com.example.domain.gwen.GwenLocalBrainStore(
                tempFile, prefs = null, clockMs = { nowMs },
                todayIsoProvider = { "2026-12-20" }, timeBdtProvider = { "12:00 AM" }
            )
            assertEquals(merged.totalCounts.totalCount, reloaded.getCounts().totalCount)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun gwenMemory_handlesTapStreaksIdleReturnRedGlowCalmDownAndAntiRepetition() {
        val tempFile = kotlin.io.path.createTempFile("gwen_mem_test_", ".json").toFile()
        try {
            var nowMs = 10_000_000L
            val store = com.example.domain.gwen.GwenLocalBrainStore(
                tempFile, prefs = null, clockMs = { nowMs },
                todayIsoProvider = { "2026-12-20" }, timeBdtProvider = { "10:00 AM" }
            )

            // ১–২ ট্যাপ: CURIOUS (লাল নয়)
            val r1 = store.recordTapAndReact(nowMs)
            assertEquals(com.example.domain.gwen.GwenMoodEngine.GwenMood.CURIOUS, r1.mood)
            assertFalse(r1.isRedGlow)
            nowMs += 500L
            val r2 = store.recordTapAndReact(nowMs)
            assertEquals(com.example.domain.gwen.GwenMoodEngine.GwenMood.CURIOUS, r2.mood)
            assertFalse(r2.isRedGlow)

            // ৩–৫ ট্যাপ: PLAYFUL (লাল নয়)
            nowMs += 500L
            val r3 = store.recordTapAndReact(nowMs)
            assertEquals(com.example.domain.gwen.GwenMoodEngine.GwenMood.PLAYFUL, r3.mood)
            assertFalse(r3.isRedGlow)
            nowMs += 500L; store.recordTapAndReact(nowMs)
            nowMs += 500L; val r5 = store.recordTapAndReact(nowMs)
            assertEquals(com.example.domain.gwen.GwenMoodEngine.GwenMood.PLAYFUL, r5.mood)

            // ৬–৯ ট্যাপ: ANNOYED (লাল গ্লো চালু!)
            nowMs += 500L
            val r6 = store.recordTapAndReact(nowMs)
            assertEquals(com.example.domain.gwen.GwenMoodEngine.GwenMood.ANNOYED, r6.mood)
            assertTrue(r6.isRedGlow)
            assertTrue(com.example.domain.gwen.GwenMoodEngine.isRedProjectionMood(r6.mood))

            // ১০+ ট্যাপ: SULKY (লাল গ্লো চালু!)
            nowMs += 500L; store.recordTapAndReact(nowMs)
            nowMs += 500L; store.recordTapAndReact(nowMs)
            nowMs += 500L; store.recordTapAndReact(nowMs)
            nowMs += 500L
            val r10 = store.recordTapAndReact(nowMs)
            assertEquals(com.example.domain.gwen.GwenMoodEngine.GwenMood.SULKY, r10.mood)
            assertTrue(r10.isRedGlow)

            // ফলোআপ শেষ করলে রাগ শান্ত ও স্ট্রিক ০ হয়ে যায়!
            val calm = store.recordSituationEvent(
                com.example.domain.gwen.GwenLocalBrainStore.SIT_FOLLOWUP_DONE,
                nowMs = nowMs + 1000L,
                calmDown = true
            )
            assertEquals(com.example.domain.gwen.GwenMoodEngine.GwenMood.PROUD, calm.mood)
            assertFalse(calm.isRedGlow)
            assertEquals(0, calm.tapStreak)

            // ১২ মিনিট পর ফিরে এলে RETURN_AFTER_IDLE প্রতিক্রিয়া দেয়
            nowMs += 12L * 60L * 1_000L
            val returned = store.recordTapAndReact(nowMs)
            assertEquals(com.example.domain.gwen.GwenLocalBrainStore.SIT_RETURN_AFTER_IDLE, returned.situation)
            assertTrue(returned.textBn.contains("১২") || returned.textBn.contains("মিনিট"))

            // অ্যান্টি-রিপিটিশন: সাধারণ সংলাপ পরপর রিপিট হবে না
            val customPayload = com.example.domain.gwen.GwenBrainPayload(
                dialogues = listOf(
                    com.example.domain.gwen.GwenBrainDialogue("d_norm_1", "নরমাল ১", "CURIOUS", "TEST_ANTI", reusable = false),
                    com.example.domain.gwen.GwenBrainDialogue("d_norm_2", "নরমাল ২", "CURIOUS", "TEST_ANTI", reusable = false),
                    com.example.domain.gwen.GwenBrainDialogue("d_reus_1", "বিরক্ত করো না তো!", "ANNOYED", "TEST_ANTI", reusable = true)
                )
            )
            store.mergeBrainPayload(customPayload, "TEST")
            val p1 = store.pickDialogue("TEST_ANTI", preferredMood = "CURIOUS")
            val p2 = store.pickDialogue("TEST_ANTI", preferredMood = "CURIOUS")
            assertTrue(p1.id != p2.id)
            assertEquals("CURIOUS", p1.mood)
            assertEquals("CURIOUS", p2.mood)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun gwenLocalBrain_seedIsMoodPure_autoCleansDirtyJson_andHandlesVerificationQueue() {
        val tempFile = kotlin.io.path.createTempFile("gwen_v11_test_", ".json").toFile()
        try {
            // প্রথমে ডার্টি JSON (ডুপ্লিকেট + জিরো-উইডথ + বাংলা দাঁড়ি + মুড-মিক্সড "সাবাস!") তৈরি করি
            tempFile.writeText(
                """
                {
                  "schemaVersion": 1,
                  "new_words": [
                    {"id":"w1","word":"নিষ্ঠা","usage":"নিষ্ঠার সাথে কাজ করো।","mood":"ENCOURAGING"},
                    {"id":"w2","word":"নিষ্ঠা\u200B","usage":"নিষ্ঠার সাথে কাজ করো!","mood":"ENCOURAGING"}
                  ],
                  "grammar_patterns": [],
                  "dialogues": [
                    {"id":"d1","textBn":"বারবার বিরক্ত করো না!","mood":"ANNOYED","situation":"TAP_ANNOYED"},
                    {"id":"d2","textBn":"বারবার\u200B বিরক্ত করো না।","mood":"ANNOYED","situation":"TAP_ANNOYED"},
                    {"id":"d3","textBn":"সাবাস! হাই-ফাইভ!","mood":"ANNOYED","situation":"TAP_ANNOYED"},
                    {"id":"d4","textBn":"হাই-ফাইভ!","mood":"PLAYFUL","situation":"TAP_PLAYFUL"}
                  ],
                  "notifications": [],
                  "behavior_rules": []
                }
                """.trimIndent()
            )
            val store = com.example.domain.gwen.GwenLocalBrainStore(
                tempFile, prefs = null, clockMs = { 1_000_000L },
                todayIsoProvider = { "2026-12-20" }, timeBdtProvider = { "12:00 PM" }
            )
            // লোডের সময় স্বয়ংক্রিয়ভাবে ডুপ্লিকেট ও মুড-কনফ্লিক্ট পরিষ্কার হয়েছে
            assertTrue("Expected auto-cleanup to remove dirty entries", store.lastDuplicatesRemoved.value >= 3)
            val annoyedPick = store.pickDialogue("TAP_ANNOYED", preferredMood = "ANNOYED")
            assertEquals("ANNOYED", annoyedPick.mood)
            assertFalse(com.example.domain.gwen.GwenMoodAndDedupRules.containsProudOrEncouragementPhrase(annoyedPick.textBn))

            // Verification Queue: গোয়েনের নিজের তৈরি বাক্য -> অ্যাপ্রুভ (+0.15) ও রিজেক্ট (-0.05)
            val iqEngine = com.example.domain.gwen.GwenPointIqEngine(prefs = null, ageYearsProvider = { 10 })
            val q1 = store.enqueueSelfGeneratedDialogue(
                textBn = "আজকের ফলোআপ শেষ করে দারুণ লাগছে!",
                mood = "PROUD",
                situation = "FOLLOWUP_DONE",
                allowedSituations = listOf("FOLLOWUP_DONE")
            )
            assertTrue(q1 != null)
            assertEquals(1, store.verificationQueue.value.size)
            assertTrue(store.approveVerificationItem(q1!!.id, iqEngine, ageYears = 10))
            assertEquals(0, store.verificationQueue.value.size)
            assertEquals(0.15, iqEngine.refresh(10).totalPoints, 0.0001)

            val q2 = store.enqueueSelfGeneratedDialogue(
                textBn = "আগামীকাল আরও ভালো পরিকল্পনা করবো।",
                mood = "NORMAL",
                situation = "GENERAL",
                allowedSituations = listOf("GENERAL")
            )
            assertTrue(q2 != null)
            assertTrue(store.rejectVerificationItem(q2!!.id, iqEngine, ageYears = 10))
            assertEquals(0.10, iqEngine.refresh(10).totalPoints, 0.0001)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun gwenSeedBrain_containsNoHighFiveInPlayfulAndNeverCrossesMoodsIn20Picks() {
        val tempFile = kotlin.io.path.createTempFile("gwen_seed_pure_", ".json").toFile()
        try {
            tempFile.delete() // fresh seed
            val store = com.example.domain.gwen.GwenLocalBrainStore(
                tempFile, prefs = null, clockMs = { 5_000_000L },
                todayIsoProvider = { "2026-12-20" }, timeBdtProvider = { "01:00 PM" }
            )
            repeat(20) {
                val annoyed = store.pickDialogue("TAP_ANNOYED", preferredMood = "ANNOYED")
                assertEquals("ANNOYED", annoyed.mood)
                assertFalse(
                    "ANNOYED must never say praise: ${annoyed.textBn}",
                    com.example.domain.gwen.GwenMoodAndDedupRules.containsProudOrEncouragementPhrase(annoyed.textBn)
                )
                val sulky = store.pickDialogue("TAP_SULKY", preferredMood = "SULKY")
                assertEquals("SULKY", sulky.mood)
                assertFalse(
                    "SULKY must never say praise: ${sulky.textBn}",
                    com.example.domain.gwen.GwenMoodAndDedupRules.containsProudOrEncouragementPhrase(sulky.textBn)
                )
                val playful = store.pickDialogue("TAP_PLAYFUL", preferredMood = "PLAYFUL")
                assertFalse(
                    "PLAYFUL must never say হাই-ফাইভ/সাবাস: ${playful.textBn}",
                    com.example.domain.gwen.GwenMoodAndDedupRules.isPraiseOnlyPhrase(playful.textBn)
                )
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun parseBrainPayloadJson_filtersMoodConflictsAndDeduplicatesWithAllowedSituations() {
        val raw = """
            {
              "new_words": [
                {"word": "একাগ্রতা", "usage": "একাগ্রতার সাথে কাজ করো", "mood": "ENCOURAGING"},
                {"word": "একাগ্রতা।", "usage": "একাগ্রতার সাথে কাজ করো", "mood": "ENCOURAGING"}
              ],
              "grammar_patterns": [],
              "dialogues": [
                {"textBn": "সাবাস! বিরক্ত করো না!", "mood": "ANNOYED", "situation": "TAP_ANNOYED", "allowedSituations": ["TAP_ANNOYED"]},
                {"textBn": "আবার খোঁচাচ্ছো কেন?", "mood": "ANNOYED", "situation": "TAP_ANNOYED", "allowedSituations": ["TAP_ANNOYED"]},
                {"textBn": "আবার খোঁচাচ্ছো কেন।", "mood": "ANNOYED", "situation": "TAP_ANNOYED", "allowedSituations": ["TAP_ANNOYED"]}
              ],
              "notifications": [],
              "behavior_rules": []
            }
        """.trimIndent()
        val parsed = GwenGeminiTeacherService.parseBrainPayloadJson(raw, "2026-12-20")
        assertEquals(1, parsed.newWords.size)
        assertEquals(1, parsed.dialogues.size)
        assertEquals("আবার খোঁচাচ্ছো কেন?", parsed.dialogues.first().textBn)
        assertEquals(listOf("TAP_ANNOYED"), parsed.dialogues.first().allowedSituations)
    }

    @Test
    fun quotaAndIqEngines_persistAcrossInstancesWithSharedPreferences() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val qPrefs = ctx.getSharedPreferences("test_gwen_quota_v11", android.content.Context.MODE_PRIVATE)
        qPrefs.edit().clear().commit()
        val q1 = com.example.domain.gwen.GwenDailyQuotaManager(qPrefs, todayIsoProvider = { "2026-12-20" })
        q1.setDailyApiLimit(20)
        q1.recordSuccessfulApiCall(isAutoTraining = true, addedWords = 30, addedSentences = 18)
        val q2 = com.example.domain.gwen.GwenDailyQuotaManager(qPrefs, todayIsoProvider = { "2026-12-20" })
        assertEquals(16, q2.getSnapshot().autoBudget)
        assertEquals(1, q2.getSnapshot().todayApiUsed)
        assertEquals(30, q2.getSnapshot().todayNewWords)
        assertEquals(18, q2.getSnapshot().todayNewSentences)
        // পরের BDT দিনে রিসেট
        val qNext = com.example.domain.gwen.GwenDailyQuotaManager(qPrefs, todayIsoProvider = { "2026-12-21" })
        assertEquals(0, qNext.getSnapshot().todayApiUsed)
        assertEquals(0, qNext.getSnapshot().todayNewWords)

        val iPrefs = ctx.getSharedPreferences("test_gwen_iq_v11", android.content.Context.MODE_PRIVATE)
        iPrefs.edit().clear().commit()
        val i1 = com.example.domain.gwen.GwenPointIqEngine(iPrefs, ageYearsProvider = { 12 })
        i1.recordWordsLearned(30, ageYears = 12)       // +0.30
        i1.recordSentencesLearned(10, ageYears = 12)   // +0.50 -> 0.80
        i1.recordNotificationSent(2, ageYears = 12)
        i1.recordNotificationOutcomeOnTime(ageYears = 12) // +0.20 -> 1.00
        val i2 = com.example.domain.gwen.GwenPointIqEngine(iPrefs, ageYearsProvider = { 12 })
        val s2 = i2.refresh(ageYears = 12)
        assertEquals(1.0, s2.totalPoints, 0.0001)
        assertEquals(0.1, s2.iqScore, 0.0001)
        assertEquals(50.0, s2.successRatePct, 0.0001)
    }

    @Test
    fun dictionaryEditApprovalAndBrainSync_workInWritableFilesDirAndKeepUnapprovedFirst() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val lexStore = com.example.domain.gwen.GwenLexiconAndFileStore.getInstance(ctx)
        val added = lexStore.upsertLexiconEntry(
            word = "আত্মবিশ্বাস",
            meaningBn = "নিজের ওপর বিশ্বাস",
            usageExampleBn = "আত্মবিশ্বাস নিয়ে কল করুন।",
            contextTag = "FOLLOWUP",
            role = "MOTIVATION",
            mood = "ENCOURAGING",
            isApproved = false
        )
        assertTrue(added != null)
        assertFalse(added!!.isApproved)

        val (oldEntry, updatedEntry) = lexStore.updateLexiconEntryById(
            id = added.id,
            newWord = "দৃঢ় আত্মবিশ্বাস",
            newMeaningBn = "নিজের দক্ষতার ওপর দৃঢ় আস্থা",
            newUsageExampleBn = "দৃঢ় আত্মবিশ্বাস নিয়ে ফলোআপ করুন।",
            newContextTag = "FOLLOWUP",
            newRole = "PRAISE",
            newMood = "PROUD",
            isApproved = true
        )
        assertEquals("আত্মবিশ্বাস", oldEntry?.word)
        assertEquals("দৃঢ় আত্মবিশ্বাস", updatedEntry?.word)
        assertEquals("PRAISE", updatedEntry?.role)
        assertEquals("PROUD", updatedEntry?.mood)
        assertTrue(updatedEntry?.isApproved == true)

        // filesDir/gwen_dictionary.json-এ বাস্তবে লেখা হয়েছে
        val dictFile = java.io.File(ctx.filesDir, "gwen_dictionary.json")
        assertTrue(dictFile.exists())
        assertTrue(dictFile.readText().contains("দৃঢ় আত্মবিশ্বাস"))

        // ব্রেন স্টোরেও শব্দটি সিঙ্ক করা যায়
        val tempBrain = kotlin.io.path.createTempFile("gwen_sync_word_", ".json").toFile()
        try {
            val brainStore = com.example.domain.gwen.GwenLocalBrainStore(tempBrain, prefs = null)
            brainStore.syncEditedWordToBrain(
                oldWord = "আত্মবিশ্বাস",
                newWord = updatedEntry!!.word,
                usageBn = updatedEntry.usageExampleBn,
                mood = updatedEntry.mood,
                contextTag = updatedEntry.contextTag
            )
            assertTrue(brainStore.brain.value.words.any { it.word == "দৃঢ় আত্মবিশ্বাস" && it.mood == "PROUD" })
        } finally {
            tempBrain.delete()
        }

        lexStore.deleteLexiconEntry(added.id)
    }

    @Test
    fun parseBrainPayloadJson_preservesOptionalDialogueNavigationTarget() {
        val raw = """
            {
              "new_words": [],
              "grammar_patterns": [],
              "dialogues": [
                {
                  "textBn": "কামাল প্রস্পেক্ট প্ল্যান দেখেছে কিন্তু এখনো পলিসি করেনি। আজকে ওনার খবর নিন।",
                  "mood": "ENCOURAGING",
                  "situation": "FOLLOWUP_DUE",
                  "allowedSituations": ["FOLLOWUP_DUE"],
                  "targetRoute": "prospect_detail",
                  "targetId": "p_77"
                }
              ],
              "notifications": [],
              "behavior_rules": []
            }
        """.trimIndent()
        val parsed = GwenGeminiTeacherService.parseBrainPayloadJson(raw, "2026-12-20")
        assertEquals(1, parsed.dialogues.size)
        assertEquals("prospect_detail", parsed.dialogues.first().targetRoute)
        assertEquals("p_77", parsed.dialogues.first().targetId)
    }

    @Test
    fun auditLogStore_startsClearedAtZeroAndClearsSafely() = runTest {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = com.example.data.repository.GwenRepository(ctx)
        assertEquals(0, repo.observeAuditLogs().first().size)
        repo.logAuditEvent(
            what = "টেস্ট লগ",
            why = "যাচাই",
            count = 1L,
            actor = "GEMINI",
            targetUid = "u1"
        )
        assertTrue(repo.observeAuditLogs().first().isNotEmpty())
        repo.clearAuditLogs()
        assertEquals(0, repo.observeAuditLogs().first().size)
    }

    @Test
    fun photoTouchReaction_cyclesThroughTouchSensitiveBengaliLines() {
        val base = GwenUserAnalytics(uid = "u1", userName = "রাফি", gender = "MALE")
        val seen = mutableListOf<String>()
        var current = base
        repeat(4) {
            val res = com.example.domain.gwen.GwenEasterEggEngine.triggerPhotoReaction(
                analytics = current,
                userName = "রাফি",
                userGender = "MALE",
                gwenLevel = 1,
                todayIsoBdt = "2026-12-23",
                nowEpochMs = 1_700_000_000_000L + it * 1000L
            )
            seen += res.reactionText
            current = res.updatedAnalytics
        }
        assertEquals("আমার সুরসুরি লাগছে!", seen[0])
        assertEquals("আমি বাচ্চা দেখে আপনি আমাকে খোঁচা দিচ্ছেন?", seen[1])
        assertEquals("আমার ছবিতে খোঁচা দেওয়া আমার পছন্দ না!", seen[2])
        assertEquals("আপনি আমাকে কেন ক্ষমা চাচ্ছেন?", seen[3])
    }

    @Test
    fun cardLiveThought_excludesHologramDragDodgeLinesAndAcceptsGeneralDialogues() {
        val outputs = (0L..40L).map { seed ->
            com.example.domain.gwen.GwenLiveInsightEngine.buildCardLiveThought(
                userName = "রাফি",
                userGender = "MALE",
                gwenLevel = 2,
                joiningDateBdt = "2026-12-01",
                prospects = emptyList(),
                activityLogs = emptyList(),
                todayAttendance = null,
                analytics = null,
                trainedTemplates = emptyList(),
                extraGeneralDialogues = listOf(
                    "বাটনের ওপর ছিলাম, জায়গা ছেড়ে দিলাম।",
                    "নতুন জায়গাটা দারুণ!",
                    "ঘুরিয়ে বসালে মাথা ঘোরে!",
                    "আজ শান্তভাবে পরিকল্পনা করে এগোন {name}!"
                ),
                randomSeed = seed
            )
        }
        assertFalse(outputs.any { it.contains("বাটনের ওপর ছিলাম") || it.contains("নতুন জায়গাটা") || it.contains("ঘুরিয়ে বসালে") })
        assertTrue(outputs.any { it.contains("আজ শান্তভাবে পরিকল্পনা করে এগোন") })
    }

    @Test
    fun hologramConfigClamped_enforcesAllSevenBounds() {
        val raw = com.example.data.repository.GwenCentralBrainRepository.HologramConfig(
            lightIntensity = 5f,
            lightHeight = 0.1f,
            beamStartWidth = -1f,
            beamEndWidth = 9f,
            lightTransparency = 0f,
            circleSize = 3f,
            gwenScale = 0.2f
        )
        val clamped = raw.clamped()
        assertEquals(2f, clamped.lightIntensity, 0.0001f)
        assertEquals(0.4f, clamped.lightHeight, 0.0001f)
        assertEquals(0.4f, clamped.beamStartWidth, 0.0001f)
        assertEquals(2f, clamped.beamEndWidth, 0.0001f)
        assertEquals(0.1f, clamped.lightTransparency, 0.0001f)
        assertEquals(2f, clamped.circleSize, 0.0001f)
        assertEquals(0.6f, clamped.gwenScale, 0.0001f)
    }

    @Test
    fun gwenLocalBrain_upsertAndDeleteDialogue_persistAndKeepDeletedSeedRemovedOnReload() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = ctx.getSharedPreferences("test_gwen_dlg_del_v14", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val tempFile = kotlin.io.path.createTempFile("gwen_dlg_test_", ".json").toFile()
        try {
            tempFile.delete()
            val store = com.example.domain.gwen.GwenLocalBrainStore(
                tempFile, prefs = prefs, clockMs = { 10_000L },
                todayIsoProvider = { "2026-12-23" }, timeBdtProvider = { "08:00 AM" }
            )
            val created = store.upsertDialogue(
                com.example.domain.gwen.GwenBrainDialogue(
                    id = "custom_v14_1",
                    textBn = "আজ নতুন উদ্যমে শুরু করি!",
                    mood = "ENCOURAGING",
                    situation = "GENERAL",
                    allowedSituations = listOf("GENERAL")
                )
            )
            assertTrue(store.brain.value.dialogues.any { it.id == created.id && it.textBn == "আজ নতুন উদ্যমে শুরু করি!" })

            val seedId = store.brain.value.dialogues.first { it.id != created.id }.id
            assertTrue(store.deleteDialogue(seedId))
            assertTrue(store.deleteDialogue(created.id))

            val reloaded = com.example.domain.gwen.GwenLocalBrainStore(
                tempFile, prefs = prefs, clockMs = { 11_000L },
                todayIsoProvider = { "2026-12-23" }, timeBdtProvider = { "08:05 AM" }
            )
            assertFalse(reloaded.brain.value.dialogues.any { it.id == created.id })
            assertFalse(reloaded.brain.value.dialogues.any { it.id == seedId })
        } finally {
            tempFile.delete()
            prefs.edit().clear().commit()
        }
    }

    @Test
    fun appVersionScheme_validatesAndComparesNumericSemverAndBengaliDigits() {
        val scheme = com.example.domain.update.AppVersionScheme
        assertTrue(scheme.isValidVersionName("v1.0.3"))
        assertTrue(scheme.isValidVersionName("1.0.20"))
        assertTrue(scheme.isValidVersionName("v১.০.১৬"))
        assertFalse(scheme.isValidVersionName(""))
        assertFalse(scheme.isValidVersionName("abc"))
        assertFalse(scheme.isValidVersionName("1.2.3.4"))

        assertTrue(scheme.isStrictlyNewer("v1.0.3", "v1.0.2"))
        assertTrue(scheme.isStrictlyNewer("1.0.20", "1.0.2"))
        assertTrue(scheme.isStrictlyNewer("v1.1.0", "v1.0.19"))
        assertTrue(scheme.isStrictlyNewer("v১.০.১৬", "1.0.15"))
        assertFalse(scheme.isStrictlyNewer("v1.0.2", "v1.0.2"))
        assertFalse(scheme.isStrictlyNewer("v1.0.1", "v1.0.2"))
        assertEquals("v1.0.16", scheme.canonicalVersionLabel("v১.০.১৬"))
    }

    @Test
    fun behaviorCoach_repeatedForgotCheckout_firesOnlyWhenLastThreeWorkedDaysAutoClosed() {
        val coach = com.example.domain.behavior.UserBehaviorCoach
        val today = "2026-12-23"
        val todayRec = com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = today,
            checkInMinuteOfDay = 540,
            isCurrentlyCheckedIn = true
        )

        // Case 1: Only 2 auto-closed days -> must NOT fire
        val twoAuto = mapOf(
            "2026-12-21" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-21", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            "2026-12-22" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-22", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            today to todayRec
        )
        val alertsTwo = coach.evaluateNotifications(
            uid = "u1", userName = "রাফি", recordsByDate = twoAuto,
            alreadyTriggeredKeysToday = emptySet(), todayIso = today, nowMinuteOfDay = 600
        )
        assertFalse(alertsTwo.any { it.alertKey == coach.KEY_REPEATED_FORGOT_CHECKOUT })

        // Case 2: 3 older auto-closed days, but most recent worked day was manually checked out -> must NOT fire
        val manualLatest = mapOf(
            "2026-12-19" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-19", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            "2026-12-20" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-20", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            "2026-12-21" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-21", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            "2026-12-22" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-22", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1080, wasAutoClosedAt9Pm = false),
            today to todayRec
        )
        val alertsManual = coach.evaluateNotifications(
            uid = "u1", userName = "রাফি", recordsByDate = manualLatest,
            alreadyTriggeredKeysToday = emptySet(), todayIso = today, nowMinuteOfDay = 600
        )
        assertFalse(alertsManual.any { it.alertKey == coach.KEY_REPEATED_FORGOT_CHECKOUT })

        // Case 3: Last 3 worked past days ALL auto-closed at 9 PM (even with gap day) -> MUST fire
        val threeAuto = mapOf(
            "2026-12-18" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-18", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            "2026-12-20" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-20", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            "2026-12-22" to com.example.domain.behavior.DailyBehaviorRecord("2026-12-22", checkInMinuteOfDay = 540, checkOutMinuteOfDay = 1260, wasAutoClosedAt9Pm = true),
            today to todayRec
        )
        val alertsThree = coach.evaluateNotifications(
            uid = "u1", userName = "রাফি", recordsByDate = threeAuto,
            alreadyTriggeredKeysToday = emptySet(), todayIso = today, nowMinuteOfDay = 600
        )
        assertTrue(alertsThree.any { it.alertKey == coach.KEY_REPEATED_FORGOT_CHECKOUT && it.notification.body == coach.MSG_REPEATED_FORGOT_CHECKOUT })

        // Case 4: mergeHistoricalData uses the LAST session to determine wasAutoClosedAt9Pm
        val att = com.example.data.model.AttendanceRecord(
            dateBdt = "2026-12-22",
            isCheckedIn = false,
            sessions = listOf(
                mapOf("checkInMs" to 1_700_000_000_000L, "checkOutMs" to 1_700_003_600_000L, "autoClosedAt9Pm" to true),
                mapOf("checkInMs" to 1_700_007_200_000L, "checkOutMs" to 1_700_010_800_000L, "autoClosedAt9Pm" to false)
            )
        )
        val merged = coach.mergeHistoricalData(
            existing = emptyMap(),
            prospects = emptyList(),
            activityLogs = emptyList(),
            attendanceRecords = listOf(att),
            todayAttendance = null,
            todayIso = today
        )
        assertFalse(merged["2026-12-22"]?.wasAutoClosedAt9Pm == true)
    }

    @Test
    fun auditLogStore_excludesAdminActorAndKeepsOnlyGwenAndGemini() = runTest {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = com.example.data.repository.GwenRepository(ctx)
        repo.clearAuditLogs()
        repo.logAuditEvent(what = "এডমিন লগ", why = "টেস্ট", count = 1L, actor = "ADMIN", targetUid = "u1")
        assertEquals(0, repo.observeAuditLogs().first().size)
        repo.logAuditEvent(what = "গোয়েন লগ", why = "টেস্ট", count = 1L, actor = "GWEN", targetUid = "u1")
        repo.logAuditEvent(what = "জেমিনি লগ", why = "টেস্ট", count = 1L, actor = "GEMINI", targetUid = "u1")
        val logs = repo.observeAuditLogs().first()
        assertEquals(2, logs.size)
        assertTrue(logs.all { it.actor == "GWEN" || it.actor == "GEMINI" })
        repo.clearAuditLogs()
    }

    @Test
    fun prospectFinancialAnalyzer_matchesAllEightExactIncomeCases() {
        val analyzer = com.example.domain.prospect.ProspectFinancialAnalyzer
        // 4 members, 2 children => base total = 8000 + 8000 + 4000 + 3000 + 2000 + 2000 + 2000 + 2000 = 31,000
        val expected = listOf(
            25_000.0 to (-6_000L to true),
            30_000.0 to (-1_000L to true),
            35_000.0 to (2_450L to false),
            40_000.0 to (5_900L to false),
            45_000.0 to (9_350L to false),
            50_000.0 to (12_800L to false),
            60_000.0 to (19_700L to false),
            100_000.0 to (47_300L to false)
        )
        for ((income, pair) in expected) {
            val (expectedBalance, expectedDeficit) = pair
            val res = analyzer.analyze(
                monthlyIncome = income,
                maritalStatus = "MARRIED",
                familyMembers = 4,
                childrenCount = 2
            )
            assertEquals("Base total for income=$income", 31_000L, res.baseTotalExpense)
            assertEquals("Balance mismatch for income=$income", expectedBalance, res.balance)
            assertEquals("Deficit flag mismatch for income=$income", expectedDeficit, res.isDeficit)
            assertEquals("8 categories expected when children > 0", 8, res.categories.size)
        }
    }

    @Test
    fun prospectFinancialAnalyzer_omitsEducationValidatesOverridesEmergencyAndFormatting() {
        val analyzer = com.example.domain.prospect.ProspectFinancialAnalyzer

        // Education omitted when childrenCount == 0
        val noKids = analyzer.analyze(monthlyIncome = 40_000.0, familyMembers = 2, childrenCount = 0)
        assertEquals(7, noKids.categories.size)
        assertFalse(noKids.categories.any { it.category == com.example.domain.prospect.ExpenseCategoryKey.EDUCATION })

        // Validation rules
        assertTrue(analyzer.validateFinancialInputs(-100.0, 2, 0) != null)
        assertTrue(analyzer.validateFinancialInputs(30_000.0, 0, 0) != null)
        assertTrue(analyzer.validateFinancialInputs(30_000.0, 1, 1) != null)
        assertTrue(analyzer.validateFinancialInputs(30_000.0, 3, 3) != null)
        assertTrue(analyzer.validateFinancialInputs(30_000.0, 3, -1) != null)
        assertEquals(null, analyzer.validateFinancialInputs(30_000.0, 4, 2))

        // Manual override + emergency expense toggle (default 5,000)
        val overridden = analyzer.analyze(
            monthlyIncome = 40_000.0,
            familyMembers = 4,
            childrenCount = 2,
            manualOverrides = mapOf("HOUSING" to 10_000.0),
            includeEmergency = true,
            emergencyAmount = 5_000.0
        )
        assertTrue(overridden.hasAnyOverride)
        val housing = overridden.categories.first { it.category == com.example.domain.prospect.ExpenseCategoryKey.HOUSING }
        assertEquals(10_000L, housing.finalAmount)
        assertTrue(housing.isOverridden)
        assertEquals(overridden.balance - 5_000L, overridden.balanceAfterEmergency)

        // Formatting with lakh-crore commas and Bengali digits
        assertEquals("৳১,০০,০০০", analyzer.formatBdtBn(100_000L))
        assertEquals("+৳৪৭,৩০০", analyzer.formatBdtBn(47_300L, showSign = true))
        assertEquals("-৳৬,০০০", analyzer.formatBdtBn(-6_000L, showSign = true))

        // Importance evaluation
        val highProspect = com.example.data.model.Prospect(
            id = "p_high",
            namePrimary = "করিম",
            age = 35L,
            status = "PROPOSAL_COMPLETE",
            monthlyIncome = 100_000.0,
            familyMembers = 4L,
            childrenCount = 2L,
            policyPremium = 10_000.0
        )
        assertEquals(
            com.example.domain.prospect.ImportanceLevel.HIGH,
            analyzer.evaluateImportance(highProspect)
        )
        val lowProspect = com.example.data.model.Prospect(
            id = "p_low",
            namePrimary = "রহিম",
            age = 62L,
            status = "NEW",
            monthlyIncome = 20_000.0,
            familyMembers = 4L,
            childrenCount = 2L
        )
        assertEquals(
            com.example.domain.prospect.ImportanceLevel.NORMAL,
            analyzer.evaluateImportance(lowProspect)
        )
    }

    @Test
    fun behaviorCoach_suppressesAllCheckInRemindersOnceCheckedInTodayEvenFromTimeString() {
        val coach = com.example.domain.behavior.UserBehaviorCoach
        assertEquals(450, coach.parseCheckInTimeStringMinute("07:30 AM"))
        assertEquals(450, coach.parseCheckInTimeStringMinute("সকাল ৭:৩০"))
        assertEquals(915, coach.parseCheckInTimeStringMinute("বিকাল ৩:১৫"))

        val today = "2026-12-24"
        val att = com.example.data.model.AttendanceRecord(
            dateBdt = today,
            isCheckedIn = false,
            firstCheckInTimeBdt = "07:30 AM",
            sessions = listOf(mapOf("checkInMs" to 1_766_539_800_000L))
        )
        val merged = coach.mergeHistoricalData(
            existing = emptyMap(),
            prospects = emptyList(),
            activityLogs = emptyList(),
            attendanceRecords = listOf(att),
            todayAttendance = att,
            todayIso = today
        )
        val todayRec = merged[today]
        assertTrue("Expected checkInMinuteOfDay to be populated", todayRec?.checkInMinuteOfDay != null)
        assertEquals(450, todayRec?.checkInMinuteOfDay)

        val alertsAt1103 = coach.evaluateNotifications(
            uid = "u1",
            userName = "রাফি",
            recordsByDate = merged,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = today,
            nowMinuteOfDay = 11 * 60 + 3 // 11:03 AM BDT
        )
        val forbiddenKeys = setOf(
            coach.KEY_LATE_CHECKIN,
            coach.KEY_CHECKIN_ESC_0900,
            coach.KEY_CHECKIN_ESC_1000,
            coach.KEY_CHECKIN_ESC_1100,
            coach.KEY_CHECKIN_ESC_1200_LEADER
        )
        assertFalse(
            "No check-in reminder should fire after checking in today, got: ${alertsAt1103.map { it.alertKey }}",
            alertsAt1103.any { it.alertKey in forbiddenKeys }
        )
    }

    @Test
    fun prospectFinancialAnalyzer_income25kExpense18500_isSurplusNotDeficit() {
        val analyzer = com.example.domain.prospect.ProspectFinancialAnalyzer
        // Override categories so total expense is exactly 18,500 BDT with 25,000 BDT income
        val res = analyzer.analyze(
            monthlyIncome = 25_000.0,
            maritalStatus = "MARRIED",
            familyMembers = 2,
            childrenCount = 0,
            manualOverrides = mapOf(
                "FOOD" to 6_000.0,
                "HOUSING" to 5_000.0,
                "TRANSPORT" to 2_000.0,
                "CLOTHING" to 1_000.0,
                "MEDICAL" to 1_500.0,
                "BILLS" to 2_000.0,
                "ENTERTAINMENT" to 1_000.0
            )
        )
        assertEquals(18_500L, res.totalExpense)
        assertEquals(6_500L, res.balance)
        assertFalse("Income 25,000 with expense 18,500 must NOT be marked as deficit", res.isDeficit)
        assertTrue(res.statusHeadlineBn.contains("উদ্বৃত্ত"))
    }

    @Test
    fun prospectFinancialAnalyzer_customExpensesAddUpdateDelete_affectTotalAndBalance() {
        val analyzer = com.example.domain.prospect.ProspectFinancialAnalyzer
        val k1 = analyzer.customExpenseKey("কিস্তি")
        val k2 = analyzer.customExpenseKey("টিউশন")

        val base = analyzer.analyze(monthlyIncome = 40_000.0, familyMembers = 2, childrenCount = 0)
        assertTrue(base.customExpenses.isEmpty())
        assertEquals(0L, base.customTotalExpense)

        val added = analyzer.analyze(
            monthlyIncome = 40_000.0,
            familyMembers = 2,
            childrenCount = 0,
            manualOverrides = mapOf(k1 to 3_000.0, k2 to 2_000.0)
        )
        assertEquals(2, added.customExpenses.size)
        assertEquals(5_000L, added.customTotalExpense)
        assertEquals(base.totalExpense + 5_000L, added.totalExpense)
        assertEquals(base.balance - 5_000L, added.balance)
        assertTrue(added.hasAnyOverride)

        val updated = analyzer.analyze(
            monthlyIncome = 40_000.0,
            familyMembers = 2,
            childrenCount = 0,
            manualOverrides = mapOf(k1 to 4_500.0, k2 to 2_000.0)
        )
        assertEquals(6_500L, updated.customTotalExpense)
        assertEquals(base.balance - 6_500L, updated.balance)

        val deletedOne = analyzer.analyze(
            monthlyIncome = 40_000.0,
            familyMembers = 2,
            childrenCount = 0,
            manualOverrides = mapOf(k1 to 4_500.0)
        )
        assertEquals(1, deletedOne.customExpenses.size)
        assertEquals("কিস্তি", deletedOne.customExpenses.first().nameBn)
        assertEquals(4_500L, deletedOne.customTotalExpense)
    }

    @Test
    fun appLogicRegistry_includesAllBuiltInCategoriesAndReflectsDynamicRuleChanges() {
        val registry = com.example.domain.logic.AppLogicRegistry
        val baseEntries = registry.buildEntries(centralRules = emptyList())
        assertTrue(baseEntries.any { it.category == com.example.domain.logic.LogicCategory.FINANCIAL })
        assertTrue(baseEntries.any { it.category == com.example.domain.logic.LogicCategory.PROFILE })
        assertTrue(baseEntries.any { it.category == com.example.domain.logic.LogicCategory.ATTENDANCE })
        assertTrue(baseEntries.any { it.category == com.example.domain.logic.LogicCategory.GWEN })
        assertTrue(baseEntries.any { it.category == com.example.domain.logic.LogicCategory.SYSTEM })
        assertFalse(baseEntries.any { it.isDynamic })

        val rule1 = com.example.data.repository.GwenCentralBrainRepository.CentralRule(
            id = "r1",
            title = "নতুন ফলোআপ রুল",
            condition = "২ দিন কল না হলে",
            action = "রিমাইন্ডার দেখাও"
        )
        val withRule = registry.buildEntries(centralRules = listOf(rule1))
        assertEquals(baseEntries.size + 1, withRule.size)
        assertTrue(withRule.any { it.id == "rule_r1" && it.isDynamic && it.titleBn == "নতুন ফলোআপ রুল" })

        val updatedRule = rule1.copy(title = "আপডেটেড ফলোআপ রুল")
        val withUpdated = registry.buildEntries(centralRules = listOf(updatedRule))
        assertTrue(withUpdated.any { it.id == "rule_r1" && it.titleBn == "আপডেটেড ফলোআপ রুল" })

        val afterDelete = registry.buildEntries(centralRules = emptyList())
        assertEquals(baseEntries.size, afterDelete.size)
    }

    @Test
    fun dobInputHelper_formatsAndParsesBengaliAndEnglishDatesConsistently() {
        val helper = com.example.domain.policy.DobInputHelper
        assertEquals("১৬/১০/১৯৯৬", helper.formatDobTypingInput("", "১৬১০১৯৯৬"))
        assertEquals("16/10/1996", helper.formatDobTypingInput("", "16101996"))
        assertEquals("1996-10-16", helper.parseDobInputToIso("১৬/১০/১৯৯৬"))
        assertEquals("1996-10-16", helper.parseDobInputToIso("16/10/1996"))
        assertEquals("১৬/১০/১৯৯৬", helper.formatIsoToDobInput("1996-10-16", useBengaliDigits = true))
        assertEquals(null, helper.parseDobInputToIso("31/02/1996"))
        assertEquals(null, helper.parseDobInputToIso("01/01/2099"))
    }
}
