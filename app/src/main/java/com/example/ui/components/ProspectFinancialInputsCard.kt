package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.prospect.FamilyResponsibilityOption
import com.example.domain.prospect.MeetingAccessibilityOption
import com.example.domain.prospect.ProspectFinancialAnalyzer
import com.example.domain.prospect.ProspectPriorityScorer
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusWarningAmber

/**
 * Shared financial, family responsibility, meeting accessibility & live priority scoring card
 * used by both AddProspectScreen and EditProspectScreen.
 */
@Composable
fun ProspectFinancialInputsCard(
    monthlyIncomeText: String,
    onMonthlyIncomeChange: (String) -> Unit,
    maritalStatus: String,
    onMaritalStatusChange: (String) -> Unit,
    familyMembersText: String,
    onFamilyMembersChange: (String) -> Unit,
    childrenCountText: String,
    onChildrenCountChange: (String) -> Unit,
    validationError: String? = null,
    modifier: Modifier = Modifier,
    familyResponsibilityStatus: String = "",
    onFamilyResponsibilityChange: (String) -> Unit = {},
    meetingAccessibility: String = "",
    onMeetingAccessibilityChange: (String) -> Unit = {},
    agentAge: Int = 0,
    prospectAge: Int = 0
) {
    val incomeVal = BangladeshTime.toEnglishDigits(monthlyIncomeText).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
    val membersVal = BangladeshTime.toEnglishDigits(familyMembersText).filter { it.isDigit() }.toIntOrNull()
        ?: ProspectFinancialAnalyzer.DEFAULT_FAMILY_MEMBERS
    val childrenVal = BangladeshTime.toEnglishDigits(childrenCountText).filter { it.isDigit() }.toIntOrNull()
        ?: ProspectFinancialAnalyzer.DEFAULT_CHILDREN_COUNT

    val selectedFamilyOption = remember(familyResponsibilityStatus, maritalStatus, childrenVal, membersVal) {
        FamilyResponsibilityOption.fromCode(familyResponsibilityStatus)
            ?: when {
                maritalStatus.equals("MARRIED", ignoreCase = true) && childrenVal >= 2 -> FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN
                maritalStatus.equals("MARRIED", ignoreCase = true) && childrenVal == 1 -> FamilyResponsibilityOption.MARRIED_ONE_CHILD
                maritalStatus.equals("MARRIED", ignoreCase = true) -> FamilyResponsibilityOption.MARRIED_NO_CHILDREN
                membersVal >= 2 -> FamilyResponsibilityOption.BACHELOR_WITH_FAMILY
                else -> FamilyResponsibilityOption.BACHELOR_NO_BURDEN
            }
    }
    val selectedMeetingOption = remember(meetingAccessibility) {
        MeetingAccessibilityOption.fromCode(meetingAccessibility) ?: MeetingAccessibilityOption.MEDIUM
    }

    val liveError = validationError ?: ProspectFinancialAnalyzer.validateFinancialInputs(
        monthlyIncome = incomeVal,
        familyMembers = membersVal,
        childrenCount = childrenVal
    )
    val livePreview = remember(incomeVal, maritalStatus, membersVal, childrenVal, liveError) {
        if (incomeVal > 0.0 && liveError == null) {
            ProspectFinancialAnalyzer.analyze(
                monthlyIncome = incomeVal,
                maritalStatus = maritalStatus,
                familyMembers = membersVal,
                childrenCount = childrenVal
            )
        } else null
    }
    val priorityPreview = remember(agentAge, prospectAge, incomeVal, selectedFamilyOption, selectedMeetingOption) {
        if (prospectAge > 0 || incomeVal > 0.0) {
            ProspectPriorityScorer.score(
                agentAge = agentAge,
                prospectAge = prospectAge,
                monthlyIncomeBdt = incomeVal,
                familyOption = selectedFamilyOption,
                meetingOption = selectedMeetingOption
            )
        } else null
    }

    Card(
        modifier = modifier.fillMaxWidth(),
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
                text = "আর্থিক, পারিবারিক ও প্রায়োরিটি তথ্য",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = FocusIndigo
            )

            // 1. মাসিক আয়
            FocusOutlinedTextField(
                value = monthlyIncomeText,
                onValueChange = { raw ->
                    val digitsOnly = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(10)
                    onMonthlyIncomeChange(BangladeshTime.toBengaliDigits(digitsOnly))
                },
                label = { Text("মাসিক আয় (৳)") },
                placeholder = { Text("যেমন: ৩৫০০০") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prospect_monthly_income_input")
            )

            // 2. বৈবাহিক অবস্থা
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "বৈবাহিক অবস্থা",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf("MARRIED" to "বিবাহিত", "SINGLE" to "সিঙ্গেল").forEach { (code, label) ->
                        val selected = maritalStatus == code
                        FilterChip(
                            selected = selected,
                            onClick = { onMaritalStatusChange(code) },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("prospect_marital_${code.lowercase()}")
                        )
                    }
                }
            }

            // 3 & 4. পরিবারের মোট সদস্য সংখ্যা & সন্তানের সংখ্যা
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FocusOutlinedTextField(
                    value = familyMembersText,
                    onValueChange = { raw ->
                        val digitsOnly = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(2)
                        onFamilyMembersChange(BangladeshTime.toBengaliDigits(digitsOnly))
                        val nextMembers = digitsOnly.toIntOrNull()
                        if (nextMembers != null) {
                            val maxChild = ProspectFinancialAnalyzer.maxAllowedChildren(nextMembers.coerceAtLeast(1))
                            val curChild = BangladeshTime.toEnglishDigits(childrenCountText).filter { it.isDigit() }.toIntOrNull() ?: 0
                            if (nextMembers <= 1 || curChild > maxChild) {
                                onChildrenCountChange(BangladeshTime.toBengaliDigits(maxChild.coerceAtMost(curChild).toString()))
                            }
                        }
                    },
                    label = { Text("মোট সদস্য") },
                    placeholder = { Text("২") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("prospect_family_members_input")
                )

                FocusOutlinedTextField(
                    value = childrenCountText,
                    onValueChange = { raw ->
                        val digitsOnly = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(2)
                        if (digitsOnly.isEmpty()) {
                            onChildrenCountChange("")
                        } else {
                            val desired = digitsOnly.toIntOrNull() ?: 0
                            val clampedMembers = membersVal.coerceAtLeast(1)
                            val clamped = desired.coerceIn(0, ProspectFinancialAnalyzer.maxAllowedChildren(clampedMembers))
                            onChildrenCountChange(BangladeshTime.toBengaliDigits(clamped.toString()))
                        }
                    },
                    label = { Text("সন্তানের সংখ্যা") },
                    placeholder = { Text("০") },
                    enabled = membersVal > 1,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("prospect_children_count_input")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            // 5. পরিবার ও দায়িত্ব (৫টি নির্ধারিত অপশন — প্রায়োরিটি স্কোরিং)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "পরিবার ও দায়িত্ব",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FamilyResponsibilityOption.entries.forEach { option ->
                    val selected = selectedFamilyOption == option
                    val tint = if (selected) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) FocusIndigo.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(if (selected) 1.2.dp else 0.6.dp, tint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                onFamilyResponsibilityChange(option.code)
                                when (option) {
                                    FamilyResponsibilityOption.BACHELOR_NO_BURDEN,
                                    FamilyResponsibilityOption.BACHELOR_WITH_FAMILY -> {
                                        if (maritalStatus != "SINGLE") onMaritalStatusChange("SINGLE")
                                    }
                                    FamilyResponsibilityOption.MARRIED_NO_CHILDREN,
                                    FamilyResponsibilityOption.MARRIED_ONE_CHILD,
                                    FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN -> {
                                        if (maritalStatus != "MARRIED") onMaritalStatusChange("MARRIED")
                                    }
                                }
                            }
                            .testTag("prospect_family_${option.code.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = option.labelBn,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) FocusIndigo else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "+${BangladeshTime.toBengaliDigits(option.points.toString())}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }

            // 6. সাক্ষাতের সহজলভ্যতা (৩টি নির্ধারিত অপশন — প্রায়োরিটি স্কোরিং)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "সাক্ষাতের সহজলভ্যতা",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MeetingAccessibilityOption.entries.forEach { option ->
                        val selected = selectedMeetingOption == option
                        val tint = if (selected) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) FocusIndigo.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(if (selected) 1.2.dp else 0.6.dp, tint),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { onMeetingAccessibilityChange(option.code) }
                                .testTag("prospect_meeting_${option.code.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = option.labelBn,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) FocusIndigo else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "+${BangladeshTime.toBengaliDigits(option.points.toString())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (liveError != null && (monthlyIncomeText.isNotBlank() || familyMembersText.isNotBlank() || childrenCountText.isNotBlank())) {
                Text(
                    text = liveError,
                    color = FocusDangerRed,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }

            if (livePreview != null) {
                val previewColor = if (livePreview.isDeficit) FocusDangerRed else FocusIncomeGreen
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = previewColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, previewColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (livePreview.isDeficit) "সম্ভাব্য ঘাটতি" else "সম্ভাব্য উদ্বৃত্ত",
                            style = MaterialTheme.typography.labelMedium,
                            color = previewColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = ProspectFinancialAnalyzer.formatBdtBn(livePreview.balance, showSign = true),
                            style = MaterialTheme.typography.titleSmall,
                            color = previewColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Live Priority Score Preview
            if (priorityPreview != null) {
                if (!priorityPreview.isValid && prospectAge > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FocusDangerRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("priority_score_error_banner")
                    ) {
                        Text(
                            text = priorityPreview.errorMessageBn.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = FocusDangerRed,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                } else if (priorityPreview.isValid && priorityPreview.grade != null) {
                    val gradeColor = Color(priorityPreview.grade.colorHex)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = gradeColor.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("priority_score_preview_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = gradeColor
                                    ) {
                                        Text(
                                            text = priorityPreview.grade.code,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "প্রায়োরিটি স্কোর",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = priorityPreview.grade.titleBn,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = gradeColor
                                        )
                                    }
                                }
                                Text(
                                    text = ProspectPriorityScorer.formatScoreBn(priorityPreview.totalScore),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = gradeColor
                                )
                            }
                            Text(
                                text = "আয়: ${ProspectPriorityScorer.formatSignedPointsBn(priorityPreview.incomePoints)} • " +
                                    "বয়স: ${ProspectPriorityScorer.formatSignedPointsBn(priorityPreview.agePoints.toDouble())} • " +
                                    "পরিবার: ${ProspectPriorityScorer.formatSignedPointsBn(priorityPreview.familyPoints.toDouble())} • " +
                                    "সাক্ষাৎ: ${ProspectPriorityScorer.formatSignedPointsBn(priorityPreview.meetingPoints.toDouble())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            priorityPreview.warningMessageBn?.let { warn ->
                                Text(
                                    text = warn,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FocusWarningAmber
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
