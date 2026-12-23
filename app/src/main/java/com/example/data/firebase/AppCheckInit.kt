package com.example.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

object AppCheckStatus {
    @Volatile
    var activeProviderLabel: String = "Not initialized"
        internal set

    @Volatile
    var diagnosticDetail: String = "App Check has not run yet."
        internal set

    @Volatile
    var isDebugTokenInjected: Boolean = false
        internal set
}

/**
 * Configures Firebase App Check before any Compose UI, ViewModel, or Firebase AI Logic call.
 *
 * - Debug builds launched by AI Studio harness / CI receive FIREBASE_APPCHECK_DEBUG_TOKEN via Intent:
 *   we persist it synchronously with .commit() and install DebugAppCheckProviderFactory.
 * - Debug builds launched previously with a saved debug secret reuse DebugAppCheckProviderFactory.
 * - Standalone debug APKs installed directly on devices without an injected debug token fall back to
 *   the provisioned RecaptchaAppCheckProviderFactory (if recaptcha_site_key exists) so they do not
 *   send an unregistered random debug UUID that triggers HTTP 403 "App Check token is invalid".
 * - Release builds always use RecaptchaAppCheckProviderFactory with recaptcha_site_key.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val appCheck = FirebaseAppCheck.getInstance()
        val siteKey = resolveRecaptchaSiteKey(context)

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val storedDebugToken = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()

            when {
                !intentDebugToken.isNullOrEmpty() -> {
                    // CRITICAL: synchronous commit() avoids race condition with DebugAppCheckProviderFactory.
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, intentDebugToken)
                        .commit()
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    AppCheckStatus.activeProviderLabel = "Debug Provider (Harness Token)"
                    AppCheckStatus.diagnosticDetail = "Debug token received via launch intent and persisted synchronously."
                    AppCheckStatus.isDebugTokenInjected = true
                    Log.d(TAG, "App Check debug secret configured from launch Intent and DebugAppCheckProviderFactory installed.")
                }

                !storedDebugToken.isNullOrEmpty() -> {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    AppCheckStatus.activeProviderLabel = "Debug Provider (Saved Token)"
                    AppCheckStatus.diagnosticDetail = "Reusing previously persisted App Check debug token."
                    AppCheckStatus.isDebugTokenInjected = true
                    Log.d(TAG, "DebugAppCheckProviderFactory installed using persisted debug secret.")
                }

                !siteKey.isNullOrBlank() -> {
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    AppCheckStatus.activeProviderLabel = "reCAPTCHA App Check (Fallback)"
                    AppCheckStatus.diagnosticDetail = "No debug token passed via Intent; using provisioned reCAPTCHA site key so standalone debug APKs can attest."
                    AppCheckStatus.isDebugTokenInjected = false
                    Log.i(TAG, "No debug token found; installed RecaptchaAppCheckProviderFactory fallback.")
                }

                else -> {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    AppCheckStatus.activeProviderLabel = "Debug Provider (Unregistered)"
                    AppCheckStatus.diagnosticDetail = "No debug token or reCAPTCHA key found. Register the logcat debug secret in Firebase Console -> App Check."
                    AppCheckStatus.isDebugTokenInjected = false
                    Log.w(TAG, "No debug token or recaptcha_site_key found; installed DebugAppCheckProviderFactory.")
                }
            }
        } else {
            if (!siteKey.isNullOrBlank()) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                AppCheckStatus.activeProviderLabel = "reCAPTCHA App Check (Release)"
                AppCheckStatus.diagnosticDetail = "Release attestation active with provisioned reCAPTCHA key."
                AppCheckStatus.isDebugTokenInjected = false
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for release build.")
            } else {
                AppCheckStatus.activeProviderLabel = "Missing reCAPTCHA Key"
                AppCheckStatus.diagnosticDetail = "recaptcha_site_key string resource is missing or blank."
                Log.e(TAG, "recaptcha_site_key resource missing or blank.")
            }
        }
    } catch (e: Exception) {
        AppCheckStatus.activeProviderLabel = "Initialization Error"
        AppCheckStatus.diagnosticDetail = e.localizedMessage ?: "Unknown App Check init error."
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return context.getString(resId).trim().takeIf { it.isNotBlank() }
}
