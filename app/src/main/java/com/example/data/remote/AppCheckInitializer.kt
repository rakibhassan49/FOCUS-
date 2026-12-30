package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Configures Firebase App Check before any UI, ViewModel, or Firebase call.
 *
 * - Debug + Intent debug token (emulator/harness): persists synchronously via commit() and uses
 *   [DebugAppCheckProviderFactory].
 * - Debug + previously persisted debug secret: continues using [DebugAppCheckProviderFactory].
 * - Release OR standalone debug APK installed on a physical phone without a debug token:
 *   safely resolves `recaptcha_site_key` and installs [RecaptchaAppCheckProviderFactory] so
 *   App Check never falls back to an unregistered random debug UUID.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        } else {
            FirebaseApp.getInstance()
        }
        if (firebaseApp == null) {
            Log.e(TAG, "FirebaseApp could not be initialized; skipping App Check setup.")
            return
        }

        val appCheck = FirebaseAppCheck.getInstance(firebaseApp)
        if (BuildConfig.DEBUG) {
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
                Context.MODE_PRIVATE
            )
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            if (!debugToken.isNullOrEmpty()) {
                // MUST use synchronous commit() so DebugAppCheckProviderFactory reads the secret immediately.
                val saved = prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                if (saved) {
                    Log.d(TAG, "App Check debug secret persisted synchronously.")
                } else {
                    Log.e(TAG, "Failed to commit App Check debug secret to SharedPreferences.")
                }
                appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                Log.d(TAG, "DebugAppCheckProviderFactory installed with intent debug token.")
                return
            }

            val persistedSecret = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()
            if (!persistedSecret.isNullOrEmpty()) {
                appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                Log.d(TAG, "DebugAppCheckProviderFactory installed with persisted debug secret.")
                return
            }

            Log.w(TAG, "No debug token in Intent or store; attempting RecaptchaAppCheckProviderFactory.")
        }

        val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
        if (resId != 0) {
            val siteKey = context.getString(resId).trim()
            if (siteKey.isNotEmpty()) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key resource string is blank.")
            }
        } else {
            Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
