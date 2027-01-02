package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AttendanceLocalStore
import com.example.data.model.UserProfile
import com.example.data.remote.NetworkMonitor
import com.example.data.repository.OpsAndChatRepository
import com.example.domain.behavior.BehaviorCoachStore
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.time.BangladeshTime
import com.example.domain.widget.FocusWidgetEvaluator
import com.example.domain.widget.FocusWidgetSnapshot
import com.example.domain.widget.WidgetThemeMode
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZonedDateTime

enum class WidgetStyle(
    val layoutResId: Int,
    val hasStatusHint: Boolean,
    val hasProgressBar: Boolean
) {
    CLASSIC(R.layout.focus_widget_layout, hasStatusHint = true, hasProgressBar = true),
    COMPACT(R.layout.focus_widget_compact_layout, hasStatusHint = false, hasProgressBar = false),
    CHALLENGE(R.layout.focus_widget_challenge_layout, hasStatusHint = true, hasProgressBar = true)
}

class FocusStatusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appCtx = context.applicationContext
        val idsCopy = appWidgetIds.copyOf()
        val pendingResult = goAsync()
        val job = kotlinx.coroutines.SupervisorJob()
        CoroutineScope(job + Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                    val snapshot = FocusWidgetStateStore.load(appCtx)
                    idsCopy.forEach { widgetId ->
                        updateSingleWidget(
                            context = appCtx,
                            appWidgetManager = appWidgetManager,
                            appWidgetId = widgetId,
                            snapshot = snapshot,
                            style = WidgetStyle.CLASSIC,
                            providerClass = FocusStatusWidgetProvider::class.java
                        )
                    }
                    scheduleBoundaryAlarms(appCtx, snapshot)
                }
            } finally {
                pendingResult.finish()
                job.cancel()
            }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val appCtx = context.applicationContext
        val pendingResult = goAsync()
        val job = kotlinx.coroutines.SupervisorJob()
        CoroutineScope(job + Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                    val snapshot = FocusWidgetStateStore.load(appCtx)
                    refreshAllWidgets(appCtx, snapshot)
                    scheduleBoundaryAlarms(appCtx, snapshot)
                }
            } finally {
                pendingResult.finish()
                job.cancel()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appCtx = context.applicationContext
        when (intent.action) {
            ACTION_REFRESH_WIDGET -> {
                val pendingResult = goAsync()
                val job = kotlinx.coroutines.SupervisorJob()
                CoroutineScope(job + Dispatchers.IO).launch {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                            val snapshot = FocusWidgetStateStore.load(appCtx)
                            refreshAllWidgets(appCtx, snapshot)
                            scheduleBoundaryAlarms(appCtx, snapshot)
                        }
                    } finally {
                        pendingResult.finish()
                        job.cancel()
                    }
                }
            }
            ACTION_TOGGLE_CHECKIN -> {
                val snapshot = FocusWidgetStateStore.load(appCtx)
                if (snapshot.uid.isBlank() || !snapshot.isActiveUser) {
                    val route = if (snapshot.uid.isNotBlank()) "profile" else "home"
                    openMainActivity(appCtx, route)
                    return
                }
                val pendingResult = goAsync()
                val job = kotlinx.coroutines.SupervisorJob()
                CoroutineScope(job + Dispatchers.IO).launch {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(7_000L) {
                            toggleCheckInFromWidget(appCtx, snapshot)
                        }
                    } finally {
                        pendingResult.finish()
                        job.cancel()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_CHECKIN = "com.example.widget.ACTION_TOGGLE_CHECKIN"
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_WIDGET"
        private const val WIDGET_ALARM_BASE_REQ = 84210

        internal fun providerSpecs(): List<Pair<Class<out AppWidgetProvider>, WidgetStyle>> = listOf(
            FocusStatusWidgetProvider::class.java to WidgetStyle.CLASSIC,
            FocusCompactWidgetProvider::class.java to WidgetStyle.COMPACT,
            FocusChallengeWidgetProvider::class.java to WidgetStyle.CHALLENGE
        )

        fun getTotalInstalledWidgetCount(context: Context): Int {
            val mgr = AppWidgetManager.getInstance(context) ?: return 0
            return providerSpecs().sumOf { (cls, _) ->
                runCatching { mgr.getAppWidgetIds(ComponentName(context, cls)).size }.getOrDefault(0)
            }
        }

        internal suspend fun toggleCheckInFromWidget(
            appCtx: Context,
            snapshot: FocusWidgetSnapshot
        ) {
            val todayIso = BangladeshTime.todayIso()
            val localStore = AttendanceLocalStore(appCtx)
            val networkMonitor = NetworkMonitor(appCtx)
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appCtx) }
            }
            val db = runCatching {
                FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
            }.getOrNull()

            val fakeUser = UserProfile(
                id = snapshot.uid,
                uid = snapshot.uid,
                name = snapshot.userName,
                ancestorUids = snapshot.ancestorUids,
                isActive = snapshot.isActiveUser
            )

            var checkedInResult: Boolean? = null
            if (db != null) {
                val opsRepo = OpsAndChatRepository(db, { networkMonitor.checkCurrentlyOnline() }, localStore)
                val knownLocal = localStore.getAttendanceOnce(snapshot.uid)
                val res = opsRepo.toggleCheckInOut(
                    user = fakeUser,
                    cycleEndDay = snapshot.cycleEndDay,
                    knownAttendance = knownLocal
                )
                checkedInResult = res.getOrNull()
            }

            val nowCheckedIn = checkedInResult ?: !snapshot.isCurrentlyCheckedIn
            val coachStore = BehaviorCoachStore(appCtx)
            if (nowCheckedIn) {
                coachStore.recordCheckInEvent(
                    uid = snapshot.uid,
                    userName = snapshot.userName,
                    isActive = snapshot.isActiveUser,
                    challengeActiveToday = snapshot.hasRunningChallenge
                )
            } else {
                coachStore.recordCheckOutEvent(
                    uid = snapshot.uid,
                    userName = snapshot.userName,
                    isActive = snapshot.isActiveUser,
                    challengeActiveToday = snapshot.hasRunningChallenge
                )
            }

            val updatedSnapshot = snapshot.copy(
                snapshotDateIso = todayIso,
                isCurrentlyCheckedIn = nowCheckedIn,
                hasCheckedInToday = snapshot.hasCheckedInToday || nowCheckedIn
            )
            FocusWidgetStateStore.save(appCtx, updatedSnapshot)
            refreshAllWidgets(appCtx, updatedSnapshot)
            scheduleBoundaryAlarms(appCtx, updatedSnapshot)
        }

        internal fun openMainActivity(context: Context, route: String) {
            val launch = Intent(context, MainActivity::class.java).apply {
                putExtra(FocusNotificationHelper.EXTRA_TARGET_ROUTE, route)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            runCatching { context.startActivity(launch) }
        }

        fun refreshAllWidgets(
            context: Context,
            snapshot: FocusWidgetSnapshot = FocusWidgetStateStore.load(context)
        ) {
            val appCtx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appCtx) ?: return
            var anyInstalled = false
            providerSpecs().forEach { (cls, style) ->
                val ids = runCatching {
                    mgr.getAppWidgetIds(ComponentName(appCtx, cls))
                }.getOrDefault(IntArray(0))
                if (ids.isNotEmpty()) {
                    anyInstalled = true
                    ids.forEach { widgetId ->
                        updateSingleWidget(
                            context = appCtx,
                            appWidgetManager = mgr,
                            appWidgetId = widgetId,
                            snapshot = snapshot,
                            style = style,
                            providerClass = cls
                        )
                    }
                }
            }
            if (anyInstalled) {
                scheduleBoundaryAlarms(appCtx, snapshot)
            }
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            snapshot: FocusWidgetSnapshot = FocusWidgetStateStore.load(context),
            nowBdt: ZonedDateTime = ZonedDateTime.now(BangladeshTime.BD_ZONE),
            style: WidgetStyle = WidgetStyle.CLASSIC,
            providerClass: Class<out AppWidgetProvider> = FocusStatusWidgetProvider::class.java
        ) {
            val appearance = FocusWidgetEvaluator.evaluateAppearance(snapshot, nowBdt)
            val views = RemoteViews(context.packageName, style.layoutResId)

            val semanticButtonBg = when (appearance.themeMode) {
                WidgetThemeMode.MISSED_CHECKIN_ORANGE -> 0xFFFB8C00.toInt()
                WidgetThemeMode.EVENING_SHORTFALL_RED -> 0xFFE53935.toInt()
                WidgetThemeMode.NORMAL -> appearance.buttonBgColorInt
                else -> appearance.buttonBgColorInt
            }
            val semanticButtonText = 0xFFFFFFFF.toInt()

            val displayFont = loadBengaliWidgetTypeface(context, R.font.hind_siliguri)
            val bodyFont = loadBengaliWidgetTypeface(context, R.font.noto_sans_bengali)

            val headlineSp = when (style) {
                WidgetStyle.COMPACT -> 15f
                WidgetStyle.CLASSIC, WidgetStyle.CHALLENGE -> 17f
            }
            val hintSp = 13f
            val todaySp = when (style) {
                WidgetStyle.COMPACT -> 12f
                WidgetStyle.CLASSIC -> 13f
                WidgetStyle.CHALLENGE -> 14f
            }
            val btnSp = when (style) {
                WidgetStyle.CLASSIC -> 14f
                WidgetStyle.COMPACT, WidgetStyle.CHALLENGE -> 13f
            }

            setTextBitmapOnImageView(
                views = views,
                viewId = R.id.widget_headline,
                context = context,
                text = appearance.headlineText,
                colorInt = appearance.transparentHeadlineColorInt,
                textSizeSp = headlineSp,
                typeface = displayFont,
                maxLines = 1,
                maxWidthDp = 240f,
                wrapWidthToText = false,
                centerAlign = false,
                withShadow = true
            )

            if (style.hasStatusHint) {
                setTextBitmapOnImageView(
                    views = views,
                    viewId = R.id.widget_status_hint,
                    context = context,
                    text = appearance.statusHintText,
                    colorInt = appearance.transparentAccentColorInt,
                    textSizeSp = hintSp,
                    typeface = bodyFont,
                    maxLines = 1,
                    maxWidthDp = 240f,
                    wrapWidthToText = false,
                    centerAlign = false,
                    withShadow = true
                )
            }

            setTextBitmapOnImageView(
                views = views,
                viewId = R.id.widget_today_work,
                context = context,
                text = appearance.todayWorkText,
                colorInt = appearance.transparentHeadlineColorInt,
                textSizeSp = todaySp,
                typeface = bodyFont,
                maxLines = if (style == WidgetStyle.COMPACT) 1 else 2,
                maxWidthDp = if (style == WidgetStyle.CHALLENGE) 310f else 240f,
                wrapWidthToText = false,
                centerAlign = false,
                withShadow = true
            )

            if (style.hasProgressBar) {
                views.setProgressBar(R.id.widget_progress_bar, 100, appearance.progressPercentInt, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val barColor = when (appearance.themeMode) {
                        WidgetThemeMode.MISSED_CHECKIN_ORANGE,
                        WidgetThemeMode.EVENING_SHORTFALL_RED -> appearance.transparentAccentColorInt
                        else -> semanticButtonBg
                    }
                    runCatching {
                        views.setColorStateList(
                            R.id.widget_progress_bar,
                            "setProgressTintList",
                            ColorStateList.valueOf(barColor)
                        )
                    }
                }
            }

            views.setInt(R.id.widget_checkin_btn_bg, "setColorFilter", semanticButtonBg)
            setTextBitmapOnImageView(
                views = views,
                viewId = R.id.widget_checkin_btn_text,
                context = context,
                text = appearance.checkButtonText,
                colorInt = semanticButtonText,
                textSizeSp = btnSp,
                typeface = displayFont,
                maxLines = 1,
                maxWidthDp = 96f,
                wrapWidthToText = true,
                centerAlign = true,
                withShadow = false
            )

            // Open app on widget tap
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(FocusNotificationHelper.EXTRA_TARGET_ROUTE, appearance.targetRouteOnTap)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                WIDGET_ALARM_BASE_REQ + appWidgetId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_info_area, openAppPending)

            // Toggle Check-In / Check-Out (or open profile/app if inactive/signed out)
            val togglePending = if (snapshot.uid.isBlank() || !snapshot.isActiveUser) {
                openAppPending
            } else {
                val toggleIntent = Intent(context, providerClass).apply {
                    action = ACTION_TOGGLE_CHECKIN
                }
                PendingIntent.getBroadcast(
                    context,
                    WIDGET_ALARM_BASE_REQ + 500 + style.ordinal,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
            views.setOnClickPendingIntent(R.id.widget_checkin_btn_container, togglePending)

            runCatching {
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun loadBengaliWidgetTypeface(context: Context, fontResId: Int): Typeface {
            val loaded = runCatching { ResourcesCompat.getFont(context, fontResId) }.getOrNull()
            return if (loaded != null) {
                runCatching { Typeface.create(loaded, Typeface.BOLD) }.getOrDefault(loaded)
            } else {
                Typeface.DEFAULT_BOLD
            }
        }

        private fun setTextBitmapOnImageView(
            views: RemoteViews,
            viewId: Int,
            context: Context,
            text: String,
            colorInt: Int,
            textSizeSp: Float,
            typeface: Typeface,
            maxLines: Int,
            maxWidthDp: Float,
            wrapWidthToText: Boolean,
            centerAlign: Boolean,
            withShadow: Boolean
        ) {
            val bitmap = renderWidgetTextBitmap(
                context = context,
                text = text,
                colorInt = colorInt,
                textSizeSp = textSizeSp,
                typeface = typeface,
                maxLines = maxLines,
                maxWidthDp = maxWidthDp,
                wrapWidthToText = wrapWidthToText,
                centerAlign = centerAlign,
                withShadow = withShadow
            )
            views.setImageViewBitmap(viewId, bitmap)
            views.setContentDescription(viewId, text)
        }

        internal fun renderWidgetTextBitmap(
            context: Context,
            text: String,
            colorInt: Int,
            textSizeSp: Float,
            typeface: Typeface,
            maxLines: Int = 1,
            maxWidthDp: Float = 240f,
            wrapWidthToText: Boolean = false,
            centerAlign: Boolean = false,
            withShadow: Boolean = true
        ): Bitmap {
            val density = context.resources.displayMetrics.density.coerceIn(1.5f, 3.0f)
            val safeText = text.ifBlank { " " }
            val padPx = if (withShadow) (4f * density).toInt() else (2f * density).toInt()

            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = colorInt
                textSize = textSizeSp * density
                this.typeface = typeface
                if (withShadow) {
                    setShadowLayer(3.5f * density, 1f * density, 1.5f * density, 0xCC000000.toInt())
                }
            }

            val maxContentWidthPx = (maxWidthDp * density).toInt().coerceAtLeast(32)
            val measuredTextWidthPx = kotlin.math.ceil(paint.measureText(safeText).toDouble()).toInt()
            val contentWidthPx = if (wrapWidthToText) {
                measuredTextWidthPx.coerceIn(16, maxContentWidthPx)
            } else {
                maxContentWidthPx
            }

            val alignment = if (centerAlign) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
            val layout = StaticLayout.Builder
                .obtain(safeText, 0, safeText.length, paint, contentWidthPx)
                .setAlignment(alignment)
                .setIncludePad(false)
                .setLineSpacing(0f, 1.08f)
                .setMaxLines(maxLines.coerceAtLeast(1))
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

            val bitmapWidth = (contentWidthPx + padPx * 2).coerceAtLeast(1)
            val bitmapHeight = (layout.height + padPx * 2).coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.save()
            canvas.translate(padPx.toFloat(), padPx.toFloat())
            layout.draw(canvas)
            canvas.restore()
            return bitmap
        }

        internal fun scheduleBoundaryAlarms(context: Context, snapshot: FocusWidgetSnapshot) {
            if (getTotalInstalledWidgetCount(context) <= 0) return

            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            val nowBdt = ZonedDateTime.now(BangladeshTime.BD_ZONE)
            val today = nowBdt.toLocalDate()
            val nowMs = nowBdt.toInstant().toEpochMilli()

            val checkInTriggerMin = (snapshot.normalCheckInMinuteBdt + 1).coerceIn(1, 1439)
            val boundaryMinutes = listOf(
                1 to checkInTriggerMin,      // 1 min after learned check-in time -> Orange check
                2 to 18 * 60,                // 6:00 PM BDT -> Evening Red check
                3 to 20 * 60,                // 8:00 PM BDT -> Periodic check
                4 to 1                       // 12:01 AM BDT tomorrow -> Midnight reset
            )
            boundaryMinutes.forEach { (slot, minOfDay) ->
                val time = LocalTime.of(minOfDay / 60, minOfDay % 60)
                var triggerZdt = ZonedDateTime.of(today, time, BangladeshTime.BD_ZONE)
                if (triggerZdt.toInstant().toEpochMilli() <= nowMs) {
                    triggerZdt = ZonedDateTime.of(today.plusDays(1), time, BangladeshTime.BD_ZONE)
                }
                val intent = Intent(context, FocusStatusWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH_WIDGET
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    WIDGET_ALARM_BASE_REQ + 900 + slot,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                runCatching {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerZdt.toInstant().toEpochMilli(),
                        pi
                    )
                }
            }
        }
    }
}
