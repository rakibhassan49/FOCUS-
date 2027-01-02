package com.example.domain.gwen

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.Prospect
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.time.BangladeshTime
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * G.W.E.N স্বয়ংক্রিয় অ্যাডমিন ওভারসাইট ইঞ্জিন — ১০০% বাস্তব ডেটা-চালিত (কোনো ভুয়া/ডেমো সংখ্যা নেই)।
 * - কেবল সক্রিয় অ্যাডমিনের ডিভাইসেই বাংলাদেশ সময় (Asia/Dhaka) সকাল ৭টা থেকে রাত ১০:৫৯ পর্যন্ত চলে।
 * - Firestore-এর প্রকৃত ওভারডিউ প্রস্পেক্ট, দৈনিক উপস্থিতি ও অপঠিত অ্যাডমিন সতর্কতা যাচাই করে।
 * - ডেটা না থাকলে বা অফলাইন থাকলে কোনো কাল্পনিক সতর্কতা পাঠায় না।
 * - প্রতিটি নোটিফিকেশনে গোয়েনের বর্তমান ইমোশন অনুযায়ী মুখের পোর্ট্রেট ছবি যুক্ত থাকে।
 */
object GwenMasterEngine {
    private const val TAG = "GwenMasterEngine"
    const val CHANNEL_ID = "gwen_supreme_channel"
    const val CHANNEL_NAME = "গোয়েন অ্যাডমিন অ্যালার্ট"
    const val EXTRA_MOOD = "gwen_extra_mood"

    private const val PREFS_NAME = "gwen_master_engine_prefs"
    private const val KEY_LAST_ALERT_MS = "last_alert_ms"
    private const val KEY_LAST_FINGERPRINT = "last_alert_fingerprint"
    private const val ALARM_REQUEST_CODE = 9901

    const val CHECK_INTERVAL_MS = 60 * 60 * 1000L
    const val ALERT_COOLDOWN_MS = 4 * 60 * 60 * 1000L

    data class AutonomousInsight(
        val title: String,
        val body: String,
        val mood: GwenMoodEngine.GwenMood,
        val fingerprint: String
    )

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "বাস্তব টিম ও প্রস্পেক্ট তথ্যের ওপর ভিত্তি করে অ্যাডমিনের জন্য স্বয়ংক্রিয় সতর্কতা"
                    enableVibration(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    /**
     * অ্যাডমিন লগইন/সেশন চালু থাকলে ঘণ্টায় ১ বার চেক শিডিউল করে; সাধারণ ব্যবহারকারী হলে বাতিল করে।
     */
    fun initializeAutonomousAdminLink(context: Context) {
        val appCtx = context.applicationContext
        ensureChannel(appCtx)
        val cached = GwenStudentBackgroundEngine.getCachedUserContext(appCtx)
        if (cached != null && cached.isAdmin && cached.isActive) {
            scheduleAutonomousPing(appCtx)
        } else {
            cancelAutonomousPing(appCtx)
        }
    }

    fun syncScheduleForUserRole(context: Context, isAdmin: Boolean, isActive: Boolean) {
        val appCtx = context.applicationContext
        ensureChannel(appCtx)
        if (isAdmin && isActive) {
            scheduleAutonomousPing(appCtx)
        } else {
            cancelAutonomousPing(appCtx)
        }
    }

    fun scheduleAutonomousPing(context: Context) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(appCtx, GwenAutonomousReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appCtx,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerAtMs = System.currentTimeMillis() + CHECK_INTERVAL_MS
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMs,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMs,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent
                )
            }
        } catch (err: SecurityException) {
            Log.w(TAG, "Exact alarm unavailable; falling back to inexact idle alarm", err)
            runCatching {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent
                )
            }
        } catch (err: Exception) {
            Log.w(TAG, "Failed to schedule autonomous ping", err)
        }
    }

    fun cancelAutonomousPing(context: Context) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(appCtx, GwenAutonomousReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appCtx,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { alarmManager.cancel(pendingIntent) }
    }

    /**
     * খাঁটি নিয়ম (ইউনিট টেস্টেও যাচাইকৃত): কেবল সক্রিয় অ্যাডমিন ও BDT সকাল ৭–রাত ১০:৫৯।
     */
    fun shouldRunAutonomousCheckNow(hourBdt: Int, isAdmin: Boolean, isActive: Boolean): Boolean {
        return isAdmin && isActive && hourBdt in 7..22
    }

    /**
     * বাস্তব সংখ্যা বিশ্লেষণ করে অ্যাডমিনের জন্য সতর্কতা ও গোয়েনের সঠিক ইমোশন নির্ধারণ করে।
     * কোনো বাস্তব সমস্যা বা ডেটা না থাকলে null ফেরত দেয় (কোনো ভুয়া মেসেজ বানায় না)।
     */
    fun evaluateRealAdminAlert(
        overdueProspectsCount: Int,
        pendingAgentsNotCheckedIn: Int,
        totalTrackedActiveUsers: Int,
        unreadAdminAlerts: Int,
        todayIsoBdt: String
    ): AutonomousInsight? {
        if (totalTrackedActiveUsers <= 0 && overdueProspectsCount <= 0 && unreadAdminAlerts <= 0) {
            return null
        }

        val overdueBn = BangladeshTime.toBengaliDigits(overdueProspectsCount.toString())
        val pendingBn = BangladeshTime.toBengaliDigits(pendingAgentsNotCheckedIn.toString())
        val unreadBn = BangladeshTime.toBengaliDigits(unreadAdminAlerts.toString())

        return when {
            overdueProspectsCount >= 5 ||
                (totalTrackedActiveUsers >= 2 && pendingAgentsNotCheckedIn == totalTrackedActiveUsers && overdueProspectsCount >= 2) -> {
                AutonomousInsight(
                    title = "জরুরি ওভারডিউ সতর্কতা",
                    body = "আজ $overdueBn টি ফলোআপ ওভারডিউ রয়েছে এবং $pendingBn জন সক্রিয় সদস্য এখনো চেক-ইন করেননি। দ্রুত খোঁজ নিন।",
                    mood = GwenMoodEngine.GwenMood.ANGRY,
                    fingerprint = "ANGRY|$todayIsoBdt|$overdueProspectsCount|$pendingAgentsNotCheckedIn"
                )
            }
            overdueProspectsCount >= 2 || (pendingAgentsNotCheckedIn >= 2 && totalTrackedActiveUsers >= 2) -> {
                AutonomousInsight(
                    title = "ফলোআপ ও উপস্থিতি পর্যালোচনা",
                    body = "আজ $overdueBn টি বকেয়া ফলোআপ এবং $pendingBn জন সদস্যের চেক-ইন বাকি আছে। টিমের অগ্রগতি দেখুন।",
                    mood = GwenMoodEngine.GwenMood.SERIOUS,
                    fingerprint = "SERIOUS|$todayIsoBdt|$overdueProspectsCount|$pendingAgentsNotCheckedIn"
                )
            }
            unreadAdminAlerts > 0 -> {
                AutonomousInsight(
                    title = "নতুন অ্যাডমিন বার্তা অপেক্ষমাণ",
                    body = "অ্যাডমিন প্যানেলে $unreadBn টি অপঠিত গুরুত্বপূর্ণ বার্তা রয়েছে। পর্যালোচনা করুন।",
                    mood = GwenMoodEngine.GwenMood.THINKING,
                    fingerprint = "THINKING|$todayIsoBdt|$unreadAdminAlerts"
                )
            }
            else -> null
        }
    }

    /**
     * অ্যাডমিনের কাছে গোয়েনের বর্তমান ইমোশন-ম্যাচড মুখের ছবি সহ স্বয়ংক্রিয় নোটিফিকেশন পাঠায়।
     */
    fun sendAutonomousMessageToAdmin(
        context: Context,
        alertTitle: String,
        alertMessage: String,
        mood: GwenMoodEngine.GwenMood = GwenMoodEngine.GwenMood.SERIOUS,
        notifId: String = "gwen_auto_${BangladeshTime.todayIso()}_${mood.name}"
    ): Boolean {
        ensureChannel(context)
        if (!FocusNotificationHelper.hasNotificationPermission(context)) return false

        val cleanTitle = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(alertTitle)
            .ifBlank { "গোয়েন অ্যাডমিন অ্যালার্ট" }
        val cleanBody = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(alertMessage)
        if (cleanBody.isBlank()) return false

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(FocusNotificationHelper.EXTRA_NOTIF_ID, notifId)
            putExtra(FocusNotificationHelper.EXTRA_TARGET_ROUTE, "admin_gwen")
            putExtra(FocusNotificationHelper.EXTRA_TARGET_ID, mood.name)
            putExtra(FocusNotificationHelper.EXTRA_NOTIF_TITLE, cleanTitle)
            putExtra(FocusNotificationHelper.EXTRA_NOTIF_BODY, cleanBody)
            putExtra(EXTRA_MOOD, mood.name)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            notifId.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val portrait = FocusNotificationHelper.buildMoodPortraitBitmap(context, mood)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(cleanTitle)
            .setContentText(cleanBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanBody))
            .setColor(GwenMoodEngine.moodAccentColorArgb(mood))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)

        if (portrait != null) {
            builder.setLargeIcon(portrait)
        }

        val permGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        if (!permGranted) return false

        return try {
            NotificationManagerCompat.from(context).notify(notifId.hashCode(), builder.build())
            true
        } catch (err: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS denied", err)
            false
        } catch (err: Exception) {
            Log.w(TAG, "Failed to post autonomous admin notification", err)
            false
        }
    }

    internal fun shouldThrottleAlert(context: Context, fingerprint: String, nowMs: Long): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastMs = prefs.getLong(KEY_LAST_ALERT_MS, 0L)
        val lastFp = prefs.getString(KEY_LAST_FINGERPRINT, "").orEmpty()
        if (lastMs > 0L && nowMs - lastMs < ALERT_COOLDOWN_MS) return true
        if (fingerprint == lastFp && nowMs - lastMs < 12 * 60 * 60 * 1000L) return true
        return false
    }

    internal fun recordAlertSent(context: Context, fingerprint: String, nowMs: Long) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_ALERT_MS, nowMs)
            .putString(KEY_LAST_FINGERPRINT, fingerprint)
            .apply()
    }
}

/**
 * ঘণ্টায় একবার ব্যাকগ্রাউন্ডে জেগে Firestore-এর আসল ডেটা যাচাই করে অ্যাডমিনকে সতর্ক করে।
 */
class GwenAutonomousReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appCtx = context.applicationContext
        val cachedUser = GwenStudentBackgroundEngine.getCachedUserContext(appCtx)
        if (cachedUser == null || !cachedUser.isAdmin || !cachedUser.isActive) {
            GwenMasterEngine.cancelAutonomousPing(appCtx)
            return
        }

        // পরবর্তী ঘণ্টার পিং নিরাপদে রিসিডিউল করা
        GwenMasterEngine.scheduleAutonomousPing(appCtx)

        val nowZoned = BangladeshTime.nowZoned()
        if (!GwenMasterEngine.shouldRunAutonomousCheckNow(nowZoned.hour, cachedUser.isAdmin, cachedUser.isActive)) {
            return
        }

        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        val pendingResult = goAsync()
        val job = kotlinx.coroutines.SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.IO)
        scope.launch {
            try {
                withTimeoutOrNull(7_000L) {
                    val dbId = appCtx.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(dbId)
                    val todayIso = BangladeshTime.todayIso()
                    val nowMs = BangladeshTime.nowEpochMs()

                    val usersSnap = runCatching {
                        db.collection("users").whereEqualTo("isActive", true).limit(100).get().await()
                    }.getOrNull() ?: return@withTimeoutOrNull

                    val activeUids = usersSnap.documents.map { it.id }.toSet()
                    val activeCount = activeUids.size

                    val checkedInUids = runCatching {
                        db.collection("attendance")
                            .whereEqualTo("dateBdt", todayIso)
                            .get()
                            .await()
                            .documents
                            .filter { doc ->
                                doc.getBoolean("isCheckedIn") == true ||
                                    !doc.getString("firstCheckInTimeBdt").isNullOrBlank()
                            }
                            .mapNotNull { it.getString("uid") }
                            .toSet()
                    }.getOrDefault(emptySet())

                    val pendingAgentsNotCheckedIn = (activeUids - checkedInUids).size

                    val overdueProspectsCount = runCatching {
                        db.collection("prospects")
                            .limit(300)
                            .get()
                            .await()
                            .toObjects(Prospect::class.java)
                            .count { p ->
                                p.followUpDateBdt.length == 10 &&
                                    p.followUpDateBdt < todayIso &&
                                    p.status != "CUSTOMER" &&
                                    p.status != "TEAM_MEMBER"
                            }
                    }.getOrDefault(0)

                    val unreadAdminAlerts = runCatching {
                        db.collection("notifications")
                            .whereEqualTo("recipientUid", currentUser.uid)
                            .whereEqualTo("isRead", false)
                            .limit(30)
                            .get()
                            .await()
                            .size()
                    }.getOrDefault(0)

                    val insight = GwenMasterEngine.evaluateRealAdminAlert(
                        overdueProspectsCount = overdueProspectsCount,
                        pendingAgentsNotCheckedIn = pendingAgentsNotCheckedIn,
                        totalTrackedActiveUsers = activeCount,
                        unreadAdminAlerts = unreadAdminAlerts,
                        todayIsoBdt = todayIso
                    ) ?: return@withTimeoutOrNull

                    if (!GwenMasterEngine.shouldThrottleAlert(appCtx, insight.fingerprint, nowMs)) {
                        val sent = GwenMasterEngine.sendAutonomousMessageToAdmin(
                            context = appCtx,
                            alertTitle = insight.title,
                            alertMessage = insight.body,
                            mood = insight.mood
                        )
                        if (sent) {
                            GwenMasterEngine.recordAlertSent(appCtx, insight.fingerprint, nowMs)
                        }
                    }
                }
            } catch (err: Exception) {
                Log.w("GwenAutonomousReceiver", "Autonomous check skipped", err)
            } finally {
                pendingResult.finish()
                job.cancel()
            }
        }
    }
}
