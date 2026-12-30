package com.example

import com.example.data.local.BookmarkedNewsEntity
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.BusinessCycleEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.SchoolTip
import com.example.data.model.UserProfile
import com.example.data.remote.NewsArticle
import com.example.data.remote.RssNewsService
import com.example.domain.backup.BackupBundle
import com.example.domain.backup.FocusBackupManager
import com.example.domain.behavior.DailyBehaviorRecord
import com.example.domain.behavior.UserBehaviorCoach
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.dashboard.MonthlyReportCalculator
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.permissions.FocusPermissionType
import com.example.domain.permissions.SmartPermissionPolicy
import com.example.domain.policy.PolicyDetailField
import com.example.domain.policy.PolicySearchResult
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import com.example.domain.update.ApkUpdateManager
import com.example.domain.widget.FocusWidgetEvaluator
import com.example.domain.widget.FocusWidgetSnapshot
import com.example.domain.widget.WidgetThemeMode
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Date

class FocusNewRequirementsUnitTest {

    @Test
    fun businessCycleResolution_usesExactClosingDateAndContinuesFromNextDay() {
        val history = listOf(
            BusinessCycleEntry(
                startDateBdt = "2026-10-16",
                endDateBdt = "2026-11-18",
                monthKey = "2026-11"
            )
        )
        val settings = AppSettings(
            cycleEndDay = 15L,
            currentCycleStartDateBdt = "2026-11-19",
            currentCycleEndDateBdt = "2026-12-20",
            cycleHistory = history.map { it.toMap() }
        )

        // Past closed cycle resolves strictly from history
        val (histStart, histEnd) = BangladeshTime.currentCycleRange(settings, LocalDate.of(2026, 11, 18))
        assertEquals(LocalDate.of(2026, 10, 16), histStart)
        assertEquals(LocalDate.of(2026, 11, 18), histEnd)

        // Active custom closing cycle resolves 2026-11-19 -> 2026-12-20
        val (curStart, curEnd) = BangladeshTime.currentCycleRange(settings, LocalDate.of(2026, 12, 19))
        assertEquals(LocalDate.of(2026, 11, 19), curStart)
        assertEquals(LocalDate.of(2026, 12, 20), curEnd)

        // Day immediately after closing (2026-12-21) automatically begins next cycle
        val (nextStart, nextEnd) = BangladeshTime.currentCycleRange(settings, LocalDate.of(2026, 12, 21))
        assertEquals(LocalDate.of(2026, 12, 21), nextStart)
        assertEquals(LocalDate.of(2027, 1, 15), nextEnd)

        // MonthlyReportCalculator builds continuous non-overlapping GLIL cycles
        val months = MonthlyReportCalculator.buildAvailableGlilMonths(
            appStartDate = LocalDate.of(2026, 10, 20),
            cycleEndDay = 15,
            todayDate = LocalDate.of(2026, 12, 19),
            currentCycleStartDateBdt = settings.currentCycleStartDateBdt,
            currentCycleEndDateBdt = settings.currentCycleEndDateBdt,
            cycleHistory = history
        )
        assertEquals(2, months.size)
        assertEquals(LocalDate.of(2026, 11, 19), months[0].cycleStart)
        assertEquals(LocalDate.of(2026, 12, 20), months[0].cycleEnd)
        assertEquals(LocalDate.of(2026, 10, 16), months[1].cycleStart)
        assertEquals(LocalDate.of(2026, 11, 18), months[1].cycleEnd)

        val prev = MonthlyReportCalculator.previousGlilCycle(
            cycle = months[0],
            cycleEndDay = 15,
            cycleHistory = history,
            currentCycleStartDateBdt = settings.currentCycleStartDateBdt,
            currentCycleEndDateBdt = settings.currentCycleEndDateBdt
        )
        assertEquals(LocalDate.of(2026, 10, 16), prev.cycleStart)
        assertEquals(LocalDate.of(2026, 11, 18), prev.cycleEnd)
    }

    @Test
    fun apkUpdateManager_evaluatesSevenDayMandatoryLockAndDailyThreeSlotNotifications() {
        val announcedMs = 1_790_000_000_000L
        val settings = AppSettings(
            latestVersionCode = 12L,
            latestVersionName = "2.5",
            previousVersionCode = 11L,
            previousVersionName = "2.4",
            updateUrl = AppSettings.DEFAULT_APP_UPDATE_URL,
            releaseNotes = "নতুন ড্যাশবোর্ড ও দ্রুত আপডেট",
            mandatoryUpdate = true,
            updateAnnouncedAtMs = announcedMs,
            updateReleaseNonce = 5L
        )

        // Day 2 (< 7 days): pending & mandatory, NOT hard locked yet
        val day2Ms = announcedMs + 2L * 24L * 60L * 60L * 1000L
        val evalDay2 = ApkUpdateManager.evaluateMandatoryUpdate(
            settings = settings,
            currentVersionCode = 11L,
            completedReleaseNonce = 4L,
            nowMs = day2Ms
        )
        assertTrue(evalDay2.isUpdatePending)
        assertTrue(evalDay2.isMandatory)
        assertFalse(evalDay2.isHardLocked)
        assertEquals(5, evalDay2.remainingDays)

        // Day 7 (>= SEVEN_DAYS_MILLIS): hard locked
        val day7Ms = announcedMs + ApkUpdateManager.SEVEN_DAYS_MILLIS
        val evalDay7 = ApkUpdateManager.evaluateMandatoryUpdate(
            settings = settings,
            currentVersionCode = 11L,
            completedReleaseNonce = 4L,
            nowMs = day7Ms
        )
        assertTrue(evalDay7.isUpdatePending)
        assertTrue(evalDay7.isHardLocked)
        assertEquals(0, evalDay7.remainingDays)

        // Already completed release nonce clears pending state when on matching version
        val evalDone = ApkUpdateManager.evaluateMandatoryUpdate(
            settings = settings,
            currentVersionCode = 12L,
            completedReleaseNonce = 5L,
            nowMs = day7Ms
        )
        assertFalse(evalDone.isUpdatePending)
        assertFalse(evalDone.isHardLocked)

        // Immediate notification on new releaseNonce + first BDT slot (9:30 AM = 570m)
        val (firstNotifs, meta1) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = 4L,
            firedMandatorySlotsToday = emptySet(),
            todayIso = "2026-12-12",
            nowMinuteBdt = 570,
            nowMs = day2Ms
        )
        assertEquals(2, firstNotifs.size)
        assertEquals("app_update", firstNotifs[0].targetRoute)
        assertTrue(firstNotifs[0].body.contains("নতুন ড্যাশবোর্ড ও দ্রুত আপডেট"))
        assertEquals(5L, meta1.lastNotifiedNonce)
        assertTrue("2026-12-12_slot_0" in meta1.firedSlotsToday)

        // Same slot at 11:00 AM does NOT duplicate
        val (dupNotifs, _) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = meta1.lastNotifiedNonce,
            firedMandatorySlotsToday = meta1.firedSlotsToday,
            todayIso = "2026-12-12",
            nowMinuteBdt = 660,
            nowMs = day2Ms
        )
        assertTrue(dupNotifs.isEmpty())

        // Afternoon BDT slot (14:30 = 870m) and Night BDT slot (20:30 = 1230m) fire cleanly
        val (slot1Notifs, meta2) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = meta1.lastNotifiedNonce,
            firedMandatorySlotsToday = meta1.firedSlotsToday,
            todayIso = "2026-12-12",
            nowMinuteBdt = 870,
            nowMs = day2Ms
        )
        assertEquals(1, slot1Notifs.size)
        assertTrue("2026-12-12_slot_1" in meta2.firedSlotsToday)

        val (slot2Notifs, meta3) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = meta2.lastNotifiedNonce,
            firedMandatorySlotsToday = meta2.firedSlotsToday,
            todayIso = "2026-12-12",
            nowMinuteBdt = 1230,
            nowMs = day2Ms
        )
        assertEquals(1, slot2Notifs.size)
        assertTrue("2026-12-12_slot_2" in meta3.firedSlotsToday)
    }

    @Test
    fun schoolTipVisibility_hidesFutureScheduledTipsUntilDateArrives() {
        val futureTip = SchoolTip(
            id = "t_future",
            title = "ভবিষ্যতের টিপস",
            details = "নির্ধারিত তারিখে প্রকাশিত হবে",
            publishDateBdt = "2026-12-20",
            isPublished = false
        )
        assertFalse(futureTip.isEffectivelyPublished("2026-12-12"))
        assertFalse(futureTip.isEffectivelyPublished("2026-12-19"))
        assertTrue(futureTip.isEffectivelyPublished("2026-12-20"))
        assertTrue(futureTip.isEffectivelyPublished("2026-12-25"))

        val legacyTip = SchoolTip(
            id = "t_legacy",
            title = "পুরনো টিপস",
            details = "আগে প্রকাশিত",
            publishDateBdt = "",
            isPublished = true,
            publishedAtMs = BangladeshTime.epochMsForDateAndTime("2026-12-01", 10, 0)
        )
        assertEquals("2026-12-01", legacyTip.resolvedPublishDateBdt())
        assertTrue(legacyTip.isEffectivelyPublished("2026-12-12"))
    }

    @Test
    fun guardianNewsSorting_ordersGuardianNewestFirstThenInsuranceBankNewestFirst() {
        val now = 1_800_000_000_000L
        val cutoff = now - 60L * 24 * 60 * 60 * 1000L

        val articles = listOf(
            NewsArticle(
                title = "বাংলাদেশ ব্যাংক নতুন ঋণ নীতিমালা প্রকাশ করেছে",
                link = "https://prothomalo.com/bank-new",
                sourceName = "প্রথম আলো",
                publishedAt = "1d",
                summary = "নতুন ব্যাংক সংবাদ",
                isGuardianRelated = false,
                publishedEpochMs = now - 1_000L,
                priorityRank = 2
            ),
            NewsArticle(
                title = "বীমা খাতের দাবি নিষ্পত্তি বৃদ্ধি পেয়েছে",
                link = "https://insurancenews24.com/ins-older",
                sourceName = "ইন্স্যুরেন্স নিউজ ২৪",
                publishedAt = "4d",
                summary = "বীমা খাতের খবর",
                isGuardianRelated = false,
                publishedEpochMs = now - 40_000L,
                priorityRank = 1
            ),
            NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের পুরনো বার্ষিক সভা",
                link = "https://prothomalo.com/guardian-old",
                sourceName = "প্রথম আলো",
                publishedAt = "10d",
                summary = "গার্ডিয়ান লাইফ সংবাদ",
                isGuardianRelated = true,
                publishedEpochMs = now - 100_000L,
                priorityRank = 0
            ),
            NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের সর্বশেষ ডিজিটাল পুরস্কার",
                link = "https://jugantor.com/guardian-newest",
                sourceName = "যুগান্তর",
                publishedAt = "1h",
                summary = "গার্ডিয়ান লাইফ সর্বশেষ খবর",
                isGuardianRelated = true,
                publishedEpochMs = now - 500L,
                priorityRank = 0
            ),
            NewsArticle(
                title = "ব্যাংক ও বীমা খাতের তারিখবিহীন পুরনো সংবাদ",
                link = "https://samakal.com/undated",
                sourceName = "সমকাল",
                publishedAt = "",
                summary = "তারিখ নেই",
                isGuardianRelated = false,
                publishedEpochMs = 0L,
                priorityRank = 1
            )
        )

        val sorted = RssNewsService.sortAndLimitMonthlyOrLatest20(articles, cutoffMs = cutoff)
        assertEquals(5, sorted.size)
        // Guardian newest must come BEFORE Guardian older even if source tier differs
        assertEquals("https://jugantor.com/guardian-newest", sorted[0].link)
        assertEquals("https://prothomalo.com/guardian-old", sorted[1].link)
        // Next must be newer Insurance/Bank regardless of Bank vs Insurance
        assertEquals("https://prothomalo.com/bank-new", sorted[2].link)
        assertEquals("https://insurancenews24.com/ins-older", sorted[3].link)
        // Undated 0L pushed to bottom
        assertEquals("https://samakal.com/undated", sorted[4].link)

        val svc = RssNewsService()
        assertTrue(svc.parsePubDateEpochMs("Fri, 11 Dec 2026 10:30:00 +0600") > 0L)
        assertTrue(svc.parsePubDateEpochMs("2026-12-11T10:30:00Z") > 0L)
        assertTrue(svc.parsePubDateEpochMs("2026-12-11 14:20:00") > 0L)
        assertTrue(svc.parsePubDateEpochMs("2026-12-11") > 0L)
        assertEquals(0L, svc.parsePubDateEpochMs(""))
    }

    @Test
    fun widgetEvaluator_computesTransparentHeadlineAndAccentColorsAcrossModes() {
        val todayDate = LocalDate.of(2026, 12, 12)
        val todayIso = todayDate.toString()

        val morningNormal = FocusWidgetSnapshot(
            uid = "u1",
            userName = "হাসান",
            isActiveUser = true,
            snapshotDateIso = todayIso,
            hasRunningChallenge = false,
            todayProspectsDone = 4,
            todayProspectsTarget = 10,
            isCurrentlyCheckedIn = true,
            hasCheckedInToday = true,
            normalCheckInMinuteBdt = 540
        )
        val normalApp = FocusWidgetEvaluator.evaluateAppearance(
            snapshot = morningNormal,
            nowBdt = ZonedDateTime.of(todayDate, LocalTime.of(10, 0), BangladeshTime.BD_ZONE)
        )
        assertEquals(WidgetThemeMode.NORMAL, normalApp.themeMode)
        assertEquals(0xFFFFFFFF.toInt(), normalApp.transparentHeadlineColorInt)
        assertEquals(0xFFE3F2FD.toInt(), normalApp.transparentAccentColorInt)

        val missedOrange = morningNormal.copy(isCurrentlyCheckedIn = false, hasCheckedInToday = false)
        val orangeApp = FocusWidgetEvaluator.evaluateAppearance(
            snapshot = missedOrange,
            nowBdt = ZonedDateTime.of(todayDate, LocalTime.of(11, 0), BangladeshTime.BD_ZONE)
        )
        assertEquals(WidgetThemeMode.MISSED_CHECKIN_ORANGE, orangeApp.themeMode)
        assertEquals(0xFFFFB74D.toInt(), orangeApp.transparentAccentColorInt)

        val eveningRed = morningNormal.copy(todayProspectsDone = 2)
        val redApp = FocusWidgetEvaluator.evaluateAppearance(
            snapshot = eveningRed,
            nowBdt = ZonedDateTime.of(todayDate, LocalTime.of(19, 30), BangladeshTime.BD_ZONE)
        )
        assertEquals(WidgetThemeMode.EVENING_SHORTFALL_RED, redApp.themeMode)
        assertTrue(redApp.redIntensityFraction > 0.7f)
        assertNotEquals(0xFFE3F2FD.toInt(), redApp.transparentAccentColorInt)
    }

    @Test
    fun schoolTipStaggeredDelivery_assignsDifferentUsersToDifferentDaysWithoutSameDayBroadcast() {
        val users = listOf("u_alpha", "u_beta", "u_gamma", "u_delta", "u_epsilon")
        val baseDate = "2026-12-13"
        val schedule = SchoolTip.buildStaggeredDeliveryDates(
            tipSeed = "tip_stagger_101",
            baseDateIso = baseDate,
            recipientUids = users
        )

        assertEquals(users.size, schedule.size)
        // Must spread users across multiple distinct BDT dates rather than delivering to all on baseDate
        val distinctDates = schedule.values.toSet()
        assertEquals(users.size, distinctDates.size)
        assertEquals(1, schedule.values.count { it == baseDate })

        val staggeredTip = SchoolTip(
            id = "tip_stagger_101",
            title = "পর্যায়ক্রমিক টিপস",
            details = "ভিন্ন ভিন্ন দিনে ভিন্ন ব্যবহারকারী পাবেন",
            publishDateBdt = baseDate,
            isPublished = false,
            staggerPerUser = true,
            userDeliveryDates = schedule
        )

        // Day 0: only 1 user receives it, NOT everyone
        val day0Delivered = users.filter { staggeredTip.isDeliveredToUser(it, "2026-12-13") }
        assertEquals(1, day0Delivered.size)
        assertEquals(1, staggeredTip.deliveredUsersCount("2026-12-13"))

        // Day 2: cumulatively 3 users have received it
        assertEquals(3, staggeredTip.deliveredUsersCount("2026-12-15"))

        // By Day 4: all 5 users have received it
        assertEquals(5, staggeredTip.deliveredUsersCount("2026-12-17"))
        assertTrue(users.all { staggeredTip.isDeliveredToUser(it, "2026-12-17") })
    }

    @Test
    fun rssNewsService_filtersForeignAsianetVeerGuardianAndNonTopicAndPinsGuardianTop() {
        val now = 1_800_000_000_000L
        val cutoff = now - 90L * 24 * 60 * 60 * 1000L

        val pool = listOf(
            // Foreign Indian military article mentioning "Guardian" -> MUST be dropped
            NewsArticle(
                title = "বীর গার্ডিয়ান ২০২৬: যোধপুরের আকাশে তেজস ওড়ালেন ভারত ও জাপানের বায়ুসেনা প্রধান",
                link = "https://bangla.asianetnews.com/veer-guardian",
                sourceName = "Asianet News Bangla",
                publishedAt = "আজ",
                summary = "ভারতের যোধপুরে বিমান মহড়া",
                isGuardianRelated = false,
                publishedEpochMs = now,
                priorityRank = 0
            ),
            // Foreign BBC outlet -> MUST be dropped
            NewsArticle(
                title = "বৈশ্বিক ব্যাংকিং ব্যবস্থায় নতুন চাপ তৈরি হয়েছে",
                link = "https://www.bbc.com/bengali/articles/bank",
                sourceName = "বিবিসি বাংলা",
                publishedAt = "আজ",
                summary = "লন্ডনের ব্যাংক খাতের খবর",
                isGuardianRelated = false,
                publishedEpochMs = now,
                priorityRank = 2
            ),
            // Trusted BD portal but off-topic (no insurance/bank keywords) -> MUST be dropped
            NewsArticle(
                title = "একাত্তরের পোস্টকার্ড: যুদ্ধদিনের টুকরো গল্প",
                link = "https://www.prothomalo.com/bangladesh/1",
                sourceName = "প্রথম আলো",
                publishedAt = "আজ",
                summary = "মুক্তিযুদ্ধের ইতিহাস বিষয়ক প্রতিবেদন",
                isGuardianRelated = false,
                publishedEpochMs = now,
                priorityRank = 1
            ),
            // Newer BD Banking article -> must appear AFTER Guardian Life articles
            NewsArticle(
                title = "বাংলাদেশ ব্যাংক নতুন মুদ্রানীতি ও সুদহার ঘোষণা করেছে",
                link = "https://bonikbarta.net/bank-newest",
                sourceName = "বণিক বার্তা",
                publishedAt = "১ ঘণ্টা",
                summary = "বাংলাদেশের ব্যাংক খাতের সর্বশেষ খবর",
                isGuardianRelated = false,
                publishedEpochMs = now - 1_000L,
                priorityRank = 2
            ),
            // Real BD Guardian Life headline WITHOUT "লাইফ ইন্স্যুরেন্স" exact two words -> MUST BE KEPT & TOP!
            NewsArticle(
                title = "৩ মাসে ৫৬ হাজার বিমা দাবি পরিশোধ করেছে গার্ডিয়ান",
                link = "https://deshprotikhon.com/guardian-claim",
                sourceName = "দৈনিক দেশ প্রতিক্ষণ",
                publishedAt = "২ দিন",
                summary = "গ্রাহক সুরক্ষায় গার্ডিয়ানের বিমা দাবি নিষ্পত্তি বেড়েছে",
                isGuardianRelated = true,
                publishedEpochMs = now - 20_000L,
                priorityRank = 0
            ),
            // Older BD Guardian Life headline -> stays under newer Guardian Life, above Bank/Insurance
            NewsArticle(
                title = "সঞ্চয়ের সঙ্গে ইন্স্যুরেন্স সুরক্ষা দিতে গার্ডিয়ান ও সিদীপের নতুন স্কিম",
                link = "https://www.dhakapost.com/guardian-scheme",
                sourceName = "ঢাকা পোস্ট",
                publishedAt = "৫ দিন",
                summary = "বাংলাদেশে গার্ডিয়ান ও সিদীপের যৌথ বিমা প্রকল্প",
                isGuardianRelated = true,
                publishedEpochMs = now - 50_000L,
                priorityRank = 0
            )
        )

        val curated = RssNewsService.sortAndLimitMonthlyOrLatest20(pool, cutoffMs = cutoff)
        assertEquals(3, curated.size)
        // Guardian Life strictly on top, sorted newest-first
        assertEquals("https://deshprotikhon.com/guardian-claim", curated[0].link)
        assertTrue(curated[0].isGuardianRelated)
        assertEquals("https://www.dhakapost.com/guardian-scheme", curated[1].link)
        assertTrue(curated[1].isGuardianRelated)
        // BD Bank news follows below Guardian Life
        assertEquals("https://bonikbarta.net/bank-newest", curated[2].link)
        assertFalse(curated[2].isGuardianRelated)
    }

    @Test
    fun pipelineRevert_zeroesInvalidatedStageCountsExcludesLogsAndPreventsPhantomCoachStats() {
        val today = BangladeshTime.todayIso()
        val yesterday = LocalDate.parse(today).minusDays(1L).toString()

        // Suppose yesterday prospect progressed all the way to TEAM_MEMBER, then today reverted back to PLAN_SHOWN
        val revertedToPlanShown = ProspectPipelinePolicy.reconcileProspect(
            Prospect(
                id = "p_rev_1",
                ownerUid = "u1",
                namePrimary = "রহিম উদ্দিন",
                status = "PLAN_SHOWN",
                planShownCount = 1L,
                proposalCompletedCount = 1L,
                convertedDateBdt = yesterday,
                commissionEarned = 12000.0,
                createdDateBdt = yesterday
            )
        )
        assertEquals(1L, revertedToPlanShown.planShownCount)
        assertEquals(0L, revertedToPlanShown.proposalCompletedCount)
        assertEquals("", revertedToPlanShown.convertedDateBdt)
        assertEquals(0.0, revertedToPlanShown.commissionEarned, 0.01)

        // Suppose another prospect reverted all the way back to LEAD
        val revertedToLead = ProspectPipelinePolicy.reconcileProspect(
            Prospect(
                id = "p_rev_2",
                ownerUid = "u1",
                namePrimary = "সাবিনা ইয়াসমিন",
                status = "LEAD",
                planShownCount = 1L,
                proposalCompletedCount = 1L,
                convertedDateBdt = yesterday,
                commissionEarned = 8000.0,
                createdDateBdt = yesterday
            )
        )
        assertEquals(0L, revertedToLead.planShownCount)
        assertEquals(0L, revertedToLead.proposalCompletedCount)
        assertEquals("", revertedToLead.convertedDateBdt)
        assertEquals(0.0, revertedToLead.commissionEarned, 0.01)

        assertEquals(listOf("PLAN_SHOWN", "PROPOSAL_COMPLETE"), ProspectPipelinePolicy.invalidatedActivityLogTypesForStatus("LEAD"))
        assertEquals(listOf("PROPOSAL_COMPLETE"), ProspectPipelinePolicy.invalidatedActivityLogTypesForStatus("PLAN_SHOWN"))
        assertTrue(ProspectPipelinePolicy.invalidatedActivityLogTypesForStatus("PROPOSAL_COMPLETE").isEmpty())

        // Even if stale Firestore activity_logs still remain, reconciliation removes invalidated stages
        val staleLogs = listOf(
            ActivityLog(id = "l1", actorUid = "u1", prospectOwnerUid = "u1", prospectId = "p_rev_1", type = "PLAN_SHOWN", dateBdt = yesterday),
            ActivityLog(id = "l2", actorUid = "u1", prospectOwnerUid = "u1", prospectId = "p_rev_1", type = "PROPOSAL_COMPLETE", dateBdt = yesterday),
            ActivityLog(id = "l3", actorUid = "u1", prospectOwnerUid = "u1", prospectId = "p_rev_2", type = "PLAN_SHOWN", dateBdt = yesterday),
            ActivityLog(id = "l4", actorUid = "u1", prospectOwnerUid = "u1", prospectId = "p_rev_2", type = "PROPOSAL_COMPLETE", dateBdt = yesterday)
        )
        val filteredLogs = ProspectPipelinePolicy.reconcileActivityLogsWithProspects(
            logs = staleLogs,
            prospects = listOf(revertedToPlanShown, revertedToLead)
        )
        assertEquals(listOf("l1"), filteredLogs.map { it.id })

        // ChallengeEngine counts only active stage (1 planShow from p_rev_1, 0 proposals, 0 customers, 0 teamMembers)
        val challengeCfg = ChallengeEngine.createStandard90Config(startDateBdt = yesterday)
        val challengeSnap = ChallengeEngine.evaluate(
            config = challengeCfg,
            targetUid = "u1",
            allProspects = listOf(revertedToPlanShown, revertedToLead),
            allActivityLogs = staleLogs,
            allDownlines = emptyList(),
            todayDate = LocalDate.parse(today)
        )!!
        assertEquals(2, challengeSnap.totalAchieved.prospects)
        assertEquals(1, challengeSnap.totalAchieved.planShows)
        assertEquals(0, challengeSnap.totalAchieved.proposals)
        assertEquals(0, challengeSnap.totalAchieved.customers)
        assertEquals(0, challengeSnap.totalAchieved.teamMembers)

        // MonthlyReportCalculator reflects strictly current reconciled status
        val monthly = MonthlyReportCalculator.computeMetricsForRange(
            fromDate = LocalDate.parse(yesterday),
            toDate = LocalDate.parse(today),
            ownProspects = listOf(revertedToPlanShown, revertedToLead),
            ownActivityLogs = staleLogs,
            designation = com.example.domain.cbs.Designation.FA,
            todayDate = LocalDate.parse(today)
        )
        assertEquals(2, monthly.prospects)
        assertEquals(0, monthly.customers)
        assertEquals(0, monthly.convertedTotal)
        assertEquals(0.0, monthly.commission, 0.01)

        // UserBehaviorCoach clears sticky prior day counts when live pipeline reverts back
        val stickyExisting = mapOf(
            yesterday to DailyBehaviorRecord(
                dateIso = yesterday,
                newProspects = 2,
                planShown = 2,
                proposalComplete = 2,
                policySales = 1
            )
        )
        val mergedCoach = UserBehaviorCoach.mergeHistoricalData(
            existing = stickyExisting,
            prospects = listOf(revertedToPlanShown, revertedToLead),
            activityLogs = staleLogs,
            attendanceRecords = emptyList(),
            todayAttendance = null,
            todayIso = today,
            reconcilePipelineMetrics = true
        )
        val yRec = mergedCoach[yesterday]!!
        assertEquals(1, yRec.planShown)
        assertEquals(0, yRec.proposalComplete)
        assertEquals(0, yRec.policySales)
    }

    @Test
    fun monthlyReport_guardianMonthNamingFollowsStartMonthAndIncludesCallsAndWorkHours() {
        val today = LocalDate.of(2026, 3, 10)
        val user = UserProfile(
            uid = "u_cal",
            name = "তারেক রহমান",
            joiningDateBdt = "2026-01-20"
        )
        val prospects = listOf(
            Prospect(
                id = "p_c1",
                ownerUid = "u_cal",
                namePrimary = "কামাল উদ্দিন",
                createdDateBdt = "2026-02-18",
                status = "CUSTOMER",
                convertedDateBdt = "2026-02-22",
                commissionEarned = 5000.0,
                lastCallDateBdt = "2026-02-20"
            ),
            Prospect(
                id = "p_t1",
                ownerUid = "u_cal",
                namePrimary = "সুমন আহমেদ",
                createdDateBdt = "2026-02-25",
                status = "TEAM_MEMBER",
                convertedDateBdt = "2026-02-28",
                commissionEarned = 3000.0
            )
        )
        val logs = listOf(
            ActivityLog(
                id = "call_1",
                actorUid = "u_cal",
                prospectId = "p_c1",
                type = "CALL",
                dateBdt = "2026-02-20",
                note = "পলিসি আলোচনা"
            )
        )
        val sessionIn = BangladeshTime.epochMsForDateAndTime("2026-02-20", 10, 0)
        val sessionOut = BangladeshTime.epochMsForDateAndTime("2026-02-20", 14, 30)
        val attendance = listOf(
            AttendanceRecord(
                id = "u_cal_2026-02-20",
                uid = "u_cal",
                dateBdt = "2026-02-20",
                totalMinutes = 270L,
                isCheckedIn = false,
                firstCheckInTimeBdt = "১০:০০",
                sessions = listOf(
                    mapOf(
                        "checkInMs" to sessionIn,
                        "checkOutMs" to sessionOut,
                        "durationMinutes" to 270L,
                        "checkInTimeBdt" to "১০:০০ AM",
                        "checkOutTimeBdt" to "০২:৩০ PM"
                    )
                )
            )
        )

        val start = MonthlyReportCalculator.resolveAppStartDate(
            currentUser = user,
            ownProspects = prospects,
            ownActivityLogs = logs,
            ownAttendance = attendance,
            todayDate = today
        )
        val months = MonthlyReportCalculator.buildAvailableGlilMonths(start, 15, today)
        // Expected newest-first: Feb cycle (Feb 16 - Mar 15 -> "2026-02", "ফেব্রুয়ারি"), Jan cycle (Jan 16 - Feb 15 -> "2026-01", "জানুয়ারি")
        assertEquals(2, months.size)
        assertEquals("2026-02", months[0].monthKey)
        assertTrue(months[0].shortTitleBn.contains("ফেব্রুয়ারি"))
        assertEquals("2026-01", months[1].monthKey)
        assertTrue(months[1].shortTitleBn.contains("জানুয়ারি"))

        val febMetrics = MonthlyReportCalculator.computeMetricsForRange(
            fromDate = months[0].cycleStart,
            toDate = months[0].cycleEnd,
            ownProspects = prospects,
            ownActivityLogs = logs,
            designation = com.example.domain.cbs.Designation.FA,
            todayDate = today,
            ownAttendance = attendance
        )
        assertEquals(2, febMetrics.prospects)
        assertEquals(1, febMetrics.customers)
        assertEquals(1, febMetrics.teamMembers)
        assertEquals(1, febMetrics.calls)
        assertEquals(1, febMetrics.calledProspects.size)
        assertEquals("কামাল উদ্দিন", febMetrics.calledProspects.first().name)
        assertEquals(270L, febMetrics.workMinutes)
        assertEquals(1, febMetrics.dailyAttendance.size)
        assertEquals(1, febMetrics.dailyAttendance.first().sessions.size)
    }

    @Test
    fun behaviorCoach_learnsSevenDayMeanCheckoutAndTriggersWithoutGraceDelay() {
        // 7 prior check-out days: [1080, 1080, 1080, 1080, 1080, 1080, 1150] -> integer mean = 7630 / 7 = 1090 (18:10)
        // Median would be 1080, whereas arithmetic mean is strictly 1090.
        val outMinutes = listOf(1080, 1080, 1080, 1080, 1080, 1080, 1150)
        val records = outMinutes.mapIndexed { idx, outMin ->
            val dateIso = LocalDate.of(2026, 2, 1).plusDays(idx.toLong()).toString()
            DailyBehaviorRecord(
                dateIso = dateIso,
                checkInMinuteOfDay = 540,
                checkOutMinuteOfDay = outMin,
                isCurrentlyCheckedIn = false
            )
        }.associateBy { it.dateIso }

        val profile = UserBehaviorCoach.learnProfile(records.values)
        assertEquals(1090, profile.typicalCheckOutMinute)

        // Today (2026-02-08): checked in, NOT checked out yet
        val todayIso = "2026-02-08"
        val withToday = records + (todayIso to DailyBehaviorRecord(
            dateIso = todayIso,
            checkInMinuteOfDay = 540,
            isCurrentlyCheckedIn = true
        ))

        // At 1089 (1 min before mean 1090): must NOT fire yet
        val beforeMean = UserBehaviorCoach.evaluateNotifications(
            uid = "u_co",
            userName = "হাসান",
            recordsByDate = withToday,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = todayIso,
            nowMinuteOfDay = 1089
        )
        assertTrue(beforeMean.none {
            it.alertKey == UserBehaviorCoach.KEY_LATE_CHECKOUT ||
                it.alertKey.startsWith(UserBehaviorCoach.KEY_CHECKOUT_REPEAT_PREFIX)
        })

        // At EXACT mean 1090 (zero +15m grace delay): fires KEY_LATE_CHECKOUT immediately
        val atMean = UserBehaviorCoach.evaluateNotifications(
            uid = "u_co",
            userName = "হাসান",
            recordsByDate = withToday,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = todayIso,
            nowMinuteOfDay = 1090
        )
        assertTrue(atMean.any { it.alertKey == UserBehaviorCoach.KEY_LATE_CHECKOUT })

        // Repeat notification fires 30 minutes later (1120) if still checked in
        val after30m = UserBehaviorCoach.evaluateNotifications(
            uid = "u_co",
            userName = "হাসান",
            recordsByDate = withToday,
            alreadyTriggeredKeysToday = setOf(UserBehaviorCoach.KEY_LATE_CHECKOUT),
            todayIso = todayIso,
            nowMinuteOfDay = 1120
        )
        assertTrue(after30m.any { it.alertKey.startsWith(UserBehaviorCoach.KEY_CHECKOUT_REPEAT_PREFIX) })
    }

    @Test
    fun adminMonthClosing_notifiesOnlyAdminsAndHandlesDayBeforeClosingDayAndPostClosing() {
        val scheduledClosingIso = "2026-02-14"
        val dayBeforeIso = "2026-02-13"
        val dayAfterIso = "2026-02-15"

        val baseRecordsDayBefore = mapOf(
            dayBeforeIso to DailyBehaviorRecord(
                dateIso = dayBeforeIso,
                checkInMinuteOfDay = 550,
                checkOutMinuteOfDay = 1120,
                isCurrentlyCheckedIn = false
            )
        )

        // 1. Non-admin MUST NOT receive any month closing notifications
        val nonAdminAlerts = UserBehaviorCoach.evaluateNotifications(
            uid = "u_normal",
            userName = "সাধারণ সদস্য",
            recordsByDate = baseRecordsDayBefore,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = dayBeforeIso,
            nowMinuteOfDay = 555,
            isAdmin = false,
            scheduledClosingDateIso = scheduledClosingIso
        )
        assertTrue(nonAdminAlerts.none { it.notification.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING })

        // 2. Never notifies at midnight (00:05 BDT = minute 5) when Admin hasn't checked in
        val midnightAlerts = UserBehaviorCoach.evaluateNotifications(
            uid = "u_admin",
            userName = "অ্যাডমিন",
            recordsByDate = emptyMap(),
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = scheduledClosingIso,
            nowMinuteOfDay = 5,
            isAdmin = true,
            scheduledClosingDateIso = scheduledClosingIso
        )
        assertTrue(midnightAlerts.none { it.notification.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING })

        // 3. Day before scheduled closing: fires when Admin checks in
        val dayBeforeAlerts = UserBehaviorCoach.evaluateNotifications(
            uid = "u_admin",
            userName = "অ্যাডমিন",
            recordsByDate = baseRecordsDayBefore,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = dayBeforeIso,
            nowMinuteOfDay = 555,
            isAdmin = true,
            scheduledClosingDateIso = scheduledClosingIso
        )
        val dayBeforeClosing = dayBeforeAlerts.firstOrNull {
            it.notification.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING
        }
        assertTrue(dayBeforeClosing != null)
        assertTrue(dayBeforeClosing!!.notification.body.contains("আগামীকাল"))
        assertTrue(dayBeforeClosing.notification.body.contains("কি মাসের ক্লোজিং?"))

        // 4. Closing day: if Admin has not checked in yet, fires between 8:00 AM (480) and 12:00 PM (720) BDT
        val closingDayAlertsMorning = UserBehaviorCoach.evaluateNotifications(
            uid = "u_admin",
            userName = "অ্যাডমিন",
            recordsByDate = emptyMap(),
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = scheduledClosingIso,
            nowMinuteOfDay = 540, // 9:00 AM BDT
            isAdmin = true,
            scheduledClosingDateIso = scheduledClosingIso
        )
        val closingDayMorning = closingDayAlertsMorning.firstOrNull {
            it.notification.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING
        }
        assertTrue(closingDayMorning != null)
        assertTrue(closingDayMorning!!.notification.body.contains("আজ ("))

        // Afternoon (13:30 = 810) without check-in does NOT notify
        val afternoonWithoutCheckIn = UserBehaviorCoach.evaluateNotifications(
            uid = "u_admin",
            userName = "অ্যাডমিন",
            recordsByDate = emptyMap(),
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = scheduledClosingIso,
            nowMinuteOfDay = 810,
            isAdmin = true,
            scheduledClosingDateIso = scheduledClosingIso
        )
        assertTrue(afternoonWithoutCheckIn.none { it.notification.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING })

        // If Admin acknowledges today ("ঠিক আছে"), no more closing alerts fire today
        val ackSuppressed = UserBehaviorCoach.evaluateNotifications(
            uid = "u_admin",
            userName = "অ্যাডমিন",
            recordsByDate = emptyMap(),
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = scheduledClosingIso,
            nowMinuteOfDay = 600,
            isAdmin = true,
            scheduledClosingDateIso = scheduledClosingIso,
            closingAckDateIso = scheduledClosingIso
        )
        assertTrue(ackSuppressed.none { it.notification.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING })

        // 5. Post-closing day (while unclosed) on check-in: yesterday wording + next day resumes
        val postClosingAlerts = UserBehaviorCoach.evaluateNotifications(
            uid = "u_admin",
            userName = "অ্যাডমিন",
            recordsByDate = mapOf(
                dayAfterIso to DailyBehaviorRecord(
                    dateIso = dayAfterIso,
                    checkInMinuteOfDay = 560,
                    isCurrentlyCheckedIn = true
                )
            ),
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = dayAfterIso,
            nowMinuteOfDay = 565,
            isAdmin = true,
            scheduledClosingDateIso = scheduledClosingIso,
            closingAckDateIso = scheduledClosingIso
        )
        val postClosingNotif = postClosingAlerts.firstOrNull {
            it.notification.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING
        }
        assertTrue(postClosingNotif != null)
        assertTrue(postClosingNotif!!.notification.body.contains("গতকাল ("))
    }

    @Test
    fun businessCycleMinimumDuration_enforcesAtLeast20DaysAndExtendsUnclosedCycleCleanly() {
        // Suppose Nov cycle closed on Nov 13 -> Dec cycle starts Nov 14.
        // If cycleEndDay = 15, Nov 14..Nov 15 would only be 2 days -> MUST roll forward to Dec 15 (32 days >= 20 days)
        val startNov14 = LocalDate.of(2026, 11, 14)
        val computedEnd = BangladeshTime.computeNextCycleEndDate(startNov14, cycleEndDay = 15)
        assertEquals(LocalDate.of(2026, 12, 15), computedEnd)
        assertTrue(BangladeshTime.cycleDaysInclusive(startNov14, computedEnd) >= BangladeshTime.MIN_BUSINESS_CYCLE_DAYS)

        // If Nov cycle closed on Nov 25 -> next starts Nov 26 with cycleEndDay = 15 -> Nov 26..Dec 15 is 20 days (>= 20)
        val startNov26 = LocalDate.of(2026, 11, 26)
        val computedEnd2 = BangladeshTime.computeNextCycleEndDate(startNov26, cycleEndDay = 15)
        assertEquals(LocalDate.of(2026, 12, 15), computedEnd2)
        assertEquals(20L, BangladeshTime.cycleDaysInclusive(startNov26, computedEnd2))
    }

    @Test
    fun schoolReadingAccumulator_preservesPartialBufferedSecondsAcrossRestarts() {
        val acc1 = com.example.ui.viewmodel.SchoolReadingAccumulator()
        assertEquals(0L, acc1.addSeconds(45L))
        assertEquals(45L, acc1.bufferedSeconds)

        // Simulate app/viewmodel restart preserving bufferedSeconds in SharedPreferences
        val acc2 = com.example.ui.viewmodel.SchoolReadingAccumulator(initialBufferedSeconds = acc1.bufferedSeconds)
        assertEquals(1L, acc2.addSeconds(20L))
        assertEquals(5L, acc2.bufferedSeconds)
    }

    @Test
    fun accountingCyclePolicy_preventsEarlyOrFutureClosing_andHandlesSameDayClosingCutoff() {
        val cycleStart = LocalDate.of(2026, 10, 16)
        val scheduledEnd = LocalDate.of(2026, 11, 15)
        val baseSettings = AppSettings(
            cycleEndDay = 15L,
            currentCycleStartDateBdt = cycleStart.toString(),
            currentCycleEndDateBdt = scheduledEnd.toString()
        )

        // 1. Cannot close BEFORE scheduled endDate (Nov 14 < Nov 15)
        val nov14Ms = ZonedDateTime.of(2026, 11, 14, 15, 0, 0, 0, BangladeshTime.ZONE_DHAKA).toInstant().toEpochMilli()
        val earlyClose = AccountingCyclePolicy.planCompleteCurrentCycle(baseSettings, LocalDate.of(2026, 11, 14), nov14Ms)
        assertTrue(earlyClose.isFailure)

        // 2. Cannot close ON a future date (closingDate = Nov 16 while today = Nov 15)
        val nov15AfternoonMs = ZonedDateTime.of(2026, 11, 15, 14, 30, 0, 0, BangladeshTime.ZONE_DHAKA).toInstant().toEpochMilli()
        val futureClose = AccountingCyclePolicy.planCompleteCurrentCycle(baseSettings, LocalDate.of(2026, 11, 16), nov15AfternoonMs)
        assertTrue(futureClose.isFailure)

        // 3. Same-day close ON scheduledEnd (Nov 15 14:30 BDT)
        val sameDayClose = AccountingCyclePolicy.planCompleteCurrentCycle(baseSettings, scheduledEnd, nov15AfternoonMs).getOrThrow()
        assertEquals(LocalDate.of(2026, 11, 16), sameDayClose.activeStart)
        assertEquals(nov15AfternoonMs, sameDayClose.settings.lastCycleClosedAtMs)

        val stateSameDayAfterClose = AccountingCyclePolicy.resolveCycleState(sameDayClose.settings, nov15AfternoonMs + 60_000L)
        assertTrue(stateSameDayAfterClose.isPendingTomorrowUiStart)
        assertEquals(LocalDate.of(2026, 11, 16), stateSameDayAfterClose.tomorrowUiStartDate)
        assertTrue(stateSameDayAfterClose.uiStatusBannerBn.contains("আগামীকাল থেকে নতুন মাস শুরু"))

        // Sub-day background split: event BEFORE closing belongs to closed month; event AT/AFTER closing moves to new month immediately
        val beforeCloseProspect = Prospect(
            id = "p_before",
            createdDateBdt = "2026-11-15",
            createdEpochMs = nov15AfternoonMs - 60_000L,
            convertedDateBdt = "2026-11-15",
            convertedEpochMs = nov15AfternoonMs - 60_000L,
            status = "CUSTOMER",
            commissionEarned = 1000.0
        )
        val afterCloseProspect = Prospect(
            id = "p_after",
            createdDateBdt = "2026-11-15",
            createdEpochMs = nov15AfternoonMs + 60_000L,
            convertedDateBdt = "2026-11-15",
            convertedEpochMs = nov15AfternoonMs + 60_000L,
            status = "CUSTOMER",
            commissionEarned = 2500.0
        )
        assertFalse(AccountingCyclePolicy.isProspectCreatedInActiveCycle(beforeCloseProspect, stateSameDayAfterClose))
        assertTrue(AccountingCyclePolicy.isProspectCreatedInActiveCycle(afterCloseProspect, stateSameDayAfterClose))
        assertFalse(AccountingCyclePolicy.isProspectConvertedInActiveCycle(beforeCloseProspect, stateSameDayAfterClose))
        assertTrue(AccountingCyclePolicy.isProspectConvertedInActiveCycle(afterCloseProspect, stateSameDayAfterClose))

        // MonthlyReportCalculator excludes post-close same-day events when viewing the closed Oct 16..Nov 15 cycle
        val closedCycleMetrics = MonthlyReportCalculator.computeMetricsForRange(
            fromDate = cycleStart,
            toDate = scheduledEnd,
            ownProspects = listOf(beforeCloseProspect, afterCloseProspect),
            ownActivityLogs = emptyList(),
            designation = com.example.domain.cbs.Designation.FA,
            todayDate = LocalDate.of(2026, 11, 15),
            includePeriodBonuses = false,
            nowEpochMs = nov15AfternoonMs + 60_000L,
            appSettings = sameDayClose.settings
        )
        assertEquals(1, closedCycleMetrics.prospects)
        assertEquals(1000.0, closedCycleMetrics.commission, 0.01)

        // Next morning (Nov 16 08:00 BDT): tomorrow UI transition completes cleanly
        val nov16MorningMs = ZonedDateTime.of(2026, 11, 16, 8, 0, 0, 0, BangladeshTime.ZONE_DHAKA).toInstant().toEpochMilli()
        val stateNextDay = AccountingCyclePolicy.resolveCycleState(sameDayClose.settings, nov16MorningMs)
        assertFalse(stateNextDay.isPendingTomorrowUiStart)
        assertEquals(LocalDate.of(2026, 11, 16), stateNextDay.activeStart)
    }

    @Test
    fun accountingCyclePolicy_autoClosesAfterThreeDaysAndSupportsPastClosingAndHistoricalEdit() {
        val baseSettings = AppSettings(
            cycleEndDay = 15L,
            currentCycleStartDateBdt = "2026-10-16",
            currentCycleEndDateBdt = "2026-11-15"
        )

        // On Nov 17 (2 days after Nov 15): NOT auto-closed yet (grace is 3 days)
        val nov17Ms = ZonedDateTime.of(2026, 11, 17, 10, 0, 0, 0, BangladeshTime.ZONE_DHAKA).toInstant().toEpochMilli()
        val stateDay2 = AccountingCyclePolicy.resolveCycleState(baseSettings, nov17Ms)
        assertFalse(stateDay2.wasAutoClosed)
        assertEquals(LocalDate.of(2026, 10, 16), stateDay2.activeStart)
        assertEquals(LocalDate.of(2026, 11, 15), stateDay2.activeEnd)
        assertTrue(stateDay2.isClosingOverdue)

        // Manual past-day closing on Nov 17 effective Nov 16 -> closedAt is end of Nov 16 BDT, next starts Nov 17
        val pastClose = AccountingCyclePolicy.planCompleteCurrentCycle(baseSettings, LocalDate.of(2026, 11, 16), nov17Ms).getOrThrow()
        assertEquals(AccountingCyclePolicy.endOfBdtDayEpochMs(LocalDate.of(2026, 11, 16)), pastClose.settings.lastCycleClosedAtMs)
        assertEquals(LocalDate.of(2026, 11, 17), pastClose.activeStart)

        // On Nov 18 (3 days after Nov 15): deterministically AUTO-CLOSED on Nov 15 -> active cycle starts Nov 16
        val nov18Ms = ZonedDateTime.of(2026, 11, 18, 9, 0, 0, 0, BangladeshTime.ZONE_DHAKA).toInstant().toEpochMilli()
        val stateDay3 = AccountingCyclePolicy.resolveCycleState(baseSettings, nov18Ms)
        assertTrue(stateDay3.wasAutoClosed)
        assertEquals(LocalDate.of(2026, 11, 16), stateDay3.activeStart)
        assertEquals(1, stateDay3.closedHistory.size)
        assertTrue(stateDay3.closedHistory.first().autoClosed)
        assertEquals("2026-11-15", stateDay3.closedHistory.first().endDateBdt)

        // Editing that previous month's endDate to Nov 17 -> automatically shifts activeStart to Nov 18 (zero gap/overlap)
        val editedPrev = AccountingCyclePolicy.planEditHistoricalCycleEndDate(
            settings = stateDay3.reconciledSettings,
            targetCycleStartDateBdt = "2026-10-16",
            newEndDate = LocalDate.of(2026, 11, 17),
            nowEpochMs = nov18Ms
        ).getOrThrow()
        assertEquals(LocalDate.of(2026, 11, 18), editedPrev.activeStart)
        assertEquals("2026-11-17", editedPrev.history.last().endDateBdt)
    }

    @Test
    fun smartPermissionPolicy_showsOnlyMissingPermissionsAndEnforcesStrict7DayCooldown() {
        // Case 1: Notifications granted, Contacts granted, ONLY Battery Optimization missing
        val missingBatteryOnly = SmartPermissionPolicy.evaluateMissing(
            notificationsGranted = true,
            batteryOptimizationIgnored = false,
            contactsGranted = true,
            includeContacts = true,
            needsNotificationPermission = true
        )
        assertEquals(listOf(FocusPermissionType.BATTERY_OPTIMIZATION), missingBatteryOnly)

        val copyBatteryOnly = SmartPermissionPolicy.buildCopy(missingBatteryOnly)
        assertEquals(listOf("ব্যাকগ্রাউন্ড সচল রাখা"), copyBatteryOnly.itemLabels)
        assertTrue(copyBatteryOnly.body.contains("ব্যাকগ্রাউন্ড সচল রাখা"))
        assertFalse(copyBatteryOnly.body.contains("নোটিফিকেশন অনুমতি"))
        assertFalse(copyBatteryOnly.body.contains("কন্টাক্ট সিঙ্ক"))

        // Negative/fear-word guard
        val forbiddenWords = listOf("চুরি", "ফাঁস", "হারিয়ে", "বিপদ", "ভয়", "নষ্ট", "হ্যাক")
        forbiddenWords.forEach { bad ->
            assertFalse("Forbidden negative word found: $bad", copyBatteryOnly.body.contains(bad))
        }

        // Strict 7-day cooldown check (Day 0 dismissed -> Day 6 false -> Day 7 true)
        val t0 = 1_763_000_000_000L
        assertTrue(SmartPermissionPolicy.shouldPromptBanner(missingBatteryOnly, 0L, t0))
        val day6 = t0 + (6L * 24L * 60L * 60L * 1000L)
        assertFalse(SmartPermissionPolicy.shouldPromptBanner(missingBatteryOnly, t0, day6))
        val day7 = t0 + SmartPermissionPolicy.SEVEN_DAYS_MILLIS
        assertTrue(SmartPermissionPolicy.shouldPromptBanner(missingBatteryOnly, t0, day7))

        // Gentle notification reminder cooldown when notifications ARE granted
        assertTrue(SmartPermissionPolicy.shouldPostGentleReminderNotification(true, missingBatteryOnly, 0L, t0))
        assertFalse(SmartPermissionPolicy.shouldPostGentleReminderNotification(true, missingBatteryOnly, t0, day6))
        assertTrue(SmartPermissionPolicy.shouldPostGentleReminderNotification(true, missingBatteryOnly, t0, day7))
        // Never post notification reminder if POST_NOTIFICATIONS itself isn't granted
        assertFalse(SmartPermissionPolicy.shouldPostGentleReminderNotification(false, missingBatteryOnly, 0L, day7))
    }

    @Test
    fun appVersionScheme_follows_v1_0_0_to_v1_0_19_then_v1_1_0_and_formatsApkFilename() {
        assertEquals("1.0.0", com.example.domain.update.AppVersionScheme.INITIAL_VERSION_NAME)
        assertEquals("v1.0.0", com.example.domain.update.AppVersionScheme.displayVersion("1.0.0"))
        assertEquals("v1.0.0", com.example.domain.update.AppVersionScheme.displayVersion("v1.0.0"))
        assertEquals("FOCUS v1.0.0.apk", com.example.domain.update.AppVersionScheme.apkFileName("1.0.0"))

        var current = "1.0.0"
        for (i in 1..19) {
            current = com.example.domain.update.AppVersionScheme.nextVersionName(current)
            assertEquals("1.0.$i", current)
        }
        assertEquals("1.0.19", current)

        current = com.example.domain.update.AppVersionScheme.nextVersionName(current)
        assertEquals("1.1.0", current)
        assertEquals("FOCUS v1.1.0.apk", com.example.domain.update.AppVersionScheme.apkFileName(current))

        current = com.example.domain.update.AppVersionScheme.nextVersionName(current)
        assertEquals("1.1.1", current)
    }

    @Test
    fun december2026Baseline_stripsPreNovemberHistory_keepsOnlyNovember_andUsesHalfMonthNaming() {
        val dec16Ms = ZonedDateTime.of(2026, 12, 16, 10, 0, 0, 0, BangladeshTime.ZONE_DHAKA).toInstant().toEpochMilli()

        // Case 1: Pre-November stale history (Sep, Oct, Nov) -> Sep & Oct removed, ONLY Nov stays, Dec 16..Jan 15 active
        val staleSettings = AppSettings(
            cycleEndDay = 15L,
            currentCycleStartDateBdt = "2026-11-16",
            currentCycleEndDateBdt = "2026-12-15",
            cycleHistory = listOf(
                BusinessCycleEntry("2026-09-16", "2026-10-15", "2026-09", autoClosed = true).toMap(),
                BusinessCycleEntry("2026-10-16", "2026-11-15", "2026-10", autoClosed = false).toMap()
            )
        )
        val reconciled = AccountingCyclePolicy.reconcileSettings(staleSettings, dec16Ms)
        assertTrue(reconciled.requiresPersistence)
        assertEquals(LocalDate.of(2026, 12, 16), reconciled.activeStart)
        assertEquals(LocalDate.of(2027, 1, 15), reconciled.activeEnd)
        assertEquals(1, reconciled.history.size)
        assertEquals("2026-11-16", reconciled.history.first().startDateBdt)
        assertEquals("2026-12-15", reconciled.history.first().endDateBdt)
        assertEquals("2026-11", reconciled.history.first().monthKey)

        // Case 2: Already-clean settings -> idempotent, requiresPersistence = false
        val secondPass = AccountingCyclePolicy.reconcileSettings(reconciled.settings, dec16Ms)
        assertFalse(secondPass.requiresPersistence)
        assertEquals(1, secondPass.history.size)

        // Case 3: Half-month naming uses the month whose tail end is included
        assertEquals(
            "নভেম্বর ২০২৬",
            MonthlyReportCalculator.glilShortTitleBn(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 11, 16))
        )
        assertEquals(
            "ডিসেম্বর ২০২৬",
            MonthlyReportCalculator.glilShortTitleBn(LocalDate.of(2027, 1, 15), LocalDate.of(2026, 12, 16))
        )
        assertEquals(
            "জানুয়ারি ২০২৭",
            MonthlyReportCalculator.glilShortTitleBn(LocalDate.of(2027, 2, 15), LocalDate.of(2027, 1, 16))
        )
        assertEquals(
            "ফেব্রুয়ারি ২০২৭",
            MonthlyReportCalculator.glilShortTitleBn(LocalDate.of(2027, 3, 15), LocalDate.of(2027, 2, 16))
        )
    }
}
