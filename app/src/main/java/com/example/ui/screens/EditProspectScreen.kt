package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.NomineeEntry
import com.example.data.model.PhoneRegistryEntry
import com.example.data.model.Prospect
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.policy.DobInputHelper
import com.example.domain.prospect.FamilyResponsibilityOption
import com.example.domain.prospect.MeetingAccessibilityOption
import com.example.domain.prospect.ProspectFinancialAnalyzer
import com.example.domain.school.GuardianCatalog
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDatePickerField
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.NOMINEE_RELATION_OPTIONS
import com.example.ui.components.ProspectFinancialInputsCard
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.viewmodel.FocusViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class EditNomineeDraft(
    val name: String = "",
    val relation: String = "",
    val dobInput: String = "",
    val shareInput: String = "১০০"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EditProspectScreen(
    prospect: Prospect?,
    onCheckDuplicatePhone: suspend (String) -> PhoneRegistryEntry?,
    onSaveEdits: (
        prospect: Prospect,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        reminderIntervalDays: Int,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        lastComment: String,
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
    onBack: () -> Unit,
    onSaveEditsWithNominees: ((
        prospect: Prospect,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        reminderIntervalDays: Int,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        lastComment: String,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nominees: List<NomineeEntry>
    ) -> Unit)? = null,
    onSaveEditsWithFinance: ((
        prospect: Prospect,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        reminderIntervalDays: Int,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        lastComment: String,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nominees: List<NomineeEntry>,
        monthlyIncome: Double,
        maritalStatus: String,
        familyMembers: Long,
        childrenCount: Long
    ) -> Unit)? = null,
    agentAge: Int = 0,
    onSaveEditsWithPriority: ((
        prospect: Prospect,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        reminderIntervalDays: Int,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        lastComment: String,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nominees: List<NomineeEntry>,
        monthlyIncome: Double,
        maritalStatus: String,
        familyMembers: Long,
        childrenCount: Long,
        familyResponsibilityStatus: String,
        meetingAccessibility: String
    ) -> Unit)? = null
) {
    BackHandler(onBack = onBack)

    if (prospect == null) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("প্রস্পেক্ট তথ্য সম্পাদনা") },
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

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var nameField1 by remember(prospect.id) { mutableStateOf(prospect.namePrimary) }
    var nameField2 by remember(prospect.id) { mutableStateOf(prospect.nameSecondary) }
    var nameError by remember { mutableStateOf<String?>(null) }

    val initialPhones = remember(prospect.id) {
        (prospect.phones.ifEmpty { prospect.normalizedPhones }).ifEmpty { listOf("") }
    }
    val phoneInputs = remember(prospect.id) {
        mutableStateListOf<String>().apply { addAll(initialPhones) }
    }
    var duplicateEntry by remember { mutableStateOf<PhoneRegistryEntry?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    val occupations = listOf("চাকরী", "ব্যাবসা", "গৃহিণী", "হস্তশিল্প", "কৃষিকাজ", "উদ্যোক্তা", "অন্যান্য")
    var occupation by remember(prospect.id) { mutableStateOf(prospect.occupation) }
    var occupationExpanded by remember { mutableStateOf(false) }
    var occupationDetail by remember(prospect.id) { mutableStateOf(prospect.occupationDetail) }

    val statusOptions = listOf(
        "LEAD" to "লিড",
        "PLAN_SHOWN" to "প্ল্যান শো",
        "PROPOSAL_COMPLETE" to "প্রপোজাল কমপ্লিট",
        "CUSTOMER" to "কাস্টমার",
        "TEAM_MEMBER" to "টিম মেম্বার"
    )
    var status by remember(prospect.id) {
        mutableStateOf(prospect.status.ifBlank { "LEAD" })
    }
    var statusExpanded by remember { mutableStateOf(false) }

    // All 10 Proposal / Policy / Nominee fields
    var policyNumber by remember(prospect.id) { mutableStateOf(prospect.policyNumber) }
    var policyHolderName by remember(prospect.id) { mutableStateOf(prospect.policyHolderName) }
    var policyName by remember(prospect.id) { mutableStateOf(prospect.policyName) }
    var policyNameExpanded by remember { mutableStateOf(false) }
    var policyPremiumInput by remember(prospect.id) {
        mutableStateOf(
            if (prospect.policyPremium > 0.0) {
                BangladeshTime.formatBdInputDigits(prospect.policyPremium.toLong().toString())
            } else ""
        )
    }
    val allowedPremiumModes = remember(policyName) {
        GuardianCatalog.allowedPaymentModesForPlan(policyName)
    }
    var premiumMode by remember(prospect.id) {
        mutableStateOf(prospect.premiumMode)
    }
    LaunchedEffect(policyName, allowedPremiumModes) {
        if (allowedPremiumModes.size == 1) {
            if (premiumMode != allowedPremiumModes.first()) {
                premiumMode = allowedPremiumModes.first()
            }
        } else if (premiumMode.isNotBlank() && premiumMode !in allowedPremiumModes) {
            premiumMode = ""
        }
    }
    var policyTermInput by remember(prospect.id) {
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
        mutableStateListOf<EditNomineeDraft>().apply {
            if (initial.isNotEmpty()) {
                initial.forEach { n ->
                    add(
                        EditNomineeDraft(
                            name = n.name,
                            relation = n.relation,
                            dobInput = DobInputHelper.formatIsoToDobInput(n.dobBdt, useBengaliDigits = true),
                            shareInput = if (n.sharePercent > 0) BangladeshTime.toBengaliDigits(n.sharePercent.toString()) else ""
                        )
                    )
                }
            } else {
                add(EditNomineeDraft(shareInput = "১০০"))
            }
        }
    }
    val totalNomineeShare = nomineeDrafts.sumOf { row ->
        BangladeshTime.toEnglishDigits(row.shareInput).filter { it.isDigit() }.toIntOrNull() ?: 0
    }
    var dobError by remember { mutableStateOf<String?>(null) }
    var proposalIncompleteMessage by remember { mutableStateOf<String?>(null) }

    val hasAnyPolicyData = remember(prospect) {
        prospect.policyNumber.isNotBlank() ||
            prospect.policyHolderName.isNotBlank() ||
            prospect.policyName.isNotBlank() ||
            prospect.policyPremium > 0.0 ||
            prospect.premiumMode.isNotBlank() ||
            prospect.policyTermYears > 0 ||
            prospect.policyHolderDobBdt.isNotBlank() ||
            prospect.nomineeName.isNotBlank() ||
            prospect.nomineeRelation.isNotBlank() ||
            prospect.nomineeDobBdt.isNotBlank() ||
            prospect.nominees.isNotEmpty()
    }

    var ageText by remember(prospect.id) {
        mutableStateOf(if (prospect.age > 0) BangladeshTime.toBengaliDigits(prospect.age.toString()) else "")
    }
    var agePopupMessage by remember { mutableStateOf<String?>(null) }
    var ageFieldHadFocus by remember { mutableStateOf(false) }

    var followUpDateIso by remember(prospect.id) { mutableStateOf(prospect.followUpDateBdt) }

    val reminderOptions = listOf(
        3 to "৩ দিন",
        7 to "৭ দিন",
        15 to "১৫ দিন",
        30 to "১ মাস",
        90 to "৩ মাস",
        180 to "৬ মাস"
    )
    var reminderDays by remember(prospect.id) {
        mutableIntStateOf(prospect.reminderIntervalDays.toInt().takeIf { it > 0 } ?: 3)
    }

    var address by remember(prospect.id) { mutableStateOf(prospect.address) }

    val visitTypes = listOf("সরাসরি", "অপরিচিত", "মোবাইলে", "পূর্ব পরিচিত", "অন্যান্য")
    var visitType by remember(prospect.id) { mutableStateOf(prospect.visitType) }
    var visitTypeOther by remember(prospect.id) { mutableStateOf(prospect.visitTypeOther) }

    val visitAreas = listOf("গ্রাম/ মহল্লা", "থানা/জেলা শহর", "অভিজাত এলাকা", "বানিজ্যিক এলাকা", "অফিস পাড়া", "দোকান/রাস্তা")
    var visitArea by remember(prospect.id) { mutableStateOf(prospect.visitArea) }

    var meetingPlace by remember(prospect.id) { mutableStateOf(prospect.meetingPlace) }
    var lastComment by remember(prospect.id) { mutableStateOf(prospect.lastComment) }

    var monthlyIncomeText by remember(prospect.id) {
        mutableStateOf(
            if (prospect.monthlyIncome > 0.0) {
                BangladeshTime.toBengaliDigits(prospect.monthlyIncome.toLong().toString())
            } else ""
        )
    }
    var maritalStatus by remember(prospect.id) { mutableStateOf(prospect.maritalStatus) }
    var familyMembersText by remember(prospect.id) {
        mutableStateOf(BangladeshTime.toBengaliDigits(prospect.familyMembers.coerceAtLeast(1L).toString()))
    }
    var childrenCountText by remember(prospect.id) {
        mutableStateOf(BangladeshTime.toBengaliDigits(prospect.childrenCount.coerceAtLeast(0L).toString()))
    }
    var familyResponsibilityStatus by remember(prospect.id) {
        mutableStateOf(FamilyResponsibilityOption.inferFromProspect(prospect).code)
    }
    var meetingAccessibility by remember(prospect.id) {
        mutableStateOf(MeetingAccessibilityOption.inferFromProspect(prospect).code)
    }
    var financeError by remember { mutableStateOf<String?>(null) }

    fun evaluateAgePopup(rawAge: String, onFocusLost: Boolean) {
        val clean = BangladeshTime.toEnglishDigits(rawAge).filter { it.isDigit() }
        if (clean.isEmpty()) return
        val firstDigit = clean.first().digitToInt()
        if (clean.length == 1) {
            when {
                firstDigit == 0 -> agePopupMessage = "এই প্রস্পেক্ট এর বয়স কম (১৮ বছরের কম), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
                firstDigit >= 6 -> agePopupMessage = "এই প্রস্পেক্ট এর বয়স বেশি (৫৫ বছরের বেশি), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
                onFocusLost && firstDigit in 1..5 -> {
                    agePopupMessage = "এই প্রস্পেক্ট এর বয়স কম (১৮ বছরের কম), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
                }
            }
        } else {
            val ageVal = clean.toIntOrNull() ?: return
            if (ageVal < 18) {
                agePopupMessage = "এই প্রস্পেক্ট এর বয়স কম (${BangladeshTime.toBengaliDigits(ageVal.toString())} বছর), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
            } else if (ageVal > 55) {
                agePopupMessage = "এই প্রস্পেক্ট এর বয়স বেশি (${BangladeshTime.toBengaliDigits(ageVal.toString())} বছর), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
            }
        }
    }

    @Composable
    fun Modifier.bringIntoViewOnFocus(): Modifier {
        val requester = remember { BringIntoViewRequester() }
        return this
            .bringIntoViewRequester(requester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    scope.launch { requester.bringIntoView() }
                }
            }
    }

    duplicateEntry?.let { dup ->
        AlertDialog(
            onDismissRequest = { duplicateEntry = null },
            title = { Text("প্রস্পেক্ট আগে থেকেই বিদ্যমান") },
            text = {
                Text(
                    "এই মোবাইল নাম্বার আগে থেকে ${dup.ownerName} ব্যবহার করছেন।\n" +
                        "যুক্ত করার তারিখ: ${BangladeshTime.formatDisplayDate(dup.createdDateBdt)}\n" +
                        "স্ট্যাটাস: ${FocusViewModel.statusLabelBn(dup.status)}"
                )
            },
            confirmButton = {
                Button(onClick = { duplicateEntry = null }) { Text("ঠিক আছে") }
            }
        )
    }

    agePopupMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { agePopupMessage = null },
            title = { Text("বয়স সতর্কতা") },
            text = { Text(msg) },
            confirmButton = {
                Button(onClick = { agePopupMessage = null }) { Text("বুঝেছি") }
            }
        )
    }

    proposalIncompleteMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { proposalIncompleteMessage = null },
            title = { Text("প্রপোজাল তথ্য অসম্পূর্ণ", fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = {
                Button(
                    onClick = { proposalIncompleteMessage = null },
                    modifier = Modifier.testTag("edit_proposal_required_ok_button")
                ) { Text("বুঝেছি") }
            },
            modifier = Modifier.testTag("edit_proposal_required_dialog")
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("প্রস্পেক্ট তথ্য সম্পাদনা") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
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
                .verticalScroll(scrollState)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 1: Identity & Contact Card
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FocusOutlinedTextField(
                            value = nameField1,
                            onValueChange = { input ->
                                val s2 = BdPhoneUtils.detectScript(nameField2)
                                val sIn = BdPhoneUtils.detectScript(input)
                                if (s2 == BdPhoneUtils.ScriptType.BENGALI && sIn == BdPhoneUtils.ScriptType.BENGALI) {
                                    nameError = "দ্বিতীয় ঘরে বাংলা থাকলে প্রথম ঘরে ইংরেজি লিখুন"
                                } else if (s2 == BdPhoneUtils.ScriptType.ENGLISH && sIn == BdPhoneUtils.ScriptType.ENGLISH) {
                                    nameError = "দ্বিতীয় ঘরে ইংরেজি থাকলে প্রথম ঘরে বাংলা লিখুন"
                                } else {
                                    nameError = null
                                    nameField1 = input
                                }
                            },
                            label = { Text("নাম") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewOnFocus()
                                .testTag("edit_name_1")
                        )
                        FocusOutlinedTextField(
                            value = nameField2,
                            onValueChange = { input ->
                                val s1 = BdPhoneUtils.detectScript(nameField1)
                                val sIn = BdPhoneUtils.detectScript(input)
                                if (s1 == BdPhoneUtils.ScriptType.BENGALI && sIn == BdPhoneUtils.ScriptType.BENGALI) {
                                    nameError = "প্রথম ঘরে বাংলা থাকায় এখানে অবশ্যই ইংরেজি লিখতে হবে"
                                } else if (s1 == BdPhoneUtils.ScriptType.ENGLISH && sIn == BdPhoneUtils.ScriptType.ENGLISH) {
                                    nameError = "প্রথম ঘরে ইংরেজি থাকায় এখানে অবশ্যই বাংলা লিখতে হবে"
                                } else {
                                    nameError = null
                                    nameField2 = input
                                }
                            },
                            label = { Text("নাম (অন্য ভাষা)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewOnFocus()
                                .testTag("edit_name_2")
                        )
                    }
                    if (nameError != null) {
                        Text(nameError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    // Mobile Numbers (Edit / Add / Remove)
                    phoneInputs.forEachIndexed { idx, value ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FocusOutlinedTextField(
                                value = value,
                                onValueChange = { raw ->
                                    val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() || it == '+' }
                                    phoneInputs[idx] = clean
                                    phoneError = null
                                },
                                label = {
                                    Text(
                                        if (idx == 0) "মোবাইল নাম্বার"
                                        else "মোবাইল নাম্বার ${BangladeshTime.toBengaliDigits((idx + 1).toString())}"
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_phone_$idx")
                            )
                            if (phoneInputs.size > 1) {
                                IconButton(
                                    onClick = { phoneInputs.removeAt(idx) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "নাম্বার মুছুন", tint = FocusDangerRed)
                                }
                            }
                        }
                    }
                    if (phoneInputs.size < 5) {
                        OutlinedButton(
                            onClick = { phoneInputs.add("") },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("আরেকটি নাম্বার যুক্ত করুন")
                        }
                    }
                    if (phoneError != null) {
                        Text(phoneError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    // Occupation & Status Side-by-Side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FocusOutlinedDropdownField(
                            label = "পেশা",
                            value = occupation,
                            options = occupations,
                            onOptionSelected = { item ->
                                occupation = item
                                if (item !in listOf("চাকরী", "ব্যাবসা", "অন্যান্য")) {
                                    occupationDetail = ""
                                }
                            },
                            fieldTestTag = "edit_occupation_dropdown",
                            modifier = Modifier.weight(1f)
                        )

                        FocusOutlinedDropdownField(
                            label = "স্ট্যাটাস",
                            value = statusOptions.firstOrNull { it.first == status }?.second ?: "লিড",
                            options = statusOptions.map { it.second },
                            onOptionSelected = { label ->
                                status = statusOptions.firstOrNull { it.second == label }?.first ?: "LEAD"
                            },
                            fieldTestTag = "edit_status_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Conditional Occupation Detail
                    if (occupation in listOf("চাকরী", "ব্যাবসা", "অন্যান্য") || occupationDetail.isNotBlank()) {
                        val detailLabel = when (occupation) {
                            "চাকরী" -> "প্রতিষ্ঠান ও পদবী"
                            "ব্যাবসা" -> "ব্যবসার ধরন ও নাম"
                            else -> "পেশার বিবরণ"
                        }
                        FocusOutlinedTextField(
                            value = occupationDetail,
                            onValueChange = { occupationDetail = it },
                            label = { Text(detailLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("edit_occupation_detail_input")
                        )
                    }
                }
            }

            // Section 2: Editable 10 Policy & Nominee Fields Card
            if (status in listOf("PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER") || hasAnyPolicyData) {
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
                            text = "পলিসি ও নমিনির তথ্য",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FocusOutlinedTextField(
                                value = policyNumber,
                                onValueChange = { policyNumber = it },
                                label = { Text("পলিসি নাম্বার") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_number_input")
                            )
                            FocusOutlinedTextField(
                                value = policyHolderName,
                                onValueChange = { policyHolderName = it },
                                label = { Text("পলিসি হোল্ডার নাম") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_holder_name_input")
                            )
                        }

                        ExposedDropdownMenuBox(
                            expanded = policyNameExpanded,
                            onExpandedChange = { policyNameExpanded = !policyNameExpanded }
                        ) {
                            FocusOutlinedTextField(
                                value = policyName,
                                onValueChange = { policyName = it },
                                label = { Text("পলিসির নাম") },
                                singleLine = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = policyNameExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_name_input")
                            )
                            ExposedDropdownMenu(
                                expanded = policyNameExpanded,
                                onDismissRequest = { policyNameExpanded = false }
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
                                            policyNameExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FocusOutlinedTextField(
                                value = policyPremiumInput,
                                onValueChange = { raw ->
                                    val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                                    policyPremiumInput = BangladeshTime.formatBdInputDigits(clean)
                                },
                                label = { Text("প্রিমিয়াম") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_premium_input")
                            )
                            FocusOutlinedDropdownField(
                                label = "প্রিমিয়ামের ধরণ",
                                value = premiumMode,
                                options = allowedPremiumModes,
                                onOptionSelected = { premiumMode = it },
                                fieldTestTag = "edit_premium_mode_dropdown",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FocusOutlinedTextField(
                                value = policyTermInput,
                                onValueChange = { raw ->
                                    val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(2)
                                    policyTermInput = BangladeshTime.toBengaliDigits(clean)
                                },
                                label = { Text("মেয়াদ") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_term_input")
                            )
                            FocusOutlinedTextField(
                                value = policyHolderDobInput,
                                onValueChange = { incoming ->
                                    policyHolderDobInput = DobInputHelper.formatDobTypingInput(policyHolderDobInput, incoming)
                                    dobError = null
                                },
                                label = { Text("হোল্ডারের জন্ম তারিখ") },
                                placeholder = { Text("দিন/মাস/সাল") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                isError = policyHolderDobInput.length >= 10 &&
                                    DobInputHelper.parseDobInputToIso(policyHolderDobInput) == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_holder_dob_input")
                            )
                        }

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
                            val nameTag = if (idx == 0) "edit_nominee_name_input" else "edit_nominee_name_input_$idx"
                            val relTag = if (idx == 0) "edit_nominee_relation_input" else "edit_nominee_relation_input_$idx"
                            val dobTag = if (idx == 0) "edit_nominee_dob_input" else "edit_nominee_dob_input_$idx"
                            val shareTag = if (idx == 0) "edit_nominee_share_input" else "edit_nominee_share_input_$idx"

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
                                                    .testTag("edit_remove_nominee_$idx")
                                            ) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "নমিনি মুছুন", tint = FocusDangerRed)
                                            }
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FocusOutlinedTextField(
                                            value = row.name,
                                            onValueChange = { v -> nomineeDrafts[idx] = row.copy(name = v) },
                                            label = { Text("নমিনির নাম") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .bringIntoViewOnFocus()
                                                .testTag(nameTag)
                                        )
                                        FocusOutlinedDropdownField(
                                            label = "নমিনির সাথে সম্পর্ক",
                                            value = row.relation,
                                            options = NOMINEE_RELATION_OPTIONS,
                                            onOptionSelected = { v -> nomineeDrafts[idx] = row.copy(relation = v) },
                                            fieldTestTag = relTag,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FocusOutlinedTextField(
                                            value = row.dobInput,
                                            onValueChange = { incoming ->
                                                nomineeDrafts[idx] = row.copy(
                                                    dobInput = DobInputHelper.formatDobTypingInput(row.dobInput, incoming)
                                                )
                                                dobError = null
                                            },
                                            label = { Text("নমিনির জন্ম তারিখ") },
                                            placeholder = { Text("দিন/মাস/সাল") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            isError = row.dobInput.length >= 10 &&
                                                DobInputHelper.parseDobInputToIso(row.dobInput) == null,
                                            modifier = Modifier
                                                .weight(1.4f)
                                                .bringIntoViewOnFocus()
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
                                                .bringIntoViewOnFocus()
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
                                        EditNomineeDraft(
                                            shareInput = if (nomineeDrafts.isEmpty()) "১০০" else ""
                                        )
                                    )
                                    dobError = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("edit_add_nominee_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("আরো নমিনি যুক্ত করুন")
                            }
                        }

                        if (dobError != null) {
                            Text(dobError!!, color = FocusDangerRed, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Section 3: Follow-up & Meeting Details Card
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
                        text = "সাক্ষাৎ ও ফলোআপ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Age & Follow-Up Date Side-by-Side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FocusOutlinedTextField(
                            value = ageText,
                            onValueChange = { raw ->
                                val asciiDigits = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(3)
                                ageText = BangladeshTime.toBengaliDigits(asciiDigits)
                                evaluateAgePopup(asciiDigits, onFocusLost = false)
                            },
                            label = { Text("বয়স") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewOnFocus()
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        ageFieldHadFocus = true
                                    } else if (ageFieldHadFocus) {
                                        ageFieldHadFocus = false
                                        evaluateAgePopup(ageText, onFocusLost = true)
                                    }
                                }
                                .testTag("edit_age_input")
                        )

                        FocusOutlinedDatePickerField(
                            label = "ফলোআপ তারিখ",
                            isoDate = followUpDateIso,
                            onClick = {
                                val today = BangladeshTime.todayDate()
                                val initial = BangladeshTime.parseIsoDate(followUpDateIso) ?: today.plusDays(1)
                                val dialog = DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        followUpDateIso = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                                    },
                                    initial.year,
                                    initial.monthValue - 1,
                                    initial.dayOfMonth
                                )
                                dialog.datePicker.minDate = BangladeshTime.nowEpochMs()
                                dialog.show()
                            },
                            onClear = { followUpDateIso = "" },
                            fieldTestTag = "edit_followup_date_button",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Reminder Interval Dropdown
                    FocusOutlinedDropdownField(
                        label = "রিমাইন্ডার",
                        value = reminderOptions.firstOrNull { it.first == reminderDays }?.second ?: "৩ দিন",
                        options = reminderOptions.map { it.second },
                        onOptionSelected = { label ->
                            reminderDays = reminderOptions.firstOrNull { it.second == label }?.first ?: 3
                        },
                        fieldTestTag = "edit_reminder_dropdown",
                        modifier = Modifier.fillMaxWidth()
                    )

                    FocusOutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("ঠিকানা") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("edit_address_input")
                    )

                    // Visit Type & Visit Area Side-by-Side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FocusOutlinedDropdownField(
                            label = "পরিদর্শনের ধরন",
                            value = visitType,
                            options = visitTypes,
                            onOptionSelected = { item ->
                                visitType = item
                                if (item != "অন্যান্য") visitTypeOther = ""
                            },
                            fieldTestTag = "edit_visit_type_dropdown",
                            modifier = Modifier.weight(1f)
                        )

                        FocusOutlinedDropdownField(
                            label = "পরিদর্শনের এলাকা",
                            value = visitArea,
                            options = visitAreas,
                            onOptionSelected = { visitArea = it },
                            fieldTestTag = "edit_visit_area_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (visitType == "অন্যান্য" || visitTypeOther.isNotBlank()) {
                        FocusOutlinedTextField(
                            value = visitTypeOther,
                            onValueChange = { visitTypeOther = it },
                            label = { Text("অন্যান্য পরিদর্শনের বিবরণ") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                        )
                    }

                    FocusOutlinedTextField(
                        value = meetingPlace,
                        onValueChange = { meetingPlace = it },
                        label = { Text("সাক্ষাতের স্থান") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("edit_meeting_place_input")
                    )

                    FocusOutlinedTextField(
                        value = lastComment,
                        onValueChange = { lastComment = it },
                        label = { Text("সর্বশেষ মন্তব্য") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("edit_comment_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val parsedProspectAge = BangladeshTime.toEnglishDigits(ageText).filter { it.isDigit() }.toIntOrNull() ?: 0
            ProspectFinancialInputsCard(
                monthlyIncomeText = monthlyIncomeText,
                onMonthlyIncomeChange = {
                    monthlyIncomeText = it
                    financeError = null
                },
                maritalStatus = maritalStatus,
                onMaritalStatusChange = { maritalStatus = it },
                familyMembersText = familyMembersText,
                onFamilyMembersChange = {
                    familyMembersText = it
                    financeError = null
                },
                childrenCountText = childrenCountText,
                onChildrenCountChange = {
                    childrenCountText = it
                    financeError = null
                },
                validationError = financeError,
                familyResponsibilityStatus = familyResponsibilityStatus,
                onFamilyResponsibilityChange = { familyResponsibilityStatus = it },
                meetingAccessibility = meetingAccessibility,
                onMeetingAccessibilityChange = { meetingAccessibility = it },
                agentAge = agentAge,
                prospectAge = parsedProspectAge
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    val dualError = BdPhoneUtils.validateDualNames(nameField1, nameField2)
                    if (dualError != null) {
                        nameError = dualError
                        return@Button
                    }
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
                    dobError = null
                    val validPhones = phoneInputs.map { it.trim() }.filter { it.isNotBlank() }
                    val normPhones = validPhones.map { BdPhoneUtils.normalize(it) }.distinct()
                    if (validPhones.isEmpty() || normPhones.any { !BdPhoneUtils.isValidBdMobile(it) }) {
                        phoneError = "কমপক্ষে একটি সঠিক ১১ সংখ্যার মোবাইল নাম্বার (০১XXX-XXXXXX) লিখুন"
                        return@Button
                    }

                    val prem = BangladeshTime.toEnglishDigits(policyPremiumInput).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
                    val term = BangladeshTime.toEnglishDigits(policyTermInput).filter { it.isDigit() }.toIntOrNull() ?: 0

                    if (ProspectPipelinePolicy.isConversionStatus(status)) {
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
                            proposalIncompleteMessage =
                                "প্রপোজাল এর সকল তথ্য (১০টি অপশন) পূরণ না থাকার কারণে ${FocusViewModel.statusLabelBn(status)} করা যাচ্ছে না।\n\nঅসম্পূর্ণ তথ্য:\n${missing.joinToString("\n")}"
                            return@Button
                        }
                    }

                    val incomeVal = BangladeshTime.toEnglishDigits(monthlyIncomeText).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
                    val membersVal = BangladeshTime.toEnglishDigits(familyMembersText).filter { it.isDigit() }.toIntOrNull()
                        ?: ProspectFinancialAnalyzer.DEFAULT_FAMILY_MEMBERS
                    val childrenVal = BangladeshTime.toEnglishDigits(childrenCountText).filter { it.isDigit() }.toIntOrNull()
                        ?: ProspectFinancialAnalyzer.DEFAULT_CHILDREN_COUNT
                    val finErr = ProspectFinancialAnalyzer.validateFinancialInputs(incomeVal, membersVal, childrenVal)
                    if (finErr != null) {
                        financeError = finErr
                        return@Button
                    }
                    financeError = null

                    val primaryName = nameField1.trim().ifBlank { nameField2.trim() }
                    val secondaryName = if (nameField1.isNotBlank() && nameField2.isNotBlank()) nameField2.trim() else ""
                    val ageNum = BangladeshTime.toEnglishDigits(ageText).toIntOrNull() ?: 0
                    val existingNormSet = prospect.normalizedPhones.toSet()

                    scope.launch {
                        for (norm in normPhones) {
                            if (norm !in existingNormSet) {
                                val dup = onCheckDuplicatePhone(norm)
                                if (dup != null && dup.prospectId != prospect.id) {
                                    duplicateEntry = dup
                                    return@launch
                                }
                            }
                        }
                        val firstNom = activeNominees.firstOrNull()
                        val priorityCallback = onSaveEditsWithPriority
                        val finCallback = onSaveEditsWithFinance
                        val nomineesCallback = onSaveEditsWithNominees
                        if (priorityCallback != null) {
                            priorityCallback(
                                prospect,
                                primaryName,
                                secondaryName,
                                validPhones,
                                normPhones,
                                occupation,
                                occupationDetail,
                                status,
                                ageNum,
                                followUpDateIso,
                                reminderDays,
                                address,
                                visitType,
                                visitTypeOther,
                                visitArea,
                                meetingPlace,
                                lastComment,
                                policyNumber.trim(),
                                policyHolderName.trim(),
                                policyName.trim(),
                                prem,
                                premiumMode,
                                term,
                                parsedHolderDob,
                                activeNominees,
                                incomeVal,
                                maritalStatus,
                                membersVal.toLong(),
                                childrenVal.toLong(),
                                familyResponsibilityStatus,
                                meetingAccessibility
                            )
                        } else if (finCallback != null) {
                            finCallback(
                                prospect,
                                primaryName,
                                secondaryName,
                                validPhones,
                                normPhones,
                                occupation,
                                occupationDetail,
                                status,
                                ageNum,
                                followUpDateIso,
                                reminderDays,
                                address,
                                visitType,
                                visitTypeOther,
                                visitArea,
                                meetingPlace,
                                lastComment,
                                policyNumber.trim(),
                                policyHolderName.trim(),
                                policyName.trim(),
                                prem,
                                premiumMode,
                                term,
                                parsedHolderDob,
                                activeNominees,
                                incomeVal,
                                maritalStatus,
                                membersVal.toLong(),
                                childrenVal.toLong()
                            )
                        } else if (nomineesCallback != null) {
                            nomineesCallback(
                                prospect,
                                primaryName,
                                secondaryName,
                                validPhones,
                                normPhones,
                                occupation,
                                occupationDetail,
                                status,
                                ageNum,
                                followUpDateIso,
                                reminderDays,
                                address,
                                visitType,
                                visitTypeOther,
                                visitArea,
                                meetingPlace,
                                lastComment,
                                policyNumber.trim(),
                                policyHolderName.trim(),
                                policyName.trim(),
                                prem,
                                premiumMode,
                                term,
                                parsedHolderDob,
                                activeNominees
                            )
                        } else {
                            onSaveEdits(
                                prospect,
                                primaryName,
                                secondaryName,
                                validPhones,
                                normPhones,
                                occupation,
                                occupationDetail,
                                status,
                                ageNum,
                                followUpDateIso,
                                reminderDays,
                                address,
                                visitType,
                                visitTypeOther,
                                visitArea,
                                meetingPlace,
                                lastComment,
                                policyNumber.trim(),
                                policyHolderName.trim(),
                                policyName.trim(),
                                prem,
                                premiumMode,
                                term,
                                parsedHolderDob,
                                firstNom?.name.orEmpty(),
                                firstNom?.relation.orEmpty(),
                                firstNom?.dobBdt.orEmpty()
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("edit_prospect_save_button")
            ) {
                Text("পরিবর্তন সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
