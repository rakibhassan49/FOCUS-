package com.example

import com.example.data.model.Prospect
import com.example.domain.gwen.GwenDailyQuotaManager
import com.example.domain.gwen.GwenPriorityProspectReminderPolicy
import com.example.domain.prospect.FamilyResponsibilityOption
import com.example.domain.prospect.MeetingAccessibilityOption
import com.example.domain.prospect.ProspectPriorityGrade
import com.example.domain.prospect.ProspectPriorityScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProspectPriorityScorerTest {

    @Test
    fun incomePoints_exactUnlimitedFormula() {
        assertEquals(0.0, ProspectPriorityScorer.computeIncomePoints(0.0), 0.001)
        assertEquals(0.0, ProspectPriorityScorer.computeIncomePoints(-5000.0), 0.001)
        assertEquals(12.0, ProspectPriorityScorer.computeIncomePoints(30000.0), 0.001)
        assertEquals(20.0, ProspectPriorityScorer.computeIncomePoints(50000.0), 0.001)
        assertEquals(40.0, ProspectPriorityScorer.computeIncomePoints(100000.0), 0.001)
        assertEquals(60.0, ProspectPriorityScorer.computeIncomePoints(150000.0), 0.001)
        assertEquals(80.0, ProspectPriorityScorer.computeIncomePoints(200000.0), 0.001)
    }

    @Test
    fun ageBoundsAndPoints_exactFormulas() {
        // Agent 35 -> ideal 25..45
        val (min35, max35) = ProspectPriorityScorer.computeIdealAgeBounds(35)
        assertEquals(25, min35)
        assertEquals(45, max35)
        assertEquals(21, ProspectPriorityScorer.computeAgePoints(25, min35, max35))
        assertEquals(11, ProspectPriorityScorer.computeAgePoints(35, min35, max35))
        assertEquals(1, ProspectPriorityScorer.computeAgePoints(45, min35, max35))
        assertEquals(-5, ProspectPriorityScorer.computeAgePoints(50, min35, max35))
        assertEquals(-5, ProspectPriorityScorer.computeAgePoints(20, min35, max35))

        // Agent 50 -> ideal 40..55 (capped at 55)
        val (min50, max50) = ProspectPriorityScorer.computeIdealAgeBounds(50)
        assertEquals(40, min50)
        assertEquals(55, max50)
        assertEquals(16, ProspectPriorityScorer.computeAgePoints(40, min50, max50))

        // Agent 22 -> ideal 18..32 (floored at 18)
        val (min22, max22) = ProspectPriorityScorer.computeIdealAgeBounds(22)
        assertEquals(18, min22)
        assertEquals(32, max22)
        assertEquals(15, ProspectPriorityScorer.computeAgePoints(18, min22, max22))
    }

    @Test
    fun invalidAges_returnExactBengaliErrorAndDoNotScore() {
        val under = ProspectPriorityScorer.score(
            agentAge = 35,
            prospectAge = 17,
            monthlyIncomeBdt = 100000.0,
            familyOption = FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN,
            meetingOption = MeetingAccessibilityOption.EASY
        )
        assertFalse(under.isValid)
        assertNull(under.grade)
        assertEquals("প্রস্পেক্টের বয়স ১৮ থেকে ৫৫ বছরের মধ্যে হতে হবে।", under.errorMessageBn)

        val over = ProspectPriorityScorer.score(
            agentAge = 35,
            prospectAge = 56,
            monthlyIncomeBdt = 100000.0,
            familyOption = FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN,
            meetingOption = MeetingAccessibilityOption.EASY
        )
        assertFalse(over.isValid)
        assertEquals("প্রস্পেক্টের বয়স ১৮ থেকে ৫৫ বছরের মধ্যে হতে হবে।", over.errorMessageBn)
    }

    @Test
    fun outsideIdealRange_showsExactWarningAndNegativePoints() {
        val older = ProspectPriorityScorer.score(
            agentAge = 35,
            prospectAge = 50,
            monthlyIncomeBdt = 50000.0,
            familyOption = FamilyResponsibilityOption.MARRIED_ONE_CHILD,
            meetingOption = MeetingAccessibilityOption.MEDIUM
        )
        assertTrue(older.isValid)
        assertEquals(-5, older.agePoints)
        assertEquals(
            "এই প্রস্পেক্ট আপনার আদর্শ বয়সসীমার বাইরে, তাই ঋণাত্মক পয়েন্ট যুক্ত হয়েছে",
            older.warningMessageBn
        )
        // 20 + (-5) + 16 + 12 = 43.0 -> B
        assertEquals(43.0, older.totalScore, 0.01)
        assertEquals(ProspectPriorityGrade.B, older.grade)
    }

    @Test
    fun idealMaxAndUnlimitedAbove100_matchExactGrades() {
        // 100k (40) + age 25 for agent 35 (21) + 2+ child (20) + easy (19) = 100.0 -> A+
        val exact100 = ProspectPriorityScorer.score(
            agentAge = 35,
            prospectAge = 25,
            monthlyIncomeBdt = 100000.0,
            familyOption = FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN,
            meetingOption = MeetingAccessibilityOption.EASY
        )
        assertTrue(exact100.isValid)
        assertEquals(100.0, exact100.totalScore, 0.01)
        assertEquals(ProspectPriorityGrade.A_PLUS, exact100.grade)
        assertNull(exact100.warningMessageBn)

        // 200k (80) + 21 + 20 + 19 = 140.0 (NO CAP) -> A+
        val unlimited = ProspectPriorityScorer.score(
            agentAge = 35,
            prospectAge = 25,
            monthlyIncomeBdt = 200000.0,
            familyOption = FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN,
            meetingOption = MeetingAccessibilityOption.EASY
        )
        assertEquals(140.0, unlimited.totalScore, 0.01)
        assertEquals(ProspectPriorityGrade.A_PLUS, unlimited.grade)

        // All 5 family & 3 meeting exact points
        assertEquals(4, FamilyResponsibilityOption.BACHELOR_NO_BURDEN.points)
        assertEquals(8, FamilyResponsibilityOption.BACHELOR_WITH_FAMILY.points)
        assertEquals(12, FamilyResponsibilityOption.MARRIED_NO_CHILDREN.points)
        assertEquals(16, FamilyResponsibilityOption.MARRIED_ONE_CHILD.points)
        assertEquals(20, FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN.points)
        assertEquals(5, MeetingAccessibilityOption.HARD.points)
        assertEquals(12, MeetingAccessibilityOption.MEDIUM.points)
        assertEquals(19, MeetingAccessibilityOption.EASY.points)

        // Cutoff checks
        assertEquals(ProspectPriorityGrade.A_PLUS, ProspectPriorityGrade.fromScore(95.0))
        assertEquals(ProspectPriorityGrade.A, ProspectPriorityGrade.fromScore(94.9))
        assertEquals(ProspectPriorityGrade.A, ProspectPriorityGrade.fromScore(70.0))
        assertEquals(ProspectPriorityGrade.B, ProspectPriorityGrade.fromScore(69.9))
        assertEquals(ProspectPriorityGrade.B, ProspectPriorityGrade.fromScore(40.0))
        assertEquals(ProspectPriorityGrade.C, ProspectPriorityGrade.fromScore(39.9))
    }

    @Test
    fun gwenPriorityReminder_ranksByScore_excludesConverted_andRespectsCooldown() {
        val today = LocalDate.of(2026, 12, 25)
        val pLowPlan = Prospect(
            id = "p_low_plan",
            namePrimary = "কম স্কোর প্ল্যান",
            status = "PLAN_SHOWN",
            age = 45,
            monthlyIncome = 30000.0,
            familyResponsibilityStatus = FamilyResponsibilityOption.BACHELOR_NO_BURDEN.code,
            meetingAccessibility = MeetingAccessibilityOption.HARD.code
        )
        val pHot = Prospect(
            id = "p_hot",
            namePrimary = "হট প্রস্পেক্ট",
            status = "LEAD",
            age = 25,
            monthlyIncome = 150000.0,
            familyResponsibilityStatus = FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN.code,
            meetingAccessibility = MeetingAccessibilityOption.EASY.code
        )
        val pCustomer = Prospect(
            id = "p_cust",
            namePrimary = "কাস্টমার",
            status = "CUSTOMER",
            age = 25,
            monthlyIncome = 250000.0,
            familyResponsibilityStatus = FamilyResponsibilityOption.MARRIED_TWO_PLUS_CHILDREN.code,
            meetingAccessibility = MeetingAccessibilityOption.EASY.code
        )

        val picked = GwenPriorityProspectReminderPolicy.selectTopCandidate(
            prospects = listOf(pLowPlan, pCustomer, pHot),
            agentAge = 35,
            todayDate = today,
            lastGlobalReminderDateBdt = "",
            currentHourBdt = 15,
            todayActivityCount = 1,
            stateProvider = { GwenPriorityProspectReminderPolicy.PersistedReminderState() }
        )
        assertNotNull(picked)
        assertEquals("p_hot", picked!!.prospect.id)

        // Same day global block
        val blockedSameDay = GwenPriorityProspectReminderPolicy.selectTopCandidate(
            prospects = listOf(pHot),
            agentAge = 35,
            todayDate = today,
            lastGlobalReminderDateBdt = today.toString(),
            currentHourBdt = 15,
            todayActivityCount = 1,
            stateProvider = { GwenPriorityProspectReminderPolicy.PersistedReminderState() }
        )
        assertNull(blockedSameDay)

        // Cooldown sequence covers 2, 3, 7, 1
        assertEquals(2, GwenPriorityProspectReminderPolicy.nextIntervalDays(0))
        assertEquals(3, GwenPriorityProspectReminderPolicy.nextIntervalDays(1))
        assertEquals(7, GwenPriorityProspectReminderPolicy.nextIntervalDays(2))
        assertEquals(1, GwenPriorityProspectReminderPolicy.nextIntervalDays(3))

        // Cooldown blocks before elapsed days
        val state2 = GwenPriorityProspectReminderPolicy.PersistedReminderState(
            lastRemindedDateBdt = today.minusDays(1).toString(),
            nextIntervalDays = 2,
            reminderCount = 1
        )
        assertFalse(GwenPriorityProspectReminderPolicy.canRemindToday(state2, today))
        assertTrue(GwenPriorityProspectReminderPolicy.canRemindToday(state2, today.plusDays(1)))
    }

    @Test
    fun dailyQuota_supportsAtLeast30AutoTrainingsPerDay() {
        assertEquals(40, GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT)
        assertEquals(30, GwenDailyQuotaManager.MIN_DAILY_AUTO_TRAINING_TARGET)
        assertTrue(GwenDailyQuotaManager.computeAutoBudget(GwenDailyQuotaManager.DEFAULT_DAILY_LIMIT) >= 30)
    }
}
