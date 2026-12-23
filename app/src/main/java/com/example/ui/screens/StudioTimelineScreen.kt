package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.VeoVideoService
import com.example.data.model.ProjectStatus
import com.example.data.model.SceneClip
import com.example.data.model.SceneStatus
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.ui.components.VideoPlayerCard
import com.example.ui.theme.AmberGold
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
import com.example.ui.viewmodel.GenerationProgressState
import java.io.File

@Composable
fun StudioTimelineScreen(
    project: VideoProject?,
    scenes: List<SceneClip>,
    progress: GenerationProgressState,
    onRetryAllFailed: () -> Unit,
    onRetryScene: (SceneClip, String?) -> Unit,
    onSwitchProjectModel: (VeoModelOption) -> Unit,
    onStitchExport: () -> Unit,
    onDownloadMp4: () -> Unit,
    onShareMp4: () -> Unit,
    onGoToCreate: () -> Unit,
    onDismissMessage: () -> Unit
) {
    var previewScene by remember { mutableStateOf<SceneClip?>(null) }
    var editingScene by remember { mutableStateOf<SceneClip?>(null) }
    var showBibles by remember { mutableStateOf(false) }

    if (project == null && !progress.isBusy) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(StudioSurfaceHigh)
                        .border(1.dp, StudioBorder, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "No Active Production",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Start a new prompt in Create or open a saved project from Projects.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onGoToCreate,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg)
                ) {
                    Text("Create New Film", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Active progress bar card
            if (progress.isBusy) {
                item {
                    StudioCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = AmberGold,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = progress.phaseLabel.ifBlank { "Working…" },
                                style = MaterialTheme.typography.titleMedium,
                                color = AmberGold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progress.progress.coerceIn(0f, 1f) },
                            color = AmberGold,
                            trackColor = StudioBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .testTag("generation_progress_bar")
                        )
                        if (progress.detailLabel.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = progress.detailLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Banners
            if (progress.errorBanner != null || progress.statusNotice != null) {
                item {
                    val isErr = progress.errorBanner != null
                    Surface(
                        color = if (isErr) CoralMuted else ElectricCyanMuted,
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
                                color = if (isErr) CoralAlert else ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissMessage) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (project != null) {
                // Header & Specs
                item {
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = project.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${project.targetDurationSeconds}s · ${project.aspectRatio} · ${project.resolution} · ${project.videoStyle} · ${project.veoModel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan
                                )
                            }
                            ProjectStatusBadge(ProjectStatus.fromRaw(project.status))
                        }

                        if (project.storyArcSummary.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "STORY ARC",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = project.storyArcSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        val completedCount = scenes.count {
                            it.status == SceneStatus.COMPLETED.name && it.localVideoPath.isNotBlank() && File(it.localVideoPath).exists()
                        }
                        Text(
                            text = "$completedCount / ${scenes.size.coerceAtLeast(project.sceneCount.toInt())} clips rendered",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (VeoVideoService.isRetiredVeoPreviewModel(project.veoModel)) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = CoralMuted,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Retired Model: ${project.veoModel}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = CoralAlert
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Google shut down Veo 3.1 preview endpoints on Oct 22, 2026 on the Gemini API (HTTP 404). Upgrade this project to Omni 1.2 Flash while keeping your story & all ${scenes.size} scenes intact.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = { onSwitchProjectModel(VeoModelOption.GEMINI_OMNI_FLASH) },
                                        enabled = !progress.isBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                                        modifier = Modifier.testTag("switch_to_omni_model_button")
                                    ) {
                                        Text("Switch to Omni 1.2 Flash", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // Full Video Preview Player (only when a real stitched MP4 exists!)
                val hasExportedVideo = project.exportedVideoPath.isNotBlank() && File(project.exportedVideoPath).exists()
                if (hasExportedVideo) {
                    item {
                        val ratio = when (VideoAspectRatio.fromLabel(project.aspectRatio)) {
                            VideoAspectRatio.PORTRAIT -> 9f / 16f
                            VideoAspectRatio.SQUARE -> 1f
                            VideoAspectRatio.LANDSCAPE -> 16f / 9f
                        }
                        VideoPlayerCard(
                            videoPath = project.exportedVideoPath,
                            aspectRatioValue = ratio,
                            badgeText = "FINAL · ${String.format("%.1f", project.exportedDurationMs / 1000.0)}s"
                        )
                        if (project.exportedResolutionLabel.isNotBlank() || project.sourceResolution.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                color = StudioSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    if (project.exportedResolutionLabel.isNotBlank()) {
                                        Text(
                                            text = "Exported: ${project.exportedResolutionLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan
                                        )
                                    }
                                    if (project.sourceResolution.isNotBlank()) {
                                        Text(
                                            text = "Source clips: ${project.sourceResolution}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Action Toolbar
                item {
                    val hasReadyClips = scenes.any {
                        it.localVideoPath.isNotBlank() && File(it.localVideoPath).exists()
                    }
                    val hasMissingOrFailed = scenes.any {
                        it.status != SceneStatus.COMPLETED.name || it.localVideoPath.isBlank() || !File(it.localVideoPath).exists()
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasMissingOrFailed) {
                            Button(
                                onClick = onRetryAllFailed,
                                enabled = !progress.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("retry_failed_scenes_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Render Missing", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        if (hasReadyClips) {
                            OutlinedButton(
                                onClick = onStitchExport,
                                enabled = !progress.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stitch_export_button")
                            ) {
                                Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stitch MP4", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (hasExportedVideo) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onDownloadMp4,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("download_mp4_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save MP4", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onShareMp4,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_mp4_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                    }
                }

                // Expandable Character & Scene Continuity Bible
                if (project.characterBible.isNotBlank() || project.sceneContinuityBible.isNotBlank()) {
                    item {
                        StudioCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showBibles = !showBibles }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Character & Scene Continuity Bible",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AmberGold
                                )
                                Icon(
                                    imageVector = if (showBibles) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Toggle continuity bible",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AnimatedVisibility(visible = showBibles) {
                                Column(
                                    modifier = Modifier.padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (project.characterBible.isNotBlank()) {
                                        Column {
                                            Text(
                                                text = "CHARACTER IDENTITY LOCK",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = project.characterBible,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (project.characterProfilesSummary.isNotBlank()) {
                                        Column {
                                            Text(
                                                text = "CHARACTER PROFILES & VOICES",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = project.characterProfilesSummary,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (project.sceneContinuityBible.isNotBlank()) {
                                        Column {
                                            Text(
                                                text = "SCENE & LIGHTING CONTINUITY",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberGold
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = project.sceneContinuityBible,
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

                // Storyboard Scene Strip
                item {
                    Text(
                        text = "SCENES (${scenes.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }

                items(scenes, key = { it.id }) { scene ->
                    val prevScene = scenes.firstOrNull { it.sceneIndex == scene.sceneIndex - 1L }
                    SceneClipCard(
                        scene = scene,
                        guidedByPrevFrame = prevScene != null && prevScene.lastFramePath.isNotBlank(),
                        isBusy = progress.isBusy,
                        isActive = progress.activeSceneIndex == scene.sceneIndex.toInt(),
                        onPreview = { previewScene = scene },
                        onRetry = { onRetryScene(scene, null) },
                        onRegenerate = { editingScene = scene }
                    )
                }
            }
        }
    }

    // Individual Scene Clip Preview Dialog
    val previewTarget = previewScene
    if (previewTarget != null) {
        AlertDialog(
            onDismissRequest = { previewScene = null },
            containerColor = StudioSurface,
            title = {
                Text("Scene ${previewTarget.sceneIndex + 1} · ${previewTarget.title}")
            },
            text = {
                VideoPlayerCard(
                    videoPath = previewTarget.localVideoPath,
                    aspectRatioValue = 16f / 9f,
                    badgeText = "${previewTarget.clipDurationSeconds}s clip"
                )
            },
            confirmButton = {
                TextButton(onClick = { previewScene = null }) {
                    Text("Close", color = AmberGold)
                }
            }
        )
    }

    // Regenerate Scene With Prompt Edit Dialog
    val editTarget = editingScene
    if (editTarget != null) {
        var editedPrompt by remember(editTarget.id) { mutableStateOf(editTarget.visualPrompt) }
        AlertDialog(
            onDismissRequest = { editingScene = null },
            containerColor = StudioSurface,
            title = {
                Text("Regenerate Scene ${editTarget.sceneIndex + 1}")
            },
            text = {
                Column {
                    Text(
                        text = "Refine this clip's prompt while keeping the project's character & lighting bibles locked.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editedPrompt,
                        onValueChange = { editedPrompt = it.take(3800) },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { editingScene = null }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingScene = null
                        onRetryScene(editTarget, editedPrompt)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg)
                ) {
                    Text("Regenerate")
                }
            }
        )
    }
}

@Composable
private fun SceneClipCard(
    scene: SceneClip,
    guidedByPrevFrame: Boolean,
    isBusy: Boolean,
    isActive: Boolean,
    onPreview: () -> Unit,
    onRetry: () -> Unit,
    onRegenerate: () -> Unit
) {
    val status = SceneStatus.fromRaw(scene.status)
    val fileExists = scene.localVideoPath.isNotBlank() && File(scene.localVideoPath).exists()

    StudioCard(
        modifier = if (isActive) {
            Modifier.border(1.5.dp, AmberGold, RoundedCornerShape(20.dp))
        } else {
            Modifier
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioSurfaceHigh)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = String.format("#%02d", scene.sceneIndex + 1),
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberGold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = scene.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${scene.clipDurationSeconds}s clip · trim ${String.format("%.1f", scene.trimEndMs / 1000.0)}s · ${scene.transitionType}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            SceneStatusBadge(status)
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = scene.visualPrompt,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        if (scene.cameraMotion.isNotBlank() || scene.dialogueScript.isNotBlank() || guidedByPrevFrame || scene.lastFramePath.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            if (scene.cameraMotion.isNotBlank()) {
                Text(
                    text = "CAM · ${scene.cameraMotion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (scene.dialogueScript.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                val voicePrefix = if (scene.voiceProfile.isNotBlank()) "[${scene.voiceProfile}] " else ""
                Text(
                    text = "$voicePrefix\"${scene.dialogueScript}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (guidedByPrevFrame || scene.lastFramePath.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                val linkNote = buildString {
                    if (guidedByPrevFrame) append("Continuity frame from #${String.format("%02d", scene.sceneIndex)}")
                    if (guidedByPrevFrame && scene.lastFramePath.isNotBlank()) append(" · ")
                    if (scene.lastFramePath.isNotBlank()) append("Last frame saved")
                }
                Text(
                    text = linkNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldReady
                )
            }
        }

        if (scene.operationName.isNotBlank() && status != SceneStatus.COMPLETED) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Saved job ID: ${scene.operationName.take(36)}… (Render Missing will resume it)",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )
        }

        if (scene.errorMessage.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = CoralMuted,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = CoralAlert,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = scene.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralAlert
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (fileExists) {
                Button(
                    onClick = onPreview,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyanMuted, contentColor = ElectricCyan),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Preview")
                }
            }
            if (status == SceneStatus.FAILED || !fileExists) {
                OutlinedButton(
                    onClick = onRetry,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry")
                }
            }
            OutlinedButton(
                onClick = onRegenerate,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Regen", maxLines = 1)
            }
        }
    }
}

@Composable
fun ProjectStatusBadge(status: ProjectStatus) {
    val (bg, fg, label) = when (status) {
        ProjectStatus.COMPLETED -> Triple(EmeraldMuted, EmeraldReady, "READY")
        ProjectStatus.GENERATING, ProjectStatus.PLANNING, ProjectStatus.STITCHING ->
            Triple(ElectricCyanMuted, ElectricCyan, status.name)
        ProjectStatus.FAILED, ProjectStatus.PARTIAL_FAILED ->
            Triple(CoralMuted, CoralAlert, if (status == ProjectStatus.PARTIAL_FAILED) "PARTIAL" else "FAILED")
        ProjectStatus.DRAFT -> Triple(StudioSurfaceHigh, MaterialTheme.colorScheme.onSurfaceVariant, "DRAFT")
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

@Composable
private fun SceneStatusBadge(status: SceneStatus) {
    val (bg, fg, label) = when (status) {
        SceneStatus.COMPLETED -> Triple(EmeraldMuted, EmeraldReady, "COMPLETED")
        SceneStatus.GENERATING -> Triple(ElectricCyanMuted, ElectricCyan, "GENERATING")
        SceneStatus.DOWNLOADING -> Triple(ElectricCyanMuted, ElectricCyan, "PROCESSING")
        SceneStatus.QUEUED -> Triple(StudioSurfaceHigh, ElectricCyan, "WAITING")
        SceneStatus.FAILED -> Triple(CoralMuted, CoralAlert, "FAILED")
        SceneStatus.PLANNED -> Triple(StudioSurfaceHigh, MaterialTheme.colorScheme.onSurfaceVariant, "WAITING")
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        if (status == SceneStatus.COMPLETED) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}
