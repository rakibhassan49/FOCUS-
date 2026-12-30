package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.NomineeEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.policy.DobInputHelper
import com.example.domain.prospect.ProspectFinancialAnalyzer
import com.example.domain.prospect.ProspectPriorityScorer
import com.example.domain.school.GuardianCatalog
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDatePickerField
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.NOMINEE_RELATION_OPTIONS
import com.example.ui.components.PriorityGradeBadgeButton
import com.example.ui.components.PriorityScorePopupDialog
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusStatusCustomer
import com.example.ui.theme.FocusStatusLead
import com.example.ui.theme.FocusStatusTeamMember
import com.example.ui.theme.FocusWarningAmber
import com.example.ui.viewmodel.FocusViewModel
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProspectDetailScreen(
    prospect: Prospect?,
    historyEvents: List<ProspectHistoryEvent>,
    onBack: () -> Unit,
    onCallRequested: (Prospect) -> Unit,
    onEditProspect: (Prospect) -> Unit,
    onUpdateStatusPipeline: (Prospect, String) -> Unit,
    onCompleteProposalWithDetails: (
        prospect: Prospect,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String
    ) -> Unit,
    onUpdateCoalescedFollowUp: (Prospect, String) -> Unit,
    onUpdateCoalescedReminder: (Prospect, Int, String) -> Unit,
    onAddComment: (Prospect, String) -> Unit,
    canDelete: Boolean = true,
    onDeleteProspect: (Prospect) -> Unit = {},
    onDeleteProspectWithChoice: ((Prospect, Boolean) -> Unit)? = null,
    onCompleteProposalWithTargetStatus: ((
        prospect: Prospect,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String,
        targetStatus: String
    ) -> Unit)? = null,
    onCompleteProposalWithNominees: ((
        prospect: Prospect,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nominees: List<NomineeEntry>,
        targetStatus: String
    ) -> Unit)? = null,
    onOpenAnalysis: (Prospect) -> Unit = {},
    onCallNumberRequested: ((Prospect, String) -> Unit)? = null,
    agentAge: Int = 0
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showAddCommentDialog by remember { mutableStateOf(false) }
    var showProposalCompleteDialog by remember { mutableStateOf(false) }
    var proposalTargetStatus by remember { mutableStateOf("PROPOSAL_COMPLETE") }
    var proposalRequireAllFields by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showPriorityPopup by remember { mutableStateOf(false) }
    var pendingDeleteProspect by remember { mutableStateOf<Prospect?>(null) }

    val deleteContactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val target = pendingDeleteProspect
        pendingDeleteProspect = null
        if (target != null) {
            val allGranted = results.values.all { it }
            val callback = onDeleteProspectWithChoice
            if (callback != null) {
                callback(target, allGranted)
            } else {
                onDeleteProspect(target)
            }
        }
    }

    if (prospect == null) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("প্রস্পেক্ট বিস্তারিত") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                        }
                    }
                )
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("তথ্য লোড হচ্ছে...")
            }
        }
        return
    }

    val reminderOptions = listOf(
        3 to "৩ দিন",
        7 to "৭ দিন",
        15 to "১৫ দিন",
        30 to "১ মাস",
        90 to "৩ মাস",
        180 to "৬ মাস"
    )
    val currentReminderLabel = reminderOptions.firstOrNull { it.first == prospect.reminderIntervalDays.toInt() }?.second ?: "৩ দিন"

    val statusColor = detailStatusColor(prospect.status)
    val nextStage = nextPipelineStatus(prospect.status)
    val sortedHistoryEvents = remember(historyEvents) {
        ProspectPipelinePolicy.sortHistoryNewestFirst(historyEvents)
    }

    // 10-Field Proposal Complete Popup Dialog (PROPOSAL_COMPLETE or gated conversion to CUSTOMER/TEAM_MEMBER)
    if (showProposalCompleteDialog) {
        ProposalCompleteDialog(
            prospect = prospect,
            targetStatus = proposalTargetStatus,
            requireAllFields = proposalRequireAllFields,
            onConfirm = { policyNo, holderName, policyName, premium, mode, term, holderDob, nominees ->
                showProposalCompleteDialog = false
                val target = proposalTargetStatus
                val firstNom = nominees.firstOrNull()
                val nomName = firstNom?.name.orEmpty()
                val nomRel = firstNom?.relation.orEmpty()
                val nomDob = firstNom?.dobBdt.orEmpty()
                val nomineeHandler = onCompleteProposalWithNominees
                if (nomineeHandler != null) {
                    nomineeHandler(
                        prospect,
                        policyNo,
                        holderName,
                        policyName,
                        premium,
                        mode,
                        term,
                        holderDob,
                        nominees,
                        target
                    )
                } else {
                    val targetHandler = onCompleteProposalWithTargetStatus
                    if (target != "PROPOSAL_COMPLETE" && targetHandler != null) {
                        targetHandler(
                            prospect,
                            policyNo,
                            holderName,
                            policyName,
                            premium,
                            mode,
                            term,
                            holderDob,
                            nomName,
                            nomRel,
                            nomDob,
                            target
                        )
                    } else {
                        onCompleteProposalWithDetails(
                            prospect,
                            policyNo,
                            holderName,
                            policyName,
                            premium,
                            mode,
                            term,
                            holderDob,
                            nomName,
                            nomRel,
                            nomDob
                        )
                        if (target != "PROPOSAL_COMPLETE") {
                            val updatedProspect = prospect.copy(
                                policyNumber = policyNo,
                                policyHolderName = holderName,
                                policyName = policyName,
                                policyPremium = premium,
                                premiumMode = mode,
                                policyTermYears = term.toLong(),
                                policyHolderDobBdt = holderDob,
                                nomineeName = nomName,
                                nomineeRelation = nomRel,
                                nomineeDobBdt = nomDob,
                                nominees = nominees.map { it.toMap() }
                            )
                            onUpdateStatusPipeline(updatedProspect, target)
                        }
                    }
                }
            },
            onDismiss = { showProposalCompleteDialog = false }
        )
    }

    if (showAddCommentDialog) {
        var newComment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCommentDialog = false },
            title = { Text("নতুন মন্তব্য যুক্ত করুন") },
            text = {
                FocusOutlinedTextField(
                    value = newComment,
                    onValueChange = { newComment = it },
                    label = { Text("মন্তব্য লিখুন") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newComment.isNotBlank()) {
                        onAddComment(prospect, newComment)
                        showAddCommentDialog = false
                    }
                }) { Text("যুক্ত করুন") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCommentDialog = false }) { Text("বাতিল") }
            }
        )
    }

    if (showDeleteConfirmDialog) {
        var deleteContactsToo by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("প্রস্পেক্ট মুছে ফেলবেন?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "আপনি কি \"${prospect.namePrimary}\" কে শুধু প্রস্পেক্ট তালিকা থেকে ডিলেট করতে চান, নাকি ফোনের কন্টাক্ট লিস্ট থেকেও ডিলেট করতে চান?"
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (!deleteContactsToo) FocusIndigo.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (!deleteContactsToo) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { deleteContactsToo = false }
                            .testTag("detail_delete_only_prospect_option")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = !deleteContactsToo,
                                onClick = { deleteContactsToo = false }
                            )
                            Text(
                                text = "শুধু প্রস্পেক্ট ডিলেট করুন",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (!deleteContactsToo) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (deleteContactsToo) FocusDangerRed.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (deleteContactsToo) FocusDangerRed else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { deleteContactsToo = true }
                            .testTag("detail_delete_with_contact_option")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = deleteContactsToo,
                                onClick = { deleteContactsToo = true }
                            )
                            Text(
                                text = "প্রস্পেক্ট ও কন্টাক্ট লিস্ট থেকেও ডিলেট করুন",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (deleteContactsToo) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        val choiceCallback = onDeleteProspectWithChoice
                        if (deleteContactsToo && !PhoneContactsSyncManager.hasContactsPermission(context)) {
                            pendingDeleteProspect = prospect
                            deleteContactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
                        } else if (choiceCallback != null) {
                            choiceCallback(prospect, deleteContactsToo)
                        } else {
                            onDeleteProspect(prospect)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("detail_delete_confirm_button")
                ) {
                    Text("ডিলেট করুন", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    modifier = Modifier.testTag("detail_delete_cancel_button")
                ) {
                    Text("বাতিল")
                }
            },
            modifier = Modifier.testTag("detail_delete_confirm_dialog")
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("প্রস্পেক্ট বিস্তারিত") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                },
                actions = {
                    val analysisReady = ProspectFinancialAnalyzer.hasAnalysisData(prospect)
                    FilledTonalButton(
                        onClick = { onOpenAnalysis(prospect) },
                        enabled = analysisReady,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .padding(end = 2.dp)
                            .testTag("detail_analysis_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Assessment,
                            contentDescription = "বিশ্লেষণ",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "বিশ্লেষণ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = { onEditProspect(prospect) },
                        modifier = Modifier.testTag("detail_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "তথ্য সম্পাদনা করুন",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = { showDeleteConfirmDialog = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "প্রস্পেক্ট ডিলেট করুন",
                                tint = FocusDangerRed
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Identity + Next-Status Action Button
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prospect.namePrimary,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (prospect.nameSecondary.isNotBlank()) {
                                Text(
                                    text = prospect.nameSecondary.trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        val priorityResult = remember(prospect, agentAge) {
                            ProspectPriorityScorer.scoreProspect(prospect, agentAge)
                        }
                        if (showPriorityPopup) {
                            PriorityScorePopupDialog(
                                prospectName = prospect.namePrimary,
                                scoreResult = priorityResult,
                                onDismiss = { showPriorityPopup = false }
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PriorityGradeBadgeButton(
                                scoreResult = priorityResult,
                                onClick = { showPriorityPopup = true },
                                badgeTestTag = "detail_importance_badge"
                            )

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.14f),
                                modifier = Modifier.testTag("detail_current_status_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Text(
                                        text = FocusViewModel.statusLabelBn(prospect.status),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Next-Status Step Button (LEAD -> PLAN_SHOWN -> PROPOSAL_COMPLETE -> CUSTOMER -> TEAM_MEMBER) + Occupation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (nextStage != null) {
                            val (nextCode, nextLabel) = nextStage
                            val nextBtnColor = detailStatusColor(nextCode)
                            Button(
                                onClick = {
                                    when {
                                        nextCode == "PROPOSAL_COMPLETE" -> {
                                            proposalTargetStatus = "PROPOSAL_COMPLETE"
                                            proposalRequireAllFields = false
                                            showProposalCompleteDialog = true
                                        }
                                        ProspectPipelinePolicy.isConversionStatus(nextCode) &&
                                            ProspectPipelinePolicy.missingProposalFields(prospect).isNotEmpty() -> {
                                            proposalTargetStatus = nextCode
                                            proposalRequireAllFields = true
                                            showProposalCompleteDialog = true
                                        }
                                        else -> {
                                            onUpdateStatusPipeline(prospect, nextCode)
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = nextBtnColor),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("detail_next_status_button")
                            ) {
                                Text(
                                    text = nextLabel,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "পরবর্তী ধাপ: $nextLabel",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = FocusStatusTeamMember.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, FocusStatusTeamMember.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("detail_pipeline_completed_badge")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = FocusStatusTeamMember,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "টিম মেম্বার সম্পন্ন",
                                        color = FocusStatusTeamMember,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (prospect.occupation.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FocusIndigo.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.25f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Work,
                                            contentDescription = "পেশা",
                                            tint = FocusIndigo,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = prospect.occupation,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (prospect.occupationDetail.isNotBlank()) {
                                        Text(
                                            text = prospect.occupationDetail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Follow-Up Date + Reminder Interval Dropdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FocusOutlinedDatePickerField(
                            label = "ফলোআপ তারিখ",
                            isoDate = prospect.followUpDateBdt,
                            onClick = {
                                val today = BangladeshTime.todayDate()
                                val init = BangladeshTime.parseIsoDate(prospect.followUpDateBdt) ?: today.plusDays(1)
                                val dialog = DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        val newIso = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                                        if (newIso != prospect.followUpDateBdt) {
                                            onUpdateCoalescedFollowUp(prospect, newIso)
                                        }
                                    },
                                    init.year,
                                    init.monthValue - 1,
                                    init.dayOfMonth
                                )
                                dialog.datePicker.minDate = BangladeshTime.nowEpochMs()
                                dialog.show()
                            },
                            modifier = Modifier.weight(1f),
                            fieldTestTag = "detail_followup_date_picker"
                        )

                        FocusOutlinedDropdownField(
                            label = "রিমাইন্ডার",
                            value = currentReminderLabel,
                            options = reminderOptions.map { it.second },
                            onOptionSelected = { label ->
                                val selectedDays = reminderOptions.firstOrNull { it.second == label }?.first
                                if (selectedDays != null && selectedDays != prospect.reminderIntervalDays.toInt()) {
                                    onUpdateCoalescedReminder(prospect, selectedDays, label)
                                }
                            },
                            fieldTestTag = "detail_reminder_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Phone Numbers
                    val phones = prospect.phones.ifEmpty { prospect.normalizedPhones }
                    if (phones.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("মোবাইল নাম্বার", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            phones.forEach { phone ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = BdPhoneUtils.formatDisplay(phone, displayBengali = true),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val directCall = onCallNumberRequested
                                            if (directCall != null) {
                                                directCall(prospect, phone)
                                            } else {
                                                onCallRequested(prospect)
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = "কল করুন", tint = FocusIncomeGreen, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("কল করুন", color = FocusIncomeGreen)
                                    }
                                }
                            }
                        }
                    }

                    // Highlighted Last Comment if present
                    if (prospect.lastComment.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FocusWarningAmber.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, FocusWarningAmber.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Comment,
                                    contentDescription = "সর্বশেষ মন্তব্য",
                                    tint = FocusWarningAmber,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "সর্বশেষ মন্তব্য",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FocusWarningAmber
                                    )
                                    Text(
                                        text = prospect.lastComment.trim(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic Additional Entered Details (General + All 10 Proposal/Policy/Nominee Fields)
            val infoRows = buildList {
                if (prospect.age > 0) add("বয়স" to "${BangladeshTime.toBengaliDigits(prospect.age.toString())} বছর")
                if (prospect.address.isNotBlank()) add("ঠিকানা" to prospect.address)
                if (prospect.visitType.isNotBlank()) {
                    val vt = if (prospect.visitType == "অন্যান্য" && prospect.visitTypeOther.isNotBlank()) {
                        "অন্যান্য (${prospect.visitTypeOther})"
                    } else prospect.visitType
                    add("পরিদর্শনের ধরন" to vt)
                }
                if (prospect.visitArea.isNotBlank()) add("পরিদর্শনের এলাকা" to prospect.visitArea)
                if (prospect.meetingPlace.isNotBlank()) add("সাক্ষাতের স্থান" to prospect.meetingPlace)

                // Policy & Nominee Details
                if (prospect.policyNumber.isNotBlank()) add("পলিসি নাম্বার" to prospect.policyNumber)
                if (prospect.policyHolderName.isNotBlank()) add("পলিসি হোল্ডার নাম" to prospect.policyHolderName)
                if (prospect.policyName.isNotBlank()) add("পলিসির নাম" to prospect.policyName)
                if (prospect.policyPremium > 0.0) add("প্রিমিয়ামের পরিমাণ" to BangladeshTime.formatBdCurrency(prospect.policyPremium))
                if (prospect.premiumMode.isNotBlank()) add("প্রিমিয়ামের ধরণ" to prospect.premiumMode)
                if (prospect.policyTermYears > 0) add("পলিসি মেয়াদ" to "${BangladeshTime.toBengaliDigits(prospect.policyTermYears.toString())} বছর")
                if (prospect.policyHolderDobBdt.isNotBlank()) add("পলিসি হোল্ডারের জন্ম তারিখ" to BangladeshTime.formatDisplayDate(prospect.policyHolderDobBdt))
                val parsedNominees = prospect.parsedNominees()
                if (parsedNominees.size <= 1) {
                    val nom = parsedNominees.firstOrNull()
                    val nName = nom?.name?.ifBlank { prospect.nomineeName } ?: prospect.nomineeName
                    val nRel = nom?.relation?.ifBlank { prospect.nomineeRelation } ?: prospect.nomineeRelation
                    val nDob = nom?.dobBdt?.ifBlank { prospect.nomineeDobBdt } ?: prospect.nomineeDobBdt
                    if (nName.isNotBlank()) add("নমিনির নাম" to nName)
                    if (nRel.isNotBlank()) add("নমিনির সাথে সম্পর্ক" to nRel)
                    if (nDob.isNotBlank()) add("নমিনির জন্ম তারিখ" to BangladeshTime.formatDisplayDate(nDob))
                    if (nom != null && nom.sharePercent > 0 && nName.isNotBlank()) {
                        add("নমিনির প্রাপ্য অংশ" to "${BangladeshTime.toBengaliDigits(nom.sharePercent.toString())}%")
                    }
                } else {
                    parsedNominees.forEachIndexed { index, nom ->
                        val label = "নমিনি ${BangladeshTime.toBengaliDigits((index + 1).toString())}"
                        val parts = buildList {
                            if (nom.name.isNotBlank()) add(nom.name)
                            if (nom.relation.isNotBlank()) add("সম্পর্ক: ${nom.relation}")
                            if (nom.dobBdt.isNotBlank()) add("জন্ম: ${BangladeshTime.formatDisplayDate(nom.dobBdt)}")
                            add("অংশ: ${BangladeshTime.toBengaliDigits(nom.sharePercent.toString())}%")
                        }
                        add(label to parts.joinToString(" • "))
                    }
                }
                if (prospect.commissionEarned > 0.0) add("অর্জিত কমিশন" to BangladeshTime.formatBdCurrency(prospect.commissionEarned))

                if (prospect.lastCallAtBdt.isNotBlank()) add("সর্বশেষ কল" to prospect.lastCallAtBdt)
            }

            if (infoRows.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("বিস্তারিত তথ্য", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        infoRows.forEachIndexed { idx, (label, value) ->
                            Column {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                            if (idx < infoRows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }
                }
            }

            // History Section with '+' Icon to Add Comment
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ইতিহাস", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(
                            onClick = { showAddCommentDialog = true },
                            modifier = Modifier.testTag("detail_add_history_comment")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "নতুন মন্তব্য যুক্ত করুন", tint = FocusIndigo)
                        }
                    }

                    if (sortedHistoryEvents.isEmpty()) {
                        Text(
                            text = "কোনো ইতিহাস পাওয়া যায়নি।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        sortedHistoryEvents.forEach { ev ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(ev.description, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${ev.actorName} • ${ev.createdAtBdt}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private data class ProposalNomineeDraft(
    val name: String = "",
    val relation: String = "",
    val dobInput: String = "",
    val shareInput: String = "১০০"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProposalCompleteDialog(
    prospect: Prospect,
    targetStatus: String = "PROPOSAL_COMPLETE",
    requireAllFields: Boolean = false,
    onConfirm: (
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nominees: List<NomineeEntry>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var policyNumber by remember(prospect.id) { mutableStateOf(prospect.policyNumber) }
    var policyHolderName by remember(prospect.id) { mutableStateOf(prospect.policyHolderName) }
    var policyName by remember(prospect.id) { mutableStateOf(prospect.policyName) }
    var planMenuExpanded by remember { mutableStateOf(false) }

    var premiumInput by remember(prospect.id) {
        mutableStateOf(
            if (prospect.policyPremium > 0.0) {
                BangladeshTime.formatBdInputDigits(prospect.policyPremium.toLong().toString())
            } else ""
        )
    }

    val allowedPremiumModes = remember(policyName) {
        GuardianCatalog.allowedPaymentModesForPlan(policyName)
    }
    var premiumMode by remember(prospect.id) { mutableStateOf(prospect.premiumMode) }

    LaunchedEffect(policyName, allowedPremiumModes) {
        if (allowedPremiumModes.size == 1) {
            if (premiumMode != allowedPremiumModes.first()) {
                premiumMode = allowedPremiumModes.first()
            }
        } else if (premiumMode.isNotBlank() && premiumMode !in allowedPremiumModes) {
            premiumMode = ""
        }
    }

    var termInput by remember(prospect.id) {
        mutableStateOf(
            if (prospect.policyTermYears > 0) {
                BangladeshTime.toBengaliDigits(prospect.policyTermYears.toString())
            } else ""
        )
    }
    var policyHolderDobInput by remember(prospect.id) {
        mutableStateOf(DobInputHelper.formatIsoToDobInput(prospect.policyHolderDobBdt, useBengaliDigits = true))
    }

    val nomineeDrafts = remember(prospect.id) {
        val initial = prospect.parsedNominees()
        mutableStateListOf<ProposalNomineeDraft>().apply {
            if (initial.isNotEmpty()) {
                initial.forEach { n ->
                    add(
                        ProposalNomineeDraft(
                            name = n.name,
                            relation = n.relation,
                            dobInput = DobInputHelper.formatIsoToDobInput(n.dobBdt, useBengaliDigits = true),
                            shareInput = if (n.sharePercent > 0) BangladeshTime.toBengaliDigits(n.sharePercent.toString()) else ""
                        )
                    )
                }
            } else {
                add(ProposalNomineeDraft(shareInput = "১০০"))
            }
        }
    }
    var dobError by remember { mutableStateOf<String?>(null) }

    val totalNomineeShare = nomineeDrafts.sumOf { row ->
        BangladeshTime.toEnglishDigits(row.shareInput).filter { it.isDigit() }.toIntOrNull() ?: 0
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 660.dp)
                .testTag("proposal_complete_dialog")
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = if (requireAllFields) {
                        "${FocusViewModel.statusLabelBn(targetStatus)} এর জন্য প্রপোজাল তথ্য সম্পন্ন করুন"
                    } else {
                        "প্রপোজাল কমপ্লিট তথ্য"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (requireAllFields) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FocusDangerRed.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_required_warning_banner")
                    ) {
                        Text(
                            text = "প্রপোজাল এর সকল তথ্য (১০টি অপশন) পূরণ না থাকার কারণে ${FocusViewModel.statusLabelBn(targetStatus)} করা যাচ্ছে না। অনুগ্রহ করে নিচের সকল তথ্য পূরণ করে সংরক্ষণ করুন।",
                            color = FocusDangerRed,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "পলিসি তথ্য",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo
                    )

                    FocusOutlinedTextField(
                        value = policyNumber,
                        onValueChange = { policyNumber = it },
                        label = { Text("১. পলিসি নাম্বার") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_policy_number_input")
                    )

                    FocusOutlinedTextField(
                        value = policyHolderName,
                        onValueChange = { policyHolderName = it },
                        label = { Text("২. পলিসি হোল্ডার নাম") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_holder_name_input")
                    )

                    ExposedDropdownMenuBox(
                        expanded = planMenuExpanded,
                        onExpandedChange = { planMenuExpanded = !planMenuExpanded }
                    ) {
                        FocusOutlinedTextField(
                            value = policyName,
                            onValueChange = { policyName = it },
                            label = { Text("৩. পলিসির নাম") },
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planMenuExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryEditable)
                                .testTag("proposal_policy_name_input")
                        )
                        ExposedDropdownMenu(
                            expanded = planMenuExpanded,
                            onDismissRequest = { planMenuExpanded = false }
                        ) {
                            GuardianCatalog.guardianPlans.forEach { plan ->
                                DropdownMenuItem(
                                    text = { Text(plan.nameBn, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        policyName = plan.planNumber
                                        val nextAllowed = GuardianCatalog.allowedPaymentModesForPlan(plan.planNumber)
                                        premiumMode = when {
                                            nextAllowed.size == 1 -> nextAllowed.first()
                                            premiumMode !in nextAllowed -> ""
                                            else -> premiumMode
                                        }
                                        planMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    FocusOutlinedTextField(
                        value = premiumInput,
                        onValueChange = { raw ->
                            val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                            premiumInput = BangladeshTime.formatBdInputDigits(clean)
                        },
                        label = { Text("৪. প্রিমিয়ামের পরিমাণ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_premium_input")
                    )

                    FocusOutlinedDropdownField(
                        label = "৫. প্রিমিয়ামের ধরণ",
                        value = premiumMode,
                        options = allowedPremiumModes,
                        onOptionSelected = { premiumMode = it },
                        fieldTestTag = "proposal_premium_mode_dropdown",
                        modifier = Modifier.fillMaxWidth()
                    )

                    FocusOutlinedTextField(
                        value = termInput,
                        onValueChange = { raw ->
                            val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(2)
                            termInput = BangladeshTime.toBengaliDigits(clean)
                        },
                        label = { Text("৬. পলিসি মেয়াদ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_term_input")
                    )

                    FocusOutlinedTextField(
                        value = policyHolderDobInput,
                        onValueChange = { incoming ->
                            policyHolderDobInput = DobInputHelper.formatDobTypingInput(policyHolderDobInput, incoming)
                            dobError = null
                        },
                        label = { Text("৭. পলিসি হোল্ডারের জন্ম তারিখ") },
                        placeholder = { Text("দিন/মাস/সাল") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = policyHolderDobInput.length >= 10 &&
                            DobInputHelper.parseDobInputToIso(policyHolderDobInput) == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_holder_dob_input")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "নমিনির তথ্য (${BangladeshTime.toBengaliDigits(nomineeDrafts.size.toString())} জন)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )
                        val shareColor = if (totalNomineeShare == 100) FocusIncomeGreen else FocusDangerRed
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = shareColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "মোট অংশ: ${BangladeshTime.toBengaliDigits(totalNomineeShare.toString())}%",
                                color = shareColor,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    nomineeDrafts.forEachIndexed { idx, row ->
                        val nameTag = if (idx == 0) "proposal_nominee_name_input" else "proposal_nominee_name_input_$idx"
                        val relTag = if (idx == 0) "proposal_nominee_relation_input" else "proposal_nominee_relation_input_$idx"
                        val dobTag = if (idx == 0) "proposal_nominee_dob_input" else "proposal_nominee_dob_input_$idx"
                        val shareTag = if (idx == 0) "proposal_nominee_share_input" else "proposal_nominee_share_input_$idx"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "নমিনি ${BangladeshTime.toBengaliDigits((idx + 1).toString())}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = FocusIndigo
                                    )
                                    if (nomineeDrafts.size > 1) {
                                        IconButton(
                                            onClick = {
                                                nomineeDrafts.removeAt(idx)
                                                dobError = null
                                            },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("proposal_remove_nominee_$idx")
                                        ) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = "নমিনি মুছুন",
                                                tint = FocusDangerRed
                                            )
                                        }
                                    }
                                }

                                FocusOutlinedTextField(
                                    value = row.name,
                                    onValueChange = { v -> nomineeDrafts[idx] = row.copy(name = v) },
                                    label = { Text("৮. নমিনির নাম") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag(nameTag)
                                )

                                FocusOutlinedDropdownField(
                                    label = "৯. নমিনির সাথে সম্পর্ক",
                                    value = row.relation,
                                    options = NOMINEE_RELATION_OPTIONS,
                                    onOptionSelected = { v -> nomineeDrafts[idx] = row.copy(relation = v) },
                                    fieldTestTag = relTag,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FocusOutlinedTextField(
                                        value = row.dobInput,
                                        onValueChange = { incoming ->
                                            nomineeDrafts[idx] = row.copy(
                                                dobInput = DobInputHelper.formatDobTypingInput(row.dobInput, incoming)
                                            )
                                            dobError = null
                                        },
                                        label = { Text("১০. নমিনির জন্ম তারিখ") },
                                        placeholder = { Text("দিন/মাস/সাল") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        isError = row.dobInput.length >= 10 &&
                                            DobInputHelper.parseDobInputToIso(row.dobInput) == null,
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .testTag(dobTag)
                                    )
                                    FocusOutlinedTextField(
                                        value = row.shareInput,
                                        onValueChange = { raw ->
                                            val clean = BangladeshTime.toEnglishDigits(raw)
                                                .filter { it.isDigit() }
                                                .toIntOrNull()
                                                ?.coerceIn(0, 100)
                                            nomineeDrafts[idx] = row.copy(
                                                shareInput = if (raw.isBlank()) "" else BangladeshTime.toBengaliDigits(
                                                    (clean ?: 0).toString()
                                                )
                                            )
                                            dobError = null
                                        },
                                        label = { Text("অংশ (%)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(0.8f)
                                            .testTag(shareTag)
                                    )
                                }
                            }
                        }
                    }

                    if (nomineeDrafts.size < 10) {
                        OutlinedButton(
                            onClick = {
                                nomineeDrafts.add(
                                    ProposalNomineeDraft(
                                        shareInput = if (nomineeDrafts.isEmpty()) "১০০" else ""
                                    )
                                )
                                dobError = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("proposal_add_nominee_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("আরো নমিনি যুক্ত করুন")
                        }
                    }

                    if (dobError != null) {
                        Text(
                            text = dobError!!,
                            color = FocusDangerRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("বাতিল") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val parsedHolderDob = if (policyHolderDobInput.isBlank()) "" else {
                                DobInputHelper.parseDobInputToIso(policyHolderDobInput) ?: run {
                                    dobError = "পলিসি হোল্ডারের সঠিক জন্ম তারিখ লিখুন (যেমন: ১৬/১০/১৯৯৬)"
                                    return@Button
                                }
                            }
                            val parsedNomineeList = buildList {
                                nomineeDrafts.forEachIndexed { idx, row ->
                                    val parsedDob = if (row.dobInput.isBlank()) "" else {
                                        DobInputHelper.parseDobInputToIso(row.dobInput) ?: run {
                                            dobError = "নমিনি ${BangladeshTime.toBengaliDigits((idx + 1).toString())} এর সঠিক জন্ম তারিখ লিখুন (যেমন: ১৬/১০/১৯৯৬)"
                                            return@Button
                                        }
                                    }
                                    val rawShare = BangladeshTime.toEnglishDigits(row.shareInput)
                                        .filter { it.isDigit() }
                                        .toIntOrNull()
                                    val resolvedShare = rawShare ?: if (nomineeDrafts.size == 1) 100 else 0
                                    add(
                                        NomineeEntry(
                                            name = row.name.trim(),
                                            relation = row.relation.trim(),
                                            dobBdt = parsedDob,
                                            sharePercent = resolvedShare.coerceIn(0, 100)
                                        )
                                    )
                                }
                            }
                            val activeNominees = parsedNomineeList.filter {
                                it.name.isNotBlank() || it.relation.isNotBlank() || it.dobBdt.isNotBlank()
                            }
                            if (nomineeDrafts.size > 1 && parsedNomineeList.any { it.name.isBlank() || it.relation.isBlank() || it.dobBdt.isBlank() }) {
                                dobError = "একাধিক নমিনি যুক্ত করলে প্রতিটি নমিনির নাম, সম্পর্ক ও জন্ম তারিখ পূরণ করুন।"
                                return@Button
                            }
                            if (activeNominees.isNotEmpty() || nomineeDrafts.size > 1) {
                                val checkList = if (nomineeDrafts.size > 1) parsedNomineeList else activeNominees
                                val shareSum = checkList.sumOf { it.sharePercent }
                                if (checkList.any { it.sharePercent <= 0 } || shareSum != 100) {
                                    dobError = "সকল নমিনির প্রাপ্য অংশের যোগফল অবশ্যই ১০০% হতে হবে (বর্তমান: ${BangladeshTime.toBengaliDigits(shareSum.toString())}%, প্রতিটি > ০%)।"
                                    return@Button
                                }
                            }
                            val prem = BangladeshTime.toEnglishDigits(premiumInput).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
                            val term = BangladeshTime.toEnglishDigits(termInput).filter { it.isDigit() }.toIntOrNull() ?: 0
                            if (requireAllFields) {
                                val missing = ProspectPipelinePolicy.missingProposalFields(
                                    policyNumber = policyNumber,
                                    policyHolderName = policyHolderName,
                                    policyName = policyName,
                                    policyPremium = prem,
                                    premiumMode = premiumMode,
                                    policyTermYears = term,
                                    policyHolderDobBdt = parsedHolderDob,
                                    nomineeName = activeNominees.firstOrNull()?.name.orEmpty(),
                                    nomineeRelation = activeNominees.firstOrNull()?.relation.orEmpty(),
                                    nomineeDobBdt = activeNominees.firstOrNull()?.dobBdt.orEmpty(),
                                    nominees = activeNominees
                                )
                                if (missing.isNotEmpty()) {
                                    dobError = "সকল ১০টি তথ্য পূরণ করুন। বাকি: ${missing.joinToString(", ")}"
                                    return@Button
                                }
                            }
                            dobError = null
                            onConfirm(
                                policyNumber.trim(),
                                policyHolderName.trim(),
                                policyName.trim(),
                                prem,
                                premiumMode,
                                term,
                                parsedHolderDob,
                                activeNominees
                            )
                        },
                        modifier = Modifier.testTag("proposal_submit_button")
                    ) {
                        Text("সংরক্ষণ করুন")
                    }
                }
            }
        }
    }
}

fun nextPipelineStatus(currentStatus: String): Pair<String, String>? = when (currentStatus) {
    "LEAD", "" -> "PLAN_SHOWN" to "প্ল্যান শো"
    "PLAN_SHOWN" -> "PROPOSAL_COMPLETE" to "প্রপোজাল কমপ্লিট"
    "PROPOSAL_COMPLETE" -> "CUSTOMER" to "কাস্টমার"
    "CUSTOMER" -> "TEAM_MEMBER" to "টিম মেম্বার"
    else -> null
}

private fun detailStatusColor(status: String): Color = when (status) {
    "PLAN_SHOWN" -> FocusIndigo
    "PROPOSAL_COMPLETE" -> FocusOrange
    "CUSTOMER" -> FocusStatusCustomer
    "TEAM_MEMBER" -> FocusStatusTeamMember
    else -> FocusStatusLead
}
