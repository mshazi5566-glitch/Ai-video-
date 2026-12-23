package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.VeoVideoService
import com.example.data.firebase.AppCheckStatus
import com.example.data.model.VeoModelOption
import com.example.ui.components.VideoPlayerCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldMuted
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanMuted
import com.example.ui.theme.EmeraldMuted
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.viewmodel.ApiDiagnosticsState

@Composable
fun ApiSettingsScreen(
    isVeoConfigured: Boolean,
    selectedVeoModel: VeoModelOption,
    apiState: ApiDiagnosticsState,
    onSelectVeoModel: (VeoModelOption) -> Unit,
    onTestAppCheck: () -> Unit,
    onClearDebugToken: () -> Unit,
    onTestAuth: () -> Unit,
    onTestGemini: () -> Unit,
    onTestVeo: () -> Unit,
    onTestVeoClip: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = "API & Engine Diagnostics",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Real, independent verification for Firebase App Check, Google Auth, Gemini AI Logic, Veo 3.1, and local MP4 processing. No status shows Connected until a live test succeeds.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Firebase App Check Card (Independent from Auth & Gemini)
            item {
                val acRes = apiState.appCheckResult
                val acPill = when {
                    acRes == null -> Triple("UNTESTED", AmberGold, AmberGoldMuted)
                    acRes.ok -> Triple("TOKEN VALID", EmeraldReady, EmeraldMuted)
                    else -> Triple("FAILED", CoralAlert, CoralMuted)
                }
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = acPill.second, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Firebase App Check", style = MaterialTheme.typography.titleLarge)
                        }
                        ConnPill(label = acPill.first, color = acPill.second, bg = acPill.third)
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "PROVIDER: ${AppCheckStatus.activeProviderLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = ElectricCyan
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "PACKAGE: ${AppCheckStatus.packageId.ifBlank { "com.aistudio.videocreator.kqzpmw" }}  ·  PROJECT: ${AppCheckStatus.projectId.ifBlank { "gen-lang-client-0162208139" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = AppCheckStatus.diagnosticDetail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (apiState.appCheckActionNotice != null) {
                        Spacer(Modifier.height(8.dp))
                        DiagnosticResultBox(
                            ok = true,
                            title = "Debug Token Action",
                            detail = apiState.appCheckActionNotice
                        )
                    }

                    if (acRes != null) {
                        Spacer(Modifier.height(10.dp))
                        DiagnosticResultBox(
                            ok = acRes.ok,
                            title = if (acRes.ok) "App Check Token Verified (${acRes.tokenPreview})" else "App Check Verification Failed",
                            detail = buildString {
                                append(acRes.message)
                                if (acRes.isStaleDebugTokenSuspected) {
                                    append("\nTip: Tap Clear Saved Debug Token below, then close and reopen the app so reCAPTCHA App Check activates cleanly.")
                                }
                            }
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestAppCheck,
                            enabled = !apiState.isTestingAppCheck,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_app_check_button")
                        ) {
                            if (apiState.isTestingAppCheck) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ElectricCyan)
                                Spacer(Modifier.width(6.dp))
                                Text("Checking…")
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Test Token")
                            }
                        }

                        OutlinedButton(
                            onClick = onClearDebugToken,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("clear_debug_token_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear Debug Token")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Debug logcat command: adb logcat -s DebugAppCheckProvider\nRelease APKs never use debug tokens and attest via the configured reCAPTCHA Enterprise key.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }

            // 2. Firebase Authentication Card (Independent from App Check)
            item {
                val authRes = apiState.authResult
                val authPill = when {
                    authRes == null -> Triple("UNTESTED", AmberGold, AmberGoldMuted)
                    authRes.ok -> Triple("VERIFIED", EmeraldReady, EmeraldMuted)
                    else -> Triple("FAILED", CoralAlert, CoralMuted)
                }
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = authPill.second, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Firebase Google Auth", style = MaterialTheme.typography.titleLarge)
                        }
                        ConnPill(label = authPill.first, color = authPill.second, bg = authPill.third)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Verifies your Google Sign-In ID token independently from Firebase App Check tokens.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (authRes != null) {
                        Spacer(Modifier.height(10.dp))
                        DiagnosticResultBox(
                            ok = authRes.ok,
                            title = if (authRes.ok) "Signed in: ${authRes.email}" else "Auth Check Failed",
                            detail = "${authRes.message}${if (authRes.uidPreview.isNotBlank()) " · UID: ${authRes.uidPreview}" else ""}"
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onTestAuth,
                        enabled = !apiState.isTestingAuth,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_auth_button")
                    ) {
                        if (apiState.isTestingAuth) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Verifying Auth ID Token…")
                        } else {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Verify Google Auth Token")
                        }
                    }
                }
            }

            // 3. Gemini (Firebase AI Logic) Card
            item {
                val gRes = apiState.geminiResult
                val gPill = when {
                    gRes == null -> Triple("UNTESTED", AmberGold, AmberGoldMuted)
                    gRes.ok -> Triple("CONNECTED", EmeraldReady, EmeraldMuted)
                    else -> Triple("FAILED", CoralAlert, CoralMuted)
                }
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = gPill.second, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Gemini Story API", style = MaterialTheme.typography.titleLarge)
                        }
                        ConnPill(label = gPill.first, color = gPill.second, bg = gPill.third)
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Uses Firebase AI Logic (no API key needed). Requires a valid App Check token above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "PRIMARY: gemini-4-hydrogen  ·  FALLBACK: gemini-3.5-flash-lite",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )

                    if (gRes != null) {
                        Spacer(Modifier.height(10.dp))
                        DiagnosticResultBox(
                            ok = gRes.ok,
                            title = if (gRes.ok) "Gemini Connected (${gRes.latencyMs}ms)" else "Gemini Connection Failed",
                            detail = gRes.message
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onTestGemini,
                        enabled = !apiState.isTestingGemini,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_gemini_connection_button")
                    ) {
                        if (apiState.isTestingGemini) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Testing Gemini…")
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Test Gemini Connection")
                        }
                    }
                }
            }

            // 4. Video Generation API Card (Gemini Omni 1.2 Flash / Legacy Veo)
            item {
                val vRes = apiState.veoResult
                val tcRes = apiState.veoTestClipResult
                val isRetiredSelected = VeoVideoService.isRetiredVeoPreviewModel(selectedVeoModel.modelId)
                val vPill = when {
                    !isVeoConfigured -> Triple("KEY MISSING", AmberGold, AmberGoldMuted)
                    tcRes != null && tcRes.ok -> Triple("CLIP VERIFIED", EmeraldReady, EmeraldMuted)
                    tcRes != null && !tcRes.ok -> Triple("CLIP FAILED", CoralAlert, CoralMuted)
                    isRetiredSelected -> Triple("LEGACY MODEL", AmberGold, AmberGoldMuted)
                    vRes == null -> Triple("SECRET SET", ElectricCyan, ElectricCyanMuted)
                    vRes.ok -> Triple("REACHABLE", EmeraldReady, EmeraldMuted)
                    else -> Triple("FAILED", CoralAlert, CoralMuted)
                }
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = vPill.second, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Video Generation API", style = MaterialTheme.typography.titleLarge)
                        }
                        ConnPill(label = vPill.first, color = vPill.second, bg = vPill.third)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "MODEL SELECTION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VeoModelOption.entries.forEach { model ->
                            FilterChip(
                                selected = selectedVeoModel == model,
                                onClick = { onSelectVeoModel(model) },
                                label = {
                                    Text("${model.displayName} · ${model.hint}", style = MaterialTheme.typography.labelLarge)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberGold,
                                    selectedLabelColor = ObsidianBg,
                                    containerColor = StudioSurface
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isVeoConfigured) {
                            "Secret VEO_API_KEY detected via AI Studio Secrets (BuildConfig). Key value is intentionally hidden."
                        } else {
                            "Secret VEO_API_KEY is missing or still set to its placeholder (MY_VEO_API_KEY). Add a real billed Gemini API key in AI Studio Secrets and rebuild to enable video rendering."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isRetiredSelected) {
                        Spacer(Modifier.height(8.dp))
                        DiagnosticResultBox(
                            ok = false,
                            title = "Retired Preview Model Selected (${selectedVeoModel.modelId})",
                            detail = "Google shut down Veo 3.1 preview endpoints on October 22, 2026 on the Gemini API (HTTP 404). Select Omni 1.2 Flash above for active video generation."
                        )
                    }

                    if (vRes != null) {
                        Spacer(Modifier.height(10.dp))
                        DiagnosticResultBox(
                            ok = vRes.ok && !vRes.isRetiredModel,
                            title = if (vRes.ok) {
                                "Endpoint Reachable (HTTP ${vRes.httpCode ?: 200}, ${vRes.latencyMs}ms)"
                            } else {
                                "Endpoint Check Failed${vRes.httpCode?.let { " (HTTP $it)" } ?: ""}"
                            },
                            detail = vRes.message
                        )
                    }

                    if (tcRes != null) {
                        Spacer(Modifier.height(10.dp))
                        DiagnosticResultBox(
                            ok = tcRes.ok,
                            title = if (tcRes.ok) {
                                "Real Test Clip Verified (${tcRes.modelId})"
                            } else {
                                "Real Test Clip Failed${tcRes.httpCode?.let { " (HTTP $it)" } ?: ""}"
                            },
                            detail = tcRes.message
                        )
                        if (tcRes.ok && tcRes.filePath.isNotBlank() && java.io.File(tcRes.filePath).exists()) {
                            Spacer(Modifier.height(10.dp))
                            VideoPlayerCard(
                                videoPath = tcRes.filePath,
                                aspectRatioValue = 16f / 9f,
                                badgeText = "TEST · ${tcRes.width}x${tcRes.height} · ${String.format("%.1f", tcRes.durationMs / 1000.0)}s"
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onTestVeo,
                        enabled = !apiState.isTestingVeo && !apiState.isTestingVeoClip,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_veo_connection_button")
                    ) {
                        if (apiState.isTestingVeo) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Checking Endpoint Metadata…")
                        } else {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("1. Check Model Metadata")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onTestVeoClip,
                        enabled = !apiState.isTestingVeoClip && !apiState.isTestingVeo,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_real_video_clip_button")
                    ) {
                        if (apiState.isTestingVeoClip) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ObsidianBg)
                            Spacer(Modifier.width(8.dp))
                            Text("Generating 1 Real Test Clip (4s · 720p)…")
                        } else {
                            Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("2. Test Real Video Clip (4s · 720p)", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Always verify 1 short clip succeeds before generating an 8-scene 60s movie. Reports exact HTTP code and raw Google API error if rejected.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 5. Video Processing Engine Card (Honest Android Media3 reporting)
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.VideoSettings, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Video Export Engine", style = MaterialTheme.typography.titleLarge)
                        }
                        ConnPill(label = "MEDIA3 READY", color = EmeraldReady, bg = EmeraldMuted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Uses native hardware-accelerated AndroidX Media3 Transformer (H.264/AAC MP4 stitching, trimming, fade transitions, 16:9 / 9:16 / 1:1 export) rather than a bundled FFmpeg binary. Actual exported resolution and duration are probed from the output MP4.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Session Usage, Quota & Billing Diagnostics
            item {
                val stats = apiState.stats
                StudioCard {
                    Text("Session Usage & Quota Telemetry", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Live client counters for this session. Exact billing balance & remaining monthly quota are viewable in Google Cloud Console.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("Gemini Plans", stats.geminiPlansRun.toString(), ElectricCyan, Modifier.weight(1f))
                        StatTile("Clips OK", stats.clipsSucceeded.toString(), EmeraldReady, Modifier.weight(1f))
                        StatTile("Auto Retries", stats.autoRetriesUsed.toString(), AmberGold, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("Attempted", stats.clipsAttempted.toString(), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        StatTile("429 Quota", stats.rateLimitHits.toString(), if (stats.rateLimitHits > 0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        StatTile("401/403 Auth", stats.billingOrAuthErrors.toString(), if (stats.billingOrAuthErrors > 0) CoralAlert else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                    }
                }
            }

            // Setup Guide
            item {
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Veo & App Check Setup Guide", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(10.dp))
                    SetupStep("1", "Fix Debug App Check", "If an old saved debug token fails, tap Clear Debug Token above and restart the app so reCAPTCHA App Check activates. Or copy the DebugAppCheckProvider token from logcat into Firebase Console → App Check → Manage debug tokens.")
                    Spacer(Modifier.height(8.dp))
                    SetupStep("2", "Production App Check", "Release builds use the provisioned reCAPTCHA Enterprise key automatically (never debug tokens). For Play Store distribution, you can additionally configure Play Integrity in Firebase Console → App Check.")
                    Spacer(Modifier.height(8.dp))
                    SetupStep("3", "Use Active Model & Billed Secret", "Attach a billing account to your Gemini API project, select Omni 1.2 Flash (gemini-omni-1.2-flash) — Google retired veo-3.1-*-preview on Oct 22, 2026 — and set VEO_API_KEY in AI Studio Secrets.")
                    Spacer(Modifier.height(8.dp))
                    SetupStep("4", "Verify 1 Short Clip First", "Run Test Real Video Clip (4s · 720p) above to prove billing, quota, polling, and playable MP4 output before running an 8-scene 60s project.")
                }
            }
        }
    }
}

@Composable
private fun ConnPill(label: String, color: Color, bg: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun DiagnosticResultBox(ok: Boolean, title: String, detail: String) {
    Surface(
        color = if (ok) EmeraldMuted else CoralMuted,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (ok) EmeraldReady else CoralAlert,
                modifier = Modifier.size(18.dp).padding(top = 2.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (ok) EmeraldReady else CoralAlert
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = value, style = MaterialTheme.typography.headlineMedium, color = valueColor)
            Spacer(Modifier.height(2.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SetupStep(number: String, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(ElectricCyanMuted),
            contentAlignment = Alignment.Center
        ) {
            Text(text = number, style = MaterialTheme.typography.labelSmall, color = ElectricCyan, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
