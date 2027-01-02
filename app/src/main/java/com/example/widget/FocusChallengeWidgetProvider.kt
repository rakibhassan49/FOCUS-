package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FocusChallengeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appCtx = context.applicationContext
        val idsCopy = appWidgetIds.copyOf()
        val pendingResult = goAsync()
        val job = SupervisorJob()
        CoroutineScope(job + Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                    val snapshot = FocusWidgetStateStore.load(appCtx)
                    idsCopy.forEach { widgetId ->
                        FocusStatusWidgetProvider.updateSingleWidget(
                            context = appCtx,
                            appWidgetManager = appWidgetManager,
                            appWidgetId = widgetId,
                            snapshot = snapshot,
                            style = WidgetStyle.CHALLENGE,
                            providerClass = FocusChallengeWidgetProvider::class.java
                        )
                    }
                    FocusStatusWidgetProvider.scheduleBoundaryAlarms(appCtx, snapshot)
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
        val job = SupervisorJob()
        CoroutineScope(job + Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                    val snapshot = FocusWidgetStateStore.load(appCtx)
                    FocusStatusWidgetProvider.refreshAllWidgets(appCtx, snapshot)
                    FocusStatusWidgetProvider.scheduleBoundaryAlarms(appCtx, snapshot)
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
            FocusStatusWidgetProvider.ACTION_REFRESH_WIDGET -> {
                val pendingResult = goAsync()
                val job = SupervisorJob()
                CoroutineScope(job + Dispatchers.IO).launch {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                            val snapshot = FocusWidgetStateStore.load(appCtx)
                            FocusStatusWidgetProvider.refreshAllWidgets(appCtx, snapshot)
                            FocusStatusWidgetProvider.scheduleBoundaryAlarms(appCtx, snapshot)
                        }
                    } finally {
                        pendingResult.finish()
                        job.cancel()
                    }
                }
            }
            FocusStatusWidgetProvider.ACTION_TOGGLE_CHECKIN -> {
                val snapshot = FocusWidgetStateStore.load(appCtx)
                if (snapshot.uid.isBlank() || !snapshot.isActiveUser) {
                    val route = if (snapshot.uid.isNotBlank()) "profile" else "home"
                    FocusStatusWidgetProvider.openMainActivity(appCtx, route)
                    return
                }
                val pendingResult = goAsync()
                val job = SupervisorJob()
                CoroutineScope(job + Dispatchers.IO).launch {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(7_000L) {
                            FocusStatusWidgetProvider.toggleCheckInFromWidget(appCtx, snapshot)
                        }
                    } finally {
                        pendingResult.finish()
                        job.cancel()
                    }
                }
            }
        }
    }
}
