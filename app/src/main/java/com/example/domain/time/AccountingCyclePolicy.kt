package com.example.domain.time

import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.BusinessCycleEntry
import com.example.data.model.Prospect
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

data class ReconciledCycleSettings(
    val settings: AppSettings,
    val activeStart: LocalDate,
    val activeEnd: LocalDate,
    val history: List<BusinessCycleEntry>,
    val wasAutoClosed: Boolean,
    val requiresPersistence: Boolean = wasAutoClosed
)

data class AccountingCycleState(
    val reconciledSettings: AppSettings,
    val activeStart: LocalDate,
    val activeEnd: LocalDate,
    val activeMonthKey: String,
    val activeEffectiveStartEpochMs: Long,
    val closedHistory: List<BusinessCycleEntry>,
    val lastClosedEntry: BusinessCycleEntry?,
    val isPendingTomorrowUiStart: Boolean,
    val tomorrowUiStartDate: LocalDate?,
    val uiStatusBannerBn: String,
    val todayDateBdt: LocalDate,
    val nowEpochMs: Long,
    val wasAutoClosed: Boolean,
    val isClosingOverdue: Boolean
) {
    fun canCompleteClosing(closingDate: LocalDate): Boolean =
        AccountingCyclePolicy.canCompleteClosing(
            closingDate = closingDate,
            scheduledEndDate = activeEnd,
            todayDate = todayDateBdt
        )
}

/**
 * Centralized Global Custom Accounting Month / Cycle policy (strictly Asia/Dhaka BDT).
 *
 * Rules enforced globally across prospects, commissions, CBS, attendance, team, targets, & reports:
 * 1. Default cycle starts on the 16th of Month M and ends on the 15th of Month M+1.
 * 2. Closing date (`endDate`) can be updated anytime while active (and minimum >= 20 days).
 * 3. Closing cannot be completed before `scheduledEndDate` or on any future date.
 * 4. Same-day closing (`closingDate == todayDate`):
 *    - Records exact `closedAtEpochMs = nowEpochMs`.
 *    - Background tracking/calculations immediately move to the new cycle for events >= `closedAtEpochMs`.
 *    - Frontend UI displays "আগামীকাল থেকে নতুন মাস শুরু".
 * 5. Past-day closing (`closingDate < todayDate`) or 3-day auto-close (`todayDate >= endDate + 3`):
 *    - Effective closing timestamp is `endOfBdtDayEpochMs(closingDate)` (23:59:59.999 BDT).
 *    - Next cycle starts immediately on `closingDate.plusDays(1)`.
 * 6. Editing a historical / just-ended cycle's `endDate` automatically shifts the subsequent cycle's
 *    `startDate` to `newEndDate.plusDays(1)` so zero days are lost or overlapped.
 */
object AccountingCyclePolicy {

    const val AUTO_CLOSE_GRACE_DAYS = 3L
    val DEC_2026_BASELINE_DATE: LocalDate = LocalDate.of(2026, 12, 16)
    val NOV_2026_START_DATE: LocalDate = LocalDate.of(2026, 11, 16)
    val NOV_2026_END_DATE: LocalDate = LocalDate.of(2026, 12, 15)
    const val NOV_2026_START_BDT = "2026-11-16"
    const val NOV_2026_END_BDT = "2026-12-15"
    const val NOV_2026_MONTH_KEY = "2026-11"

    fun startOfBdtDayEpochMs(date: LocalDate): Long =
        date.atStartOfDay(BangladeshTime.ZONE_DHAKA).toInstant().toEpochMilli()

    fun endOfBdtDayEpochMs(date: LocalDate): Long =
        startOfBdtDayEpochMs(date.plusDays(1L)) - 1L

    fun epochToBdtDate(epochMs: Long): LocalDate? =
        if (epochMs <= 0L) null
        else Instant.ofEpochMilli(epochMs).atZone(BangladeshTime.ZONE_DHAKA).toLocalDate()

    fun canCompleteClosing(
        closingDate: LocalDate,
        scheduledEndDate: LocalDate,
        todayDate: LocalDate
    ): Boolean {
        if (todayDate.isBefore(scheduledEndDate)) return false
        if (closingDate.isAfter(todayDate)) return false
        return true
    }

    fun resolveClosingEpochMs(
        closingDate: LocalDate,
        todayDate: LocalDate,
        nowEpochMs: Long
    ): Long = if (closingDate == todayDate) {
        nowEpochMs
    } else {
        endOfBdtDayEpochMs(closingDate)
    }

    fun validSortedHistory(settings: AppSettings): List<BusinessCycleEntry> {
        val cleaned = settings.parsedCycleHistory()
            .filter { entry ->
                val s = BangladeshTime.parseIsoDate(entry.startDateBdt)
                val e = BangladeshTime.parseIsoDate(entry.endDateBdt)
                s != null && e != null &&
                    !e.isBefore(s) &&
                    BangladeshTime.cycleDaysInclusive(s, e) >= BangladeshTime.MIN_BUSINESS_CYCLE_DAYS
            }
            .distinctBy { "${it.startDateBdt}_${it.endDateBdt}" }
            .sortedBy { it.startDateBdt }
        return cleaned
    }

    /**
     * Deterministically auto-closes overdue unclosed cycles when `todayDate >= scheduledEnd.plusDays(3)`.
     * Never returns stub (<20 day) cycles and advances continuously with zero gaps/overlaps.
     */
    fun reconcileSettings(
        settings: AppSettings,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): ReconciledCycleSettings {
        val todayDate = epochToBdtDate(nowEpochMs) ?: BangladeshTime.todayDate()
        val endDay = settings.cycleEndDay.toInt().coerceIn(1, 28)
        val history = validSortedHistory(settings).toMutableList()
        val closedEndDates = history.mapTo(HashSet()) { it.endDateBdt }

        val savedEnd = BangladeshTime.parseIsoDate(settings.currentCycleEndDateBdt)
        val savedStart = BangladeshTime.parseIsoDate(settings.currentCycleStartDateBdt)
            ?: savedEnd?.let { BangladeshTime.currentCycleRange(endDay, it).first }

        var openStart: LocalDate
        var openEnd: LocalDate
        if (savedStart != null && savedEnd != null && !savedEnd.isBefore(savedStart) &&
            BangladeshTime.cycleDaysInclusive(savedStart, savedEnd) >= BangladeshTime.MIN_BUSINESS_CYCLE_DAYS
        ) {
            if (savedEnd.toString() in closedEndDates) {
                openStart = savedEnd.plusDays(1L)
                openEnd = BangladeshTime.computeNextCycleEndDate(openStart, endDay)
            } else {
                openStart = savedStart
                openEnd = savedEnd
            }
        } else {
            val lastClosedEnd = history.lastOrNull()?.let { BangladeshTime.parseIsoDate(it.endDateBdt) }
            if (lastClosedEnd != null) {
                openStart = lastClosedEnd.plusDays(1L)
                openEnd = BangladeshTime.computeNextCycleEndDate(openStart, endDay)
            } else {
                val (defStart, defEnd) = BangladeshTime.currentCycleRange(endDay, todayDate)
                openStart = defStart
                openEnd = defEnd
            }
        }

        var wasAutoClosed = false
        var removedPreNov = false
        var transitionedNovToDec = false
        var seededNovBaseline = false
        var lastClosedAtMs = settings.lastCycleClosedAtMs
        var lastClosedDateBdt = settings.lastCycleClosedDateBdt
        var lastClosedEndDateBdt = settings.lastCycleClosedEndDateBdt

        var guard = 0
        while (!todayDate.isBefore(openEnd.plusDays(AUTO_CLOSE_GRACE_DAYS)) && guard < 120) {
            val autoCloseMs = endOfBdtDayEpochMs(openEnd)
            val closedDateStr = openEnd.toString()
            val closedEntry = BusinessCycleEntry(
                startDateBdt = openStart.toString(),
                endDateBdt = closedDateStr,
                monthKey = BangladeshTime.guardianMonthKey(openStart, openEnd),
                closedAtEpochMs = autoCloseMs,
                closedDateBdt = closedDateStr,
                autoClosed = true
            )
            history.removeAll { it.startDateBdt == closedEntry.startDateBdt || it.endDateBdt == closedEntry.endDateBdt }
            history.add(closedEntry)
            closedEndDates.add(closedDateStr)

            lastClosedAtMs = autoCloseMs
            lastClosedDateBdt = closedDateStr
            lastClosedEndDateBdt = closedDateStr
            wasAutoClosed = true

            openStart = openEnd.plusDays(1L)
            openEnd = BangladeshTime.computeNextCycleEndDate(openStart, endDay)
            guard += 1
        }

        // Starting 2026-12-16: keep ONLY November 2026 (closed on 15 Dec) in history & ensure December 2026 is active.
        val isReadyForDecBaseline = !todayDate.isBefore(DEC_2026_BASELINE_DATE) &&
            (!openStart.isBefore(DEC_2026_BASELINE_DATE) ||
                (openStart == NOV_2026_START_DATE && !openEnd.isAfter(NOV_2026_END_DATE)))

        if (isReadyForDecBaseline) {
            if (history.removeAll { it.startDateBdt < NOV_2026_START_BDT }) {
                removedPreNov = true
            }
            if (openStart == NOV_2026_START_DATE && !openEnd.isAfter(NOV_2026_END_DATE)) {
                val novCloseMs = endOfBdtDayEpochMs(openEnd)
                val closedDateStr = openEnd.toString()
                val novEntry = BusinessCycleEntry(
                    startDateBdt = openStart.toString(),
                    endDateBdt = closedDateStr,
                    monthKey = BangladeshTime.guardianMonthKey(openStart, openEnd),
                    closedAtEpochMs = novCloseMs,
                    closedDateBdt = closedDateStr,
                    autoClosed = false
                )
                history.removeAll { it.startDateBdt == novEntry.startDateBdt || it.endDateBdt == novEntry.endDateBdt }
                history.add(novEntry)
                closedEndDates.add(closedDateStr)

                lastClosedAtMs = novCloseMs
                lastClosedDateBdt = closedDateStr
                lastClosedEndDateBdt = closedDateStr
                transitionedNovToDec = true

                openStart = openEnd.plusDays(1L)
                openEnd = BangladeshTime.computeNextCycleEndDate(openStart, endDay)
            } else if (history.isEmpty() && !openStart.isBefore(DEC_2026_BASELINE_DATE)) {
                val novCloseMs = endOfBdtDayEpochMs(NOV_2026_END_DATE)
                val novEntry = BusinessCycleEntry(
                    startDateBdt = NOV_2026_START_BDT,
                    endDateBdt = NOV_2026_END_BDT,
                    monthKey = NOV_2026_MONTH_KEY,
                    closedAtEpochMs = novCloseMs,
                    closedDateBdt = NOV_2026_END_BDT,
                    autoClosed = false
                )
                history.add(novEntry)
                closedEndDates.add(NOV_2026_END_BDT)
                if (lastClosedEndDateBdt.isBlank() || lastClosedEndDateBdt < NOV_2026_END_BDT) {
                    lastClosedAtMs = novCloseMs
                    lastClosedDateBdt = NOV_2026_END_BDT
                    lastClosedEndDateBdt = NOV_2026_END_BDT
                }
                seededNovBaseline = true
            }
        }

        val sortedHistory = history.sortedBy { it.startDateBdt }.takeLast(60)
        val reconciled = settings.copy(
            cycleEndDay = endDay.toLong(),
            currentCycleStartDateBdt = openStart.toString(),
            currentCycleEndDateBdt = openEnd.toString(),
            lastCycleClosedAtMs = lastClosedAtMs,
            lastCycleClosedDateBdt = lastClosedDateBdt,
            lastCycleClosedEndDateBdt = lastClosedEndDateBdt,
            cycleHistory = sortedHistory.map { it.toMap() }
        )

        val needsPersist = wasAutoClosed ||
            removedPreNov ||
            transitionedNovToDec ||
            seededNovBaseline ||
            (settings.currentCycleStartDateBdt != openStart.toString() || settings.currentCycleEndDateBdt != openEnd.toString())

        return ReconciledCycleSettings(
            settings = reconciled,
            activeStart = openStart,
            activeEnd = openEnd,
            history = sortedHistory,
            wasAutoClosed = wasAutoClosed,
            requiresPersistence = needsPersist
        )
    }

    fun resolveCycleState(
        settings: AppSettings,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): AccountingCycleState {
        val todayDate = epochToBdtDate(nowEpochMs) ?: BangladeshTime.todayDate()
        val reconciled = reconcileSettings(settings, nowEpochMs)
        val activeStart = reconciled.activeStart
        val activeEnd = reconciled.activeEnd
        val activeMonthKey = BangladeshTime.guardianMonthKey(activeStart, activeEnd)
        val lastClosedEntry = reconciled.history.lastOrNull()

        val lastClosedEndDate = BangladeshTime.parseIsoDate(
            lastClosedEntry?.endDateBdt
                ?.ifBlank { reconciled.settings.lastCycleClosedEndDateBdt }
                ?: reconciled.settings.lastCycleClosedEndDateBdt
        )
        val lastClosedAtMs = when {
            lastClosedEntry != null && lastClosedEntry.closedAtEpochMs > 0L -> lastClosedEntry.closedAtEpochMs
            reconciled.settings.lastCycleClosedAtMs > 0L -> reconciled.settings.lastCycleClosedAtMs
            lastClosedEndDate != null -> endOfBdtDayEpochMs(lastClosedEndDate)
            else -> 0L
        }
        val lastClosedActionDate = epochToBdtDate(lastClosedAtMs) ?: lastClosedEndDate

        // Same-day manual close: closed today on scheduled closing date (so activeStart == todayDate.plusDays(1))
        val isPendingTomorrowUiStart = lastClosedEndDate != null &&
            lastClosedEndDate == todayDate &&
            lastClosedActionDate == todayDate &&
            activeStart == todayDate.plusDays(1L) &&
            lastClosedAtMs > 0L &&
            nowEpochMs >= lastClosedAtMs

        val effectiveStartMs = if (isPendingTomorrowUiStart) {
            lastClosedAtMs
        } else {
            startOfBdtDayEpochMs(activeStart)
        }

        val tomorrowDate = if (isPendingTomorrowUiStart) activeStart else null
        val bannerBn = if (tomorrowDate != null) {
            "আজকের ক্লোজিং সম্পন্ন হয়েছে — আগামীকাল থেকে নতুন মাস শুরু (${BangladeshTime.formatDisplayDate(tomorrowDate.toString())})"
        } else {
            ""
        }
        val isOverdue = !todayDate.isBefore(activeEnd) && !reconciled.wasAutoClosed

        return AccountingCycleState(
            reconciledSettings = reconciled.settings,
            activeStart = activeStart,
            activeEnd = activeEnd,
            activeMonthKey = activeMonthKey,
            activeEffectiveStartEpochMs = effectiveStartMs,
            closedHistory = reconciled.history,
            lastClosedEntry = lastClosedEntry,
            isPendingTomorrowUiStart = isPendingTomorrowUiStart,
            tomorrowUiStartDate = tomorrowDate,
            uiStatusBannerBn = bannerBn,
            todayDateBdt = todayDate,
            nowEpochMs = nowEpochMs,
            wasAutoClosed = reconciled.wasAutoClosed,
            isClosingOverdue = isOverdue
        )
    }

    /**
     * Checks whether a record falls inside the currently active accounting cycle.
     * Supports sub-day precision on same-day closing so events strictly at/after `closedAtEpochMs`
     * belong immediately to the newly started background cycle.
     */
    fun isEventInActiveCycle(
        dateIso: String,
        eventEpochMs: Long = 0L,
        eventMonthKey: String = "",
        cycleState: AccountingCycleState
    ): Boolean {
        val d = BangladeshTime.parseIsoDate(dateIso) ?: return false
        if (!d.isBefore(cycleState.activeStart) && !d.isAfter(cycleState.activeEnd)) {
            return true
        }
        if (cycleState.isPendingTomorrowUiStart) {
            val closedEndDate = cycleState.activeStart.minusDays(1L)
            if (d == closedEndDate) {
                if (eventEpochMs > 0L) {
                    return eventEpochMs >= cycleState.activeEffectiveStartEpochMs
                }
                if (eventMonthKey.isNotBlank()) {
                    return eventMonthKey == cycleState.activeMonthKey
                }
            }
        }
        return false
    }

    fun isProspectCreatedInActiveCycle(
        prospect: Prospect,
        cycleState: AccountingCycleState
    ): Boolean {
        val createdMs = prospect.createdEpochMs.takeIf { it > 0L }
            ?: (prospect.createdAt?.toDate()?.time ?: 0L)
        return isEventInActiveCycle(
            dateIso = prospect.createdDateBdt,
            eventEpochMs = createdMs,
            eventMonthKey = prospect.createdMonthKey,
            cycleState = cycleState
        )
    }

    fun isProspectConvertedInActiveCycle(
        prospect: Prospect,
        cycleState: AccountingCycleState
    ): Boolean {
        if (prospect.convertedDateBdt.isBlank()) return false
        return isEventInActiveCycle(
            dateIso = prospect.convertedDateBdt,
            eventEpochMs = prospect.convertedEpochMs,
            eventMonthKey = "",
            cycleState = cycleState
        )
    }

    fun isActivityInActiveCycle(
        log: ActivityLog,
        cycleState: AccountingCycleState
    ): Boolean {
        val logMs = log.createdAt?.toDate()?.time ?: 0L
        return isEventInActiveCycle(
            dateIso = log.dateBdt,
            eventEpochMs = logMs,
            eventMonthKey = "",
            cycleState = cycleState
        )
    }

    /**
     * Resolves the Guardian Accounting Month key ("YYYY-MM") for any event on [dateIso] with optional [eventEpochMs].
     * Ensures quarterly/yearly bonus & productive-month groupings strictly obey the custom accounting cycles
     * instead of drifting to raw calendar months.
     */
    fun resolveEventAccountingMonthKey(
        dateIso: String,
        eventEpochMs: Long = 0L,
        settings: AppSettings,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): String {
        val date = BangladeshTime.parseIsoDate(dateIso) ?: return ""
        val state = resolveCycleState(settings, nowEpochMs)
        if (isEventInActiveCycle(dateIso, eventEpochMs, "", state)) {
            return state.activeMonthKey
        }
        val (s, e) = BangladeshTime.currentCycleRange(state.reconciledSettings, date)
        return BangladeshTime.guardianMonthKey(s, e)
    }

    /**
     * Resolves the exact (year, month) Guardian accounting period for a given date/timestamp under [settings].
     */
    fun resolveEventGuardianYearMonth(
        dateIso: String,
        eventEpochMs: Long = 0L,
        settings: AppSettings,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): Pair<Int, Int>? {
        val date = BangladeshTime.parseIsoDate(dateIso) ?: return null
        val state = resolveCycleState(settings, nowEpochMs)
        if (isEventInActiveCycle(dateIso, eventEpochMs, "", state)) {
            return BangladeshTime.resolveGuardianYearMonth(state.activeStart, state.activeEnd)
        }
        val (s, e) = BangladeshTime.currentCycleRange(state.reconciledSettings, date)
        return BangladeshTime.resolveGuardianYearMonth(s, e)
    }

    /**
     * Pure domain planner for closing the current cycle.
     * Enforces:
     * - Cannot close before `scheduledEnd` (`todayDate < scheduledEnd`)
     * - Cannot close a future `closingDate` (`closingDate > todayDate`)
     * - Minimum 20-day cycle duration
     */
    fun planCompleteCurrentCycle(
        settings: AppSettings,
        closingDate: LocalDate,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): Result<ReconciledCycleSettings> {
        val state = resolveCycleState(settings, nowEpochMs)
        val todayDate = state.todayDateBdt

        if (todayDate.isBefore(state.activeEnd)) {
            return Result.failure(
                IllegalStateException(
                    "নির্ধারিত শেষ তারিখ (${BangladeshTime.formatDisplayDate(state.activeEnd.toString())}) এর আগে ক্লোজিং সম্পন্ন করা যাবে না"
                )
            )
        }
        if (closingDate.isAfter(todayDate)) {
            return Result.failure(
                IllegalArgumentException("ভবিষ্যতের তারিখে (${BangladeshTime.formatDisplayDate(closingDate.toString())}) ক্লোজিং সম্পন্ন করা যাবে না")
            )
        }
        if (closingDate.isBefore(state.activeStart)) {
            return Result.failure(
                IllegalArgumentException("ক্লোজিং তারিখ শুরুর তারিখ (${BangladeshTime.formatDisplayDate(state.activeStart.toString())}) এর আগে হতে পারবে না")
            )
        }
        val durationDays = BangladeshTime.cycleDaysInclusive(state.activeStart, closingDate)
        if (durationDays < BangladeshTime.MIN_BUSINESS_CYCLE_DAYS) {
            val daysBn = BangladeshTime.toBengaliDigits(durationDays.toString())
            return Result.failure(
                IllegalArgumentException("একটি ব্যবসায়িক মাস কমপক্ষে ২০ দিনের হতে হবে (বর্তমান নির্বাচন $daysBn দিন)")
            )
        }

        val closeEpochMs = resolveClosingEpochMs(closingDate, todayDate, nowEpochMs)
        val closedEntry = BusinessCycleEntry(
            startDateBdt = state.activeStart.toString(),
            endDateBdt = closingDate.toString(),
            monthKey = BangladeshTime.guardianMonthKey(state.activeStart, closingDate),
            closedAtEpochMs = closeEpochMs,
            closedDateBdt = closingDate.toString(),
            autoClosed = false
        )
        val updatedHistory = state.closedHistory
            .filterNot { it.startDateBdt == closedEntry.startDateBdt || it.endDateBdt == closedEntry.endDateBdt }
            .plus(closedEntry)
            .sortedBy { it.startDateBdt }
            .takeLast(60)

        val endDay = state.reconciledSettings.cycleEndDay.toInt().coerceIn(1, 28)
        val nextStart = closingDate.plusDays(1L)
        val nextEnd = BangladeshTime.computeNextCycleEndDate(nextStart, endDay)

        val nextSettings = state.reconciledSettings.copy(
            cycleEndDay = endDay.toLong(),
            currentCycleStartDateBdt = nextStart.toString(),
            currentCycleEndDateBdt = nextEnd.toString(),
            lastCycleClosedAtMs = closeEpochMs,
            lastCycleClosedDateBdt = closingDate.toString(),
            lastCycleClosedEndDateBdt = closingDate.toString(),
            cycleHistory = updatedHistory.map { it.toMap() }
        )
        return Result.success(
            ReconciledCycleSettings(
                settings = nextSettings,
                activeStart = nextStart,
                activeEnd = nextEnd,
                history = updatedHistory,
                wasAutoClosed = false
            )
        )
    }

    /**
     * Pure domain planner for updating the active cycle's `endDate` (permitted anytime while active, >= 20 days).
     */
    fun planUpdateActiveEndDate(
        settings: AppSettings,
        newEndDate: LocalDate,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): Result<ReconciledCycleSettings> {
        val state = resolveCycleState(settings, nowEpochMs)
        val start = state.activeStart
        if (newEndDate.isBefore(start)) {
            return Result.failure(
                IllegalArgumentException("শেষ তারিখ শুরুর তারিখ (${BangladeshTime.formatDisplayDate(start.toString())}) এর আগে হতে পারবে না")
            )
        }
        val durationDays = BangladeshTime.cycleDaysInclusive(start, newEndDate)
        if (durationDays < BangladeshTime.MIN_BUSINESS_CYCLE_DAYS) {
            val daysBn = BangladeshTime.toBengaliDigits(durationDays.toString())
            return Result.failure(
                IllegalArgumentException("একটি ব্যবসায়িক মাস কমপক্ষে ২০ দিনের হতে হবে (বর্তমান নির্বাচন $daysBn দিন)")
            )
        }
        val endDay = newEndDate.dayOfMonth.coerceIn(1, 28)
        val updatedHistory = state.closedHistory
            .filterNot { it.startDateBdt == start.toString() }
            .takeLast(60)
        val nextSettings = state.reconciledSettings.copy(
            cycleEndDay = endDay.toLong(),
            currentCycleStartDateBdt = start.toString(),
            currentCycleEndDateBdt = newEndDate.toString(),
            cycleHistory = updatedHistory.map { it.toMap() }
        )
        return Result.success(
            ReconciledCycleSettings(
                settings = nextSettings,
                activeStart = start,
                activeEnd = newEndDate,
                history = updatedHistory,
                wasAutoClosed = false
            )
        )
    }

    /**
     * Resolves the previous (just-ended) cycle even if `cycleHistory` has not persisted an explicit entry yet
     * (e.g., implicit default 16->15 cycle that just rolled over).
     */
    fun resolvePreviousEditableCycle(
        settings: AppSettings,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): BusinessCycleEntry {
        val state = resolveCycleState(settings, nowEpochMs)
        val last = state.closedHistory.lastOrNull()
        if (last != null) return last
        val prevRef = state.activeStart.minusDays(1L)
        val endDay = state.reconciledSettings.cycleEndDay.toInt().coerceIn(1, 28)
        val (pStart, pEnd) = BangladeshTime.currentCycleRange(endDay, prevRef)
        return BusinessCycleEntry(
            startDateBdt = pStart.toString(),
            endDateBdt = pEnd.toString(),
            monthKey = BangladeshTime.guardianMonthKey(pStart, pEnd),
            closedAtEpochMs = endOfBdtDayEpochMs(pEnd),
            closedDateBdt = pEnd.toString(),
            autoClosed = true
        )
    }

    /**
     * Edits the `endDate` of a previous / historical closed month and automatically shifts the next cycle's
     * `startDate` (and `currentCycleStartDateBdt` if editing the just-ended month) to `newEndDate.plusDays(1)`
     * with ZERO gap and ZERO overlap.
     */
    fun planEditHistoricalCycleEndDate(
        settings: AppSettings,
        targetCycleStartDateBdt: String,
        newEndDate: LocalDate,
        nowEpochMs: Long = BangladeshTime.nowEpochMs()
    ): Result<ReconciledCycleSettings> {
        val state = resolveCycleState(settings, nowEpochMs)
        val history = state.closedHistory.toMutableList()
        val endDay = state.reconciledSettings.cycleEndDay.toInt().coerceIn(1, 28)

        var targetIdx = history.indexOfFirst { it.startDateBdt == targetCycleStartDateBdt }
        if (targetIdx < 0) {
            val prevFallback = resolvePreviousEditableCycle(state.reconciledSettings, nowEpochMs)
            if (targetCycleStartDateBdt.isBlank() || prevFallback.startDateBdt == targetCycleStartDateBdt) {
                history.add(prevFallback)
                history.sortBy { it.startDateBdt }
                targetIdx = history.indexOfFirst { it.startDateBdt == prevFallback.startDateBdt }
            } else {
                return Result.failure(IllegalArgumentException("নির্বাচিত পূর্বের মাসটি খুঁজে পাওয়া যায়নি"))
            }
        }

        val targetEntry = history[targetIdx]
        val targetStart = BangladeshTime.parseIsoDate(targetEntry.startDateBdt)
            ?: return Result.failure(IllegalArgumentException("মাসের শুরুর তারিখ সঠিক নয়"))

        if (newEndDate.isBefore(targetStart)) {
            return Result.failure(
                IllegalArgumentException("শেষ তারিখ শুরুর তারিখ (${BangladeshTime.formatDisplayDate(targetStart.toString())}) এর আগে হতে পারবে না")
            )
        }
        val duration = BangladeshTime.cycleDaysInclusive(targetStart, newEndDate)
        if (duration < BangladeshTime.MIN_BUSINESS_CYCLE_DAYS) {
            val daysBn = BangladeshTime.toBengaliDigits(duration.toString())
            return Result.failure(
                IllegalArgumentException("পূর্বের মাসও কমপক্ষে ২০ দিনের হতে হবে (বর্তমান নির্বাচন $daysBn দিন)")
            )
        }
        if (newEndDate.isAfter(state.todayDateBdt)) {
            return Result.failure(
                IllegalArgumentException("পূর্বের সমাপ্ত মাসের শেষ তারিখ আজকের (${BangladeshTime.formatDisplayDate(state.todayDateBdt.toString())}) পরের দিন হতে পারবে না")
            )
        }

        val nextStartDate = newEndDate.plusDays(1L)
        val isJustEnded = targetIdx == history.lastIndex

        if (!isJustEnded) {
            val followingEntry = history[targetIdx + 1]
            val followingEnd = BangladeshTime.parseIsoDate(followingEntry.endDateBdt)
                ?: return Result.failure(IllegalArgumentException("পরবর্তী মাসের তথ্য সঠিক নয়"))
            val followingDays = BangladeshTime.cycleDaysInclusive(nextStartDate, followingEnd)
            if (followingDays < BangladeshTime.MIN_BUSINESS_CYCLE_DAYS) {
                return Result.failure(
                    IllegalArgumentException("এই তারিখ দিলে পরবর্তী মাসের দিন সংখ্যা ২০ দিনের কম হয়ে যাবে")
                )
            }
            history[targetIdx + 1] = followingEntry.copy(
                startDateBdt = nextStartDate.toString(),
                monthKey = BangladeshTime.guardianMonthKey(nextStartDate, followingEnd)
            )
        }

        val newCloseMs = if (newEndDate == state.todayDateBdt && targetEntry.closedAtEpochMs > 0L &&
            epochToBdtDate(targetEntry.closedAtEpochMs) == state.todayDateBdt
        ) {
            targetEntry.closedAtEpochMs
        } else {
            endOfBdtDayEpochMs(newEndDate)
        }

        history[targetIdx] = targetEntry.copy(
            endDateBdt = newEndDate.toString(),
            monthKey = BangladeshTime.guardianMonthKey(targetStart, newEndDate),
            closedAtEpochMs = newCloseMs,
            closedDateBdt = newEndDate.toString()
        )

        var newActiveStart = state.activeStart
        var newActiveEnd = state.activeEnd
        var updatedLastCloseMs = state.reconciledSettings.lastCycleClosedAtMs
        var updatedLastCloseDate = state.reconciledSettings.lastCycleClosedDateBdt
        var updatedLastCloseEndDate = state.reconciledSettings.lastCycleClosedEndDateBdt

        if (isJustEnded) {
            newActiveStart = nextStartDate
            if (BangladeshTime.cycleDaysInclusive(newActiveStart, newActiveEnd) < BangladeshTime.MIN_BUSINESS_CYCLE_DAYS ||
                newActiveEnd.isBefore(newActiveStart)
            ) {
                newActiveEnd = BangladeshTime.computeNextCycleEndDate(newActiveStart, endDay)
            }
            updatedLastCloseMs = newCloseMs
            updatedLastCloseDate = newEndDate.toString()
            updatedLastCloseEndDate = newEndDate.toString()
        }

        val sorted = history.sortedBy { it.startDateBdt }.takeLast(60)
        val nextSettings = state.reconciledSettings.copy(
            currentCycleStartDateBdt = newActiveStart.toString(),
            currentCycleEndDateBdt = newActiveEnd.toString(),
            lastCycleClosedAtMs = updatedLastCloseMs,
            lastCycleClosedDateBdt = updatedLastCloseDate,
            lastCycleClosedEndDateBdt = updatedLastCloseEndDate,
            cycleHistory = sorted.map { it.toMap() }
        )

        return Result.success(
            ReconciledCycleSettings(
                settings = nextSettings,
                activeStart = newActiveStart,
                activeEnd = newActiveEnd,
                history = sorted,
                wasAutoClosed = false
            )
        )
    }

    /**
     * Convenience wrapper matching BDT ZonedDateTime.
     */
    fun nowZoned(): ZonedDateTime = BangladeshTime.nowZoned()
}
