package com.example.domain.dashboard

import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.cbs.CbsCalculator
import com.example.domain.cbs.Designation
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import java.time.LocalDate
import kotlin.math.abs

data class GlilMonthCycle(
    val monthKey: String,
    val labelBn: String,
    val cycleStart: LocalDate,
    val cycleEnd: LocalDate,
    val shortTitleBn: String = labelBn
)

data class CalledProspectDetail(
    val prospectId: String,
    val name: String,
    val callCount: Int,
    val lastCalledTimeBn: String = "",
    val lastNote: String = ""
)

data class SessionDetail(
    val checkInTimeBn: String,
    val checkOutTimeBn: String,
    val durationMinutes: Long,
    val isOngoing: Boolean = false,
    val autoClosedAt9Pm: Boolean = false
)

data class DailyAttendanceDetail(
    val dateIso: String,
    val firstCheckInBn: String,
    val lastCheckOutBn: String,
    val totalMinutes: Long,
    val sessions: List<SessionDetail>
)

data class PeriodMetricsSnapshot(
    val fromDate: LocalDate,
    val toDate: LocalDate,
    val prospects: Int,
    val customers: Int,
    val convertedTotal: Int,
    val followUps: Int,
    val calls: Int,
    val conversionRatePct: Double,
    val commission: Double,
    val quarterlyBonus: Double,
    val yearlyBonus: Double,
    val teamMembers: Int = 0,
    val workMinutes: Long = 0L,
    val calledProspects: List<CalledProspectDetail> = emptyList(),
    val dailyAttendance: List<DailyAttendanceDetail> = emptyList()
)

data class MetricComparisonBadge(
    val textBn: String,
    val isPositive: Boolean,
    val isNegative: Boolean
)

data class MonthlyOrDailyReportComparison(
    val hasPreviousPeriod: Boolean,
    val previousLabelBn: String,
    val prospects: MetricComparisonBadge,
    val customers: MetricComparisonBadge,
    val followUps: MetricComparisonBadge,
    val calls: MetricComparisonBadge,
    val conversionRate: MetricComparisonBadge,
    val commission: MetricComparisonBadge
)

/**
 * Pure Bangladesh-Time (Asia/Dhaka) GLIL Monthly & Past-Day Report calculator.
 * Enforces strict boundaries starting from the user's app start date and never includes future days.
 */
object MonthlyReportCalculator {

    private val BENGALI_MONTHS = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )

    fun resolveAppStartDate(
        currentUser: UserProfile?,
        ownProspects: List<Prospect>,
        ownActivityLogs: List<ActivityLog>,
        ownAttendance: List<AttendanceRecord> = emptyList(),
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): LocalDate {
        val candidates = mutableListOf<LocalDate>()
        val reconciledProspects = ownProspects.map { ProspectPipelinePolicy.reconcileProspect(it) }
        val reconciledLogs = ProspectPipelinePolicy.reconcileActivityLogsWithProspects(
            logs = ownActivityLogs,
            prospects = reconciledProspects
        )
        BangladeshTime.parseIsoDate(currentUser?.joiningDateBdt.orEmpty())?.let { candidates += it }
        reconciledProspects.forEach { p ->
            BangladeshTime.parseIsoDate(p.createdDateBdt)?.let { candidates += it }
            BangladeshTime.parseIsoDate(p.convertedDateBdt)?.let { candidates += it }
        }
        reconciledLogs.forEach { l ->
            BangladeshTime.parseIsoDate(l.dateBdt)?.let { candidates += it }
        }
        ownAttendance.forEach { a ->
            BangladeshTime.parseIsoDate(a.dateBdt)?.let { candidates += it }
        }
        val earliest = candidates.filter { !it.isAfter(todayDate) }.minOrNull()
        return earliest ?: todayDate
    }

    fun glilShortTitleBn(cycleEnd: LocalDate, cycleStart: LocalDate): String {
        val (y, m) = BangladeshTime.resolveGuardianYearMonth(cycleStart, cycleEnd)
        val monthName = BENGALI_MONTHS.getOrElse(m - 1) { "" }
        val yearBn = BangladeshTime.toBengaliDigits(y.toString())
        return "$monthName $yearBn"
    }

    fun glilMonthLabelBn(cycleEnd: LocalDate, cycleStart: LocalDate): String {
        val title = glilShortTitleBn(cycleEnd, cycleStart)
        val startStr = BangladeshTime.toBengaliDigits(
            "${cycleStart.dayOfMonth.toString().padStart(2, '0')}/${cycleStart.monthValue.toString().padStart(2, '0')}"
        )
        val endStr = BangladeshTime.toBengaliDigits(
            "${cycleEnd.dayOfMonth.toString().padStart(2, '0')}/${cycleEnd.monthValue.toString().padStart(2, '0')}"
        )
        return "$title ($startStr - $endStr)"
    }

    private fun uniqueMonthKey(
        baseKey: String,
        usedKeys: MutableSet<String>,
        cycleStart: LocalDate
    ): String {
        val candidate = if (baseKey !in usedKeys) baseKey else "${baseKey}_${cycleStart}"
        usedKeys.add(candidate)
        return candidate
    }

    fun buildAvailableGlilMonths(
        appStartDate: LocalDate,
        cycleEndDay: Int,
        todayDate: LocalDate = BangladeshTime.todayDate(),
        currentCycleStartDateBdt: String = "",
        currentCycleEndDateBdt: String = "",
        cycleHistory: List<com.example.data.model.BusinessCycleEntry> = emptyList()
    ): List<GlilMonthCycle> {
        val safeStart = if (appStartDate.isAfter(todayDate)) todayDate else appStartDate
        val hasCustomRange = currentCycleEndDateBdt.isNotBlank() || cycleHistory.isNotEmpty()
        val usedKeys = HashSet<String>()
        if (!hasCustomRange) {
            val (firstStart, firstEnd) = BangladeshTime.currentCycleRange(cycleEndDay, safeStart)
            val (currentStart, _) = BangladeshTime.currentCycleRange(cycleEndDay, todayDate)

            val cycles = mutableListOf<GlilMonthCycle>()
            var cursorStart = firstStart
            var cursorEnd = firstEnd
            var guard = 0
            while (!cursorStart.isAfter(currentStart) && !cursorStart.isAfter(todayDate) && guard < 120) {
                val monthKey = uniqueMonthKey(
                    baseKey = BangladeshTime.guardianMonthKey(cursorStart, cursorEnd),
                    usedKeys = usedKeys,
                    cycleStart = cursorStart
                )
                cycles += GlilMonthCycle(
                    monthKey = monthKey,
                    labelBn = glilMonthLabelBn(cursorEnd, cursorStart),
                    cycleStart = cursorStart,
                    cycleEnd = cursorEnd,
                    shortTitleBn = glilShortTitleBn(cursorEnd, cursorStart)
                )
                val nextRef = cursorEnd.plusDays(1L)
                val (nextStart, nextEnd) = BangladeshTime.currentCycleRange(cycleEndDay, nextRef)
                if (!nextStart.isAfter(cursorStart)) break
                cursorStart = nextStart
                cursorEnd = nextEnd
                guard += 1
            }
            return cycles.reversed()
        }

        val reconciled = AccountingCyclePolicy.reconcileSettings(
            settings = com.example.data.model.AppSettings(
                cycleEndDay = cycleEndDay.toLong(),
                currentCycleStartDateBdt = currentCycleStartDateBdt,
                currentCycleEndDateBdt = currentCycleEndDateBdt,
                cycleHistory = cycleHistory.map { it.toMap() }
            ),
            nowEpochMs = AccountingCyclePolicy.endOfBdtDayEpochMs(todayDate)
        )
        val effStartStr = reconciled.settings.currentCycleStartDateBdt
        val effEndStr = reconciled.settings.currentCycleEndDateBdt
        val effHistory = reconciled.history

        val (firstStart, firstEnd) = BangladeshTime.resolveActiveCycleRange(
            cycleEndDay = cycleEndDay,
            cycleStartDateBdt = effStartStr,
            cycleEndDateBdt = effEndStr,
            cycleHistory = effHistory,
            referenceDate = safeStart
        )
        val (currentStart, _) = BangladeshTime.resolveActiveCycleRange(
            cycleEndDay = cycleEndDay,
            cycleStartDateBdt = effStartStr,
            cycleEndDateBdt = effEndStr,
            cycleHistory = effHistory,
            referenceDate = todayDate
        )

        val cycles = mutableListOf<GlilMonthCycle>()
        var cursorStart = firstStart
        var cursorEnd = firstEnd
        var guard = 0
        while (!cursorStart.isAfter(currentStart) && !cursorStart.isAfter(todayDate) && guard < 120) {
            val monthKey = uniqueMonthKey(
                baseKey = BangladeshTime.guardianMonthKey(cursorStart, cursorEnd),
                usedKeys = usedKeys,
                cycleStart = cursorStart
            )
            cycles += GlilMonthCycle(
                monthKey = monthKey,
                labelBn = glilMonthLabelBn(cursorEnd, cursorStart),
                cycleStart = cursorStart,
                cycleEnd = cursorEnd,
                shortTitleBn = glilShortTitleBn(cursorEnd, cursorStart)
            )
            val nextRef = cursorEnd.plusDays(1L)
            val (nextStart, nextEnd) = BangladeshTime.resolveActiveCycleRange(
                cycleEndDay = cycleEndDay,
                cycleStartDateBdt = effStartStr,
                cycleEndDateBdt = effEndStr,
                cycleHistory = effHistory,
                referenceDate = nextRef
            )
            if (!nextStart.isAfter(cursorStart)) break
            cursorStart = nextStart
            cursorEnd = nextEnd
            guard += 1
        }
        return cycles.reversed()
    }

    fun previousGlilCycle(
        cycle: GlilMonthCycle,
        cycleEndDay: Int,
        cycleHistory: List<com.example.data.model.BusinessCycleEntry> = emptyList(),
        currentCycleStartDateBdt: String = "",
        currentCycleEndDateBdt: String = ""
    ): GlilMonthCycle {
        val prevRef = cycle.cycleStart.minusDays(1L)
        val (pStart, pEnd) = if (cycleHistory.isNotEmpty() || currentCycleEndDateBdt.isNotBlank()) {
            BangladeshTime.resolveActiveCycleRange(
                cycleEndDay = cycleEndDay,
                cycleStartDateBdt = currentCycleStartDateBdt,
                cycleEndDateBdt = currentCycleEndDateBdt,
                cycleHistory = cycleHistory,
                referenceDate = prevRef
            )
        } else {
            BangladeshTime.currentCycleRange(cycleEndDay, prevRef)
        }
        val monthKey = BangladeshTime.guardianMonthKey(pStart, pEnd)
        return GlilMonthCycle(
            monthKey = monthKey,
            labelBn = glilMonthLabelBn(pEnd, pStart),
            cycleStart = pStart,
            cycleEnd = pEnd,
            shortTitleBn = glilShortTitleBn(pEnd, pStart)
        )
    }

    /**
     * Returns strictly completed past days inside [month] starting from [appStartDate],
     * never including today or any future date.
     */
    fun buildSelectablePastDays(
        month: GlilMonthCycle,
        appStartDate: LocalDate,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): List<LocalDate> {
        val yesterday = todayDate.minusDays(1L)
        val effectiveStart = maxOf(month.cycleStart, appStartDate)
        val effectiveEnd = minOf(month.cycleEnd, yesterday)
        if (effectiveEnd.isBefore(effectiveStart)) return emptyList()

        val days = mutableListOf<LocalDate>()
        var cursor = effectiveStart
        var guard = 0
        while (!cursor.isAfter(effectiveEnd) && guard < 40) {
            days += cursor
            cursor = cursor.plusDays(1L)
            guard += 1
        }
        return days.reversed()
    }

    fun computeMetricsForRange(
        fromDate: LocalDate,
        toDate: LocalDate,
        ownProspects: List<Prospect>,
        ownActivityLogs: List<ActivityLog>,
        designation: Designation,
        todayDate: LocalDate = BangladeshTime.todayDate(),
        includePeriodBonuses: Boolean = true,
        bonusAnchorDate: LocalDate = toDate,
        ownAttendance: List<AttendanceRecord> = emptyList(),
        nowEpochMs: Long = BangladeshTime.nowEpochMs(),
        appSettings: com.example.data.model.AppSettings? = null
    ): PeriodMetricsSnapshot {
        val clampedTo = if (toDate.isAfter(todayDate)) todayDate else toDate
        if (clampedTo.isBefore(fromDate)) {
            return PeriodMetricsSnapshot(
                fromDate = fromDate,
                toDate = clampedTo,
                prospects = 0,
                customers = 0,
                convertedTotal = 0,
                followUps = 0,
                calls = 0,
                conversionRatePct = 0.0,
                commission = 0.0,
                quarterlyBonus = 0.0,
                yearlyBonus = 0.0,
                teamMembers = 0,
                workMinutes = 0L,
                calledProspects = emptyList(),
                dailyAttendance = emptyList()
            )
        }

        val resolvedSettings = appSettings ?: com.example.data.model.AppSettings(cycleEndDay = 15L)
        val cycleState = if (appSettings != null) {
            AccountingCyclePolicy.resolveCycleState(appSettings, nowEpochMs)
        } else {
            null
        }
        val matchingClosedEntry = cycleState?.closedHistory?.firstOrNull { entry ->
            entry.startDateBdt == fromDate.toString() && entry.endDateBdt == toDate.toString()
        }
        val closedEndDayCutoffMs = matchingClosedEntry?.closedAtEpochMs?.takeIf {
            it > 0L && toDate == clampedTo && it < AccountingCyclePolicy.endOfBdtDayEpochMs(clampedTo)
        } ?: 0L

        fun inRange(iso: String, eventEpochMs: Long = 0L): Boolean {
            val d = BangladeshTime.parseIsoDate(iso) ?: return false
            if (d.isBefore(fromDate) || d.isAfter(clampedTo)) return false
            if (closedEndDayCutoffMs > 0L && d == clampedTo && eventEpochMs > 0L && eventEpochMs >= closedEndDayCutoffMs) {
                return false
            }
            return true
        }

        val reconciledProspects = ownProspects.map { ProspectPipelinePolicy.reconcileProspect(it) }
        val prospectById = reconciledProspects.associateBy { it.id }
        val reconciledLogs = ProspectPipelinePolicy.reconcileActivityLogsWithProspects(
            logs = ownActivityLogs,
            prospects = reconciledProspects
        )

        val createdCount = reconciledProspects.count { p ->
            val createdMs = p.createdEpochMs.takeIf { it > 0L } ?: (p.createdAt?.toDate()?.time ?: 0L)
            inRange(p.createdDateBdt, createdMs)
        }
        val convertedInRange = reconciledProspects.filter { p ->
            (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER") && inRange(p.convertedDateBdt, p.convertedEpochMs)
        }
        val customerCount = convertedInRange.count { it.status == "CUSTOMER" }
        val teamMemberCount = convertedInRange.count { it.status == "TEAM_MEMBER" }
        val convertedTotal = convertedInRange.size
        val commission = convertedInRange.sumOf { it.commissionEarned }

        // Count calls accurately without double-counting log + lastCallDateBdt for same prospect on same date
        val callLogsInRange = reconciledLogs.filter {
            it.type == "CALL" && inRange(it.dateBdt, it.createdAt?.toDate()?.time ?: 0L)
        }
        val callLogKeys = callLogsInRange
            .filter { it.prospectId.isNotBlank() }
            .mapTo(HashSet()) { "${it.prospectId}_${it.dateBdt}" }
        val unloggedProspectCallsList = reconciledProspects.filter { p ->
            inRange(p.lastCallDateBdt, p.lastCallEpochMs) && "${p.id}_${p.lastCallDateBdt}" !in callLogKeys
        }
        val callsCount = callLogsInRange.size + unloggedProspectCallsList.size

        // Aggregate called prospect details (names, counts, latest time/note)
        data class MutableCallAgg(
            val prospectId: String,
            val name: String,
            var count: Int = 0,
            var latestEpoch: Long = 0L,
            var latestTimeBn: String = "",
            var latestNote: String = ""
        )
        val callAggMap = linkedMapOf<String, MutableCallAgg>()
        callLogsInRange.forEach { log ->
            val p = prospectById[log.prospectId]
            val key = log.prospectId.ifBlank { "log_${log.id}" }
            val name = p?.namePrimary?.ifBlank { p.nameSecondary }
                ?: log.note.substringAfter("কল:").trim().takeIf { it.isNotBlank() }
                ?: "প্রস্পেক্ট"
            val agg = callAggMap.getOrPut(key) {
                MutableCallAgg(prospectId = log.prospectId, name = name)
            }
            agg.count += 1
            val logEpoch = log.createdAt?.toDate()?.time ?: 0L
            if (logEpoch >= agg.latestEpoch) {
                agg.latestEpoch = logEpoch
                if (logEpoch > 0L) {
                    agg.latestTimeBn = BangladeshTime.formatEpochDateTimeBn(logEpoch)
                } else if (log.dateBdt.isNotBlank()) {
                    agg.latestTimeBn = BangladeshTime.formatDisplayDate(log.dateBdt)
                }
                if (log.note.isNotBlank()) agg.latestNote = log.note
            }
        }
        unloggedProspectCallsList.forEach { p ->
            val key = p.id.ifBlank { p.namePrimary }
            val name = p.namePrimary.ifBlank { p.nameSecondary }.ifBlank { "প্রস্পেক্ট" }
            val agg = callAggMap.getOrPut(key) {
                MutableCallAgg(prospectId = p.id, name = name)
            }
            agg.count += 1
            val ep = p.lastCallEpochMs
            if (ep >= agg.latestEpoch) {
                agg.latestEpoch = ep
                agg.latestTimeBn = p.lastCallAtBdt.ifBlank {
                    if (ep > 0L) BangladeshTime.formatEpochDateTimeBn(ep)
                    else BangladeshTime.formatDisplayDate(p.lastCallDateBdt)
                }
                if (p.lastComment.isNotBlank()) agg.latestNote = p.lastComment
            }
        }
        val calledProspectsList = callAggMap.values
            .sortedWith(compareByDescending<MutableCallAgg> { it.latestEpoch }.thenByDescending { it.count })
            .map {
                CalledProspectDetail(
                    prospectId = it.prospectId,
                    name = it.name,
                    callCount = it.count,
                    lastCalledTimeBn = it.latestTimeBn,
                    lastNote = it.latestNote
                )
            }

        // Count follow-ups per day (distinct prospects touched by call/followup/post-creation comment logs or last call/post-creation comment date)
        val createdByProspectId = reconciledProspects
            .filter { it.id.isNotBlank() }
            .associate { it.id to it.createdDateBdt }
        val followUpKeys = HashSet<String>()
        reconciledLogs.forEachIndexed { idx, log ->
            if (!inRange(log.dateBdt)) return@forEachIndexed
            val isFollowUp = log.type == "CALL" || log.type == "FOLLOWUP" ||
                (log.type == "COMMENT" && log.prospectId.isNotBlank() && createdByProspectId[log.prospectId] != log.dateBdt)
            if (isFollowUp) {
                val targetKey = log.prospectId.ifBlank { log.id.ifBlank { "log_$idx" } }
                followUpKeys.add("${log.dateBdt}|$targetKey")
            }
        }
        reconciledProspects.forEach { p ->
            if (inRange(p.lastCallDateBdt)) {
                followUpKeys.add("${p.lastCallDateBdt}|${p.id}")
            }
            val isPostCreationComment = p.lastCommentDateBdt.isNotBlank() &&
                p.lastCommentDateBdt != p.createdDateBdt
            if (isPostCreationComment && inRange(p.lastCommentDateBdt)) {
                followUpKeys.add("${p.lastCommentDateBdt}|${p.id}")
            }
        }
        val followUpsCount = followUpKeys.size

        // Attendance / Work hours & per-day session breakdown
        val todayIso = BangladeshTime.formatDateIso(todayDate)
        val attendanceDetails = ownAttendance
            .filter { inRange(it.dateBdt) }
            .groupBy { it.dateBdt }
            .entries
            .sortedByDescending { it.key }
            .mapNotNull { (dateIso, recordsForDay) ->
                val mergedSessions = mutableListOf<SessionDetail>()
                var fallbackTotalMins = 0L
                var earliestInMs = Long.MAX_VALUE
                var latestOutMs = 0L
                var hasOngoing = false

                recordsForDay.forEach { rec ->
                    if (rec.sessions.isEmpty()) {
                        fallbackTotalMins += rec.totalMinutes.coerceAtLeast(0L)
                    }
                    rec.sessions.forEach { sess ->
                        val inMs = (sess["checkInMs"] as? Number)?.toLong() ?: 0L
                        val outMs = (sess["checkOutMs"] as? Number)?.toLong() ?: 0L
                        val durMin = (sess["durationMinutes"] as? Number)?.toLong()
                            ?: if (inMs > 0L && outMs >= inMs) (outMs - inMs) / 60_000L else 0L
                        val autoClosed = (sess["autoClosedAt9Pm"] as? Boolean) == true
                        if (inMs > 0L && inMs < earliestInMs) earliestInMs = inMs
                        if (outMs > latestOutMs) latestOutMs = outMs
                        val inStr = (sess["checkInTimeBdt"] as? String)?.takeIf { it.isNotBlank() }
                            ?: if (inMs > 0L) BangladeshTime.formatEpochTimeBn(inMs) else rec.firstCheckInTimeBdt
                        val outStr = (sess["checkOutTimeBdt"] as? String)?.takeIf { it.isNotBlank() }
                            ?: if (outMs > 0L) BangladeshTime.formatEpochTimeBn(outMs) else "সম্পন্ন"
                        mergedSessions += SessionDetail(
                            checkInTimeBn = inStr.ifBlank { "চেক-ইন" },
                            checkOutTimeBn = outStr,
                            durationMinutes = durMin.coerceAtLeast(0L),
                            isOngoing = false,
                            autoClosedAt9Pm = autoClosed
                        )
                    }
                    if (rec.isCheckedIn && dateIso == todayIso && rec.activeCheckInMs > 0L) {
                        hasOngoing = true
                        if (rec.activeCheckInMs < earliestInMs) earliestInMs = rec.activeCheckInMs
                        val liveMins = ((nowEpochMs - rec.activeCheckInMs).coerceAtLeast(0L) / 60_000L)
                        mergedSessions += SessionDetail(
                            checkInTimeBn = BangladeshTime.formatEpochTimeBn(rec.activeCheckInMs).ifBlank { rec.firstCheckInTimeBdt },
                            checkOutTimeBn = "চলমান",
                            durationMinutes = liveMins,
                            isOngoing = true,
                            autoClosedAt9Pm = false
                        )
                    } else if (rec.isCheckedIn && dateIso == todayIso && mergedSessions.isEmpty() && rec.firstCheckInTimeBdt.isNotBlank()) {
                        hasOngoing = true
                        mergedSessions += SessionDetail(
                            checkInTimeBn = rec.firstCheckInTimeBdt,
                            checkOutTimeBn = "চলমান",
                            durationMinutes = rec.totalMinutes.coerceAtLeast(0L),
                            isOngoing = true,
                            autoClosedAt9Pm = false
                        )
                    }
                }

                val computedDayMins = if (mergedSessions.isNotEmpty()) {
                    mergedSessions.sumOf { it.durationMinutes }
                } else {
                    fallbackTotalMins
                }
                if (mergedSessions.isEmpty() && computedDayMins <= 0L) {
                    null
                } else {
                    val firstInStr = if (earliestInMs != Long.MAX_VALUE) {
                        BangladeshTime.formatEpochTimeBn(earliestInMs)
                    } else {
                        recordsForDay.firstOrNull { it.firstCheckInTimeBdt.isNotBlank() }?.firstCheckInTimeBdt ?: "—"
                    }
                    val lastOutStr = when {
                        hasOngoing -> "চলমান"
                        latestOutMs > 0L -> BangladeshTime.formatEpochTimeBn(latestOutMs)
                        else -> mergedSessions.lastOrNull()?.checkOutTimeBn ?: "—"
                    }
                    DailyAttendanceDetail(
                        dateIso = dateIso,
                        firstCheckInBn = firstInStr,
                        lastCheckOutBn = lastOutStr,
                        totalMinutes = computedDayMins,
                        sessions = mergedSessions
                    )
                }
            }
        val totalWorkMinutes = attendanceDetails.sumOf { it.totalMinutes }

        val conversionRatePct = when {
            createdCount > 0 -> (convertedTotal * 100.0 / createdCount).coerceAtMost(100.0)
            convertedTotal > 0 -> 100.0
            else -> 0.0
        }

        val (qBonus, yBonus) = if (includePeriodBonuses) {
            val anchor = if (bonusAnchorDate.isAfter(todayDate)) todayDate else bonusAnchorDate
            val (anchorCycleStart, anchorCycleEnd) = BangladeshTime.currentCycleRange(resolvedSettings, anchor)
            val (anchorYear, anchorMonth) = BangladeshTime.resolveGuardianYearMonth(anchorCycleStart, anchorCycleEnd)
            val anchorQuarterIdx = (anchorMonth - 1) / 3

            val qConverted = reconciledProspects.filter { p ->
                if (p.status != "CUSTOMER" && p.status != "TEAM_MEMBER") return@filter false
                val d = BangladeshTime.parseIsoDate(p.convertedDateBdt) ?: return@filter false
                if (d.isAfter(clampedTo)) return@filter false
                val ym = AccountingCyclePolicy.resolveEventGuardianYearMonth(
                    dateIso = p.convertedDateBdt,
                    eventEpochMs = p.convertedEpochMs,
                    settings = resolvedSettings,
                    nowEpochMs = nowEpochMs
                ) ?: return@filter false
                ym.first == anchorYear && ((ym.second - 1) / 3) == anchorQuarterIdx
            }
            val qPrem = qConverted.sumOf { it.policyPremium }
            val qProdMonths = qConverted
                .groupBy { p ->
                    AccountingCyclePolicy.resolveEventGuardianYearMonth(
                        dateIso = p.convertedDateBdt,
                        eventEpochMs = p.convertedEpochMs,
                        settings = resolvedSettings,
                        nowEpochMs = nowEpochMs
                    )
                }
                .count { (ym, list) -> ym != null && list.sumOf { it.policyPremium } >= CbsCalculator.PRODUCTIVE_MONTH_MIN_NCP }
            val quarterly = CbsCalculator.calculateQuarterlyBonus(
                fycp = qPrem,
                ncp = qPrem,
                productiveMonths = qProdMonths,
                designation = designation
            )

            val yConverted = reconciledProspects.filter { p ->
                if (p.status != "CUSTOMER" && p.status != "TEAM_MEMBER") return@filter false
                val d = BangladeshTime.parseIsoDate(p.convertedDateBdt) ?: return@filter false
                if (d.isAfter(clampedTo)) return@filter false
                val ym = AccountingCyclePolicy.resolveEventGuardianYearMonth(
                    dateIso = p.convertedDateBdt,
                    eventEpochMs = p.convertedEpochMs,
                    settings = resolvedSettings,
                    nowEpochMs = nowEpochMs
                ) ?: return@filter false
                ym.first == anchorYear
            }
            val yComm = yConverted.sumOf { it.commissionEarned }
            val yearly = CbsCalculator.calculateFirstYearIncentiveBonus(
                earnedFirstYearBasicCommission = yComm,
                inforcedNewPolicies = yConverted.size
            )
            quarterly to yearly
        } else {
            0.0 to 0.0
        }

        return PeriodMetricsSnapshot(
            fromDate = fromDate,
            toDate = clampedTo,
            prospects = createdCount,
            customers = customerCount,
            convertedTotal = convertedTotal,
            followUps = followUpsCount,
            calls = callsCount,
            conversionRatePct = conversionRatePct,
            commission = commission,
            quarterlyBonus = qBonus,
            yearlyBonus = yBonus,
            teamMembers = teamMemberCount,
            workMinutes = totalWorkMinutes,
            calledProspects = calledProspectsList,
            dailyAttendance = attendanceDetails
        )
    }

    fun comparePeriods(
        current: PeriodMetricsSnapshot,
        previous: PeriodMetricsSnapshot?,
        previousLabelBn: String
    ): MonthlyOrDailyReportComparison {
        if (previous == null) {
            val neutral = MetricComparisonBadge("পূর্ববর্তী তথ্য নেই", isPositive = false, isNegative = false)
            return MonthlyOrDailyReportComparison(
                hasPreviousPeriod = false,
                previousLabelBn = previousLabelBn,
                prospects = neutral,
                customers = neutral,
                followUps = neutral,
                calls = neutral,
                conversionRate = neutral,
                commission = neutral
            )
        }

        fun intBadge(curr: Int, prev: Int): MetricComparisonBadge {
            val diff = curr - prev
            val absBn = BangladeshTime.toBengaliDigits(abs(diff).toString())
            return when {
                diff > 0 -> MetricComparisonBadge("+$absBn ($previousLabelBn চেয়ে বেশি)", true, false)
                diff < 0 -> MetricComparisonBadge("-$absBn ($previousLabelBn চেয়ে কম)", false, true)
                else -> MetricComparisonBadge("সমান ($previousLabelBn অনুযায়ী)", false, false)
            }
        }

        fun pctBadge(curr: Double, prev: Double): MetricComparisonBadge {
            val diff = curr - prev
            val absStr = BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", abs(diff)))
            return when {
                diff >= 0.05 -> MetricComparisonBadge("+$absStr% ($previousLabelBn চেয়ে বেশি)", true, false)
                diff <= -0.05 -> MetricComparisonBadge("-$absStr% ($previousLabelBn চেয়ে কম)", false, true)
                else -> MetricComparisonBadge("সমান ($previousLabelBn অনুযায়ী)", false, false)
            }
        }

        fun currencyBadge(curr: Double, prev: Double): MetricComparisonBadge {
            val diff = curr - prev
            val formattedAbs = BangladeshTime.formatBdCurrency(abs(diff))
            return when {
                diff >= 1.0 -> MetricComparisonBadge("+$formattedAbs ($previousLabelBn চেয়ে বেশি)", true, false)
                diff <= -1.0 -> MetricComparisonBadge("-$formattedAbs ($previousLabelBn চেয়ে কম)", false, true)
                else -> MetricComparisonBadge("সমান ($previousLabelBn অনুযায়ী)", false, false)
            }
        }

        return MonthlyOrDailyReportComparison(
            hasPreviousPeriod = true,
            previousLabelBn = previousLabelBn,
            prospects = intBadge(current.prospects, previous.prospects),
            customers = intBadge(current.customers, previous.customers),
            followUps = intBadge(current.followUps, previous.followUps),
            calls = intBadge(current.calls, previous.calls),
            conversionRate = pctBadge(current.conversionRatePct, previous.conversionRatePct),
            commission = currencyBadge(current.commission, previous.commission)
        )
    }
}
