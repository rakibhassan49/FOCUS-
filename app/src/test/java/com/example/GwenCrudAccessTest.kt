package com.example

import com.example.data.remote.GwenGeminiTeacherService
import com.example.domain.gwen.GwenBrainDialogue
import com.example.domain.gwen.GwenBrainNotification
import com.example.domain.gwen.GwenBrainReminder
import com.example.domain.gwen.GwenLocalBrainStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GwenCrudAccessTest {

    @Test
    fun localBrainStore_supportsCreateReadDeleteForDialoguesNotificationsAndReminders() {
        val tmpDir = File.createTempFile("gwen_crud_", "").apply {
            delete()
            mkdirs()
        }
        try {
            val store = GwenLocalBrainStore(brainFile = File(tmpDir, "gwen_local_brain.json"), prefs = null)

            // Dialogue CRUD
            val dlg = store.upsertDialogue(
                GwenBrainDialogue(
                    id = "test_dlg_1",
                    textBn = "আজকের ফলোআপ শেষ করুন!",
                    mood = "ENCOURAGING",
                    situation = "GENERAL"
                )
            )
            assertTrue(store.getAllDialogues().any { it.id == dlg.id })
            assertTrue(store.deleteDialogue(dlg.id))
            assertFalse(store.getAllDialogues().any { it.id == dlg.id })

            // Notification CRUD
            val notif = store.upsertNotification(
                GwenBrainNotification(
                    id = "test_notif_1",
                    title = "নতুন ফলোআপ",
                    body = "৩টি ফলোআপ বাকি আছে"
                )
            )
            assertTrue(store.getAllNotifications().any { it.id == notif.id })
            assertTrue(store.deleteNotification(notif.id))
            assertFalse(store.getAllNotifications().any { it.id == notif.id })

            // Reminder CRUD
            val rem = store.upsertReminder(
                GwenBrainReminder(
                    id = "test_rem_1",
                    title = "কল রিমাইন্ডার",
                    body = "রহিমকে বিকেলে কল দিন",
                    dueDateBdt = "2026-12-26"
                )
            )
            assertEquals(1, store.getAllReminders().count { it.id == rem.id })
            assertTrue(store.deleteReminder(rem.id))
            assertFalse(store.getAllReminders().any { it.id == rem.id })
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun parseActionsJson_allowsDirectDialogueNotificationReminderCrud() {
        val raw = """
            [
              {"type":"LIST_DIALOGUES"},
              {"type":"DELETE_DIALOGUE","targetId":"d1"},
              {"type":"LIST_NOTIFICATIONS"},
              {"type":"CREATE_LIVE_NOTIFICATION","templateTitle":"শিরোনাম","templateBody":"বার্তা"},
              {"type":"DELETE_NOTIFICATION","targetId":"n1"},
              {"type":"LIST_REMINDERS"},
              {"type":"CREATE_REMINDER","templateTitle":"রিমাইন্ডার","templateBody":"কল করুন","dueDateBdt":"2026-12-27"},
              {"type":"DELETE_REMINDER","targetId":"r1"},
              {"type":"DELETE_CENTRAL_ITEM","targetId":"c1"}
            ]
        """.trimIndent()
        val actions = GwenGeminiTeacherService.parseActionsJson(raw)
        assertEquals(9, actions.size)
        assertTrue(actions.all { !it.requiresAdminConfirmation })
    }
}
