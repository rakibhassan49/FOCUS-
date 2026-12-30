package com.example.domain.gwen

import com.example.BuildConfig
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.GwenAuditLog
import com.example.data.model.GwenFeedbackEntry
import com.example.data.model.GwenSystemState
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import org.json.JSONArray
import org.json.JSONObject

/**
 * কেন্দ্রীয় রিড-অনলি স্টেট ইঞ্জিন (`getFullAppStateForAI()`):
 * - সব রাউট, এরর, ইউজার/টার্গেট, চেক-ইন, প্রস্পেক্ট/ফলোআপ, বই পড়া, টেমপ্লেট ও গোয়েনের বয়স নিয়ে
 *   কম্প্যাক্ট JSON স্ন্যাপশট তৈরি করে।
 * - API কি, পাসওয়ার্ড বা কোনো সংবেদনশীল সিক্রেট কখনোই স্ন্যাপশটে রাখে না।
 * - টোকেন ও মেমরি সাশ্রয়ের জন্য ফিল্টার্ড সামারি ও সংক্ষিপ্ত ক্যাশিং ব্যবহার করে।
 */
object FocusAiStateSnapshotEngine {

    private const val CACHE_TTL_MS = 5_000L

    @Volatile
    private var lastCacheKey: String = ""
    @Volatile
    private var lastCachedJson: String = ""
    @Volatile
    private var lastCachedAtMs: Long = 0L

    private val SECRET_KEY_REGEX = Regex(
        "(?i)(apikey|api_key|password|passwd|secret|token|bearer|privatekey|private_key|authorization)"
    )
    private val GOOGLE_KEY_VALUE_REGEX = Regex("AIza[0-9A-Za-z_\\-]{15,}")

    data class SnapshotInput(
        val activeRoute: String,
        val pageContext: String,
        val isOnline: Boolean,
        val isAdmin: Boolean,
        val hologramEnabled: Boolean,
        val liteModeActive: Boolean,
        val gwenMoodLabel: String,
        val user: UserProfile?,
        val appSettings: AppSettings,
        val todayAttendance: AttendanceRecord?,
        val prospects: List<Prospect>,
        val activityLogs: List<ActivityLog>,
        val gwenState: GwenSystemState,
        val templates: List<GwenTemplate>,
        val allAnalytics: List<GwenUserAnalytics>,
        val feedback: List<GwenFeedbackEntry>,
        val auditLogs: List<GwenAuditLog>,
        val recentErrors: List<String> = emptyList()
    )

    fun sanitizeText(raw: String): String {
        if (raw.isBlank()) return ""
        return GOOGLE_KEY_VALUE_REGEX.replace(raw, "[REDACTED_KEY]")
            .replace(Regex("(?i)(bearer\\s+)[A-Za-z0-9\\-._~+/]+=*"), "$1[REDACTED]")
            .trim()
            .take(260)
    }

    /**
     * কম্প্যাক্ট, সিক্রেট-মুক্ত ও ক্যাশড JSON স্ন্যাপশট রিটার্ন করে।
     */
    fun getFullAppStateForAI(
        input: SnapshotInput,
        forceRefresh: Boolean = false,
        nowMs: Long = BangladeshTime.nowEpochMs()
    ): String {
        val todayIso = BangladeshTime.todayIso()
        val key = buildString {
            append(todayIso).append('|')
            append(input.activeRoute).append('|')
            append(input.isOnline).append('|')
            append(input.prospects.size).append('|')
            append(input.activityLogs.size).append('|')
            append(input.templates.size).append('|')
            append(input.feedback.size).append('|')
            append(input.recentErrors.size).append('|')
            append(input.gwenState.iqScore).append('|')
            append(input.gwenState.lastRunDateBdt).append('|')
            append(input.gwenState.dailyCallCount).append('|')
            append(input.todayAttendance?.isCheckedIn ?: false).append('|')
            append(input.hologramEnabled).append('|')
            append(input.liteModeActive)
        }
        if (!forceRefresh && key == lastCacheKey && (nowMs - lastCachedAtMs) in 0..CACHE_TTL_MS && lastCachedJson.isNotBlank()) {
            return lastCachedJson
        }

        val cycleState = AccountingCyclePolicy.resolveCycleState(input.appSettings)
        val gwenAgeYears = GwenAvatarProgressionPolicy.computeGwenAgeYears(
            startedAtMs = input.gwenState.startedAtMs,
            ageMonthsFallback = input.gwenState.ageMonths,
            nowMs = nowMs
        )
        val iqCap = GwenIqEvaluator.iqCapForAgeYears(gwenAgeYears)

        val statusCounts = input.prospects.groupingBy { it.status.ifBlank { "LEAD" } }.eachCount()
        val dueTodayCount = input.prospects.count {
            it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso &&
                it.status != "CUSTOMER" && it.lastCallDateBdt != todayIso && it.lastCommentDateBdt != todayIso
        }
        val completedFollowUpToday = input.prospects.count {
            it.lastCallDateBdt == todayIso || it.lastCommentDateBdt == todayIso
        }
        val todayReadingMin = input.activityLogs
            .filter { it.type == "BOOK_READING" && it.dateBdt == todayIso }
            .sumOf { it.minutes }
        val totalReadingMin = input.activityLogs
            .filter { it.type == "BOOK_READING" }
            .sumOf { it.minutes }

        val weakUsersArray = JSONArray()
        input.allAnalytics.sortedBy { it.overallSuccessPct }.take(5).forEach { u ->
            weakUsersArray.put(
                JSONObject().apply {
                    put("name", sanitizeText(u.userName))
                    put("successPct", u.overallSuccessPct.toInt())
                    put("followUpPct", u.followUpRatePct.toInt())
                    put("attendancePct", u.attendanceRatePct.toInt())
                    put("readingPct", u.readingConsistencyPct.toInt())
                    put("hasData", GwenAvatarProgressionPolicy.hasRealAnalyticsData(u))
                }
            )
        }

        val urgentProspectsArray = JSONArray()
        input.prospects
            .filter { it.status != "CUSTOMER" && it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso }
            .take(5)
            .forEach { p ->
                urgentProspectsArray.put(
                    JSONObject().apply {
                        put("name", sanitizeText(p.namePrimary))
                        put("status", p.status)
                        put("followUpDateBdt", p.followUpDateBdt)
                    }
                )
            }

        val recentLogsArray = JSONArray()
        input.auditLogs.take(6).forEach { l ->
            recentLogsArray.put(
                JSONObject().apply {
                    put("dateBdt", l.dateBdt)
                    put("timeBdt", l.timeBdt)
                    put("actor", l.actor)
                    put("what", sanitizeText(l.what))
                    put("count", l.count)
                }
            )
        }

        val errorsArray = JSONArray()
        input.recentErrors.takeLast(5).forEach { err ->
            val clean = sanitizeText(err)
            if (clean.isNotBlank()) errorsArray.put(clean)
        }

        val uiBoundsArray = JSONArray()
        AppStateRegistry.currentBoundsSnapshot(24).forEach { b ->
            uiBoundsArray.put(
                JSONObject().apply {
                    put("id", sanitizeText(b.id))
                    put("route", sanitizeText(b.route))
                    put("left", b.rect.left.toInt())
                    put("top", b.rect.top.toInt())
                    put("right", b.rect.right.toInt())
                    put("bottom", b.rect.bottom.toInt())
                }
            )
        }

        val allMenusArray = JSONArray()
        AppStateRegistry.ALL_MENU_ROUTES.forEach { allMenusArray.put(it) }

        val sectionSummariesObj = JSONObject()
        AppStateRegistry.getAllSectionSummaries().forEach { (section, kv) ->
            val secObj = JSONObject()
            kv.forEach { (k, v) ->
                if (!SECRET_KEY_REGEX.containsMatchIn(k)) {
                    secObj.put(k, sanitizeText(v))
                }
            }
            sectionSummariesObj.put(sanitizeText(section), secObj)
        }

        val root = JSONObject().apply {
            put(
                "meta",
                JSONObject().apply {
                    put("dateBdt", todayIso)
                    put("timeBdt", BangladeshTime.formatNowTimeBn())
                    put("activeRoute", sanitizeText(input.activeRoute))
                    put("pageContext", sanitizeText(input.pageContext))
                    put("isOnline", input.isOnline)
                    put("isAdmin", input.isAdmin)
                    put("appVersion", BuildConfig.VERSION_NAME)
                    put("readOnlyMode", false)
                    put("fullAccessEnabled", true)
                    put("cycleStartBdt", cycleState.activeStart.toString())
                    put("cycleEndBdt", cycleState.activeEnd.toString())
                    put("observerActive", AppStateRegistry.observerActive.value)
                    put("observerLastHeartbeatBdt", AppStateRegistry.lastHeartbeatBdt.value)
                }
            )
            put("allMenus", allMenusArray)
            put("sectionSummaries", sectionSummariesObj)
            put("uiBounds", uiBoundsArray)
            put(
                "gwen",
                JSONObject().apply {
                    put("name", "G.W.E.N (গোয়েন)")
                    put("ageYears", gwenAgeYears)
                    put("level", input.gwenState.level.toInt().coerceIn(1, 4))
                    put("mood", input.gwenMoodLabel)
                    put("iqScore", input.gwenState.iqScore.coerceIn(0.0, GwenIqEvaluator.MAX_IQ))
                    put("iqCap", iqCap)
                    put("hologramEnabled", input.hologramEnabled)
                    put("liteMode", input.liteModeActive)
                    put("lastRunDateBdt", input.gwenState.lastRunDateBdt)
                    put("lastRunTimeBdt", input.gwenState.lastRunTimeBdt)
                    put("dailyCallCount", input.gwenState.dailyCallCount)
                    put("safeDailyTarget", input.gwenState.safeDailyTarget)
                    put("activeRules", sanitizeText(input.gwenState.activeRulesSummary))
                }
            )
            put(
                "user",
                JSONObject().apply {
                    put("name", sanitizeText(input.user?.name.orEmpty()))
                    put("designation", input.user?.designation.orEmpty())
                    put("gender", input.user?.gender.orEmpty())
                    put("isActive", input.user?.isActive == true)
                    put("joiningDateBdt", input.user?.joiningDateBdt.orEmpty())
                    input.user?.parsedTargetConfig()?.let { t ->
                        put(
                            "targets",
                            JSONObject().apply {
                                put("period", t.period)
                                put("invite", t.invite)
                                put("followUp", t.followUp)
                                put("planShow", t.planShow)
                                put("proposal", t.proposalComplete)
                                put("policySell", t.policySell)
                                put("readingMin", t.bookReadingMinutes)
                            }
                        )
                    }
                }
            )
            put(
                "attendance",
                JSONObject().apply {
                    put("isCheckedIn", input.todayAttendance?.isCheckedIn == true)
                    put("totalMinutesToday", input.todayAttendance?.totalMinutes ?: 0L)
                    put("firstCheckInTimeBdt", input.todayAttendance?.firstCheckInTimeBdt.orEmpty())
                }
            )
            put(
                "prospects",
                JSONObject().apply {
                    put("total", input.prospects.size)
                    put("leads", statusCounts["LEAD"] ?: 0)
                    put("planShown", statusCounts["PLAN_SHOWN"] ?: 0)
                    put("proposalComplete", statusCounts["PROPOSAL_COMPLETE"] ?: 0)
                    put("customers", statusCounts["CUSTOMER"] ?: 0)
                    put("teamMembers", statusCounts["TEAM_MEMBER"] ?: 0)
                    put("dueFollowUpToday", dueTodayCount)
                    put("followUpDoneToday", completedFollowUpToday)
                    put("urgentList", urgentProspectsArray)
                }
            )
            put(
                "reading",
                JSONObject().apply {
                    put("todayMinutes", todayReadingMin)
                    put("totalMinutes", totalReadingMin)
                }
            )
            put(
                "templates",
                JSONObject().apply {
                    put("total", input.templates.size)
                    put("verified", input.templates.count { it.isVerified })
                    put("draft", input.templates.count { !it.isVerified })
                }
            )
            put(
                "feedback",
                JSONObject().apply {
                    put("correctCount", input.feedback.count { it.verdict.equals("CORRECT", true) })
                    put("wrongCount", input.feedback.count { it.verdict.equals("WRONG", true) })
                }
            )
            put("weakFunnelUsers", weakUsersArray)
            put("recentAuditLogs", recentLogsArray)
            put("recentErrors", errorsArray)
        }

        // শেষ নিরাপত্তা ছাঁকনি: কোনো সংবেদনশীল কি-নেম থাকলে তা মুছে দেওয়া
        stripSensitiveKeys(root)
        val json = root.toString()
        lastCacheKey = key
        lastCachedJson = json
        lastCachedAtMs = nowMs
        return json
    }

    private fun stripSensitiveKeys(obj: JSONObject) {
        val keys = obj.keys().asSequence().toList()
        for (k in keys) {
            if (SECRET_KEY_REGEX.containsMatchIn(k)) {
                obj.remove(k)
            } else {
                when (val v = obj.opt(k)) {
                    is JSONObject -> stripSensitiveKeys(v)
                    is JSONArray -> {
                        for (i in 0 until v.length()) {
                            val item = v.opt(i)
                            if (item is JSONObject) stripSensitiveKeys(item)
                        }
                    }
                }
            }
        }
    }

    fun invalidateCache() {
        lastCacheKey = ""
        lastCachedJson = ""
        lastCachedAtMs = 0L
    }
}
