package com.example.ui.screens

import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.example.data.remote.GwenGeminiTeacherService
import com.example.domain.gwen.GwenIqEvaluator
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GwenAdminChatMessage
import com.example.data.model.GwenAuditLog
import com.example.data.model.GwenDailyRun
import com.example.data.model.GwenFeedbackEntry
import com.example.data.model.GwenSystemState
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.GwenAvatarBadge
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple

private enum class AdminGwenSection {
    GRID,
    TOTAL_USERS_DATA,
    TRAINING_RULES,
    TEMPLATES_LIST,
    DIALOGUES_MANAGER,
    TEMPLATE_EDITOR,
    IQ_GROWTH,
    VERIFICATION_QUEUE,
    SUCCESS_RATE,
    USERS_1M_PLUS,
    DAILY_AUDIT_HISTORY,
    AUDIT_DETAIL,
    USER_LOGS_FEEDBACK,
    GEMINI_ADMIN_CHAT,
    SETTINGS_BACKUP_KEY,
    GEMINI_FILES
}

private data class DailyRunWithCumulativeIq(
    val run: GwenDailyRun,
    val cumulativeIq: Double
)

private data class AuditHistoryGroup(
    val key: String,
    val primary: GwenAuditLog,
    val items: List<GwenAuditLog>
)

/**
 * এডমিন অ্যাডভান্সড সেকশনের ডেডিকেটেড "গোয়েন" ড্যাশবোর্ড।
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminGwenDashboardScreen(
    gwenState: GwenSystemState,
    allUserAnalytics: List<GwenUserAnalytics>,
    templates: List<GwenTemplate>,
    dailyRuns: List<GwenDailyRun>,
    feedbackList: List<GwenFeedbackEntry>,
    auditLogs: List<GwenAuditLog>,
    adminChatMessages: List<GwenAdminChatMessage>,
    streamingChatText: String,
    isChatStreaming: Boolean,
    isTrainingRunning: Boolean,
    lastTrainingError: String?,
    savedBackupApiKey: String,
    gwenLiveThought: String = "",
    onImageClickAvatar: () -> Unit,
    onCardClickAvatar: () -> Unit,
    onNameClickAvatar: () -> Unit = {},
    onImageTapReactionAvatar: () -> Unit = {},
    onTriggerDailyTraining: () -> Unit,
    onVerifyTemplate: (templateId: String, verified: Boolean) -> Unit = { _, _ -> },
    onSaveTemplate: (GwenTemplate) -> Unit = {},
    onDeleteTemplate: (templateId: String) -> Unit = {},
    onSubmitFeedback: (targetUid: String, targetUserName: String, verdict: String, note: String, contextSummary: String) -> Unit,
    onSendAdminChatMessage: (String) -> Unit,
    onSaveBackupApiKey: (String) -> Unit,
    onClearBackupApiKey: () -> Unit,
    onBack: () -> Unit,
    chatError: String? = null,
    chatActions: List<GwenGeminiTeacherService.GwenAiAction> = emptyList(),
    pendingSensitiveAction: GwenGeminiTeacherService.GwenAiAction? = null,
    onSendAdminChatWithAttachment: ((String, GwenGeminiTeacherService.ChatAttachment?) -> Unit)? = null,
    onRetryLastChat: () -> Unit = {},
    onRunLocalFallbackChat: () -> Unit = {},
    onExecuteAiAction: (GwenGeminiTeacherService.GwenAiAction) -> Unit = {},
    onConfirmSensitiveAction: () -> Unit = {},
    onDismissSensitiveAction: () -> Unit = {},
    lexiconEntries: List<com.example.domain.gwen.GwenLexiconEntry> = emptyList(),
    managedFiles: List<com.example.domain.gwen.GwenManagedFile> = emptyList(),
    onSendAdminChatWithAttachments: ((String, List<GwenGeminiTeacherService.ChatAttachment>) -> Unit)? = null,
    onAddOrUpdateLexiconWord: (word: String, meaningBn: String, usageExampleBn: String, contextTag: String) -> Unit = { _, _, _, _ -> },
    onDeleteLexiconWord: (id: String) -> Unit = {},
    onSaveManagedFile: (fileName: String, content: String, actor: String, existingId: String?) -> Unit = { _, _, _, _ -> },
    onDeleteManagedFile: (fileId: String) -> Unit = {},
    tapPhrases: List<com.example.domain.gwen.GwenTapPhrase> = emptyList(),
    onTeachTapPhrasesWithGemini: (focusHint: String) -> Unit = {},
    onDeleteTapPhrase: (id: String) -> Unit = {},
    brainTrainingStatus: com.example.domain.gwen.GwenBrainTrainingStatus = com.example.domain.gwen.GwenBrainTrainingStatus(),
    onSendTrainingInstruction: (String) -> Unit = {},
    dailyQuotaSnapshot: com.example.domain.gwen.GwenDailyQuotaSnapshot = com.example.domain.gwen.GwenDailyQuotaSnapshot(),
    pointIqSnapshot: com.example.domain.gwen.GwenPointIqSnapshot = com.example.domain.gwen.GwenPointIqSnapshot(),
    verificationQueue: List<com.example.domain.gwen.GwenVerificationQueueItem> = emptyList(),
    lastDuplicatesRemoved: Int = 0,
    onSetDailyApiLimit: (Int) -> Unit = {},
    onSetAutoTrainingEnabled: (Boolean) -> Unit = {},
    onApproveVerificationItem: (String) -> Unit = {},
    onRejectVerificationItem: (String) -> Unit = {},
    onRunAutoDedupNow: () -> Unit = {},
    onClearAuditLogs: () -> Unit = {},
    onUpdateLexiconWord: (id: String, word: String, meaningBn: String, usageExampleBn: String, contextTag: String, role: String, mood: String, isApproved: Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetLexiconApproval: (id: String, approved: Boolean) -> Unit = { _, _ -> },
    centralDialogues: List<com.example.data.repository.GwenCentralBrainRepository.CentralDialogue> = emptyList(),
    onSaveCentralDialogue: (com.example.data.repository.GwenCentralBrainRepository.CentralDialogue) -> Unit = {},
    onDeleteCentralDialogue: (String) -> Unit = {},
    centralVerificationQueue: List<com.example.data.repository.GwenCentralBrainRepository.VerificationItem> = emptyList(),
    onApproveCentralVerificationItem: (com.example.data.repository.GwenCentralBrainRepository.VerificationItem, String) -> Unit = { _, _ -> },
    onRejectCentralVerificationItem: (com.example.data.repository.GwenCentralBrainRepository.VerificationItem, String) -> Unit = { _, _ -> },
    onUpdateCentralVerificationItem: (com.example.data.repository.GwenCentralBrainRepository.VerificationItem, String, String) -> Unit = { _, _, _ -> },
    onDeleteCentralVerificationItem: (String) -> Unit = {},
    userTelemetryRecords: List<com.example.data.repository.GwenCentralBrainRepository.UserTelemetryRecord> = emptyList(),
    localBrainDialogues: List<com.example.domain.gwen.GwenBrainDialogue> = emptyList(),
    onSaveLocalBrainDialogue: (com.example.domain.gwen.GwenBrainDialogue) -> Unit = {},
    onDeleteLocalBrainDialogue: (String) -> Unit = {},
    hologramConfig: com.example.data.repository.GwenCentralBrainRepository.HologramConfig =
        com.example.data.repository.GwenCentralBrainRepository.HologramConfig(),
    onSaveHologramConfig: (com.example.data.repository.GwenCentralBrainRepository.HologramConfig) -> Unit = {},
    onPreviewHologramConfig: (com.example.data.repository.GwenCentralBrainRepository.HologramConfig?) -> Unit = {},
    isUsingDefaultApiKey: Boolean = false
) {
    var activeSection by remember { mutableStateOf(AdminGwenSection.GRID) }
    var selectedFeedbackUser by remember { mutableStateOf<GwenUserAnalytics?>(null) }
    var editingTemplate by remember { mutableStateOf<GwenTemplate?>(null) }
    var selectedAuditGroup by remember { mutableStateOf<AuditHistoryGroup?>(null) }
    var selectedDialogueCategory by remember { mutableStateOf<DialogueCategory?>(null) }
    var groupDuplicateAuditLogs by remember { mutableStateOf(true) }
    var showIqRulesDialog by remember { mutableStateOf(false) }
    var iqDetailDialogTitle by remember { mutableStateOf<String?>(null) }
    var iqDetailDialogBody by remember { mutableStateOf("") }

    val reconciledMetrics = remember(allUserAnalytics) {
        GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(allUserAnalytics)
    }
    // Single Source of Truth: IQ সর্বদা pointIqSnapshot.iqScore (গ্লোবাল gwen_brain/meta-এর সাথে সিঙ্কড)
    val reconciledGwenState = remember(gwenState, pointIqSnapshot, reconciledMetrics) {
        gwenState.copy(
            iqScore = pointIqSnapshot.iqScore,
            successRatePct = if (pointIqSnapshot.sentNotificationsCount > 0L) {
                pointIqSnapshot.successRatePct
            } else if (reconciledMetrics.hasAnyData) {
                reconciledMetrics.avgSuccessPct
            } else {
                gwenState.successRatePct
            }
        )
    }

    fun handleBack() {
        when {
            activeSection == AdminGwenSection.TEMPLATE_EDITOR -> {
                editingTemplate = null
                activeSection = AdminGwenSection.TEMPLATES_LIST
            }
            activeSection == AdminGwenSection.DIALOGUES_MANAGER && selectedDialogueCategory != null -> {
                selectedDialogueCategory = null
            }
            activeSection == AdminGwenSection.TEMPLATES_LIST ||
                activeSection == AdminGwenSection.DIALOGUES_MANAGER -> {
                selectedDialogueCategory = null
                activeSection = AdminGwenSection.TRAINING_RULES
            }
            activeSection == AdminGwenSection.VERIFICATION_QUEUE -> {
                activeSection = AdminGwenSection.IQ_GROWTH
            }
            activeSection == AdminGwenSection.AUDIT_DETAIL -> {
                selectedAuditGroup = null
                activeSection = AdminGwenSection.DAILY_AUDIT_HISTORY
            }
            activeSection == AdminGwenSection.USER_LOGS_FEEDBACK && selectedFeedbackUser != null -> {
                selectedFeedbackUser = null
            }
            activeSection != AdminGwenSection.GRID -> {
                onPreviewHologramConfig(null)
                activeSection = AdminGwenSection.GRID
            }
            else -> {
                onPreviewHologramConfig(null)
                onBack()
            }
        }
    }

    BackHandler(onBack = ::handleBack)

    val topTitle = when (activeSection) {
        AdminGwenSection.GRID -> "গোয়েন ড্যাশবোর্ড"
        AdminGwenSection.TOTAL_USERS_DATA -> "মোট ব্যবহারকারী ও সংগৃহীত তথ্য"
        AdminGwenSection.TRAINING_RULES -> "প্রশিক্ষণ তথ্য"
        AdminGwenSection.TEMPLATES_LIST -> "টেমপ্লেট"
        AdminGwenSection.DIALOGUES_MANAGER -> selectedDialogueCategory?.titleBn ?: "সংলাপ সমূহ"
        AdminGwenSection.TEMPLATE_EDITOR -> "টেমপ্লেট সম্পাদনা"
        AdminGwenSection.IQ_GROWTH -> "বুদ্ধিমত্তা (আইকিউ)"
        AdminGwenSection.VERIFICATION_QUEUE -> "অ্যাডমিন অনুমোদন তালিকা"
        AdminGwenSection.SUCCESS_RATE -> "সফলতার হার"
        AdminGwenSection.USERS_1M_PLUS -> "১+ মাস বয়সী ব্যবহারকারী"
        AdminGwenSection.DAILY_AUDIT_HISTORY -> "গোয়েন এবং জেমিনির ইতিহাস"
        AdminGwenSection.AUDIT_DETAIL -> "ইতিহাসের বিস্তারিত"
        AdminGwenSection.USER_LOGS_FEEDBACK -> selectedFeedbackUser?.userName ?: "ব্যবহারকারী ও মতামত"
        AdminGwenSection.GEMINI_ADMIN_CHAT -> "জেমিনি (সরাসরি চ্যাট)"
        AdminGwenSection.SETTINGS_BACKUP_KEY -> "সেটিংস"
        AdminGwenSection.GEMINI_FILES -> "যৌথ ফাইল"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(topTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = ::handleBack, modifier = Modifier.testTag("admin_gwen_back")) {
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
            when (activeSection) {
                AdminGwenSection.GRID -> {
                    val successGridLabel = remember(reconciledMetrics, pointIqSnapshot) {
                        if (pointIqSnapshot.sentNotificationsCount > 0L) {
                            "${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", pointIqSnapshot.successRatePct))}%"
                        } else {
                            GwenAvatarProgressionPolicy.formatMetricPctOrNoDataBn(
                                reconciledMetrics.avgSuccessPct,
                                reconciledMetrics.hasAnyData
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GwenAvatarBadge(
                            gwenState = reconciledGwenState,
                            onImageClick = onImageClickAvatar,
                            onCardClick = onCardClickAvatar,
                            liveThoughtText = gwenLiveThought,
                            onNameClick = onNameClickAvatar,
                            onImageTapReaction = onImageTapReactionAvatar,
                            onImageTripleTapZoom = onImageClickAvatar
                        )

                        // পরিষ্কার ২×৩ আইকন-অনলি গ্রিড: কোনো লেখা নেই, স্পষ্ট বড় আইকন (contentDescription সহ)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GwenIconOnlyGridTile(
                                contentDesc = "IQ",
                                icon = Icons.Filled.Psychology,
                                tint = FocusCyan,
                                onClick = { activeSection = AdminGwenSection.IQ_GROWTH },
                                modifier = Modifier.weight(1f).testTag("gwen_grid_iq")
                            )
                            GwenIconOnlyGridTile(
                                contentDesc = "ট্রেনিং ডেটা",
                                icon = Icons.Filled.Policy,
                                tint = FocusPurple,
                                onClick = { activeSection = AdminGwenSection.TRAINING_RULES },
                                modifier = Modifier.weight(1f).testTag("gwen_grid_training_rules")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GwenIconOnlyGridTile(
                                contentDesc = "গোয়েন এবং জেমিনির ইতিহাস",
                                icon = Icons.Filled.History,
                                tint = FocusIndigo,
                                onClick = { activeSection = AdminGwenSection.DAILY_AUDIT_HISTORY },
                                modifier = Modifier.weight(1f).testTag("gwen_grid_audit_history")
                            )
                            GwenIconOnlyGridTile(
                                contentDesc = "সফলতার হার",
                                icon = Icons.Filled.BarChart,
                                tint = FocusIncomeGreen,
                                onClick = { activeSection = AdminGwenSection.SUCCESS_RATE },
                                modifier = Modifier.weight(1f).testTag("gwen_grid_success")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GwenIconOnlyGridTile(
                                contentDesc = "জেমিনি",
                                icon = Icons.Filled.Email,
                                tint = FocusIncomeGreen,
                                onClick = { activeSection = AdminGwenSection.GEMINI_ADMIN_CHAT },
                                modifier = Modifier.weight(1f).testTag("gwen_grid_gemini_chat")
                            )
                            GwenIconOnlyGridTile(
                                contentDesc = "সেটিং",
                                icon = Icons.Filled.Settings,
                                tint = FocusOrange,
                                onClick = { activeSection = AdminGwenSection.SETTINGS_BACKUP_KEY },
                                modifier = Modifier.weight(1f).testTag("gwen_grid_settings")
                            )
                        }
                    }
                }

                AdminGwenSection.TOTAL_USERS_DATA -> {
                    val totalNotifsSent = allUserAnalytics.sumOf { it.notifSentCount }
                    val totalReacted = allUserAnalytics.sumOf { it.notifReactedCount }
                    val maleCount = allUserAnalytics.count { it.gender.equals("MALE", true) }
                    val femaleCount = allUserAnalytics.count { it.gender.equals("FEMALE", true) }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            SummaryMetricCard(
                                title = "গ্লোবাল ডাটা সারাংশ",
                                rows = listOf(
                                    "মোট ট্র্যাকড ইউজার" to "${BangladeshTime.toBengaliDigits(allUserAnalytics.size.toString())} জন",
                                    "পুরুষ / নারী তথ্য যুক্ত" to "${BangladeshTime.toBengaliDigits(maleCount.toString())} / ${BangladeshTime.toBengaliDigits(femaleCount.toString())} জন",
                                    "মোট সংগৃহীত রেকর্ড" to BangladeshTime.toBengaliDigits(gwenState.totalCollectedRecords.toString()),
                                    "গোয়েন প্রেরিত নোটিফিকেশন" to BangladeshTime.toBengaliDigits(totalNotifsSent.toString()),
                                    "ব্যবহারকারীর সাড়া (রিঅ্যাকশন)" to BangladeshTime.toBengaliDigits(totalReacted.toString())
                                )
                            )
                        }
                        items(allUserAnalytics, key = { it.uid.ifBlank { it.docId } }) { u ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(u.userName.ifBlank { "অজ্ঞাত ইউজার" }, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "জয়েনিং: ${BangladeshTime.formatDisplayDate(u.joiningDateBdt.ifBlank { "--" })} • বয়স: ${BangladeshTime.toBengaliDigits(u.activeMonths.toString())} মাস",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "পরবর্তী লক্ষ্য: আয় ${BangladeshTime.formatBdCurrency(u.nextIncomeTarget.toDouble())} • টিম ${BangladeshTime.toBengaliDigits(u.nextTeamTarget.toString())} জন",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FocusIndigo
                                    )
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.TRAINING_RULES -> {
                    val dedupTemplates = remember(templates) {
                        com.example.domain.gwen.GwenLexiconAndFileStore.deduplicateTemplates(templates)
                    }
                    val totalUnifiedDialoguesCount = remember(centralDialogues, localBrainDialogues, tapPhrases) {
                        buildUnifiedAdminDialogues(centralDialogues, localBrainDialogues, tapPhrases).size
                    }
                    val activeError = brainTrainingStatus.lastError.ifBlank { lastTrainingError.orEmpty() }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // ডিকশনারি ও ৮০/২০ বাজেট ব্যানার বাদ দিয়ে পরিষ্কার ৩টি টাইল
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GwenGridButtonTile(
                                title = "টেমপ্লেট",
                                value = "${BangladeshTime.toBengaliDigits(dedupTemplates.size.toString())} টি",
                                icon = Icons.Filled.Policy,
                                tint = FocusPurple,
                                onClick = { activeSection = AdminGwenSection.TEMPLATES_LIST },
                                modifier = Modifier.weight(1f).testTag("gwen_open_templates_btn")
                            )
                            GwenGridButtonTile(
                                title = "ট্রেনিং করাও",
                                value = if (isTrainingRunning) "চলছে..." else "শুরু করুন",
                                icon = Icons.Filled.Psychology,
                                tint = FocusIncomeGreen,
                                onClick = { if (!isTrainingRunning) onTriggerDailyTraining() },
                                modifier = Modifier.weight(1f).testTag("gwen_train_now_tile")
                            )
                        }
                        GwenGridButtonTile(
                            title = "সংলাপ / ডায়ালগ",
                            value = "${BangladeshTime.toBengaliDigits(totalUnifiedDialoguesCount.toString())} টি",
                            icon = Icons.Filled.Email,
                            tint = FocusCyan,
                            onClick = { activeSection = AdminGwenSection.DIALOGUES_MANAGER },
                            modifier = Modifier.fillMaxWidth().testTag("gwen_open_dialogues_btn")
                        )
                        if (isTrainingRunning) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
                        }
                        if (activeError.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FocusDangerRed.copy(alpha = 0.10f),
                                border = BorderStroke(0.8.dp, FocusDangerRed.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = activeError,
                                    color = FocusDangerRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                AdminGwenSection.TEMPLATES_LIST -> {
                    var selectedFilter by remember { mutableStateOf("ALL") } // ALL, PENDING, APPROVED
                    var selectedTriggerCategory by remember { mutableStateOf("ALL") }
                    val dedupTemplates = remember(templates) {
                        com.example.domain.gwen.GwenLexiconAndFileStore.deduplicateTemplates(templates)
                            .sortedWith(
                                compareByDescending<GwenTemplate> { it.updatedAt?.toDate()?.time ?: 0L }
                                    .thenByDescending { it.createdDateBdt }
                                    .thenByDescending { it.id }
                            )
                    }
                    val approvedCount = remember(dedupTemplates) { dedupTemplates.count { it.isVerified } }
                    val pendingCount = remember(dedupTemplates) { dedupTemplates.count { !it.isVerified } }
                    val categoryTabs = remember {
                        listOf(
                            "ALL" to "সব বিভাগ",
                            "FOLLOWUP_DUE" to "ফলোআপ",
                            "CHECKIN_PUSH" to "চেক-ইন",
                            "PROSPECT_GAP" to "প্রস্পেক্ট",
                            "READING_REMINDER" to "বই পড়া",
                            "CELEBRATION" to "অভিনন্দন",
                            "DAILY_NUDGE" to "দৈনিক প্রেরণা",
                            "EASTER" to "বিশেষ সংলাপ"
                        )
                    }
                    val filteredTemplates = remember(dedupTemplates, selectedFilter, selectedTriggerCategory) {
                        dedupTemplates.filter { tpl ->
                            val statusOk = when (selectedFilter) {
                                "PENDING" -> !tpl.isVerified
                                "APPROVED" -> tpl.isVerified
                                else -> true
                            }
                            val catOk = selectedTriggerCategory == "ALL" ||
                                tpl.triggerType.equals(selectedTriggerCategory, ignoreCase = true) ||
                                (selectedTriggerCategory == "EASTER" && tpl.kind.equals("EASTER_EGG", ignoreCase = true))
                            statusOk && catOk
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedFilter == "ALL",
                                    onClick = { selectedFilter = "ALL" },
                                    label = { Text("সবগুলো (${BangladeshTime.toBengaliDigits(dedupTemplates.size.toString())})") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("tpl_filter_all")
                                )
                                FilterChip(
                                    selected = selectedFilter == "PENDING",
                                    onClick = { selectedFilter = "PENDING" },
                                    label = { Text("অনুমোদন বাকি (${BangladeshTime.toBengaliDigits(pendingCount.toString())})") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("tpl_filter_pending")
                                )
                                FilterChip(
                                    selected = selectedFilter == "APPROVED",
                                    onClick = { selectedFilter = "APPROVED" },
                                    label = { Text("অনুমোদিত (${BangladeshTime.toBengaliDigits(approvedCount.toString())})") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("tpl_filter_approved")
                                )
                            }
                        }
                        item {
                            Text("বিভাগ অনুযায়ী সাজানো:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                categoryTabs.forEach { (key, label) ->
                                    val cnt = if (key == "ALL") dedupTemplates.size else dedupTemplates.count {
                                        it.triggerType.equals(key, ignoreCase = true) ||
                                            (key == "EASTER" && it.kind.equals("EASTER_EGG", ignoreCase = true))
                                    }
                                    FilterChip(
                                        selected = selectedTriggerCategory == key,
                                        onClick = { selectedTriggerCategory = key },
                                        label = {
                                            Text("$label (${BangladeshTime.toBengaliDigits(cnt.toString())})", style = MaterialTheme.typography.labelSmall)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                        item {
                            Button(
                                onClick = {
                                    editingTemplate = GwenTemplate(
                                        id = "",
                                        kind = if (selectedTriggerCategory == "EASTER") "EASTER_EGG" else "NOTIFICATION",
                                        triggerType = if (selectedTriggerCategory == "ALL") "DAILY_NUDGE" else selectedTriggerCategory,
                                        targetGender = "ALL",
                                        minLevel = 1L,
                                        maxLevel = 4L,
                                        timeSlotBdt = "ANY",
                                        targetRoute = "home",
                                        mood = "ENCOURAGING",
                                        reasonBn = "",
                                        isActive = true,
                                        isVerified = false
                                    )
                                    activeSection = AdminGwenSection.TEMPLATE_EDITOR
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gwen_add_template_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("নতুন টেমপ্লেট যোগ করুন", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (filteredTemplates.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "এই বিভাগে এখনো কোনো টেমপ্লেট নেই।",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(filteredTemplates, key = { it.docId.ifBlank { it.id } }) { tpl ->
                                val tplId = tpl.id.ifBlank { tpl.docId }
                                val statusColor = if (tpl.isVerified) FocusIncomeGreen else FocusOrange
                                val statusText = if (tpl.isVerified) "অনুমোদিত" else "অনুমোদন বাকি"
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(0.7.dp, statusColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth().testTag("gwen_tpl_card_$tplId")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Surface(shape = RoundedCornerShape(50), color = statusColor.copy(alpha = 0.14f)) {
                                                    Text(
                                                        text = statusText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = statusColor,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Surface(shape = RoundedCornerShape(50), color = FocusIndigo.copy(alpha = 0.12f)) {
                                                    Text(
                                                        text = gwenSituationLabelBn(tpl.triggerType),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FocusIndigo,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Surface(shape = RoundedCornerShape(50), color = FocusPurple.copy(alpha = 0.12f)) {
                                                    Text(
                                                        text = gwenMoodLabelBn(tpl.mood),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FocusPurple,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(tpl.title, fontWeight = FontWeight.Bold)
                                            Text(tpl.body, style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                text = "ধরণ: ${gwenKindLabelBn(tpl.kind)} • সময়: ${gwenTimeSlotLabelBn(tpl.timeSlotBdt)} • পেজ: ${gwenRouteLabelBn(tpl.targetRoute)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (tpl.reasonBn.isNotBlank()) {
                                                Text(
                                                    text = "কারণ: ${tpl.reasonBn}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FocusCyan
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            IconButton(
                                                onClick = { onVerifyTemplate(tplId, !tpl.isVerified) },
                                                modifier = Modifier.testTag("gwen_tpl_verify_$tplId")
                                            ) {
                                                Icon(
                                                    imageVector = if (tpl.isVerified) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                                    contentDescription = if (tpl.isVerified) "অনুমোদন বাতিল" else "অনুমোদন দিন",
                                                    tint = if (tpl.isVerified) FocusIncomeGreen else FocusOrange,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    editingTemplate = tpl
                                                    activeSection = AdminGwenSection.TEMPLATE_EDITOR
                                                },
                                                modifier = Modifier.testTag("gwen_tpl_edit_$tplId")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = "সম্পাদনা", tint = FocusIndigo, modifier = Modifier.size(22.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.DIALOGUES_MANAGER -> {
                    val unifiedDialogues = remember(centralDialogues, localBrainDialogues, tapPhrases) {
                        buildUnifiedAdminDialogues(centralDialogues, localBrainDialogues, tapPhrases)
                    }
                    var editingItem by remember { mutableStateOf<UnifiedAdminDialogue?>(null) }
                    var dlgTextInput by remember { mutableStateOf("") }
                    var dlgMoodInput by remember { mutableStateOf("NORMAL") }
                    var dlgSituationsInput by remember { mutableStateOf(setOf("GENERAL")) }
                    var dlgTargetRouteInput by remember { mutableStateOf("") }
                    var dlgTimeSlotInput by remember { mutableStateOf("ANY") }
                    var dlgReasonInput by remember { mutableStateOf("") }
                    var dlgReusableInput by remember { mutableStateOf(true) }
                    var dlgKindInput by remember { mutableStateOf("SITUATIONAL") }
                    var showDlgEditor by remember { mutableStateOf(false) }

                    val currentCategory = selectedDialogueCategory
                    if (currentCategory == null) {
                        val categoryRows = remember {
                            DialogueCategory.entries.chunked(2)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    editingItem = null
                                    dlgTextInput = ""
                                    dlgMoodInput = "NORMAL"
                                    dlgSituationsInput = setOf("GENERAL")
                                    dlgTargetRouteInput = ""
                                    dlgTimeSlotInput = "ANY"
                                    dlgReasonInput = ""
                                    dlgReusableInput = false
                                    dlgKindInput = "SITUATIONAL"
                                    showDlgEditor = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FocusCyan),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_dialogue_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("নতুন সংলাপ যোগ করুন", color = Color.White, fontWeight = FontWeight.Bold)
                            }

                            categoryRows.forEach { rowCats ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowCats.forEach { cat ->
                                        val count = remember(unifiedDialogues, cat) {
                                            unifiedDialogues.count { cat.matches(it) }
                                        }
                                        GwenGridButtonTile(
                                            title = cat.titleBn,
                                            value = "${BangladeshTime.toBengaliDigits(count.toString())} টি",
                                            icon = cat.icon,
                                            tint = cat.tint,
                                            onClick = { selectedDialogueCategory = cat },
                                            modifier = Modifier.weight(1f).testTag("dlg_cat_${cat.name.lowercase()}")
                                        )
                                    }
                                    if (rowCats.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        val catDialogues = remember(unifiedDialogues, currentCategory) {
                            unifiedDialogues.filter { currentCategory.matches(it) }
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${currentCategory.titleBn}: ${BangladeshTime.toBengaliDigits(catDialogues.size.toString())} টি",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = currentCategory.tint
                                    )
                                    TextButton(onClick = { selectedDialogueCategory = null }) {
                                        Text("সব বিভাগ", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            item {
                                Button(
                                    onClick = {
                                        editingItem = null
                                        dlgTextInput = ""
                                        dlgMoodInput = currentCategory.defaultMood
                                        dlgSituationsInput = setOf(currentCategory.defaultSituation)
                                        dlgTargetRouteInput = ""
                                        dlgTimeSlotInput = "ANY"
                                        dlgReasonInput = ""
                                        dlgReusableInput = false
                                        dlgKindInput = if (currentCategory == DialogueCategory.TAP) "TAP" else "SITUATIONAL"
                                        showDlgEditor = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = currentCategory.tint),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_dialogue_btn")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White)
                                    Spacer(Modifier.width(6.dp))
                                    Text("এই বিভাগে নতুন সংলাপ", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                            items(catDialogues, key = { it.uniqueKey }) { item ->
                                val sourceLabel = when (item.source) {
                                    DialogueSource.CLOUD -> "ক্লাউড"
                                    DialogueSource.LOCAL_BRAIN -> "স্থানীয় সংরক্ষণাগার"
                                    DialogueSource.TAP_PHRASE -> "ট্যাপ বাক্য"
                                }
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "${gwenMoodLabelBn(item.mood)} • ${gwenKindLabelBn(item.kind)} • $sourceLabel",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FocusPurple,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (item.situations.isNotEmpty()) {
                                                Text(
                                                    text = "পরিস্থিতি: ${item.situations.joinToString(", ") { gwenSituationLabelBn(it) }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FocusIndigo
                                                )
                                            }
                                            Text(
                                                text = "সময়: ${gwenTimeSlotLabelBn(item.timeSlotBdt)}" +
                                                    if (item.targetRoute.isNotBlank()) " • পেজ: ${gwenRouteLabelBn(item.targetRoute)}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (item.reasonBn.isNotBlank()) {
                                                Text(
                                                    text = "কারণ: ${item.reasonBn}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FocusCyan
                                                )
                                            }
                                            Text(item.text, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        IconButton(onClick = {
                                            editingItem = item
                                            dlgTextInput = item.text
                                            dlgMoodInput = item.mood.uppercase().ifBlank { "NORMAL" }
                                            dlgSituationsInput = item.situations.ifEmpty { listOf("GENERAL") }.toSet()
                                            dlgTargetRouteInput = item.targetRoute
                                            dlgTimeSlotInput = item.timeSlotBdt.ifBlank { "ANY" }
                                            dlgReasonInput = item.reasonBn
                                            dlgReusableInput = item.reusable
                                            dlgKindInput = item.kind
                                            showDlgEditor = true
                                        }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "সম্পাদনা", tint = FocusIndigo, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = {
                                            when (item.source) {
                                                DialogueSource.CLOUD -> onDeleteCentralDialogue(item.rawId)
                                                DialogueSource.LOCAL_BRAIN -> onDeleteLocalBrainDialogue(item.rawId)
                                                DialogueSource.TAP_PHRASE -> onDeleteTapPhrase(item.rawId)
                                            }
                                        }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = FocusDangerRed, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                            if (catDialogues.isEmpty()) {
                                item {
                                    BoxEmptyMessage("এই বিভাগে এখনো কোনো সংলাপ নেই।")
                                }
                            }
                        }
                    }

                    if (showDlgEditor) {
                        val allSituations = remember {
                            listOf(
                                "GENERAL", "TAP_CURIOUS", "TAP_PLAYFUL", "TAP_ANNOYED", "TAP_SULKY",
                                "RETURN_AFTER_IDLE", "DRAG_DROP", "AUTO_DODGE",
                                "FOLLOWUP_DUE", "FOLLOWUP_DONE", "MORNING_NO_CHECKIN",
                                "CHECKIN_PUSH", "PROSPECT_GAP", "READING_REMINDER",
                                "CELEBRATION", "LONG_SILENCE", "TASK_COMPLETED"
                            )
                        }
                        val allMoods = remember {
                            listOf("NORMAL", "HAPPY", "PROUD", "ENCOURAGING", "PLAYFUL", "CURIOUS", "SERIOUS", "ANNOYED", "SULKY", "THINKING")
                        }
                        val allTimeSlots = remember {
                            listOf("ANY", "MORNING", "AFTERNOON", "EVENING", "NIGHT")
                        }
                        val allRoutes = remember {
                            listOf("home", "prospects", "add_prospect", "school", "challenge", "team", "personal_dashboard", "profile")
                        }
                        val allKinds = remember {
                            listOf("SITUATIONAL", "TAP", "NOTIFICATION", "EASTER_EGG")
                        }
                        val needsMinutes = "RETURN_AFTER_IDLE" in dlgSituationsInput
                        val needsFollowUpVars = dlgSituationsInput.any {
                            it in setOf("FOLLOWUP_DUE", "FOLLOWUP_DONE", "MORNING_NO_CHECKIN", "CHECKIN_PUSH", "PROSPECT_GAP")
                        }
                        AlertDialog(
                            onDismissRequest = { showDlgEditor = false },
                            title = { Text(if (editingItem == null) "নতুন সংলাপ" else "সংলাপ সম্পাদনা") },
                            text = {
                                Column(
                                    modifier = Modifier.verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FocusOutlinedTextField(
                                        value = dlgTextInput,
                                        onValueChange = { dlgTextInput = it },
                                        label = { Text("গোয়েন যা বলবে (মূল সংলাপ)") },
                                        minLines = 2,
                                        maxLines = 5,
                                        modifier = Modifier.fillMaxWidth().testTag("dialogue_text_input")
                                    )
                                    Text("পরিবর্তনশীল তথ্য যোগ করুন:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = false,
                                            onClick = { dlgTextInput = "$dlgTextInput {name}".trimStart() },
                                            label = { Text("+ নাম", style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        if (needsMinutes) {
                                            FilterChip(
                                                selected = false,
                                                onClick = { dlgTextInput = "$dlgTextInput {minutes}".trimStart() },
                                                label = { Text("+ মিনিট", style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                        if (needsFollowUpVars) {
                                            FilterChip(
                                                selected = false,
                                                onClick = { dlgTextInput = "$dlgTextInput {due}".trimStart() },
                                                label = { Text("+ বাকি ফলোআপ", style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                            FilterChip(
                                                selected = false,
                                                onClick = { dlgTextInput = "$dlgTextInput {added}".trimStart() },
                                                label = { Text("+ নতুন প্রস্পেক্ট", style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                    Text("ধরণ:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        allKinds.forEach { k ->
                                            FilterChip(
                                                selected = dlgKindInput.equals(k, ignoreCase = true),
                                                onClick = { dlgKindInput = k },
                                                label = { Text(gwenKindLabelBn(k), style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                    Text("মুড / ভাব নির্বাচন করুন:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        allMoods.forEach { m ->
                                            FilterChip(
                                                selected = dlgMoodInput.equals(m, ignoreCase = true),
                                                onClick = { dlgMoodInput = m },
                                                label = { Text(gwenMoodLabelBn(m), style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                    Text("পরিস্থিতি (একাধিক নির্বাচন করা যাবে):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        allSituations.forEach { sit ->
                                            val isSelected = sit in dlgSituationsInput
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    dlgSituationsInput = if (isSelected) {
                                                        (dlgSituationsInput - sit).ifEmpty { setOf("GENERAL") }
                                                    } else {
                                                        (dlgSituationsInput - "GENERAL") + sit
                                                    }
                                                },
                                                label = { Text(gwenSituationLabelBn(sit), style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                    Text("সময় (বাংলাদেশ সময়):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        allTimeSlots.forEach { ts ->
                                            FilterChip(
                                                selected = dlgTimeSlotInput.equals(ts, ignoreCase = true),
                                                onClick = { dlgTimeSlotInput = ts },
                                                label = { Text(gwenTimeSlotLabelBn(ts), style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                    Text("গন্তব্য পেজ (ঐচ্ছিক):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = dlgTargetRouteInput.isBlank(),
                                            onClick = { dlgTargetRouteInput = "" },
                                            label = { Text("কোনো পেজ নয়", style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        allRoutes.forEach { rt ->
                                            FilterChip(
                                                selected = dlgTargetRouteInput.equals(rt, ignoreCase = true),
                                                onClick = { dlgTargetRouteInput = rt },
                                                label = { Text(gwenRouteLabelBn(rt), style = MaterialTheme.typography.labelSmall) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                    FocusOutlinedTextField(
                                        value = dlgReasonInput,
                                        onValueChange = { dlgReasonInput = it },
                                        label = { Text("কারণ / কখন দেখাবে (নোট)") },
                                        minLines = 1,
                                        maxLines = 3,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("পুনরায় ব্যবহারযোগ্য", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Switch(checked = dlgReusableInput, onCheckedChange = { dlgReusableInput = it })
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val cleanText = dlgTextInput.trim()
                                        if (cleanText.isNotBlank()) {
                                            val sits = dlgSituationsInput.toList().ifEmpty { listOf("GENERAL") }
                                            val target = editingItem
                                            val kind = dlgKindInput.ifBlank {
                                                if (sits.any { it.startsWith("TAP_") }) "TAP" else "SITUATIONAL"
                                            }
                                            when (target?.source) {
                                                DialogueSource.LOCAL_BRAIN -> {
                                                    onSaveLocalBrainDialogue(
                                                        com.example.domain.gwen.GwenBrainDialogue(
                                                            id = target.rawId,
                                                            textBn = cleanText,
                                                            mood = dlgMoodInput,
                                                            situation = sits.first(),
                                                            allowedSituations = sits,
                                                            reusable = dlgReusableInput,
                                                            targetRoute = dlgTargetRouteInput.trim(),
                                                            timeSlotBdt = dlgTimeSlotInput.ifBlank { "ANY" },
                                                            reasonBn = dlgReasonInput.trim()
                                                        )
                                                    )
                                                }
                                                else -> {
                                                    onSaveCentralDialogue(
                                                        com.example.data.repository.GwenCentralBrainRepository.CentralDialogue(
                                                            id = if (target?.source == DialogueSource.CLOUD) target.rawId else "",
                                                            text = cleanText,
                                                            mood = dlgMoodInput,
                                                            allowedSituations = sits,
                                                            reusable = dlgReusableInput,
                                                            targetRoute = dlgTargetRouteInput.trim(),
                                                            kind = kind,
                                                            status = "approved",
                                                            createdBy = "ADMIN",
                                                            timeSlotBdt = dlgTimeSlotInput.ifBlank { "ANY" },
                                                            reasonBn = dlgReasonInput.trim()
                                                        )
                                                    )
                                                    if (target?.source == DialogueSource.TAP_PHRASE) {
                                                        onDeleteTapPhrase(target.rawId)
                                                    }
                                                }
                                            }
                                            showDlgEditor = false
                                        }
                                    },
                                    modifier = Modifier.testTag("dialogue_save_btn")
                                ) { Text("সংরক্ষণ") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDlgEditor = false }) { Text("বাতিল") }
                            }
                        )
                    }
                }

                AdminGwenSection.TEMPLATE_EDITOR -> {
                    val tpl = editingTemplate
                    if (tpl == null) {
                        BoxEmptyMessage("কোনো টেমপ্লেট নির্বাচিত নয়")
                    } else {
                        val tplKey = tpl.id.ifBlank { tpl.docId }.ifBlank { "new" }
                        var title by remember(tplKey) { mutableStateOf(tpl.title) }
                        var body by remember(tplKey) { mutableStateOf(tpl.body) }
                        var kind by remember(tplKey) { mutableStateOf(tpl.kind.ifBlank { "NOTIFICATION" }) }
                        var targetGender by remember(tplKey) { mutableStateOf(tpl.targetGender.ifBlank { "ALL" }) }
                        var triggerType by remember(tplKey) { mutableStateOf(tpl.triggerType.ifBlank { "DAILY_NUDGE" }) }
                        var mood by remember(tplKey) { mutableStateOf(tpl.mood.ifBlank { "NORMAL" }) }
                        var timeSlotBdt by remember(tplKey) { mutableStateOf(tpl.timeSlotBdt.ifBlank { "ANY" }) }
                        var targetRoute by remember(tplKey) { mutableStateOf(tpl.targetRoute.ifBlank { "home" }) }
                        var reasonBn by remember(tplKey) { mutableStateOf(tpl.reasonBn) }
                        var minLevel by remember(tplKey) { mutableIntStateOf(tpl.minLevel.toInt().coerceIn(1, 4)) }
                        var maxLevel by remember(tplKey) { mutableIntStateOf(tpl.maxLevel.toInt().coerceIn(minLevel, 4)) }
                        var isActive by remember(tplKey) { mutableStateOf(tpl.isActive) }
                        var isVerified by remember(tplKey) { mutableStateOf(tpl.isVerified) }
                        var showDeleteConfirm by remember(tplKey) { mutableStateOf(false) }

                        val existingId = tpl.id.ifBlank { tpl.docId }
                        val allTriggers = remember {
                            listOf("FOLLOWUP_DUE", "FOLLOWUP_DONE", "CHECKIN_PUSH", "MORNING_NO_CHECKIN", "PROSPECT_GAP", "READING_REMINDER", "CELEBRATION", "DAILY_NUDGE", "LONG_SILENCE", "EASTER")
                        }
                        val allMoods = remember {
                            listOf("NORMAL", "HAPPY", "PROUD", "ENCOURAGING", "PLAYFUL", "CURIOUS", "SERIOUS", "ANNOYED", "SULKY", "THINKING")
                        }
                        val allTimeSlots = remember {
                            listOf("ANY", "MORNING", "AFTERNOON", "EVENING", "NIGHT")
                        }
                        val allRoutes = remember {
                            listOf("home", "prospects", "add_prospect", "school", "challenge", "team", "personal_dashboard", "profile")
                        }

                        if (showDeleteConfirm && existingId.isNotBlank()) {
                            AlertDialog(
                                onDismissRequest = { showDeleteConfirm = false },
                                title = { Text("টেমপ্লেট মুছবেন?") },
                                text = { Text("আপনি কি নিশ্চিতভাবে \"${tpl.title}\" টেমপ্লেটটি মুছে ফেলতে চান?") },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showDeleteConfirm = false
                                            onDeleteTemplate(existingId)
                                            editingTemplate = null
                                            activeSection = AdminGwenSection.TEMPLATES_LIST
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                                        modifier = Modifier.testTag("gwen_tpl_delete_confirm_btn")
                                    ) {
                                        Text("মুছে ফেলুন", color = Color.White)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showDeleteConfirm = false }) { Text("বাতিল") }
                                }
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FocusOutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = { Text("শিরোনাম") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("gwen_tpl_editor_title")
                            )
                            FocusOutlinedTextField(
                                value = body,
                                onValueChange = { body = it },
                                label = { Text("মূল বার্তা / সংলাপের বিবরণ") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth().testTag("gwen_tpl_editor_body")
                            )
                            Text("ধরণ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("NOTIFICATION" to "নোটিফিকেশন", "EASTER_EGG" to "কার্ড সংলাপ").forEach { (k, lbl) ->
                                    FilterChip(
                                        selected = kind.equals(k, true),
                                        onClick = { kind = k },
                                        label = { Text(lbl) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Text("বিভাগ / পরিস্থিতি (ট্রিগার)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                allTriggers.forEach { tr ->
                                    FilterChip(
                                        selected = triggerType.equals(tr, true),
                                        onClick = { triggerType = tr },
                                        label = { Text(gwenSituationLabelBn(tr), style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Text("মুড / ভাব", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                allMoods.forEach { m ->
                                    FilterChip(
                                        selected = mood.equals(m, true),
                                        onClick = { mood = m },
                                        label = { Text(gwenMoodLabelBn(m), style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Text("সময় (বাংলাদেশ সময়)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                allTimeSlots.forEach { ts ->
                                    FilterChip(
                                        selected = timeSlotBdt.equals(ts, true),
                                        onClick = { timeSlotBdt = ts },
                                        label = { Text(gwenTimeSlotLabelBn(ts), style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            FocusOutlinedTextField(
                                value = timeSlotBdt,
                                onValueChange = { timeSlotBdt = it },
                                label = { Text("নির্দিষ্ট সময় লিখুন (ঐচ্ছিক, যেমন ০৯:০০)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("গন্তব্য পেজ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                allRoutes.forEach { rt ->
                                    FilterChip(
                                        selected = targetRoute.equals(rt, true),
                                        onClick = { targetRoute = rt },
                                        label = { Text(gwenRouteLabelBn(rt), style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            FocusOutlinedTextField(
                                value = reasonBn,
                                onValueChange = { reasonBn = it },
                                label = { Text("কারণ / কখন পাঠানো হবে (নোট)") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("টার্গেট লিঙ্গ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("ALL" to "সকল", "MALE" to "পুরুষ", "FEMALE" to "নারী").forEach { (g, lbl) ->
                                    FilterChip(
                                        selected = targetGender.equals(g, true),
                                        onClick = { targetGender = g },
                                        label = { Text(lbl) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Text(
                                "লেভেল সীমা (লেভেল ${BangladeshTime.toBengaliDigits(minLevel.toString())} – লেভেল ${BangladeshTime.toBengaliDigits(maxLevel.toString())})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        minLevel = if (minLevel >= 4) 1 else minLevel + 1
                                        if (maxLevel < minLevel) maxLevel = minLevel
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("ন্যূনতম: ${BangladeshTime.toBengaliDigits(minLevel.toString())}")
                                }
                                OutlinedButton(
                                    onClick = {
                                        maxLevel = if (maxLevel >= 4) minLevel else maxLevel + 1
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("সর্বোচ্চ: ${BangladeshTime.toBengaliDigits(maxLevel.toString())}")
                                }
                            }

                            Card(shape = RoundedCornerShape(14.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("টেমপ্লেট সক্রিয়", fontWeight = FontWeight.SemiBold)
                                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                                    }
                                    HorizontalDivider()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text("অ্যাডমিন অনুমোদিত", fontWeight = FontWeight.Bold, color = FocusIncomeGreen)
                                            Text(
                                                text = "চালু করলেই কেবল ব্যবহারকারীর কাছে এটি পাঠানো হবে।",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = isVerified,
                                            onCheckedChange = { isVerified = it },
                                            modifier = Modifier.testTag("gwen_tpl_editor_verified_switch")
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    val updated = tpl.copy(
                                        id = existingId,
                                        docId = existingId,
                                        title = title.trim(),
                                        body = body.trim(),
                                        kind = kind.trim().ifBlank { "NOTIFICATION" },
                                        targetGender = targetGender.trim().ifBlank { "ALL" },
                                        triggerType = triggerType.trim().ifBlank { "DAILY_NUDGE" },
                                        mood = mood.trim().ifBlank { "NORMAL" },
                                        timeSlotBdt = timeSlotBdt.trim().ifBlank { "ANY" },
                                        targetRoute = targetRoute.trim().ifBlank { "home" },
                                        reasonBn = reasonBn.trim(),
                                        minLevel = minLevel.toLong(),
                                        maxLevel = maxLevel.coerceAtLeast(minLevel).toLong(),
                                        isActive = isActive,
                                        isVerified = isVerified
                                    )
                                    onSaveTemplate(updated)
                                    editingTemplate = null
                                    activeSection = AdminGwenSection.TEMPLATES_LIST
                                },
                                enabled = title.isNotBlank() && body.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("gwen_tpl_editor_save_btn")
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("পরিবর্তন সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
                            }

                            if (existingId.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { showDeleteConfirm = true },
                                    border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("gwen_tpl_editor_delete_btn")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, tint = FocusDangerRed)
                                    Spacer(Modifier.width(6.dp))
                                    Text("টেমপ্লেট মুছে ফেলুন", color = FocusDangerRed, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.IQ_GROWTH -> {
                    val level = gwenState.level.toInt().coerceIn(1, 4)
                    val desc = GwenAvatarProgressionPolicy.descriptorForLevel(level)
                    val pendingTotal = verificationQueue.size + centralVerificationQueue.count { it.status == "pending" }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            GwenPointIqAndSuccessCard(
                                snapshot = pointIqSnapshot,
                                roleTitleBn = desc.roleTitleBn,
                                onShowRules = { showIqRulesDialog = true },
                                onMetricClick = { title, body ->
                                    iqDetailDialogTitle = title
                                    iqDetailDialogBody = body
                                }
                            )
                        }
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, FocusOrange.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { activeSection = AdminGwenSection.VERIFICATION_QUEUE }
                                    .testTag("open_admin_verification_btn")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("এডমিন ভেরিফিকেশন", fontWeight = FontWeight.Bold, color = FocusOrange)
                                        Text(
                                            text = "${BangladeshTime.toBengaliDigits(pendingTotal.toString())} টি বাক্য অনুমোদনের অপেক্ষায় (সম্পাদনা / মুছুন / অনুমোদন)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = FocusOrange)
                                }
                            }
                        }
                    }

                    if (showIqRulesDialog) {
                        AlertDialog(
                            onDismissRequest = { showIqRulesDialog = false },
                            title = { Text("IQ পয়েন্টের নিয়মাবলি") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("• নতুন বাক্য শেখা: +০.০৫", style = MaterialTheme.typography.bodySmall)
                                    Text("• নিজের বাক্য অনুমোদন: +০.১৫", style = MaterialTheme.typography.bodySmall)
                                    Text("• নিজের বাক্য বাতিল: -০.০৫", style = MaterialTheme.typography.bodySmall)
                                    Text("• নোটিফিকেশন সফল (সময়ের মধ্যে): +০.২০", style = MaterialTheme.typography.bodySmall)
                                    Text("• অতিরিক্ত সময়ে সফল (+১৫ মিনিট): +০.১০", style = MaterialTheme.typography.bodySmall)
                                    Text("• ইগনোর: -০.০২ | বন্ধ বা মিউট: -০.০২", style = MaterialTheme.typography.bodySmall)
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text(
                                        "বয়সসীমা: ≤১২ বছরে ১০০ • ১৩–১৫ বছরে ১৪০ • ১৬+ বছরে ১৬০",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showIqRulesDialog = false }) { Text("ঠিক আছে") }
                            }
                        )
                    }
                    iqDetailDialogTitle?.let { dTitle ->
                        AlertDialog(
                            onDismissRequest = { iqDetailDialogTitle = null },
                            title = { Text(dTitle) },
                            text = { Text(iqDetailDialogBody) },
                            confirmButton = {
                                TextButton(onClick = { iqDetailDialogTitle = null }) { Text("বন্ধ করুন") }
                            }
                        )
                    }
                }

                AdminGwenSection.VERIFICATION_QUEUE -> {
                    var editingItem by remember { mutableStateOf<com.example.data.repository.GwenCentralBrainRepository.VerificationItem?>(null) }
                    var editText by remember { mutableStateOf("") }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val pendingCentral = centralVerificationQueue.filter { it.status == "pending" }
                        items(pendingCentral, key = { "c_${it.id}" }) { item ->
                            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(0.8.dp, FocusOrange.copy(alpha = 0.45f))) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "ভাব: ${gwenMoodLabelBn(item.mood)} • উৎস: ${gwenSourceLabelBn(item.createdBy)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(onClick = {
                                            editingItem = item
                                            editText = item.text
                                        }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "সম্পাদনা", tint = FocusIndigo)
                                        }
                                        IconButton(onClick = { onDeleteCentralVerificationItem(item.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = FocusDangerRed)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        TextButton(onClick = { onRejectCentralVerificationItem(item, "") }) {
                                            Text("বাতিল (-০.০৫)", color = FocusDangerRed, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = { onApproveCentralVerificationItem(item, item.text) },
                                            colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen)
                                        ) {
                                            Text("অনুমোদন (+০.১৫)", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        items(verificationQueue, key = { "l_${it.id}" }) { item ->
                            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(0.8.dp, FocusCyan.copy(alpha = 0.4f))) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.textBn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "ভাব: ${gwenMoodLabelBn(item.mood)} • স্থানীয় খসড়া",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onRejectVerificationItem(item.id) },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) { Text("বাতিল (-০.০৫)", color = FocusDangerRed) }
                                        Button(
                                            onClick = { onApproveVerificationItem(item.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) { Text("অনুমোদন (+০.১৫)", color = Color.White) }
                                    }
                                }
                            }
                        }
                        if (pendingCentral.isEmpty() && verificationQueue.isEmpty()) {
                            item {
                                Text(
                                    text = "এই মুহূর্তে কোনো বাক্য অনুমোদনের অপেক্ষায় নেই।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    editingItem?.let { target ->
                        AlertDialog(
                            onDismissRequest = { editingItem = null },
                            title = { Text("বাক্য সম্পাদনা") },
                            text = {
                                FocusOutlinedTextField(
                                    value = editText,
                                    onValueChange = { editText = it },
                                    label = { Text("সংশোধিত বাক্য") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            confirmButton = {
                                Button(onClick = {
                                    if (editText.isNotBlank()) {
                                        onUpdateCentralVerificationItem(target, editText.trim(), target.mood)
                                        editingItem = null
                                    }
                                }) { Text("সংরক্ষণ") }
                            },
                            dismissButton = {
                                TextButton(onClick = { editingItem = null }) { Text("বাতিল") }
                            }
                        )
                    }
                }

                AdminGwenSection.SUCCESS_RATE -> {
                    val telemetryByUid = remember(userTelemetryRecords) {
                        userTelemetryRecords.associateBy { it.userId }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (allUserAnalytics.isEmpty() && userTelemetryRecords.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "তথ্য নেই / গণনাধীন — ব্যবহারকারীর প্রস্পেক্ট ও টেলিমেট্রি রেকর্ড তৈরি হলে এখানে প্রতিটি প্রোফাইল আলাদাভাবে দেখাবে।",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(allUserAnalytics.sortedByDescending { it.overallSuccessPct }, key = { it.uid.ifBlank { it.docId } }) { u ->
                                val userHasData = GwenAvatarProgressionPolicy.hasRealAnalyticsData(u)
                                val tel = telemetryByUid[u.uid]
                                val gwenImpactLabel = when {
                                    tel == null -> "টেলিমেট্রি সংগ্রহাধীন"
                                    tel.gwenFrictionDetected -> "বাধা/বিরক্তি তৈরি হচ্ছে (মিউট: ${BangladeshTime.toBengaliDigits(tel.notifDismissedOrMutedCount.toString())})"
                                    tel.gwenHelpScorePct >= 60.0 -> "গোয়েন ভালো সাহায্য করছে (${BangladeshTime.toBengaliDigits(tel.gwenHelpScorePct.toInt().toString())}%)"
                                    else -> "মাঝারি প্রভাব (${BangladeshTime.toBengaliDigits(tel.gwenHelpScorePct.toInt().toString())}%)"
                                }
                                val impactColor = when {
                                    tel?.gwenFrictionDetected == true -> FocusDangerRed
                                    (tel?.gwenHelpScorePct ?: 0.0) >= 60.0 -> FocusIncomeGreen
                                    else -> FocusOrange
                                }
                                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(u.userName.ifBlank { "ব্যবহারকারী" }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = GwenAvatarProgressionPolicy.formatMetricPctOrNoDataBn(u.overallSuccessPct, userHasData),
                                                color = if (userHasData) FocusIncomeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { if (userHasData) (u.overallSuccessPct / 100.0).toFloat().coerceIn(0f, 1f) else 0f },
                                            color = FocusIncomeGreen,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50))
                                        )
                                        Text(
                                            text = if (userHasData) {
                                                "ধারাবাহিকতা: ${BangladeshTime.toBengaliDigits(u.continuityScorePct.toInt().toString())}% • ফলোআপ: ${BangladeshTime.toBengaliDigits(u.followUpRatePct.toInt().toString())}% • বই: ${BangladeshTime.toBengaliDigits(u.readingConsistencyPct.toInt().toString())}%"
                                            } else "তথ্য নেই / গণনাধীন",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Surface(shape = RoundedCornerShape(8.dp), color = impactColor.copy(alpha = 0.12f)) {
                                            Text(
                                                text = gwenImpactLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = impactColor,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.USERS_1M_PLUS -> {
                    val over1m = remember(allUserAnalytics) {
                        GwenAvatarProgressionPolicy.filterUsersOverOneMonth(allUserAnalytics)
                    }
                    if (over1m.isEmpty()) {
                        BoxEmptyMessage("এখনো ১ মাস বা তার বেশি বয়সী কোনো ব্যবহারকারী পাওয়া যায়নি")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(over1m, key = { it.uid.ifBlank { it.docId } }) { u ->
                                val userHasData = GwenAvatarProgressionPolicy.hasRealAnalyticsData(u)
                                Card(shape = RoundedCornerShape(14.dp)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("${u.userName} (${BangladeshTime.toBengaliDigits(u.activeMonths.toString())}+ মাস)", fontWeight = FontWeight.Bold)
                                        Text(
                                            "সফলতা: ${GwenAvatarProgressionPolicy.formatMetricPctOrNoDataBn(u.overallSuccessPct, userHasData)} • ধারাবাহিকতা: ${GwenAvatarProgressionPolicy.formatMetricPctOrNoDataBn(u.continuityScorePct, userHasData)}"
                                        )
                                        if (u.gwenNote.isNotBlank()) {
                                            Text(u.gwenNote, style = MaterialTheme.typography.bodySmall, color = FocusIndigo)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.DAILY_AUDIT_HISTORY -> {
                    var showClearAuditDialog by remember { mutableStateOf(false) }
                    // শুধুমাত্র গোয়েন ও জেমিনির ইতিহাস — এডমিনের কোনো ইতিহাস কখনোই থাকবে না
                    val gwenAndGeminiLogs = remember(auditLogs) {
                        auditLogs.filter { it.actor.equals("GEMINI", true) || it.actor.equals("GWEN", true) }
                    }
                    var actorFilter by remember { mutableStateOf("ALL") } // ALL, GEMINI, GWEN
                    val filteredLogs = remember(gwenAndGeminiLogs, actorFilter) {
                        when (actorFilter) {
                            "GEMINI" -> gwenAndGeminiLogs.filter { it.actor.equals("GEMINI", ignoreCase = true) }
                            "GWEN" -> gwenAndGeminiLogs.filter { it.actor.equals("GWEN", ignoreCase = true) }
                            else -> gwenAndGeminiLogs
                        }
                    }
                    if (showClearAuditDialog) {
                        AlertDialog(
                            onDismissRequest = { showClearAuditDialog = false },
                            title = { Text("ইতিহাস ক্লিয়ার করবেন?", fontWeight = FontWeight.Bold) },
                            text = { Text("গোয়েন ও জেমিনির সম্পূর্ণ ইতিহাস স্থায়ীভাবে মুছে ০ (শূন্য) করা হবে। আপনি কি নিশ্চিত?") },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showClearAuditDialog = false
                                        onClearAuditLogs()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_clear_confirm_btn")
                                ) {
                                    Text("হ্যাঁ, ক্লিয়ার করুন", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                OutlinedButton(
                                    onClick = { showClearAuditDialog = false },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("বাতিল")
                                }
                            }
                        )
                    }
                    if (filteredLogs.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BoxEmptyMessage(
                                when (actorFilter) {
                                    "GEMINI" -> "জেমিনির কোনো ইতিহাস পাওয়া যায়নি।"
                                    "GWEN" -> "গোয়েনের কোনো ইতিহাস পাওয়া যায়নি।"
                                    else -> "গোয়েন ও জেমিনির ইতিহাস বর্তমানে শূন্য (০)।"
                                }
                            )
                            if (actorFilter != "ALL" && gwenAndGeminiLogs.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { actorFilter = "ALL" },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("সব দেখুন (${BangladeshTime.toBengaliDigits(gwenAndGeminiLogs.size.toString())})")
                                }
                            }
                            OutlinedButton(
                                onClick = { showClearAuditDialog = true },
                                enabled = gwenAndGeminiLogs.isNotEmpty(),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("audit_clear_history_btn")
                            ) {
                                Text("ইতিহাস ক্লিয়ার করুন (০)", color = if (gwenAndGeminiLogs.isNotEmpty()) FocusDangerRed else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        val displayGroups = remember(filteredLogs, groupDuplicateAuditLogs) {
                            if (!groupDuplicateAuditLogs) {
                                filteredLogs.mapIndexed { idx, log ->
                                    AuditHistoryGroup(
                                        key = "${log.docId.ifBlank { log.id }}_$idx",
                                        primary = log,
                                        items = listOf(log)
                                    )
                                }
                            } else {
                                filteredLogs
                                    .groupBy { log -> "${log.actor.uppercase()}|${log.what.trim()}|${log.dateBdt}" }
                                    .entries
                                    .map { (k, list) ->
                                        AuditHistoryGroup(
                                            key = k,
                                            primary = list.first(),
                                            items = list
                                        )
                                    }
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FocusIndigo.copy(alpha = 0.08f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "দেখানো হচ্ছে: ${BangladeshTime.toBengaliDigits(displayGroups.size.toString())} টি সারি (মোট: ${BangladeshTime.toBengaliDigits(filteredLogs.size.toString())}, গোয়েন+জেমিনি: ${BangladeshTime.toBengaliDigits(gwenAndGeminiLogs.size.toString())})।",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FocusIndigo,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = actorFilter == "ALL",
                                    onClick = { actorFilter = "ALL" },
                                    label = { Text("সব (${BangladeshTime.toBengaliDigits(gwenAndGeminiLogs.size.toString())})") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                                FilterChip(
                                    selected = actorFilter == "GEMINI",
                                    onClick = { actorFilter = "GEMINI" },
                                    label = { Text("জেমিনি") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                                FilterChip(
                                    selected = actorFilter == "GWEN",
                                    onClick = { actorFilter = "GWEN" },
                                    label = { Text("গোয়েন") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                                FilterChip(
                                    selected = groupDuplicateAuditLogs,
                                    onClick = { groupDuplicateAuditLogs = !groupDuplicateAuditLogs },
                                    label = { Text(if (groupDuplicateAuditLogs) "একত্রিত ✓" else "একত্রিত") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_filter_grouped")
                                )
                                OutlinedButton(
                                    onClick = { showClearAuditDialog = true },
                                    border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.65f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_clear_history_btn")
                                ) {
                                    Text("ইতিহাস ক্লিয়ার করুন", color = FocusDangerRed, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }

                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(displayGroups, key = { it.key }) { group ->
                                    val log = group.primary
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                selectedAuditGroup = group
                                                activeSection = AdminGwenSection.AUDIT_DETAIL
                                            }
                                            .testTag("audit_headline_card_${log.id.ifBlank { group.key }}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = log.what.ifBlank { "অডিট ইভেন্ট" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${BangladeshTime.formatDisplayDate(log.dateBdt)} • ${log.timeBdt}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (group.items.size > 1) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = FocusIndigo.copy(alpha = 0.14f),
                                                    modifier = Modifier.padding(start = 8.dp)
                                                ) {
                                                    Text(
                                                        text = "×${BangladeshTime.toBengaliDigits(group.items.size.toString())}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = FocusIndigo,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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

                AdminGwenSection.AUDIT_DETAIL -> {
                    val group = selectedAuditGroup
                    if (group == null) {
                        BoxEmptyMessage("কোনো অডিট লগ নির্বাচিত নয়")
                    } else {
                        val primary = group.primary
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                SummaryMetricCard(
                                    title = primary.what.ifBlank { "অডিট বিবরণ" },
                                    rows = listOfNotNull(
                                        "কার্যক্রম সম্পাদনকারী" to primary.actor,
                                        "তারিখ ও সময় (BDT)" to "${BangladeshTime.formatDisplayDate(primary.dateBdt)} • ${primary.timeBdt}",
                                        "একত্রিত সংখ্যা" to "${BangladeshTime.toBengaliDigits(group.items.size.toString())} বার",
                                        "সংখ্যা (Count)" to BangladeshTime.toBengaliDigits(primary.count.toString()),
                                        primary.targetUid.takeIf { it.isNotBlank() }?.let { "টার্গেট ইউজার ID" to it }
                                    )
                                )
                            }
                            item {
                                Card(shape = RoundedCornerShape(14.dp)) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("কারণ ও বিস্তারিত বিশ্লেষণ", fontWeight = FontWeight.Bold, color = FocusIndigo)
                                        Text(
                                            text = primary.why.ifBlank { "অতিরিক্ত বিবরণ সংরক্ষিত নেই।" },
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                            if (group.items.size > 1) {
                                item {
                                    Text("একই ধরনের সব রেকর্ডের সময়সূচি", fontWeight = FontWeight.Bold)
                                }
                                items(group.items, key = { it.docId.ifBlank { it.id } }) { entry ->
                                    Card(shape = RoundedCornerShape(12.dp)) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = "${BangladeshTime.formatDisplayDate(entry.dateBdt)} • ${entry.timeBdt}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = FocusPurple
                                            )
                                            if (entry.why.isNotBlank()) {
                                                Text(entry.why, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.USER_LOGS_FEEDBACK -> {
                    val activeUser = selectedFeedbackUser
                    if (activeUser == null) {
                        if (allUserAnalytics.isEmpty()) {
                            BoxEmptyMessage("কোনো ব্যবহারকারীর অ্যানালিটিক্স এখনো তৈরি হয়নি")
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(allUserAnalytics, key = { it.uid.ifBlank { it.docId } }) { u ->
                                    val userHasData = GwenAvatarProgressionPolicy.hasRealAnalyticsData(u)
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedFeedbackUser = u }
                                            .testTag("gwen_feedback_user_${u.uid}")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(u.userName.ifBlank { "অজ্ঞাত ইউজার" }, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = "নোটিফিকেশন: ${u.notifSentCount} • সাড়া: ${u.notifReactedCount} • সফলতা: ${GwenAvatarProgressionPolicy.formatMetricPctOrNoDataBn(u.overallSuccessPct, userHasData)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text("লগ দেখুন", color = FocusIndigo, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val userSpecificLogs = remember(auditLogs, activeUser.uid) {
                            auditLogs.filter { it.targetUid == activeUser.uid }
                        }
                        val userSpecificFeedback = remember(feedbackList, activeUser.uid) {
                            feedbackList.filter { it.targetUid == activeUser.uid }
                        }
                        val activeUserHasData = GwenAvatarProgressionPolicy.hasRealAnalyticsData(activeUser)
                        var feedbackNote by remember(activeUser.uid) { mutableStateOf("") }

                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                SummaryMetricCard(
                                    title = "${activeUser.userName}-এর গোয়েন বিশ্লেষণ",
                                    rows = listOf(
                                        "জেন্ডার" to when (activeUser.gender.uppercase()) {
                                            "MALE" -> "পুরুষ"
                                            "FEMALE" -> "নারী"
                                            else -> "অনির্দিষ্ট"
                                        },
                                        "ফলোআপ / বই / উপস্থিতি" to if (activeUserHasData) {
                                            "${activeUser.followUpRatePct.toInt()}% / ${activeUser.readingConsistencyPct.toInt()}% / ${activeUser.attendanceRatePct.toInt()}%"
                                        } else {
                                            "তথ্য নেই / গণনাধীন"
                                        },
                                        "স্ব-লক্ষ্য (আয় ও টিম)" to "${BangladeshTime.formatBdCurrency(activeUser.nextIncomeTarget.toDouble())} • ${activeUser.nextTeamTarget} জন",
                                        "গোয়েনের মন্তব্য" to activeUser.gwenNote.ifBlank { "পর্যবেক্ষণ চলছে" }
                                    )
                                )
                            }
                            item {
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("গোয়েনের কাজের ওপর এডমিন ফিডব্যাক", fontWeight = FontWeight.Bold)
                                        FocusOutlinedTextField(
                                            value = feedbackNote,
                                            onValueChange = { feedbackNote = it },
                                            label = { Text("মন্তব্য লিখুন (ঐচ্ছিক)") },
                                            minLines = 2,
                                            modifier = Modifier.fillMaxWidth().testTag("gwen_feedback_note_input")
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    onSubmitFeedback(
                                                        activeUser.uid,
                                                        activeUser.userName,
                                                        "CORRECT",
                                                        feedbackNote,
                                                        activeUser.gwenNote
                                                    )
                                                    feedbackNote = ""
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("gwen_feedback_correct_btn")
                                            ) {
                                                Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("সঠিক", color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    onSubmitFeedback(
                                                        activeUser.uid,
                                                        activeUser.userName,
                                                        "WRONG",
                                                        feedbackNote,
                                                        activeUser.gwenNote
                                                    )
                                                    feedbackNote = ""
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("gwen_feedback_wrong_btn")
                                            ) {
                                                Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("ভুল", color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                            if (userSpecificFeedback.isNotEmpty()) {
                                item {
                                    Text("পূর্ববর্তী এডমিন ফিডব্যাক", fontWeight = FontWeight.Bold)
                                }
                                items(userSpecificFeedback, key = { it.docId.ifBlank { it.id } }) { fb ->
                                    val isRight = fb.verdict.equals("CORRECT", true)
                                    Card(shape = RoundedCornerShape(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(if (isRight) "সঠিক মূল্যায়ন" else "ভুল মূল্যায়ন", fontWeight = FontWeight.Bold, color = if (isRight) FocusIncomeGreen else FocusDangerRed)
                                                if (fb.note.isNotBlank()) Text(fb.note, style = MaterialTheme.typography.bodySmall)
                                            }
                                            Text(fb.dateBdt, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            item {
                                Text("এই ব্যবহারকারীর বিস্তারিত অডিট লগ", fontWeight = FontWeight.Bold)
                            }
                            items(userSpecificLogs, key = { it.docId.ifBlank { it.id } }) { log ->
                                Card(shape = RoundedCornerShape(12.dp)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                        Text("${log.dateBdt} ${log.timeBdt} • ${log.actor}", style = MaterialTheme.typography.labelSmall, color = FocusPurple)
                                        Text(log.what, fontWeight = FontWeight.SemiBold)
                                        Text(log.why, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.GEMINI_ADMIN_CHAT -> {
                    val context = LocalContext.current
                    val clipboard = LocalClipboardManager.current
                    val focusManager = LocalFocusManager.current
                    val keyboardController = LocalSoftwareKeyboardController.current
                    var chatInput by remember { mutableStateOf("") }
                    var trainingInstructionMode by remember { mutableStateOf(false) }
                    var pendingAttachments by remember { mutableStateOf<List<GwenGeminiTeacherService.ChatAttachment>>(emptyList()) }
                    val listState = rememberLazyListState()

                    val filePicker = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.OpenMultipleDocuments()
                    ) { uris: List<Uri> ->
                        if (uris.isEmpty()) return@rememberLauncherForActivityResult
                        val remainingSlots = (GwenGeminiTeacherService.MAX_CHAT_ATTACHMENTS - pendingAttachments.size).coerceAtLeast(0)
                        if (remainingSlots <= 0) return@rememberLauncherForActivityResult
                        val loaded = mutableListOf<GwenGeminiTeacherService.ChatAttachment>()
                        uris.take(remainingSlots).forEach { uri ->
                            runCatching {
                                val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" }
                                val displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
                                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                                if (mime.startsWith("text/") || mime.contains("json") || mime.contains("csv") || mime.contains("xml")) {
                                    loaded.add(
                                        GwenGeminiTeacherService.ChatAttachment(
                                            fileName = displayName,
                                            mimeType = mime,
                                            textContent = bytes.toString(Charsets.UTF_8).take(10_000)
                                        )
                                    )
                                } else if (bytes.size <= 3 * 1024 * 1024) {
                                    loaded.add(
                                        GwenGeminiTeacherService.ChatAttachment(
                                            fileName = displayName,
                                            mimeType = mime,
                                            base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                        )
                                    )
                                }
                            }
                        }
                        if (loaded.isNotEmpty()) {
                            pendingAttachments = (pendingAttachments + loaded).take(GwenGeminiTeacherService.MAX_CHAT_ATTACHMENTS)
                        }
                    }

                    pendingSensitiveAction?.let { act ->
                        AlertDialog(
                            onDismissRequest = onDismissSensitiveAction,
                            title = { Text("গুরুত্বপূর্ণ অ্যাডমিন নিশ্চিতকরণ", fontWeight = FontWeight.Bold) },
                            text = {
                                Text(
                                    "আপনি কি নিশ্চিতভাবে '${act.labelBn}' কাজটি (${act.type}) অনুমোদন করতে চান? " +
                                        "এটি মূল নিয়ম বা ব্যবহারকারীর তথ্যে পরিবর্তন আনতে পারে।"
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = onConfirmSensitiveAction,
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed)
                                ) {
                                    Text("হ্যাঁ, অনুমোদন করি", color = Color.White)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = onDismissSensitiveAction) {
                                    Text("বাতিল")
                                }
                            }
                        )
                    }

                    var didInitialJumpToBottom by remember { mutableStateOf(false) }
                    LaunchedEffect(adminChatMessages.size, streamingChatText, chatError) {
                        val totalItems = adminChatMessages.size +
                            (if (isChatStreaming) 1 else 0) +
                            (if (!chatError.isNullOrBlank()) 1 else 0)
                        if (totalItems > 0) {
                            if (!didInitialJumpToBottom) {
                                listState.scrollToItem(totalItems - 1)
                                didInitialJumpToBottom = true
                            } else {
                                listState.animateScrollToItem(totalItems - 1)
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            color = if (savedBackupApiKey.isNotBlank()) FocusIndigo.copy(alpha = 0.08f) else FocusDangerRed.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (savedBackupApiKey.isNotBlank()) {
                                    if (isUsingDefaultApiKey) {
                                        "ডিফল্ট এপিআই কী যুক্ত আছে • দৈনিক স্বয়ংক্রিয় প্রশিক্ষণ চালু"
                                    } else {
                                        "সংরক্ষিত এপিআই কী যুক্ত আছে • দৈনিক স্বয়ংক্রিয় প্রশিক্ষণ চালু"
                                    }
                                } else {
                                    "এপিআই কী যুক্ত নেই — সেটিংস থেকে যুক্ত করুন"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (savedBackupApiKey.isNotBlank()) FocusIndigo else FocusDangerRed,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (adminChatMessages.isEmpty() && !isChatStreaming) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = FocusIndigo.copy(alpha = 0.08f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "এখানে সরাসরি জেমিনির সাথে গোয়েনের অগ্রগতি, ভুলত্রুটি ও কাজের কৌশল নিয়ে বাংলায় কথা বলতে পারবেন। ফাইল যুক্ত করতে '+' আইকনে চাপুন।",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }
                            items(adminChatMessages, key = { it.docId.ifBlank { it.id } }) { msg ->
                                val isAdminMsg = msg.sender.equals("ADMIN", ignoreCase = true)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isAdminMsg) Arrangement.End else Arrangement.Start
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isAdminMsg) FocusIndigo else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth(0.88f)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            SelectionContainer {
                                                Text(
                                                    text = msg.text,
                                                    color = if (isAdminMsg) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${if (isAdminMsg) "এডমিন" else "জেমিনি"} • ${msg.timeBdt}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isAdminMsg) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (!isAdminMsg) {
                                                    IconButton(
                                                        onClick = { clipboard.setText(AnnotatedString(msg.text)) },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .testTag("admin_gemini_copy_btn")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.ContentCopy,
                                                            contentDescription = "উত্তর কপি করুন",
                                                            tint = FocusIndigo,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (chatActions.isNotEmpty() && !isChatStreaming) {
                                item {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        chatActions.forEach { act ->
                                            OutlinedButton(
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    onExecuteAiAction(act)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (act.requiresAdminConfirmation) FocusDangerRed else FocusIndigo
                                                ),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(
                                                    text = act.labelBn,
                                                    color = if (act.requiresAdminConfirmation) FocusDangerRed else FocusIndigo,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (!chatError.isNullOrBlank() && !isChatStreaming) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = FocusDangerRed.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_gemini_chat_error_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "লোকাল Gemini ত্রুটি: $chatError",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = FocusDangerRed,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Button(
                                                    onClick = onRetryLastChat,
                                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_gemini_chat_retry_btn")
                                                ) {
                                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("আবার চেষ্টা করুন", color = Color.White)
                                                }
                                                OutlinedButton(
                                                    onClick = onRunLocalFallbackChat,
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_gemini_local_fallback_btn")
                                                ) {
                                                    Text("লোকাল বিশ্লেষকের উত্তর দেখুন")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (isChatStreaming) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth(0.86f)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = streamingChatText.ifBlank { "লোকাল Gemini API থেকে উত্তর আসছে..." },
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = trainingInstructionMode,
                                onClick = { trainingInstructionMode = !trainingInstructionMode },
                                label = {
                                    Text(
                                        if (trainingInstructionMode) "ট্রেনিং নির্দেশ মোড চালু" else "ট্রেনিং নির্দেশ (ব্রেইনে সেভ)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_gemini_training_mode_chip")
                            )
                            if (trainingInstructionMode) {
                                Text(
                                    text = "পাঠালেই গোয়েনের স্থানীয় সংরক্ষণাগারে যোগ হবে",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FocusIncomeGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (pendingAttachments.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "অস্থায়ী সংযুক্তি (${BangladeshTime.toBengaliDigits(pendingAttachments.size.toString())}/১০) — পাঠানোর পর অটো-ডিলিট হবে",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FocusIndigo,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    pendingAttachments.forEachIndexed { idx, att ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = FocusIndigo.copy(alpha = 0.12f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = att.fileName.take(18),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                                IconButton(
                                                    onClick = {
                                                        pendingAttachments = pendingAttachments.filterIndexed { i, _ -> i != idx }
                                                    },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Filled.Close, contentDescription = "ফাইল সরান", tint = FocusDangerRed, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    filePicker.launch(arrayOf("*/*"))
                                },
                                enabled = !trainingInstructionMode && pendingAttachments.size < GwenGeminiTeacherService.MAX_CHAT_ATTACHMENTS,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("admin_gemini_attach_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "সর্বোচ্চ ১০টি ফাইল যুক্ত করুন", tint = FocusIndigo)
                            }
                            FocusOutlinedTextField(
                                value = chatInput,
                                onValueChange = { chatInput = it },
                                label = {
                                    Text(
                                        if (trainingInstructionMode) "গোয়েনকে শেখানোর নির্দেশ লিখুন..." else "জেমিনিকে প্রশ্ন লিখুন..."
                                    )
                                },
                                maxLines = 15,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_gemini_chat_input")
                            )
                            IconButton(
                                onClick = {
                                    val msg = chatInput.trim()
                                    val atts = pendingAttachments
                                    if ((msg.isNotBlank() || atts.isNotEmpty()) && !isChatStreaming) {
                                        chatInput = ""
                                        pendingAttachments = emptyList()
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        if (trainingInstructionMode && msg.isNotBlank()) {
                                            onSendTrainingInstruction(msg)
                                        } else {
                                            when {
                                                onSendAdminChatWithAttachments != null ->
                                                    onSendAdminChatWithAttachments(msg, atts)
                                                onSendAdminChatWithAttachment != null ->
                                                    onSendAdminChatWithAttachment(msg, atts.firstOrNull())
                                                else -> onSendAdminChatMessage(msg)
                                            }
                                        }
                                    }
                                },
                                enabled = (chatInput.isNotBlank() || pendingAttachments.isNotEmpty()) && !isChatStreaming,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("admin_gemini_chat_send")
                            ) {
                                if (isChatStreaming) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "পাঠান", tint = FocusIndigo)
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.GEMINI_FILES -> {
                    var editingFileId by remember { mutableStateOf<String?>(null) }
                    var fileNameInput by remember { mutableStateOf("") }
                    var fileContentInput by remember { mutableStateOf("") }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("জেমিনি ও গোয়েন যৌথ ফাইল (প্যারালাল অ্যাক্সেস + অডিট লগ)", fontWeight = FontWeight.Bold, color = FocusIndigo)
                                    FocusOutlinedTextField(value = fileNameInput, onValueChange = { fileNameInput = it }, label = { Text("ফাইলের নাম") }, modifier = Modifier.fillMaxWidth())
                                    FocusOutlinedTextField(value = fileContentInput, onValueChange = { fileContentInput = it }, label = { Text("বিষয়বস্তু") }, maxLines = 15, modifier = Modifier.fillMaxWidth())
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (fileNameInput.isNotBlank()) {
                                                    onSaveManagedFile(fileNameInput, fileContentInput, "GEMINI", editingFileId)
                                                    editingFileId = null
                                                    fileNameInput = ""
                                                    fileContentInput = ""
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Text("জেমিনি সেভ", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (fileNameInput.isNotBlank()) {
                                                    onSaveManagedFile(fileNameInput, fileContentInput, "GWEN", editingFileId)
                                                    editingFileId = null
                                                    fileNameInput = ""
                                                    fileContentInput = ""
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Text("গোয়েন সেভ")
                                        }
                                    }
                                }
                            }
                        }
                        if (managedFiles.isEmpty()) {
                            item { BoxEmptyMessage("এখনো কোনো যৌথ ফাইল তৈরি হয়নি।") }
                        } else {
                            items(managedFiles, key = { it.id }) { f ->
                                Card(shape = RoundedCornerShape(12.dp)) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("${f.fileName} (v${f.version})", fontWeight = FontWeight.Bold)
                                            Text("শেষ সম্পাদনা: ${f.lastEditor} • ${f.updatedAtBdt}", style = MaterialTheme.typography.labelSmall, color = FocusIndigo)
                                            Text(f.content.take(120), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(
                                            onClick = {
                                                editingFileId = f.id
                                                fileNameInput = f.fileName
                                                fileContentInput = f.content
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "সম্পাদনা", tint = FocusIndigo)
                                        }
                                        IconButton(onClick = { onDeleteManagedFile(f.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Filled.Delete, contentDescription = "মুছুন", tint = FocusDangerRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminGwenSection.SETTINGS_BACKUP_KEY -> {
                    var backupKeyInput by remember(savedBackupApiKey) { mutableStateOf(savedBackupApiKey) }
                    var activeSettingsTab by remember { mutableStateOf("CUSTOM") } // QUOTA, KEY, CUSTOM
                    var draftHoloCfg by remember(hologramConfig) { mutableStateOf(hologramConfig.clamped()) }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = activeSettingsTab == "QUOTA",
                                onClick = { activeSettingsTab = "QUOTA" },
                                label = { Text("৮০/২০ কোটা") },
                                modifier = Modifier.weight(1f).testTag("api_tab_quota")
                            )
                            FilterChip(
                                selected = activeSettingsTab == "KEY",
                                onClick = { activeSettingsTab = "KEY" },
                                label = { Text("এপিআই কী") },
                                modifier = Modifier.weight(1f).testTag("api_tab_key")
                            )
                            FilterChip(
                                selected = activeSettingsTab == "CUSTOM",
                                onClick = { activeSettingsTab = "CUSTOM" },
                                label = { Text("কাস্টমাইজড") },
                                modifier = Modifier.weight(1f).testTag("api_tab_custom")
                            )
                        }

                        when (activeSettingsTab) {
                            "QUOTA" -> {
                                GwenDailyQuotaCard(
                                    quota = dailyQuotaSnapshot,
                                    onSaveLimit = onSetDailyApiLimit,
                                    onToggleAutoTraining = onSetAutoTrainingEnabled
                                )
                            }
                            "CUSTOM" -> {
                                // রিয়েল-টাইমে আসল হলোগ্রাম ওভারলে কাস্টমাইজ করুন — আলাদা কোনো ছবি নয়!
                                androidx.compose.runtime.LaunchedEffect(draftHoloCfg) {
                                    onPreviewHologramConfig(draftHoloCfg.clamped())
                                }
                                androidx.compose.runtime.DisposableEffect(Unit) {
                                    onPreviewHologramConfig(draftHoloCfg.clamped())
                                    onDispose {
                                        onPreviewHologramConfig(null)
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = FocusCyan.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, FocusCyan.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "স্লাইডার সরালেই স্ক্রিনের আসল হলোগ্রাম রিয়েল-টাইমে পরিবর্তিত হবে। 'সংরক্ষণ করুন' বাটনে চাপলেই কেবল সকল ব্যবহারকারীর জন্য প্রযোজ্য হবে।",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }

                                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "হলোগ্রাম গ্লোবাল কাস্টমাইজেশন (সব ব্যবহারকারীর জন্য)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusPurple
                                        )
                                        HoloSliderRow(
                                            label = "আলোর তীব্রতা",
                                            value = draftHoloCfg.lightIntensity,
                                            range = 0f..2f,
                                            onChange = { draftHoloCfg = draftHoloCfg.copy(lightIntensity = it) }
                                        )
                                        HoloSliderRow(
                                            label = "আলোর উচ্চতা",
                                            value = draftHoloCfg.lightHeight,
                                            range = 0.4f..1.4f,
                                            onChange = { draftHoloCfg = draftHoloCfg.copy(lightHeight = it) }
                                        )
                                        HoloSliderRow(
                                            label = "শুরুর মাথার চওড়া",
                                            value = draftHoloCfg.beamStartWidth,
                                            range = 0.4f..2f,
                                            onChange = { draftHoloCfg = draftHoloCfg.copy(beamStartWidth = it) }
                                        )
                                        HoloSliderRow(
                                            label = "শেষ মাথার চওড়া",
                                            value = draftHoloCfg.beamEndWidth,
                                            range = 0.4f..2f,
                                            onChange = { draftHoloCfg = draftHoloCfg.copy(beamEndWidth = it) }
                                        )
                                        HoloSliderRow(
                                            label = "আলোর ট্রান্সপারেন্সি",
                                            value = draftHoloCfg.lightTransparency,
                                            range = 0.1f..1f,
                                            onChange = { draftHoloCfg = draftHoloCfg.copy(lightTransparency = it) }
                                        )
                                        HoloSliderRow(
                                            label = "সার্কেলের সাইজ",
                                            value = draftHoloCfg.circleSize,
                                            range = 0.5f..2f,
                                            onChange = { draftHoloCfg = draftHoloCfg.copy(circleSize = it) }
                                        )
                                        HoloSliderRow(
                                            label = "গোয়েনের সাইজ",
                                            value = draftHoloCfg.gwenScale,
                                            range = 0.6f..1.8f,
                                            onChange = { draftHoloCfg = draftHoloCfg.copy(gwenScale = it) }
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    val def = com.example.data.repository.GwenCentralBrainRepository.HologramConfig()
                                                    draftHoloCfg = def
                                                    onPreviewHologramConfig(def)
                                                },
                                                modifier = Modifier.weight(1f).height(48.dp)
                                            ) {
                                                Text("রিসেট")
                                            }
                                            Button(
                                                onClick = { onSaveHologramConfig(draftHoloCfg.clamped()) },
                                                colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("holo_config_save_btn")
                                            ) {
                                                Text("সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.Lock, contentDescription = null, tint = FocusOrange)
                                            Text("সরাসরি জেমিনি এপিআই কী", fontWeight = FontWeight.Bold)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (savedBackupApiKey.isNotBlank()) FocusIncomeGreen.copy(alpha = 0.12f) else FocusOrange.copy(alpha = 0.14f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = when {
                                                    savedBackupApiKey.isNotBlank() && isUsingDefaultApiKey ->
                                                        "অবস্থা: ডিফল্ট (সিস্টেম) এপিআই কী সক্রিয় আছে। চাইলে নিচে নতুন কী দিয়ে পরিবর্তন করতে পারেন।"
                                                    savedBackupApiKey.isNotBlank() ->
                                                        "অবস্থা: আপনার সংরক্ষিত কাস্টম এপিআই কী সক্রিয় আছে।"
                                                    else ->
                                                        "অবস্থা: কোনো এপিআই কী সংরক্ষিত নেই। অনুগ্রহ করে নিচে আপনার কী লিখে সংরক্ষণ করুন।"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (savedBackupApiKey.isNotBlank()) FocusIncomeGreen else FocusOrange,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                        FocusOutlinedTextField(
                                            value = backupKeyInput,
                                            onValueChange = { backupKeyInput = it },
                                            label = { Text("জেমিনি এপিআই কী লিখুন") },
                                            visualTransformation = PasswordVisualTransformation(),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth().testTag("admin_gwen_backup_key_input")
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { onSaveBackupApiKey(backupKeyInput) },
                                                enabled = backupKeyInput.isNotBlank(),
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_gwen_save_key_btn")
                                            ) {
                                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("সংরক্ষণ")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    backupKeyInput = ""
                                                    onClearBackupApiKey()
                                                },
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_gwen_clear_key_btn")
                                            ) {
                                                Icon(Icons.Filled.Close, contentDescription = null, tint = FocusDangerRed, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("মুছুন", color = FocusDangerRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private enum class DialogueSource { CLOUD, LOCAL_BRAIN, TAP_PHRASE }

private enum class DialogueCategory(
    val titleBn: String,
    val icon: ImageVector,
    val tint: Color,
    val defaultSituation: String,
    val defaultMood: String,
    val situations: Set<String>
) {
    ALL(
        titleBn = "সব সংলাপ",
        icon = Icons.Filled.Email,
        tint = FocusCyan,
        defaultSituation = "GENERAL",
        defaultMood = "NORMAL",
        situations = emptySet()
    ),
    TAP(
        titleBn = "ট্যাপ প্রতিক্রিয়া",
        icon = Icons.Filled.Star,
        tint = FocusPurple,
        defaultSituation = "TAP_CURIOUS",
        defaultMood = "CURIOUS",
        situations = setOf("TAP_CURIOUS", "TAP_PLAYFUL", "TAP_ANNOYED", "TAP_SULKY")
    ),
    DRAG_DODGE(
        titleBn = "টানা ও সরে যাওয়া",
        icon = Icons.Filled.Refresh,
        tint = FocusOrange,
        defaultSituation = "DRAG_DROP",
        defaultMood = "PLAYFUL",
        situations = setOf("DRAG_DROP", "AUTO_DODGE")
    ),
    FOLLOWUP(
        titleBn = "ফলোআপ",
        icon = Icons.Filled.CheckCircle,
        tint = FocusIncomeGreen,
        defaultSituation = "FOLLOWUP_DUE",
        defaultMood = "ENCOURAGING",
        situations = setOf("FOLLOWUP_DUE", "FOLLOWUP_DONE")
    ),
    CHECKIN(
        titleBn = "চেক-ইন",
        icon = Icons.Filled.History,
        tint = FocusIndigo,
        defaultSituation = "CHECKIN_PUSH",
        defaultMood = "SERIOUS",
        situations = setOf("CHECKIN_PUSH", "MORNING_NO_CHECKIN")
    ),
    PROSPECT_READING(
        titleBn = "প্রস্পেক্ট ও পড়াশোনা",
        icon = Icons.Filled.Info,
        tint = FocusCyan,
        defaultSituation = "PROSPECT_GAP",
        defaultMood = "ENCOURAGING",
        situations = setOf("PROSPECT_GAP", "READING_REMINDER")
    ),
    CELEBRATION(
        titleBn = "উদযাপন ও উৎসাহ",
        icon = Icons.Filled.Star,
        tint = FocusIncomeGreen,
        defaultSituation = "CELEBRATION",
        defaultMood = "PROUD",
        situations = setOf("CELEBRATION", "TASK_COMPLETED")
    ),
    MORNING_IDLE(
        titleBn = "বিরতি ও নীরবতা",
        icon = Icons.Filled.History,
        tint = FocusOrange,
        defaultSituation = "RETURN_AFTER_IDLE",
        defaultMood = "CURIOUS",
        situations = setOf("RETURN_AFTER_IDLE", "LONG_SILENCE")
    ),
    GENERAL_TASK(
        titleBn = "সাধারণ ও অন্যান্য",
        icon = Icons.Filled.Policy,
        tint = FocusPurple,
        defaultSituation = "GENERAL",
        defaultMood = "NORMAL",
        situations = setOf("GENERAL")
    );

    fun matches(item: UnifiedAdminDialogue): Boolean {
        if (this == ALL) return true
        val normSits = item.situations.map { it.uppercase() }
        return if (this == GENERAL_TASK) {
            normSits.any { it in situations } ||
                normSits.none { s ->
                    s in TAP.situations || s in DRAG_DODGE.situations ||
                        s in FOLLOWUP.situations || s in CHECKIN.situations ||
                        s in PROSPECT_READING.situations || s in CELEBRATION.situations ||
                        s in MORNING_IDLE.situations
                }
        } else {
            normSits.any { it in situations }
        }
    }
}

private data class UnifiedAdminDialogue(
    val uniqueKey: String,
    val rawId: String,
    val source: DialogueSource,
    val text: String,
    val mood: String,
    val situations: List<String>,
    val reusable: Boolean,
    val targetRoute: String,
    val kind: String,
    val timeSlotBdt: String = "ANY",
    val reasonBn: String = "",
    val addedAtMs: Long = 0L
)

private fun buildUnifiedAdminDialogues(
    centralDialogues: List<com.example.data.repository.GwenCentralBrainRepository.CentralDialogue>,
    localBrainDialogues: List<com.example.domain.gwen.GwenBrainDialogue>,
    tapPhrases: List<com.example.domain.gwen.GwenTapPhrase>
): List<UnifiedAdminDialogue> {
    val seenNorm = mutableSetOf<String>()
    val result = mutableListOf<UnifiedAdminDialogue>()
    centralDialogues.forEach { d ->
        val norm = d.text.trim().lowercase()
        if (norm.isNotBlank() && seenNorm.add(norm)) {
            result += UnifiedAdminDialogue(
                uniqueKey = "cloud_${d.id}",
                rawId = d.id,
                source = DialogueSource.CLOUD,
                text = d.text,
                mood = d.mood.uppercase().ifBlank { "NORMAL" },
                situations = d.allowedSituations.ifEmpty { listOf("GENERAL") },
                reusable = d.reusable,
                targetRoute = d.targetRoute,
                kind = d.kind,
                timeSlotBdt = d.timeSlotBdt.ifBlank { "ANY" },
                reasonBn = d.reasonBn,
                addedAtMs = d.updatedAtMs
            )
        }
    }
    localBrainDialogues.forEach { d ->
        val norm = d.textBn.trim().lowercase()
        if (norm.isNotBlank() && seenNorm.add(norm)) {
            val fallbackDateMs = BangladeshTime.parseIsoDate(d.addedDateBdt)?.toEpochDay()?.times(86_400_000L) ?: 0L
            result += UnifiedAdminDialogue(
                uniqueKey = "brain_${d.id}",
                rawId = d.id,
                source = DialogueSource.LOCAL_BRAIN,
                text = d.textBn,
                mood = d.mood.uppercase().ifBlank { "NORMAL" },
                situations = d.allowedSituations.ifEmpty { listOf(d.situation.ifBlank { "GENERAL" }) },
                reusable = d.reusable,
                targetRoute = d.targetRoute,
                kind = "SITUATIONAL",
                timeSlotBdt = d.timeSlotBdt.ifBlank { "ANY" },
                reasonBn = d.reasonBn,
                addedAtMs = if (d.addedAtMs > 0L) d.addedAtMs else fallbackDateMs
            )
        }
    }
    tapPhrases.forEach { tp ->
        val norm = tp.textBn.trim().lowercase()
        if (norm.isNotBlank() && seenNorm.add(norm)) {
            val fallbackDateMs = BangladeshTime.parseIsoDate(tp.createdAtBdt.take(10))?.toEpochDay()?.times(86_400_000L) ?: 0L
            result += UnifiedAdminDialogue(
                uniqueKey = "tap_${tp.id}",
                rawId = tp.id,
                source = DialogueSource.TAP_PHRASE,
                text = tp.textBn,
                mood = tp.mood.uppercase().ifBlank { "NORMAL" },
                situations = listOf("TAP_CURIOUS"),
                reusable = true,
                targetRoute = tp.routeTag.takeIf { it != "all" }.orEmpty(),
                kind = "TAP",
                timeSlotBdt = "ANY",
                reasonBn = "",
                addedAtMs = fallbackDateMs
            )
        }
    }
    // সর্বশেষ যুক্ত করা সংলাপ সবার উপরে দেখাবে
    return result.sortedWith(
        compareByDescending<UnifiedAdminDialogue> { it.addedAtMs }
            .thenByDescending { it.rawId }
    )
}

private fun gwenMoodLabelBn(mood: String): String = when (mood.trim().uppercase()) {
    "NORMAL", "NEUTRAL" -> "স্বাভাবিক"
    "HAPPY", "JOY" -> "খুশি"
    "PROUD" -> "গর্বিত"
    "ENCOURAGING", "MOTIVATED" -> "উৎসাহী"
    "PLAYFUL" -> "রসিক"
    "CURIOUS" -> "কৌতূহলী"
    "SERIOUS" -> "গম্ভীর"
    "ANNOYED" -> "বিরক্ত"
    "SULKY", "SAD" -> "অভিমানী"
    "THINKING" -> "চিন্তাশীল"
    "CALM" -> "শান্ত"
    "ALERT" -> "সতর্ক"
    else -> if (mood.isBlank()) "স্বাভাবিক" else mood
}

private fun gwenSituationLabelBn(sit: String): String = when (sit.trim().uppercase()) {
    "GENERAL" -> "সাধারণ"
    "TAP_CURIOUS" -> "ট্যাপে কৌতূহল"
    "TAP_PLAYFUL" -> "ট্যাপে রসিকতা"
    "TAP_ANNOYED" -> "ট্যাপে বিরক্তি"
    "TAP_SULKY" -> "ট্যাপে অভিমান"
    "RETURN_AFTER_IDLE" -> "বিরতির পর ফিরে আসা"
    "DRAG_DROP" -> "টেনে সরানো"
    "AUTO_DODGE" -> "নিজে সরে যাওয়া"
    "FOLLOWUP_DUE" -> "ফলোআপ বাকি"
    "FOLLOWUP_DONE" -> "ফলোআপ সম্পন্ন"
    "MORNING_NO_CHECKIN" -> "সকালে চেক-ইন বাকি"
    "CHECKIN_PUSH" -> "চেক-ইন তাগিদ"
    "PROSPECT_GAP" -> "প্রস্পেক্ট বিরতি"
    "READING_REMINDER" -> "পড়াশোনার রিমাইন্ডার"
    "CELEBRATION" -> "উদযাপন"
    "DAILY_NUDGE" -> "দৈনিক পরামর্শ"
    "LONG_SILENCE" -> "দীর্ঘ নীরবতা"
    "TASK_COMPLETED" -> "কাজ সম্পন্ন"
    "EASTER", "EASTER_EGG" -> "বিশেষ কার্ড"
    else -> if (sit.isBlank()) "সাধারণ" else sit
}

private fun gwenRouteLabelBn(route: String): String = when (route.trim().lowercase()) {
    "home" -> "হোম"
    "prospects" -> "প্রস্পেক্ট তালিকা"
    "add_prospect" -> "নতুন প্রস্পেক্ট"
    "school" -> "লার্নিং স্কুল"
    "challenge" -> "চ্যালেঞ্জ"
    "team" -> "টিম"
    "personal_dashboard" -> "ব্যক্তিগত ড্যাশবোর্ড"
    "profile" -> "প্রোফাইল"
    "" -> "কোনো পেজ নয়"
    else -> route
}

private fun gwenTimeSlotLabelBn(slot: String): String = when (slot.trim().uppercase()) {
    "ANY", "" -> "যেকোনো সময়"
    "MORNING" -> "সকাল"
    "AFTERNOON" -> "দুপুর ও বিকেল"
    "EVENING" -> "সন্ধ্যা"
    "NIGHT" -> "রাত"
    else -> BangladeshTime.toBengaliDigits(slot.trim())
}

private fun gwenKindLabelBn(kind: String): String = when (kind.trim().uppercase()) {
    "SITUATIONAL" -> "পরিস্থিতিভিত্তিক"
    "TAP" -> "ট্যাপ সংলাপ"
    "NOTIFICATION" -> "নোটিফিকেশন"
    "EASTER_EGG" -> "কার্ড সংলাপ"
    else -> if (kind.isBlank()) "পরিস্থিতিভিত্তিক" else kind
}

private fun gwenSourceLabelBn(source: String): String = when (source.trim().uppercase()) {
    "ADMIN" -> "অ্যাডমিন"
    "GEMINI", "AI" -> "জেমিনি"
    "GWEN" -> "গোয়েন"
    "CLOUD" -> "অনলাইন"
    "LOCAL", "LOCAL_BRAIN" -> "স্থানীয়"
    "TAP_PHRASE" -> "ট্যাপ সংগ্রহ"
    "AUTO_TRAIN" -> "স্বয়ংক্রিয় প্রশিক্ষণ"
    "MANUAL_TRAIN" -> "ম্যানুয়াল প্রশিক্ষণ"
    else -> if (source.isBlank()) "গোয়েন" else source
}

@Composable
private fun GwenIconOnlyGridTile(
    contentDesc: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(0.8.dp, tint.copy(alpha = 0.40f)),
        modifier = modifier
            .height(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClickLabel = contentDesc, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tint.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDesc,
                    tint = tint,
                    modifier = Modifier.padding(14.dp).size(42.dp)
                )
            }
        }
    }
}

@Composable
private fun HoloSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val pct = BangladeshTime.toBengaliDigits((value * 100f).toInt().toString())
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text("$pct%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = FocusCyan)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { onChange(it.coerceIn(range.start, range.endInclusive)) },
            valueRange = range,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun GwenGridButtonTile(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(0.6.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier
            .height(132.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = tint.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tint,
                    modifier = Modifier.padding(7.dp).size(20.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    rows: List<Pair<String, String>>
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            HorizontalDivider()
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun GwenDailyQuotaCard(
    quota: com.example.domain.gwen.GwenDailyQuotaSnapshot,
    onSaveLimit: (Int) -> Unit,
    onToggleAutoTraining: (Boolean) -> Unit = {}
) {
    var limitText by remember(quota.dailyApiLimit) { mutableStateOf(quota.dailyApiLimit.toString()) }
    val progress = if (quota.dailyApiLimit > 0) {
        (quota.todayApiUsed.toFloat() / quota.dailyApiLimit.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, FocusPurple.copy(alpha = 0.40f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "গোয়েনের অটো-ট্রেনিং",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (quota.autoTrainingEnabled) FocusIncomeGreen else FocusDangerRed
                    )
                    Text(
                        text = if (quota.autoTrainingEnabled) {
                            "চালু — দিনে অন্তত ৩০ বার অটো-ট্রেনিং চলবে"
                        } else {
                            "বন্ধ — শুধু ম্যানুয়াল ট্রেনিং চলবে"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.Switch(
                    checked = quota.autoTrainingEnabled,
                    onCheckedChange = onToggleAutoTraining,
                    modifier = Modifier.testTag("admin_gwen_auto_train_switch")
                )
            }
            HorizontalDivider()
            Text(
                text = "৮০/২০ দৈনিক ব্যবহারের সীমা ও ব্যাচ লগ (বাংলাদেশ সময়)",
                fontWeight = FontWeight.Bold,
                color = FocusPurple
            )
            Text(
                text = "ব্যবহৃত: ${BangladeshTime.toBengaliDigits(quota.todayApiUsed.toString())} / স্বয়ংক্রিয় বরাদ্দ (৮০%): ${BangladeshTime.toBengaliDigits(quota.autoBudget.toString())} / মোট সীমা: ${BangladeshTime.toBengaliDigits(quota.dailyApiLimit.toString())}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(
                progress = { progress },
                color = if (quota.canRunAuto) FocusIncomeGreen else FocusOrange,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp))
            )
            Text(
                text = "২০% সংরক্ষিত (ম্যানুয়াল ও সরাসরি আলাপ): ${BangladeshTime.toBengaliDigits(quota.manualReserve.toString())} বার | আজ নতুন বাক্য যুক্ত হয়েছে: ${BangladeshTime.toBengaliDigits(quota.todayNewSentences.toString())}টি",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "শেষ স্বয়ংক্রিয় প্রশিক্ষণ (বাংলাদেশ সময়): ${quota.lastAutoTrainTimeBdt.ifBlank { "আজ এখনো চলেনি" }}",
                style = MaterialTheme.typography.labelSmall,
                color = FocusIndigo
            )
            if (quota.lastAutoTrainError.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FocusDangerRed.copy(alpha = 0.12f),
                    border = BorderStroke(0.8.dp, FocusDangerRed.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "স্বয়ংক্রিয় প্রশিক্ষণ নোট/ত্রুটি: ${quota.lastAutoTrainError}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusDangerRed,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FocusOutlinedTextField(
                    value = limitText,
                    onValueChange = { raw -> limitText = raw.filter { it.isDigit() }.take(3) },
                    label = { Text("দৈনিক ব্যবহারের সীমা (৫–৫০০)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("admin_gwen_daily_limit_input")
                )
                Button(
                    onClick = {
                        val parsed = limitText.toIntOrNull() ?: quota.dailyApiLimit
                        onSaveLimit(parsed)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusPurple),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_gwen_save_limit_btn")
                ) {
                    Text("সংরক্ষণ", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GwenPointIqAndSuccessCard(
    snapshot: com.example.domain.gwen.GwenPointIqSnapshot,
    roleTitleBn: String = "",
    onShowRules: () -> Unit = {},
    onMetricClick: (title: String, body: String) -> Unit = { _, _ -> }
) {
    val cap = snapshot.maxIqForAge.coerceAtLeast(1.0)
    val progress = (snapshot.iqScore / cap).toFloat().coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // হিরো IQ কার্ড (Single Source of Truth: 0.00–160.00)
        Card(
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, FocusCyan.copy(alpha = 0.5f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            colors = listOf(
                                FocusCyan.copy(alpha = 0.14f),
                                FocusIndigo.copy(alpha = 0.08f),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "বর্তমান রিয়েল আইকিউ (০.০০–১৬০.০০)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = FocusCyan
                        )
                        if (roleTitleBn.isNotBlank()) {
                            Text(
                                text = "পদবি: $roleTitleBn",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onShowRules,
                        modifier = Modifier.testTag("iq_rules_help_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "আইকিউ নিয়মাবলি",
                            tint = FocusIndigo
                        )
                    }
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = GwenAvatarProgressionPolicy.formatIqAdminDecimalBn(snapshot.iqScore),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "/ ${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.0f", cap))}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = FocusCyan,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
                )
            }
        }

        // ২-কলাম মেট্রিক (ক্লিকেবল): সফলতার হার ও মোট অর্জিত পয়েন্ট
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FocusIncomeGreen.copy(alpha = 0.10f)),
                border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.30f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onMetricClick(
                            "সফলতার হার",
                            "মোট পাঠানো নোটিফিকেশন: ${BangladeshTime.toBengaliDigits(snapshot.sentNotificationsCount.toString())}\nসফল কাজ: ${BangladeshTime.toBengaliDigits(snapshot.successfulNotificationsCount.toString())}\nঅতিরিক্ত সময়ে সফল: ${BangladeshTime.toBengaliDigits(snapshot.bufferSuccessCount.toString())}\nবন্ধ/মিউট: ${BangladeshTime.toBengaliDigits(snapshot.dismissedMuteCount.toString())}\nইগনোর: ${BangladeshTime.toBengaliDigits(snapshot.ignoredCount.toString())}"
                        )
                    }
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "সফলতার হার",
                        style = MaterialTheme.typography.labelMedium,
                        color = FocusIncomeGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", snapshot.successRatePct))}%",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${BangladeshTime.toBengaliDigits(snapshot.successfulNotificationsCount.toString())} ÷ ${BangladeshTime.toBengaliDigits(snapshot.sentNotificationsCount.toString())} সফল",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FocusPurple.copy(alpha = 0.10f)),
                border = BorderStroke(1.dp, FocusPurple.copy(alpha = 0.30f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onMetricClick(
                            "মোট অর্জিত পয়েন্ট",
                            "মোট পয়েন্ট: ${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.2f", snapshot.totalPoints))}\nসূত্র: আইকিউ = মোট পয়েন্ট × ০.১\nবর্তমান আইকিউ: ${GwenAvatarProgressionPolicy.formatIqAdminDecimalBn(snapshot.iqScore)}"
                        )
                    }
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "মোট অর্জিত পয়েন্ট",
                        style = MaterialTheme.typography.labelMedium,
                        color = FocusPurple,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.2f", snapshot.totalPoints)),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "সূত্র: পয়েন্ট × ০.১",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // শেখা বাক্য ও প্রতিক্রিয়া সংখ্যার ক্লিকেবল কার্ড
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("অর্জিত বাক্য ও প্রতিক্রিয়া", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GwenMiniStatTile(
                        "শেখা বাক্য",
                        BangladeshTime.toBengaliDigits(snapshot.sentencesLearnedCount.toString()),
                        FocusCyan,
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {
                            onMetricClick("শেখা বাক্য", "মোট শেখা বাক্য: ${BangladeshTime.toBengaliDigits(snapshot.sentencesLearnedCount.toString())}\nপ্রতি বাক্যে পয়েন্ট: +০.০৫")
                        }
                    )
                    GwenMiniStatTile(
                        "ইগনোর",
                        BangladeshTime.toBengaliDigits(snapshot.ignoredCount.toString()),
                        FocusDangerRed,
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {
                            onMetricClick("ইগনোর", "মোট ইগনোর: ${BangladeshTime.toBengaliDigits(snapshot.ignoredCount.toString())}\nপ্রতি ইগনোরে পয়েন্ট: -০.০২")
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GwenMiniStatTile(
                        "নিজের বাক্য অনুমোদিত",
                        BangladeshTime.toBengaliDigits(snapshot.selfApprovedCount.toString()),
                        FocusIncomeGreen,
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {
                            onMetricClick("নিজের বাক্য অনুমোদিত", "মোট অনুমোদিত: ${BangladeshTime.toBengaliDigits(snapshot.selfApprovedCount.toString())}\nপ্রতি অনুমোদনে পয়েন্ট: +০.১৫")
                        }
                    )
                    GwenMiniStatTile(
                        "নিজের বাক্য বাতিল",
                        BangladeshTime.toBengaliDigits(snapshot.selfRejectedCount.toString()),
                        FocusDangerRed,
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {
                            onMetricClick("নিজের বাক্য বাতিল", "মোট বাতিল: ${BangladeshTime.toBengaliDigits(snapshot.selfRejectedCount.toString())}\nপ্রতি বাতিলে পয়েন্ট: -০.০৫")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GwenMiniStatTile(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = tint)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun GwenIqRulesCard() {
    val rules = listOf(
        Triple("নতুন বাক্য শেখা", "+০.০৫", FocusIncomeGreen),
        Triple("নিজের বাক্য অ্যাডমিন অনুমোদন", "+০.১৫", FocusIncomeGreen),
        Triple("নিজের বাক্য বাতিল", "-০.০৫", FocusDangerRed),
        Triple("নোটিফিকেশন সফল (সময়ের মধ্যে)", "+০.২০", FocusCyan),
        Triple("অতিরিক্ত সময়ে সফল (+১৫ মিনিট)", "+০.১০", FocusIndigo),
        Triple("ইগনোর করলে", "-০.০২", FocusDangerRed),
        Triple("বারবার বন্ধ বা মিউট", "-০.০২", FocusDangerRed)
    )
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("আইকিউ পয়েন্টের নিয়মাবলি", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            rules.forEach { (title, delta, tint) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(50), color = tint.copy(alpha = 0.14f)) {
                        Text(
                            text = delta,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            Text(
                text = "বয়সসীমা: ≤১২ বছরে সর্বোচ্চ ১০০ • ১৩–১৫ বছরে সর্বোচ্চ ১৪০ • ১৬+ বছরে সর্বোচ্চ ১৬০",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GwenDictionaryWordCard(
    entry: com.example.domain.gwen.GwenLexiconEntry,
    onApproveToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = if (entry.isApproved) FocusIncomeGreen else FocusOrange
    val statusLabel = if (entry.isApproved) "অনুমোদিত" else "অপেক্ষমাণ"
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(entry.word, fontWeight = FontWeight.Bold, color = FocusPurple, style = MaterialTheme.typography.titleSmall)
                    Text(entry.meaningBn, style = MaterialTheme.typography.bodySmall)
                    if (entry.usageExampleBn.isNotBlank()) {
                        Text(
                            "উদাহরণ: ${entry.usageExampleBn}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("lex_edit_btn_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "শব্দ এডিট করুন",
                        tint = FocusIndigo,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("lex_delete_btn_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "শব্দ মুছুন",
                        tint = FocusDangerRed,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(shape = RoundedCornerShape(50), color = statusColor.copy(alpha = 0.14f)) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(50), color = FocusIndigo.copy(alpha = 0.10f)) {
                    Text(
                        text = entry.contextTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = FocusIndigo,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(50), color = FocusPurple.copy(alpha = 0.10f)) {
                    Text(
                        text = "ভূমিকা: ${entry.role}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FocusPurple,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(50), color = FocusCyan.copy(alpha = 0.12f)) {
                    Text(
                        text = "ভাব: ${gwenMoodLabelBn(entry.mood)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FocusCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onApproveToggle,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("lex_approve_btn_${entry.id}")
                ) {
                    Text(
                        text = if (entry.isApproved) "অপেক্ষমাণে সরান" else "অনুমোদন দিন",
                        color = if (entry.isApproved) FocusOrange else FocusIncomeGreen,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun GwenVerificationQueueCard(
    queue: List<com.example.domain.gwen.GwenVerificationQueueItem>,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, FocusOrange.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "যাচাইয়ের তালিকা (${BangladeshTime.toBengaliDigits(queue.size.toString())}টি অপেক্ষমাণ)",
                fontWeight = FontWeight.Bold,
                color = FocusOrange
            )
            if (queue.isEmpty()) {
                Text(
                    text = "গোয়েনের নিজের তৈরি কোনো বাক্য এই মুহূর্তে অনুমোদনের অপেক্ষায় নেই।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                queue.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(item.textBn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = "ভাব: ${gwenMoodLabelBn(item.mood)} • পরিস্থিতি: ${item.allowedSituations.joinToString(", ") { gwenSituationLabelBn(it) }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onApprove(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vq_approve_${item.id}")
                                ) {
                                    Text("অনুমোদন (+০.১৫)", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { onReject(item.id) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vq_reject_${item.id}")
                                ) {
                                    Text("বাতিল (-০.০৫)", color = FocusDangerRed, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun GwenLocalBrainStatusCard(
    status: com.example.domain.gwen.GwenBrainTrainingStatus,
    hasApiKey: Boolean,
    isTrainingRunning: Boolean,
    lastErrorFallback: String?,
    lastDuplicatesRemoved: Int = 0,
    onRunDedupNow: () -> Unit = {},
    onTrainNow: () -> Unit
) {
    val activeError = status.lastError.ifBlank { lastErrorFallback.orEmpty() }
    val counts = status.totalCounts
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (hasApiKey) FocusIndigo.copy(alpha = 0.35f) else FocusOrange.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "গোয়েনের স্থানীয় সংরক্ষণাগার ও অবস্থা",
                    fontWeight = FontWeight.Bold,
                    color = FocusIndigo,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasApiKey) FocusIncomeGreen.copy(alpha = 0.14f) else FocusOrange.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (hasApiKey) "সংযোগ প্রস্তুত" else "এপিআই কী নেই",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (hasApiKey) FocusIncomeGreen else FocusOrange,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "শেষ প্রশিক্ষণ: ${if (status.lastTrainingEpochMs > 0L) "${status.lastTrainingDateBdt} ${status.lastTrainingTimeBdt} (বাংলাদেশ সময়) • ${gwenSourceLabelBn(status.lastSource)}" else "এখনো চলেনি"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "স্বয়ংক্রিয় প্রশিক্ষণ: ${status.nextMidnightScheduleBdt.ifBlank { "প্রতি ৪৫ মিনিটে স্বয়ংক্রিয় (দৈনিক ৩০+ বার)" }}",
                style = MaterialTheme.typography.labelSmall,
                color = FocusPurple
            )
            HorizontalDivider()
            Text(
                text = "সর্বশেষ প্রশিক্ষণে নতুন যোগ — প্যাটার্ন: ${BangladeshTime.toBengaliDigits(status.lastAddedGrammarPatterns.toString())} • সংলাপ: ${BangladeshTime.toBengaliDigits(status.lastAddedDialogues.toString())} • নোটিফিকেশন: ${BangladeshTime.toBengaliDigits(status.lastAddedNotifications.toString())} • নিয়ম: ${BangladeshTime.toBengaliDigits(status.lastAddedBehaviorRules.toString())} • ডুপ্লিকেট বাদ: ${BangladeshTime.toBengaliDigits(maxOf(lastDuplicatesRemoved, status.lastDuplicatesRemoved).toString())}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            val savedTotalWithoutWords = counts.grammarPatternsCount + counts.dialoguesCount + counts.notificationsCount + counts.behaviorRulesCount
            Text(
                text = "মোট সংরক্ষিত তথ্য: প্যাটার্ন ${BangladeshTime.toBengaliDigits(counts.grammarPatternsCount.toString())} • সংলাপ ${BangladeshTime.toBengaliDigits(counts.dialoguesCount.toString())} • নোটিফিকেশন ${BangladeshTime.toBengaliDigits(counts.notificationsCount.toString())} • নিয়ম ${BangladeshTime.toBengaliDigits(counts.behaviorRulesCount.toString())} (মোট ${BangladeshTime.toBengaliDigits(savedTotalWithoutWords.toString())})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (activeError.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FocusDangerRed.copy(alpha = 0.12f),
                    border = BorderStroke(0.8.dp, FocusDangerRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "সর্বশেষ ত্রুটি: $activeError",
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusDangerRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            OutlinedButton(
                onClick = onRunDedupNow,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_gwen_dedup_now_btn")
            ) {
                Text("ডুপ্লিকেট ও ভাব-সংঘাত এখনই পরিষ্কার করুন", fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onTrainNow,
                enabled = !isTrainingRunning,
                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_gwen_manual_train_btn")
            ) {
                if (isTrainingRunning) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("গোয়েন প্রশিক্ষণ চলছে...", color = Color.White)
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("এখনই প্রশিক্ষণ শুরু করুন", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}


