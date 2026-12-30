package com.example

import android.app.Application
import com.example.domain.behavior.BehaviorCoachStore
import com.example.domain.notifications.FocusNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ensures notification channels exist immediately while deferring heavy background
 * watchdog, alarm, and worker scheduling off the main thread for fast cold starts.
 */
class FocusApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.example.domain.perf.StartupTimingTracker.markAppCreate()
        com.example.domain.perf.StartupTimingTracker.measure("notif_channel_init") {
            FocusNotificationHelper.ensureChannel(this)
        }
        val appCtx = applicationContext
        appScope.launch {
            // প্রথম ফ্রেম ও লোকাল হোমস্ক্রিন তাৎক্ষণিক দেখানোর জন্য ভারী স্টোরগুলো অল্প পরে ব্যাকগ্রাউন্ড IO-তে ওয়ার্ম করা হচ্ছে
            kotlinx.coroutines.delay(2500L)
            com.example.domain.perf.StartupTimingTracker.measure("app_io_warmup") {
                runCatching { com.example.data.local.FocusDatabase.getInstance(appCtx) }
            }
        }
        appScope.launch {
            kotlinx.coroutines.delay(10_000L)
            runCatching { FocusNotificationHelper.scheduleBackgroundSync(appCtx) }
            runCatching { com.example.domain.gwen.AppStateRegistry.recordObserverHeartbeat("APP_START") }
            runCatching { BehaviorCoachStore(appCtx).armAlarmsForStoredUser() }
            runCatching { com.example.domain.gwen.GwenMasterEngine.initializeAutonomousAdminLink(appCtx) }
            runCatching { com.example.domain.gwen.GwenMidnightTrainingWorker.scheduleMidnightTraining(appCtx) }
        }
    }
}
