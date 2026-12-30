package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalStartupSnapshotStore
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.followup.FollowUpLogic
import com.example.domain.gwen.GwenDailyQuotaManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V106LogicFixesTest {

    @Test
    fun localStartupSnapshotStore_savesLoadsClearsAndFormatsElapsedTime() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_v106_startup_snapshot", Context.MODE_PRIVATE)
        LocalStartupSnapshotStore.clearPrefs(prefs)

        val today = LocalDate.of(2026, 12, 26)
        val todayIso = "2026-12-26"
        val checkInMs = 1_766_700_000_000L
        val nowMs = checkInMs + (75L * 60_000L) // 1 hour 15 minutes later

        val user = UserProfile(
            id = "u1",
            uid = "u1",
            name = "Moshiur",
            designation = "AM",
            email = "test@example.com",
            isActive = true
        )
        val dueToday = Prospect(
            id = "p_due",
            ownerUid = "u1",
            namePrimary = "Rahim",
            followUpDateBdt = todayIso,
            createdDateBdt = "2026-12-20",
            reminderIntervalDays = 3L
        )
        val future = Prospect(
            id = "p_future",
            ownerUid = "u1",
            namePrimary = "Karim",
            followUpDateBdt = "2026-12-30",
            createdDateBdt = "2026-12-20",
            reminderIntervalDays = 3L
        )
        val attendance = AttendanceRecord(
            id = "u1_$todayIso",
            uid = "u1",
            dateBdt = todayIso,
            isCheckedIn = true,
            activeCheckInMs = checkInMs,
            firstCheckInTimeBdt = "09:00 AM",
            sessions = listOf(mapOf("checkInMs" to checkInMs))
        )

        LocalStartupSnapshotStore.saveToPrefs(
            prefs = prefs,
            user = user,
            isAdmin = true,
            prospects = listOf(dueToday, future),
            todayAttendance = attendance,
            todayDate = today
        )

        val loaded = LocalStartupSnapshotStore.loadFromPrefs(prefs)
        assertTrue(loaded.isLoggedIn)
        assertEquals("u1", loaded.uid)
        assertEquals(2, loaded.totalProspectCount)
        assertEquals(1, loaded.effectiveFollowUpsToday(todayIso).size)
        assertEquals("Rahim", loaded.effectiveFollowUpsToday(todayIso).first().namePrimary)
        assertTrue(loaded.effectiveCheckedInToday(todayIso))
        assertEquals("১ ঘণ্টা ১৫ মিনিট আগে চেক-ইন", loaded.effectiveCheckInElapsedBn(nowMs, todayIso))

        // Different date resets daily fields while keeping login state & total count
        assertTrue(loaded.effectiveFollowUpsToday("2026-12-27").isEmpty())
        assertFalse(loaded.effectiveCheckedInToday("2026-12-27"))
        assertEquals("আজ চেক-ইন করেননি", loaded.effectiveCheckInElapsedBn(nowMs, "2026-12-27"))

        LocalStartupSnapshotStore.clearPrefs(prefs)
        val cleared = LocalStartupSnapshotStore.loadFromPrefs(prefs)
        assertFalse(cleared.isLoggedIn)
        assertEquals(0, cleared.totalProspectCount)
    }

    @Test
    fun localStartupSnapshotStore_capsLoadedFollowUpsToFirst10WhilePreservingExactCount() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_v106_startup_snapshot_cap10", Context.MODE_PRIVATE)
        LocalStartupSnapshotStore.clearPrefs(prefs)

        val today = LocalDate.of(2026, 12, 26)
        val todayIso = "2026-12-26"
        val user = UserProfile(id = "u1", uid = "u1", name = "Moshiur", designation = "AM", isActive = true)
        val dueList = (1..13).map { idx ->
            Prospect(
                id = "p_$idx",
                ownerUid = "u1",
                namePrimary = "Prospect $idx",
                followUpDateBdt = todayIso,
                createdDateBdt = "2026-12-20",
                lastCallAtBdt = if (idx == 4) "২৮/১২/২০২৬, সকাল ৯:৩২" else "",
                lastCallDateBdt = if (idx <= 3) todayIso else "", // first 3 completed today -> should sort after pending
                lastComment = if (idx == 4) "কথা হয়েছে" else "",
                emergencyExpenseAmount = if (idx == 4) 3000.0 else 5000.0,
                expenseOverrides = if (idx == 4) mapOf("food" to 6000.0) else emptyMap(),
                reminderIntervalDays = 3L
            )
        }
        val customNav = listOf("home", "add_prospect", "calculator", "policy_search", "profile")

        LocalStartupSnapshotStore.saveToPrefs(
            prefs = prefs,
            user = user,
            isAdmin = false,
            prospects = dueList,
            todayAttendance = null,
            todayDate = today,
            customBottomNavRoutes = customNav
        )

        val loaded = LocalStartupSnapshotStore.loadFromPrefs(prefs)
        assertEquals(13, loaded.totalProspectCount)
        assertEquals(13, loaded.effectiveFollowUpCountToday(todayIso))
        assertEquals(customNav, loaded.customBottomNavRoutes)
        val top10 = loaded.effectiveFollowUpsToday(todayIso)
        assertEquals(10, top10.size)
        val p4 = top10.first { it.id == "p_4" }
        assertEquals("২৮/১২/২০২৬, সকাল ৯:৩২", p4.lastCallAtBdt)
        assertEquals("কথা হয়েছে", p4.lastComment)
        assertEquals(3000.0, p4.emergencyExpenseAmount, 0.01)
        assertEquals(6000.0, p4.expenseOverrides["food"] ?: 0.0, 0.01)
        // All 10 pending follow-ups should appear ahead of the 3 completed-today ones
        assertTrue(top10.none { it.lastCallDateBdt == todayIso })
        assertEquals(0, loaded.effectiveFollowUpCountToday("2026-12-27"))
    }

    @Test
    fun followUpLogic_ignoresCreationDayInitialComment_butCountsRealCallsAndLaterComments() {
        val today = LocalDate.of(2026, 12, 26)
        val todayIso = "2026-12-26"

        // Brand-new prospect with initial comment on creation day and NO call -> NOT completed today
        val newWithInitialComment = Prospect(
            id = "p1",
            namePrimary = "New Lead",
            createdDateBdt = todayIso,
            followUpDateBdt = todayIso,
            lastCommentDateBdt = todayIso,
            lastCallDateBdt = "",
            reminderIntervalDays = 3L
        )
        val evalInitial = FollowUpLogic.evaluate(newWithInitialComment, today)
        assertTrue(evalInitial.isDueToday)
        assertFalse(evalInitial.isCompletedToday)

        // Same-day prospect with an actual call -> completed today
        val newWithRealCall = newWithInitialComment.copy(lastCallDateBdt = todayIso)
        val evalCall = FollowUpLogic.evaluate(newWithRealCall, today)
        assertTrue(evalCall.isDueToday)
        assertTrue(evalCall.isCompletedToday)

        // Earlier-created prospect commented today -> completed today
        val olderCommentedToday = Prospect(
            id = "p2",
            namePrimary = "Existing Lead",
            createdDateBdt = "2026-12-20",
            followUpDateBdt = "2026-12-23",
            lastCommentDateBdt = todayIso,
            lastCallDateBdt = "",
            reminderIntervalDays = 3L
        )
        val evalOlderComment = FollowUpLogic.evaluate(olderCommentedToday, today)
        assertTrue(evalOlderComment.isDueToday)
        assertTrue(evalOlderComment.isCompletedToday)
    }

    @Test
    fun gwenDailyQuotaManager_autoTrainingToggleBlocksAndPersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_v106_gwen_quota", Context.MODE_PRIVATE)
        prefs.edit().clear().apply()

        val manager1 = GwenDailyQuotaManager(
            prefs = prefs,
            todayIsoProvider = { "2026-12-26" },
            nowTimeBdtProvider = { "2026-12-26 10:00 AM BDT" }
        )
        assertTrue(manager1.isAutoTrainingEnabled())
        assertTrue(manager1.canRunAutoTraining())

        manager1.setAutoTrainingEnabled(false)
        assertFalse(manager1.isAutoTrainingEnabled())
        assertFalse(manager1.canRunAutoTraining())
        assertTrue(manager1.canRunManualOrChat())

        // Recreate manager with same prefs to confirm persistence
        val manager2 = GwenDailyQuotaManager(
            prefs = prefs,
            todayIsoProvider = { "2026-12-26" },
            nowTimeBdtProvider = { "2026-12-26 10:05 AM BDT" }
        )
        assertFalse(manager2.isAutoTrainingEnabled())
        assertFalse(manager2.canRunAutoTraining())

        manager2.setAutoTrainingEnabled(true)
        assertTrue(manager2.isAutoTrainingEnabled())
        assertTrue(manager2.canRunAutoTraining())
    }
}
