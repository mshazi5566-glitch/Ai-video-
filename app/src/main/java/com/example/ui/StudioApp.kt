package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.util.UnstableApi
import com.example.data.firebase.ProjectRepository
import com.example.data.model.CreditPricing
import com.example.ui.auth.signOutUser
import com.example.ui.screens.AccountDashboardScreen
import com.example.ui.screens.ApiSettingsScreen
import com.example.ui.screens.StudioCreateScreen
import com.example.ui.screens.StudioHistoryScreen
import com.example.ui.screens.StudioTimelineScreen
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMuted
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.viewmodel.StudioTab
import com.example.ui.viewmodel.StudioViewModel

@OptIn(ExperimentalMaterial3Api::class)
@UnstableApi
@Composable
fun StudioApp(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
    userPhotoUrl: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                StudioViewModel(
                    appContext = appCtx,
                    repository = ProjectRepository(appCtx)
                )
            }
        }
    )

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val progressState by viewModel.progressState.collectAsStateWithLifecycle()
    val apiState by viewModel.apiState.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val activeScenes by viewModel.activeScenes.collectAsStateWithLifecycle()

    val isUnlimitedForUser = accountState.policy.isUnlimitedFor(accountState.profile)
    val requiredCredits = CreditPricing.costForDuration(formState.targetDuration.seconds)
    val creditsStatusLabel = accountState.policy.statusFor(accountState.profile, requiredCredits).label
    val canStartGeneration = !accountState.policy.emergencyShutdown &&
        !accountState.policy.isBudgetExceeded &&
        (isUnlimitedForUser || !viewModel.isVeoConfigured || (accountState.profile?.credits ?: 100L) >= requiredCredits)

    var showSignOutDialog by remember { mutableStateOf(false) }

    if (selectedTab != StudioTab.CREATE) {
        BackHandler { viewModel.selectTab(StudioTab.CREATE) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianBg.copy(alpha = 0.96f),
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(AmberGold)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Video Creator Pro",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (isUnlimitedForUser) EmeraldMuted else AmberGoldMuted)
                                .border(
                                    1.dp,
                                    if (isUnlimitedForUser) EmeraldReady.copy(alpha = 0.5f) else AmberGold.copy(alpha = 0.45f),
                                    RoundedCornerShape(50)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("topbar_credits_badge")
                        ) {
                            Text(
                                text = if (isUnlimitedForUser) "∞ FREE" else "${accountState.profile?.credits ?: 100L} cr",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUnlimitedForUser) EmeraldReady else AmberGold
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Sign out",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AmberGold,
                                    selectedTextColor = AmberGold,
                                    indicatorColor = AmberGoldMuted,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.size(16.dp))
                        StudioTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AmberGold,
                                    selectedTextColor = AmberGold,
                                    indicatorColor = AmberGoldMuted,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        StudioTab.CREATE -> StudioCreateScreen(
                            form = formState,
                            progress = progressState,
                            isVeoConfigured = viewModel.isVeoConfigured,
                            veoGuidance = viewModel.veoConfigGuidance,
                            availableCredits = accountState.profile?.credits ?: 100L,
                            isUnlimitedMode = isUnlimitedForUser,
                            requiredCredits = requiredCredits,
                            creditsStatusLabel = creditsStatusLabel,
                            canStartGeneration = canStartGeneration,
                            onPromptChange = viewModel::updatePrompt,
                            onDurationChange = viewModel::updateDuration,
                            onAspectRatioChange = viewModel::updateAspectRatio,
                            onResolutionChange = viewModel::updateResolution,
                            onStyleChange = viewModel::updateStyle,
                            onToggleAudio = viewModel::toggleAudio,
                            onToggleDialogue = viewModel::toggleDialogue,
                            onToggleMusic = viewModel::toggleMusic,
                            onToggleSfx = viewModel::toggleSfx,
                            onMusicStyleChange = viewModel::updateMusicStyle,
                            onVoicePresetChange = viewModel::updateVoicePreset,
                            onVoiceSettingChange = viewModel::updateVoiceSetting,
                            onVeoModelChange = viewModel::updateVeoModel,
                            onImportImages = viewModel::importImages,
                            onRemoveReferenceImage = viewModel::removeReferenceImage,
                            onAddCharacterProfile = viewModel::addCharacterProfile,
                            onUpdateCharacterProfile = viewModel::updateCharacterProfile,
                            onRemoveCharacterProfile = viewModel::removeCharacterProfile,
                            onRemoveCharacterPhoto = viewModel::removeCharacterPhoto,
                            onMoveCharacterUp = viewModel::moveCharacterUp,
                            onMoveCharacterDown = viewModel::moveCharacterDown,
                            onAttachCharacterPhoto = viewModel::attachPhotoToCharacter,
                            onOpenApiSettings = { viewModel.selectTab(StudioTab.API_SETTINGS) },
                            onGenerateClick = viewModel::startNewVideoGeneration,
                            onDismissMessage = viewModel::clearMessages
                        )

                        StudioTab.TIMELINE -> StudioTimelineScreen(
                            project = activeProject,
                            scenes = activeScenes,
                            progress = progressState,
                            onRetryAllFailed = viewModel::retryAllFailedScenes,
                            onRetryScene = viewModel::retryOrRegenerateScene,
                            onSwitchProjectModel = viewModel::switchActiveProjectModel,
                            onStitchExport = viewModel::stitchActiveProject,
                            onDownloadMp4 = viewModel::downloadFinalVideo,
                            onShareMp4 = {
                                viewModel.createShareIntent()?.let { intent ->
                                    context.startActivity(
                                        android.content.Intent.createChooser(intent, "Share MP4 Video")
                                    )
                                }
                            },
                            onGoToCreate = { viewModel.selectTab(StudioTab.CREATE) },
                            onDismissMessage = viewModel::clearMessages
                        )

                        StudioTab.HISTORY -> StudioHistoryScreen(
                            state = projectsState,
                            onOpenProject = viewModel::openProject,
                            onDeleteProject = viewModel::deleteProject,
                            onCreateFirst = { viewModel.selectTab(StudioTab.CREATE) }
                        )

                        StudioTab.API_SETTINGS -> ApiSettingsScreen(
                            isVeoConfigured = viewModel.isVeoConfigured,
                            selectedVeoModel = formState.veoModel,
                            apiState = apiState,
                            onSelectVeoModel = viewModel::updateVeoModel,
                            onTestAppCheck = viewModel::testAppCheckToken,
                            onClearDebugToken = viewModel::clearAppCheckDebugToken,
                            onTestAuth = viewModel::testFirebaseAuth,
                            onTestGemini = viewModel::testGeminiConnection,
                            onTestVeo = viewModel::testVeoConnection,
                            onTestVeoClip = viewModel::testRealVeoClip
                        )

                        StudioTab.ACCOUNT -> AccountDashboardScreen(
                            state = accountState,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            userPhotoUrl = userPhotoUrl,
                            onOpenProject = viewModel::openProject,
                            onSignOutClick = { showSignOutDialog = true },
                            onSavePolicy = viewModel::saveCreditsPolicy,
                            onGrantBonusCredits = viewModel::grantBonusCredits,
                            onToggleUserUnlimited = viewModel::toggleUserUnlimitedEligible,
                            onDismissMessage = viewModel::clearAccountMessages
                        )
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = StudioSurface,
            title = { Text("Sign Out?") },
            text = { Text("Your projects remain saved safely in your Google account.") },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        signOutUser(credentialManager, scope)
                    }
                ) {
                    Text("Sign Out", color = AmberGold)
                }
            }
        )
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) = when (tab) {
    StudioTab.CREATE -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
    StudioTab.TIMELINE -> if (selected) Icons.Rounded.Movie else Icons.Outlined.Movie
    StudioTab.HISTORY -> if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
    StudioTab.API_SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
    StudioTab.ACCOUNT -> if (selected) Icons.Rounded.AccountCircle else Icons.Outlined.AccountCircle
}
