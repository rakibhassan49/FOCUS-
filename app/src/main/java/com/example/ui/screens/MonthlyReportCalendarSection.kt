package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.cbs.Designation
import com.example.domain.dashboard.CalledProspectDetail
import com.example.domain.dashboard.DailyAttendanceDetail
import com.example.domain.dashboard.GlilMonthCycle
import com.example.domain.dashboard.MetricComparisonBadge
import com.example.domain.dashboard.MonthlyReportCalculator
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private val CALENDAR_WEEK_HEADERS_BN = listOf("রবি", "সোম", "মঙ্গল", "বুধ", "বৃহঃ", "শুক্র", "শনি")

@Composable
fun MonthlyReportCalendarSection(
    currentUser: UserProfile?,
    ownProspects: List<Prospect>,
    ownActivityLogs: List<ActivityLog>,
    ownAttendanceHistory: List<AttendanceRecord>,
    appSettings: AppSettings,
    designation: Designation,
    todayDate: LocalDate,
    onProspectClick: (Prospect) -> Unit
) {
    val cycleState = remember(appSettings, todayDate) {
        AccountingCyclePolicy.resolveCycleState(appSettings)
    }
    val effectiveSettings = cycleState.reconciledSettings
    val cycleEndDay = effectiveSettings.cycleEndDay.toInt().coerceIn(1, 28)
    val scope = rememberCoroutineScope()

    val appStartDate = remember(currentUser, ownProspects, ownActivityLogs, ownAttendanceHistory, todayDate) {
        MonthlyReportCalculator.resolveAppStartDate(
            currentUser = currentUser,
            ownProspects = ownProspects,
            ownActivityLogs = ownActivityLogs,
            ownAttendance = ownAttendanceHistory,
            todayDate = todayDate
        )
    }

    // Build chronological months: [oldest .. current], never including future months or months before appStartDate.
    val chronologicalMonths = remember(appStartDate, effectiveSettings, todayDate) {
        MonthlyReportCalculator.buildAvailableGlilMonths(
            appStartDate = appStartDate,
            cycleEndDay = cycleEndDay,
            todayDate = todayDate,
            currentCycleStartDateBdt = effectiveSettings.currentCycleStartDateBdt,
            currentCycleEndDateBdt = effectiveSettings.currentCycleEndDateBdt,
            cycleHistory = effectiveSettings.parsedCycleHistory()
        ).reversed()
    }

    if (chronologicalMonths.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "এই মুহূর্তে কোনো মাসিক রিপোর্ট পাওয়া যায়নি",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = (chronologicalMonths.size - 1).coerceAtLeast(0),
        pageCount = { chronologicalMonths.size }
    )
    val selectedMonth = chronologicalMonths[pagerState.currentPage.coerceIn(0, chronologicalMonths.lastIndex)]

    // Specific day inside the currently shown Guardian month; null = whole month overview.
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var showWorkHoursDetail by remember { mutableStateOf(false) }

    // Clear selected day if user swipes to another month where that date does not belong.
    LaunchedEffect(selectedMonth.monthKey) {
        val currentSel = selectedDate
        if (currentSel != null &&
            (currentSel.isBefore(selectedMonth.cycleStart) || currentSel.isAfter(selectedMonth.cycleEnd))
        ) {
            selectedDate = null
        }
    }

    // Build quick lookup sets of active dates for calendar dot indicators
    val activityDates = remember(ownProspects, ownActivityLogs, ownAttendanceHistory, appStartDate, todayDate) {
        val callDates = HashSet<LocalDate>()
        val convertOrProspectDates = HashSet<LocalDate>()
        val attendanceDates = HashSet<LocalDate>()

        ownActivityLogs.forEach { log ->
            val d = BangladeshTime.parseIsoDate(log.dateBdt) ?: return@forEach
            if (!d.isBefore(appStartDate) && !d.isAfter(todayDate)) {
                if (log.type == "CALL" || log.type == "FOLLOWUP" || log.type == "COMMENT") {
                    callDates.add(d)
                }
            }
        }
        ownProspects.forEach { p ->
            BangladeshTime.parseIsoDate(p.createdDateBdt)?.let { d ->
                if (!d.isBefore(appStartDate) && !d.isAfter(todayDate)) convertOrProspectDates.add(d)
            }
            BangladeshTime.parseIsoDate(p.convertedDateBdt)?.let { d ->
                if (!d.isBefore(appStartDate) && !d.isAfter(todayDate)) convertOrProspectDates.add(d)
            }
            BangladeshTime.parseIsoDate(p.lastCallDateBdt)?.let { d ->
                if (!d.isBefore(appStartDate) && !d.isAfter(todayDate)) callDates.add(d)
            }
        }
        ownAttendanceHistory.forEach { att ->
            val d = BangladeshTime.parseIsoDate(att.dateBdt) ?: return@forEach
            if (!d.isBefore(appStartDate) && !d.isAfter(todayDate) &&
                (att.totalMinutes > 0L || att.sessions.isNotEmpty() || att.isCheckedIn)
            ) {
                attendanceDates.add(d)
            }
        }
        Triple(callDates, convertOrProspectDates, attendanceDates)
    }

    val effectiveFrom = remember(selectedMonth, selectedDate, appStartDate) {
        selectedDate ?: maxOf(selectedMonth.cycleStart, appStartDate)
    }
    val effectiveTo = remember(selectedMonth, selectedDate, todayDate) {
        selectedDate ?: minOf(selectedMonth.cycleEnd, todayDate)
    }

    val currentMetrics = remember(
        effectiveFrom,
        effectiveTo,
        ownProspects,
        ownActivityLogs,
        ownAttendanceHistory,
        designation,
        todayDate,
        effectiveSettings
    ) {
        MonthlyReportCalculator.computeMetricsForRange(
            fromDate = effectiveFrom,
            toDate = effectiveTo,
            ownProspects = ownProspects,
            ownActivityLogs = ownActivityLogs,
            designation = designation,
            todayDate = todayDate,
            includePeriodBonuses = true,
            bonusAnchorDate = effectiveTo,
            ownAttendance = ownAttendanceHistory,
            nowEpochMs = BangladeshTime.nowEpochMs(),
            appSettings = effectiveSettings
        )
    }

    val comparison = remember(
        selectedDate,
        selectedMonth,
        chronologicalMonths,
        appStartDate,
        currentMetrics,
        ownProspects,
        ownActivityLogs,
        ownAttendanceHistory,
        designation,
        todayDate,
        cycleEndDay,
        effectiveSettings
    ) {
        val selDay = selectedDate
        if (selDay != null) {
            val prevDay = selDay.minusDays(1L)
            val prevMetrics = if (!prevDay.isBefore(appStartDate)) {
                MonthlyReportCalculator.computeMetricsForRange(
                    fromDate = prevDay,
                    toDate = prevDay,
                    ownProspects = ownProspects,
                    ownActivityLogs = ownActivityLogs,
                    designation = designation,
                    todayDate = todayDate,
                    includePeriodBonuses = false,
                    ownAttendance = ownAttendanceHistory,
                    appSettings = effectiveSettings
                )
            } else {
                null
            }
            MonthlyReportCalculator.comparePeriods(
                current = currentMetrics,
                previous = prevMetrics,
                previousLabelBn = "আগের দিনের"
            )
        } else {
            val prevCycle = MonthlyReportCalculator.previousGlilCycle(
                cycle = selectedMonth,
                cycleEndDay = cycleEndDay,
                cycleHistory = effectiveSettings.parsedCycleHistory(),
                currentCycleStartDateBdt = effectiveSettings.currentCycleStartDateBdt,
                currentCycleEndDateBdt = effectiveSettings.currentCycleEndDateBdt
            )
            val prevAvailable = chronologicalMonths.firstOrNull {
                it.cycleStart == prevCycle.cycleStart && it.cycleEnd == prevCycle.cycleEnd
            } ?: chronologicalMonths.firstOrNull { it.monthKey == prevCycle.monthKey }
            val prevMetrics = prevAvailable?.let { prev ->
                MonthlyReportCalculator.computeMetricsForRange(
                    fromDate = maxOf(prev.cycleStart, appStartDate),
                    toDate = minOf(prev.cycleEnd, todayDate),
                    ownProspects = ownProspects,
                    ownActivityLogs = ownActivityLogs,
                    designation = designation,
                    todayDate = todayDate,
                    includePeriodBonuses = false,
                    ownAttendance = ownAttendanceHistory,
                    appSettings = effectiveSettings
                )
            }
            MonthlyReportCalculator.comparePeriods(
                current = currentMetrics,
                previous = prevMetrics,
                previousLabelBn = "আগের মাসের"
            )
        }
    }

    if (showWorkHoursDetail) {
        BackHandler { showWorkHoursDetail = false }
        WorkHoursDetailView(
            periodTitleBn = if (selectedDate != null) {
                BangladeshTime.formatDisplayDate(selectedDate.toString())
            } else {
                selectedMonth.labelBn
            },
            totalMinutes = currentMetrics.workMinutes,
            dailyAttendance = currentMetrics.dailyAttendance,
            onBack = { showWorkHoursDetail = false }
        )
        return
    }

    val prospectLookup = remember(ownProspects) { ownProspects.associateBy { it.id } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("monthly_report_container")
    ) {
        if (cycleState.isPendingTomorrowUiStart) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FocusIncomeGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("monthly_tomorrow_cycle_banner")
                ) {
                    Text(
                        text = cycleState.uiStatusBannerBn,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = FocusIncomeGreen,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monthly_calendar_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header with previous/next arrows (future months strictly unavailable)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val canGoPrev = pagerState.currentPage > 0
                        IconButton(
                            onClick = {
                                if (canGoPrev) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                }
                            },
                            enabled = canGoPrev,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("calendar_prev_month_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "আগের মাস",
                                tint = if (canGoPrev) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = selectedMonth.shortTitleBn,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FocusIndigo,
                                modifier = Modifier.testTag("calendar_month_title")
                            )
                            Text(
                                text = "${BangladeshTime.formatDisplayDate(selectedMonth.cycleStart.toString())} — ${BangladeshTime.formatDisplayDate(selectedMonth.cycleEnd.toString())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val canGoNext = pagerState.currentPage < chronologicalMonths.lastIndex
                        IconButton(
                            onClick = {
                                if (canGoNext) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                }
                            },
                            enabled = canGoNext,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("calendar_next_month_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "পরের মাস",
                                tint = if (canGoNext) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "অ্যাকাউন্ট সক্রিয়: ${BangladeshTime.formatDisplayDate(appStartDate.toString())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedDate != null) {
                            TextButton(
                                onClick = { selectedDate = null },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("calendar_reset_month_btn")
                            ) {
                                Text("সম্পূর্ণ মাস দেখুন", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text(
                                text = "দিন দেখতে তারিখে ট্যাপ করুন",
                                style = MaterialTheme.typography.labelSmall,
                                color = FocusIndigo
                            )
                        }
                    }

                    // Swipeable Guardian Calendar Grid
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guardian_calendar_pager")
                    ) { pageIndex ->
                        val cycle = chronologicalMonths[pageIndex]
                        GuardianMonthCalendarGrid(
                            cycle = cycle,
                            appStartDate = appStartDate,
                            todayDate = todayDate,
                            selectedDate = selectedDate,
                            callDates = activityDates.first,
                            prospectDates = activityDates.second,
                            attendanceDates = activityDates.third,
                            onDateTap = { clicked ->
                                selectedDate = if (selectedDate == clicked) null else clicked
                            }
                        )
                    }
                }
            }
        }

        // Report Scope Header
        item {
            val scopeTitle = if (selectedDate != null) {
                "দৈনিক রিপোর্ট: ${BangladeshTime.formatDisplayDate(selectedDate.toString())}"
            } else {
                "মাসিক রিপোর্ট: ${selectedMonth.labelBn}"
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FocusIndigo.copy(alpha = 0.1f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = FocusIndigo, modifier = Modifier.size(18.dp))
                    Text(
                        text = scopeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            MonthlyReportComparisonCard(
                title = "প্রস্পেক্ট",
                value = BangladeshTime.toBengaliDigits(currentMetrics.prospects.toString()),
                comparison = comparison.prospects,
                accentColor = FocusIndigo,
                cardTag = "monthly_metric_prospects"
            )
        }
        item {
            MonthlyReportComparisonCard(
                title = "কাস্টমার",
                value = BangladeshTime.toBengaliDigits(currentMetrics.customers.toString()),
                comparison = comparison.customers,
                accentColor = FocusPurple,
                cardTag = "monthly_metric_customers"
            )
        }
        item {
            MonthlyReportSimpleCard(
                title = "টিম মেম্বার",
                value = "${BangladeshTime.toBengaliDigits(currentMetrics.teamMembers.toString())} জন",
                subtitle = "এই সময়ে নতুন যুক্ত টিম মেম্বার",
                accentColor = FocusCyan,
                cardTag = "monthly_metric_team_members"
            )
        }
        item {
            MonthlyReportComparisonCard(
                title = "ফলোআপ",
                value = BangladeshTime.toBengaliDigits(currentMetrics.followUps.toString()),
                comparison = comparison.followUps,
                accentColor = FocusCyan,
                cardTag = "monthly_metric_followups"
            )
        }
        item {
            MonthlyReportComparisonCard(
                title = "কল সংখ্যা",
                value = BangladeshTime.toBengaliDigits(currentMetrics.calls.toString()),
                comparison = comparison.calls,
                accentColor = FocusOrange,
                cardTag = "monthly_metric_calls"
            )
        }

        // Who was called in this period (clickable to open Prospect detail)
        item {
            CalledProspectsCard(
                calledProspects = currentMetrics.calledProspects,
                onProspectRowClick = { detail ->
                    val target = prospectLookup[detail.prospectId]
                    if (target != null) {
                        onProspectClick(target)
                    }
                }
            )
        }

        item {
            MonthlyReportComparisonCard(
                title = "কনভার্শন রেট",
                value = "${BangladeshTime.toBengaliDigits(String.format(Locale.US, "%.1f", currentMetrics.conversionRatePct))}%",
                comparison = comparison.conversionRate,
                accentColor = FocusOrange,
                cardTag = "monthly_metric_conversion"
            )
        }
        item {
            MonthlyReportComparisonCard(
                title = "কমিশন",
                value = BangladeshTime.formatBdCurrency(currentMetrics.commission),
                comparison = comparison.commission,
                accentColor = FocusIncomeGreen,
                cardTag = "monthly_metric_commission"
            )
        }

        // Work Hours Card -> click to open full check-in / check-out / sessions view
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(0.5.dp, FocusIndigo.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showWorkHoursDetail = true }
                    .testTag("monthly_metric_work_hours")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FocusIndigo.copy(alpha = 0.12f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccessTime,
                                contentDescription = null,
                                tint = FocusIndigo,
                                modifier = Modifier.padding(9.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("মোট কর্ম ঘন্টা", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "চেক-ইন / চেক-আউট বিস্তারিত দেখতে ট্যাপ করুন (${BangladeshTime.toBengaliDigits(currentMetrics.dailyAttendance.size.toString())} দিন)",
                                style = MaterialTheme.typography.labelSmall,
                                color = FocusIndigo
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = BangladeshTime.formatDurationBn(currentMetrics.workMinutes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "বিস্তারিত",
                            tint = FocusIndigo
                        )
                    }
                }
            }
        }

        if (currentMetrics.quarterlyBonus > 0.0) {
            item {
                MonthlyReportSimpleCard(
                    title = "ত্রৈমাসিক বোনাস",
                    value = BangladeshTime.formatBdCurrency(currentMetrics.quarterlyBonus),
                    subtitle = "উক্ত সময়সীমার প্রিমিয়াম অনুযায়ী",
                    accentColor = FocusPurple,
                    cardTag = "monthly_metric_quarterly_bonus"
                )
            }
        }
        if (currentMetrics.yearlyBonus > 0.0) {
            item {
                MonthlyReportSimpleCard(
                    title = "বাৎসরিক বোনাস",
                    value = BangladeshTime.formatBdCurrency(currentMetrics.yearlyBonus),
                    subtitle = "বার্ষিক প্রিমিয়াম ও পলিসি অনুযায়ী",
                    accentColor = FocusIndigo,
                    cardTag = "monthly_metric_yearly_bonus"
                )
            }
        }
    }
}

@Composable
private fun GuardianMonthCalendarGrid(
    cycle: GlilMonthCycle,
    appStartDate: LocalDate,
    todayDate: LocalDate,
    selectedDate: LocalDate?,
    callDates: Set<LocalDate>,
    prospectDates: Set<LocalDate>,
    attendanceDates: Set<LocalDate>,
    onDateTap: (LocalDate) -> Unit
) {
    // Build day cells padded to Sunday-first 7-column grid
    val cells = remember(cycle) {
        val leadingEmpty = cycle.cycleStart.dayOfWeek.value % 7 // Sunday -> 0, Mon -> 1 ... Sat -> 6
        val list = mutableListOf<LocalDate?>()
        repeat(leadingEmpty) { list.add(null) }
        var cur = cycle.cycleStart
        var guard = 0
        while (!cur.isAfter(cycle.cycleEnd) && guard < 45) {
            list.add(cur)
            cur = cur.plusDays(1L)
            guard++
        }
        while (list.size % 7 != 0) {
            list.add(null)
        }
        list
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            CALENDAR_WEEK_HEADERS_BN.forEach { dayName ->
                Text(
                    text = dayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val rows = cells.chunked(7)
        rows.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(modifier = Modifier.weight(1f).height(46.dp))
                    } else {
                        val isBeforeStart = date.isBefore(appStartDate)
                        val isFuture = date.isAfter(todayDate)
                        val isEnabled = !isBeforeStart && !isFuture
                        val isSelected = selectedDate == date
                        val isToday = date == todayDate
                        val hasActivity = date in callDates || date in prospectDates || date in attendanceDates

                        val bgColor = when {
                            isSelected -> FocusIndigo
                            isToday && isEnabled -> FocusIndigo.copy(alpha = 0.14f)
                            !isEnabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                        val fgColor = when {
                            isSelected -> Color.White
                            !isEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
                            isToday -> FocusIndigo
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            border = when {
                                isToday && !isSelected -> BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.65f))
                                else -> null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = isEnabled) { onDateTap(date) }
                                .testTag("calendar_day_${BangladeshTime.formatDateIso(date)}")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = BangladeshTime.toBengaliDigits(date.dayOfMonth.toString()),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = fgColor
                                )
                                if (isEnabled && hasActivity) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (date in callDates) {
                                            Box(
                                                modifier = Modifier
                                                    .size(4.5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color.White else FocusOrange)
                                            )
                                        }
                                        if (date in prospectDates) {
                                            Box(
                                                modifier = Modifier
                                                    .size(4.5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color.White else FocusIncomeGreen)
                                            )
                                        }
                                        if (date in attendanceDates) {
                                            Box(
                                                modifier = Modifier
                                                    .size(4.5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color.White else FocusCyan)
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(4.5.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalledProspectsCard(
    calledProspects: List<CalledProspectDetail>,
    onProspectRowClick: (CalledProspectDetail) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monthly_called_prospects_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.PhoneCallback, contentDescription = null, tint = FocusOrange, modifier = Modifier.size(18.dp))
                Text(
                    text = "যাঁদের কল করা হয়েছে (${BangladeshTime.toBengaliDigits(calledProspects.size.toString())} জন)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            if (calledProspects.isEmpty()) {
                Text(
                    text = "এই সময়ে কোনো কল রেকর্ড পাওয়া যায়নি।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                calledProspects.forEach { detail ->
                    val canOpen = detail.prospectId.isNotBlank()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = canOpen) { onProspectRowClick(detail) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("called_prospect_item_${detail.prospectId.ifBlank { detail.name }}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = FocusOrange.copy(alpha = 0.14f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = FocusOrange, modifier = Modifier.padding(7.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = listOf(detail.lastCalledTimeBn, detail.lastNote)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = FocusOrange.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${BangladeshTime.toBengaliDigits(detail.callCount.toString())} বার",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusOrange,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (canOpen) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "প্রোফাইল দেখুন",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkHoursDetailView(
    periodTitleBn: String,
    totalMinutes: Long,
    dailyAttendance: List<DailyAttendanceDetail>,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("work_hours_detail_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("work_hours_detail_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "কর্ম ঘন্টার বিস্তারিত হিসাব",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = periodTitleBn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FocusIndigo.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = BangladeshTime.formatDurationBn(totalMinutes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (dailyAttendance.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "এই সময়ের মধ্যে কোনো চেক-ইন বা কর্ম ঘন্টার রেকর্ড নেই।",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    val totalSessions = dailyAttendance.sumOf { it.sessions.size }
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "মোট ${BangladeshTime.toBengaliDigits(dailyAttendance.size.toString())} দিন • ${BangladeshTime.toBengaliDigits(totalSessions.toString())} টি সেশন • ${BangladeshTime.formatDurationBn(totalMinutes)}",
                            fontWeight = FontWeight.SemiBold,
                            color = FocusIndigo
                        )
                    }
                }
                items(dailyAttendance, key = { it.dateIso }) { day ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("work_hours_day_${day.dateIso}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = BangladeshTime.formatDisplayDate(day.dateIso),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusIndigo
                                )
                                Text(
                                    text = BangladeshTime.formatDurationBn(day.totalMinutes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusIncomeGreen
                                )
                            }
                            Text(
                                text = "প্রথম চেক-ইন: ${day.firstCheckInBn}  •  সর্বশেষ চেক-আউট: ${day.lastCheckOutBn}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            day.sessions.forEachIndexed { idx, sess ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "সেশন ${BangladeshTime.toBengaliDigits((idx + 1).toString())}: ${sess.checkInTimeBn} — ${sess.checkOutTimeBn}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (sess.autoClosedAt9Pm) {
                                            Text(
                                                text = "রাত ৯টায় অটো ক্লোজ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FocusOrange
                                            )
                                        } else if (sess.isOngoing) {
                                            Text(
                                                text = "বর্তমানে সক্রিয়",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FocusIncomeGreen
                                            )
                                        }
                                    }
                                    Text(
                                        text = BangladeshTime.formatDurationBn(sess.durationMinutes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyReportComparisonCard(
    title: String,
    value: String,
    comparison: MetricComparisonBadge,
    accentColor: Color,
    cardTag: String
) {
    val badgeBg = when {
        comparison.isPositive -> FocusIncomeGreen.copy(alpha = 0.14f)
        comparison.isNegative -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when {
        comparison.isPositive -> FocusIncomeGreen
        comparison.isNegative -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = comparison.textBn,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}

@Composable
private fun MonthlyReportSimpleCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    cardTag: String
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}
