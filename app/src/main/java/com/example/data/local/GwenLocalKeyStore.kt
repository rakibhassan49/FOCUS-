package com.example.data.local

import android.content.Context

/**
 * কেবল এডমিনের ডিভাইসে লোকাল SharedPreferences-এ ঐচ্ছিক ব্যাকআপ Gemini API Key সংরক্ষণ করে।
 * এখানে কোনো হার্ডকোডেড কী নেই এবং সাধারণ ব্যবহারকারীর ডিভাইসে এটি ব্যবহার করা হয় না।
 */
class GwenLocalKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBackupApiKey(): String =
        prefs.getString(KEY_BACKUP_GEMINI_API, "").orEmpty().trim()

    fun hasBackupApiKey(): Boolean = getBackupApiKey().isNotBlank()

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
