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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.PhoneRegistryEntry
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.prospect.FamilyResponsibilityOption
import com.example.domain.prospect.MeetingAccessibilityOption
import com.example.domain.prospect.ProspectFinancialAnalyzer
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDatePickerField
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.ProspectFinancialInputsCard
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIndigo
import com.example.ui.viewmodel.FocusViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AddProspectScreen(
    onCheckDuplicatePhone: suspend (String) -> PhoneRegistryEntry?,
    onSaveProspect: (
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        comment: String
    ) -> Unit,
    onBack: () -> Unit,
    onSaveProspectWithFinance: ((
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        comment: String,
        monthlyIncome: Double,
        maritalStatus: String,
        familyMembers: Long,
        childrenCount: Long
    ) -> Unit)? = null,
    agentAge: Int = 0,
    onSaveProspectWithPriority: ((
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        comment: String,
        monthlyIncome: Double,
        maritalStatus: String,
        familyMembers: Long,
        childrenCount: Long,
        familyResponsibilityStatus: String,
        meetingAccessibility: String
    ) -> Unit)? = null
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var nameField1 by remember { mutableStateOf("") }
    var nameField2 by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }

    val phoneInputs = remember { mutableStateListOf("") }
    var duplicateEntry by remember { mutableStateOf<PhoneRegistryEntry?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    val occupations = listOf("চাকরী", "ব্যাবসা", "গৃহিণী", "হস্তশিল্প", "কৃষিকাজ", "উদ্যোক্তা", "অন্যান্য")
    var occupation by remember { mutableStateOf("") }
    var occupationExpanded by remember { mutableStateOf(false) }
    var occupationDetail by remember { mutableStateOf("") }

    val statusOptions = listOf(
        "LEAD" to "লিড",
        "PLAN_SHOWN" to "প্ল্যান শো",
        "PROPOSAL_COMPLETE" to "প্রপোজাল কমপ্লিট",
        "CUSTOMER" to "কাস্টমার",
        "TEAM_MEMBER" to "টিম মেম্বার"
    )
    var status by remember { mutableStateOf("LEAD") }
    var statusExpanded by remember { mutableStateOf(false) }

    var ageText by remember { mutableStateOf("") }
    var agePopupMessage by remember { mutableStateOf<String?>(null) }
    var ageFieldHadFocus by remember { mutableStateOf(false) }
    var conversionBlockedStatus by remember { mutableStateOf<String?>(null) }

    var followUpDateIso by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    val visitTypes = listOf("সরাসরি", "অপরিচিত", "মোবাইলে", "পূর্ব পরিচিত", "অন্যান্য")
    var visitType by remember { mutableStateOf("") }
    var visitTypeExpanded by remember { mutableStateOf(false) }
    var visitTypeOther by remember { mutableStateOf("") }

    val visitAreas = listOf("গ্রাম/ মহল্লা", "থানা/জেলা শহর", "অভিজাত এলাকা", "বানিজ্যিক এলাকা", "অফিস পাড়া", "দোকান/রাস্তা")
    var visitArea by remember { mutableStateOf("") }
    var visitAreaExpanded by remember { mutableStateOf(false) }

    var meetingPlace by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    var monthlyIncomeText by remember { mutableStateOf("") }
    var maritalStatus by remember { mutableStateOf("") }
    var familyMembersText by remember { mutableStateOf(BangladeshTime.toBengaliDigits(ProspectFinancialAnalyzer.DEFAULT_FAMILY_MEMBERS.toString())) }
    var childrenCountText by remember { mutableStateOf(BangladeshTime.toBengaliDigits(ProspectFinancialAnalyzer.DEFAULT_CHILDREN_COUNT.toString())) }
    var familyResponsibilityStatus by remember { mutableStateOf(FamilyResponsibilityOption.BACHELOR_NO_BURDEN.code) }
    var meetingAccessibility by remember { mutableStateOf(MeetingAccessibilityOption.MEDIUM.code) }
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
                    "এই প্রস্পেক্ট আগে থেকে ${dup.ownerName} ব্যবহার করছেন।\n" +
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

    conversionBlockedStatus?.let { blockedStatus ->
        AlertDialog(
            onDismissRequest = { conversionBlockedStatus = null },
            title = { Text("প্রপোজাল তথ্য প্রয়োজন", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "প্রপোজাল এর সকল তথ্য (১০টি অপশন) পূরণ না থাকার কারণে সরাসরি ${FocusViewModel.statusLabelBn(blockedStatus)} হিসেবে সংরক্ষণ করা যাচ্ছে না। অনুগ্রহ করে প্রথমে লিড, প্ল্যান শো অথবা প্রপোজাল কমপ্লিট স্ট্যাটাসে যুক্ত করুন।"
                )
            },
            confirmButton = {
                Button(
                    onClick = { conversionBlockedStatus = null },
                    modifier = Modifier.testTag("add_proposal_required_ok_button")
                ) { Text("বুঝেছি") }
            },
            modifier = Modifier.testTag("add_proposal_required_dialog")
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("নতুন প্রস্পেক্ট যুক্ত করুন") },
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
                                .testTag("add_name_1")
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
                                .testTag("add_name_2")
                        )
                    }
                    if (nameError != null) {
                        Text(nameError!!, color = FocusDangerRed, style = MaterialTheme.typography.bodySmall)
                    }

                    phoneInputs.forEachIndexed { idx, value ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FocusOutlinedTextField(
                                value = value,
                                onValueChange = { raw ->
                                    val formatted = BdPhoneUtils.formatStrictTypingInput(raw, displayBengali = true)
                                    val rawDigits = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                                    if (rawDigits.isNotEmpty() &&
                                        !rawDigits.startsWith("8801") &&
                                        !(rawDigits.length == 1 && rawDigits[0] == '0') &&
                                        !(rawDigits.length >= 2 && rawDigits.startsWith("01"))
                                    ) {
                                        phoneError = "মোবাইল নাম্বার অবশ্যই ০১ দিয়ে শুরু হতে হবে (০১XXX-XXXXXX)"
                                    } else {
                                        phoneError = null
                                    }
                                    phoneInputs[idx] = formatted
                                    val norm = BdPhoneUtils.normalize(formatted)
                                    if (norm.length == 11 && norm.startsWith("01")) {
                                        scope.launch {
                                            val dup = onCheckDuplicatePhone(norm)
                                            if (dup != null) {
                                                duplicateEntry = dup
                                                phoneInputs[idx] = ""
                                            }
                                        }
                                    }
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
                                    .testTag("add_phone_$idx")
                            )
                            if (phoneInputs.size > 1) {
                                IconButton(
                                    onClick = { phoneInputs.removeAt(idx) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "নাম্বার মুছুন", tint = FocusDangerRed)
                                }
                            }
                        }
                    }
                    if (phoneError != null) {
                        Text(phoneError!!, color = FocusDangerRed, style = MaterialTheme.typography.bodySmall)
                    }

                    val isLastPhoneComplete = phoneInputs.isNotEmpty() && BdPhoneUtils.isValidBdMobile(phoneInputs.last())
                    if (isLastPhoneComplete) {
                        OutlinedButton(
                            onClick = { phoneInputs.add("") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("add_more_phone_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("আরো নাম্বার যুক্ত করুন")
                        }
                    }

                    // Occupation & Status SIDE-BY-SIDE Row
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
                            fieldTestTag = "add_occupation_dropdown",
                            modifier = Modifier.weight(1f)
                        )

                        FocusOutlinedDropdownField(
                            label = "স্ট্যাটাস",
                            value = statusOptions.firstOrNull { it.first == status }?.second ?: "লিড",
                            options = statusOptions.map { it.second },
                            onOptionSelected = { label ->
                                status = statusOptions.firstOrNull { it.second == label }?.first ?: "LEAD"
                            },
                            fieldTestTag = "add_status_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (occupation in listOf("চাকরী", "ব্যাবসা", "অন্যান্য")) {
                        val detailLabel = when (occupation) {
                            "চাকরী" -> "কোথায় ও কী চাকরী করেন?"
                            "ব্যাবসা" -> "কী ব্যবসা করেন এবং কোথায়?"
                            else -> "কী পেশা এবং কোথায় কাজ করেন?"
                        }
                        FocusOutlinedTextField(
                            value = occupationDetail,
                            onValueChange = { occupationDetail = it },
                            label = { Text(detailLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("add_occupation_detail_input")
                        )
                    }
                }
            }

            // Section 2: Follow-up & Meeting Details Card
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

                    // Age & Follow-Up Date SIDE-BY-SIDE Row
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
                                .testTag("add_age_input")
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
                            fieldTestTag = "add_followup_date_picker",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FocusOutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("ঠিকানা") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                    )

                    // Visit Type & Visit Area SIDE-BY-SIDE Row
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
                            fieldTestTag = "add_visit_type_dropdown",
                            modifier = Modifier.weight(1f)
                        )

                        FocusOutlinedDropdownField(
                            label = "পরিদর্শনের এলাকা",
                            value = visitArea,
                            options = visitAreas,
                            onOptionSelected = { visitArea = it },
                            fieldTestTag = "add_visit_area_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (visitType == "অন্যান্য") {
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
                    )

                    FocusOutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("মন্তব্য") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("add_comment_input")
                    )
                }
            }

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

            var isSaving by remember { mutableStateOf(false) }
            Button(
                onClick = {
                    if (isSaving) return@Button
                    val dualError = BdPhoneUtils.validateDualNames(nameField1, nameField2)
                    if (dualError != null) {
                        nameError = dualError
                        return@Button
                    }
                    val validPhones = phoneInputs.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                    val normPhones = validPhones.map { BdPhoneUtils.normalize(it) }.distinct()
                    if (validPhones.isEmpty() || normPhones.any { !BdPhoneUtils.isValidBdMobile(it) }) {
                        phoneError = "কমপক্ষে একটি সঠিক ১১ সংখ্যার মোবাইল নাম্বার (০১XXX-XXXXXX) লিখুন"
                        return@Button
                    }

                    if (ProspectPipelinePolicy.isConversionStatus(status)) {
                        conversionBlockedStatus = status
                        return@Button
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
                    val ageNum = (BangladeshTime.toEnglishDigits(ageText).toIntOrNull() ?: 0).coerceIn(0, 120)

                    scope.launch {
                        isSaving = true
                        try {
                            for (norm in normPhones) {
                                val dup = onCheckDuplicatePhone(norm)
                                if (dup != null) {
                                    duplicateEntry = dup
                                    return@launch
                                }
                            }
                            val priorityCb = onSaveProspectWithPriority
                            val finCb = onSaveProspectWithFinance
                            if (priorityCb != null) {
                                priorityCb(
                                    primaryName,
                                    secondaryName,
                                    validPhones,
                                    normPhones,
                                    occupation,
                                    occupationDetail,
                                    status,
                                    ageNum,
                                    followUpDateIso,
                                    address,
                                    visitType,
                                    visitTypeOther,
                                    visitArea,
                                    meetingPlace,
                                    comment,
                                    incomeVal,
                                    maritalStatus,
                                    membersVal.toLong(),
                                    childrenVal.toLong(),
                                    familyResponsibilityStatus,
                                    meetingAccessibility
                                )
                            } else if (finCb != null) {
                                finCb(
                                    primaryName,
                                    secondaryName,
                                    validPhones,
                                    normPhones,
                                    occupation,
                                    occupationDetail,
                                    status,
                                    ageNum,
                                    followUpDateIso,
                                    address,
                                    visitType,
                                    visitTypeOther,
                                    visitArea,
                                    meetingPlace,
                                    comment,
                                    incomeVal,
                                    maritalStatus,
                                    membersVal.toLong(),
                                    childrenVal.toLong()
                                )
                            } else {
                                onSaveProspect(
                                    primaryName,
                                    secondaryName,
                                    validPhones,
                                    normPhones,
                                    occupation,
                                    occupationDetail,
                                    status,
                                    ageNum,
                                    followUpDateIso,
                                    address,
                                    visitType,
                                    visitTypeOther,
                                    visitArea,
                                    meetingPlace,
                                    comment
                                )
                            }
                        } finally {
                            isSaving = false
                        }
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("add_prospect_save_button")
            ) {
                Text(
                    text = if (isSaving) "সংরক্ষণ হচ্ছে..." else "প্রস্পেক্ট সংরক্ষণ করুন",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
