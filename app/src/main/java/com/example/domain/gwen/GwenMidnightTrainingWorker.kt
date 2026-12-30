package com.example.domain.gwen

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.GwenLocalKeyStore
import com.example.data.remote.GwenGeminiTeacherService
import com.example.domain.time.BangladeshTime
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * লোকাল Gemini API Key ব্যবহার করে বাংলাদেশ সময় (Asia/Dhaka, BDT) অনুযায়ী
 * প্রতিদিন ন্যূনতম ৩০ বার (প্রতি ৪৫ মিনিটে ১ বার = দিনে ৩২টি স্লট)
 * WorkManager দিয়ে গোয়েন (G.W.E.N)-এর অটোমেটিক ট্রেনিং চালায়।
 */
class GwenMidnightTrainingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val brainStore = GwenLocalBrainStore.getInstance(applicationContext)
        val quotaManager = GwenDailyQuotaManager.getInstance(applicationContext)
        val pointIqEngine = GwenPointIqEngine.getInstance(applicationContext)
        val keyStore = GwenLocalKeyStore(applicationContext)

        if (!quotaManager.isAutoTrainingEnabled()) {
            return Result.success()
        }

        if (!quotaManager.canRunAutoTraining()) {
            val skipMsg = "৮০% অটো-বাজেট পূর্ণ; বাকি ২০% কোটা ম্যানুয়াল ট্রেনিং ও চ্যাটের জন্য সংরক্ষিত।"
            quotaManager.recordAutoTrainSkipped(skipMsg)
            brainStore.recordTrainingFailure(
                source = SOURCE_MIDNIGHT_WORK,
                errorMessage = skipMsg
            )
            scheduleMidnightTraining(applicationContext)
            return Result.success()
        }

        val todayIso = BangladeshTime.todayIso()
        val apiKey = keyStore.getBackupApiKey().trim()
        if (apiKey.isBlank()) {
            val msg = "অটো-ট্রেনিং বাদ গেছে: লোকাল Gemini API Key সেট করা নেই।"
            quotaManager.recordAutoTrainError(msg)
            brainStore.recordTrainingFailure(
                source = SOURCE_MIDNIGHT_WORK,
                errorMessage = msg
            )
            return Result.failure()
        }

        val centralRepo = com.example.data.repository.GwenCentralBrainRepository(applicationContext)
        val teacher = GwenGeminiTeacherService(backupKeyProvider = { apiKey })
        val remoteTelemetry = runCatching { centralRepo.fetchTelemetrySummaryForTraining() }.getOrDefault("")
        val situationSummary = buildString {
            append(brainStore.getCachedSituationSummary())
            if (remoteTelemetry.isNotBlank()) {
                append("\n\nসকল ব্যবহারকারীর রিয়েল-টাইম টেলিমেট্রি:\n")
                append(remoteTelemetry)
            }
        }
        return try {
            val payload = teacher.trainGwenBrainWithGemini(
                situationSummary = situationSummary,
                todayIsoBdt = BangladeshTime.todayIso(),
                isOnline = true
            )
            val merged = brainStore.mergeBrainPayload(
                payload = payload,
                source = SOURCE_MIDNIGHT_WORK
            )
            val newCount = incrementTodayAutoTrainCount(applicationContext, todayIso)
            quotaManager.recordSuccessfulApiCall(
                isAutoTraining = true,
                addedWords = 0,
                addedSentences = merged.addedDialogues
            )
            pointIqEngine.recordSentencesLearned(merged.addedDialogues)
            brainStore.setNextMidnightScheduleLabel(formatAutoTrainScheduleLabelBdt(newCount))
            // কেন্দ্রীয় Firestore ব্রেইনে নতুন বাক্য (pending কিউতে) ও মেটাডেটা সিঙ্ক
            runCatching {
                payload.dialogues.take(20).forEach { d ->
                    centralRepo.enqueueVerificationItem(
                        com.example.data.repository.GwenCentralBrainRepository.VerificationItem(
                            text = d.textBn,
                            mood = d.mood,
                            allowedSituations = (d.allowedSituations + d.situation).filter { it.isNotBlank() }.distinct(),
                            reusable = d.reusable,
                            targetRoute = d.targetRoute,
                            kind = "SITUATIONAL",
                            status = "pending",
                            createdBy = "GEMINI",
                            createdDateBdt = BangladeshTime.todayIso()
                        )
                    )
                }
                centralRepo.pushBrainMetaFromLocal(incrementVersion = true)
            }
            scheduleMidnightTraining(applicationContext)
            Result.success()
        } catch (ex: GwenGeminiTeacherService.GeminiApiException) {
            quotaManager.recordAutoTrainError(ex.message)
            brainStore.recordTrainingFailure(
                source = SOURCE_MIDNIGHT_WORK,
                errorMessage = ex.message
            )
            Log.w(TAG, "Midnight training failed: ${ex.kind} - ${ex.message}")
            when (ex.kind) {
                GwenGeminiTeacherService.ErrorKind.INVALID_API_KEY,
                GwenGeminiTeacherService.ErrorKind.NO_API_KEY -> Result.failure()
                else -> Result.retry()
            }
        } catch (t: Throwable) {
            val msg = t.localizedMessage?.ifBlank { "অজানা ত্রুটি" } ?: "অজানা ত্রুটি"
            val fullMsg = "রাত ১২:০০ অটো-ট্রেনিং ব্যর্থ: $msg"
            quotaManager.recordAutoTrainError(fullMsg)
            brainStore.recordTrainingFailure(
                source = SOURCE_MIDNIGHT_WORK,
                errorMessage = fullMsg
            )
            Log.e(TAG, "Unexpected midnight training error", t)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "GwenAutoTrainer"
        private const val PREFS_NAME = "gwen_auto_training_counter"
        private const val KEY_COUNT_DATE_BDT = "count_date_bdt"
        private const val KEY_COUNT_TODAY = "count_today"
        const val UNIQUE_WORK_NAME = "gwen_midnight_bdt_training"
        const val SOURCE_MIDNIGHT_WORK = "LOCAL_API_AUTO_30X"
        const val MIN_DAILY_AUTO_TRAINING_RUNS = 30
        const val AUTO_TRAIN_INTERVAL_MINUTES = 45L // ২৪ ঘণ্টায় ৩২টি স্লট (>= ৩০ বার/দিন)

        fun getTodayAutoTrainCount(
            context: Context,
            todayIsoBdt: String = BangladeshTime.todayIso()
        ): Int {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedDate = prefs.getString(KEY_COUNT_DATE_BDT, "").orEmpty()
            return if (savedDate == todayIsoBdt) prefs.getInt(KEY_COUNT_TODAY, 0).coerceAtLeast(0) else 0
        }

        fun incrementTodayAutoTrainCount(
            context: Context,
            todayIsoBdt: String = BangladeshTime.todayIso()
        ): Int {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val next = getTodayAutoTrainCount(context, todayIsoBdt) + 1
            prefs.edit()
                .putString(KEY_COUNT_DATE_BDT, todayIsoBdt)
                .putInt(KEY_COUNT_TODAY, next)
                .apply()
            return next
        }

        fun formatAutoTrainScheduleLabelBdt(todayCount: Int): String {
            val cBn = BangladeshTime.toBengaliDigits(todayCount.toString())
            val tBn = BangladeshTime.toBengaliDigits(MIN_DAILY_AUTO_TRAINING_RUNS.toString())
            return "প্রতি ৪৫ মিনিটে অটো (দৈনিক $tBn+ বার) • আজ: $cBn/$tBn"
        }

        /**
         * পরবর্তী বাংলাদেশ সময় (Asia/Dhaka) রাত ১২:০০টা পর্যন্ত সঠিক মিলিসেকেন্ড ডিলে হিসাব করে।
         */
        fun computeDelayToNextMidnightBdtMs(nowBdt: ZonedDateTime = BangladeshTime.nowZoned()): Long {
            val nextMidnight = nowBdt.toLocalDate().plusDays(1).atStartOfDay(BangladeshTime.ZONE_DHAKA)
            return Duration.between(nowBdt, nextMidnight).toMillis().coerceAtLeast(60_000L)
        }

        fun formatNextMidnightLabelBdt(nowBdt: ZonedDateTime = BangladeshTime.nowZoned()): String {
            val nextMidnight = nowBdt.toLocalDate().plusDays(1).atStartOfDay(BangladeshTime.ZONE_DHAKA)
            return nextMidnight.format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a")) + " BDT"
        }

        /**
         * লোকাল API ব্যবহার করে দিনে ন্যূনতম ৩০ বার (প্রতি ৪৫ মিনিটে) অটো-ট্রেনিং শিডিউল করে।
         */
        fun scheduleMidnightTraining(context: Context) {
            val appCtx = context.applicationContext
            val quotaManager = GwenDailyQuotaManager.getInstance(appCtx)
            if (!quotaManager.isAutoTrainingEnabled()) {
                runCatching {
                    WorkManager.getInstance(appCtx).cancelUniqueWork(UNIQUE_WORK_NAME)
                    GwenLocalBrainStore.getInstance(appCtx)
                        .setNextMidnightScheduleLabel("অটো-ট্রেনিং বন্ধ (এডমিন সেটিংস)")
                }
                return
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<GwenMidnightTrainingWorker>(
                AUTO_TRAIN_INTERVAL_MINUTES,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .addTag(UNIQUE_WORK_NAME)
                .build()

            runCatching {
                WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
                val count = getTodayAutoTrainCount(appCtx)
                GwenLocalBrainStore.getInstance(appCtx)
                    .setNextMidnightScheduleLabel(formatAutoTrainScheduleLabelBdt(count))
            }.onFailure { err ->
                Log.w(TAG, "Failed to schedule 30x/day auto training", err)
            }
        }
    }
}
