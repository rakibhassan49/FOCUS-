package com.example.domain.permissions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.data.model.NotificationItem
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.notifications.FocusNotificationHelper
import com.google.firebase.Timestamp
import java.util.Date

enum class FocusPermissionType {
    NOTIFICATIONS,
    BATTERY_OPTIMIZATION,
    CONTACTS
}

data class PermissionCopy(
    val title: String,
    val body: String,
    val itemLabels: List<String>
)

data class SmartPermissionState(
    val missingPermissions: List<FocusPermissionType>,
    val shouldShowBanner: Boolean,
    val copy: PermissionCopy
) {
    val primaryMissing: FocusPermissionType?
        get() = missingPermissions.firstOrNull()
}

/**
 * Smart permission prompt & 7-day cooldown reminder policy.
 *
 * Guarantees:
 * 1. Never fires blocking permission popups automatically on app startup.
 * 2. Evaluates real runtime states and ONLY mentions permissions that are missing.
 * 3. Respects a strict 7-day cooldown after dismissal/denial or notification reminder.
 * 4. Uses exclusively positive, helpful Bengali wording.
 */
object SmartPermissionPolicy {

    const val SEVEN_DAYS_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L
    const val ROUTE_SMART_PERMISSIONS = "smart_permissions"

    fun evaluateMissing(
        notificationsGranted: Boolean,
        batteryOptimizationIgnored: Boolean,
        contactsGranted: Boolean,
        includeContacts: Boolean,
        needsNotificationPermission: Boolean
    ): List<FocusPermissionType> {
        val missing = mutableListOf<FocusPermissionType>()
        if (needsNotificationPermission && !notificationsGranted) {
            missing.add(FocusPermissionType.NOTIFICATIONS)
        }
        if (!batteryOptimizationIgnored) {
            missing.add(FocusPermissionType.BATTERY_OPTIMIZATION)
        }
        if (includeContacts && !contactsGranted) {
            missing.add(FocusPermissionType.CONTACTS)
        }
        return missing
    }

    fun shouldPromptBanner(
        missing: List<FocusPermissionType>,
        lastPromptOrDismissMs: Long,
        nowMs: Long
    ): Boolean {
        if (missing.isEmpty()) return false
        if (lastPromptOrDismissMs <= 0L) return true
        return (nowMs - lastPromptOrDismissMs) >= SEVEN_DAYS_MILLIS
    }

    fun shouldPostGentleReminderNotification(
        notificationsGranted: Boolean,
        missingNonNotifPermissions: List<FocusPermissionType>,
        lastNotifReminderMs: Long,
        nowMs: Long
    ): Boolean {
        val nonNotif = missingNonNotifPermissions.filter { it != FocusPermissionType.NOTIFICATIONS }
        if (!notificationsGranted || nonNotif.isEmpty()) return false
        if (lastNotifReminderMs <= 0L) return true
        return (nowMs - lastNotifReminderMs) >= SEVEN_DAYS_MILLIS
    }

    fun permissionLabelBn(type: FocusPermissionType): String = when (type) {
        FocusPermissionType.NOTIFICATIONS -> "নোটিফিকেশন অনুমতি"
        FocusPermissionType.BATTERY_OPTIMIZATION -> "ব্যাকগ্রাউন্ড সচল রাখা"
        FocusPermissionType.CONTACTS -> "কন্টাক্ট সিঙ্ক অনুমতি"
    }

    private fun permissionBenefitBn(type: FocusPermissionType): String = when (type) {
        FocusPermissionType.NOTIFICATIONS -> "জরুরি মিটিং, টিপস ও প্রতিদিনের কাজের রিমাইন্ডার সময়মতো পেতে"
        FocusPermissionType.BATTERY_OPTIMIZATION -> "অ্যাপ বন্ধ থাকলেও রিমাইন্ডার ও লাইভ আপডেট সচল রাখতে"
        FocusPermissionType.CONTACTS -> "প্রস্পেক্টদের নম্বর সহজে সংরক্ষণ ও চিনতে"
    }

    fun buildCopy(missing: List<FocusPermissionType>): PermissionCopy {
        val distinctMissing = missing.distinct()
        if (distinctMissing.isEmpty()) {
            return PermissionCopy(
                title = "",
                body = "",
                itemLabels = emptyList()
            )
        }
        val labels = distinctMissing.map { permissionLabelBn(it) }
        val benefitsJoined = when (distinctMissing.size) {
            1 -> permissionBenefitBn(distinctMissing.first())
            2 -> "${permissionBenefitBn(distinctMissing[0])} এবং ${permissionBenefitBn(distinctMissing[1])}"
            else -> "${permissionBenefitBn(distinctMissing[0])}, ${permissionBenefitBn(distinctMissing[1])} এবং ${permissionBenefitBn(distinctMissing[2])}"
        }
        val labelsJoined = labels.joinToString(" ও ")
        return PermissionCopy(
            title = "আরও নিরবচ্ছিন্ন অভিজ্ঞতার জন্য",
            body = "$benefitsJoined নিচের অনুমতিটি ($labelsJoined) চালু করে নিলে আপনার কাজ আরও সহজ ও গতিশীল হবে।",
            itemLabels = labels
        )
    }
}

object SmartPermissionStore {
    private const val PREFS_NAME = "focus_smart_permissions_v1"
    private const val KEY_LAST_PROMPT_MS = "last_prompt_ms"
    private const val KEY_LAST_NOTIF_REMINDER_MS = "last_notif_reminder_ms"

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
    }

    fun evaluateState(
        context: Context,
        isAccountActive: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): SmartPermissionState {
        val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val notifGranted = FocusNotificationHelper.hasNotificationPermission(context)
        val batteryIgnored = isIgnoringBatteryOptimizations(context)
        val contactsGranted = PhoneContactsSyncManager.hasContactsPermission(context)
        val missing = SmartPermissionPolicy.evaluateMissing(
            notificationsGranted = notifGranted,
            batteryOptimizationIgnored = batteryIgnored,
            contactsGranted = contactsGranted,
            includeContacts = isAccountActive,
            needsNotificationPermission = needsNotif
        )
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastPromptMs = prefs.getLong(KEY_LAST_PROMPT_MS, 0L)
        val shouldShow = SmartPermissionPolicy.shouldPromptBanner(missing, lastPromptMs, nowMs)
        return SmartPermissionState(
            missingPermissions = missing,
            shouldShowBanner = shouldShow,
            copy = SmartPermissionPolicy.buildCopy(missing)
        )
    }

    fun recordBannerCooldown(context: Context, nowMs: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_PROMPT_MS, nowMs)
            .apply()
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val batterySettingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching {
            context.startActivity(batterySettingsIntent)
        }.onFailure {
            runCatching { context.startActivity(appDetailsIntent) }
        }
    }

    fun consumeGentleReminderNotificationIfDue(
        context: Context,
        recipientUid: String,
        isAccountActive: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): NotificationItem? {
        if (!isAccountActive || recipientUid.isBlank()) return null
        val notifGranted = FocusNotificationHelper.hasNotificationPermission(context)
        val batteryIgnored = isIgnoringBatteryOptimizations(context)
        val contactsGranted = PhoneContactsSyncManager.hasContactsPermission(context)
        val missingNonNotif = SmartPermissionPolicy.evaluateMissing(
            notificationsGranted = true,
            batteryOptimizationIgnored = batteryIgnored,
            contactsGranted = contactsGranted,
            includeContacts = true,
            needsNotificationPermission = false
        )
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastNotifMs = prefs.getLong(KEY_LAST_NOTIF_REMINDER_MS, 0L)
        if (!SmartPermissionPolicy.shouldPostGentleReminderNotification(
                notificationsGranted = notifGranted,
                missingNonNotifPermissions = missingNonNotif,
                lastNotifReminderMs = lastNotifMs,
                nowMs = nowMs
            )
        ) {
            return null
        }

        prefs.edit().putLong(KEY_LAST_NOTIF_REMINDER_MS, nowMs).apply()
        val copy = SmartPermissionPolicy.buildCopy(missingNonNotif)
        val labelsText = copy.itemLabels.joinToString(" ও ")
        return NotificationItem(
            id = "smart_perm_reminder_${nowMs / SmartPermissionPolicy.SEVEN_DAYS_MILLIS}",
            recipientUid = recipientUid,
            senderUid = "focus_system",
            senderName = "FOCUS",
            type = "PERMISSION_HELPER",
            title = "অ্যাপের সুবিধা আরও বাড়িয়ে নিন",
            body = "$labelsText চালু করলে আপনার রিমাইন্ডার ও আপডেটগুলো আরও সহজে পৌঁছে যাবে।",
            targetRoute = SmartPermissionPolicy.ROUTE_SMART_PERMISSIONS,
            targetId = missingNonNotif.joinToString(",") { it.name },
            isRead = false,
            createdAt = Timestamp(Date(nowMs))
        )
    }
}
