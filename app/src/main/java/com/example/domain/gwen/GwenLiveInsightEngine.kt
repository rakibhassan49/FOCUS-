package com.example.domain.gwen

import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.data.model.Prospect
import com.example.domain.followup.FollowUpLogic
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.time.BangladeshTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * গোয়েনের রিয়েল-টাইম হেডার অন্তর্দৃষ্টি ও হোম কার্ডের জীবন্ত বাংলা অনুপ্রেরণা ইঞ্জিন।
 * সম্পূর্ণভাবে ব্যবহারকারীর বাস্তব প্রস্পেক্ট, ফলোআপ, কাজের অগ্রগতি ও BDT তারিখ অনুযায়ী কাজ করে—
 * কোনো বানানো/ডেমো তথ্য বা অতিরঞ্জন ব্যবহার করে না।
 */
object GwenLiveInsightEngine {

    enum class InsightTone {
        URGENT_FOLLOWUP,
        PROSPECT_GAP,
        PROGRESS,
        GUIDANCE
    }

    data class HeaderInsight(
        val id: String,
        val headlineBn: String,
        val subtitleBn: String,
        val tone: InsightTone,
        val targetRoute: String
    )

    /**
     * প্ল্যান শো (PLAN_SHOWN) বা প্রপোজাল কমপ্লিট (PROPOSAL_COMPLETE) সম্পন্ন প্রস্পেক্ট হলে
     * "প্রসপেক্ট"-এর পরিবর্তে "সম্ভাব্য গ্রাহক" হিসেবে চিহ্নিত করে।
     */
    fun isSamvabyaGrahok(prospect: Prospect): Boolean {
        val rank = ProspectPipelinePolicy.statusRank(prospect.status)
        if (rank == 1 || rank == 2) return true
        return prospect.status != "CUSTOMER" &&
            prospect.status != "TEAM_MEMBER" &&
            (prospect.planShownCount > 0L || prospect.proposalCompletedCount > 0L)
    }

    fun prospectRoleTermBn(prospect: Prospect): String =
        if (isSamvabyaGrahok(prospect)) "সম্ভাব্য গ্রাহক" else "প্রসপেক্ট"

    /**
     * নির্ধারিত ফলোআপ তারিখ বা রিমাইন্ডার সাইকেল থেকে আজ (BDT) পর্যন্ত কত দিন বকেয়া তা গণনা করে।
     */
    fun computeOverdueDays(prospect: Prospect, todayDate: LocalDate): Long {
        val anchor = BangladeshTime.parseIsoDate(prospect.followUpDateBdt) ?: return 0L
        if (!anchor.isBefore(todayDate)) return 0L
        val intervalDays = prospect.reminderIntervalDays.toInt()
        val earliestDue = if (intervalDays <= 0) {
            anchor
        } else {
            val daysSince = ChronoUnit.DAYS.between(anchor, todayDate)
            val lastInteraction = listOfNotNull(
                BangladeshTime.parseIsoDate(prospect.lastCallDateBdt),
                BangladeshTime.parseIsoDate(prospect.lastCommentDateBdt)
            ).maxOrNull()
            val totalCycles = daysSince / intervalDays
            var found = anchor.plusDays(totalCycles * intervalDays)
            for (idx in 0L..totalCycles) {
                val candidate = anchor.plusDays(idx * intervalDays)
                if (lastInteraction == null || lastInteraction.isBefore(candidate)) {
                    found = candidate
                    break
                }
            }
            found
        }
        return ChronoUnit.DAYS.between(earliestDue, todayDate).coerceAtLeast(0L)
    }

    /**
     * নতুন প্রস্পেক্ট যুক্ত না করার প্রকৃত দিন সংখ্যা গণনা করে।
     * আজই যুক্ত করা থাকলে বা কেবল আজ জয়েন করলে ০ রিটার্ন করে (ভুয়া গ্যাপ দেখায় না)।
     */
    fun computeDaysSinceLastNewProspect(
        prospects: List<Prospect>,
        joiningDateBdt: String,
        todayDate: LocalDate
    ): Long {
        val latestCreated = prospects
            .mapNotNull { BangladeshTime.parseIsoDate(it.createdDateBdt) }
            .filter { !it.isAfter(todayDate) }
            .maxOrNull()
        return when {
            latestCreated != null -> ChronoUnit.DAYS.between(latestCreated, todayDate).coerceAtLeast(0L)
            else -> {
                val joinDate = BangladeshTime.parseIsoDate(joiningDateBdt)
                if (joinDate != null && joinDate.isBefore(todayDate)) {
                    ChronoUnit.DAYS.between(joinDate, todayDate).coerceAtLeast(0L)
                } else {
                    0L
                }
            }
        }
    }

    /**
     * শীর্ষ হেডারের জন্য সময়ে সময়ে পরিবর্তনশীল (intermittent) রিয়েল-ডেটা গোয়েন ইনসাইট তালিকা তৈরি করে।
     * প্রতিটি আইটেমে একবারে একটিই সুস্পষ্ট বার্তা থাকে।
     */
    fun buildHeaderInsights(
        userName: String,
        userGender: String,
        gwenLevel: Int,
        joiningDateBdt: String,
        prospects: List<Prospect>,
        activityLogs: List<ActivityLog>,
        todayAttendance: AttendanceRecord?,
        trainedTemplates: List<GwenTemplate> = emptyList(),
        todayDate: LocalDate = BangladeshTime.todayDate(),
        nowHourBdt: Int = BangladeshTime.nowZoned().hour
    ): List<HeaderInsight> {
        val todayIso = BangladeshTime.formatDateIso(todayDate)
        val reconciledProspects = prospects.map { ProspectPipelinePolicy.reconcileProspect(it) }
        val reconciledLogs = ProspectPipelinePolicy.reconcileActivityLogsWithProspects(
            logs = activityLogs,
            prospects = reconciledProspects
        )
        val level = gwenLevel.coerceIn(1, 4)
        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, userGender, level)

        // ১) আজকের বকেয়া ও পেন্ডিং ফলোআপ বিশ্লেষণ
        val pendingFollowUps = reconciledProspects.filter { p ->
            p.status != "CUSTOMER" && p.status != "TEAM_MEMBER" &&
                FollowUpLogic.evaluate(p, todayDate).let { it.isDueToday && !it.isCompletedToday }
        }
        val overdueEntries = pendingFollowUps
            .map { p -> p to computeOverdueDays(p, todayDate) }
            .filter { it.second >= 1L }
            .sortedByDescending { it.second }

        val results = mutableListOf<HeaderInsight>()

        if (pendingFollowUps.size == 1) {
            val p = pendingFollowUps.first()
            val name = p.namePrimary.ifBlank { p.nameSecondary }.ifBlank { "একজন" }
            val term = prospectRoleTermBn(p)
            val overdueDays = computeOverdueDays(p, todayDate)
            val subtitle = if (overdueDays >= 1L) {
                "$name ($term) গত ${bn(overdueDays)} দিন ফলোআপ বাকি"
            } else {
                "আজ $name ($term)-এর ফলোআপ বাকি"
            }
            results += HeaderInsight(
                id = "followup_single_${p.id}",
                headlineBn = "গোয়েন • ফলোআপ নোট",
                subtitleBn = subtitle,
                tone = InsightTone.URGENT_FOLLOWUP,
                targetRoute = "home"
            )
        } else if (pendingFollowUps.size > 1) {
            val hasSamvabya = pendingFollowUps.any { isSamvabyaGrahok(it) }
            val hasLead = pendingFollowUps.any { !isSamvabyaGrahok(it) }
            val groupLabel = when {
                hasSamvabya && hasLead -> "সম্ভাব্য গ্রাহক ও প্রসপেক্টের"
                hasSamvabya -> "সম্ভাব্য গ্রাহকের"
                else -> "প্রসপেক্টের"
            }
            results += HeaderInsight(
                id = "followup_count_${pendingFollowUps.size}",
                headlineBn = "গোয়েন • ফলোআপ সতর্কতা",
                subtitleBn = "আজ ${bn(pendingFollowUps.size)} জন $groupLabel ফলোআপ বাকি",
                tone = InsightTone.URGENT_FOLLOWUP,
                targetRoute = "home"
            )
            // একের বেশি বকেয়া থাকলে নির্দিষ্ট ১ জনের নাম ও কত দিন বাকি তা আলাদা রোটেশনে দেখাবে
            overdueEntries.firstOrNull()?.let { (person, days) ->
                val pName = person.namePrimary.ifBlank { person.nameSecondary }.ifBlank { "একজন" }
                val term = prospectRoleTermBn(person)
                results += HeaderInsight(
                    id = "followup_overdue_${person.id}",
                    headlineBn = "গোয়েন • অগ্রাধিকার কল",
                    subtitleBn = "$pName ($term) গত ${bn(days)} দিন ফলোআপ বাকি",
                    tone = InsightTone.URGENT_FOLLOWUP,
                    targetRoute = "home"
                )
            }
        }

        // ২) নতুন প্রসপেক্ট যুক্ত করার গ্যাপ (সত্যিই না থাকলে তবেই দেখাবে)
        val gapDays = computeDaysSinceLastNewProspect(reconciledProspects, joiningDateBdt, todayDate)
        when {
            gapDays == 1L -> {
                results += HeaderInsight(
                    id = "prospect_gap_1",
                    headlineBn = "গোয়েন • কাজের তাগিদ",
                    subtitleBn = "গত ১ দিন নতুন প্রসপেক্ট যুক্ত করেননি—আজ যুক্ত করুন",
                    tone = InsightTone.PROSPECT_GAP,
                    targetRoute = "add_prospect"
                )
            }
            gapDays in 2L..3L -> {
                results += HeaderInsight(
                    id = "prospect_gap_$gapDays",
                    headlineBn = "গোয়েন • নিয়মিত প্রস্পেক্টিং",
                    subtitleBn = "গত ${bn(gapDays)} দিন নতুন প্রসপেক্ট যুক্ত করেননি—কাজে গতি বাড়ান",
                    tone = InsightTone.PROSPECT_GAP,
                    targetRoute = "add_prospect"
                )
            }
            gapDays > 3L -> {
                results += HeaderInsight(
                    id = "prospect_gap_many",
                    headlineBn = "গোয়েন • ধারাবাহিকতা জরুরি",
                    subtitleBn = "গত কয়েকদিন আপনি কোন প্রস্পেক্ট যুক্ত করেননি। সফল হতে আপনাকে নিয়মিত কাজ করতে হবে।",
                    tone = InsightTone.PROSPECT_GAP,
                    targetRoute = "add_prospect"
                )
            }
        }

        // ৩) আজকের বাস্তব কাজের উন্নতি ও অগ্রগতি
        val todayCallProspectIds = buildSet {
            reconciledLogs.filter { it.dateBdt == todayIso && (it.type == "CALL" || it.type == "FOLLOW_UP") }
                .forEach { add(it.prospectId.ifBlank { it.id }) }
            reconciledProspects.filter { it.lastCallDateBdt == todayIso }
                .forEach { add(it.id) }
        }
        val newToday = reconciledProspects.count { it.createdDateBdt == todayIso }
        val plansToday = reconciledLogs.count { it.dateBdt == todayIso && it.type == "PLAN_SHOWN" }
        val proposalsToday = reconciledLogs.count { it.dateBdt == todayIso && it.type == "PROPOSAL_COMPLETE" }
        val readingMinToday = reconciledLogs.filter { it.dateBdt == todayIso && it.type == "BOOK_READING" }.sumOf { it.minutes }
        val isCheckedIn = todayAttendance?.let { it.isCheckedIn || it.firstCheckInTimeBdt.isNotBlank() } == true

        val workChunks = buildList {
            if (todayCallProspectIds.isNotEmpty()) add("${bn(todayCallProspectIds.size)}টি ফলোআপ")
            if (newToday > 0) add("${bn(newToday)}টি নতুন প্রসপেক্ট")
            if (plansToday > 0) add("${bn(plansToday)}টি প্ল্যান শো")
            if (proposalsToday > 0) add("${bn(proposalsToday)}টি প্রপোজাল")
            if (readingMinToday > 0L) add("${bn(readingMinToday)} মি. পড়া")
        }

        if (workChunks.isNotEmpty()) {
            results += HeaderInsight(
                id = "today_progress_${workChunks.size}",
                headlineBn = "গোয়েন • আজকের উন্নতি",
                subtitleBn = "$salutation, আজ ${workChunks.joinToString(", ")} সম্পন্ন হয়েছে!",
                tone = InsightTone.PROGRESS,
                targetRoute = "dashboard"
            )
        } else if (!isCheckedIn && nowHourBdt in 8..18) {
            results += HeaderInsight(
                id = "checkin_start",
                headlineBn = "গোয়েন • দিনের শুরু",
                subtitleBn = "$salutation, আজকের চেক-ইন দিয়ে ফিল্ড কাজ শুরু করুন",
                tone = InsightTone.GUIDANCE,
                targetRoute = "home"
            )
        } else if (pendingFollowUps.isEmpty() && gapDays == 0L) {
            val activeTemplateTip = trainedTemplates.firstOrNull {
                it.isActive && it.isVerified && it.kind == "NOTIFICATION" && it.body.isNotBlank() &&
                    level in it.minLevel.toInt()..it.maxLevel.toInt()
            }?.body?.replace("{name}", salutation)?.take(90)
            results += HeaderInsight(
                id = "clear_guidance",
                headlineBn = "গোয়েন • কাজের পরামর্শ",
                subtitleBn = activeTemplateTip ?: "$salutation, ফলোআপ পরিষ্কার! নতুন সম্ভাব্য গ্রাহক তৈরিতে মন দিন",
                tone = InsightTone.GUIDANCE,
                targetRoute = "home"
            )
        }

        return results.ifEmpty {
            listOf(
                HeaderInsight(
                    id = "fresh_start",
                    headlineBn = "গোয়েন • সাফল্যের সূচনা",
                    subtitleBn = "$salutation, প্রথম প্রসপেক্ট যুক্ত করে আজকের কাজ শুরু করুন",
                    tone = InsightTone.GUIDANCE,
                    targetRoute = "add_prospect"
                )
            )
        }
    }

    /**
     * পর্যায়ক্রমিক রোটেশন টিক থেকে ঠিক ১টি হেডার ইনসাইট বেছে নেয়।
     */
    fun pickIntermittentHeaderInsight(
        insights: List<HeaderInsight>,
        tickIndex: Int
    ): HeaderInsight? {
        if (insights.isEmpty()) return null
        val safeIdx = ((tickIndex % insights.size) + insights.size) % insights.size
        return insights[safeIdx]
    }

    /**
     * হোম ও ড্যাশবোর্ডের গোয়েন কার্ডে প্রদর্শনের জন্য লাইভ র‍্যান্ডমাইজড বাংলা অনুপ্রেরণা +
     * এই ব্যবহারকারী কীভাবে নিজের কাজে উন্নতি করতে পারেন তার বাস্তব ভাবনা তৈরি করে।
     * কখনোই অনির্দিষ্ট বা ভুয়া পরিসংখ্যান ব্যবহার করে না।
     */
    fun buildCardLiveThought(
        userName: String,
        userGender: String,
        gwenLevel: Int,
        joiningDateBdt: String,
        prospects: List<Prospect>,
        activityLogs: List<ActivityLog>,
        todayAttendance: AttendanceRecord?,
        analytics: GwenUserAnalytics?,
        trainedTemplates: List<GwenTemplate> = emptyList(),
        extraGeneralDialogues: List<String> = emptyList(),
        randomSeed: Long = BangladeshTime.nowEpochMs(),
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): String {
        val todayIso = BangladeshTime.formatDateIso(todayDate)
        val level = gwenLevel.coerceIn(1, 4)
        val normGender = GwenAvatarProgressionPolicy.normalizeGender(userGender)
        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, normGender, level)
        val reconciledProspects = prospects.map { ProspectPipelinePolicy.reconcileProspect(it) }
        val reconciledLogs = ProspectPipelinePolicy.reconcileActivityLogsWithProspects(
            logs = activityLogs,
            prospects = reconciledProspects
        )

        val pendingFollowUps = reconciledProspects.filter { p ->
            p.status != "CUSTOMER" && p.status != "TEAM_MEMBER" &&
                FollowUpLogic.evaluate(p, todayDate).let { it.isDueToday && !it.isCompletedToday }
        }
        val overdueSorted = pendingFollowUps
            .map { it to computeOverdueDays(it, todayDate) }
            .filter { it.second >= 1L }
            .sortedByDescending { it.second }

        val planShownStageProspects = reconciledProspects.count {
            it.status == "PLAN_SHOWN" || (ProspectPipelinePolicy.statusRank(it.status) == 1)
        }
        val proposalStageProspects = reconciledProspects.count {
            it.status == "PROPOSAL_COMPLETE" || (ProspectPipelinePolicy.statusRank(it.status) == 2)
        }
        val readingMinutesToday = reconciledLogs
            .filter { it.dateBdt == todayIso && it.type == "BOOK_READING" }
            .sumOf { it.minutes }
        val recentCalls = reconciledLogs.count { it.type == "CALL" || it.type == "FOLLOW_UP" }
        val daysGap = computeDaysSinceLastNewProspect(reconciledProspects, joiningDateBdt, todayDate)
        val isCheckedIn = todayAttendance?.let { it.isCheckedIn || it.firstCheckInTimeBdt.isNotBlank() } == true

        val candidates = mutableListOf<String>()

        if (pendingFollowUps.isNotEmpty()) {
            val hasSamvabya = pendingFollowUps.any { isSamvabyaGrahok(it) }
            val hasLead = pendingFollowUps.any { !isSamvabyaGrahok(it) }
            val label = when {
                hasSamvabya && hasLead -> "সম্ভাব্য গ্রাহক ও প্রসপেক্ট"
                hasSamvabya -> "সম্ভাব্য গ্রাহক"
                else -> "প্রসপেক্ট"
            }
            if (pendingFollowUps.size == 1) {
                val one = pendingFollowUps.first()
                val n = one.namePrimary.ifBlank { one.nameSecondary }.ifBlank { "একজন" }
                val days = computeOverdueDays(one, todayDate)
                val msg = if (days >= 1L) {
                    "$salutation, $n (${prospectRoleTermBn(one)})-এর ফলোআপ গত ${bn(days)} দিন ধরে বাকি—আজ কল দিলে সম্পর্ক আবার সজীব হবে।"
                } else {
                    "$salutation, আজ $n (${prospectRoleTermBn(one)})-কে সময়মতো ফলোআপ দিলে আপনার কনভার্শন সম্ভাবনা অনেক বাড়বে।"
                }
                candidates += msg
            } else {
                candidates += "$salutation, আজ ${bn(pendingFollowUps.size)} জন $label ফলোআপের অপেক্ষায়—অগ্রাধিকার তালিকা ধরে এগোলে দ্রুত ক্লোজিং আসবে।"
                overdueSorted.firstOrNull()?.let { (person, days) ->
                    val n = person.namePrimary.ifBlank { person.nameSecondary }.ifBlank { "একজন" }
                    candidates += "$salutation, $n (${prospectRoleTermBn(person)}) গত ${bn(days)} দিন ফলোআপ বাকি—পুরনো লিডে যোগাযোগ ফিরিয়ে আনাই আজকের সেরা উন্নতি।"
                }
            }
        }

        if (planShownStageProspects > 0 || proposalStageProspects > 0) {
            val activePipelineCount = planShownStageProspects + proposalStageProspects
            candidates += "$salutation, আপনার ${bn(activePipelineCount)} জন সম্ভাব্য গ্রাহক এখন প্ল্যান বা প্রপোজাল ধাপে আছেন—সঠিক যত্নে এরাই পলিসিতে রূপান্তর হবেন।"
        }

        when {
            daysGap == 1L -> candidates += "$salutation, গতকাল নতুন প্রসপেক্ট যোগ হয়নি—আজ অন্তত ১ জন নতুন প্রসপেক্ট যোগ করলে আপনার পাইপলাইন সবসময় তাজা থাকবে।"
            daysGap in 2L..3L -> candidates += "$salutation, গত ${bn(daysGap)} দিন নতুন প্রসপেক্ট যোগ হয়নি—প্রতিদিন নতুন মানুষের সাথে পরিচিতি বাড়ালেই আয় ধারাবাহিক হবে।"
            daysGap > 3L -> candidates += "$salutation, গত কয়েকদিন নতুন প্রস্পেক্ট যুক্ত হয়নি—পেশায় নিজের আগের রেকর্ড ছাড়িয়ে যেতে আজ থেকেই নিয়মিত নতুন নাম যোগ করুন।"
        }

        if (readingMinutesToday < 15L) {
            candidates += "$salutation, স্কুলে প্রতিদিন অন্তত ২০ মিনিট বই ও বীমা পাঠ পড়লে ক্লায়েন্টের আপত্তি সামলানো আপনার জন্য অনেক সহজ হবে।"
        } else {
            candidates += "$salutation, আজ ${bn(readingMinutesToday)} মিনিট বই পড়েছেন—শেখার এই অভ্যাসই আপনাকে একজন দক্ষ লিডারে পরিণত করবে!"
        }

        if (!isCheckedIn) {
            candidates += "$salutation, প্রতিদিনের নিয়মিত চেক-ইন ও গোছানো শুরু আত্মবিশ্বাস বাড়ায়—আজ আপনার লক্ষ্য নিজের পূর্ববর্তী সেরা কাজের রেকর্ড ছাড়িয়ে যাওয়া।"
        } else if (recentCalls > 0) {
            candidates += "$salutation, আপনি যে পরিশ্রম করছেন তা বৃথা যাবে না—প্রতিটি সৎ কল ও ফলোআপ আপনাকে গার্ডিয়ান লাইফের পরবর্তী মাইলফলকের কাছে নিয়ে যাচ্ছে।"
        }

        if (analytics != null && analytics.nextIncomeTarget > 0L) {
            val incText = BangladeshTime.formatBdCurrency(analytics.nextIncomeTarget.toDouble())
            candidates += "$salutation, আপনার নিজের পরবর্তী আয়ের মাইলফলক $incText—প্রতিদিনের ছোট ও ধারাবাহিক ফলোআপই এই লক্ষ্য সহজ করবে।"
        }

        // জেমিনির প্রশিক্ষিত সক্রিয় টেমপ্লেট (যদি থাকে) র‍্যান্ডম পুলে যুক্ত করা
        trainedTemplates
            .filter {
                it.isActive &&
                    it.isVerified &&
                    it.body.isNotBlank() &&
                    level in it.minLevel.toInt()..it.maxLevel.toInt() &&
                    (it.targetGender.equals("ALL", true) || (normGender.isNotBlank() && it.targetGender.equals(normGender, true)))
            }
            .take(4)
            .forEach { tpl ->
                candidates += tpl.body.replace("{name}", salutation).trim()
            }

        // সাধারণ অনুমোদিত ডায়ালগ (ক্লাউড ও লোকাল ব্রেইন থেকে — DRAG_DROP/AUTO_DODGE বাদে)
        extraGeneralDialogues
            .map { GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(it.replace("{name}", salutation).trim()) }
            .filter { line ->
                line.isNotBlank() &&
                    !line.contains("{") &&
                    !line.contains("নতুন জায়গাটা") &&
                    !line.contains("ঘুরিয়ে বসালে") &&
                    !line.contains("বাটনের ওপর ছিলাম") &&
                    !line.contains("জায়গা ছেড়ে দিলাম")
            }
            .forEach { candidates += it }

        val finalPool = candidates.distinct().ifEmpty {
            listOf("$salutation, আজকের প্রতিটি সৎ প্রচেষ্টা ও ফলোআপ আপনাকে গার্ডিয়ান লাইফে আরও শক্তিশালী অবস্থানে নিয়ে যাবে।")
        }
        val index = ((kotlin.math.abs(randomSeed) % finalPool.size.toLong()).toInt()).coerceIn(0, finalPool.lastIndex)
        return finalPool[index]
    }

    private fun bn(value: Int): String = BangladeshTime.toBengaliDigits(value.toString())
    private fun bn(value: Long): String = BangladeshTime.toBengaliDigits(value.toString())
}
