package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Prospect
import com.example.domain.prospect.CustomExpenseItem
import com.example.domain.prospect.ExpenseCategoryBreakdown
import com.example.domain.prospect.ProspectFinancialAnalyzer
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import kotlin.math.abs

private data class DonutSliceEntry(
    val label: String,
    val amount: Long,
    val color: Color,
    val builtIn: ExpenseCategoryBreakdown? = null,
    val custom: CustomExpenseItem? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProspectAnalysisScreen(
    prospect: Prospect?,
    onBack: () -> Unit,
    onEditProspect: (Prospect) -> Unit,
    onSaveOverrides: (Prospect, Map<String, Double>, Double) -> Unit = { _, _, _ -> }
) {
    BackHandler(onBack = onBack)

    if (prospect == null || !ProspectFinancialAnalyzer.hasAnalysisData(prospect)) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("আর্থিক বিশ্লেষণ") },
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
                    .padding(pad)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (prospect == null) "তথ্য লোড হচ্ছে..." else "এই প্রস্পেক্টের মাসিক আয় ও পারিবারিক তথ্য এখনো যুক্ত করা হয়নি।",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                if (prospect != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { onEditProspect(prospect) },
                        colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo)
                    ) {
                        Text("তথ্য যুক্ত করুন", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    var localOverrides by remember(prospect.id, prospect.expenseOverrides) {
        mutableStateOf(prospect.expenseOverrides)
    }
    var editingCategory by remember { mutableStateOf<ExpenseCategoryBreakdown?>(null) }
    var editingAmountInput by remember { mutableStateOf("") }

    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var editingCustomExpense by remember { mutableStateOf<CustomExpenseItem?>(null) }
    var customNameInput by remember { mutableStateOf("") }
    var customAmountInput by remember { mutableStateOf("") }
    var customFormError by remember { mutableStateOf<String?>(null) }

    val safeEmergencyStored = prospect.emergencyExpenseAmount.takeIf { it >= 0.0 }
        ?: ProspectFinancialAnalyzer.DEFAULT_EMERGENCY_EXPENSE

    val analysis = remember(prospect, localOverrides) {
        ProspectFinancialAnalyzer.analyzeProspect(
            prospect = prospect,
            overrideMap = localOverrides,
            includeEmergency = false,
            emergencyAmount = safeEmergencyStored
        )
    }

    val maritalLabel = when (prospect.maritalStatus) {
        "MARRIED" -> "বিবাহিত"
        "SINGLE" -> "সিঙ্গেল"
        else -> "উল্লেখ নেই"
    }

    // Add / Edit Custom Expense Dialog
    if (showAddExpenseDialog || editingCustomExpense != null) {
        val isEditing = editingCustomExpense != null
        AlertDialog(
            onDismissRequest = {
                showAddExpenseDialog = false
                editingCustomExpense = null
                customFormError = null
            },
            title = {
                Text(
                    text = if (isEditing) "খরচ সম্পাদনা করুন" else "নতুন খরচ যোগ করুন",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FocusOutlinedTextField(
                        value = customNameInput,
                        onValueChange = {
                            customNameInput = it.take(50)
                            customFormError = null
                        },
                        label = { Text("খরচের নাম *") },
                        placeholder = { Text("যেমন: কিস্তি, ওষুধ, গ্যাস") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analysis_custom_expense_name_input")
                    )
                    FocusOutlinedTextField(
                        value = customAmountInput,
                        onValueChange = { raw ->
                            val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                            customAmountInput = BangladeshTime.toBengaliDigits(clean)
                            customFormError = null
                        },
                        label = { Text("খরচের পরিমাণ (টাকায়) *") },
                        placeholder = { Text("যেমন: ৩০০০") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analysis_custom_expense_amount_input")
                    )
                    if (!customFormError.isNullOrBlank()) {
                        Text(
                            text = customFormError!!,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = FocusDangerRed
                        )
                    }
                    if (isEditing) {
                        val target = editingCustomExpense!!
                        OutlinedButton(
                            onClick = {
                                val updated = localOverrides.toMutableMap().apply { remove(target.key) }
                                localOverrides = updated
                                onSaveOverrides(prospect, updated, safeEmergencyStored)
                                editingCustomExpense = null
                                customFormError = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FocusDangerRed),
                            border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("analysis_custom_expense_delete")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "মুছে ফেলুন", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("এই খরচটি মুছে ফেলুন", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = customNameInput.trim()
                        val amountNum = BangladeshTime.toEnglishDigits(customAmountInput)
                            .filter { it.isDigit() }
                            .toDoubleOrNull() ?: 0.0
                        when {
                            cleanName.isBlank() -> customFormError = "খরচের নাম লিখুন।"
                            amountNum <= 0.0 -> customFormError = "সঠিক খরচের পরিমাণ (০-এর বেশি) লিখুন।"
                            else -> {
                                val newKey = ProspectFinancialAnalyzer.customExpenseKey(cleanName)
                                val updated = localOverrides.toMutableMap().apply {
                                    editingCustomExpense?.let { old ->
                                        if (old.key != newKey) remove(old.key)
                                    }
                                    put(newKey, amountNum)
                                }
                                localOverrides = updated
                                onSaveOverrides(prospect, updated, safeEmergencyStored)
                                showAddExpenseDialog = false
                                editingCustomExpense = null
                                customNameInput = ""
                                customAmountInput = ""
                                customFormError = null
                            }
                        }
                    },
                    modifier = Modifier.testTag("analysis_custom_expense_confirm")
                ) {
                    Text(if (isEditing) "আপডেট করুন" else "যোগ করুন")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddExpenseDialog = false
                        editingCustomExpense = null
                        customFormError = null
                    }
                ) {
                    Text("বাতিল")
                }
            }
        )
    }

    editingCategory?.let { item ->
        AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text("${item.category.labelBn} — ম্যানুয়াল পরিবর্তন", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "অটো-হিসাব: ${ProspectFinancialAnalyzer.formatBdtBn(item.autoAmount)} (${item.baseFormulaBn})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FocusOutlinedTextField(
                        value = editingAmountInput,
                        onValueChange = { raw ->
                            val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                            editingAmountInput = BangladeshTime.toBengaliDigits(clean)
                        },
                        label = { Text("নতুন খরচ (টাকায়)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analysis_override_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val valNum = BangladeshTime.toEnglishDigits(editingAmountInput)
                            .filter { it.isDigit() }
                            .toDoubleOrNull()
                        if (valNum != null && valNum >= 0.0) {
                            val updated = localOverrides.toMutableMap().apply {
                                put(item.category.key, valNum)
                            }
                            localOverrides = updated
                            onSaveOverrides(prospect, updated, safeEmergencyStored)
                        }
                        editingCategory = null
                    },
                    modifier = Modifier.testTag("analysis_override_confirm")
                ) {
                    Text("প্রয়োগ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCategory = null }) {
                    Text("বাতিল")
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text("আর্থিক বিশ্লেষণ", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${prospect.namePrimary} • $maritalLabel • সদস্য ${BangladeshTime.toBengaliDigits(analysis.familyMembers.toString())} জন • সন্তান ${BangladeshTime.toBengaliDigits(analysis.childrenCount.toString())} জন",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("analysis_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                },
                actions = {
                    if (analysis.hasAnyOverride) {
                        TextButton(
                            onClick = {
                                localOverrides = emptyMap()
                                onSaveOverrides(prospect, emptyMap(), safeEmergencyStored)
                            },
                            modifier = Modifier.testTag("analysis_reset_all_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "রিসেট", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("রিসেট", fontWeight = FontWeight.Bold)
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
            // 1. Primary Deficit / Surplus Status Alert Card (strictly based on balance < 0)
            val statusBg = if (analysis.isDeficit) FocusDangerRed else FocusIncomeGreen
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = statusBg.copy(alpha = 0.12f)),
                border = BorderStroke(1.2.dp, statusBg.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analysis_status_alert_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (analysis.isDeficit) {
                            "প্রতি মাসে ক্ষতিতে / লসে আছেন"
                        } else {
                            "প্রতি মাসে সম্ভাব্য উদ্বৃত্ত / সঞ্চয়যোগ্য: ${ProspectFinancialAnalyzer.formatBdtBn(analysis.balance)}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusBg
                    )
                    Text(
                        text = if (analysis.isDeficit) {
                            "মাসিক ঘাটতি: ${ProspectFinancialAnalyzer.formatBdtBn(abs(analysis.balance))} (খরচ আয়ের চেয়ে বেশি)"
                        } else {
                            "বীমা প্রিমিয়ামের জন্য মাসিক আনুমানিক সঞ্চয় সক্ষমতা"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 2. Summary Grid (Total Income, Total Expense, Growth %, Balance)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnalysisSummaryTile(
                    label = "মাসিক আয়",
                    value = ProspectFinancialAnalyzer.formatBdtBn(analysis.monthlyIncome),
                    accent = FocusIndigo,
                    modifier = Modifier.weight(1f)
                )
                AnalysisSummaryTile(
                    label = "মোট খরচ",
                    value = ProspectFinancialAnalyzer.formatBdtBn(analysis.totalExpense),
                    accent = FocusOrange,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnalysisSummaryTile(
                    label = "বৃদ্ধির হার",
                    value = "+${ProspectFinancialAnalyzer.formatPercentBn(analysis.increasePercent)}",
                    accent = Color(0xFF7B1FA2),
                    modifier = Modifier.weight(1f)
                )
                AnalysisSummaryTile(
                    label = if (!analysis.isDeficit) "উদ্বৃত্ত" else "ঘাটতি / লস",
                    value = ProspectFinancialAnalyzer.formatBdtBn(abs(analysis.balance)),
                    accent = if (analysis.isDeficit) FocusDangerRed else FocusIncomeGreen,
                    modifier = Modifier.weight(1f)
                )
            }

            // 3. Donut Chart Card with "+" Add Custom Expense Button & BDT-amount legend
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "আয়-ব্যয় ডোনাট চার্ট",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = {
                                editingCustomExpense = null
                                customNameInput = ""
                                customAmountInput = ""
                                customFormError = null
                                showAddExpenseDialog = true
                            },
                            modifier = Modifier.testTag("analysis_add_custom_expense_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = FocusIndigo.copy(alpha = 0.14f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "নতুন খরচ যোগ করুন",
                                        tint = FocusIndigo,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    val chartSlices = remember(analysis) {
                        buildList {
                            analysis.categories.forEach { cat ->
                                if (cat.finalAmount > 0L) {
                                    add(
                                        DonutSliceEntry(
                                            label = cat.category.labelBn,
                                            amount = cat.finalAmount,
                                            color = Color(cat.category.colorHex),
                                            builtIn = cat
                                        )
                                    )
                                }
                            }
                            analysis.customExpenses.forEach { cust ->
                                if (cust.amount > 0L) {
                                    add(
                                        DonutSliceEntry(
                                            label = cust.nameBn,
                                            amount = cust.amount,
                                            color = Color(cust.colorHex),
                                            custom = cust
                                        )
                                    )
                                }
                            }
                            if (analysis.balance > 0L) {
                                add(
                                    DonutSliceEntry(
                                        label = "উদ্বৃত্ত / সঞ্চয়",
                                        amount = analysis.balance,
                                        color = FocusIncomeGreen
                                    )
                                )
                            }
                        }
                    }
                    val totalSliceValue = remember(chartSlices) {
                        chartSlices.sumOf { it.amount.toDouble() }.toFloat().coerceAtLeast(1f)
                    }

                    Box(
                        modifier = Modifier.size(216.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 30.dp.toPx()
                            val inset = strokeWidth / 2f
                            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                            val topLeft = Offset(inset, inset)
                            var startAngle = -90f
                            chartSlices.forEach { slice ->
                                val sweep = (slice.amount.toFloat() / totalSliceValue) * 360f
                                if (sweep > 0.2f) {
                                    drawArc(
                                        color = slice.color,
                                        startAngle = startAngle,
                                        sweepAngle = (sweep - 1.2f).coerceAtLeast(0.4f),
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                    )
                                    startAngle += sweep
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "মাসিক আয়:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = ProspectFinancialAnalyzer.formatBdtBn(analysis.monthlyIncome),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Legend showing exact BDT amounts (NOT %) — tappable to edit/delete
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chartSlices.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { slice ->
                                    val isInteractive = slice.builtIn != null || slice.custom != null
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (slice.custom != null) slice.color.copy(alpha = 0.08f) else Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(
                                                if (isInteractive) {
                                                    Modifier.clickable {
                                                        when {
                                                            slice.custom != null -> {
                                                                editingCustomExpense = slice.custom
                                                                customNameInput = slice.custom.nameBn
                                                                customAmountInput = BangladeshTime.toBengaliDigits(slice.custom.amount.toString())
                                                                customFormError = null
                                                            }
                                                            slice.builtIn != null -> {
                                                                editingCategory = slice.builtIn
                                                                editingAmountInput = BangladeshTime.toBengaliDigits(slice.builtIn.finalAmount.toString())
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(slice.color)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = slice.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = ProspectFinancialAnalyzer.formatBdtBn(slice.amount),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Text(
                        text = "কোনো খরচে ট্যাপ করে পরিবর্তন বা কাস্টম খরচ মুছতে পারবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun AnalysisSummaryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.08f)),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
