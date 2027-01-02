package com.example.domain.sync

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZonedDateTime

/**
 * বাংলাদেশ সময় (Asia/Dhaka, UTC+6) ভিত্তিক স্মার্ট সিঙ্ক শিডিউলার:
 * 1. চেক-ইন থেকে চেক-আউট পর্যন্ত প্রতি ২ ঘণ্টা পর পর অটো-সিঙ্ক (শুধু নতুন পরিবর্তন/পেন্ডিং থাকলে)।
 * 2. প্রথম চেক-ইন ও চেক-আউট তাৎক্ষণিকভাবে সিঙ্ক হয় (রাত ৮টার পর পুনরায় হলে পরের দিন)।
 * 3. রাত ৮টার আগে চেক-আউট করলে রাত ৯টার মধ্যে, রাত ৯টার আগে হলে রাত ১০টার মধ্যে — এভাবে ঘণ্টাভিত্তিক স্লট।
 * 4. সিঙ্ক সম্পন্ন হওয়ার পর একই রাতে আবার চেক-ইন/চেক-আউট করলে তা পরের বাংলাদেশ দিনে সিঙ্ক হবে।
 * 5. প্রোফাইল/সেটিংসের ম্যানুয়াল সিঙ্ক বাটন দিনে সর্বোচ্চ ৩ বার (বাংলাদেশ তারিখ অনুযায়ী রিসেট)।
 */
data class FocusSyncStatusSnapshot(
    val dateBdt: String = BangladeshTime.todayIso(),
    val manualUsedToday: Int = 0,
    val manualRemainingToday: Int = FocusSyncScheduler.MAX_MANUAL_SYNCS_PER_DAY,
    val lastSyncEpochMs: Long = 0L,
    val lastSyncTimeLabelBdt: String = "",
    val hasDirtyChanges: Boolean = false,
    val nextScheduledSlotLabelBdt: String = ""
) {
    val canRunManualSync: Boolean get() = manualRemainingToday > 0
    fun remainingBadgeBn(): String =
        "${BangladeshTime.toBengaliDigits(manualRemainingToday.toString())}/${BangladeshTime.toBengaliDigits(FocusSyncScheduler.MAX_MANUAL_SYNCS_PER_DAY.toString())}"
}

class FocusSyncScheduler(
    private val prefs: SharedPreferences? = null,
    private val nowMsProvider: () -> Long = { BangladeshTime.nowEpochMs() },
    private val nowZonedProvider: () -> ZonedDateTime = { BangladeshTime.nowZoned() }
) {
    private val lock = Any()
    private val _snapshot = MutableStateFlow(loadSnapshotLocked())
    val snapshot: StateFlow<FocusSyncStatusSnapshot> = _snapshot.asStateFlow()

    fun refresh(): FocusSyncStatusSnapshot = synchronized(lock) {
        loadSnapshotLocked().also { _snapshot.value = it }
    }

    fun markDirty() = synchronized(lock) {
        prefs?.edit()?.putBoolean(KEY_IS_DIRTY, true)?.apply()
        _snapshot.value = loadSnapshotLocked()
    }

    fun recordCheckIn(nowMs: Long = nowMsProvider()) = synchronized(lock) {
        val zoned = BangladeshTime.epochToZoned(nowMs)
        val today = zoned.toLocalDate().toString()
        val hour = zoned.hour
        val alreadySyncedEvening = prefs?.getString(KEY_EVENING_SYNC_DONE_DATE, "") == today
        val editor = prefs?.edit()
        editor?.putBoolean(KEY_IS_DIRTY, true)
        if (hour >= EVENING_RULE_START_HOUR_BDT && alreadySyncedEvening) {
            editor?.putString(KEY_DEFERRED_DATE, today)
        } else {
            val prevCheckInDate = prefs?.getString(KEY_CHECKED_IN_DATE, "").orEmpty()
            if (prevCheckInDate != today) {
                editor?.putString(KEY_CHECKED_IN_DATE, today)
                editor?.putBoolean(KEY_PENDING_IMMEDIATE, true)
            }
        }
        editor?.apply()
        _snapshot.value = loadSnapshotLocked()
    }

    fun recordCheckOut(nowMs: Long = nowMsProvider()) = synchronized(lock) {
        val zoned = BangladeshTime.epochToZoned(nowMs)
        val today = zoned.toLocalDate().toString()
        val hour = zoned.hour
        val alreadySyncedEvening = prefs?.getString(KEY_EVENING_SYNC_DONE_DATE, "") == today
        val editor = prefs?.edit()
        editor?.putBoolean(KEY_IS_DIRTY, true)
        if (hour >= EVENING_RULE_START_HOUR_BDT && alreadySyncedEvening) {
            // সিঙ্ক হয়ে যাওয়ার পর একই রাতে আবার চেক-আউট করলে তা পরের দিন সিঙ্ক হবে
            editor?.putString(KEY_DEFERRED_DATE, today)
            editor?.putBoolean(KEY_PENDING_IMMEDIATE, false)
        } else {
            val slotHour = if (hour < EVENING_RULE_START_HOUR_BDT) {
                21
            } else {
                hour + 1 // ২০:xx -> ২১:০০, ২১:xx -> ২২:০০, ২২:xx -> ২৩:০০, ২৩:xx -> ২৪:০০ (পরের দিন)
            }
            editor?.putString(KEY_CHECKOUT_DATE, today)
            editor?.putInt(KEY_CHECKOUT_SLOT_HOUR, slotHour)
            // প্রথম চেক-আউট (সন্ধ্যার সিঙ্ক এখনো না হয়ে থাকলে) তাৎক্ষণিকভাবে সিঙ্ক করার অনুমতি
            if (slotHour <= 23) {
                editor?.putBoolean(KEY_PENDING_IMMEDIATE, true)
            } else {
                editor?.putString(KEY_DEFERRED_DATE, today)
                editor?.putBoolean(KEY_PENDING_IMMEDIATE, false)
            }
        }
        editor?.apply()
        _snapshot.value = loadSnapshotLocked()
    }

    fun shouldRunAutoSync(
        isCheckedIn: Boolean,
        pendingCount: Int,
        nowMs: Long = nowMsProvider()
    ): Boolean = synchronized(lock) {
        val p = prefs ?: return pendingCount > 0
        val zoned = BangladeshTime.epochToZoned(nowMs)
        val today = zoned.toLocalDate().toString()
        val hour = zoned.hour

        val isDirty = p.getBoolean(KEY_IS_DIRTY, false) || pendingCount > 0
        if (!isDirty) return false

        val deferredDate = p.getString(KEY_DEFERRED_DATE, "").orEmpty()
        if (deferredDate == today) {
            // পরের বাংলাদেশ দিনে গড়ালেই কেবল সিঙ্ক হবে
            return false
        }

        // ১) প্রথম চেক-ইন/চেক-আউট তাৎক্ষণিক সিঙ্ক
        if (p.getBoolean(KEY_PENDING_IMMEDIATE, false)) {
            return true
        }

        // ২) রাত ৮টার পরের ঘণ্টাভিত্তিক চেক-আউট স্লট যাচাই
        val checkoutDate = p.getString(KEY_CHECKOUT_DATE, "").orEmpty()
        val checkoutSlotHour = p.getInt(KEY_CHECKOUT_SLOT_HOUR, -1)
        val eveningDoneDate = p.getString(KEY_EVENING_SYNC_DONE_DATE, "").orEmpty()
        if (checkoutDate == today && checkoutSlotHour in 0..23 && eveningDoneDate != today) {
            if (hour >= checkoutSlotHour - 1) {
                return true
            }
        }

        // ৩) চেক-ইন থেকে চেক-আউট পর্যন্ত প্রতি ২ ঘণ্টা পর পর (শুধু নতুন পরিবর্তন থাকলে)
        val lastSyncMs = p.getLong(KEY_LAST_SYNC_MS, 0L)
        if (isCheckedIn && (lastSyncMs <= 0L || nowMs - lastSyncMs >= AUTO_SYNC_INTERVAL_MS)) {
            return true
        }

        // ৪) আগের কোনো দিনের জমে থাকা পেন্ডিং মিউটেশন থাকলে পরের দিন নিরাপদে সিঙ্ক
        val lastSyncDate = p.getString(KEY_LAST_SYNC_DATE, "").orEmpty()
        if (pendingCount > 0 && lastSyncDate.isNotBlank() && lastSyncDate < today) {
            return true
        }

        return false
    }

    fun markSyncCompleted(
        stillHasPending: Boolean,
        nowMs: Long = nowMsProvider()
    ) = synchronized(lock) {
        val zoned = BangladeshTime.epochToZoned(nowMs)
        val today = zoned.toLocalDate().toString()
        val label = BangladeshTime.formatNowDateTimeBn()
        val editor = prefs?.edit()
        editor?.putLong(KEY_LAST_SYNC_MS, nowMs)
        editor?.putString(KEY_LAST_SYNC_DATE, today)
        editor?.putString(KEY_LAST_SYNC_LABEL, label)
        editor?.putBoolean(KEY_IS_DIRTY, stillHasPending)
        editor?.putBoolean(KEY_PENDING_IMMEDIATE, false)

        val checkoutDate = prefs?.getString(KEY_CHECKOUT_DATE, "").orEmpty()
        if (checkoutDate == today && !stillHasPending && zoned.hour >= 18) {
            editor?.putString(KEY_EVENING_SYNC_DONE_DATE, today)
        }
        editor?.apply()
        _snapshot.value = loadSnapshotLocked()
    }

    fun canRunManualSync(): Boolean = refresh().canRunManualSync

    fun consumeManualSync(): Boolean = synchronized(lock) {
        val current = loadSnapshotLocked()
        if (current.manualRemainingToday <= 0) {
            _snapshot.value = current
            return false
        }
        val today = nowZonedProvider().toLocalDate().toString()
        val nextUsed = (current.manualUsedToday + 1).coerceAtMost(MAX_MANUAL_SYNCS_PER_DAY)
        prefs?.edit()
            ?.putString(KEY_MANUAL_DATE, today)
            ?.putInt(KEY_MANUAL_USED, nextUsed)
            ?.apply()
        _snapshot.value = loadSnapshotLocked()
        return true
    }

    private fun loadSnapshotLocked(): FocusSyncStatusSnapshot {
        val today = nowZonedProvider().toLocalDate().toString()
        val p = prefs ?: return FocusSyncStatusSnapshot(dateBdt = today)
        val savedManualDate = p.getString(KEY_MANUAL_DATE, "").orEmpty()
        val usedToday = if (savedManualDate == today) {
            p.getInt(KEY_MANUAL_USED, 0).coerceIn(0, MAX_MANUAL_SYNCS_PER_DAY)
        } else {
            0
        }
        val remaining = (MAX_MANUAL_SYNCS_PER_DAY - usedToday).coerceAtLeast(0)
        val lastSyncMs = p.getLong(KEY_LAST_SYNC_MS, 0L)
        val lastLabel = p.getString(KEY_LAST_SYNC_LABEL, "").orEmpty()
        val dirty = p.getBoolean(KEY_IS_DIRTY, false)

        val deferredDate = p.getString(KEY_DEFERRED_DATE, "").orEmpty()
        val checkoutDate = p.getString(KEY_CHECKOUT_DATE, "").orEmpty()
        val checkoutSlot = p.getInt(KEY_CHECKOUT_SLOT_HOUR, -1)
        val eveningDone = p.getString(KEY_EVENING_SYNC_DONE_DATE, "").orEmpty()

        val nextSlotLabel = when {
            deferredDate == today -> "পরের দিন স্বয়ংক্রিয়ভাবে সিঙ্ক হবে"
            checkoutDate == today && checkoutSlot in 0..23 && eveningDone != today -> {
                val displayHour12 = when {
                    checkoutSlot == 0 -> "১২:০০ রাত"
                    checkoutSlot < 12 -> "${BangladeshTime.toBengaliDigits(checkoutSlot.toString())}:০০ সকাল"
                    checkoutSlot == 12 -> "১২:০০ দুপুর"
                    checkoutSlot < 18 -> "${BangladeshTime.toBengaliDigits((checkoutSlot - 12).toString())}:০০ বিকাল"
                    else -> "${BangladeshTime.toBengaliDigits((checkoutSlot - 12).toString())}:০০ রাত"
                }
                "পরবর্তী সিঙ্ক স্লট: $displayHour12 এর মধ্যে"
            }
            else -> "চেক-ইন অবস্থায় প্রতি ২ ঘণ্টা পর পর (পরিবর্তন থাকলে)"
        }

        return FocusSyncStatusSnapshot(
            dateBdt = today,
            manualUsedToday = usedToday,
            manualRemainingToday = remaining,
            lastSyncEpochMs = lastSyncMs,
            lastSyncTimeLabelBdt = lastLabel,
            hasDirtyChanges = dirty,
            nextScheduledSlotLabelBdt = nextSlotLabel
        )
    }

    companion object {
        const val PREFS_NAME = "focus_sync_scheduler_prefs"
        const val MAX_MANUAL_SYNCS_PER_DAY = 3
        const val AUTO_SYNC_INTERVAL_MS = 2L * 60L * 60L * 1000L // ২ ঘণ্টা
        const val EVENING_RULE_START_HOUR_BDT = 20 // রাত ৮টা (BDT)

        private const val KEY_IS_DIRTY = "is_dirty"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_LAST_SYNC_DATE = "last_sync_date_bdt"
        private const val KEY_LAST_SYNC_LABEL = "last_sync_label_bdt"
        private const val KEY_MANUAL_DATE = "manual_sync_date_bdt"
        private const val KEY_MANUAL_USED = "manual_sync_used_today"
        private const val KEY_PENDING_IMMEDIATE = "pending_immediate_sync"
        private const val KEY_CHECKED_IN_DATE = "last_checkin_date_bdt"
        private const val KEY_CHECKOUT_DATE = "last_checkout_date_bdt"
        private const val KEY_CHECKOUT_SLOT_HOUR = "last_checkout_slot_hour"
        private const val KEY_EVENING_SYNC_DONE_DATE = "evening_sync_done_date_bdt"
        private const val KEY_DEFERRED_DATE = "deferred_to_next_day_date_bdt"

        @Volatile
        private var instance: FocusSyncScheduler? = null

        fun getInstance(context: Context): FocusSyncScheduler {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    FocusSyncScheduler(prefs).also { instance = it }
                }
            }
        }
    }
}
