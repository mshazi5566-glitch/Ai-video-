package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CharacterProfile
import com.example.data.model.DurationPlanner
import com.example.data.model.MusicStyle
import com.example.data.model.ReferenceImageItem
import com.example.data.model.TargetDuration
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution
import com.example.data.model.VideoStyle
import com.example.data.model.VoicePreset
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanMuted
import com.example.ui.theme.EmeraldMuted
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.viewmodel.CreatorFormState
import com.example.ui.viewmodel.GenerationProgressState
import java.io.File

private val PROMPT_STARTERS = listOf(
    "Neon courier chase" to "A young courier in a crimson jacket sprints across rain-slicked neon rooftops carrying a glowing prism, cinematic 60-second pursuit ending on a calm sunrise terrace.",
    "Lost clockwork robot" to "A tiny brass 3D-animated robot wakes up in an overgrown glass greenhouse and journeys across sunlit bookshelves to return a missing gear to its creator.",
    "Coastal café comedy" to "A clumsy seagull keeps trying to steal croissants from a cheerful baker at a sunny Mediterranean seaside café, building into a joyful playful chase."
)

@Composable
fun StudioCreateScreen(
    form: CreatorFormState,
    progress: GenerationProgressState,
    isVeoConfigured: Boolean,
    veoGuidance: String,
    availableCredits: Long,
    isUnlimitedMode: Boolean,
    requiredCredits: Long,
    creditsStatusLabel: String,
    canStartGeneration: Boolean,
    onPromptChange: (String) -> Unit,
    onDurationChange: (TargetDuration) -> Unit,
    onAspectRatioChange: (VideoAspectRatio) -> Unit,
    onResolutionChange: (VideoResolution) -> Unit,
    onStyleChange: (VideoStyle) -> Unit,
    onToggleAudio: (Boolean) -> Unit,
    onToggleDialogue: (Boolean) -> Unit,
    onToggleMusic: (Boolean) -> Unit,
    onToggleSfx: (Boolean) -> Unit,
    onMusicStyleChange: (MusicStyle) -> Unit,
    onVoicePresetChange: (VoicePreset) -> Unit,
    onVoiceSettingChange: (String) -> Unit,
    onVeoModelChange: (VeoModelOption) -> Unit,
    onImportImages: (List<Uri>, Boolean) -> Unit,
    onRemoveReferenceImage: (ReferenceImageItem) -> Unit,
    onAddCharacterProfile: (String, String, String, Uri?) -> Unit,
    onUpdateCharacterProfile: (String, String, String, String) -> Unit,
    onRemoveCharacterProfile: (CharacterProfile) -> Unit,
    onRemoveCharacterPhoto: (String) -> Unit,
    onMoveCharacterUp: (String) -> Unit,
    onMoveCharacterDown: (String) -> Unit,
    onAttachCharacterPhoto: (String, Uri) -> Unit,
    onOpenApiSettings: () -> Unit,
    onGenerateClick: () -> Unit,
    onDismissMessage: () -> Unit
) {
    var showAddCharacterDialog by remember { mutableStateOf(false) }
    var editingCharacter by remember { mutableStateOf<CharacterProfile?>(null) }
    var pendingCharacterPhotoId by remember { mutableStateOf<String?>(null) }

    val characterQuickPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        onImportImages(uris, true)
    }

    val singleCharacterPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetId = pendingCharacterPhotoId
        pendingCharacterPhotoId = null
        if (uri != null && targetId != null) {
            onAttachCharacterPhoto(targetId, uri)
        }
    }

    val referencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(3)
    ) { uris ->
        onImportImages(uris, false)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Studio Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, StudioBorder, RoundedCornerShape(22.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1798022787339),
                        contentDescription = "AI filmmaking stage",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0f to ObsidianBg.copy(alpha = 0.92f),
                                    0.6f to ObsidianBg.copy(alpha = 0.65f),
                                    1f to ObsidianBg.copy(alpha = 0.28f)
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusDotChip(
                                label = "Gemini Ready",
                                color = EmeraldReady
                            )
                            StatusDotChip(
                                label = if (isVeoConfigured) "Veo 3.1 Connected" else "Veo Key Needed",
                                color = if (isVeoConfigured) ElectricCyan else AmberGold
                            )
                        }

                        Column {
                            Text(
                                text = "Director Console",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "One prompt → multi-scene continuity → exact ${form.targetDuration.seconds}s MP4",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Compact Automated Workflow Strip
            item {
                WorkflowPipelineStrip()
            }

            // Transparent Veo Setup Banner (no fake video generation)
            if (!isVeoConfigured) {
                item {
                    Surface(
                        color = AmberGoldMuted.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AmberGold.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Configuration info",
                                    tint = AmberGold,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = veoGuidance,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onOpenApiSettings,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("open_api_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Open API Settings")
                            }
                        }
                    }
                }
            }

            // Inline error/status feedback
            if (progress.errorBanner != null || progress.statusNotice != null) {
                item {
                    val isErr = progress.errorBanner != null
                    Surface(
                        color = if (isErr) MaterialTheme.colorScheme.errorContainer else ElectricCyanMuted,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = progress.errorBanner ?: progress.statusNotice.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissMessage) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss message",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Prompt Composer Card
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Main Video Story Prompt",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = AmberGoldMuted,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "REQUIRED",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AmberGold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "${form.prompt.length}/4000",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "This is the only required field. Everything below is optional with smart defaults.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = form.prompt,
                        onValueChange = onPromptChange,
                        placeholder = {
                            Text(
                                "Describe your complete story, characters, mood, and ending. Gemini will write the script and split it into consistent scenes automatically…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AmberGold,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioSurface,
                            unfocusedContainerColor = StudioSurface,
                            cursorColor = AmberGold
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_prompt_input")
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PROMPT_STARTERS.forEach { (label, fullPrompt) ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = StudioSurfaceHigh,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .border(1.dp, StudioBorder, RoundedCornerShape(50))
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onPromptChange(fullPrompt) }
                            ) {
                                Text(
                                    text = "✦ $label",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Duration Selector emphasizing 60s & 90s primary options
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Target Duration",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OptionalTag()
                        }
                        Text(
                            text = "EXACT MP4 TRIM",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    val primaryDurations = TargetDuration.entries.filter { it.isPrimary }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        primaryDurations.forEach { dur ->
                            val selected = form.targetDuration == dur
                            Surface(
                                color = if (selected) AmberGold else StudioSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(
                                        1.dp,
                                        if (selected) AmberGold else StudioBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onDurationChange(dur) }
                                    .testTag("duration_chip_${dur.seconds}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = dur.label,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) ObsidianBg else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = dur.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) ObsidianBg.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    SettingGroupLabel("Other Durations")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TargetDuration.entries.filterNot { it.isPrimary }.forEach { dur ->
                            val selected = form.targetDuration == dur
                            FilterChip(
                                selected = selected,
                                onClick = { onDurationChange(dur) },
                                label = {
                                    Text(
                                        text = "${dur.label} · ${dur.subtitle}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberGoldMuted,
                                    selectedLabelColor = AmberGold,
                                    containerColor = StudioSurface,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.testTag("duration_chip_${dur.seconds}")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val summary = DurationPlanner.summaryText(
                        targetDurationSeconds = form.targetDuration.seconds,
                        requiresEightSecondClips = form.requiresEightSecondClips
                    )
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "CLIP PLAN · $summary",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                            if (form.requiresEightSecondClips) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Veo 3.1 locks 8s clips with reference images or 1080p; excess footage is trimmed cleanly to hit ${form.targetDuration.seconds}.0s exactly.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Character Reference Manager + Scene/Style References
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Character Manager",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OptionalTag()
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${form.characterProfiles.size}/20 characters · Flexible (0–20). Reorder to prioritize which photos fill Veo's top reference slots.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    val canAddMoreCharacters = form.characterProfiles.size < 20
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAddCharacterDialog = true },
                            enabled = canAddMoreCharacters,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyanMuted,
                                contentColor = ElectricCyan
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_character_profile_button")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (canAddMoreCharacters) "Add Character" else "Max 20 Reached",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                characterQuickPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = canAddMoreCharacters,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upload_character_refs_button")
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Quick Photos", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    if (form.characterProfiles.isEmpty()) {
                        Surface(
                            color = StudioSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Text(
                                    text = "No characters added — Gemini will automatically create consistent characters from your story prompt. Add 1 to 20 characters anytime to lock names, outfits, voices, or photos.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val photoIdsInVeoPriority = form.characterProfiles
                            .filter { it.referenceImage != null }
                            .take(2)
                            .map { it.id }
                            .toSet()

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            form.characterProfiles.forEachIndexed { index, profile ->
                                CharacterProfileCard(
                                    index = index,
                                    totalCount = form.characterProfiles.size,
                                    isVeoPriorityRef = profile.id in photoIdsInVeoPriority,
                                    profile = profile,
                                    onAttachPhoto = {
                                        pendingCharacterPhotoId = profile.id
                                        singleCharacterPhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onEdit = { editingCharacter = profile },
                                    onMoveUp = { onMoveCharacterUp(profile.id) },
                                    onMoveDown = { onMoveCharacterDown(profile.id) },
                                    onRemove = { onRemoveCharacterProfile(profile) }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    SettingGroupLabel("Environment & Style References (${form.referenceImages.size}/3)")
                    ReferenceUploadButton(
                        icon = Icons.Rounded.AddPhotoAlternate,
                        title = "Add Scene / Style Refs",
                        subtitle = "Keep background, lighting & palette locked (max 3 total sent to Veo)",
                        accent = AmberGold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_reference_images_button"),
                        onClick = {
                            referencePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )

                    if (form.referenceImages.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(form.referenceImages, key = { it.id }) { item ->
                                ReferenceThumbnailChip(
                                    item = item,
                                    onRemove = { onRemoveReferenceImage(item) }
                                )
                            }
                        }
                    }
                }
            }

            // Production, Quality & Audio/Voice Settings Card
            item {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Production & Audio",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        OptionalTag()
                    }

                    Spacer(Modifier.height(14.dp))
                    SettingGroupLabel("Aspect Ratio")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                selected = form.aspectRatio == ratio,
                                onClick = { onAspectRatioChange(ratio) },
                                label = { Text(ratio.label, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan,
                                    selectedLabelColor = ObsidianBg,
                                    containerColor = StudioSurface
                                )
                            )
                        }
                    }
                    if (form.aspectRatio == VideoAspectRatio.SQUARE) {
                        Text(
                            text = "1:1 is generated in 16:9 and center-cropped cleanly during MP4 export.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    SettingGroupLabel("Target Resolution & Veo Model")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoResolution.entries.forEach { res ->
                            FilterChip(
                                selected = form.resolution == res,
                                onClick = { onResolutionChange(res) },
                                label = { Text(res.fullLabel, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan,
                                    selectedLabelColor = ObsidianBg,
                                    containerColor = StudioSurface
                                )
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        VeoModelOption.entries.forEach { model ->
                            FilterChip(
                                selected = form.veoModel == model,
                                onClick = { onVeoModelChange(model) },
                                label = { Text(model.displayName, style = MaterialTheme.typography.labelLarge) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberGoldMuted,
                                    selectedLabelColor = AmberGold,
                                    containerColor = StudioSurface
                                )
                            )
                        }
                    }
                    Text(
                        text = "Actual exported pixels are measured honestly after stitching — 720p source clips are never falsely labeled native 1080p.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(12.dp))
                    SettingGroupLabel("Video Style")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoStyle.entries.forEach { style ->
                            FilterChip(
                                selected = form.videoStyle == style,
                                onClick = { onStyleChange(style) },
                                label = { Text(style.label, style = MaterialTheme.typography.labelLarge) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberGold,
                                    selectedLabelColor = ObsidianBg,
                                    containerColor = StudioSurface
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    SettingGroupLabel("Audio & Voice System")
                    ToggleSettingRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Master Audio Generation",
                        subtitle = "Generate native synchronized audio inside clips",
                        checked = form.audioEnabled,
                        onCheckedChange = onToggleAudio
                    )
                    if (form.audioEnabled) {
                        Spacer(Modifier.height(8.dp))
                        ToggleSettingRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            title = "Dialogue Generation",
                            subtitle = "Include spoken lines with consistent character voices",
                            checked = form.dialogueEnabled,
                            onCheckedChange = onToggleDialogue
                        )
                        Spacer(Modifier.height(8.dp))
                        ToggleSettingRow(
                            icon = Icons.Rounded.SurroundSound,
                            title = "Sound Effects (SFX)",
                            subtitle = "Add footsteps, ambient world beds & action cues",
                            checked = form.sfxEnabled,
                            onCheckedChange = onToggleSfx
                        )
                        Spacer(Modifier.height(8.dp))
                        ToggleSettingRow(
                            icon = Icons.Rounded.MusicNote,
                            title = "Background Music",
                            subtitle = "Keep cohesive score mood across scene transitions",
                            checked = form.musicEnabled,
                            onCheckedChange = onToggleMusic
                        )

                        Spacer(Modifier.height(12.dp))
                        SettingGroupLabel("Music Mood")
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MusicStyle.entries.forEach { mStyle ->
                                FilterChip(
                                    selected = form.musicStyle == mStyle,
                                    onClick = { onMusicStyleChange(mStyle) },
                                    label = { Text(mStyle.label, style = MaterialTheme.typography.labelLarge) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AmberGoldMuted,
                                        selectedLabelColor = AmberGold,
                                        containerColor = StudioSurface
                                    )
                                )
                            }
                        }

                        if (form.dialogueEnabled) {
                            Spacer(Modifier.height(12.dp))
                            SettingGroupLabel("Voice Preset")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VoicePreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = form.voicePreset == preset,
                                        onClick = { onVoicePresetChange(preset) },
                                        label = { Text(preset.label, style = MaterialTheme.typography.labelLarge) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricCyanMuted,
                                            selectedLabelColor = ElectricCyan,
                                            containerColor = StudioSurface
                                        )
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = form.voiceSetting,
                                onValueChange = onVoiceSettingChange,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text("Voice & Dialogue Direction") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = StudioBorder,
                                    focusedContainerColor = StudioSurface,
                                    unfocusedContainerColor = StudioSurface
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Frame rate: uses native Veo 3.1 cinema frame rate (24 fps). Smooth fade transitions applied during MP4 export.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Transparent Credit Cost Preview before Generation
            item {
                Surface(
                    color = if (isUnlimitedMode) EmeraldMuted else StudioSurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isUnlimitedMode) EmeraldReady.copy(alpha = 0.55f) else AmberGold.copy(alpha = 0.4f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isUnlimitedMode) "COST: FREE (Unlimited Mode)" else "COST: $requiredCredits credits",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isUnlimitedMode) EmeraldReady else AmberGold
                            )
                            Text(
                                text = if (isUnlimitedMode) {
                                    "0 credits deducted · $creditsStatusLabel"
                                } else {
                                    "Available: $availableCredits credits · Gemini planning is FREE"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Primary Generate Video Button
            item {
                Button(
                    onClick = onGenerateClick,
                    enabled = !progress.isBusy && canStartGeneration,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberGold,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("generate_video_button")
                ) {
                    if (progress.isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = ObsidianBg,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Production Running…",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Generate video",
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Generate ${form.targetDuration.seconds}s Video",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }

    if (showAddCharacterDialog) {
        CharacterEditorDialog(
            existingProfile = null,
            defaultVoicePreset = form.voicePreset,
            onDismiss = { showAddCharacterDialog = false },
            onSaveNew = { name, traits, voice, photoUri ->
                showAddCharacterDialog = false
                onAddCharacterProfile(name, traits, voice, photoUri)
            },
            onSaveExisting = { _, _, _, _, _ -> },
            onRemoveExistingPhoto = {}
        )
    }

    val activeEdit = editingCharacter
    if (activeEdit != null) {
        CharacterEditorDialog(
            existingProfile = activeEdit,
            defaultVoicePreset = form.voicePreset,
            onDismiss = { editingCharacter = null },
            onSaveNew = { _, _, _, _ -> },
            onSaveExisting = { id, name, traits, voice, replacementUri ->
                editingCharacter = null
                onUpdateCharacterProfile(id, name, traits, voice)
                if (replacementUri != null) {
                    onAttachCharacterPhoto(id, replacementUri)
                }
            },
            onRemoveExistingPhoto = { id ->
                onRemoveCharacterPhoto(id)
                editingCharacter = activeEdit.copy(referenceImage = null)
            }
        )
    }
}

@Composable
private fun WorkflowPipelineStrip() {
    val steps = listOf("Prompt", "Gemini Script", "Veo + Frame Lock", "Edit MP4")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        steps.forEachIndexed { idx, step ->
            Text(
                text = "${idx + 1}. $step",
                style = MaterialTheme.typography.labelSmall,
                color = if (idx == 0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (idx < steps.lastIndex) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = ElectricCyan.copy(alpha = 0.65f),
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun OptionalTag() {
    Surface(
        color = StudioSurfaceHigh,
        shape = RoundedCornerShape(50),
        modifier = Modifier.border(1.dp, StudioBorder, RoundedCornerShape(50))
    ) {
        Text(
            text = "OPTIONAL · AUTO",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CharacterProfileCard(
    index: Int,
    totalCount: Int,
    isVeoPriorityRef: Boolean,
    profile: CharacterProfile,
    onAttachPhoto: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isVeoPriorityRef) ElectricCyan.copy(alpha = 0.55f) else StudioBorder,
                RoundedCornerShape(14.dp)
            )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val photo = profile.referenceImage
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurfaceHigh)
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .clickable(onClick = onAttachPhoto)
                        .testTag("character_photo_${profile.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (photo != null && File(photo.localPath).exists()) {
                        AsyncImage(
                            model = File(photo.localPath),
                            contentDescription = "Replace photo for ${profile.name}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Attach photo for ${profile.name}",
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = if (isVeoPriorityRef) ElectricCyanMuted else StudioSurfaceHigh,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isVeoPriorityRef) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isVeoPriorityRef) {
                            Surface(
                                color = EmeraldMuted,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "VEO REF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldReady,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (profile.visualTraits.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = profile.visualTraits,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Voice: ${profile.voiceProfile}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (profile.referenceImage != null) "Tap photo to replace" else "Photo optional",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onMoveUp,
                    enabled = index > 0,
                    modifier = Modifier.testTag("move_character_up_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = "Move ${profile.name} up",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = index < totalCount - 1,
                    modifier = Modifier.testTag("move_character_down_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = "Move ${profile.name} down",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_character_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${profile.name}",
                        tint = AmberGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("remove_character_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove ${profile.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CharacterEditorDialog(
    existingProfile: CharacterProfile?,
    defaultVoicePreset: VoicePreset,
    onDismiss: () -> Unit,
    onSaveNew: (String, String, String, Uri?) -> Unit,
    onSaveExisting: (String, String, String, String, Uri?) -> Unit,
    onRemoveExistingPhoto: (String) -> Unit
) {
    val isEdit = existingProfile != null
    var name by remember(existingProfile?.id) { mutableStateOf(existingProfile?.name.orEmpty()) }
    var traits by remember(existingProfile?.id) { mutableStateOf(existingProfile?.visualTraits.orEmpty()) }
    var selectedVoice by remember(existingProfile?.id) {
        mutableStateOf(existingProfile?.voiceProfile ?: defaultVoicePreset.label)
    }
    var selectedPhotoUri by remember(existingProfile?.id) { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedPhotoUri = uri
    }

    val hasExistingPhoto = existingProfile?.referenceImage != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text(if (isEdit) "Edit Character Profile" else "Add Character Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Character Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("character_name_input")
                )
                OutlinedTextField(
                    value = traits,
                    onValueChange = { traits = it.take(300) },
                    label = { Text("Description / Appearance (Optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("character_traits_input")
                )
                Text(
                    text = "VOICE PROFILE (OPTIONAL)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoicePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedVoice == preset.label,
                            onClick = { selectedVoice = preset.label },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            selectedPhotoUri != null -> "New Photo Selected ✓"
                            hasExistingPhoto -> "Replace Reference Photo"
                            else -> "Attach Reference Photo (Optional)"
                        }
                    )
                }
                if (isEdit && hasExistingPhoto && selectedPhotoUri == null) {
                    TextButton(
                        onClick = { onRemoveExistingPhoto(existingProfile.id) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove Current Photo")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (existingProfile != null) {
                        onSaveExisting(existingProfile.id, name, traits, selectedVoice, selectedPhotoUri)
                    } else {
                        onSaveNew(name, traits, selectedVoice, selectedPhotoUri)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                modifier = Modifier.testTag("save_character_dialog_button")
            ) {
                Text(if (isEdit) "Save Changes" else "Save Character")
            }
        }
    )
}

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        color = StudioSurfaceElevated,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, StudioBorder, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun StatusDotChip(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ObsidianBg.copy(alpha = 0.78f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ReferenceUploadButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReferenceThumbnailChip(
    item: ReferenceImageItem,
    onRemove: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurface)
            .border(
                1.dp,
                if (item.isCharacter) ElectricCyan.copy(alpha = 0.6f) else AmberGold.copy(alpha = 0.6f),
                RoundedCornerShape(14.dp)
            )
    ) {
        Column {
            AsyncImage(
                model = File(item.localPath),
                contentDescription = item.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
            )
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .testTag("remove_ref_${item.id}")
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(ObsidianBg.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove ${item.label}",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingGroupLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun ToggleSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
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
                checkedTrackColor = AmberGold
            )
        )
    }
}
