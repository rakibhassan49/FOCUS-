package com.example.domain.gwen

import com.example.data.model.AppSettings
import com.example.data.model.BusinessCycleEntry
import com.example.data.model.GwenDailyRun
import com.example.data.model.GwenSystemState
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.data.model.Prospect
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * গোয়েনের ৪-লেভেল অগ্রগতি নীতি, ডাবল-ক্লিক ইস্টার এগ, জেমিনি ৮০% কোটা ক্যালিব্রেটর
 * এবং গ্লোবাল অ্যাকাউন্টিং সাইকেল নীতির নির্ভুলতা যাচাইয়ের ইউনিট টেস্ট।
 */
class GwenSystemUnitTest {

    @Test
    fun evaluateLevel_requiresBothMonthsAndIqAndSuccessThresholds() {
        // কেবল মাস পূর্ণ হলেই হবে না; IQ ও সফলতা কম থাকলে লেভেল ১-এই থাকবে
        assertEquals(1, GwenAvatarProgressionPolicy.evaluateLevel(ageMonths = 12, iqScore = 55.0, successRatePct = 80.0))
        assertEquals(1, GwenAvatarProgressionPolicy.evaluateLevel(ageMonths = 12, iqScore = 75.0, successRatePct = 60.0))
        // আবার IQ বেশি হলেও মাস ৩ না হলে লেভেল ১-এ থাকবে
        assertEquals(1, GwenAvatarProgressionPolicy.evaluateLevel(ageMonths = 2, iqScore = 95.0, successRatePct = 95.0))

        // উভয় শর্ত পূরণে ২ -> ৩ -> ৪ আপগ্রেড
        assertEquals(2, GwenAvatarProgressionPolicy.evaluateLevel(ageMonths = 3, iqScore = 60.0, successRatePct = 65.0))
        assertEquals(2, GwenAvatarProgressionPolicy.evaluateLevel(ageMonths = 8, iqScore = 88.0, successRatePct = 90.0))
        assertEquals(3, GwenAvatarProgressionPolicy.evaluateLevel(ageMonths = 9, iqScore = 75.0, successRatePct = 75.0))
        assertEquals(4, GwenAvatarProgressionPolicy.evaluateLevel(ageMonths = 15, iqScore = 85.0, successRatePct = 85.0))
    }

    @Test
    fun formatGwenAgeBn_andRoleTitles_followExactIntegerYearRules() {
        val startMs = AccountingCyclePolicy.startOfBdtDayEpochMs(LocalDate.of(2026, 1, 1))
        val day90Ms = AccountingCyclePolicy.startOfBdtDayEpochMs(LocalDate.of(2026, 4, 1))
        val year1Ms = AccountingCyclePolicy.startOfBdtDayEpochMs(LocalDate.of(2027, 1, 1))
        val year2Ms = AccountingCyclePolicy.startOfBdtDayEpochMs(LocalDate.of(2028, 1, 1))
        val year5Ms = AccountingCyclePolicy.startOfBdtDayEpochMs(LocalDate.of(2031, 1, 1))

        assertEquals("৭ বছর", GwenAvatarProgressionPolicy.formatGwenAgeBn(startMs, 0L, startMs))
        assertEquals("৮ বছর", GwenAvatarProgressionPolicy.formatGwenAgeBn(startMs, 0L, day90Ms))
        assertEquals("১৩ বছর", GwenAvatarProgressionPolicy.formatGwenAgeBn(startMs, 0L, year1Ms))
        assertEquals("২০ বছর", GwenAvatarProgressionPolicy.formatGwenAgeBn(startMs, 0L, year2Ms))
        // ২০ বছর হওয়ার পর প্রতি বছর (+১ বছর/বছর) বাড়তে থাকে (২০২৮ লিপ ইয়ার সহ ১৮২৬ দিনে ২৩ বছর)
        assertEquals("২৩ বছর", GwenAvatarProgressionPolicy.formatGwenAgeBn(startMs, 0L, year5Ms))
        assertFalse(GwenAvatarProgressionPolicy.formatGwenAgeBn(startMs, 0L, day90Ms).contains("মাস"))

        (1..4).forEach { lvl ->
            val desc = GwenAvatarProgressionPolicy.descriptorForLevel(lvl)
            assertFalse(desc.roleTitleBn.contains("লেভেল"))
            assertFalse(desc.titleBn.contains("লেভেল"))
        }
        assertEquals("জুনিয়র সহকারী", GwenAvatarProgressionPolicy.descriptorForLevel(1).roleTitleBn)
        assertEquals("সিনিয়র সহকারী", GwenAvatarProgressionPolicy.descriptorForLevel(3).roleTitleBn)
    }

    @Test
    fun gwenSystemState_startsAtHonestZeroBaselinesInsteadOfFakeNumbers() {
        val initial = GwenSystemState()
        assertEquals(0.0, initial.iqScore, 0.0001)
        assertEquals(0.0, initial.successRatePct, 0.0001)
    }

    @Test
    fun genderNormalizationAndSalutation_adaptsRespectively() {
        assertEquals("MALE", GwenAvatarProgressionPolicy.normalizeGender("পুরুষ"))
        assertEquals("FEMALE", GwenAvatarProgressionPolicy.normalizeGender("নারী"))
        assertEquals("করিম ভাইয়া", GwenAvatarProgressionPolicy.resolveUserSalutation("করিম আহমেদ", "MALE", 2))
        assertEquals("করিম সাহেব", GwenAvatarProgressionPolicy.resolveUserSalutation("করিম আহমেদ", "MALE", 4))
        assertEquals("সুমনা আপু", GwenAvatarProgressionPolicy.resolveUserSalutation("সুমনা আক্তার", "FEMALE", 2))
        assertEquals("সুমনা ম্যাডাম", GwenAvatarProgressionPolicy.resolveUserSalutation("সুমনা আক্তার", "FEMALE", 4))
    }

    @Test
    fun computeNextPersonalGoals_scalesWithoutUpperCap() {
        val mid = GwenAvatarProgressionPolicy.computeNextPersonalGoals(
            currentMonthlyIncomeBdt = 55_000.0,
            currentTeamCount = 12,
            avgDailyFollowUps = 3.0,
            avgDailyProspects = 2.0,
            avgReadingMinutes = 15.0
        )
        assertEquals(70_000L, mid.nextIncomeTargetBdt)
        assertEquals(15L, mid.nextTeamTargetCount)

        val high = GwenAvatarProgressionPolicy.computeNextPersonalGoals(
            currentMonthlyIncomeBdt = 600_000.0,
            currentTeamCount = 300,
            avgDailyFollowUps = 10.0,
            avgDailyProspects = 6.0,
            avgReadingMinutes = 45.0
        )
        assertTrue(high.nextIncomeTargetBdt > 600_000L)
        assertTrue(high.nextTeamTargetCount > 300L)
    }

    @Test
    fun filterUsersOverOneMonth_filtersCorrectlyByBdtDate() {
        val today = LocalDate.of(2026, 12, 17)
        val analytics = listOf(
            GwenUserAnalytics(uid = "u1", userName = "নতুন", joiningDateBdt = "2026-12-01", activeMonths = 0L),
            GwenUserAnalytics(uid = "u2", userName = "পুরোনো", joiningDateBdt = "2026-11-10", activeMonths = 0L, overallSuccessPct = 78.0),
            GwenUserAnalytics(uid = "u3", userName = "অ্যাক্টিভ ২ মাস", joiningDateBdt = "2026-10-01", activeMonths = 2L, overallSuccessPct = 85.0)
        )
        val filtered = GwenAvatarProgressionPolicy.filterUsersOverOneMonth(analytics, today)
        assertEquals(listOf("u3", "u2"), filtered.map { it.uid })
    }

    @Test
    fun easterEggEngine_avoidsImmediateRepeatsAndTriggersStudyingCooldownWithin90Seconds() {
        val templates = listOf(
            GwenTemplate(
                id = "t_male_1",
                docId = "t_male_1",
                kind = "EASTER_EGG",
                targetGender = "MALE",
                minLevel = 1L,
                maxLevel = 4L,
                easterStage = 1L,
                body = "{name}, আজকের কলগুলো সময়মতো শেষ করুন!",
                isActive = true,
                isVerified = true
            ),
            GwenTemplate(
                id = "t_male_2",
                docId = "t_male_2",
                kind = "EASTER_EGG",
                targetGender = "MALE",
                minLevel = 1L,
                maxLevel = 4L,
                easterStage = 2L,
                body = "{name}, দ্বিতীয় ধাপের ফলোআপে মন দিন!",
                isActive = true,
                isVerified = true
            ),
            GwenTemplate(
                id = "t_unverified",
                docId = "t_unverified",
                kind = "EASTER_EGG",
                targetGender = "ALL",
                minLevel = 1L,
                maxLevel = 4L,
                easterStage = 3L,
                body = "এটি অ-ভেরিফাইড ড্রাফট!",
                isActive = true,
                isVerified = false
            )
        )
        val startAnalytics = GwenUserAnalytics(uid = "u1", userName = "রাফি", gender = "MALE")
        val now = 1_700_000_000_000L

        val first = GwenEasterEggEngine.triggerDoubleTap(
            analytics = startAnalytics,
            userName = "রাফি",
            userGender = "MALE",
            gwenLevel = 2,
            geminiEasterTemplates = templates,
            todayIsoBdt = "2026-12-17",
            nowEpochMs = now
        )
        assertFalse(first.isStudyingCooldown)
        assertEquals("t_male_1", first.templateId)

        // ৩০ সেকেন্ডের মধ্যে আবার ডাবল ক্লিক করলে পড়াশোনার বিরক্তি দেখাবে
        val tooFast = GwenEasterEggEngine.triggerDoubleTap(
            analytics = first.updatedAnalytics,
            userName = "রাফি",
            userGender = "MALE",
            gwenLevel = 2,
            geminiEasterTemplates = templates,
            todayIsoBdt = "2026-12-17",
            nowEpochMs = now + 30_000L
        )
        assertTrue(tooFast.isStudyingCooldown)
        assertEquals("studying_cooldown", tooFast.templateId)

        // ২ মিনিট পরে ট্যাপ করলে পুনরাবৃত্তি না করে পরের আনসিন বার্তা দেখাবে
        val second = GwenEasterEggEngine.triggerDoubleTap(
            analytics = tooFast.updatedAnalytics,
            userName = "রাফি",
            userGender = "MALE",
            gwenLevel = 2,
            geminiEasterTemplates = templates,
            todayIsoBdt = "2026-12-17",
            nowEpochMs = now + 150_000L
        )
        assertFalse(second.isStudyingCooldown)
        assertNotEquals(first.templateId, second.templateId)
        assertEquals("t_male_2", second.templateId)
    }

    @Test
    fun quotaCalibrator_deduplicatesDailyTeacherRunAndEnforces80PercentTarget() {
        val stateFresh = GwenSystemState(
            lastRunDateBdt = "2026-12-16",
            lastRunId = "2026-12-16",
            quotaDateBdt = "2026-12-17",
            dailyCallCount = 5L,
            detectedDailyLimit = 50L,
            safeDailyTarget = 40L
        )
        assertTrue(GeminiQuotaCalibrator.shouldRunDailyTeacher(stateFresh, null, "2026-12-17"))

        // আজকে ইতিমধ্যে সম্পন্ন হলে আর চলবে না
        val alreadyRan = stateFresh.copy(lastRunDateBdt = "2026-12-17", lastRunId = "2026-12-17")
        assertFalse(GeminiQuotaCalibrator.shouldRunDailyTeacher(alreadyRan, null, "2026-12-17"))
        val completedRunDoc = GwenDailyRun(runDateBdt = "2026-12-17", status = "COMPLETED")
        assertFalse(GeminiQuotaCalibrator.shouldRunDailyTeacher(stateFresh, completedRunDoc, "2026-12-17"))

        // 429 হিট হলে ডাইনামিক ৮০% টার্গেট হিসাব করবে (floor(detected * 0.80))
        val after429 = GeminiQuotaCalibrator.recordApiOutcome(
            state = stateFresh.copy(dailyCallCount = 9L),
            todayIsoBdt = "2026-12-17",
            hit429 = true
        )
        assertEquals(10L, after429.detectedDailyLimit)
        assertEquals(8L, after429.safeDailyTarget)
        assertFalse(GeminiQuotaCalibrator.hasQuotaRemaining(after429, "2026-12-17"))
    }

    @Test
    fun accountingCyclePolicy_preservesNovemberOnlyHistoryAndDecemberActiveCycle() {
        val settings = AppSettings(
            cycleEndDay = 15L,
            currentCycleStartDateBdt = "2026-12-16",
            currentCycleEndDateBdt = "2027-01-15",
            cycleHistory = listOf(
                BusinessCycleEntry(
                    monthKey = AccountingCyclePolicy.NOV_2026_MONTH_KEY,
                    startDateBdt = AccountingCyclePolicy.NOV_2026_START_BDT,
                    endDateBdt = AccountingCyclePolicy.NOV_2026_END_BDT
                ).toMap()
            )
        )
        val resolved = AccountingCyclePolicy.resolveCycleState(
            settings = settings,
            nowEpochMs = AccountingCyclePolicy.startOfBdtDayEpochMs(LocalDate.of(2026, 12, 17))
        )
        assertEquals("2026-12", resolved.activeMonthKey)
        assertEquals(LocalDate.of(2026, 12, 16), resolved.activeStart)
        assertEquals(LocalDate.of(2027, 1, 15), resolved.activeEnd)
        assertEquals(listOf("2026-11"), resolved.closedHistory.map { it.monthKey })
    }

    @Test
    fun gwenLiveInsightEngine_identifiesSamvabyaGrahokAndHonestProspectGap() {
        val today = LocalDate.of(2026, 12, 17)
        val todayIso = BangladeshTime.formatDateIso(today)
        val threeDaysAgoIso = BangladeshTime.formatDateIso(today.minusDays(3))
        val sixDaysAgoIso = BangladeshTime.formatDateIso(today.minusDays(6))

        // ১ জন প্ল্যান শো সম্পন্ন প্রস্পেক্ট => "সম্ভাব্য গ্রাহক" হিসেবে শনাক্ত হবে
        val samvabyaProspect = Prospect(
            id = "p_sg",
            namePrimary = "তারেক রহমান",
            status = "PLAN_SHOWN",
            followUpDateBdt = threeDaysAgoIso,
            createdDateBdt = sixDaysAgoIso
        )
        assertTrue(GwenLiveInsightEngine.isSamvabyaGrahok(samvabyaProspect))
        assertEquals("সম্ভাব্য গ্রাহক", GwenLiveInsightEngine.prospectRoleTermBn(samvabyaProspect))

        val leadProspect = Prospect(
            id = "p_lead",
            namePrimary = "সুমন",
            status = "NEW",
            followUpDateBdt = todayIso,
            createdDateBdt = todayIso
        )
        assertFalse(GwenLiveInsightEngine.isSamvabyaGrahok(leadProspect))
        assertEquals("প্রসপেক্ট", GwenLiveInsightEngine.prospectRoleTermBn(leadProspect))

        // আজকে নতুন প্রস্পেক্ট যোগ করা থাকলে গ্যাপ বার্তা দেখানো যাবে না
        assertEquals(0L, GwenLiveInsightEngine.computeDaysSinceLastNewProspect(listOf(samvabyaProspect, leadProspect), sixDaysAgoIso, today))
        val insightsWithTodayProspect = GwenLiveInsightEngine.buildHeaderInsights(
            userName = "রাফি",
            userGender = "MALE",
            gwenLevel = 1,
            joiningDateBdt = sixDaysAgoIso,
            prospects = listOf(samvabyaProspect, leadProspect),
            activityLogs = emptyList(),
            todayAttendance = null,
            todayDate = today,
            nowHourBdt = 10
        )
        assertTrue(insightsWithTodayProspect.none { it.tone == GwenLiveInsightEngine.InsightTone.PROSPECT_GAP })
        assertTrue(insightsWithTodayProspect.any { it.subtitleBn.contains("তারেক রহমান (সম্ভাব্য গ্রাহক)") && it.subtitleBn.contains("৩ দিন") })

        // ৬ দিন নতুন প্রস্পেক্ট না থাকলে তবেই "গত কয়েকদিন..." বার্তা দেখাবে
        val insightsWithGap = GwenLiveInsightEngine.buildHeaderInsights(
            userName = "রাফি",
            userGender = "MALE",
            gwenLevel = 1,
            joiningDateBdt = sixDaysAgoIso,
            prospects = listOf(samvabyaProspect),
            activityLogs = emptyList(),
            todayAttendance = null,
            todayDate = today,
            nowHourBdt = 10
        )
        assertTrue(insightsWithGap.any { it.id == "prospect_gap_many" && it.subtitleBn.contains("গত কয়েকদিন") })

        val cardThought = GwenLiveInsightEngine.buildCardLiveThought(
            userName = "রাফি",
            userGender = "MALE",
            gwenLevel = 1,
            joiningDateBdt = sixDaysAgoIso,
            prospects = listOf(samvabyaProspect),
            activityLogs = emptyList(),
            todayAttendance = null,
            analytics = null,
            randomSeed = 1L,
            todayDate = today
        )
        assertTrue(cardThought.isNotBlank())
    }

    @Test
    fun reconcileIq_andNoDataMetrics_areStrictlyConsistent() {
        val runs = listOf(
            GwenDailyRun(runId = "r1", runDateBdt = "2026-12-15", status = "COMPLETED", iqDelta = 2.5),
            GwenDailyRun(runId = "r2", runDateBdt = "2026-12-16", status = "FAILED", iqDelta = 5.0),
            GwenDailyRun(runId = "r3", runDateBdt = "2026-12-17", status = "COMPLETED", iqDelta = 3.0)
        )
        assertEquals(5.5, GwenAvatarProgressionPolicy.reconcileIqFromDailyRuns(runs), 0.0001)
        assertEquals("IQ ৫.৫", GwenAvatarProgressionPolicy.formatIqBadgeTextBn(5.5))

        val emptyMetrics = GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(
            listOf(GwenUserAnalytics(uid = "u1", userName = "নতুন", hasTrackedData = false))
        )
        assertFalse(emptyMetrics.hasAnyData)
        assertEquals(
            "তথ্য নেই / গণনাধীন",
            GwenAvatarProgressionPolicy.formatMetricPctOrNoDataBn(emptyMetrics.avgSuccessPct, emptyMetrics.hasAnyData)
        )

        val photoReaction = GwenEasterEggEngine.triggerPhotoReaction(
            analytics = GwenUserAnalytics(uid = "u1"),
            userName = "রাফি",
            userGender = "MALE",
            gwenLevel = 2,
            gwenAgeYears = 14
        )
        assertTrue(photoReaction.reactionText.isNotBlank())
    }

    @Test
    fun iqEvaluator_enforcesMax160AgeCapZeroDeltaOnDuplicateAndControlledDecay() {
        assertEquals(160.0, GwenIqEvaluator.MAX_IQ, 0.001)
        assertTrue(GwenIqEvaluator.iqCapForAgeYears(7) < GwenIqEvaluator.iqCapForAgeYears(20))
        assertEquals(160.0, GwenIqEvaluator.iqCapForAgeYears(25), 0.001)

        val templates = listOf(
            GwenTemplate(id = "t1", kind = "NOTIFICATION", title = "ফলোআপ", body = "আজকের কল করুন", isVerified = true)
        )
        val first = GwenIqEvaluator.evaluateCapabilityIq(
            currentIq = 20.0,
            ageYears = 10,
            previousDataSignature = "",
            templates = templates,
            analytics = emptyList(),
            feedback = emptyList(),
            recentRuns = emptyList()
        )
        assertFalse(first.isDuplicateDataRun)

        // একই ডেটা সিগনেচারে পুনরায় রান করলে IQ পরিবর্তন অবশ্যই ০.০ হবে
        val duplicate = GwenIqEvaluator.evaluateCapabilityIq(
            currentIq = first.finalIq,
            ageYears = 10,
            previousDataSignature = first.dataSignature,
            templates = templates,
            analytics = emptyList(),
            feedback = emptyList(),
            recentRuns = emptyList()
        )
        assertTrue(duplicate.isDuplicateDataRun)
        assertEquals(0.0, duplicate.iqDelta, 0.0001)
        assertEquals(first.finalIq, duplicate.finalIq, 0.0001)

        // নিয়ন্ত্রিত পতন (সর্বোচ্চ ১০% বা ন্যূনতম ১.০ পয়েন্ট)
        val decayEval = GwenIqEvaluator.evaluateCapabilityIq(
            currentIq = 80.0,
            ageYears = 10,
            previousDataSignature = "different_sig",
            templates = emptyList(),
            analytics = emptyList(),
            feedback = emptyList(),
            recentRuns = emptyList()
        )
        assertTrue(decayEval.iqDelta <= 0.0)
        assertTrue(decayEval.finalIq >= 72.0) // সর্বোচ্চ ১০% পতন
    }

    @Test
    fun moodEngine_andDuplicateMinuteGuard_workAccurately() {
        val angry = GwenMoodEngine.evaluateFromUserActivity(
            userName = "রাফি",
            userGender = "MALE",
            gwenAgeYears = 7,
            gwenLevel = 1,
            activeRoute = "home",
            prospects = emptyList(),
            todayAttendance = null,
            todayReadingMinutes = 0,
            recentSpamTapCount = 4
        )
        assertEquals(GwenMoodEngine.GwenMood.ANGRY, angry.mood)

        val now = 1_700_000_120_000L
        assertTrue(GeminiQuotaCalibrator.isDuplicateSameMinuteRun(now - 5_000L, now))
        assertFalse(GeminiQuotaCalibrator.isDuplicateSameMinuteRun(now - 65_000L, now))
    }

    @Test
    fun iqEvaluator_exactSevenWeightsSumToOneAndDedupTemplates() {
        val sumWeights = GwenIqEvaluator.WEIGHT_DICTIONARY_DIVERSITY +
            GwenIqEvaluator.WEIGHT_WORK_EFFICIENCY +
            GwenIqEvaluator.WEIGHT_LEARNING_DELTA +
            GwenIqEvaluator.WEIGHT_INTENT_COMPREHENSION +
            GwenIqEvaluator.WEIGHT_LIMIT_FALLBACK +
            GwenIqEvaluator.WEIGHT_REGRESSION_PENALTY +
            GwenIqEvaluator.WEIGHT_STEP_SAVINGS
        assertEquals(1.0, sumWeights, 0.0001)

        val dupTemplates = listOf(
            GwenTemplate(id = "t1", kind = "NOTIFICATION", triggerType = "FOLLOWUP_DUE", targetGender = "ALL", body = "আজকের কল করুন!", isVerified = false),
            GwenTemplate(id = "t2", kind = "NOTIFICATION", triggerType = "FOLLOWUP_DUE", targetGender = "ALL", body = "আজকের  কল করুন", isVerified = true)
        )
        val dedup = GwenLexiconAndFileStore.deduplicateTemplates(dupTemplates)
        assertEquals(1, dedup.size)
        assertTrue(dedup.first().isVerified)
        assertEquals(10, com.example.data.remote.GwenGeminiTeacherService.MAX_CHAT_ATTACHMENTS)
    }

    @Test
    fun lexiconAndManagedFileHasher_deduplicatesCanonically() {
        val h1 = GwenDedupHasher.canonicalLexiconHash("ফলোআপ", "FOLLOWUP")
        val h2 = GwenDedupHasher.canonicalLexiconHash("  ফলোআপ  ", "followup")
        assertEquals(h1, h2)
        val r1 = GwenDedupHasher.canonicalRuleHash("সকাল ৮টায় চেক-ইন!")
        val r2 = GwenDedupHasher.canonicalRuleHash("সকাল ৮টায় চেক-ইন")
        assertEquals(r1, r2)
    }

    @Test
    fun noAgeSanitizer_andMoodEngine_neverLeakAgeOrGwenLabel() {
        val sanitized = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(
            "আমি (৭ বছর) বলছি: ৭ বছরের অভিজ্ঞতায় বলছি: আজকের ফলোআপ করুন।"
        )
        assertFalse(sanitized.contains("৭ বছর"))
        assertFalse(sanitized.contains("অভিজ্ঞতায়"))
        assertTrue(sanitized.contains("ফলোআপ"))

        val normalMood = GwenMoodEngine.evaluateFromUserActivity(
            userName = "রাফি",
            userGender = "MALE",
            gwenAgeYears = 7,
            gwenLevel = 1,
            activeRoute = "home",
            prospects = emptyList(),
            todayAttendance = null,
            todayReadingMinutes = 0,
            recentSpamTapCount = 0
        )
        assertFalse(normalMood.notepadTextBn.contains("G.W.E.N"))
        assertFalse(normalMood.notepadTextBn.contains("৭"))
        assertFalse(normalMood.notepadTextBn.contains("বছর"))

        val (_, spamText) = GwenMoodEngine.buildBubbleTapReaction(
            userName = "রাফি",
            userGender = "MALE",
            gwenAgeYears = 7,
            gwenLevel = 1,
            tapStreak = 5,
            dueFollowUpCount = 2,
            addedTodayCount = 0
        )
        assertFalse(spamText.contains("৭ বছর"))
        assertFalse(spamText.contains("বছর"))
    }

    @Test
    fun smartTipScheduler_prioritizesWeakUsersAndValidatesGeminiPlan() {
        val users = listOf(
            GwenSmartTipScheduler.TipUserContext(
                uid = "u_strong",
                name = "শক্তিশালী",
                followUpRatePct = 90.0,
                readingConsistencyPct = 80.0,
                attendanceRatePct = 95.0,
                overallSuccessPct = 88.0,
                hasTrackedData = true
            ),
            GwenSmartTipScheduler.TipUserContext(
                uid = "u_weak",
                name = "নতুন",
                followUpRatePct = 20.0,
                readingConsistencyPct = 30.0,
                attendanceRatePct = 40.0,
                overallSuccessPct = 28.0,
                hasTrackedData = true
            )
        )
        val plan = GwenSmartTipScheduler.buildAnalyticsPlan(
            title = "সময়মতো ফলোআপ কল করার কৌশল",
            details = "গ্রাহকদের সাথে নিয়মিত ফলোআপ কল রাখুন।",
            baseDateIso = "2026-12-19",
            users = users
        )
        assertEquals("GWEN_ANALYTICS", plan.plannedBy)
        assertEquals("u_weak", plan.decisions.first().uid)
        assertEquals("2026-12-19", plan.decisions.first().deliveryDateBdt)
        assertTrue(plan.decisions.all { it.sendHourBdt in 7..21 })

        val validated = GwenSmartTipScheduler.mergeValidatedGeminiDecisions(
            rawDecisions = listOf(
                GwenSmartTipScheduler.TipDispatchDecision("unknown_uid", "2026-12-19", 10, "ভুয়া"),
                GwenSmartTipScheduler.TipDispatchDecision("u_weak", "2026-12-01", 23, "ফলোআপ ঘাটতি")
            ),
            summaryFromGemini = "ফলোআপ টিপস সূচি",
            title = "ফলোআপ কৌশল",
            details = "কল দিন",
            baseDateIso = "2026-12-19",
            users = users
        )
        assertEquals("GEMINI_TAUGHT", validated.plannedBy)
        assertFalse(validated.datesByUid.containsKey("unknown_uid"))
        assertEquals("2026-12-19", validated.datesByUid["u_weak"])
        assertEquals(21, validated.hoursByUid["u_weak"])
        assertTrue(validated.datesByUid.containsKey("u_strong"))
    }

    @Test
    fun notificationEmotionResolver_andDrawableMapping_matchEveryMood() {
        val drawables = setOf(
            GwenMoodEngine.drawableForMood(GwenMoodEngine.GwenMood.HAPPY),
            GwenMoodEngine.drawableForMood(GwenMoodEngine.GwenMood.ENCOURAGING),
            GwenMoodEngine.drawableForMood(GwenMoodEngine.GwenMood.SERIOUS),
            GwenMoodEngine.drawableForMood(GwenMoodEngine.GwenMood.ANGRY),
            GwenMoodEngine.drawableForMood(GwenMoodEngine.GwenMood.NORMAL)
        )
        assertEquals(5, drawables.size)
        assertEquals(
            GwenMoodEngine.drawableForMood(GwenMoodEngine.GwenMood.NORMAL),
            GwenMoodEngine.drawableForMood(GwenMoodEngine.GwenMood.THINKING)
        )

        assertEquals(
            GwenMoodEngine.GwenMood.ANGRY,
            GwenMoodEngine.resolveEmotionForNotification(
                type = "GWEN_COACH",
                triggerType = "FOLLOWUP_DUE",
                dueCount = 6,
                isCheckedIn = false
            )
        )
        assertEquals(
            GwenMoodEngine.GwenMood.ANGRY,
            GwenMoodEngine.resolveEmotionForNotification(
                type = "ADMIN_ALERT",
                title = "জরুরি সতর্কতা",
                body = "অবহেলা করা যাবে না"
            )
        )
        assertEquals(
            GwenMoodEngine.GwenMood.SERIOUS,
            GwenMoodEngine.resolveEmotionForNotification(
                type = "GWEN_COACH",
                triggerType = "CHECKIN_PUSH",
                dueCount = 1,
                isCheckedIn = false
            )
        )
        assertEquals(
            GwenMoodEngine.GwenMood.HAPPY,
            GwenMoodEngine.resolveEmotionForNotification(
                type = "ACHIEVEMENT",
                title = "অভিনন্দন!",
                body = "দারুণ কাজ সম্পন্ন হয়েছে।"
            )
        )
        assertEquals(
            GwenMoodEngine.GwenMood.ENCOURAGING,
            GwenMoodEngine.resolveEmotionForNotification(
                type = "SCHOOL_TIP",
                title = "নতুন টিপস: ফলোআপ কৌশল",
                body = "শিখুন ও এগিয়ে যান।"
            )
        )
        assertEquals(
            GwenMoodEngine.GwenMood.NORMAL,
            GwenMoodEngine.resolveEmotionForNotification(
                type = "MESSAGE",
                title = "সাধারণ বার্তা",
                body = "হ্যালো"
            )
        )
    }

    @Test
    fun gwenMasterEngine_enforcesAdminQuietHoursAndNeverInventsFakeAlerts() {
        assertFalse(GwenMasterEngine.shouldRunAutonomousCheckNow(hourBdt = 6, isAdmin = true, isActive = true))
        assertTrue(GwenMasterEngine.shouldRunAutonomousCheckNow(hourBdt = 7, isAdmin = true, isActive = true))
        assertTrue(GwenMasterEngine.shouldRunAutonomousCheckNow(hourBdt = 22, isAdmin = true, isActive = true))
        assertFalse(GwenMasterEngine.shouldRunAutonomousCheckNow(hourBdt = 23, isAdmin = true, isActive = true))
        assertFalse(GwenMasterEngine.shouldRunAutonomousCheckNow(hourBdt = 10, isAdmin = false, isActive = true))
        assertFalse(GwenMasterEngine.shouldRunAutonomousCheckNow(hourBdt = 10, isAdmin = true, isActive = false))

        // কোনো বাস্তব ডেটা বা সমস্যা না থাকলে null ফেরত দেবে (ভুয়া অ্যালার্ট বানাবে না)
        assertEquals(
            null,
            GwenMasterEngine.evaluateRealAdminAlert(
                overdueProspectsCount = 0,
                pendingAgentsNotCheckedIn = 0,
                totalTrackedActiveUsers = 0,
                unreadAdminAlerts = 0,
                todayIsoBdt = "2026-12-20"
            )
        )
        assertEquals(
            null,
            GwenMasterEngine.evaluateRealAdminAlert(
                overdueProspectsCount = 1,
                pendingAgentsNotCheckedIn = 0,
                totalTrackedActiveUsers = 5,
                unreadAdminAlerts = 0,
                todayIsoBdt = "2026-12-20"
            )
        )

        val angryInsight = GwenMasterEngine.evaluateRealAdminAlert(
            overdueProspectsCount = 6,
            pendingAgentsNotCheckedIn = 3,
            totalTrackedActiveUsers = 5,
            unreadAdminAlerts = 0,
            todayIsoBdt = "2026-12-20"
        )
        assertEquals(GwenMoodEngine.GwenMood.ANGRY, angryInsight?.mood)
        assertTrue(angryInsight!!.body.contains("৬"))
        assertTrue(angryInsight.body.contains("৩"))

        val seriousInsight = GwenMasterEngine.evaluateRealAdminAlert(
            overdueProspectsCount = 2,
            pendingAgentsNotCheckedIn = 1,
            totalTrackedActiveUsers = 4,
            unreadAdminAlerts = 0,
            todayIsoBdt = "2026-12-20"
        )
        assertEquals(GwenMoodEngine.GwenMood.SERIOUS, seriousInsight?.mood)

        val thinkingInsight = GwenMasterEngine.evaluateRealAdminAlert(
            overdueProspectsCount = 0,
            pendingAgentsNotCheckedIn = 0,
            totalTrackedActiveUsers = 4,
            unreadAdminAlerts = 2,
            todayIsoBdt = "2026-12-20"
        )
        assertEquals(GwenMoodEngine.GwenMood.THINKING, thinkingInsight?.mood)
    }

    @Test
    fun gwenMidnightWorker_computesExactDelayToNextMidnightBdt() {
        val nowBdt = java.time.ZonedDateTime.of(2026, 12, 20, 23, 0, 0, 0, com.example.domain.time.BangladeshTime.ZONE_DHAKA)
        val delayMs = GwenMidnightTrainingWorker.computeDelayToNextMidnightBdtMs(nowBdt)
        assertEquals(60L * 60L * 1_000L, delayMs)

        val morningBdt = java.time.ZonedDateTime.of(2026, 12, 20, 0, 15, 0, 0, com.example.domain.time.BangladeshTime.ZONE_DHAKA)
        val delayMorning = GwenMidnightTrainingWorker.computeDelayToNextMidnightBdtMs(morningBdt)
        assertEquals((23L * 60L + 45L) * 60L * 1_000L, delayMorning)
    }

    @Test
    fun moodAndDedupRules_strictlyBlockCrossMoodPraiseAndNormalizeCanonically() {
        // ANNOYED/SULKY/ANGRY মুডে প্রশংসামূলক শব্দ সম্পূর্ণ নিষিদ্ধ
        val forbiddenSamples = listOf(
            "সাবাস! দারুণ কাজ করেছ।",
            "শাবাশ!",
            "হাই-ফাইভ!",
            "বাহ তুমি তো দারুণ!",
            "আমি জানতাম তুমি পারবে।",
            "অভিনন্দন!",
            "অসাধারণ ও চমৎকার!"
        )
        forbiddenSamples.forEach { text ->
            assertTrue("Expected praise/encouragement detection for: $text", GwenMoodAndDedupRules.containsProudOrEncouragementPhrase(text))
            assertFalse(
                "ANNOYED must reject: $text",
                GwenMoodAndDedupRules.isDialogueAllowedForMoodAndSituation(
                    textBn = text,
                    itemMood = "ANNOYED",
                    allowedSituations = listOf("TAP_ANNOYED"),
                    activeMood = "ANNOYED",
                    activeSituation = "TAP_ANNOYED"
                )
            )
            assertFalse(
                "SULKY must reject: $text",
                GwenMoodAndDedupRules.isSafeForDeclaredMood(text, "SULKY")
            )
        }

        // "হাই-ফাইভ!" ও "সাবাস!" শুধুই FOLLOWUP_DONE/TASK_COMPLETED + PROUD/HAPPY হলে অনুমোদিত
        assertFalse(
            GwenMoodAndDedupRules.isDialogueAllowedForMoodAndSituation(
                textBn = "হাই-ফাইভ!",
                itemMood = "PLAYFUL",
                allowedSituations = listOf("TAP_PLAYFUL"),
                activeMood = "PLAYFUL",
                activeSituation = "TAP_PLAYFUL"
            )
        )
        assertTrue(
            GwenMoodAndDedupRules.isDialogueAllowedForMoodAndSituation(
                textBn = "হাই-ফাইভ! দারুণ শেষ করেছ।",
                itemMood = "PROUD",
                allowedSituations = listOf("FOLLOWUP_DONE"),
                activeMood = "PROUD",
                activeSituation = "FOLLOWUP_DONE"
            )
        )
        assertTrue(
            GwenMoodAndDedupRules.isDialogueAllowedForMoodAndSituation(
                textBn = "সাবাস!",
                itemMood = "HAPPY",
                allowedSituations = listOf("TASK_COMPLETED"),
                activeMood = "HAPPY",
                activeSituation = "TASK_COMPLETED"
            )
        )

        // রাগের নিরাপদ কথা অবশ্যই অনুমোদিত
        assertTrue(
            GwenMoodAndDedupRules.isDialogueAllowedForMoodAndSituation(
                textBn = "বারবার খোঁচাবে না, কাজটা আগে শেষ করো।",
                itemMood = "ANNOYED",
                allowedSituations = listOf("TAP_ANNOYED"),
                activeMood = "ANNOYED",
                activeSituation = "TAP_ANNOYED"
            )
        )

        // ক্যানোনিকাল নরমালাইজার (Unicode NFC, জিরো-উইডথ, অতিরিক্ত স্পেস ও বাংলা দাঁড়ি)
        val a = GwenMoodAndDedupRules.normalizeStrict("  ফলোআপ\u200B  করো।  ")
        val b = GwenMoodAndDedupRules.normalizeStrict("ফলোআপ করো!")
        assertEquals(a, b)
    }

    @Test
    fun purpleMagicGlow_scalesByBothAgeAndIqFrom7To20Plus() {
        val age7Low = GwenMoodAndDedupRules.computeMagicGlowProfile(ageYears = 7, iqScore = 0.0)
        assertFalse(age7Low.showHandGlow)
        assertEquals(0f, age7Low.handGlowIntensity, 0.0001f)
        assertEquals(4, age7Low.sparkCount)

        val age8 = GwenMoodAndDedupRules.computeMagicGlowProfile(ageYears = 8, iqScore = 2.0)
        assertTrue(age8.showHandGlow)
        assertTrue(age8.handGlowIntensity > 0f)
        assertTrue(age8.auraIntensity > age7Low.auraIntensity)

        val age14 = GwenMoodAndDedupRules.computeMagicGlowProfile(ageYears = 14, iqScore = 60.0)
        assertTrue(age14.auraIntensity > age8.auraIntensity)
        assertTrue(age14.sparkCount > age8.sparkCount)

        val age20Max = GwenMoodAndDedupRules.computeMagicGlowProfile(ageYears = 20, iqScore = 160.0)
        assertTrue(age20Max.showHandGlow)
        assertEquals(1.0f, age20Max.auraIntensity, 0.0001f)
        assertEquals(28, age20Max.sparkCount)
        assertEquals(1.0f, age20Max.handGlowIntensity, 0.0001f)
    }

    @Test
    fun pointIqEngine_enforcesExactPointDeltasAgeCapsAndSuccessRateFormula() {
        assertEquals(100.0, GwenPointIqEngine.maxIqForAge(7), 0.0001)
        assertEquals(100.0, GwenPointIqEngine.maxIqForAge(12), 0.0001)
        assertEquals(140.0, GwenPointIqEngine.maxIqForAge(13), 0.0001)
        assertEquals(140.0, GwenPointIqEngine.maxIqForAge(15), 0.0001)
        assertEquals(160.0, GwenPointIqEngine.maxIqForAge(16), 0.0001)
        assertEquals(160.0, GwenPointIqEngine.maxIqForAge(25), 0.0001)

        // IQ = (totalPoints * 0.1) বয়সভিত্তিক ক্যাপসহ
        assertEquals(100.0, GwenPointIqEngine.computeIqFromPoints(1500.0, ageYears = 10), 0.0001)
        assertEquals(140.0, GwenPointIqEngine.computeIqFromPoints(1500.0, ageYears = 14), 0.0001)
        assertEquals(150.0, GwenPointIqEngine.computeIqFromPoints(1500.0, ageYears = 18), 0.0001)
        assertEquals(160.0, GwenPointIqEngine.computeIqFromPoints(2000.0, ageYears = 20), 0.0001)

        // Success Rate (%) = (successfulActions / totalSentNotifications) * 100
        assertEquals(0.0, GwenPointIqEngine.computeSuccessRatePct(0, 0), 0.0001)
        assertEquals(60.0, GwenPointIqEngine.computeSuccessRatePct(3, 5), 0.0001)

        // ইন-মেমরি ইঞ্জিন পয়েন্ট যাচাই (+0.01, +0.05, +0.15, -0.05, +0.20, +0.10, -0.02)
        val engine = GwenPointIqEngine(prefs = null, ageYearsProvider = { 10 })
        engine.recordWordsLearned(10)          // +0.10
        engine.recordSentencesLearned(4)       // +0.20 -> 0.30
        engine.recordSelfSentenceApproved()    // +0.15 -> 0.45
        engine.recordSelfSentenceRejected()    // -0.05 -> 0.40
        engine.recordNotificationSent(4)
        engine.recordNotificationOutcomeOnTime()  // +0.20 -> 0.60
        engine.recordNotificationOutcomeBuffer()  // +0.10 -> 0.70
        engine.recordNotificationIgnored()        // +0.00 -> 0.70
        engine.recordNotificationDismissedOrMuted() // -0.02 -> 0.68
        val snap = engine.refresh(ageYears = 10)
        assertEquals(0.68, snap.totalPoints, 0.0001)
        assertEquals(0.07, snap.iqScore, 0.001) // 0.68 * 0.1 = 0.068 -> roundTwo = 0.07
        assertEquals(50.0, snap.successRatePct, 0.001) // 2 / 4 = 50%

        // নেগেটিভ ফ্লোর ০.০
        val negEngine = GwenPointIqEngine(prefs = null, ageYearsProvider = { 7 })
        val floored = negEngine.recordSelfSentenceRejected()
        assertEquals(0.0, floored.totalPoints, 0.0001)
        assertEquals(0.0, floored.iqScore, 0.0001)
    }

    @Test
    fun quotaManager_computes8020BudgetAndResetsOnNewBdtDate() {
        assertEquals(16, GwenDailyQuotaManager.computeAutoBudget(20))
        assertEquals(4, GwenDailyQuotaManager.computeAutoBudget(5))
        var fakeDate = "2026-12-20"
        val mgr = GwenDailyQuotaManager(
            prefs = null,
            todayIsoProvider = { fakeDate },
            nowTimeBdtProvider = { "2026-12-20 12:00 AM BDT" }
        )
        mgr.setDailyApiLimit(10) // autoBudget = 8, reserve = 2
        assertEquals(8, mgr.getSnapshot().autoBudget)
        assertEquals(2, mgr.getSnapshot().manualReserve)
        repeat(8) {
            assertTrue(mgr.canRunAutoTraining())
            mgr.recordSuccessfulApiCall(isAutoTraining = true, addedWords = 2, addedSentences = 1)
        }
        assertFalse(mgr.canRunAutoTraining())
        assertTrue(mgr.canRunManualOrChat()) // ২০% ম্যানুয়াল/চ্যাট সংরক্ষিত!
        mgr.recordSuccessfulApiCall(isAutoTraining = false)
        mgr.recordSuccessfulApiCall(isAutoTraining = false)
        assertFalse(mgr.canRunManualOrChat())

        // নতুন BDT দিনে কাউন্টার স্বয়ংক্রিয়ভাবে রিসেট হয়
        fakeDate = "2026-12-21"
        val reset = mgr.getSnapshot()
        assertEquals(0, reset.todayApiUsed)
        assertEquals(0, reset.todayNewWords)
        assertEquals(0, reset.todayNewSentences)
        assertEquals(10, reset.dailyApiLimit)
        assertTrue(reset.canRunAuto)
    }

    @Test
    fun moodEngine_neverEmitsStaticNotepadBadgesNextToGwen() {
        val today = LocalDate.of(2026, 12, 20)
        listOf("home", "prospects", "add_prospect", "admin_gwen", "school", "team", "challenge", "personal_dashboard").forEach { route ->
            val st = GwenMoodEngine.evaluateFromUserActivity(
                userName = "রাফি",
                userGender = "MALE",
                gwenAgeYears = 7,
                gwenLevel = 1,
                activeRoute = route,
                prospects = emptyList(),
                todayAttendance = null,
                todayReadingMinutes = 0,
                recentSpamTapCount = 0,
                todayDate = today
            )
            assertEquals("Static notepad badge must be empty on $route", "", st.notepadTextBn)
        }
    }

    @Test
    fun speechLinkResolver_buildsRealProspectLinksAndResolvesRoutesSafely() {
        val today = LocalDate.of(2026, 12, 20)
        val planShown = Prospect(
            id = "p_101",
            namePrimary = "কামাল উদ্দিন",
            status = "PLAN_SHOWN",
            createdDateBdt = "2026-12-10",
            lastCallDateBdt = "2026-12-12"
        )
        val s1 = GwenSpeechLinkResolver.buildDynamicProactiveSpeech(
            prospects = listOf(planShown),
            isCheckedIn = true,
            dueFollowUpCount = 1,
            todayDate = today
        )
        assertTrue(s1 != null)
        assertTrue(s1!!.textBn.contains("কামাল উদ্দিন"))
        assertTrue(s1.textBn.contains("প্ল্যান দেখেছে"))
        assertEquals("prospect_detail", s1.targetRoute)
        assertEquals("p_101", s1.targetId)
        assertEquals("prospect_detail/p_101", GwenSpeechLinkResolver.resolveNavRoute(s1.targetRoute, s1.targetId))

        val stale = Prospect(
            id = "p_202",
            namePrimary = "রহিম মিয়া",
            status = "NEW",
            createdDateBdt = "2026-12-01",
            lastCallDateBdt = "2026-12-05"
        )
        val s2 = GwenSpeechLinkResolver.buildDynamicProactiveSpeech(
            prospects = listOf(stale),
            isCheckedIn = true,
            dueFollowUpCount = 0,
            todayDate = today
        )
        assertTrue(s2 != null)
        assertTrue(s2!!.textBn.contains("রহিম মিয়া"))
        assertTrue(s2.textBn.contains("অনেকদিন যাবত যোগাযোগ"))
        assertEquals("prospect_detail/p_202", GwenSpeechLinkResolver.resolveNavRoute(s2.targetRoute, s2.targetId))

        assertEquals("calculator", GwenSpeechLinkResolver.resolveNavRoute("calculator", ""))
        assertEquals("prospects", GwenSpeechLinkResolver.resolveNavRoute("followup_list", ""))
        assertEquals("home", GwenSpeechLinkResolver.resolveNavRoute("check_in", ""))
        assertEquals(null, GwenSpeechLinkResolver.resolveNavRoute("", ""))
    }
}


