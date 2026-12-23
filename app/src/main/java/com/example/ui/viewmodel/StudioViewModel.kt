package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.data.ai.GeminiPingResult
import com.example.data.ai.GeminiStoryPlanner
import com.example.data.ai.VeoConnectionTestResult
import com.example.data.ai.VeoHttpException
import com.example.data.ai.VeoNotConfiguredException
import com.example.data.ai.VeoReferencePayload
import com.example.data.ai.VeoTestClipResult
import com.example.data.ai.VeoVideoService
import com.example.data.firebase.AccountRepository
import com.example.data.firebase.AppCheckProbeResult
import com.example.data.firebase.AuthProbeResult
import com.example.data.firebase.ChargeOutcome
import com.example.data.firebase.ProjectRepository
import com.example.data.firebase.clearSavedDebugToken
import com.example.data.firebase.probeAppCheckToken
import com.example.data.firebase.probeFirebaseAuth
import com.example.data.media.ReferenceImageManager
import com.example.data.media.VideoEditorEngine
import com.example.data.model.ApiSessionStats
import com.example.data.model.CharacterProfile
import com.example.data.model.CreditPricing
import com.example.data.model.CreditTransaction
import com.example.data.model.CreditsPolicy
import com.example.data.model.DownloadRecord
import com.example.data.model.DurationPlanner
import com.example.data.model.MusicStyle
import com.example.data.model.ProjectStatus
import com.example.data.model.ReferenceImageItem
import com.example.data.model.SceneClip
import com.example.data.model.SceneStatus
import com.example.data.model.UserProfile
import com.example.ui.screens.AccountDashboardState
import com.example.data.model.TargetDuration
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.data.model.VideoResolution
import com.example.data.model.VideoStyle
import com.example.data.model.VoicePreset
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface ProjectsUiState {
    data object Loading : ProjectsUiState
    data class Success(val projects: List<VideoProject>) : ProjectsUiState
    data class Error(val message: String) : ProjectsUiState
}

enum class StudioTab(val label: String) {
    CREATE("Create"),
    TIMELINE("Studio"),
    HISTORY("Projects"),
    API_SETTINGS("API"),
    ACCOUNT("Account")
}

data class CreatorFormState(
    val prompt: String = "",
    val targetDuration: TargetDuration = TargetDuration.SIXTY,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE,
    val resolution: VideoResolution = VideoResolution.FULL_HD_1080,
    val videoStyle: VideoStyle = VideoStyle.CINEMATIC,
    val audioEnabled: Boolean = true,
    val dialogueEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val musicStyle: MusicStyle = MusicStyle.CINEMATIC_SCORE,
    val voicePreset: VoicePreset = VoicePreset.NATURAL,
    val voiceSetting: String = VoicePreset.NATURAL.directive,
    val veoModel: VeoModelOption = VeoModelOption.GEMINI_OMNI_FLASH,
    val referenceImages: List<ReferenceImageItem> = emptyList(),
    val characterProfiles: List<CharacterProfile> = emptyList()
) {
    val characterImages: List<ReferenceImageItem>
        get() = characterProfiles.mapNotNull { it.referenceImage }

    val allVeoReferences: List<ReferenceImageItem>
        get() = (characterImages + referenceImages).take(3)

    val requiresEightSecondClips: Boolean
        get() = allVeoReferences.isNotEmpty() || resolution == VideoResolution.FULL_HD_1080
}

data class GenerationProgressState(
    val isBusy: Boolean = false,
    val phaseLabel: String = "",
    val detailLabel: String = "",
    val progress: Float = 0f,
    val activeSceneIndex: Int? = null,
    val errorBanner: String? = null,
    val statusNotice: String? = null
)

data class ApiDiagnosticsState(
    val isTestingGemini: Boolean = false,
    val isTestingVeo: Boolean = false,
    val isTestingVeoClip: Boolean = false,
    val isTestingAppCheck: Boolean = false,
    val isTestingAuth: Boolean = false,
    val geminiResult: GeminiPingResult? = null,
    val veoResult: VeoConnectionTestResult? = null,
    val veoTestClipResult: VeoTestClipResult? = null,
    val appCheckResult: AppCheckProbeResult? = null,
    val authResult: AuthProbeResult? = null,
    val appCheckActionNotice: String? = null,
    val stats: ApiSessionStats = ApiSessionStats()
)

@OptIn(ExperimentalCoroutinesApi::class)
@UnstableApi
class StudioViewModel(
    private val appContext: Context,
    private val repository: ProjectRepository,
    private val accountRepository: AccountRepository = AccountRepository(appContext),
    private val storyPlanner: GeminiStoryPlanner = GeminiStoryPlanner(),
    private val veoService: VeoVideoService = VeoVideoService(),
    private val imageManager: ReferenceImageManager = ReferenceImageManager(appContext),
    private val videoEditor: VideoEditorEngine = VideoEditorEngine(appContext)
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(StudioTab.CREATE)
    val selectedTab: StateFlow<StudioTab> = _selectedTab.asStateFlow()

    private val _formState = MutableStateFlow(CreatorFormState())
    val formState: StateFlow<CreatorFormState> = _formState.asStateFlow()

    private val _progressState = MutableStateFlow(GenerationProgressState())
    val progressState: StateFlow<GenerationProgressState> = _progressState.asStateFlow()

    private val _apiState = MutableStateFlow(ApiDiagnosticsState())
    val apiState: StateFlow<ApiDiagnosticsState> = _apiState.asStateFlow()

    private val _accountNotice = MutableStateFlow<Pair<String?, String?>>(null to null)

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    val isVeoConfigured: Boolean
        get() = veoService.isConfigured()

    val veoConfigGuidance: String
        get() = veoService.configurationGuidance()

    init {
        viewModelScope.launch {
            accountRepository.ensureUserProfile()
        }
    }

    val projectsState: StateFlow<ProjectsUiState> = repository.observeProjects()
        .map<List<VideoProject>, ProjectsUiState> { ProjectsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(ProjectsUiState.Error(rootError.message ?: "Failed to load projects."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ProjectsUiState.Loading
        )

    val activeProject: StateFlow<VideoProject?> = _activeProjectId
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else projectsState.map { state ->
                (state as? ProjectsUiState.Success)?.projects?.firstOrNull { it.id == id }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val activeScenes: StateFlow<List<SceneClip>> = _activeProjectId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else repository.observeScenes(id)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val profileFlow: StateFlow<UserProfile?> = accountRepository.observeProfile()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val policyFlow: StateFlow<CreditsPolicy> = accountRepository.observeCreditsPolicy()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(CreditsPolicy())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CreditsPolicy())

    private val txFlow: StateFlow<List<CreditTransaction>> = accountRepository.observeCreditTransactions()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val downloadsFlow: StateFlow<List<DownloadRecord>> = accountRepository.observeDownloads()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val allUsersAdminFlow: StateFlow<List<UserProfile>> = accountRepository.observeAllUsersAdmin()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val globalTxAdminFlow: StateFlow<List<CreditTransaction>> = accountRepository.observeGlobalTransactionsAdmin()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val accountState: StateFlow<AccountDashboardState> = combine(
        combine(profileFlow, policyFlow, txFlow, downloadsFlow) { profile, policy, txs, dls ->
            AccountDashboardState(
                profile = profile,
                policy = policy,
                transactions = txs,
                downloads = dls,
                isAdmin = accountRepository.isCurrentUserAdmin()
            )
        },
        projectsState,
        allUsersAdminFlow,
        globalTxAdminFlow,
        _accountNotice
    ) { base, projState, allUsers, globalTxs, notice ->
        val completedCount = (projState as? ProjectsUiState.Success)
            ?.projects
            ?.count { it.status == ProjectStatus.COMPLETED.name }
            ?: 0
        base.copy(
            completedProjectsCount = completedCount,
            allUsersAdmin = allUsers,
            globalTransactionsAdmin = globalTxs,
            statusBanner = notice.first,
            errorBanner = notice.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccountDashboardState(isAdmin = accountRepository.isCurrentUserAdmin())
    )

    fun clearAccountMessages() {
        _accountNotice.value = null to null
    }

    fun saveCreditsPolicy(policy: CreditsPolicy) {
        viewModelScope.launch {
            accountRepository.updateCreditsPolicy(policy)
                .onSuccess {
                    _accountNotice.value = "Credits policy saved and enforced across all users." to null
                }
                .onFailure { err ->
                    _accountNotice.value = null to (err.localizedMessage ?: "Failed to save policy.")
                }
        }
    }

    fun grantBonusCredits(targetUid: String, amount: Long, note: String) {
        viewModelScope.launch {
            accountRepository.grantBonusCredits(targetUid, amount, note)
                .onSuccess {
                    _accountNotice.value = "Granted +$amount owner-funded credits." to null
                }
                .onFailure { err ->
                    _accountNotice.value = null to (err.localizedMessage ?: "Could not grant credits.")
                }
        }
    }

    fun toggleUserUnlimitedEligible(targetUid: String, eligible: Boolean) {
        viewModelScope.launch {
            accountRepository.setUserUnlimitedEligible(targetUid, eligible)
                .onSuccess {
                    _accountNotice.value = (if (eligible) "User marked Unlimited Eligible." else "User set to Standard credits.") to null
                }
                .onFailure { err ->
                    _accountNotice.value = null to (err.localizedMessage ?: "Could not update user eligibility.")
                }
        }
    }

    fun selectTab(tab: StudioTab) {
        _selectedTab.value = tab
    }

    fun updatePrompt(value: String) {
        _formState.update { it.copy(prompt = value.take(4000)) }
    }

    fun updateDuration(duration: TargetDuration) {
        _formState.update { it.copy(targetDuration = duration) }
    }

    fun updateAspectRatio(ratio: VideoAspectRatio) {
        _formState.update { it.copy(aspectRatio = ratio) }
    }

    fun updateResolution(resolution: VideoResolution) {
        _formState.update { it.copy(resolution = resolution) }
    }

    fun updateStyle(style: VideoStyle) {
        _formState.update { it.copy(videoStyle = style) }
    }

    fun toggleAudio(enabled: Boolean) {
        _formState.update { it.copy(audioEnabled = enabled) }
    }

    fun toggleDialogue(enabled: Boolean) {
        _formState.update { it.copy(dialogueEnabled = enabled) }
    }

    fun toggleMusic(enabled: Boolean) {
        _formState.update { it.copy(musicEnabled = enabled) }
    }

    fun toggleSfx(enabled: Boolean) {
        _formState.update { it.copy(sfxEnabled = enabled) }
    }

    fun updateMusicStyle(style: MusicStyle) {
        _formState.update {
            it.copy(
                musicStyle = style,
                musicEnabled = style != MusicStyle.NONE
            )
        }
    }

    fun updateVoicePreset(preset: VoicePreset) {
        _formState.update { it.copy(voicePreset = preset, voiceSetting = preset.directive) }
    }

    fun updateVoiceSetting(value: String) {
        _formState.update { it.copy(voiceSetting = value.take(200)) }
    }

    fun updateVeoModel(model: VeoModelOption) {
        _formState.update { it.copy(veoModel = model) }
    }

    fun clearMessages() {
        _progressState.update { it.copy(errorBanner = null, statusNotice = null) }
    }

    // --- Flexible Character Reference Manager (0 to 20 characters, all optional) ---
    companion object {
        const val MAX_CHARACTER_PROFILES = 20
        const val MAX_GEMINI_CHAR_BITMAPS = 6
    }

    fun addCharacterProfile(name: String, traits: String, voiceProfile: String, photoUri: Uri?) {
        val current = _formState.value.characterProfiles
        if (current.size >= MAX_CHARACTER_PROFILES) {
            _progressState.update { it.copy(statusNotice = "Maximum $MAX_CHARACTER_PROFILES characters per project.") }
            return
        }
        viewModelScope.launch {
            val importedPhoto = if (photoUri != null) {
                imageManager.importUri(photoUri, isCharacter = true, indexLabel = current.size + 1).getOrNull()
            } else null

            val profile = CharacterProfile(
                id = UUID.randomUUID().toString().replace("-", "").take(10),
                name = name.trim().ifBlank { "Character ${current.size + 1}" },
                visualTraits = traits.trim(),
                voiceProfile = voiceProfile.trim().ifBlank { VoicePreset.NATURAL.label },
                referenceImage = importedPhoto
            )
            _formState.update { it.copy(characterProfiles = it.characterProfiles + profile) }
        }
    }

    fun updateCharacterProfile(profileId: String, name: String, traits: String, voiceProfile: String) {
        _formState.update { state ->
            state.copy(
                characterProfiles = state.characterProfiles.map { existing ->
                    if (existing.id == profileId) {
                        existing.copy(
                            name = name.trim().ifBlank { existing.name },
                            visualTraits = traits.trim(),
                            voiceProfile = voiceProfile.trim().ifBlank { existing.voiceProfile }
                        )
                    } else existing
                }
            )
        }
    }

    fun removeCharacterProfile(profile: CharacterProfile) {
        profile.referenceImage?.let { imageManager.deleteLocalCopy(it) }
        _formState.update { state ->
            state.copy(characterProfiles = state.characterProfiles.filterNot { it.id == profile.id })
        }
    }

    fun removeCharacterPhoto(profileId: String) {
        _formState.update { state ->
            state.copy(
                characterProfiles = state.characterProfiles.map { existing ->
                    if (existing.id == profileId) {
                        existing.referenceImage?.let { imageManager.deleteLocalCopy(it) }
                        existing.copy(referenceImage = null)
                    } else existing
                }
            )
        }
    }

    fun moveCharacterUp(profileId: String) {
        _formState.update { state ->
            val list = state.characterProfiles.toMutableList()
            val idx = list.indexOfFirst { it.id == profileId }
            if (idx > 0) {
                val item = list.removeAt(idx)
                list.add(idx - 1, item)
            }
            state.copy(characterProfiles = list)
        }
    }

    fun moveCharacterDown(profileId: String) {
        _formState.update { state ->
            val list = state.characterProfiles.toMutableList()
            val idx = list.indexOfFirst { it.id == profileId }
            if (idx >= 0 && idx < list.lastIndex) {
                val item = list.removeAt(idx)
                list.add(idx + 1, item)
            }
            state.copy(characterProfiles = list)
        }
    }

    fun attachPhotoToCharacter(profileId: String, uri: Uri) {
        viewModelScope.launch {
            val idx = _formState.value.characterProfiles.indexOfFirst { it.id == profileId }
            if (idx < 0) return@launch
            val existing = _formState.value.characterProfiles[idx]
            val imported = imageManager.importUri(uri, isCharacter = true, indexLabel = idx + 1).getOrNull()
                ?: return@launch
            existing.referenceImage?.let { imageManager.deleteLocalCopy(it) }
            _formState.update { state ->
                state.copy(
                    characterProfiles = state.characterProfiles.map {
                        if (it.id == profileId) it.copy(referenceImage = imported) else it
                    }
                )
            }
        }
    }

    fun importImages(uris: List<Uri>, isCharacter: Boolean) {
        if (uris.isEmpty()) return
        if (isCharacter) {
            viewModelScope.launch {
                val current = _formState.value.characterProfiles
                val slotsLeft = (MAX_CHARACTER_PROFILES - current.size).coerceAtLeast(0)
                if (slotsLeft == 0) {
                    _progressState.update { it.copy(statusNotice = "Up to $MAX_CHARACTER_PROFILES character profiles supported.") }
                    return@launch
                }
                val newProfiles = mutableListOf<CharacterProfile>()
                uris.take(slotsLeft).forEachIndexed { idx, uri ->
                    val item = imageManager.importUri(uri, true, current.size + idx + 1).getOrNull()
                    if (item != null) {
                        newProfiles.add(
                            CharacterProfile(
                                id = item.id,
                                name = "Character ${current.size + idx + 1}",
                                visualTraits = "Keep identical face, outfit, colors, and proportions from reference photo",
                                voiceProfile = _formState.value.voicePreset.label,
                                referenceImage = item
                            )
                        )
                    }
                }
                _formState.update { it.copy(characterProfiles = it.characterProfiles + newProfiles) }
            }
            return
        }

        viewModelScope.launch {
            val currentList = _formState.value.referenceImages
            val slotsLeft = (3 - currentList.size).coerceAtLeast(0)
            if (slotsLeft == 0) {
                _progressState.update { it.copy(statusNotice = "Up to 3 scene/style reference images supported.") }
                return@launch
            }
            val imported = mutableListOf<ReferenceImageItem>()
            uris.take(slotsLeft).forEachIndexed { idx, uri ->
                imageManager.importUri(uri, false, currentList.size + idx + 1).getOrNull()?.let { imported.add(it) }
            }
            _formState.update { it.copy(referenceImages = it.referenceImages + imported) }
        }
    }

    fun removeReferenceImage(item: ReferenceImageItem) {
        imageManager.deleteLocalCopy(item)
        _formState.update { state ->
            state.copy(referenceImages = state.referenceImages.filterNot { it.id == item.id })
        }
    }

    // --- API Diagnostics ---
    fun testGeminiConnection() {
        if (_apiState.value.isTestingGemini) return
        viewModelScope.launch {
            _apiState.update { it.copy(isTestingGemini = true) }
            val result = storyPlanner.testConnection()
            _apiState.update { it.copy(isTestingGemini = false, geminiResult = result) }
        }
    }

    fun testAppCheckToken() {
        if (_apiState.value.isTestingAppCheck) return
        viewModelScope.launch {
            _apiState.update { it.copy(isTestingAppCheck = true, appCheckActionNotice = null) }
            val result = probeAppCheckToken(appContext, forceRefresh = true)
            _apiState.update { it.copy(isTestingAppCheck = false, appCheckResult = result) }
        }
    }

    fun clearAppCheckDebugToken() {
        val message = clearSavedDebugToken(appContext)
        _apiState.update { it.copy(appCheckActionNotice = message, appCheckResult = null) }
    }

    fun testFirebaseAuth() {
        if (_apiState.value.isTestingAuth) return
        viewModelScope.launch {
            _apiState.update { it.copy(isTestingAuth = true) }
            val result = probeFirebaseAuth()
            _apiState.update { it.copy(isTestingAuth = false, authResult = result) }
        }
    }

    fun testVeoConnection() {
        if (_apiState.value.isTestingVeo) return
        viewModelScope.launch {
            _apiState.update { it.copy(isTestingVeo = true) }
            val result = veoService.testConnection(_formState.value.veoModel.modelId)
            _apiState.update { state ->
                state.copy(
                    isTestingVeo = false,
                    veoResult = result,
                    stats = state.stats.copy(
                        rateLimitHits = state.stats.rateLimitHits + if (result.httpCode == 429) 1 else 0,
                        billingOrAuthErrors = state.stats.billingOrAuthErrors + if (result.httpCode == 401 || result.httpCode == 403) 1 else 0
                    )
                )
            }
        }
    }

    /**
     * Generates ONE minimal real test clip (4s / 720p) before committing to an 8-scene 60s project.
     */
    fun testRealVeoClip() {
        if (_apiState.value.isTestingVeoClip) return
        viewModelScope.launch {
            _apiState.update { it.copy(isTestingVeoClip = true, veoTestClipResult = null) }
            val modelId = _formState.value.veoModel.modelId
            val diagDir = File(appContext.filesDir, "diagnostics").apply { mkdirs() }
            val result = veoService.testRealClipGeneration(modelId = modelId, outputDir = diagDir)
            _apiState.update { state ->
                state.copy(
                    isTestingVeoClip = false,
                    veoTestClipResult = result,
                    stats = state.stats.copy(
                        clipsAttempted = state.stats.clipsAttempted + 1,
                        clipsSucceeded = state.stats.clipsSucceeded + if (result.ok) 1 else 0,
                        clipsFailed = state.stats.clipsFailed + if (result.ok) 0 else 1,
                        rateLimitHits = state.stats.rateLimitHits + if (result.httpCode == 429) 1 else 0,
                        billingOrAuthErrors = state.stats.billingOrAuthErrors + if (result.httpCode == 401 || result.httpCode == 403) 1 else 0
                    )
                )
            }
        }
    }

    fun switchActiveProjectModel(model: VeoModelOption) {
        val project = activeProject.value ?: return
        viewModelScope.launch {
            repository.updateProjectModel(project.id, model.modelId).onSuccess {
                _formState.update { it.copy(veoModel = model) }
                _progressState.update {
                    it.copy(
                        errorBanner = null,
                        statusNotice = "Switched project model to ${model.displayName} (${model.modelId}). Your story and scenes are kept — tap Render Missing to continue."
                    )
                }
            }.onFailure { err ->
                _progressState.update {
                    it.copy(errorBanner = "Could not switch project model: ${err.localizedMessage}")
                }
            }
        }
    }

    fun openProject(projectId: String) {
        _activeProjectId.value = projectId
        _selectedTab.value = StudioTab.TIMELINE
    }

    fun startNewVideoGeneration() {
        val form = _formState.value
        val prompt = form.prompt.trim()
        if (prompt.isBlank()) {
            _progressState.update {
                it.copy(errorBanner = "Please enter your Main Video Story Prompt to begin.")
            }
            return
        }
        if (_progressState.value.isBusy) return

        // Pre-flight policy & credit check BEFORE running generation (never charge unexpectedly)
        val policy = policyFlow.value
        val profile = profileFlow.value
        val requiredCost = CreditPricing.costForDuration(form.targetDuration.seconds)
        if (policy.emergencyShutdown) {
            _progressState.update {
                it.copy(errorBanner = "Video generation is temporarily paused by the administrator (Emergency Shutdown).")
            }
            return
        }
        if (policy.isBudgetExceeded) {
            _progressState.update {
                it.copy(errorBanner = "Owner-funded budget limit has been reached. Generation is paused to prevent unexpected cost.")
            }
            return
        }
        val isUnlimited = policy.isUnlimitedFor(profile)
        if (veoService.isConfigured() && !isUnlimited && (profile != null && profile.credits < requiredCost)) {
            _progressState.update {
                it.copy(errorBanner = "Need $requiredCost credits for a ${form.targetDuration.seconds}s video, you have ${profile.credits}. Open Account to check credits or ask the owner for bonus credits.")
            }
            return
        }

        viewModelScope.launch {
            _selectedTab.value = StudioTab.TIMELINE
            _progressState.value = GenerationProgressState(
                isBusy = true,
                phaseLabel = "Phase 1/3 · Planning Story & Continuity",
                detailLabel = "Gemini is writing the script, character bible, and scene plan (FREE · 0 credits)…",
                progress = 0.08f
            )

            // Prioritize top 6 character reference photos for Gemini multimodal vision (all up to 20 profiles are sent as text).
            val charBitmaps = form.characterImages.take(MAX_GEMINI_CHAR_BITMAPS)
                .mapNotNull { imageManager.loadBitmapForGemini(it) }
            val sceneBitmaps = form.referenceImages.take(3)
                .mapNotNull { imageManager.loadBitmapForGemini(it) }
            val slots = DurationPlanner.planSlots(
                targetDurationSeconds = form.targetDuration.seconds,
                requiresEightSecondClips = form.requiresEightSecondClips
            )

            val planResult = storyPlanner.planStory(
                userPrompt = prompt,
                targetDurationSeconds = form.targetDuration.seconds,
                aspectRatio = form.aspectRatio,
                videoStyle = form.videoStyle,
                audioEnabled = form.audioEnabled,
                dialogueEnabled = form.dialogueEnabled,
                musicEnabled = form.musicEnabled,
                sfxEnabled = form.sfxEnabled,
                musicStyle = form.musicStyle,
                voiceSetting = form.voiceSetting,
                characterProfiles = form.characterProfiles,
                slots = slots,
                characterBitmaps = charBitmaps,
                sceneBitmaps = sceneBitmaps,
                onProgressText = { txt -> _progressState.update { it.copy(detailLabel = txt) } }
            )

            charBitmaps.forEach { it.recycle() }
            sceneBitmaps.forEach { it.recycle() }

            val plan = planResult.getOrElse { err ->
                _progressState.update {
                    GenerationProgressState(
                        isBusy = false,
                        errorBanner = "Story planning failed: ${err.localizedMessage ?: "Unknown error"}"
                    )
                }
                return@launch
            }

            _apiState.update { it.copy(stats = it.stats.copy(geminiPlansRun = it.stats.geminiPlansRun + 1)) }

            val profilesSummary = form.characterProfiles
                .joinToString("\n") { it.toPromptSummary() }
                .take(4000)

            val saveResult = repository.createProjectWithScenes(
                title = plan.title,
                prompt = prompt,
                storyArcSummary = plan.storyArcSummary,
                targetDurationSeconds = form.targetDuration.seconds,
                aspectRatio = form.aspectRatio.label,
                resolution = form.resolution.label,
                videoStyle = form.videoStyle.label,
                audioEnabled = form.audioEnabled,
                dialogueEnabled = form.dialogueEnabled,
                musicEnabled = form.musicEnabled,
                sfxEnabled = form.sfxEnabled,
                musicStyle = form.musicStyle.label,
                voiceSetting = form.voiceSetting,
                veoModel = form.veoModel.modelId,
                characterBible = plan.characterBible,
                characterProfilesSummary = profilesSummary,
                sceneContinuityBible = plan.sceneContinuityBible,
                referenceCount = form.referenceImages.size,
                characterRefCount = form.characterImages.size,
                scenes = plan.scenes
            )

            val projectId = saveResult.getOrElse { err ->
                _progressState.update {
                    GenerationProgressState(
                        isBusy = false,
                        errorBanner = "Could not save project to cloud: ${err.localizedMessage}"
                    )
                }
                return@launch
            }

            _activeProjectId.value = projectId

            if (!veoService.isConfigured()) {
                repository.updateProjectStatus(
                    projectId = projectId,
                    status = ProjectStatus.PARTIAL_FAILED,
                    errorMessage = veoService.configurationGuidance()
                )
                _progressState.update {
                    GenerationProgressState(
                        isBusy = false,
                        statusNotice = "Story plan & ${plan.scenes.size} scenes created FREE with Gemini (0 credits used). Configure VEO_API_KEY in API settings to render Veo 3.1 MP4 clips."
                    )
                }
                return@launch
            }

            // Deduct credits atomically ONLY now that Veo video generation is actually starting.
            val chargeResult = accountRepository.chargeForVideoGeneration(
                projectId = projectId,
                projectTitle = plan.title,
                durationSeconds = form.targetDuration.seconds
            )
            val chargeOutcome = chargeResult.getOrElse { err ->
                repository.updateProjectStatus(
                    projectId = projectId,
                    status = ProjectStatus.PARTIAL_FAILED,
                    errorMessage = err.localizedMessage ?: "Credits check failed."
                )
                _progressState.update {
                    GenerationProgressState(
                        isBusy = false,
                        errorBanner = err.localizedMessage ?: "Unable to start Veo rendering due to credit policy."
                    )
                }
                return@launch
            }
            val chargeNotice = when (chargeOutcome) {
                is ChargeOutcome.UnlimitedRun -> "Unlimited Credits Mode · 0 credits deducted"
                is ChargeOutcome.Charged -> "${chargeOutcome.creditsDeducted} credits used · ${chargeOutcome.balanceAfter} left"
            }
            _progressState.update { it.copy(statusNotice = chargeNotice) }

            val baseCharRefs = form.allVeoReferences.mapNotNull { item ->
                imageManager.encodeBase64ForVeo(item)?.let { b64 ->
                    VeoReferencePayload(item.mimeType, b64)
                }
            }

            val sceneClipsSnapshot = plan.scenes.map { draft ->
                SceneClip(
                    id = "scene_${draft.sceneIndex}",
                    projectId = projectId,
                    sceneIndex = draft.sceneIndex.toLong(),
                    title = draft.title,
                    visualPrompt = draft.visualPrompt,
                    cameraMotion = draft.cameraMotion,
                    lightingNote = draft.lightingNote,
                    dialogueScript = draft.dialogueScript,
                    voiceProfile = draft.voiceProfile,
                    audioCue = draft.audioCue,
                    clipDurationSeconds = draft.clipDurationSeconds.toLong(),
                    trimEndMs = draft.trimEndMs,
                    transitionType = draft.transitionType
                )
            }

            renderSceneBatch(
                projectId = projectId,
                modelId = form.veoModel.modelId,
                aspectRatio = form.aspectRatio,
                resolution = form.resolution,
                targetDurationSeconds = form.targetDuration.seconds,
                audioEnabled = form.audioEnabled,
                scenesToRender = sceneClipsSnapshot,
                allScenesCount = sceneClipsSnapshot.size,
                baseRefs = baseCharRefs,
                alreadyCompletedCount = 0
            )
        }
    }

    fun retryOrRegenerateScene(scene: SceneClip, editedPrompt: String? = null) {
        val project = activeProject.value ?: return
        if (_progressState.value.isBusy) return

        if (!veoService.isConfigured()) {
            _progressState.update { it.copy(errorBanner = veoService.configurationGuidance()) }
            return
        }

        viewModelScope.launch {
            val baseRefs = buildSceneContinuityRefs(project.id, scene.sceneIndex.toInt())
            val updatedPrompt = editedPrompt?.trim()?.takeIf { it.isNotBlank() } ?: scene.visualPrompt
            if (editedPrompt != null && editedPrompt.isNotBlank()) {
                repository.updateScene(
                    projectId = project.id,
                    sceneId = scene.id,
                    visualPrompt = updatedPrompt,
                    status = SceneStatus.QUEUED,
                    operationName = ""
                )
            }

            val effectiveScene = scene.copy(
                visualPrompt = updatedPrompt,
                operationName = if (editedPrompt != null) "" else scene.operationName
            )

            _progressState.update {
                GenerationProgressState(
                    isBusy = true,
                    phaseLabel = "Regenerating Scene ${scene.sceneIndex + 1}",
                    detailLabel = effectiveScene.title,
                    progress = 0.2f,
                    activeSceneIndex = scene.sceneIndex.toInt()
                )
            }

            val outFile = File(videoEditor.projectDirectory(project.id), "scene_${scene.sceneIndex}.mp4")
            val lastFrameFile = File(videoEditor.projectDirectory(project.id), "scene_${scene.sceneIndex}_lastframe.jpg")
            repository.updateScene(
                projectId = project.id,
                sceneId = scene.id,
                status = SceneStatus.GENERATING,
                attemptCount = (scene.attemptCount + 1).toInt(),
                errorMessage = ""
            )

            recordAttempt()
            val result = veoService.generateClip(
                modelId = project.veoModel.ifBlank { VeoModelOption.GEMINI_OMNI_FLASH.modelId },
                prompt = buildFinalVeoPrompt(effectiveScene, project),
                aspectRatio = VideoAspectRatio.fromLabel(project.aspectRatio),
                resolution = VideoResolution.fromLabel(project.resolution),
                durationSeconds = effectiveScene.clipDurationSeconds.toInt(),
                referencePayloads = baseRefs,
                outputFile = outFile,
                lastFrameOutputFile = lastFrameFile,
                existingOperationName = effectiveScene.operationName.takeIf { it.isNotBlank() },
                onStatusUpdate = { stage, msg, opName ->
                    repository.updateScene(
                        projectId = project.id,
                        sceneId = scene.id,
                        status = stage,
                        operationName = opName
                    )
                    _progressState.update { it.copy(detailLabel = "Scene ${scene.sceneIndex + 1}: $msg") }
                }
            )

            result.fold(
                onSuccess = { clip ->
                    recordSuccess()
                    repository.updateScene(
                        projectId = project.id,
                        sceneId = scene.id,
                        status = SceneStatus.COMPLETED,
                        operationName = clip.operationName,
                        localVideoPath = clip.outputFile.absolutePath,
                        lastFramePath = clip.lastFrameFile?.absolutePath,
                        actualDurationMs = clip.durationMs,
                        errorMessage = ""
                    )
                    val completedNow = activeScenes.value.count {
                        it.id == scene.id || (it.status == SceneStatus.COMPLETED.name && it.localVideoPath.isNotBlank() && File(it.localVideoPath).exists())
                    }
                    repository.updateProjectStatus(
                        projectId = project.id,
                        status = if (completedNow >= project.sceneCount.toInt()) {
                            ProjectStatus.COMPLETED
                        } else {
                            ProjectStatus.PARTIAL_FAILED
                        },
                        completedSceneCount = completedNow
                    )
                    _progressState.update {
                        GenerationProgressState(
                            isBusy = false,
                            statusNotice = "Scene ${scene.sceneIndex + 1} updated! Tap Stitch MP4 to rebuild the final video."
                        )
                    }
                },
                onFailure = { err ->
                    recordFailure(err)
                    val clearExpiredOp = err is VeoHttpException && err.isOperationExpired
                    repository.updateScene(
                        projectId = project.id,
                        sceneId = scene.id,
                        status = SceneStatus.FAILED,
                        operationName = if (clearExpiredOp) "" else null,
                        errorMessage = err.localizedMessage ?: "Video generation failed."
                    )
                    _progressState.update {
                        GenerationProgressState(
                            isBusy = false,
                            errorBanner = "Scene ${scene.sceneIndex + 1} failed: ${err.localizedMessage}"
                        )
                    }
                }
            )
        }
    }

    fun retryAllFailedScenes() {
        val project = activeProject.value ?: return
        val scenes = activeScenes.value
        val toRender = scenes.filter {
            it.status != SceneStatus.COMPLETED.name || it.localVideoPath.isBlank() || !File(it.localVideoPath).exists()
        }
        if (toRender.isEmpty()) {
            stitchActiveProject()
            return
        }
        if (!veoService.isConfigured()) {
            _progressState.update { it.copy(errorBanner = veoService.configurationGuidance()) }
            return
        }
        if (_progressState.value.isBusy) return

        viewModelScope.launch {
            val baseRefs = _formState.value.allVeoReferences.mapNotNull { item ->
                imageManager.encodeBase64ForVeo(item)?.let { b64 ->
                    VeoReferencePayload(item.mimeType, b64)
                }
            }
            val alreadyDone = scenes.size - toRender.size
            renderSceneBatch(
                projectId = project.id,
                modelId = project.veoModel.ifBlank { VeoModelOption.GEMINI_OMNI_FLASH.modelId },
                aspectRatio = VideoAspectRatio.fromLabel(project.aspectRatio),
                resolution = VideoResolution.fromLabel(project.resolution),
                targetDurationSeconds = project.targetDurationSeconds.toInt(),
                audioEnabled = project.audioEnabled,
                scenesToRender = toRender,
                allScenesCount = scenes.size,
                baseRefs = baseRefs,
                alreadyCompletedCount = alreadyDone,
                isRetryBatch = true
            )
        }
    }

    private suspend fun buildSceneContinuityRefs(projectId: String, sceneIndex: Int): List<VeoReferencePayload> {
        val formRefs = _formState.value.allVeoReferences.take(2).mapNotNull { item ->
            imageManager.encodeBase64ForVeo(item)?.let { b64 ->
                VeoReferencePayload(item.mimeType, b64)
            }
        }
        val prevFrameFile = if (sceneIndex > 0) {
            File(videoEditor.projectDirectory(projectId), "scene_${sceneIndex - 1}_lastframe.jpg")
        } else null
        val prevFramePayload = if (prevFrameFile != null && prevFrameFile.exists()) {
            imageManager.encodeBase64FromFile(prevFrameFile.absolutePath)?.let { b64 ->
                VeoReferencePayload("image/jpeg", b64)
            }
        } else null

        return buildList {
            addAll(formRefs)
            if (prevFramePayload != null && size < 3) add(prevFramePayload)
        }
    }

    private suspend fun renderSceneBatch(
        projectId: String,
        modelId: String,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        targetDurationSeconds: Int,
        audioEnabled: Boolean,
        scenesToRender: List<SceneClip>,
        allScenesCount: Int,
        baseRefs: List<VeoReferencePayload>,
        alreadyCompletedCount: Int,
        isRetryBatch: Boolean = false
    ) {
        var completed = alreadyCompletedCount
        var anyFailed = false
        var fatalBatchError: Throwable? = null
        var lastFramePayload: VeoReferencePayload? = null
        val projectSnapshot = activeProject.value

        repository.updateProjectStatus(projectId, ProjectStatus.GENERATING, completedSceneCount = completed)

        for ((offset, scene) in scenesToRender.withIndex()) {
            val overallBase = 0.15f + (0.70f * (completed.toFloat() / allScenesCount.coerceAtLeast(1)))
            _progressState.update {
                GenerationProgressState(
                    isBusy = true,
                    phaseLabel = "Phase 2/3 · Rendering Scene ${scene.sceneIndex + 1} of $allScenesCount",
                    detailLabel = scene.title,
                    progress = overallBase.coerceIn(0.15f, 0.85f),
                    activeSceneIndex = scene.sceneIndex.toInt()
                )
            }

            // Combine up to 2 character/scene refs + previous scene's saved last frame for visual continuity!
            val prevSavedFramePayload = lastFramePayload ?: if (isRetryBatch && scene.sceneIndex > 0L) {
                val diskFrame = File(videoEditor.projectDirectory(projectId), "scene_${scene.sceneIndex - 1}_lastframe.jpg")
                if (diskFrame.exists()) {
                    imageManager.encodeBase64FromFile(diskFrame.absolutePath)?.let { b64 ->
                        VeoReferencePayload("image/jpeg", b64)
                    }
                } else null
            } else null

            val refsForClip = buildList {
                addAll(baseRefs.take(if (prevSavedFramePayload != null) 2 else 3))
                if (prevSavedFramePayload != null) add(prevSavedFramePayload)
            }

            val outFile = File(videoEditor.projectDirectory(projectId), "scene_${scene.sceneIndex}.mp4")
            val lastFrameFile = File(videoEditor.projectDirectory(projectId), "scene_${scene.sceneIndex}_lastframe.jpg")
            val promptText = if (projectSnapshot != null) buildFinalVeoPrompt(scene, projectSnapshot) else scene.visualPrompt

            var attemptNumber = (scene.attemptCount + 1).toInt()
            var succeeded = false
            var lastError: Throwable? = null
            var activeOpName: String? = scene.operationName.takeIf { it.isNotBlank() }

            // Up to 2 tries (1 automatic retry on transient HTTP 429/500/502/503/504 errors).
            for (tryIdx in 0..1) {
                if (tryIdx > 0) {
                    _apiState.update { it.copy(stats = it.stats.copy(autoRetriesUsed = it.stats.autoRetriesUsed + 1)) }
                    _progressState.update {
                        it.copy(detailLabel = "Scene ${scene.sceneIndex + 1}: transient error, auto-retrying in 6s…")
                    }
                    delay(6_000L)
                    attemptNumber++
                }

                repository.updateScene(
                    projectId = projectId,
                    sceneId = scene.id,
                    status = SceneStatus.GENERATING,
                    attemptCount = attemptNumber,
                    errorMessage = ""
                )
                recordAttempt()

                val res = veoService.generateClip(
                    modelId = modelId,
                    prompt = promptText,
                    aspectRatio = aspectRatio,
                    resolution = resolution,
                    durationSeconds = scene.clipDurationSeconds.toInt(),
                    referencePayloads = refsForClip,
                    outputFile = outFile,
                    lastFrameOutputFile = lastFrameFile,
                    existingOperationName = activeOpName,
                    onStatusUpdate = { stage, msg, opName ->
                        if (!opName.isNullOrBlank()) {
                            activeOpName = opName
                        }
                        repository.updateScene(
                            projectId = projectId,
                            sceneId = scene.id,
                            status = stage,
                            operationName = opName
                        )
                        _progressState.update {
                            it.copy(detailLabel = "Clip ${offset + 1}/${scenesToRender.size} · $msg")
                        }
                    }
                )

                val clip = res.getOrNull()
                if (clip != null) {
                    succeeded = true
                    completed++
                    recordSuccess()
                    repository.updateScene(
                        projectId = projectId,
                        sceneId = scene.id,
                        status = SceneStatus.COMPLETED,
                        operationName = clip.operationName,
                        localVideoPath = clip.outputFile.absolutePath,
                        lastFramePath = clip.lastFrameFile?.absolutePath,
                        actualDurationMs = clip.durationMs,
                        errorMessage = ""
                    )
                    repository.updateProjectStatus(
                        projectId = projectId,
                        status = ProjectStatus.GENERATING,
                        completedSceneCount = completed
                    )
                    lastFramePayload = clip.lastFrameFile?.let { file ->
                        imageManager.encodeBase64FromFile(file.absolutePath)?.let { b64 ->
                            VeoReferencePayload("image/jpeg", b64)
                        }
                    }
                    break
                } else {
                    val err = res.exceptionOrNull()
                    lastError = err
                    if (err != null) recordFailure(err)
                    if (err is VeoHttpException && err.isOperationExpired) {
                        // Clear expired op ID so the next retry submits cleanly instead of looping on 404.
                        activeOpName = null
                        repository.updateScene(projectId, scene.id, operationName = "")
                    }
                    val shouldRetry = err is VeoHttpException && err.isTransient
                    if (!shouldRetry) break
                }
            }

            if (!succeeded) {
                anyFailed = true
                lastFramePayload = null
                repository.updateScene(
                    projectId = projectId,
                    sceneId = scene.id,
                    status = SceneStatus.FAILED,
                    errorMessage = lastError?.localizedMessage ?: "Clip rendering failed."
                )

                // Stop immediately on fatal project-wide errors (key missing, 400 invalid payload, 401/403 auth/billing, 404 retired model)
                // so remaining scenes aren't needlessly burned into FAILED; all saved prompts & completed clips stay intact!
                val isFatal = lastError is VeoNotConfiguredException ||
                    (lastError is VeoHttpException && lastError.isFatalBatchError)
                if (isFatal) {
                    fatalBatchError = lastError
                    val remainingScenes = scenesToRender.drop(offset + 1)
                    remainingScenes.forEach { pending ->
                        repository.updateScene(
                            projectId = projectId,
                            sceneId = pending.id,
                            status = SceneStatus.QUEUED,
                            errorMessage = ""
                        )
                    }
                    break
                }
            }
        }

        if (fatalBatchError != null) {
            val errMsg = fatalBatchError.localizedMessage ?: "Video API returned a configuration or account error."
            repository.updateProjectStatus(
                projectId = projectId,
                status = if (completed > 0) ProjectStatus.PARTIAL_FAILED else ProjectStatus.FAILED,
                completedSceneCount = completed,
                errorMessage = "Paused after Scene failed: $errMsg"
            )
            _progressState.update {
                GenerationProgressState(
                    isBusy = false,
                    errorBanner = "Stopped early ($completed/$allScenesCount completed) to prevent repeated failed calls: $errMsg"
                )
            }
            return
        }

        if (anyFailed || completed < allScenesCount) {
            repository.updateProjectStatus(
                projectId = projectId,
                status = if (completed > 0) ProjectStatus.PARTIAL_FAILED else ProjectStatus.FAILED,
                completedSceneCount = completed,
                errorMessage = "One or more scenes failed. Tap Render Missing to resume pending jobs or retry missing clips."
            )
            _progressState.update {
                GenerationProgressState(
                    isBusy = false,
                    errorBanner = "$completed/$allScenesCount scenes completed. Tap Render Missing to finish the full ${targetDurationSeconds}s film."
                )
            }
            return
        }

        stitchActiveProjectInternal(projectId, targetDurationSeconds, aspectRatio, resolution, audioEnabled)
    }

    fun stitchActiveProject() {
        val project = activeProject.value ?: return
        if (_progressState.value.isBusy) return
        viewModelScope.launch {
            stitchActiveProjectInternal(
                projectId = project.id,
                targetDurationSeconds = project.targetDurationSeconds.toInt(),
                aspectRatio = VideoAspectRatio.fromLabel(project.aspectRatio),
                resolution = VideoResolution.fromLabel(project.resolution),
                audioEnabled = project.audioEnabled
            )
        }
    }

    private suspend fun stitchActiveProjectInternal(
        projectId: String,
        targetDurationSeconds: Int,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        audioEnabled: Boolean
    ) {
        val scenes = activeScenes.value
        _progressState.update {
            GenerationProgressState(
                isBusy = true,
                phaseLabel = "Phase 3/3 · Editing & Exporting MP4",
                detailLabel = "Merging clips with smooth transitions & trimming to ${targetDurationSeconds}.0s…",
                progress = 0.86f
            )
        }
        repository.updateProjectStatus(projectId, ProjectStatus.STITCHING)

        val stitchResult = videoEditor.stitchAndExport(
            projectId = projectId,
            scenes = scenes,
            targetDurationSeconds = targetDurationSeconds,
            aspectRatio = aspectRatio,
            requestedResolution = resolution,
            audioEnabled = audioEnabled,
            onProgress = { pct ->
                _progressState.update { it.copy(progress = 0.86f + (pct * 0.14f)) }
            }
        )

        stitchResult.fold(
            onSuccess = { stitched ->
                repository.updateProjectStatus(
                    projectId = projectId,
                    status = ProjectStatus.COMPLETED,
                    completedSceneCount = scenes.count { it.status == SceneStatus.COMPLETED.name },
                    exportedVideoPath = stitched.outputFile.absolutePath,
                    exportedDurationMs = stitched.measuredDurationMs,
                    exportedWidth = stitched.exportedWidth.toLong(),
                    exportedHeight = stitched.exportedHeight.toLong(),
                    sourceResolution = stitched.sourceResolutionLabel,
                    exportedResolutionLabel = stitched.honestResolutionLabel,
                    errorMessage = ""
                )
                accountRepository.incrementCompletedVideosCount()
                _progressState.update {
                    GenerationProgressState(
                        isBusy = false,
                        progress = 1f,
                        statusNotice = "Export complete: ${stitched.honestResolutionLabel} · ${String.format("%.1f", stitched.measuredDurationMs / 1000.0)}s"
                    )
                }
            },
            onFailure = { err ->
                repository.updateProjectStatus(
                    projectId = projectId,
                    status = ProjectStatus.PARTIAL_FAILED,
                    errorMessage = err.localizedMessage ?: "Video stitching failed."
                )
                _progressState.update {
                    GenerationProgressState(
                        isBusy = false,
                        errorBanner = "MP4 export failed: ${err.localizedMessage}"
                    )
                }
            }
        )
    }

    fun downloadFinalVideo() {
        val project = activeProject.value ?: return
        val file = File(project.exportedVideoPath)
        if (!file.exists()) {
            _progressState.update { it.copy(errorBanner = "No exported MP4 found yet. Stitch scenes first.") }
            return
        }
        viewModelScope.launch {
            videoEditor.saveToGallery(file, project.title).fold(
                onSuccess = {
                    accountRepository.recordDownload(
                        projectId = project.id,
                        projectTitle = project.title,
                        resolutionLabel = project.exportedResolutionLabel.ifBlank { project.resolution },
                        durationMs = project.exportedDurationMs
                    )
                    _progressState.update { it.copy(statusNotice = "Saved MP4 to Movies/VideoCreator on your device!") }
                },
                onFailure = { err ->
                    _progressState.update { it.copy(errorBanner = "Could not save MP4: ${err.localizedMessage}") }
                }
            )
        }
    }

    fun createShareIntent(): Intent? {
        val project = activeProject.value ?: return null
        val file = File(project.exportedVideoPath)
        if (!file.exists()) return null
        return videoEditor.buildShareIntent(file, project.title)
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            videoEditor.deleteProjectFiles(projectId)
            repository.deleteProject(projectId).onSuccess {
                if (_activeProjectId.value == projectId) _activeProjectId.value = null
                _progressState.update { it.copy(statusNotice = "Project deleted.") }
            }.onFailure { err ->
                _progressState.update { it.copy(errorBanner = "Delete failed: ${err.localizedMessage}") }
            }
        }
    }

    private fun recordAttempt() {
        _apiState.update { it.copy(stats = it.stats.copy(clipsAttempted = it.stats.clipsAttempted + 1)) }
    }

    private fun recordSuccess() {
        _apiState.update { it.copy(stats = it.stats.copy(clipsSucceeded = it.stats.clipsSucceeded + 1)) }
    }

    private fun recordFailure(err: Throwable) {
        val is429 = err is VeoHttpException && err.isRateLimit
        val isAuth = err is VeoHttpException && err.isBillingOrAuth
        _apiState.update { state ->
            state.copy(
                stats = state.stats.copy(
                    clipsFailed = state.stats.clipsFailed + 1,
                    rateLimitHits = state.stats.rateLimitHits + if (is429) 1 else 0,
                    billingOrAuthErrors = state.stats.billingOrAuthErrors + if (isAuth) 1 else 0
                )
            )
        }
    }

    private fun buildFinalVeoPrompt(scene: SceneClip, project: VideoProject): String = buildString {
        append(scene.visualPrompt)
        if (scene.cameraMotion.isNotBlank()) append(" Camera: ${scene.cameraMotion}.")
        if (scene.lightingNote.isNotBlank()) append(" Lighting: ${scene.lightingNote}.")
        if (project.audioEnabled && project.dialogueEnabled && scene.dialogueScript.isNotBlank()) {
            val voice = scene.voiceProfile.ifBlank { project.voiceSetting }
            append(" Dialogue ($voice): \"${scene.dialogueScript}\".")
        }
        if (project.audioEnabled && scene.audioCue.isNotBlank()) {
            append(" Audio: ${scene.audioCue}.")
        }
    }.take(3900)
}
