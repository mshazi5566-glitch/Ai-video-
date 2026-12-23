package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.CreditPricing
import com.example.data.model.CreditTransaction
import com.example.data.model.CreditTxType
import com.example.data.model.CreditsPolicy
import com.example.data.model.DownloadRecord
import com.example.data.model.FreeGenerationStatus
import com.example.data.model.UserProfile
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
import com.example.ui.theme.StudioSurfaceHigh

data class AccountDashboardState(
    val profile: UserProfile? = null,
    val policy: CreditsPolicy = CreditsPolicy(),
    val transactions: List<CreditTransaction> = emptyList(),
    val downloads: List<DownloadRecord> = emptyList(),
    val completedProjectsCount: Int = 0,
    val isAdmin: Boolean = false,
    val allUsersAdmin: List<UserProfile> = emptyList(),
    val globalTransactionsAdmin: List<CreditTransaction> = emptyList(),
    val statusBanner: String? = null,
    val errorBanner: String? = null
)

@Composable
fun AccountDashboardScreen(
    state: AccountDashboardState,
    userDisplayName: String?,
    userEmail: String?,
    userPhotoUrl: String?,
    onOpenProject: (String) -> Unit,
    onSignOutClick: () -> Unit,
    onSavePolicy: (CreditsPolicy) -> Unit,
    onGrantBonusCredits: (String, Long, String) -> Unit,
    onToggleUserUnlimited: (String, Boolean) -> Unit,
    onDismissMessage: () -> Unit
) {
    val profile = state.profile
    val policy = state.policy
    val effectiveStatus = policy.statusFor(profile, requiredCredits = 50L)
    val isUnlimitedForUser = policy.isUnlimitedFor(profile)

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
                        text = "Account & Credits",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Google profile, free starter credits, download history, and transparent generation pricing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.statusBanner != null || state.errorBanner != null) {
                item {
                    val isErr = state.errorBanner != null
                    Surface(
                        color = if (isErr) CoralMuted else ElectricCyanMuted,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onDismissMessage)
                    ) {
                        Text(
                            text = state.errorBanner ?: state.statusBanner.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isErr) CoralAlert else ElectricCyan,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Google Account Profile Card
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val photo = userPhotoUrl?.takeIf { it.isNotBlank() } ?: profile?.photoUrl?.takeIf { it.isNotBlank() }
                        if (photo != null) {
                            AsyncImage(
                                model = photo,
                                contentDescription = "Google profile picture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyanMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = "Google account avatar",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = userDisplayName?.takeIf { it.isNotBlank() }
                                        ?: profile?.displayName?.takeIf { it.isNotBlank() }
                                        ?: "Creator",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (state.isAdmin) {
                                    SmallStatusPill("ADMIN", AmberGold, AmberGoldMuted)
                                }
                            }
                            Text(
                                text = userEmail?.takeIf { it.isNotBlank() } ?: profile?.email.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = EmeraldReady,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Connected with Google",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldReady
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = onSignOutClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }

            // Free Video Credits Balance Card
            item {
                val (statusBg, statusFg) = when (effectiveStatus) {
                    FreeGenerationStatus.UNLIMITED_ACTIVE -> EmeraldMuted to EmeraldReady
                    FreeGenerationStatus.FREE_TIER_ACTIVE -> ElectricCyanMuted to ElectricCyan
                    FreeGenerationStatus.INSUFFICIENT_CREDITS -> AmberGoldMuted to AmberGold
                    FreeGenerationStatus.BUDGET_LIMIT_REACHED,
                    FreeGenerationStatus.EMERGENCY_SHUTDOWN -> CoralMuted to CoralAlert
                }

                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AVAILABLE CREDITS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isUnlimitedForUser) Icons.Rounded.AllInclusive else Icons.Rounded.Stars,
                                    contentDescription = null,
                                    tint = if (isUnlimitedForUser) EmeraldReady else AmberGold,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isUnlimitedForUser) "Unlimited" else "${profile?.credits ?: 0L}",
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isUnlimitedForUser) EmeraldReady else AmberGold
                                )
                            }
                            Text(
                                text = if (isUnlimitedForUser) {
                                    "Owner-funded Unlimited Credits Mode active (0 credits deducted per video)."
                                } else {
                                    "Free allowance · Lifetime granted: ${profile?.lifetimeGrantedCredits ?: 100L} credits"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    SmallStatusPill(effectiveStatus.label.uppercase(), statusFg, statusBg)

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KpiTile(
                            icon = Icons.Rounded.Movie,
                            label = "Completed",
                            value = "${maxOf(state.completedProjectsCount.toLong(), profile?.completedVideosCount ?: 0L)}",
                            accent = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            icon = Icons.Rounded.Download,
                            label = "Downloads",
                            value = "${maxOf(state.downloads.size.toLong(), profile?.downloadCount ?: 0L)}",
                            accent = EmeraldReady,
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            icon = Icons.Rounded.Stars,
                            label = "Spent",
                            value = "${profile?.totalCreditsSpent ?: 0L}",
                            accent = AmberGold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Transparent Credit Pricing Table
            item {
                StudioCard {
                    Text(
                        text = "Transparent Generation Costs",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Credits are deducted only when Veo video rendering starts. You are never charged unexpectedly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    CreditPricing.allTiers.forEachIndexed { idx, (label, cost, display) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isUnlimitedForUser && cost > 0L) "FREE (Unlimited)" else display,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (cost == 0L || isUnlimitedForUser) EmeraldReady else AmberGold
                            )
                        }
                        if (idx < CreditPricing.allTiers.lastIndex) {
                            HorizontalDivider(color = StudioBorder)
                        }
                    }
                }
            }

            // Administrator-Only Unlimited Credits Mode & Controls
            if (state.isAdmin) {
                item {
                    AdminControlsCard(
                        policy = policy,
                        allUsers = state.allUsersAdmin,
                        globalTransactions = state.globalTransactionsAdmin,
                        onSavePolicy = onSavePolicy,
                        onGrantBonusCredits = onGrantBonusCredits,
                        onToggleUserUnlimited = onToggleUserUnlimited
                    )
                }
            }

            // Download History
            item {
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Video Download History (${state.downloads.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (state.downloads.isEmpty()) {
                        Text(
                            text = "Exported MP4 videos you save to your device will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.downloads.take(15).forEach { dl ->
                                Surface(
                                    color = StudioSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenProject(dl.projectId) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = null,
                                            tint = EmeraldReady,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = dl.projectTitle,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${dl.resolutionLabel.ifBlank { "MP4 Export" }} · ${String.format("%.1f", dl.durationMs / 1000.0)}s",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recent Credit Ledger
            item {
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Credit Activity (${state.transactions.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (state.transactions.isEmpty()) {
                        Text(
                            text = "Starter allowance credited (${profile?.lifetimeGrantedCredits ?: 100L} free credits). Generations and bonus grants will be logged here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.transactions.take(20).forEach { tx ->
                                val txType = CreditTxType.fromRaw(tx.type)
                                val deltaText = when {
                                    txType == CreditTxType.UNLIMITED_RUN -> "FREE"
                                    tx.amount > 0 -> "+${tx.amount}"
                                    else -> "${tx.amount}"
                                }
                                val deltaColor = when {
                                    txType == CreditTxType.UNLIMITED_RUN || tx.amount > 0 -> EmeraldReady
                                    else -> AmberGold
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(StudioSurface)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Balance after: ${tx.balanceAfter} cr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = deltaText,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = deltaColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Security Architecture Note
            item {
                StudioCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.padding(top = 2.dp).size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Account & Credit Protection",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Firestore security rules isolate every user's profile, videos, and ledger, block self-granting credits or admin privileges, and enforce owner-only Unlimited Credits Mode and spending limits. Gemini runs keyless via Firebase App Check; for public APK distribution, place Veo REST calls behind a backend proxy so keys never ship in client binaries.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminControlsCard(
    policy: CreditsPolicy,
    allUsers: List<UserProfile>,
    globalTransactions: List<CreditTransaction>,
    onSavePolicy: (CreditsPolicy) -> Unit,
    onGrantBonusCredits: (String, Long, String) -> Unit,
    onToggleUserUnlimited: (String, Boolean) -> Unit
) {
    var unlimitedMode by remember(policy.unlimitedCreditsMode) { mutableStateOf(policy.unlimitedCreditsMode) }
    var appliesToAll by remember(policy.unlimitedAppliesToAll) { mutableStateOf(policy.unlimitedAppliesToAll) }
    var emergencyShutdown by remember(policy.emergencyShutdown) { mutableStateOf(policy.emergencyShutdown) }
    var starterText by remember(policy.starterCredits) { mutableStateOf(policy.starterCredits.toString()) }
    var budgetText by remember(policy.spendingLimitUsd) { mutableStateOf(String.format("%.2f", policy.spendingLimitUsd)) }
    var userSearchQuery by remember { mutableStateOf("") }

    val aggregatedSpendUsd = globalTransactions.sumOf { it.estimatedCostUsd }
    val unlimitedRunsCount = globalTransactions.count { it.type == CreditTxType.UNLIMITED_RUN.name }
    val paidRunsCount = globalTransactions.count { it.type == CreditTxType.VIDEO_CHARGE.name }
    val budgetLimit = budgetText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: policy.spendingLimitUsd
    val spendRatio = if (budgetLimit > 0.0) (aggregatedSpendUsd / budgetLimit).toFloat().coerceIn(0f, 1f) else 0f

    LaunchedEffect(policy) {
        unlimitedMode = policy.unlimitedCreditsMode
        appliesToAll = policy.unlimitedAppliesToAll
        emergencyShutdown = policy.emergencyShutdown
    }

    StudioCard(
        modifier = Modifier.border(1.5.dp, AmberGold.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.AdminPanelSettings,
                contentDescription = null,
                tint = AmberGold,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Administrator Controls",
                style = MaterialTheme.typography.titleLarge,
                color = AmberGold
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Owner-only controls protected by verified admin security rules. Manage Unlimited Credits Mode, spending caps, emergency shutdown, and bonus credits.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))

        // Unlimited Credits Mode toggle
        AdminToggleRow(
            icon = Icons.Rounded.AllInclusive,
            title = "Unlimited Credits Mode",
            subtitle = "Do not deduct credits from eligible users (tracks estimated owner API cost)",
            checked = unlimitedMode,
            activeColor = EmeraldReady,
            testTag = "admin_unlimited_mode_switch",
            onCheckedChange = { unlimitedMode = it }
        )

        if (unlimitedMode) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = appliesToAll,
                    onClick = { appliesToAll = true },
                    label = { Text("All Google Users") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldMuted,
                        selectedLabelColor = EmeraldReady
                    )
                )
                FilterChip(
                    selected = !appliesToAll,
                    onClick = { appliesToAll = false },
                    label = { Text("Eligible Only") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyanMuted,
                        selectedLabelColor = ElectricCyan
                    )
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Emergency Shutdown Kill Switch
        AdminToggleRow(
            icon = Icons.Rounded.Block,
            title = "Emergency Shutdown",
            subtitle = "Immediately pause all new video generations across all users",
            checked = emergencyShutdown,
            activeColor = CoralAlert,
            testTag = "admin_emergency_shutdown_switch",
            onCheckedChange = { emergencyShutdown = it }
        )

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = starterText,
                onValueChange = { starterText = it.filter { c -> c.isDigit() }.take(5) },
                label = { Text("Starter Credits") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AmberGold,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioSurface,
                    unfocusedContainerColor = StudioSurface
                ),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = budgetText,
                onValueChange = { budgetText = it.filter { c -> c.isDigit() || c == '.' }.take(9) },
                label = { Text("Budget Cap (USD)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AmberGold,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioSurface,
                    unfocusedContainerColor = StudioSurface
                ),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                val updated = policy.copy(
                    unlimitedCreditsMode = unlimitedMode,
                    unlimitedAppliesToAll = appliesToAll,
                    emergencyShutdown = emergencyShutdown,
                    starterCredits = starterText.toLongOrNull()?.coerceIn(0L, 10000L) ?: 100L,
                    spendingLimitUsd = budgetText.toDoubleOrNull()?.coerceIn(0.0, 100000.0) ?: 50.0,
                    estimatedSpendUsd = aggregatedSpendUsd.coerceAtLeast(policy.estimatedSpendUsd),
                    totalOwnerFundedRuns = unlimitedRunsCount.toLong()
                )
                onSavePolicy(updated)
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_save_policy_button")
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save Policy Settings", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = StudioBorder)
        Spacer(Modifier.height(12.dp))

        // API Usage & Owner Cost Monitor
        Text(
            text = "OWNER API USAGE & COST MONITOR",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Est. Spend: $${String.format("%.2f", aggregatedSpendUsd)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Cap: $${String.format("%.2f", budgetLimit)}",
                style = MaterialTheme.typography.labelLarge,
                color = if (spendRatio >= 0.9f) CoralAlert else AmberGold
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { spendRatio },
            color = if (spendRatio >= 0.9f) CoralAlert else EmeraldReady,
            trackColor = StudioBorder,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Logged runs: $paidRunsCount credit-funded · $unlimitedRunsCount unlimited-mode · ${allUsers.size} registered users",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (allUsers.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "USER CREDITS & ELIGIBILITY",
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = userSearchQuery,
                onValueChange = { userSearchQuery = it.take(80) },
                label = { Text("Search username or email") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AmberGold,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioSurface,
                    unfocusedContainerColor = StudioSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_user_search_input")
            )
            Spacer(Modifier.height(8.dp))
            val trimmedQuery = userSearchQuery.trim()
            val filteredUsers = if (trimmedQuery.isEmpty()) {
                allUsers
            } else {
                allUsers.filter { usr ->
                    usr.displayName.contains(trimmedQuery, ignoreCase = true) ||
                        usr.email.contains(trimmedQuery, ignoreCase = true)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredUsers.take(25).forEach { usr ->
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = usr.displayName.ifBlank { usr.email },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${usr.email} · ${usr.credits} cr · ${usr.completedVideosCount} videos",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onGrantBonusCredits(usr.userId, 50L, "Owner bonus (+50 credits)") },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Rounded.CardGiftcard, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+50 cr")
                                }
                                OutlinedButton(
                                    onClick = { onGrantBonusCredits(usr.userId, 100L, "Owner bonus (+100 credits)") },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("+100 cr")
                                }
                                Spacer(Modifier.weight(1f))
                                FilterChip(
                                    selected = usr.unlimitedEligible,
                                    onClick = { onToggleUserUnlimited(usr.userId, !usr.unlimitedEligible) },
                                    label = { Text(if (usr.unlimitedEligible) "∞ Eligible" else "Standard") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    activeColor: Color,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurface)
            .border(1.dp, if (checked) activeColor.copy(alpha = 0.55f) else StudioBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = activeColor
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun KpiTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SmallStatusPill(text: String, fg: Color, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}
