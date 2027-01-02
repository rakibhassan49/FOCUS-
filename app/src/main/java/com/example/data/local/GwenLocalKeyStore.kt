package com.example.data.local

import android.content.Context
import com.example.BuildConfig

/**
 * কেবল এডমিনের ডিভাইসে লোকাল SharedPreferences-এ ঐচ্ছিক ব্যাকআপ Gemini API Key সংরক্ষণ করে।
 * কাস্টম কী না থাকলে Secrets panel থেকে ইনজেক্ট হওয়া BuildConfig.GEMINI_API_KEY (প্লেসহোল্ডার ছাড়া) ডিফল্ট হিসেবে ব্যবহৃত হয়।
 */
class GwenLocalKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCustomSavedApiKey(): String =
        prefs.getString(KEY_BACKUP_GEMINI_API, "").orEmpty().trim()

    fun getDefaultBuildApiKey(): String {
        val raw = runCatching { BuildConfig.GEMINI_API_KEY }.getOrDefault("").trim()
        if (raw.isBlank()) return ""
        val upper = raw.uppercase()
        if (upper.startsWith("YOUR_") || upper.contains("PLACEHOLDER") || upper == "EMPTY" || upper == "NULL") {
            return ""
        }
        return raw
    }

    fun getBackupApiKey(): String =
        getCustomSavedApiKey().ifBlank { getDefaultBuildApiKey() }

    fun hasBackupApiKey(): Boolean = getBackupApiKey().isNotBlank()

    fun isUsingDefaultBuildKey(): Boolean =
        getCustomSavedApiKey().isBlank() && getDefaultBuildApiKey().isNotBlank()

    fun saveBackupApiKey(rawKey: String) {
        val clean = rawKey.trim()
        prefs.edit().putString(KEY_BACKUP_GEMINI_API, clean).apply()
    }

    fun clearBackupApiKey() {
        prefs.edit().remove(KEY_BACKUP_GEMINI_API).apply()
    }

    companion object {
        private const val PREFS_NAME = "focus_gwen_admin_keys"
        private const val KEY_BACKUP_GEMINI_API = "admin_backup_gemini_api_key"
    }
}

