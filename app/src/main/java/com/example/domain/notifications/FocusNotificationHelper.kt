package com.example.domain.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.NotificationItem
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.gwen.GwenMasterEngine
import com.example.domain.gwen.GwenMoodEngine
import com.google.firebase.Firebase
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToInt
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class NotificationDeepLink(
    val notificationId: String,
    val targetRoute: String,
    val targetId: String,
    val title: String,
    val body: String,
    val autoJoin: Boolean = false,
    val closingAction: String = ""
)

object FocusNotificationHelper {
    const val CHANNEL_ID = "focus_alerts_channel"
    const val CHANNEL_NAME = "FOCUS জরুরি ও মিটিং নোটিফিকেশন"
    const val JOB_ID = 72426
    const val JOB_ID_COACH_LOCAL = 72427
    const val JOB_ID_AUTO_START_IMMEDIATE = 72428

    const val EXTRA_NOTIF_ID = "focus_extra_notif_id"
    const val EXTRA_TARGET_ROUTE = "focus_extra_target_route"
    const val EXTRA_TARGET_ID = "focus_extra_target_id"
    const val EXTRA_NOTIF_TITLE = "focus_extra_notif_title"
    const val EXTRA_NOTIF_BODY = "focus_extra_notif_body"
    const val EXTRA_AUTO_JOIN = "focus_extra_auto_join"
    const val EXTRA_CLOSING_ACTION = "focus_extra_closing_action"

    const val CLOSING_ACTION_CHANGE_DATE = "CHANGE_DATE"
    const val CLOSING_ACTION_COMPLETE = "COMPLETE_CLOSING"
    const val CLOSING_ACTION_OK = "OK"

    private const val PREFS_NAME = "focus_pushed_notifs"
    private const val KEY_PUSHED_ORDER = "pushed_ids_csv"
    private const val MAX_TRACKED_IDS = 200

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "মিটিং আমন্ত্রণ, মেসেজ ও কাজের রিমাইন্ডার"
                    enableVibration(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Pure dedup filter helper (also covered by unit tests).
     */
    fun selectNewUnreadToPush(
        notifications: List<NotificationItem>,
        alreadyPushedIds: Set<String>
    ): List<NotificationItem> {
        return notifications
            .filter { !it.isRead && it.id.isNotBlank() && it.id !in alreadyPushedIds }
    }

    fun mergeBoundedHistory(existing: List<String>, newlyAdded: List<String>, maxCount: Int = MAX_TRACKED_IDS): List<String> {
        if (newlyAdded.isEmpty()) return existing.takeLast(maxCount)
        return (existing + newlyAdded).distinct().takeLast(maxCount)
    }

    private val portraitCache = ConcurrentHashMap<GwenMoodEngine.GwenMood, Bitmap>()
    const val PORTRAIT_SIZE_PX = 256

    /**
     * গোয়েনের মুড-ভিত্তিক ট্রান্সপারেন্ট PNG থেকে উপরের মুখমণ্ডল ও কাঁধ অংশ ক্রপ করে
     * ২৫৬×২৫৬ বৃত্তাকার পোর্ট্রেট Bitmap তৈরি করে (মেমোরিতে ক্যাশড)।
     */
    fun buildMoodPortraitBitmap(context: Context, mood: GwenMoodEngine.GwenMood): Bitmap? {
        portraitCache[mood]?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return runCatching {
            val resId = GwenMoodEngine.drawableForMood(mood)
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val src = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return@runCatching null

            val out = Bitmap.createBitmap(PORTRAIT_SIZE_PX, PORTRAIT_SIZE_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val sizeF = PORTRAIT_SIZE_PX.toFloat()
            val radius = sizeF / 2f
            val accentColor = GwenMoodEngine.moodAccentColorArgb(mood)

            // ১) ডার্ক স্লেট ব্যাকগ্রাউন্ড ও মুড গ্লো যাতে লাইট/ডার্ক দুই থিমেই মুখ স্পষ্ট দেখা যায়
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    radius,
                    radius * 0.9f,
                    radius,
                    intArrayOf(
                        Color.argb(120, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                        Color.rgb(18, 24, 38)
                    ),
                    floatArrayOf(0.1f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(radius, radius, radius - 4f, glowPaint)

            // ২) ট্রান্সপারেন্ট PNG এর মুখমণ্ডল ও কাঁধের অভিব্যক্তি অংশ বৃত্তাকারে ক্রপ করে আঁকা
            val cropSide = (min(src.width.toFloat(), src.height.toFloat()) * 0.54f).roundToInt().coerceAtLeast(1)
            val left = ((src.width - cropSide) / 2).coerceAtLeast(0)
            val top = (src.height * 0.08f).roundToInt().coerceIn(0, (src.height - cropSide).coerceAtLeast(0))
            val srcRect = Rect(left, top, left + cropSide, top + cropSide)

            val masked = Bitmap.createBitmap(PORTRAIT_SIZE_PX, PORTRAIT_SIZE_PX, Bitmap.Config.ARGB_8888)
            val maskCanvas = Canvas(masked)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            maskCanvas.drawCircle(radius, radius, radius - 7f, maskPaint)
            maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val dstRect = RectF(6f, 6f, sizeF - 6f, sizeF - 6f)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            maskCanvas.drawBitmap(src, srcRect, dstRect, maskPaint.apply { isFilterBitmap = true })

            canvas.drawBitmap(masked, 0f, 0f, imgPaint)
            masked.recycle()
            src.recycle()

            // ৩) মুড-রঙের বর্ডার রিং
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 8f
                color = accentColor
            }
            canvas.drawCircle(radius, radius, radius - 5f, ringPaint)

            val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(190, 255, 255, 255)
            }
            canvas.drawCircle(radius, radius, radius - 9.5f, innerRingPaint)

            portraitCache[mood] = out
            out
        }.getOrNull()
    }

    fun notifyNewUnread(
        context: Context,
        notifications: List<NotificationItem>,
        explicitMoodById: Map<String, GwenMoodEngine.GwenMood> = emptyMap()
    ): Int {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return 0

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trackedOrder = prefs.getString(KEY_PUSHED_ORDER, "")
            .orEmpty()
            .split(",")
            .filter { it.isNotBlank() }
        val pushedSet = trackedOrder.toHashSet()

        val fresh = selectNewUnreadToPush(notifications, pushedSet)
        if (fresh.isEmpty()) return 0

        val fallbackLogo = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.focus_logo)
        }.getOrNull()

        val manager = NotificationManagerCompat.from(context)
        var postedCount = 0
        val postedIds = mutableListOf<String>()

        fresh.take(10).forEach { item ->
            val isGwenOrTip = item.senderUid == "gwen_student" ||
                item.type == "GWEN_COACH" ||
                item.type == "SCHOOL_TIP" ||
                item.senderName.contains("গোয়েন") ||
                item.senderName.contains("গোয়েন")
            val displayTitle = (if (isGwenOrTip) {
                GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(item.title)
            } else {
                item.title
            }).ifBlank { "FOCUS নোটিফিকেশন" }
            val displayBody = if (isGwenOrTip) {
                GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(item.body)
            } else {
                item.body
            }

            val mood = explicitMoodById[item.id] ?: GwenMoodEngine.resolveEmotionForNotification(
                type = item.type,
                triggerType = item.targetId,
                title = displayTitle,
                body = displayBody
            )
            val largeIcon = buildMoodPortraitBitmap(context, mood) ?: fallbackLogo

            val tapIntent = buildLaunchIntent(context, item.copy(title = displayTitle, body = displayBody), autoJoin = false)
            val tapPendingIntent = PendingIntent.getActivity(
                context,
                item.id.hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_focus)
                .setContentTitle(displayTitle)
                .setContentText(displayBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
                .setColor(GwenMoodEngine.moodAccentColorArgb(mood))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(tapPendingIntent)

            if (largeIcon != null) {
                builder.setLargeIcon(largeIcon)
            }

            if (item.targetRoute == "meeting" && item.targetId.isNotBlank()) {
                val joinIntent = buildLaunchIntent(context, item, autoJoin = true)
                val joinPendingIntent = PendingIntent.getActivity(
                    context,
                    ("join_${item.id}").hashCode(),
                    joinIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    0,
                    "জয়েন করুন",
                    joinPendingIntent
                )
            } else if (item.targetRoute == com.example.domain.behavior.UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING) {
                val changeDateIntent = buildLaunchIntent(context, item, closingAction = CLOSING_ACTION_CHANGE_DATE)
                val changeDatePi = PendingIntent.getActivity(
                    context,
                    ("chg_${item.id}").hashCode(),
                    changeDateIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "তারিখ পরিবর্তন", changeDatePi)

                val isDayBefore = item.targetId.startsWith("day_before|")
                if (!isDayBefore) {
                    val completeIntent = buildLaunchIntent(context, item, closingAction = CLOSING_ACTION_COMPLETE)
                    val completePi = PendingIntent.getActivity(
                        context,
                        ("cmp_${item.id}").hashCode(),
                        completeIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(0, "ক্লোজিং সম্পন্ন", completePi)
                }

                val okBroadcastIntent = Intent(context, com.example.domain.behavior.BehaviorCoachReceiver::class.java).apply {
                    action = com.example.domain.behavior.BehaviorCoachStore.ACTION_ACK_CLOSING_TODAY
                    putExtra(com.example.domain.behavior.BehaviorCoachStore.EXTRA_UID, item.recipientUid)
                    putExtra(com.example.domain.behavior.BehaviorCoachStore.EXTRA_NOTIF_ID, item.id)
                }
                val okPi = PendingIntent.getBroadcast(
                    context,
                    ("ok_${item.id}").hashCode(),
                    okBroadcastIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "ঠিক আছে", okPi)
            }

            val permGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            if (permGranted) {
                try {
                    manager.notify(item.id.hashCode(), builder.build())
                    postedCount += 1
                    postedIds += item.id
                    if (item.targetRoute == "school_tip" && item.targetId.isNotBlank()) {
                        postedIds += "tip_due_${item.targetId}"
                    }
                } catch (err: SecurityException) {
                    Log.w("FocusNotif", "Unable to post notification ${item.id}", err)
                } catch (err: Exception) {
                    Log.w("FocusNotif", "Unable to post notification ${item.id}", err)
                }
            }
        }

        if (postedIds.isNotEmpty()) {
            val updatedOrder = mergeBoundedHistory(trackedOrder, postedIds)
            prefs.edit().putString(KEY_PUSHED_ORDER, updatedOrder.joinToString(",")).apply()
        }
        return postedCount
    }

    fun clearTrackedNotifications(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PUSHED_ORDER)
            .apply()
    }

    fun buildLaunchIntent(
        context: Context,
        item: NotificationItem,
        autoJoin: Boolean = false,
        closingAction: String = ""
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_ID, item.id)
            putExtra(EXTRA_TARGET_ROUTE, item.targetRoute)
            putExtra(EXTRA_TARGET_ID, item.targetId)
            putExtra(EXTRA_NOTIF_TITLE, item.title)
            putExtra(EXTRA_NOTIF_BODY, item.body)
            putExtra(EXTRA_AUTO_JOIN, autoJoin)
            putExtra(EXTRA_CLOSING_ACTION, closingAction)
        }
    }

    fun parseDeepLink(intent: Intent?): NotificationDeepLink? {
        if (intent == null) return null
        val route = intent.getStringExtra(EXTRA_TARGET_ROUTE).orEmpty()
        val notifId = intent.getStringExtra(EXTRA_NOTIF_ID).orEmpty()
        val targetId = intent.getStringExtra(EXTRA_TARGET_ID).orEmpty()
        if (route.isBlank() && notifId.isBlank()) return null
        return NotificationDeepLink(
            notificationId = notifId,
            targetRoute = route,
            targetId = targetId,
            title = intent.getStringExtra(EXTRA_NOTIF_TITLE).orEmpty(),
            body = intent.getStringExtra(EXTRA_NOTIF_BODY).orEmpty(),
            autoJoin = intent.getBooleanExtra(EXTRA_AUTO_JOIN, false),
            closingAction = intent.getStringExtra(EXTRA_CLOSING_ACTION).orEmpty()
        )
    }

    fun clearDeepLinkExtras(intent: Intent?) {
        if (intent == null) return
        intent.removeExtra(EXTRA_NOTIF_ID)
        intent.removeExtra(EXTRA_TARGET_ROUTE)
        intent.removeExtra(EXTRA_TARGET_ID)
        intent.removeExtra(EXTRA_NOTIF_TITLE)
        intent.removeExtra(EXTRA_NOTIF_BODY)
        intent.removeExtra(EXTRA_AUTO_JOIN)
        intent.removeExtra(EXTRA_CLOSING_ACTION)
    }

    fun scheduleBackgroundSync(context: Context) {
        ensureChannel(context)
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        val component = ComponentName(context, NotificationSyncJobService::class.java)
        val pendingIds = scheduler.allPendingJobs.mapTo(HashSet()) { it.id }

        if (JOB_ID !in pendingIds) {
            val networkInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(networkInfo) }
        }

        if (JOB_ID_COACH_LOCAL !in pendingIds) {
            val localCoachInfo = JobInfo.Builder(JOB_ID_COACH_LOCAL, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(localCoachInfo) }
        }
    }

    /**
     * ডিভাইস বুট, আনলক বা অ্যাপ ব্যাকগ্রাউন্ড প্রসেস শুরু হলে অবিলম্বে লোকাল কোচ ও গোয়েন/জেমিনি চালায়।
     */
    fun triggerImmediateBackgroundRun(context: Context) {
        ensureChannel(context)
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        val component = ComponentName(context, NotificationSyncJobService::class.java)
        val immediateInfo = JobInfo.Builder(JOB_ID_AUTO_START_IMMEDIATE, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
            .setMinimumLatency(0L)
            .setOverrideDeadline(2_000L)
            .build()
        runCatching { scheduler.schedule(immediateInfo) }
    }
}

class NotificationSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        runCatching {
            com.example.domain.behavior.BehaviorCoachStore(applicationContext).evaluateAndDispatchForStoredUser()
        }
        runCatching {
            com.example.widget.FocusStatusWidgetProvider.refreshAllWidgets(applicationContext)
        }
        if (params?.jobId == FocusNotificationHelper.JOB_ID_COACH_LOCAL ||
            params?.jobId == FocusNotificationHelper.JOB_ID_AUTO_START_IMMEDIATE
        ) {
            activeJob?.cancel()
            activeJob = serviceScope.launch {
                try {
                    runCatching {
                        com.example.domain.gwen.AppStateRegistry.recordObserverHeartbeat("BG_JOB")
                        com.example.domain.gwen.GwenStudentBackgroundEngine
                            .runAutonomousLocalBackgroundEvaluation(applicationContext)
                    }
                } finally {
                    jobFinished(params, false)
                }
            }
            return true
        }
        val currentUser = Firebase.auth.currentUser
        if (currentUser == null) {
            activeJob?.cancel()
            activeJob = serviceScope.launch {
                try {
                    runCatching {
                        com.example.domain.gwen.GwenStudentBackgroundEngine
                            .runAutonomousLocalBackgroundEvaluation(applicationContext)
                    }
                } finally {
                    jobFinished(params, false)
                }
            }
            return true
        }
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            var reschedule = false
            try {
                val dbId = applicationContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val snap = db.collection("notifications")
                    .whereEqualTo("recipientUid", currentUser.uid)
                    .whereEqualTo("isRead", false)
                    .limit(30)
                    .get()
                    .await()
                val unread = snap.toObjects(NotificationItem::class.java)
                FocusNotificationHelper.notifyNewUnread(applicationContext, unread)

                // Check global app update config for immediate closed-app release-note alerts & 3x/day mandatory reminders
                val settingsSnap = runCatching {
                    db.collection("app_config").document("global").get().await()
                }.getOrNull()
                if (settingsSnap != null && settingsSnap.exists()) {
                    val settingsObj = settingsSnap.toObject(com.example.data.model.AppSettings::class.java)
                    if (settingsObj != null) {
                        com.example.domain.update.AppUpdateStateStore.saveRemoteSettings(applicationContext, settingsObj)
                        val dueUpdateNotifs = com.example.domain.update.AppUpdateStateStore
                            .consumeDueNotifications(applicationContext, settingsObj)
                        if (dueUpdateNotifs.isNotEmpty()) {
                            com.example.domain.behavior.BehaviorCoachStore(applicationContext)
                                .injectExternalNotifications(currentUser.uid, dueUpdateNotifs)
                        }
                    }
                }

                // Check due staggered school tips strictly for this specific user's BDT delivery date
                val tipsSnap = runCatching {
                    db.collection("school_tips").get().await()
                }.getOrNull()
                if (tipsSnap != null && !tipsSnap.isEmpty) {
                    val todayDate = com.example.domain.time.BangladeshTime.todayDate()
                    val todayIso = todayDate.toString()
                    val recentWindowStartIso = todayDate.minusDays(3L).toString()
                    val nowMs = com.example.domain.time.BangladeshTime.nowEpochMs()
                    val inboxTipIds = unread
                        .filter { it.targetRoute == "school_tip" && it.targetId.isNotBlank() }
                        .mapTo(HashSet()) { it.targetId }

                    val nowHourBdt = com.example.domain.time.BangladeshTime.nowZoned().hour
                    val tipNotifs = tipsSnap.documents.mapNotNull { doc ->
                        val tipObj = doc.toObject(com.example.data.model.SchoolTip::class.java) ?: return@mapNotNull null
                        val resolvedTip = tipObj.copy(
                            id = doc.id,
                            isPublished = doc.getBoolean("isPublished") ?: doc.getBoolean("published") ?: tipObj.isPublished
                        )
                        if (resolvedTip.title.isBlank() || resolvedTip.id in inboxTipIds) return@mapNotNull null
                        val userDeliveryDate = resolvedTip.deliveryDateForUser(currentUser.uid)
                        if (!resolvedTip.isDeliveredToUser(currentUser.uid, todayIso)) return@mapNotNull null
                        if (resolvedTip.userDeliveryHoursBdt.containsKey(currentUser.uid) &&
                            !resolvedTip.isDueForUserAtTime(currentUser.uid, todayIso, nowHourBdt)
                        ) {
                            return@mapNotNull null
                        }
                        if (resolvedTip.staggerPerUser && userDeliveryDate.length == 10 && userDeliveryDate < recentWindowStartIso) {
                            return@mapNotNull null
                        }
                        if (!resolvedTip.staggerPerUser && userDeliveryDate.length == 10 && userDeliveryDate != todayIso && !resolvedTip.isPublished) {
                            return@mapNotNull null
                        }
                        val cleanTitle = com.example.domain.gwen.GwenAvatarProgressionPolicy
                            .sanitizeNoAgeForUser("নতুন টিপস: ${resolvedTip.title}")
                        val cleanBody = com.example.domain.gwen.GwenAvatarProgressionPolicy
                            .sanitizeNoAgeForUser(resolvedTip.details.take(220))
                        NotificationItem(
                            id = "tip_due_${doc.id}",
                            recipientUid = currentUser.uid,
                            senderUid = if (resolvedTip.gwenPlannedBy.isNotBlank()) "gwen_student" else "focus_school",
                            senderName = if (resolvedTip.gwenPlannedBy.isNotBlank()) "গোয়েন" else "FOCUS স্কুল",
                            type = "SCHOOL_TIP",
                            title = cleanTitle,
                            body = cleanBody,
                            targetRoute = "school_tip",
                            targetId = doc.id,
                            isRead = false,
                            createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
                        )
                    }
                    if (tipNotifs.isNotEmpty()) {
                        FocusNotificationHelper.notifyNewUnread(applicationContext, tipNotifs)
                    }
                }

                // গোয়েন শিক্ষার্থী ব্যাকগ্রাউন্ড ইঞ্জিন: সাধারণ ব্যবহারকারীর ডিভাইসে কোনো জেমিনি API কল ছাড়াই নোটিফিকেশন চালায়
                runCatching {
                    val userDoc = db.collection("users").document(currentUser.uid).get().await()
                    val userProfile = userDoc.toObject(com.example.data.model.UserProfile::class.java)
                        ?.copy(id = userDoc.id, uid = currentUser.uid)
                    if (userProfile != null && userProfile.isActive) {
                        val gwenRepo = com.example.data.repository.GwenRepository(applicationContext)
                        val systemState = gwenRepo.getSystemStateOnce()
                        val templatesSnap = db.collection(com.example.data.repository.GwenRepository.COL_TEMPLATES)
                            .whereEqualTo("isActive", true)
                            .get()
                            .await()
                        val templates = templatesSnap.toObjects(com.example.data.model.GwenTemplate::class.java)
                        val analyticsSnap = db.collection(com.example.data.repository.GwenRepository.COL_USER_ANALYTICS)
                            .document(currentUser.uid)
                            .get()
                            .await()
                        val existingAnalytics = analyticsSnap.toObject(com.example.data.model.GwenUserAnalytics::class.java)
                            ?: com.example.data.model.GwenUserAnalytics(uid = currentUser.uid, userName = userProfile.name)

                        val todayIso = com.example.domain.time.BangladeshTime.todayIso()
                        val dueProspectsCount = db.collection("prospects")
                            .whereEqualTo("ownerUid", currentUser.uid)
                            .get()
                            .await()
                            .toObjects(com.example.data.model.Prospect::class.java)
                            .count { it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso && it.status != "CUSTOMER" }

                        val persistedCheckedIn = com.example.domain.behavior.BehaviorCoachStore(applicationContext)
                            .hasCheckedInTodayPersisted(currentUser.uid, todayIso)
                        val attendanceSnap = runCatching {
                            db.collection("attendance")
                                .document("${currentUser.uid}_$todayIso")
                                .get()
                                .await()
                        }.getOrNull()
                        val serverCheckedIn = attendanceSnap != null && attendanceSnap.exists() &&
                            (attendanceSnap.getBoolean("isCheckedIn") == true ||
                                !attendanceSnap.getString("firstCheckInTimeBdt").isNullOrBlank() ||
                                (attendanceSnap.getLong("totalMinutes") ?: 0L) > 0L ||
                                (attendanceSnap.getLong("activeCheckInMs") ?: 0L) > 0L ||
                                (attendanceSnap.get("sessions") as? List<*>)?.isNotEmpty() == true)
                        if (serverCheckedIn) {
                            com.example.domain.behavior.BehaviorCoachStore(applicationContext)
                                .markCheckedInTodayPersisted(currentUser.uid, todayIso)
                        }
                        val checkedInToday = persistedCheckedIn || serverCheckedIn

                        val studentEngine = com.example.domain.gwen.GwenStudentBackgroundEngine(applicationContext)
                        val dispatched = studentEngine.evaluateAndDispatchGwenNotification(
                            profile = userProfile,
                            systemState = systemState,
                            templates = templates,
                            analytics = existingAnalytics,
                            dueFollowUpCount = dueProspectsCount,
                            todayBookReadMinutes = 0L,
                            isCheckedInToday = checkedInToday
                        )
                        if (dispatched != null) {
                            gwenRepo.upsertUserAnalytics(
                                existingAnalytics.copy(
                                    uid = currentUser.uid,
                                    userName = userProfile.name,
                                    gender = userProfile.gender,
                                    notifSentCount = existingAnalytics.notifSentCount + 1L
                                )
                            )
                            gwenRepo.logAuditEvent(
                                what = "${userProfile.name}-কে গোয়েনের ব্যাকগ্রাউন্ড নোটিফিকেশন প্রেরণ",
                                why = dispatched.title,
                                count = 1L,
                                actor = "GWEN",
                                targetUid = currentUser.uid
                            )
                        }

                        // কেবল এডমিন ডিভাইসে দিন পরিবর্তনের পর দৈনিক ১ বার লোকাল জেমিনি শিক্ষক ট্রেনিং চালাবে
                        val isBootstrapAdmin = currentUser.email.equals(
                            com.example.data.repository.UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL,
                            ignoreCase = true
                        )
                        val cachedAdmin = com.example.domain.gwen.GwenStudentBackgroundEngine
                            .getCachedUserContext(applicationContext)?.isAdmin == true
                        val hasAdminRole = isBootstrapAdmin || cachedAdmin || runCatching {
                            db.collection("admins").document(currentUser.uid).get().await().exists()
                        }.getOrDefault(false)

                        if (hasAdminRole) {
                            val todayRun = gwenRepo.getDailyRunOnce(todayIso)
                            if (com.example.domain.gwen.GeminiQuotaCalibrator.shouldRunDailyTeacher(systemState, todayRun, todayIso)) {
                                if (com.example.domain.gwen.GeminiQuotaCalibrator.hasQuotaRemaining(systemState, todayIso)) {
                                    val keyStore = com.example.data.local.GwenLocalKeyStore(applicationContext)
                                    val teacherService = com.example.data.remote.GwenGeminiTeacherService(
                                        backupKeyProvider = { keyStore.getBackupApiKey() }
                                    )
                                    val allAnalytics = gwenRepo.getAllUserAnalyticsOnce()
                                    val recentFeedback = gwenRepo.getRecentFeedbackOnce()
                                    runCatching {
                                        val result = teacherService.runDailyTeacherAnalysis(
                                            systemState = systemState,
                                            userAnalytics = allAnalytics,
                                            recentFeedback = recentFeedback,
                                            todayIsoBdt = todayIso
                                        )
                                        gwenRepo.commitDailyTeacherOutcome(
                                            actorUid = currentUser.uid,
                                            todayIsoBdt = todayIso,
                                            currentState = systemState,
                                            allAnalytics = allAnalytics,
                                            totalCollectedRecords = systemState.totalCollectedRecords,
                                            iqDelta = result.iqDelta,
                                            ruleSummaryBn = result.ruleSummaryBn,
                                            trainingSummaryBn = result.trainingSummaryBn,
                                            generatedTemplates = result.templates,
                                            hit429 = result.hit429
                                        )
                                    }.onFailure { err ->
                                        val errMsg = err.localizedMessage ?: "ব্যাকগ্রাউন্ড ট্রেনিং ত্রুটি"
                                        val hit429 = "429" in errMsg || "quota" in errMsg.lowercase()
                                        gwenRepo.recordDailyTeacherFailureOrQuotaSkip(
                                            actorUid = currentUser.uid,
                                            todayIsoBdt = todayIso,
                                            currentState = systemState,
                                            status = "FAILED",
                                            errorMessage = errMsg,
                                            hit429 = hit429
                                        )
                                    }
                                }
                            }
                        }
                    }
                }.onFailure { gwenErr ->
                    Log.w("FocusNotifJob", "গোয়েন ব্যাকগ্রাউন্ড মূল্যায়নে ত্রুটি", gwenErr)
                }
            } catch (e: Exception) {
                Log.w("FocusNotifJob", "Background notification sync failed", e)
                reschedule = true
            } finally {
                jobFinished(params, reschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}

class NotificationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val handledActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
        if (action in handledActions) {
            val appCtx = context.applicationContext
            val userUnlocked = runCatching {
                appCtx.getSystemService(UserManager::class.java)?.isUserUnlocked != false
            }.getOrDefault(true)
            if (!userUnlocked) return

            val pendingResult = goAsync()
            val job = kotlinx.coroutines.SupervisorJob()
            kotlinx.coroutines.CoroutineScope(job + kotlinx.coroutines.Dispatchers.IO).launch {
                val wakeLock = runCatching {
                    appCtx.getSystemService(PowerManager::class.java)
                        ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FOCUS:BootAutoStart")
                        ?.apply { acquire(8_000L) }
                }.getOrNull()
                try {
                    kotlinx.coroutines.withTimeoutOrNull(7_500L) {
                        FocusNotificationHelper.ensureChannel(appCtx)
                        FocusNotificationHelper.scheduleBackgroundSync(appCtx)
                        FocusNotificationHelper.triggerImmediateBackgroundRun(appCtx)
                        runCatching {
                            com.example.domain.behavior.BehaviorCoachStore(appCtx)
                                .evaluateAndDispatchForStoredUser()
                        }
                        runCatching {
                            com.example.widget.FocusStatusWidgetProvider.refreshAllWidgets(appCtx)
                        }
                        runCatching {
                            GwenMasterEngine.initializeAutonomousAdminLink(appCtx)
                        }
                        runCatching {
                            com.example.domain.gwen.GwenMidnightTrainingWorker.scheduleMidnightTraining(appCtx)
                        }
                    }
                } finally {
                    runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                    pendingResult.finish()
                    job.cancel()
                }
            }
        }
    }
}
