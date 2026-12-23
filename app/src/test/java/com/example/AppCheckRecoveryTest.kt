package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.AppCheckStatus
import com.example.data.firebase.clearSavedDebugToken
import com.example.data.firebase.configureAppCheck
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppCheckRecoveryTest {

    @Test
    fun `configureAppCheck purges stale unregistered debug secret and switches to reCAPTCHA`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:966026401633:android:41b57f87a6140af0151720")
                    .setApiKey("test-key")
                    .setProjectId("gen-lang-client-0162208139")
                    .build()
            )
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences("video_creator_appcheck_meta", Context.MODE_PRIVATE)

        // Simulate stale random UUID saved by an older debug build (no harness origin flag)
        debugPrefs.edit().putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", "stale-invalid-uuid-1234").commit()
        metaPrefs.edit().remove("token_source").commit()

        configureAppCheck(context, Intent())

        // Must purge the stale secret and NOT stay stuck on Debug Provider (Saved Token)
        assertNull(debugPrefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null))
        assertEquals("reCAPTCHA App Check", AppCheckStatus.activeProviderLabel)
        assertFalse(AppCheckStatus.hasSavedDebugSecret)
        assertEquals("gen-lang-client-0162208139", AppCheckStatus.projectId)
        assertTrue(AppCheckStatus.recaptchaConfigured)
    }

    @Test
    fun `clearSavedDebugToken synchronously wipes harness debug secret`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:966026401633:android:41b57f87a6140af0151720")
                    .setApiKey("test-key")
                    .setProjectId("gen-lang-client-0162208139")
                    .build()
            )
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences("video_creator_appcheck_meta", Context.MODE_PRIVATE)

        debugPrefs.edit().putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", "expired-harness-token").commit()
        metaPrefs.edit().putString("token_source", "harness").commit()

        val resultMsg = clearSavedDebugToken(context)

        assertNull(debugPrefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null))
        assertNull(metaPrefs.getString("token_source", null))
        assertFalse(AppCheckStatus.hasSavedDebugSecret)
        assertTrue(resultMsg.isNotBlank())
    }
}
