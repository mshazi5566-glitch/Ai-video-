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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Security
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
import com.example.data.firebase.AppCheckStatus
import com.example.data.model.VeoModelOption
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
    onTestGemini: () -> Unit,
    onTestVeo: () -> Unit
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
                        text = "Live connection status, model selection, session usage, and Google Cloud billing setup. Secrets are never exposed here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Gemini (Firebase AI Logic) Card
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Gemini Story API", style = MaterialTheme.typography.titleLarge)
                        }
                        ConnPill(label = "KEYLESS READY", color = EmeraldReady, bg = EmeraldMuted)
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Powered by Firebase AI Logic with App Check attestation (no API key required).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "PRIMARY: gemini-4-hydrogen  ·  FALLBACK: gemini-3.5-flash-lite",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = if (AppCheckStatus.activeProviderLabel.contains("Error") || AppCheckStatus.activeProviderLabel.contains("Missing") || AppCheckStatus.activeProviderLabel.contains("Unregistered")) AmberGold else EmeraldReady,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "APP CHECK · ${AppCheckStatus.activeProviderLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = AppCheckStatus.diagnosticDetail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Package: com.aistudio.videocreator.kqzpmw · Standalone debug APKs automatically fall back to reCAPTCHA App Check when no debug token is passed; if a debug build is rejected, register its logcat debug secret in Firebase Console → App Check.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                            )
                        }
                    }

                    val gRes = apiState.geminiResult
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

            // Veo Video API Card
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = AmberGold, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Google Veo Video API", style = MaterialTheme.typography.titleLarge)
                        }
                        ConnPill(
                            label = if (isVeoConfigured) "SECRET SET" else "KEY MISSING",
                            color = if (isVeoConfigured) ElectricCyan else AmberGold,
                            bg = if (isVeoConfigured) ElectricCyanMuted else AmberGoldMuted
                        )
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
                            "Secret VEO_API_KEY is missing or still set to its placeholder. Add it in AI Studio Secrets and rebuild to enable Veo 3.1 video rendering."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val vRes = apiState.veoResult
                    if (vRes != null) {
                        Spacer(Modifier.height(10.dp))
                        DiagnosticResultBox(
                            ok = vRes.ok,
                            title = if (vRes.ok) {
                                "Veo Reachable (HTTP ${vRes.httpCode ?: 200}, ${vRes.latencyMs}ms)"
                            } else {
                                "Veo Check Failed${vRes.httpCode?.let { " (HTTP $it)" } ?: ""}"
                            },
                            detail = vRes.message
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onTestVeo,
                        enabled = !apiState.isTestingVeo,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_veo_connection_button")
                    ) {
                        if (apiState.isTestingVeo) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ObsidianBg)
                            Spacer(Modifier.width(8.dp))
                            Text("Testing Veo Endpoint…")
                        } else {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Test Veo API Connection", fontWeight = FontWeight.Bold)
                        }
                    }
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

            // Exact Setup Instructions
            item {
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Veo & Billing Setup Guide", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(10.dp))
                    SetupStep("1", "Enable Billing", "In Google AI Studio / Google Cloud Console, attach an active billing account to your Gemini API project. Veo 3.1 requires a paid tier.")
                    Spacer(Modifier.height(8.dp))
                    SetupStep("2", "Verify Model Access", "Ensure veo-3.1-generate-preview or veo-3.1-fast-generate-preview is enabled on that project's API key.")
                    Spacer(Modifier.height(8.dp))
                    SetupStep("3", "Add Secret in AI Studio", "Open the Secrets panel in AI Studio and set VEO_API_KEY. Never hardcode keys in source files or share debug APKs publicly.")
                    Spacer(Modifier.height(8.dp))
                    SetupStep("4", "Verify Live Connection", "Return to this panel and tap Test Veo API Connection to confirm HTTP 200 reachability and model status.")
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
