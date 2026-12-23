package com.example.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val META_PREFS_NAME = "video_creator_appcheck_meta"
private const val META_TOKEN_SOURCE = "token_source"
private const val TOKEN_SOURCE_HARNESS = "harness"

data class AppCheckProbeResult(
    val ok: Boolean,
    val providerLabel: String,
    val packageId: String,
    val projectId: String,
    val tokenPreview: String,
    val expiresInMinutes: Long,
    val message: String,
    val isStaleDebugTokenSuspected: Boolean = false
)

data class AuthProbeResult(
    val ok: Boolean,
    val email: String,
    val uidPreview: String,
    val emailVerified: Boolean,
    val message: String
)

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

    @Volatile
    var hasSavedDebugSecret: Boolean = false
        internal set

    @Volatile
    var packageId: String = ""
        internal set

    @Volatile
    var projectId: String = ""
        internal set

    @Volatile
    var recaptchaConfigured: Boolean = false
        internal set

    @Volatile
    var isDebugBuild: Boolean = BuildConfig.DEBUG
        internal set
}

/**
 * Configures Firebase App Check before any Compose UI, ViewModel, or Firebase AI Logic call.
 *
 * Root-cause fix for "Firebase App Check token is invalid (Provider: Debug Provider (Saved Token))":
 * Earlier debug builds installed DebugAppCheckProviderFactory unconditionally, which caused the
 * Firebase SDK to persist a random, unregistered UUID into DEBUG_SECRET_KEY. Later launches then
 * saw that saved UUID and stayed trapped on Debug Provider instead of attesting via reCAPTCHA.
 *
 * This implementation distinguishes a genuine harness-injected token (tracked in META_PREFS_NAME)
 * from an unregistered SDK-generated UUID:
 * 1. Debug build WITH FIREBASE_APPCHECK_DEBUG_TOKEN intent extra:
 *      persist synchronously (.commit()), mark source="harness", install DebugAppCheckProviderFactory.
 * 2. Debug build WITH a verified harness-saved token (source=="harness"):
 *      reuse DebugAppCheckProviderFactory.
 * 3. Debug build WITHOUT a harness token when recaptcha_site_key is provisioned:
 *      purge any stale/unregistered DEBUG_SECRET_KEY (.commit()) and install RecaptchaAppCheckProviderFactory.
 * 4. Debug build WITHOUT a harness token AND WITHOUT recaptcha_site_key:
 *      install DebugAppCheckProviderFactory and surface clear logcat registration instructions.
 * 5. Release build:
 *      NEVER install DebugAppCheckProviderFactory; always install RecaptchaAppCheckProviderFactory.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val firebaseApp = FirebaseApp.getInstance()
        val appCheck = FirebaseAppCheck.getInstance()
        val siteKey = resolveRecaptchaSiteKey(context)
        val persistenceKey = firebaseApp.persistenceKey

        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)

        AppCheckStatus.packageId = context.packageName
        AppCheckStatus.projectId = firebaseApp.options.projectId.orEmpty()
        AppCheckStatus.recaptchaConfigured = !siteKey.isNullOrBlank()
        AppCheckStatus.isDebugBuild = BuildConfig.DEBUG

        if (BuildConfig.DEBUG) {
            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val storedDebugToken = debugPrefs.getString(DEBUG_SECRET_KEY, null)?.trim()
            val tokenSource = metaPrefs.getString(META_TOKEN_SOURCE, null)

            when {
                !intentDebugToken.isNullOrEmpty() -> {
                    // CRITICAL: synchronous commit() avoids race condition with DebugAppCheckProviderFactory.
                    debugPrefs.edit().putString(DEBUG_SECRET_KEY, intentDebugToken).commit()
                    metaPrefs.edit().putString(META_TOKEN_SOURCE, TOKEN_SOURCE_HARNESS).commit()
                    appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                    AppCheckStatus.activeProviderLabel = "Debug Provider (Harness Token)"
                    AppCheckStatus.diagnosticDetail = "Debug token received via launch Intent and saved synchronously."
                    AppCheckStatus.isDebugTokenInjected = true
                    AppCheckStatus.hasSavedDebugSecret = true
                    Log.d(TAG, "App Check debug secret configured from launch Intent and DebugAppCheckProviderFactory installed.")
                }

                tokenSource == TOKEN_SOURCE_HARNESS && !storedDebugToken.isNullOrEmpty() -> {
                    appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                    AppCheckStatus.activeProviderLabel = "Debug Provider (Saved Harness Token)"
                    AppCheckStatus.diagnosticDetail = "Reusing previously injected harness debug token. If rejected as invalid/expired, tap Clear Saved Debug Token and restart the app."
                    AppCheckStatus.isDebugTokenInjected = true
                    AppCheckStatus.hasSavedDebugSecret = true
                    Log.d(TAG, "DebugAppCheckProviderFactory installed using previously injected harness secret.")
                }

                !siteKey.isNullOrBlank() -> {
                    // Purge any stale/unregistered auto-generated debug secret left over from older builds.
                    var purgedStale = false
                    if (!storedDebugToken.isNullOrEmpty() || tokenSource != null) {
                        debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
                        metaPrefs.edit().remove(META_TOKEN_SOURCE).commit()
                        purgedStale = true
                        Log.i(TAG, "Purged stale/unregistered App Check debug secret before switching to reCAPTCHA.")
                    }
                    appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
                    AppCheckStatus.activeProviderLabel = "reCAPTCHA App Check"
                    AppCheckStatus.diagnosticDetail = if (purgedStale) {
                        "Cleared stale saved debug token and switched to provisioned reCAPTCHA App Check."
                    } else {
                        "Provisioned reCAPTCHA App Check active (no harness debug token supplied)."
                    }
                    AppCheckStatus.isDebugTokenInjected = false
                    AppCheckStatus.hasSavedDebugSecret = false
                    Log.i(TAG, "RecaptchaAppCheckProviderFactory installed for standalone debug APK.")
                }

                else -> {
                    appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                    AppCheckStatus.activeProviderLabel = "Debug Provider (Unregistered)"
                    AppCheckStatus.diagnosticDetail = "No harness token or recaptcha_site_key found. Check logcat for DebugAppCheckProvider secret and register it in Firebase Console -> App Check."
                    AppCheckStatus.isDebugTokenInjected = false
                    AppCheckStatus.hasSavedDebugSecret = !storedDebugToken.isNullOrEmpty()
                    Log.w(TAG, "No debug token or recaptcha_site_key found; installed DebugAppCheckProviderFactory.")
                }
            }
        } else {
            // Release builds NEVER use DebugAppCheckProviderFactory.
            debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
            metaPrefs.edit().remove(META_TOKEN_SOURCE).commit()
            AppCheckStatus.hasSavedDebugSecret = false
            AppCheckStatus.isDebugTokenInjected = false

            if (!siteKey.isNullOrBlank()) {
                appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
                AppCheckStatus.activeProviderLabel = "reCAPTCHA App Check (Release)"
                AppCheckStatus.diagnosticDetail = "Release attestation active with provisioned reCAPTCHA Enterprise key."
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

/**
 * Synchronously removes any saved App Check debug token so the next launch (or immediate
 * provider switch, if not yet used) stops sending a stale/expired token.
 */
fun clearSavedDebugToken(context: Context): String {
    return try {
        val firebaseApp = FirebaseApp.getInstance()
        val persistenceKey = firebaseApp.persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
        debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
        metaPrefs.edit().remove(META_TOKEN_SOURCE).commit()
        AppCheckStatus.hasSavedDebugSecret = false
        AppCheckStatus.isDebugTokenInjected = false

        val siteKey = resolveRecaptchaSiteKey(context)
        if (!siteKey.isNullOrBlank()) {
            try {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                AppCheckStatus.activeProviderLabel = "reCAPTCHA App Check"
                AppCheckStatus.diagnosticDetail = "Saved debug token cleared. Switched to reCAPTCHA App Check — force close & reopen if the previous provider was cached."
                "Saved debug token cleared and switched to reCAPTCHA. Please tap Test App Check (or restart app if token error persists)."
            } catch (_: Exception) {
                AppCheckStatus.diagnosticDetail = "Saved debug token cleared. Close and reopen the app completely so reCAPTCHA App Check activates."
                "Saved debug token cleared. Please fully close and reopen the app so reCAPTCHA App Check takes effect."
            }
        } else {
            AppCheckStatus.diagnosticDetail = "Saved debug token cleared. Restart the app to generate a fresh token and register it in Firebase Console."
            "Saved debug token cleared. Restart the app and check logcat for the new DebugAppCheckProvider token."
        }
    } catch (e: Exception) {
        "Could not clear saved debug token: ${e.localizedMessage ?: "Unknown error"}"
    }
}

/**
 * Actually fetches/refreshes a Firebase App Check token to verify App Check independently
 * from Firebase Authentication ID tokens and Gemini AI Logic calls.
 */
suspend fun probeAppCheckToken(context: Context, forceRefresh: Boolean = true): AppCheckProbeResult {
    return try {
        val firebaseApp = FirebaseApp.getInstance()
        val tokenResult = FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh).await()
        val rawToken = tokenResult.token
        val preview = if (rawToken.length > 14) {
            "${rawToken.take(6)}…${rawToken.takeLast(4)}"
        } else {
            "received"
        }
        val remainingMs = (tokenResult.expireTimeMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val expiresInMin = TimeUnit.MILLISECONDS.toMinutes(remainingMs)
        AppCheckProbeResult(
            ok = rawToken.isNotBlank(),
            providerLabel = AppCheckStatus.activeProviderLabel,
            packageId = context.packageName,
            projectId = firebaseApp.options.projectId.orEmpty(),
            tokenPreview = preview,
            expiresInMinutes = expiresInMin,
            message = "Valid App Check token issued (expires in ~${expiresInMin}m)."
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val msg = e.localizedMessage ?: e.message ?: "App Check token exchange failed."
        val staleDebug = AppCheckStatus.hasSavedDebugSecret ||
            AppCheckStatus.activeProviderLabel.contains("Debug Provider", ignoreCase = true)
        val project = try { FirebaseApp.getInstance().options.projectId.orEmpty() } catch (_: Exception) { "" }
        AppCheckProbeResult(
            ok = false,
            providerLabel = AppCheckStatus.activeProviderLabel,
            packageId = context.packageName,
            projectId = project,
            tokenPreview = "",
            expiresInMinutes = 0L,
            message = msg,
            isStaleDebugTokenSuspected = staleDebug
        )
    }
}

/**
 * Independently verifies the signed-in Firebase Authentication user and ID token
 * (never conflated with Firebase App Check tokens).
 */
suspend fun probeFirebaseAuth(): AuthProbeResult {
    val user = Firebase.auth.currentUser
        ?: return AuthProbeResult(
            ok = false,
            email = "",
            uidPreview = "",
            emailVerified = false,
            message = "No user is currently signed in with Google."
        )
    return try {
        val token = user.getIdToken(false).await()
        val hasJwt = !token.token.isNullOrBlank()
        AuthProbeResult(
            ok = hasJwt,
            email = user.email.orEmpty(),
            uidPreview = user.uid.take(8) + "…",
            emailVerified = user.isEmailVerified,
            message = if (hasJwt) {
                "Google Auth ID token active (separate from App Check)."
            } else {
                "Signed in, but Auth ID token was empty."
            }
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AuthProbeResult(
            ok = false,
            email = user.email.orEmpty(),
            uidPreview = user.uid.take(8) + "…",
            emailVerified = user.isEmailVerified,
            message = e.localizedMessage ?: "Failed to verify Firebase Auth ID token."
        )
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    val value = context.getString(resId).trim()
    return value.takeIf { it.isNotBlank() && it != "recaptcha-site-key-pending-publish" }
}
