package com.example.domain.prospect

import com.example.data.model.Prospect
import com.example.domain.time.BangladeshTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

enum class ExpenseCategoryKey(
    val key: String,
    val labelBn: String,
    val colorHex: Long
) {
    FOOD("FOOD", "খাদ্য", 0xFFE53935),
    HOUSING("HOUSING", "বাসস্থান", 0xFF5E35B1),
    EDUCATION("EDUCATION", "শিক্ষা", 0xFF1E88E5),
    TRANSPORT("TRANSPORT", "যাতায়াত", 0xFF00ACC1),
    CLOTHING("CLOTHING", "বস্ত্র", 0xFFFB8C00),
    MEDICAL("MEDICAL", "চিকিৎসা", 0xFF43A047),
    BILLS("BILLS", "বিল (বিদ্যুৎ, গ্যাস ও মোবাইল)", 0xFF8E24AA),
    ENTERTAINMENT("ENTERTAINMENT", "বিনোদন বা হাত খরচ", 0xFFD81B60);

    companion object {
        fun fromKey(key: String): ExpenseCategoryKey? =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
    }
}

data class ExpenseCategoryBreakdown(
    val category: ExpenseCategoryKey,
    val baseFormulaBn: String,
    val baseAmount: Long,
    val autoAmount: Long,
    val finalAmount: Long,
    val isOverridden: Boolean,
    val percentOfIncome: Double,
    val percentOfTotalExpense: Double
)

data class CustomExpenseItem(
    val key: String,
    val nameBn: String,
    val amount: Long,
    val colorHex: Long
)

data class FinancialAnalysisResult(
    val monthlyIncome: Long,
    val maritalStatus: String,
    val familyMembers: Int,
    val childrenCount: Int,
    val extraIncome: Long,
    val increasePercent: Double,
    val multiplier: Double,
    val baseTotalExpense: Long,
    val autoTotalExpense: Long,
    val customTotalExpense: Long = 0L,
    val totalExpense: Long,
    val balance: Long, // positive = surplus, negative = deficit
    val isDeficit: Boolean, // strictly true only when balance < 0 (totalExpense > monthlyIncome)
    val statusHeadlineBn: String,
    val categories: List<ExpenseCategoryBreakdown>, // Education omitted when childrenCount == 0
    val customExpenses: List<CustomExpenseItem> = emptyList(),
    val hasAnyOverride: Boolean,
    val includeEmergency: Boolean,
    val emergencyAmount: Long,
    val balanceAfterEmergency: Long,
    val isDeficitAfterEmergency: Boolean
)

enum class ImportanceLevel(
    val labelBn: String,
    val colorHex: Long,
    val score: Int
) {
    HIGH("অতি গুরুত্বপূর্ণ", 0xFFD32F2F, 3),
    IMPORTANT("গুরুত্বপূর্ণ", 0xFFEF6C00, 2),
    MEDIUM("মাঝারি", 0xFF1976D2, 1),
    NORMAL("সাধারণ", 0xFF546E7A, 0)
}

/**
 * Reusable Bangladesh-specific prospect household financial analyzer & importance evaluator.
 * Strictly follows:
 * - 8 base expense categories (income <= 30,000 BDT)
 * - Unlimited scaling above 30,000 BDT: +1% per 1,000 BDT (+10% per 10,000 BDT)
 * - Math.round() on every category before summing totalExpense
 * - Separate optional emergency expense alert (default 5,000 BDT)
 */
object ProspectFinancialAnalyzer {

    const val BASE_INCOME_THRESHOLD = 30_000.0
    const val DEFAULT_FAMILY_MEMBERS = 2
    const val DEFAULT_CHILDREN_COUNT = 0
    const val DEFAULT_EMERGENCY_EXPENSE = 5_000.0

    // Easily configurable base expense constants (BDT/month)
    const val FOOD_PER_MEMBER = 2_000.0
    const val HOUSING_1_MEMBER = 3_000.0
    const val HOUSING_2_MEMBERS = 3_000.0
    const val HOUSING_3_MEMBERS = 5_000.0
    const val HOUSING_4_MEMBERS = 8_000.0
    const val HOUSING_EXTRA_PER_MEMBER_ABOVE_4 = 2_000.0
    const val EDUCATION_PER_CHILD = 2_000.0
    const val TRANSPORT_PER_MEMBER = 750.0
    const val CLOTHING_PER_MEMBER = 500.0
    const val MEDICAL_PER_MEMBER = 500.0
    const val UTILITY_BILL_FIXED = 2_000.0
    const val ENTERTAINMENT_FIXED = 2_000.0
    const val CUSTOM_EXPENSE_PREFIX = "CUSTOM:"

    private val CUSTOM_PALETTE = listOf(
        0xFF00897B, 0xFF3949AB, 0xFF6D4C41, 0xFF039BE5, 0xFFC0CA33,
        0xFF7CB342, 0xFFF4511E, 0xFF546E7A, 0xFFAD1457, 0xFF6A1B9A
    )

    fun customExpenseKey(name: String): String =
        CUSTOM_EXPENSE_PREFIX + name.trim().take(60)

    fun isCustomExpenseKey(key: String): Boolean =
        key.startsWith(CUSTOM_EXPENSE_PREFIX)

    fun customExpenseLabel(key: String): String =
        key.removePrefix(CUSTOM_EXPENSE_PREFIX).trim()

    fun customExpenseColorHex(index: Int): Long =
        CUSTOM_PALETTE[index.coerceAtLeast(0) % CUSTOM_PALETTE.size]

    fun hasAnalysisData(prospect: Prospect?): Boolean {
        if (prospect == null) return false
        return prospect.monthlyIncome > 0.0 && prospect.familyMembers >= 1L
    }

    fun maxAllowedChildren(familyMembers: Int): Int =
        (familyMembers - 1).coerceAtLeast(0)

    fun validateFinancialInputs(
        monthlyIncome: Double,
        familyMembers: Int,
        childrenCount: Int
    ): String? = when {
        monthlyIncome < 0.0 -> "মাসিক আয় নেগেটিভ হতে পারবে না"
        familyMembers < 1 -> "পরিবারের মোট সদস্য সংখ্যা কমপক্ষে ১ হতে হবে"
        childrenCount < 0 -> "সন্তানের সংখ্যা নেগেটিভ হতে পারবে না"
        familyMembers == 1 && childrenCount > 0 -> "পরিবারের সদস্য ১ জন হলে সন্তানের সংখ্যা অবশ্যই ০ হবে"
        childrenCount >= familyMembers -> "সন্তানের সংখ্যা অবশ্যই মোট সদস্য সংখ্যার চেয়ে কম হতে হবে (সর্বোচ্চ ${BangladeshTime.toBengaliDigits(maxAllowedChildren(familyMembers).toString())} জন)"
        else -> null
    }

    fun housingBaseCost(familyMembers: Int): Double {
        val m = familyMembers.coerceAtLeast(1)
        return when (m) {
            1 -> HOUSING_1_MEMBER
            2 -> HOUSING_2_MEMBERS
            3 -> HOUSING_3_MEMBERS
            4 -> HOUSING_4_MEMBERS
            else -> HOUSING_4_MEMBERS + (m - 4) * HOUSING_EXTRA_PER_MEMBER_ABOVE_4
        }
    }

    fun analyze(
        monthlyIncome: Double,
        maritalStatus: String = "",
        familyMembers: Int = DEFAULT_FAMILY_MEMBERS,
        childrenCount: Int = DEFAULT_CHILDREN_COUNT,
        manualOverrides: Map<String, Double> = emptyMap(),
        includeEmergency: Boolean = false,
        emergencyAmount: Double = DEFAULT_EMERGENCY_EXPENSE
    ): FinancialAnalysisResult {
        val safeIncome = monthlyIncome.coerceAtLeast(0.0)
        val safeMembers = familyMembers.coerceAtLeast(1)
        val safeChildren = childrenCount.coerceIn(0, maxAllowedChildren(safeMembers))
        val safeEmergency = emergencyAmount.coerceAtLeast(0.0)

        val extraIncome = max(0.0, safeIncome - BASE_INCOME_THRESHOLD)
        val increasePercent = extraIncome / 1000.0
        val multiplier = 1.0 + (extraIncome / 100_000.0)

        data class RawCat(val key: ExpenseCategoryKey, val base: Double, val formulaBn: String)
        val membersBn = BangladeshTime.toBengaliDigits(safeMembers.toString())
        val childrenBn = BangladeshTime.toBengaliDigits(safeChildren.toString())
        val housingFormulaBn = when (safeMembers) {
            1 -> "১ জন (ফিক্সড)"
            2 -> "২ জন (ফিক্সড)"
            3 -> "৩ জন (ফিক্সড)"
            4 -> "৪ জন (ফিক্সড)"
            else -> {
                val extraBn = BangladeshTime.toBengaliDigits((safeMembers - 4).toString())
                "৪ জন ৳৮,০০০ + ($extraBn × ৳২,০০০)"
            }
        }

        val allRaw = listOf(
            RawCat(ExpenseCategoryKey.FOOD, safeMembers * FOOD_PER_MEMBER, "$membersBn জন × ৳২,০০০"),
            RawCat(ExpenseCategoryKey.HOUSING, housingBaseCost(safeMembers), housingFormulaBn),
            RawCat(ExpenseCategoryKey.EDUCATION, safeChildren * EDUCATION_PER_CHILD, "$childrenBn জন × ৳২,০০০"),
            RawCat(ExpenseCategoryKey.TRANSPORT, safeMembers * TRANSPORT_PER_MEMBER, "$membersBn জন × ৳৭৫০"),
            RawCat(ExpenseCategoryKey.CLOTHING, safeMembers * CLOTHING_PER_MEMBER, "$membersBn জন × ৳৫০০"),
            RawCat(ExpenseCategoryKey.MEDICAL, safeMembers * MEDICAL_PER_MEMBER, "$membersBn জন × ৳৫০০"),
            RawCat(ExpenseCategoryKey.BILLS, UTILITY_BILL_FIXED, "পরিবার প্রতি ফিক্সড"),
            RawCat(ExpenseCategoryKey.ENTERTAINMENT, ENTERTAINMENT_FIXED, "পরিবার প্রতি ফিক্সড")
        )

        val baseTotalLong = allRaw.sumOf { it.base.roundToLong() }
        val autoAmounts = allRaw.associate { it.key to (it.base * multiplier).roundToLong() }
        val autoTotalLong = autoAmounts.values.sum()

        var anyOverride = false
        val finalAmounts = allRaw.associate { raw ->
            val overrideVal = manualOverrides[raw.key.key]?.takeIf { it >= 0.0 && !(raw.key == ExpenseCategoryKey.EDUCATION && safeChildren == 0) }
            if (overrideVal != null) {
                val rounded = overrideVal.roundToLong()
                if (rounded != autoAmounts[raw.key]) anyOverride = true
                raw.key to rounded
            } else {
                raw.key to (autoAmounts[raw.key] ?: 0L)
            }
        }

        val customExpenses = manualOverrides.entries
            .filter { isCustomExpenseKey(it.key) && customExpenseLabel(it.key).isNotBlank() && it.value > 0.0 }
            .sortedBy { it.key.lowercase() }
            .mapIndexed { idx, entry ->
                CustomExpenseItem(
                    key = entry.key,
                    nameBn = customExpenseLabel(entry.key),
                    amount = entry.value.roundToLong(),
                    colorHex = customExpenseColorHex(idx)
                )
            }
        val customTotalLong = customExpenses.sumOf { it.amount }
        if (customExpenses.isNotEmpty()) anyOverride = true

        val incomeLong = safeIncome.roundToLong()
        val totalExpenseLong = finalAmounts.values.sum() + customTotalLong
        val balanceLong = incomeLong - totalExpenseLong
        val isDeficit = balanceLong < 0L

        val statusHeadline = if (isDeficit) {
            "প্রতি মাসে ক্ষতিতে / লসে আছেন"
        } else {
            "প্রতি মাসে সম্ভাব্য উদ্বৃত্ত / সঞ্চয়যোগ্য: ${formatBdtBn(balanceLong)}"
        }

        val visibleCategories = allRaw
            .filter { !(it.key == ExpenseCategoryKey.EDUCATION && safeChildren == 0) }
            .map { raw ->
                val autoAmt = autoAmounts[raw.key] ?: 0L
                val finalAmt = finalAmounts[raw.key] ?: 0L
                val isOverridden = manualOverrides[raw.key.key]?.let { it >= 0.0 && it.roundToLong() != autoAmt } == true
                ExpenseCategoryBreakdown(
                    category = raw.key,
                    baseFormulaBn = raw.formulaBn,
                    baseAmount = raw.base.roundToLong(),
                    autoAmount = autoAmt,
                    finalAmount = finalAmt,
                    isOverridden = isOverridden,
                    percentOfIncome = if (incomeLong > 0L) (finalAmt * 100.0) / incomeLong else 0.0,
                    percentOfTotalExpense = if (totalExpenseLong > 0L) (finalAmt * 100.0) / totalExpenseLong else 0.0
                )
            }

        val emergencyLong = if (includeEmergency) safeEmergency.roundToLong() else 0L
        val balanceAfterEmergency = balanceLong - emergencyLong
        val isDeficitAfterEmergency = balanceAfterEmergency < 0L

        return FinancialAnalysisResult(
            monthlyIncome = incomeLong,
            maritalStatus = maritalStatus,
            familyMembers = safeMembers,
            childrenCount = safeChildren,
            extraIncome = extraIncome.roundToLong(),
            increasePercent = increasePercent,
            multiplier = multiplier,
            baseTotalExpense = baseTotalLong,
            autoTotalExpense = autoTotalLong,
            customTotalExpense = customTotalLong,
            totalExpense = totalExpenseLong,
            balance = balanceLong,
            isDeficit = isDeficit,
            statusHeadlineBn = statusHeadline,
            categories = visibleCategories,
            customExpenses = customExpenses,
            hasAnyOverride = anyOverride,
            includeEmergency = includeEmergency,
            emergencyAmount = safeEmergency.roundToLong(),
            balanceAfterEmergency = balanceAfterEmergency,
            isDeficitAfterEmergency = isDeficitAfterEmergency
        )
    }

    fun analyzeProspect(
        prospect: Prospect,
        overrideMap: Map<String, Double> = prospect.expenseOverrides,
        includeEmergency: Boolean = false,
        emergencyAmount: Double = prospect.emergencyExpenseAmount.takeIf { it >= 0.0 } ?: DEFAULT_EMERGENCY_EXPENSE
    ): FinancialAnalysisResult = analyze(
        monthlyIncome = prospect.monthlyIncome,
        maritalStatus = prospect.maritalStatus,
        familyMembers = prospect.familyMembers.toInt().coerceAtLeast(1),
        childrenCount = prospect.childrenCount.toInt().coerceAtLeast(0),
        manualOverrides = overrideMap,
        includeEmergency = includeEmergency,
        emergencyAmount = emergencyAmount
    )

    /**
     * Formats integer BDT using Indian/Bangladeshi lakh-crore grouping and Bengali digits, e.g. ৳১,০০,০০০.
     */
    fun formatBdtBn(amount: Long, showSign: Boolean = false): String {
        val isNeg = amount < 0L
        val absStr = abs(amount).toString()
        val grouped = formatBangladeshiCommas(absStr)
        val bn = BangladeshTime.toBengaliDigits(grouped)
        val prefix = when {
            isNeg -> "-৳"
            showSign && amount > 0L -> "+৳"
            else -> "৳"
        }
        return "$prefix$bn"
    }

    fun formatPercentBn(value: Double): String {
        val formatted = if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", value)
        }
        return "${BangladeshTime.toBengaliDigits(formatted)}%"
    }

    private fun formatBangladeshiCommas(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val sb = StringBuilder()
        var count = 0
        for (i in remaining.length - 1 downTo 0) {
            sb.append(remaining[i])
            count++
            if (count == 2 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString() + "," + last3
    }

    /**
     * Evaluates how important a prospect is using real business signals:
     * financial surplus, eligible age (18-55), pipeline stage, and policy/premium commitment.
     */
    fun evaluateImportance(prospect: Prospect): ImportanceLevel {
        var points = 0
        if (hasAnalysisData(prospect)) {
            val fin = analyzeProspect(prospect)
            when {
                !fin.isDeficit && fin.balance >= 10_000L -> points += 4
                !fin.isDeficit && fin.balance >= 3_000L -> points += 3
                !fin.isDeficit && fin.balance >= 0L -> points += 2
                else -> points += 0
            }
        }
        if (prospect.age in 18L..55L) points += 1
        when (prospect.status) {
            "CUSTOMER", "TEAM_MEMBER" -> points += 3
            "PROPOSAL_COMPLETE" -> points += 3
            "PLAN_SHOWN" -> points += 2
            else -> points += 1
        }
        if (prospect.policyPremium >= 5_000.0) points += 1
        if (prospect.lastCallAtBdt.isNotBlank() && prospect.lastComment.isNotBlank()) points += 1

        return when {
            points >= 7 -> ImportanceLevel.HIGH
            points >= 5 -> ImportanceLevel.IMPORTANT
            points >= 3 -> ImportanceLevel.MEDIUM
            else -> ImportanceLevel.NORMAL
        }
    }
}
