package com.example.domain.perf

import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicLong

/**
 * রিয়েল কোল্ড-স্টার্ট সময় পরিমাপক (কোনো ডামি বা আনুমানিক সংখ্যা নয়)।
 * Application -> Activity -> ViewModel -> FirstFrame -> FullyDrawn প্রতিটি ধাপের
 * বাস্তব elapsedRealtime() মিলিসেকেন্ড Logcat-এ ("FocusStartup") লগ করে।
 */
object StartupTimingTracker {
    private const val TAG = "FocusStartup"
    private val appStartMs = AtomicLong(0L)
    private val firstFrameReported = AtomicLong(0L)
    private val vmCreatedMs = AtomicLong(0L)
    private var clockProvider: () -> Long = { SystemClock.elapsedRealtime() }

    internal fun setClockProviderForTest(provider: () -> Long) {
        clockProvider = provider
    }

    internal fun resetForTest() {
        appStartMs.set(0L)
        vmCreatedMs.set(0L)
        firstFrameReported.set(0L)
        activeSpans.clear()
        loggedOnceStages.clear()
    }

    fun markAppCreate() {
        val now = clockProvider()
        appStartMs.compareAndSet(0L, now)
        log("app_create", 0L)
    }

    fun markActivityCreate() {
        val now = ensureStart(clockProvider())
        log("activity_create", elapsedSinceStart(now))
    }

    fun markViewModelCreate() {
        val now = ensureStart(clockProvider())
        if (vmCreatedMs.compareAndSet(0L, now)) {
            log("viewmodel_create", elapsedSinceStart(now))
        }
    }

    /**
     * প্রথমবার ফ্রেম ড্র হলে true রিটার্ন করে (ইডেমপোটেন্ট — একবারই রিপোর্ট করে)।
     */
    fun markFirstFrameDrawn(): Boolean {
        val now = ensureStart(clockProvider())
        if (firstFrameReported.compareAndSet(0L, now)) {
            log("first_frame_drawn", elapsedSinceStart(now))
            return true
        }
        return false
    }

    fun elapsedSinceAppStartMs(): Long {
        val start = appStartMs.get()
        if (start == 0L) return 0L
        return (clockProvider() - start).coerceAtLeast(0L)
    }

    private val activeSpans = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val loggedOnceStages = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun beginSpan(label: String) {
        activeSpans[label] = clockProvider()
    }

    fun endSpan(label: String): Long {
        val now = ensureStart(clockProvider())
        val started = activeSpans.remove(label) ?: return 0L
        val durationMs = (now - started).coerceAtLeast(0L)
        runCatching {
            Log.i(TAG, "span=$label duration_ms=$durationMs elapsed_ms=${elapsedSinceStart(now)}")
        }
        return durationMs
    }

    fun markStageOnce(stage: String) {
        if (loggedOnceStages.add(stage)) {
            val now = ensureStart(clockProvider())
            log(stage, elapsedSinceStart(now))
        }
    }

    inline fun <T> measure(label: String, block: () -> T): T {
        beginSpan(label)
        return try {
            block()
        } finally {
            endSpan(label)
        }
    }

    private fun ensureStart(now: Long): Long {
        appStartMs.compareAndSet(0L, now)
        return now
    }

    private fun elapsedSinceStart(now: Long): Long {
        val start = appStartMs.get()
        return if (start == 0L) 0L else (now - start).coerceAtLeast(0L)
    }

    private fun log(stage: String, elapsedMs: Long) {
        runCatching { Log.i(TAG, "stage=$stage elapsed_ms=$elapsedMs") }
    }
}
