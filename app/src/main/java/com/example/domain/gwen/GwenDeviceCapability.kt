package com.example.domain.gwen

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

/**
 * ডিভাইসের RAM, ব্যাটারি ও থার্মাল অবস্থা যাচাই করে হলোগ্রাম গোয়েনের জন্য
 * স্বাভাবিক / Lite / Auto-Off মোড নির্ধারণ করে।
 */
object GwenDeviceCapability {

    data class CapabilityStatus(
        val shouldAutoDisableHologram: Boolean,
        val shouldUseLiteMode: Boolean,
        val reasonBn: String
    )

    fun evaluate(context: Context): CapabilityStatus {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)

            val isLowRamDevice = am?.isLowRamDevice == true
            val isSystemLowMem = memInfo.lowMemory
            val availMb = memInfo.availMem / (1024L * 1024L)
            val isPowerSave = pm?.isPowerSaveMode == true

            val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val plugged = batteryStatus?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
            val isLowBatteryUnplugged = batteryPct <= 15 && plugged == 0

            val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
                pm.currentThermalStatus
            } else {
                PowerManager.THERMAL_STATUS_NONE
            }

            when {
                thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> CapabilityStatus(
                    shouldAutoDisableHologram = true,
                    shouldUseLiteMode = true,
                    reasonBn = "ডিভাইস অতিরিক্ত গরম হওয়ায় হলোগ্রাম সাময়িকভাবে বন্ধ"
                )
                isSystemLowMem || (availMb in 1..140) -> CapabilityStatus(
                    shouldAutoDisableHologram = true,
                    shouldUseLiteMode = true,
                    reasonBn = "RAM কম থাকায় হলোগ্রাম অটো-অফ (গোয়েন ব্যাকগ্রাউন্ডে চালু)"
                )
                isLowRamDevice || isPowerSave || isLowBatteryUnplugged ||
                    thermalStatus == PowerManager.THERMAL_STATUS_MODERATE ||
                    (availMb in 141..320) -> CapabilityStatus(
                    shouldAutoDisableHologram = false,
                    shouldUseLiteMode = true,
                    reasonBn = "ব্যাটারি/RAM সাশ্রয়ে Lite মোড সক্রিয়"
                )
                else -> CapabilityStatus(
                    shouldAutoDisableHologram = false,
                    shouldUseLiteMode = false,
                    reasonBn = ""
                )
            }
        }.getOrDefault(CapabilityStatus(false, false, ""))
    }
}
