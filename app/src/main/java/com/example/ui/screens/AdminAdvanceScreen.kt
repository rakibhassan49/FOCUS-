package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.model.AppSettings
import com.example.data.model.BusinessCycleEntry
import com.example.data.model.GwenSystemState
import com.example.data.model.SchoolBook
import com.example.data.model.SchoolTip
import com.example.data.model.SchoolTipReadReceipt
import com.example.data.model.UserProfile
import com.example.data.repository.UserAndTeamRepository
import com.example.domain.dashboard.MonthlyReportCalculator
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.ProfileAvatar
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class AdminSection {
    GRID, BOOKS, MONTH, UPDATE, USERS, LOGIC
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAdvanceScreen(
    isAdmin: Boolean,
    books: List<SchoolBook>,
    tips: List<SchoolTip> = emptyList(),
    tipReadReceiptsByTipId: Map<String, List<SchoolTipReadReceipt>> = emptyMap(),
    isLoadingTipReceipts: Boolean = false,
    allUsers: List<UserProfile> = emptyList(),
    adminUids: Set<String> = emptySet(),
    currentCycleEndDay: Int,
    currentAppSettings: AppSettings = AppSettings(),
    initialSectionKey: String? = null,
    onConsumeInitialSection: () -> Unit = {},
    onAddTip: (title: String, details: String, publishDateBdt: String, onDone: () -> Unit) -> Unit = { _, _, _, _ -> },
    onUpdateTip: (tip: SchoolTip, title: String, details: String, publishDateBdt: String, onDone: () -> Unit) -> Unit = { _, _, _, _, _ -> },
    onDeleteTip: (SchoolTip) -> Unit = {},
    onLoadTipReadReceipts: () -> Unit = {},
    onSaveBook: (SchoolBook?, String, String, String, String, List<Map<String, Any>>, () -> Unit) -> Unit,
    onUpdateCycleEndDay: (Int) -> Unit = {},
    onUpdateCycleEndDate: (LocalDate) -> Unit = { onUpdateCycleEndDay(it.dayOfMonth.coerceIn(1, 28)) },
    onCompleteCurrentCycle: (LocalDate) -> Unit = {},
    onUpdateHistoricalCycleEndDate: (targetCycleStartDateBdt: String, newEndDate: LocalDate) -> Unit = { _, _ -> },
    onPublishAppUpdate: (
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        releaseNotes: String,
        liveNoticeBanner: String,
        mandatoryUpdate: Boolean
    ) -> Unit = { _, _, _, _, _, _ -> },
    isPublishingUpdate: Boolean = false,
    updatePublishStatusMessage: String? = null,
    updatePublishIsError: Boolean = false,
    onInspectUserDashboard: (UserProfile) -> Unit = {},
    onToggleUserAdmin: (UserProfile, Boolean) -> Unit = { _, _ -> },
    onDeleteUser: (UserProfile) -> Unit = {},
    gwenState: GwenSystemState = GwenSystemState(),
    closedMonthReport: com.example.ui.viewmodel.ClosedMonthReportState? = null,
    onOpenClosedMonthReport: (BusinessCycleEntry) -> Unit = {},
    onClearClosedMonthReport: () -> Unit = {},
    onOpenGwenDashboard: () -> Unit = {},
    centralRules: List<com.example.data.repository.GwenCentralBrainRepository.CentralRule> = emptyList(),
    hologramConfig: com.example.data.repository.GwenCentralBrainRepository.HologramConfig = com.example.data.repository.GwenCentralBrainRepository.HologramConfig(),
    onBack: () -> Unit
) {
    var section by remember { mutableStateOf(AdminSection.GRID) }
    var selectedLogic by remember { mutableStateOf<com.example.domain.logic.AppLogicEntry?>(null) }
    var selectedLogicCategory by remember { mutableStateOf<com.example.domain.logic.LogicCategory?>(null) }
    var editingBook by remember { mutableStateOf<SchoolBook?>(null) }
    var showBookForm by remember { mutableStateOf(false) }

    LaunchedEffect(initialSectionKey) {
        val target = when (initialSectionKey?.uppercase()) {
            "MONTH" -> AdminSection.MONTH
            "BOOKS" -> AdminSection.BOOKS
            "UPDATE" -> AdminSection.UPDATE
            "USERS" -> AdminSection.USERS
            "LOGIC" -> AdminSection.LOGIC
            else -> null
        }
        if (target != null) {
            section = target
            onConsumeInitialSection()
        }
    }

    fun handleBack() {
        when {
            showBookForm -> {
                showBookForm = false
                editingBook = null
            }
            section == AdminSection.MONTH && closedMonthReport != null -> {
                onClearClosedMonthReport()
            }
            section == AdminSection.LOGIC && selectedLogic != null -> {
                selectedLogic = null
            }
            section != AdminSection.GRID -> section = AdminSection.GRID
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    val topTitle = when {
        showBookForm -> "বই সংরক্ষণ"
        section == AdminSection.BOOKS -> "বই ম্যানেজমেন্ট"
        section == AdminSection.MONTH -> if (closedMonthReport != null) "বন্ধ মাসের পূর্ণ রিপোর্ট" else "তারিখ (মাসের চক্র)"
        section == AdminSection.UPDATE -> "অ্যাপ আপডেট ও ভার্সন"
        section == AdminSection.USERS -> "ব্যবহারকারী তালিকা"
        section == AdminSection.LOGIC -> if (selectedLogic != null) "লজিক বিস্তারিত" else "লজিক"
        else -> "অ্যাডভান্স (এডমিন)"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(topTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = ::handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { innerPadding ->
        SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
        ) {
            if (!isAdmin) {
                BoxEmptyMessage("এই সেকশনে শুধুমাত্র অনুমোদিত অ্যাডমিন প্রবেশ করতে পারবেন।")
                return@Column
            }

            if (showBookForm) {
                AdminBookEditor(
                    existing = editingBook,
                    onSave = { title, author, coverUrl, desc, chapters ->
                        onSaveBook(editingBook, title, author, coverUrl, desc, chapters) {
                            showBookForm = false
                            editingBook = null
                        }
                    }
                )
                return@Column
            }

            when (section) {
                AdminSection.GRID -> {
                    val cycleState = remember(currentAppSettings, currentCycleEndDay) {
                        AccountingCyclePolicy.resolveCycleState(currentAppSettings)
                    }
                    val dateTileValue = BangladeshTime.formatDisplayDate(cycleState.activeEnd.toString())
                    val gwenDrawableRes = remember(gwenState.level) {
                        GwenAvatarProgressionPolicy.avatarDrawableForLevel(gwenState.level.toInt())
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val adminTileHeight = 132.dp
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "বই",
                                value = "${BangladeshTime.toBengaliDigits(books.size.toString())} টি",
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                tint = FocusPurple,
                                onClick = { section = AdminSection.BOOKS },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(adminTileHeight)
                                    .testTag("admin_tile_books")
                            )
                            DashboardMetricTile(
                                title = "তারিখ",
                                value = dateTileValue,
                                icon = Icons.Filled.CalendarMonth,
                                tint = FocusIndigo,
                                onClick = { section = AdminSection.MONTH },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(adminTileHeight)
                                    .testTag("admin_tile_month")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "অ্যাপ আপডেট",
                                value = com.example.domain.update.AppVersionScheme.displayVersion(
                                    currentAppSettings.latestVersionName.ifBlank { BuildConfig.VERSION_NAME }
                                ),
                                icon = Icons.Filled.SystemUpdate,
                                tint = FocusIncomeGreen,
                                onClick = { section = AdminSection.UPDATE },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(adminTileHeight)
                                    .testTag("admin_tile_update")
                            )
                            DashboardMetricTile(
                                title = "ব্যবহারকারী",
                                value = "${BangladeshTime.toBengaliDigits(allUsers.size.toString())} জন",
                                icon = Icons.Filled.People,
                                tint = FocusCyan,
                                onClick = { section = AdminSection.USERS },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(adminTileHeight)
                                    .testTag("admin_tile_users")
                            )
                        }
                        val liveLogicCount = remember(centralRules, currentAppSettings, hologramConfig) {
                            com.example.domain.logic.AppLogicRegistry.buildEntries(
                                centralRules = centralRules,
                                appSettings = currentAppSettings,
                                hologramConfig = hologramConfig
                            ).size
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "লজিক",
                                value = "${BangladeshTime.toBengaliDigits(liveLogicCount.toString())} টি",
                                icon = Icons.Filled.Lightbulb,
                                tint = FocusOrange,
                                onClick = {
                                    selectedLogic = null
                                    section = AdminSection.LOGIC
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(adminTileHeight)
                                    .testTag("admin_tile_logic")
                            )
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(adminTileHeight)
                                    .clickable(onClick = onOpenGwenDashboard)
                                    .testTag("admin_tile_gwen")
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Image(
                                        painter = painterResource(id = gwenDrawableRes),
                                        contentDescription = "গোয়েন",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        Color.Black.copy(alpha = 0.20f),
                                                        Color.Black.copy(alpha = 0.78f)
                                                    )
                                                )
                                            )
                                    )
                                    Text(
                                        text = "গোয়েন",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(horizontal = 10.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                AdminSection.BOOKS -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Button(
                                onClick = {
                                    editingBook = null
                                    showBookForm = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FocusPurple),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White)
                                Text(" নতুন বই যুক্ত করুন", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        items(books, key = { it.id }) { book ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    editingBook = book
                                    showBookForm = true
                                }
                            ) {
                                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(book.title, fontWeight = FontWeight.Bold)
                                        Text("${book.author} • অধ্যায়: ${BangladeshTime.toBengaliDigits(book.chapters.size.toString())}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("সম্পাদনা", color = FocusIndigo, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AdminSection.MONTH -> {
                    val cycleState = remember(currentAppSettings, currentCycleEndDay) {
                        AccountingCyclePolicy.resolveCycleState(currentAppSettings)
                    }
                    val todayDate = cycleState.todayDateBdt
                    val activeStart = cycleState.activeStart
                    val activeEnd = cycleState.activeEnd
                    val parsedHistory = cycleState.closedHistory
                    val cycleHistory = remember(parsedHistory) { parsedHistory.reversed() }

                    var selectedEndDate by remember(activeEnd) { mutableStateOf(activeEnd) }
                    var showEndDatePicker by remember { mutableStateOf(false) }

                    val prevEditable = remember(currentAppSettings, cycleState) {
                        AccountingCyclePolicy.resolvePreviousEditableCycle(
                            settings = cycleState.reconciledSettings,
                            nowEpochMs = cycleState.nowEpochMs
                        )
                    }
                    var editingPrevEntry by remember { mutableStateOf<BusinessCycleEntry?>(null) }
                    var prevEditSelectedEndDate by remember { mutableStateOf<LocalDate?>(null) }
                    var showPrevEditDatePicker by remember { mutableStateOf(false) }
                    var showPrevEditConfirmDialog by remember { mutableStateOf(false) }

                    if (showEndDatePicker) {
                        val pickerState = rememberDatePickerState(
                            initialSelectedDateMillis = selectedEndDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        )
                        DatePickerDialog(
                            onDismissRequest = { showEndDatePicker = false },
                            confirmButton = {
                                TextButton(onClick = {
                                    pickerState.selectedDateMillis?.let { ms ->
                                        selectedEndDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                                    }
                                    showEndDatePicker = false
                                }) { Text("নির্বাচন করুন") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showEndDatePicker = false }) { Text("বাতিল") }
                            }
                        ) {
                            DatePicker(state = pickerState)
                        }
                    }

                    if (showPrevEditDatePicker && editingPrevEntry != null) {
                        val initialPrevEnd = prevEditSelectedEndDate
                            ?: BangladeshTime.parseIsoDate(editingPrevEntry!!.endDateBdt)
                            ?: activeStart.minusDays(1L)
                        val prevPickerState = rememberDatePickerState(
                            initialSelectedDateMillis = initialPrevEnd.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        )
                        DatePickerDialog(
                            onDismissRequest = { showPrevEditDatePicker = false },
                            confirmButton = {
                                TextButton(onClick = {
                                    prevPickerState.selectedDateMillis?.let { ms ->
                                        prevEditSelectedEndDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                                    }
                                    showPrevEditDatePicker = false
                                    showPrevEditConfirmDialog = true
                                }) { Text("পরবর্তী ধাপ") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showPrevEditDatePicker = false }) { Text("বাতিল") }
                            }
                        ) {
                            DatePicker(state = prevPickerState)
                        }
                    }

                    if (showPrevEditConfirmDialog && editingPrevEntry != null && prevEditSelectedEndDate != null) {
                        val targetEntry = editingPrevEntry!!
                        val chosenEnd = prevEditSelectedEndDate!!
                        val previewPlan = remember(currentAppSettings, targetEntry, chosenEnd, cycleState.nowEpochMs) {
                            AccountingCyclePolicy.planEditHistoricalCycleEndDate(
                                settings = currentAppSettings,
                                targetCycleStartDateBdt = targetEntry.startDateBdt,
                                newEndDate = chosenEnd,
                                nowEpochMs = cycleState.nowEpochMs
                            )
                        }
                        AlertDialog(
                            onDismissRequest = { showPrevEditConfirmDialog = false },
                            title = { Text("পূর্বের মাসের শেষ তারিখ সংশোধন", fontWeight = FontWeight.Bold) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "নির্বাচিত মাস: ${BangladeshTime.formatDisplayDate(targetEntry.startDateBdt)} — ${BangladeshTime.formatDisplayDate(targetEntry.endDateBdt)}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = "নতুন শেষ তারিখ: ${BangladeshTime.formatDisplayDate(chosenEnd.toString())}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = FocusIndigo
                                    )
                                    previewPlan.onSuccess { planned ->
                                        Text(
                                            text = "পরবর্তী মাসের শুরু স্বয়ংক্রিয়ভাবে ${BangladeshTime.formatDisplayDate(chosenEnd.plusDays(1L).toString())} তারিখে সমন্বয় হবে (চলতি মাস: ${BangladeshTime.formatDisplayDate(planned.activeStart.toString())} — ${BangladeshTime.formatDisplayDate(planned.activeEnd.toString())})।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FocusIncomeGreen
                                        )
                                    }.onFailure { err ->
                                        Text(
                                            text = err.message ?: "এই তারিখটি গ্রহণযোগ্য নয়",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FocusDangerRed
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        onUpdateHistoricalCycleEndDate(targetEntry.startDateBdt, chosenEnd)
                                        showPrevEditConfirmDialog = false
                                        editingPrevEntry = null
                                    },
                                    enabled = previewPlan.isSuccess
                                ) {
                                    Text("নিশ্চিত করুন")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = {
                                    showPrevEditConfirmDialog = false
                                    showPrevEditDatePicker = true
                                }) { Text("তারিখ পাল্টান") }
                            }
                        )
                    }

                    val previewStart = activeStart
                    val previewDays = BangladeshTime.cycleDaysInclusive(previewStart, selectedEndDate)
                    val isPreviewTooShort = previewDays < BangladeshTime.MIN_BUSINESS_CYCLE_DAYS
                    val canClose = cycleState.canCompleteClosing(selectedEndDate) && !isPreviewTooShort
                    val previewMonthName = MonthlyReportCalculator.glilShortTitleBn(selectedEndDate, previewStart)
                    val openMonthName = MonthlyReportCalculator.glilShortTitleBn(activeEnd, activeStart)

                    val activeClosedReport = closedMonthReport
                    if (activeClosedReport != null) {
                        ClosedMonthReportDetailView(report = activeClosedReport)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (cycleState.isPendingTomorrowUiStart) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = FocusIncomeGreen.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_cycle_tomorrow_banner")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = cycleState.uiStatusBannerBn,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = FocusIncomeGreen
                                            )
                                            Text(
                                                text = "ক্লোজিংয়ের মুহূর্ত থেকে নতুন হিসাব/ব্যাকগ্রাউন্ড ডাটা পরবর্তী মাসের হিসাবে যুক্ত হচ্ছে; ড্যাশবোর্ডের তারিখ কাল সকাল থেকে নতুন মাসে প্রদর্শিত হবে।",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("ব্যবসায়িক মাসের শেষ তারিখ ও ক্লোজিং (BDT)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = FocusIncomeGreen.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.40f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "চলতি মাস ($openMonthName): ${BangladeshTime.formatDisplayDate(activeStart.toString())} — ${BangladeshTime.formatDisplayDate(activeEnd.toString())}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = FocusIncomeGreen,
                                                modifier = Modifier
                                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                                    .testTag("admin_current_month_banner")
                                            )
                                        }
                                        if (cycleState.isClosingOverdue && !cycleState.isPendingTomorrowUiStart) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = FocusOrange.copy(alpha = 0.14f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "নির্ধারিত ক্লোজিং (${BangladeshTime.formatDisplayDate(activeEnd.toString())}) এখনো সম্পন্ন হয়নি। শেষ তারিখ পরিবর্তন বা ক্লোজিং সম্পন্ন না করলে নির্ধারিত তারিখের ৩ দিন পর স্বয়ংক্রিয়ভাবে ক্লোজিং হয়ে যাবে।",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = FocusOrange,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "কার্যকর মাস ($previewMonthName): ${BangladeshTime.formatDisplayDate(previewStart.toString())} — ${BangladeshTime.formatDisplayDate(selectedEndDate.toString())} (${BangladeshTime.toBengaliDigits(previewDays.toString())} দিন)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isPreviewTooShort) FocusDangerRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isPreviewTooShort) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    if (!canClose && !isPreviewTooShort) {
                                        val lockMsg = if (todayDate.isBefore(activeEnd)) {
                                            "ক্লোজিং সম্পন্ন করতে বর্তমান মাসের নির্ধারিত শেষ তারিখ (${BangladeshTime.formatDisplayDate(activeEnd.toString())}) পর্যন্ত অপেক্ষা করুন।"
                                        } else {
                                            "ভবিষ্যতের তারিখে (${BangladeshTime.formatDisplayDate(selectedEndDate.toString())}) ক্লোজিং সম্পন্ন করা যাবে না।"
                                        }
                                        Text(
                                            text = lockMsg,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FocusOrange,
                                            modifier = Modifier.testTag("admin_cycle_close_lock_reason")
                                        )
                                    }

                                    // Strict 2x2 Action Grid
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { showEndDatePicker = true },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 52.dp)
                                                    .testTag("admin_cycle_date_picker_button")
                                            ) {
                                                Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "তারিখ বাছাই (${BangladeshTime.formatDisplayDate(selectedEndDate.toString())})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Button(
                                                onClick = { onUpdateCycleEndDate(selectedEndDate) },
                                                enabled = !isPreviewTooShort,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 52.dp)
                                                    .testTag("admin_cycle_date_save_button")
                                            ) {
                                                Text(
                                                    text = "শেষ তারিখ সংরক্ষণ",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    editingPrevEntry = prevEditable
                                                    prevEditSelectedEndDate = BangladeshTime.parseIsoDate(prevEditable.endDateBdt)
                                                        ?: activeStart.minusDays(1L)
                                                    showPrevEditDatePicker = true
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 52.dp)
                                                    .testTag("admin_cycle_edit_prev_button")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "পূর্বের মাস সংশোধন",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2
                                                )
                                            }
                                            Button(
                                                onClick = { onCompleteCurrentCycle(selectedEndDate) },
                                                enabled = canClose,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 52.dp)
                                                    .testTag("admin_cycle_complete_button")
                                            ) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "ক্লোজিং সম্পন্ন",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (cycleHistory.isNotEmpty()) {
                            item {
                                Text(
                                    text = "পূর্ববর্তী ব্যবসায়িক মাসের ইতিহাস",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(cycleHistory, key = { "${it.startDateBdt}_${it.endDateBdt}" }) { entry ->
                                val sD = BangladeshTime.parseIsoDate(entry.startDateBdt)
                                val eD = BangladeshTime.parseIsoDate(entry.endDateBdt)
                                val titleMonth = if (sD != null && eD != null) {
                                    MonthlyReportCalculator.glilShortTitleBn(eD, sD)
                                } else {
                                    entry.monthKey
                                }
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenClosedMonthReport(entry) }
                                        .testTag("admin_cycle_history_card_${entry.startDateBdt}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = titleMonth,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = FocusIndigo
                                            )
                                            Text(
                                                text = "${BangladeshTime.formatDisplayDate(entry.startDateBdt)} — ${BangladeshTime.formatDisplayDate(entry.endDateBdt)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            if (entry.autoClosed) {
                                                Text(
                                                    text = "স্বয়ংক্রিয়ভাবে ক্লোজড (৩ দিন পর)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FocusOrange
                                                )
                                            }
                                            Text(
                                                text = "পূর্ণ রিপোর্ট দেখতে ট্যাপ করুন ›",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FocusIndigo,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(
                                                onClick = {
                                                    editingPrevEntry = entry
                                                    prevEditSelectedEndDate = eD ?: activeStart.minusDays(1L)
                                                    showPrevEditDatePicker = true
                                                }
                                            ) {
                                                Text("সংশোধন", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                            Text(
                                                text = "সম্পন্ন",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FocusIncomeGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                AdminSection.UPDATE -> {
                    val installedCode = BuildConfig.VERSION_CODE.toLong()
                    val installedVerRaw = BuildConfig.VERSION_NAME
                    val installedDisplayVer = com.example.domain.update.AppVersionScheme.displayVersion(installedVerRaw)
                    val suggestedNextVer = com.example.domain.update.AppVersionScheme.displayVersion(
                        com.example.domain.update.AppVersionScheme.nextVersionName(installedVerRaw)
                    )
                    val cloudVerLabel = currentAppSettings.latestVersionName
                        .takeIf { it.isNotBlank() }
                        ?.let { com.example.domain.update.AppVersionScheme.canonicalVersionLabel(it) }
                        .orEmpty()

                    var newVersionStr by remember(installedVerRaw) {
                        mutableStateOf(suggestedNextVer)
                    }
                    var updateUrlStr by remember(currentAppSettings.updateUrl) {
                        mutableStateOf(currentAppSettings.resolvedUpdateUrl())
                    }
                    var releaseNotesStr by remember(currentAppSettings.releaseNotes) {
                        mutableStateOf(currentAppSettings.releaseNotes)
                    }
                    var mandatoryUpdate by remember(currentAppSettings.mandatoryUpdate) {
                        mutableStateOf(currentAppSettings.mandatoryUpdate)
                    }

                    val isFormatValid = com.example.domain.update.AppVersionScheme.isValidVersionName(newVersionStr)
                    val isStrictlyNewer = isFormatValid &&
                        com.example.domain.update.AppVersionScheme.isStrictlyNewer(newVersionStr, installedVerRaw)
                    val versionErrorText = when {
                        newVersionStr.isBlank() -> "নতুন ভার্সন লিখুন (যেমন: $suggestedNextVer)"
                        !isFormatValid -> "সঠিক ফরম্যাট লিখুন (যেমন: v1.0.3, 1.0.20 অথবা v1.1.0)"
                        !isStrictlyNewer -> "নতুন ভার্সন অবশ্যই বর্তমান ভার্সন ($installedDisplayVer)-এর চেয়ে বড় হতে হবে"
                        else -> null
                    }
                    val cleanUrlTrim = updateUrlStr.trim()
                    val isUpdateUrlInvalid = cleanUrlTrim.isBlank() ||
                        (!cleanUrlTrim.startsWith("https://", true) && !cleanUrlTrim.startsWith("http://", true))
                    val isUpdateFormInvalid = versionErrorText != null || isUpdateUrlInvalid

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // সবার উপরে অ্যাপের বর্তমান ভার্সন
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = FocusIncomeGreen.copy(alpha = 0.12f)),
                            border = BorderStroke(1.2.dp, FocusIncomeGreen.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "অ্যাপের বর্তমান ভার্সন",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = FocusIncomeGreen
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = FocusIncomeGreen
                                    ) {
                                        Text(
                                            text = installedDisplayVer,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (cloudVerLabel.isNotBlank() &&
                                    com.example.domain.update.AppVersionScheme.compareVersions(cloudVerLabel, installedVerRaw) != 0
                                ) {
                                    Text(
                                        text = "সর্বশেষ প্রকাশিত ভার্সন: $cloudVerLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "নতুন অ্যাপ আপডেট প্রকাশ",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                FocusOutlinedTextField(
                                    value = newVersionStr,
                                    onValueChange = { raw ->
                                        newVersionStr = raw.filter {
                                            it.isDigit() || it == '.' || it == 'v' || it == 'V' ||
                                                it in '০'..'৯'
                                        }.take(18)
                                    },
                                    label = { Text("নতুন ভার্সন (যেমন: $suggestedNextVer)") },
                                    placeholder = { Text("v1.0.3, 1.0.20, v1.1.0") },
                                    isError = versionErrorText != null,
                                    supportingText = {
                                        Text(
                                            text = versionErrorText
                                                ?: "✓ সঠিক ভার্সন: ${com.example.domain.update.AppVersionScheme.canonicalVersionLabel(newVersionStr)}",
                                            color = if (versionErrorText != null) FocusDangerRed else FocusIncomeGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_update_ver_name")
                                )

                                FocusOutlinedTextField(
                                    value = updateUrlStr,
                                    onValueChange = { updateUrlStr = it },
                                    label = { Text("ডিরেক্ট ডাউনলোড লিংক (APK)") },
                                    isError = isUpdateUrlInvalid,
                                    supportingText = if (isUpdateUrlInvalid) {
                                        { Text("পূর্ণ APK ডাউনলোড লিংক (https:// বা http://) দিন", color = FocusDangerRed) }
                                    } else null,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_update_url")
                                )

                                FocusOutlinedTextField(
                                    value = releaseNotesStr,
                                    onValueChange = { updated ->
                                        val isNewlineAppended = updated.length == releaseNotesStr.length + 1 &&
                                            updated.endsWith('\n')
                                        releaseNotesStr = if (isNewlineAppended) {
                                            "$updated• "
                                        } else {
                                            updated
                                        }
                                    },
                                    label = { Text("নতুন আপডেটে কী এসেছে (ঐচ্ছিক)") },
                                    minLines = 3,
                                    maxLines = 15,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_update_notes")
                                )

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (mandatoryUpdate) FocusDangerRed else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (mandatoryUpdate) 2.dp else 1.2.dp,
                                        color = if (mandatoryUpdate) FocusDangerRed else MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { mandatoryUpdate = !mandatoryUpdate }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "বাধ্যতামূলক",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (mandatoryUpdate) Color.White else MaterialTheme.colorScheme.onSurface
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = if (mandatoryUpdate) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = if (mandatoryUpdate) "চালু" else "ঐচ্ছিক",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (mandatoryUpdate) FocusDangerRed else MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "চালু করলে আপডেট না হওয়া পর্যন্ত দিনে ২-৩ বার নোটিফিকেশন যাবে এবং ৭ দিনের মধ্যে আপডেট না করলে অ্যাপ লক হয়ে যাবে।",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (mandatoryUpdate) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = mandatoryUpdate,
                                            onCheckedChange = { mandatoryUpdate = it },
                                            colors = androidx.compose.material3.SwitchDefaults.colors(
                                                checkedThumbColor = FocusDangerRed,
                                                checkedTrackColor = Color.White,
                                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                                                uncheckedTrackColor = MaterialTheme.colorScheme.surface,
                                                uncheckedBorderColor = MaterialTheme.colorScheme.outline
                                            ),
                                            modifier = Modifier.testTag("admin_update_mandatory_switch")
                                        )
                                    }
                                }

                                if (!updatePublishStatusMessage.isNullOrBlank()) {
                                    val stColor = if (updatePublishIsError) FocusDangerRed else FocusIncomeGreen
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = stColor.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, stColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = updatePublishStatusMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = stColor,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (isUpdateFormInvalid || isPublishingUpdate) return@Button
                                        val canonicalNewVer = com.example.domain.update.AppVersionScheme.canonicalVersionLabel(newVersionStr)
                                        val nextVersionCode = maxOf(currentAppSettings.latestVersionCode, installedCode) + 1L
                                        onPublishAppUpdate(
                                            nextVersionCode,
                                            canonicalNewVer,
                                            cleanUrlTrim,
                                            releaseNotesStr.trim(),
                                            "",
                                            mandatoryUpdate
                                        )
                                    },
                                    enabled = !isUpdateFormInvalid && !isPublishingUpdate,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("admin_publish_update_button")
                                ) {
                                    if (isPublishingUpdate) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("প্রকাশ করা হচ্ছে...", color = Color.White, fontWeight = FontWeight.Bold)
                                    } else {
                                        Text("আপডেট প্রকাশ করুন", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                AdminSection.USERS -> {
                    var userQuery by remember { mutableStateOf("") }
                    var userPendingDelete by remember { mutableStateOf<UserProfile?>(null) }

                    userPendingDelete?.let { target ->
                        AlertDialog(
                            onDismissRequest = { userPendingDelete = null },
                            title = { Text("ব্যবহারকারী ডিলিট নিশ্চিতকরণ") },
                            text = {
                                Text("আপনি কি নিশ্চিতভাবে \"${target.name}\" (${target.email.ifBlank { target.leaderCode }})-এর একাউন্ট ও সকল তথ্য স্থায়ীভাবে ডিলিট করতে চান?")
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        onDeleteUser(target)
                                        userPendingDelete = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                                    modifier = Modifier.testTag("admin_confirm_delete_user_button")
                                ) {
                                    Text("ডিলিট করুন", color = Color.White)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { userPendingDelete = null }) {
                                    Text("বাতিল")
                                }
                            }
                        )
                    }

                    val filteredUsers = remember(allUsers, userQuery) {
                        val q = userQuery.trim()
                        if (q.isEmpty()) allUsers
                        else allUsers.filter { u ->
                            u.name.contains(q, ignoreCase = true) ||
                                u.email.contains(q, ignoreCase = true) ||
                                u.phone.contains(q, ignoreCase = true) ||
                                u.leaderCode.contains(q, ignoreCase = true) ||
                                u.designation.contains(q, ignoreCase = true)
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        FocusOutlinedTextField(
                            value = userQuery,
                            onValueChange = { userQuery = it },
                            label = { Text("নাম, ইমেইল, মোবাইল বা লিডার কোড দিয়ে খুঁজুন") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("admin_users_search_input")
                        )
                        if (filteredUsers.isEmpty()) {
                            BoxEmptyMessage("কোনো ব্যবহারকারী পাওয়া যায়নি")
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredUsers, key = { it.uid }) { user ->
                                    val isRootAdmin = user.email.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
                                    val isUserAdmin = isRootAdmin || user.uid in adminUids
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_user_card_${user.uid}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                ProfileAvatar(
                                                    photoUrl = user.photoUrl,
                                                    name = user.name,
                                                    size = 46.dp
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = user.name.ifBlank { "ব্যবহারকারী" },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (user.email.isNotBlank()) {
                                                        Text(
                                                            text = user.email,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Text(
                                                        text = buildString {
                                                            append(user.designation.ifBlank { "FA" })
                                                            if (user.phone.isNotBlank()) append(" • ${user.phone}")
                                                            append(" • কোড: ${BangladeshTime.toBengaliDigits(user.leaderCode)}")
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FocusIndigo
                                                    )
                                                }
                                                Column(
                                                    horizontalAlignment = Alignment.End,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = (if (user.isActive) FocusIncomeGreen else FocusOrange).copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = if (user.isActive) "সক্রিয়" else "অপেক্ষমাণ",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (user.isActive) FocusIncomeGreen else FocusOrange,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    if (isUserAdmin) {
                                                        Surface(
                                                            shape = RoundedCornerShape(50),
                                                            color = FocusPurple.copy(alpha = 0.14f),
                                                            modifier = Modifier.testTag("admin_user_badge_${user.uid}")
                                                        ) {
                                                            Text(
                                                                text = if (isRootAdmin) "মূল অ্যাডমিন" else "অ্যাডমিন",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = FocusPurple,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { onInspectUserDashboard(user) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("admin_user_dashboard_${user.uid}")
                                                ) {
                                                    Icon(Icons.Filled.Dashboard, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("ড্যাশবোর্ড দেখুন", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                if (!isRootAdmin) {
                                                    OutlinedButton(
                                                        onClick = { userPendingDelete = user },
                                                        shape = RoundedCornerShape(12.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("admin_user_delete_${user.uid}")
                                                    ) {
                                                        Icon(Icons.Filled.Delete, contentDescription = null, tint = FocusDangerRed, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("ডিলিট করুন", color = FocusDangerRed, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                }
                                            }
                                            if (!isRootAdmin) {
                                                OutlinedButton(
                                                    onClick = { onToggleUserAdmin(user, !isUserAdmin) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isUserAdmin) FocusOrange.copy(alpha = 0.6f) else FocusPurple.copy(alpha = 0.6f)
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("admin_user_toggle_admin_${user.uid}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = null,
                                                        tint = if (isUserAdmin) FocusOrange else FocusPurple,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (isUserAdmin) "অ্যাডমিন দায়িত্ব সরান" else "অ্যাডমিন হিসেবে যুক্ত করুন",
                                                        color = if (isUserAdmin) FocusOrange else FocusPurple,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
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

                AdminSection.LOGIC -> {
                    AdminLogicSection(
                        centralRules = centralRules,
                        appSettings = currentAppSettings,
                        hologramConfig = hologramConfig,
                        selectedLogic = selectedLogic,
                        onSelectLogic = { selectedLogic = it },
                        selectedCategory = selectedLogicCategory,
                        onSelectCategory = { selectedLogicCategory = it }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun AdminBookEditor(
    existing: SchoolBook?,
    onSave: (String, String, String, String, List<Map<String, Any>>) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var author by remember { mutableStateOf(existing?.author.orEmpty()) }
    var coverUrl by remember { mutableStateOf(existing?.coverUrl.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }

    val chapters = remember {
        mutableStateListOf<Pair<String, String>>().apply {
            existing?.chapters?.forEach {
                add(((it["title"] as? String).orEmpty()) to ((it["content"] as? String).orEmpty()))
            }
            if (isEmpty()) add("" to "")
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) coverUrl = uri.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "বইয়ের তথ্য",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FocusOutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("বইয়ের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FocusOutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("লেখকের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Text(if (coverUrl.isBlank()) " কভার ছবি নির্বাচন করুন" else " কভার ছবি নির্বাচিত হয়েছে")
                }
                FocusOutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("বইয়ের বিবরণ") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
            }
        }
        Text("অধ্যায় সমূহ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

        chapters.forEachIndexed { idx, (chTitle, chBody) ->
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("অধ্যায় ${BangladeshTime.toBengaliDigits((idx + 1).toString())}", fontWeight = FontWeight.Bold)
                        if (chapters.size > 1) {
                            IconButton(onClick = { chapters.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "অধ্যায় মুছুন", tint = FocusDangerRed)
                            }
                        }
                    }
                    FocusOutlinedTextField(
                        value = chTitle,
                        onValueChange = { chapters[idx] = it to chBody },
                        label = { Text("অধ্যায়ের শিরোনাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FocusOutlinedTextField(
                        value = chBody,
                        onValueChange = { chapters[idx] = chTitle to it },
                        label = { Text("অধ্যায়ের বিষয়বস্তু") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        OutlinedButton(onClick = { chapters.add("" to "") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(" আরো অধ্যায় যুক্ত করুন")
        }

        Button(
            onClick = {
                if (title.isNotBlank()) {
                    val mapped = chapters
                        .filter { it.first.isNotBlank() || it.second.isNotBlank() }
                        .mapIndexed { idx, pair ->
                            mapOf(
                                "index" to (idx + 1),
                                "title" to pair.first.ifBlank { "অধ্যায় ${BangladeshTime.toBengaliDigits((idx + 1).toString())}" },
                                "content" to pair.second
                            )
                        }
                    onSave(title, author, coverUrl, description, mapped)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("বই সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ClosedMonthReportDetailView(
    report: com.example.ui.viewmodel.ClosedMonthReportState
) {
    val entry = report.entry
    val sD = BangladeshTime.parseIsoDate(entry.startDateBdt)
    val eD = BangladeshTime.parseIsoDate(entry.endDateBdt)
    val monthTitle = if (sD != null && eD != null) {
        MonthlyReportCalculator.glilShortTitleBn(eD, sD)
    } else {
        entry.monthKey
    }

    if (report.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_closed_month_full_report")
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "$monthTitle — সম্পূর্ণ ব্যবসায়িক রিপোর্ট",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = FocusIndigo
                    )
                    Text(
                        text = "সময়কাল (BDT): ${BangladeshTime.formatDisplayDate(entry.startDateBdt)} — ${BangladeshTime.formatDisplayDate(entry.endDateBdt)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FocusIncomeGreen
                    )
                    if (!report.errorMessage.isNullOrBlank()) {
                        Text(
                            text = report.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = FocusOrange
                        )
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("টিমের সম্মিলিত সারসংক্ষেপ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClosedReportStatTile("নতুন প্রস্পেক্ট", BangladeshTime.toBengaliDigits(report.newProspects.toString()), FocusIndigo, Modifier.weight(1f))
                        ClosedReportStatTile("কল", BangladeshTime.toBengaliDigits(report.calls.toString()), FocusPurple, Modifier.weight(1f))
                        ClosedReportStatTile("প্ল্যান শো", BangladeshTime.toBengaliDigits(report.planShows.toString()), FocusCyan, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClosedReportStatTile("প্রপোজাল", BangladeshTime.toBengaliDigits(report.proposals.toString()), FocusOrange, Modifier.weight(1f))
                        ClosedReportStatTile("গ্রাহক", BangladeshTime.toBengaliDigits(report.customers.toString()), FocusIncomeGreen, Modifier.weight(1f))
                        ClosedReportStatTile("টিম মেম্বার", BangladeshTime.toBengaliDigits(report.teamMembers.toString()), FocusIndigo, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClosedReportStatTile("বই পড়া (মিনিট)", BangladeshTime.toBengaliDigits(report.readingMinutes.toString()), FocusPurple, Modifier.weight(1f))
                        ClosedReportStatTile("মোট আয়", BangladeshTime.formatBdCurrency(report.commissionBdt), FocusIncomeGreen, Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Text(
                text = "ব্যবহারকারীভিত্তিক পারফরম্যান্স (${BangladeshTime.toBengaliDigits(report.userRows.size.toString())} জন)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (report.userRows.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "এই মাসের মধ্যে কোনো ব্যবহারকারীর ডেটা পাওয়া যায়নি।",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(report.userRows, key = { it.user.uid }) { row ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${row.user.name.ifBlank { "ব্যবহারকারী" }} (${row.user.designation.ifBlank { "FA" }})",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = BangladeshTime.formatBdCurrency(row.metrics.commission),
                                fontWeight = FontWeight.Bold,
                                color = FocusIncomeGreen
                            )
                        }
                        Text(
                            text = "প্রস্পেক্ট: ${BangladeshTime.toBengaliDigits(row.newProspectsInCycle.toString())} • কল: ${BangladeshTime.toBengaliDigits(row.callsInCycle.toString())} • প্ল্যান শো: ${BangladeshTime.toBengaliDigits(row.planShowsInCycle.toString())} • প্রপোজাল: ${BangladeshTime.toBengaliDigits(row.proposalsInCycle.toString())}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "গ্রাহক: ${BangladeshTime.toBengaliDigits(row.metrics.customers.toString())} • টিম: ${BangladeshTime.toBengaliDigits(row.metrics.teamMembers.toString())} • বই: ${BangladeshTime.toBengaliDigits(row.readingMinutesInCycle.toString())} মিনিট",
                            style = MaterialTheme.typography.labelSmall,
                            color = FocusIndigo
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClosedReportStatTile(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.10f),
        border = BorderStroke(0.6.dp, tint.copy(alpha = 0.30f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
