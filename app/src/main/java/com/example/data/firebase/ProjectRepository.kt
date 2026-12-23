package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.PlannedSceneDraft
import com.example.data.model.ProjectStatus
import com.example.data.model.SceneClip
import com.example.data.model.SceneStatus
import com.example.data.model.VideoProject
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ProjectRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your projects.")

    private fun projectsCollection(uid: String) =
        db.collection("users").document(uid).collection("projects")

    private fun scenesCollection(uid: String, projectId: String) =
        projectsCollection(uid).document(projectId).collection("scenes")

    fun observeProjects(): Flow<List<VideoProject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            projectsCollection(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScenes(projectId: String): Flow<List<SceneClip>> = flow {
        val uid = requireUserId()
        require(projectId.isNotBlank()) { "Project ID cannot be blank" }
        val path = "users/$uid/projects/$projectId/scenes"
        emitAll(
            scenesCollection(uid, projectId)
                .orderBy("sceneIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SceneClip::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProjectWithScenes(
        title: String,
        prompt: String,
        storyArcSummary: String,
        targetDurationSeconds: Int,
        aspectRatio: String,
        resolution: String,
        videoStyle: String,
        audioEnabled: Boolean,
        dialogueEnabled: Boolean,
        musicEnabled: Boolean,
        sfxEnabled: Boolean,
        musicStyle: String,
        voiceSetting: String,
        veoModel: String,
        characterBible: String,
        characterProfilesSummary: String,
        sceneContinuityBible: String,
        referenceCount: Int,
        characterRefCount: Int,
        scenes: List<PlannedSceneDraft>
    ): Result<String> {
        val projectId = "proj_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/projects/$projectId"
            val batch = db.batch()
            val projectRef = projectsCollection(uid).document(projectId)

            val projectPayload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Untitled Film" }.take(120),
                "prompt" to prompt.trim().take(4000),
                "storyArcSummary" to storyArcSummary.trim().take(2000),
                "targetDurationSeconds" to targetDurationSeconds,
                "aspectRatio" to aspectRatio,
                "resolution" to resolution,
                "videoStyle" to videoStyle,
                "audioEnabled" to audioEnabled,
                "dialogueEnabled" to dialogueEnabled,
                "musicEnabled" to musicEnabled,
                "sfxEnabled" to sfxEnabled,
                "musicStyle" to musicStyle.trim().take(80),
                "voiceSetting" to voiceSetting.trim().take(200),
                "veoModel" to veoModel.trim().take(100),
                "characterBible" to characterBible.trim().take(6000),
                "characterProfilesSummary" to characterProfilesSummary.trim().take(4000),
                "sceneContinuityBible" to sceneContinuityBible.trim().take(4000),
                "status" to ProjectStatus.GENERATING.name,
                "sceneCount" to scenes.size,
                "completedSceneCount" to 0,
                "referenceCount" to referenceCount.coerceIn(0, 10),
                "characterRefCount" to characterRefCount.coerceIn(0, 10),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(projectRef, projectPayload)

            scenes.forEach { scene ->
                val sceneId = "scene_${scene.sceneIndex}"
                val sceneRef = scenesCollection(uid, projectId).document(sceneId)
                val scenePayload = mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "sceneIndex" to scene.sceneIndex,
                    "title" to scene.title.trim().ifBlank { "Scene ${scene.sceneIndex + 1}" }.take(160),
                    "visualPrompt" to scene.visualPrompt.trim().take(4000),
                    "cameraMotion" to scene.cameraMotion.trim().take(400),
                    "lightingNote" to scene.lightingNote.trim().take(400),
                    "dialogueScript" to scene.dialogueScript.trim().take(1000),
                    "voiceProfile" to scene.voiceProfile.trim().take(120),
                    "audioCue" to scene.audioCue.trim().take(600),
                    "clipDurationSeconds" to scene.clipDurationSeconds,
                    "trimEndMs" to scene.trimEndMs.coerceIn(500L, 10000L),
                    "transitionType" to scene.transitionType.trim().take(60),
                    "status" to SceneStatus.PLANNED.name,
                    "attemptCount" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(sceneRef, scenePayload)
            }

            batch.commit().await()
            Result.success(projectId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectStatus(
        projectId: String,
        status: ProjectStatus,
        completedSceneCount: Int? = null,
        exportedVideoPath: String? = null,
        exportedDurationMs: Long? = null,
        exportedWidth: Long? = null,
        exportedHeight: Long? = null,
        sourceResolution: String? = null,
        exportedResolutionLabel: String? = null,
        errorMessage: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/projects/$projectId"
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (completedSceneCount != null) updates["completedSceneCount"] = completedSceneCount.coerceIn(0, 40)
            if (exportedVideoPath != null) updates["exportedVideoPath"] = exportedVideoPath.take(512)
            if (exportedDurationMs != null) updates["exportedDurationMs"] = exportedDurationMs.coerceIn(0L, 200000L)
            if (exportedWidth != null) updates["exportedWidth"] = exportedWidth.coerceIn(0L, 8000L)
            if (exportedHeight != null) updates["exportedHeight"] = exportedHeight.coerceIn(0L, 8000L)
            if (sourceResolution != null) updates["sourceResolution"] = sourceResolution.take(100)
            if (exportedResolutionLabel != null) updates["exportedResolutionLabel"] = exportedResolutionLabel.take(140)
            if (errorMessage != null) updates["errorMessage"] = errorMessage.take(1000)
            projectsCollection(uid).document(projectId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectModel(projectId: String, modelId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/projects/$projectId"
            projectsCollection(uid).document(projectId).update(
                mapOf(
                    "veoModel" to modelId.trim().take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateScene(
        projectId: String,
        sceneId: String,
        status: SceneStatus? = null,
        visualPrompt: String? = null,
        operationName: String? = null,
        localVideoPath: String? = null,
        lastFramePath: String? = null,
        actualDurationMs: Long? = null,
        attemptCount: Int? = null,
        errorMessage: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/projects/$projectId/scenes/$sceneId"
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status != null) updates["status"] = status.name
            if (visualPrompt != null) updates["visualPrompt"] = visualPrompt.trim().take(4000)
            if (operationName != null) updates["operationName"] = operationName.take(512)
            if (localVideoPath != null) updates["localVideoPath"] = localVideoPath.take(512)
            if (lastFramePath != null) updates["lastFramePath"] = lastFramePath.take(512)
            if (actualDurationMs != null) updates["actualDurationMs"] = actualDurationMs.coerceIn(0L, 20000L)
            if (attemptCount != null) updates["attemptCount"] = attemptCount.coerceIn(0, 50)
            if (errorMessage != null) updates["errorMessage"] = errorMessage.take(1000)
            scenesCollection(uid, projectId).document(sceneId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/projects/$projectId"
            val scenesSnapshot = scenesCollection(uid, projectId).get().await()
            val batch = db.batch()
            scenesSnapshot.documents.forEach { batch.delete(it.reference) }
            batch.delete(projectsCollection(uid).document(projectId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
