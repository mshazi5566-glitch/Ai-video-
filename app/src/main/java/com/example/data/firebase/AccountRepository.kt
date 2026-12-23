package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.ADMIN_OWNER_EMAIL
import com.example.data.model.CREDITS_POLICY_DOC_ID
import com.example.data.model.CreditPricing
import com.example.data.model.CreditTransaction
import com.example.data.model.CreditTxType
import com.example.data.model.CreditsPolicy
import com.example.data.model.DEFAULT_STARTER_CREDITS
import com.example.data.model.DownloadRecord
import com.example.data.model.UserProfile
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

sealed interface ChargeOutcome {
    data class Charged(val creditsDeducted: Long, val balanceAfter: Long) : ChargeOutcome
    data class UnlimitedRun(val balanceAfter: Long) : ChargeOutcome
}

class AccountRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun policyDoc() = db.collection("config").document(CREDITS_POLICY_DOC_ID)
    private fun txCollection(uid: String) = userDoc(uid).collection("credit_transactions")
    private fun downloadsCollection(uid: String) = userDoc(uid).collection("downloads")

    fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(ADMIN_OWNER_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    /**
     * Ensures the signed-in Google user has a Firestore profile initialized with the
     * policy's starter free credits (default 100). If the profile exists, refreshes
     * Google display name / photo / lastSignInAt without touching credit balances.
     */
    suspend fun ensureUserProfile(): Result<UserProfile> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in."))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val policySnap = try {
                policyDoc().get().await()
            } catch (_: Exception) {
                null
            }
            val starterGrant = (policySnap?.get("starterCredits") as? Number)?.toLong()
                ?: DEFAULT_STARTER_CREDITS

            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val role = if (isCurrentUserAdmin()) "admin" else "user"
                val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")
                    ?: "Creator").take(120)
                val email = (user.email ?: "").take(200)
                val photoUrl = (user.photoUrl?.toString() ?: "").take(500)

                val payload = mapOf(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "role" to role,
                    "credits" to starterGrant,
                    "lifetimeGrantedCredits" to starterGrant,
                    "totalCreditsSpent" to 0L,
                    "completedVideosCount" to 0L,
                    "downloadCount" to 0L,
                    "unlimitedEligible" to isCurrentUserAdmin(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastSignInAt" to FieldValue.serverTimestamp()
                )
                userDoc(uid).set(payload).await()
                val created = userDoc(uid).get().await()
                    .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(
                        id = uid,
                        userId = uid,
                        email = email,
                        displayName = displayName,
                        photoUrl = photoUrl,
                        role = role,
                        credits = starterGrant,
                        lifetimeGrantedCredits = starterGrant,
                        unlimitedEligible = isCurrentUserAdmin()
                    )
                Result.success(created)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastSignInAt" to FieldValue.serverTimestamp()
                )
                user.displayName?.takeIf { it.isNotBlank() }?.let { updates["displayName"] = it.take(120) }
                user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.let { updates["photoUrl"] = it.take(500) }
                userDoc(uid).update(updates).await()
                val alreadyUnlimited = snap.getBoolean("unlimitedEligible") == true
                if (isCurrentUserAdmin() && !alreadyUnlimited) {
                    userDoc(uid).update(
                        mapOf(
                            "unlimitedEligible" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                val existing = snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = uid, userId = uid)
                val finalProfile = if (isCurrentUserAdmin()) {
                    existing.copy(unlimitedEligible = true, role = "admin")
                } else existing
                Result.success(finalProfile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (fsErr != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCreditsPolicy(): Flow<CreditsPolicy> = flow {
        requireUserId()
        val path = "config/$CREDITS_POLICY_DOC_ID"
        emitAll(
            policyDoc()
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) CreditsPolicy()
                    else snap.toObject(
                        CreditsPolicy::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: CreditsPolicy()
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (fsErr != null) {
                        handleFirestoreError(fsErr, OperationType.GET, path)
                    }
                    emit(CreditsPolicy())
                }
        )
    }

    fun observeCreditTransactions(): Flow<List<CreditTransaction>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/credit_transactions"
        emitAll(
            txCollection(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CreditTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    fun observeDownloads(): Flow<List<DownloadRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/downloads"
        emitAll(
            downloadsCollection(uid)
                .orderBy("savedAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        DownloadRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    /**
     * Atomically verifies policy (emergency shutdown, budget cap, unlimited mode) and
     * deducts exact video credit cost only when Veo generation actually starts.
     */
    suspend fun chargeForVideoGeneration(
        projectId: String,
        projectTitle: String,
        durationSeconds: Int
    ): Result<ChargeOutcome> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Please sign in with Google first."))
        val path = "users/$uid"
        val cost = CreditPricing.costForDuration(durationSeconds)
        val estimatedUsd = CreditPricing.estimatedUsdForDuration(durationSeconds)

        return try {
            val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val outcome = db.runTransaction { transaction ->
                val policySnap = transaction.get(policyDoc())
                val policy = if (policySnap.exists()) {
                    policySnap.toObject(CreditsPolicy::class.java) ?: CreditsPolicy()
                } else {
                    CreditsPolicy()
                }
                val profileSnap = transaction.get(userDoc(uid))
                val profile = profileSnap.toObject(UserProfile::class.java)
                    ?: throw IllegalStateException("User profile not initialized yet.")

                if (policy.emergencyShutdown) {
                    throw IllegalStateException("Video generation is temporarily paused by the administrator.")
                }
                if (policy.isBudgetExceeded) {
                    throw IllegalStateException("Owner-funded API budget limit has been reached. Please contact the administrator.")
                }

                val isUnlimited = policy.isUnlimitedFor(profile)
                val txRef = txCollection(uid).document(txId)

                if (isUnlimited) {
                    transaction.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "type" to CreditTxType.UNLIMITED_RUN.name,
                            "amount" to 0L,
                            "balanceAfter" to profile.credits,
                            "description" to "Unlimited run: ${projectTitle.take(60)} (${durationSeconds}s)",
                            "projectId" to projectId.take(128),
                            "durationSeconds" to durationSeconds.toLong(),
                            "estimatedCostUsd" to estimatedUsd,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    ChargeOutcome.UnlimitedRun(profile.credits)
                } else {
                    if (profile.credits < cost) {
                        throw IllegalStateException(
                            "Not enough free credits. Need $cost credits for a ${durationSeconds}s video, you have ${profile.credits}."
                        )
                    }
                    val newBalance = profile.credits - cost
                    val newSpent = profile.totalCreditsSpent + cost
                    transaction.update(
                        userDoc(uid),
                        mapOf(
                            "credits" to newBalance,
                            "totalCreditsSpent" to newSpent,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    transaction.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "type" to CreditTxType.VIDEO_CHARGE.name,
                            "amount" to -cost,
                            "balanceAfter" to newBalance,
                            "description" to "Generated: ${projectTitle.take(60)} (${durationSeconds}s)",
                            "projectId" to projectId.take(128),
                            "durationSeconds" to durationSeconds.toLong(),
                            "estimatedCostUsd" to estimatedUsd,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    ChargeOutcome.Charged(cost, newBalance)
                }
            }.await()
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementCompletedVideosCount(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(userDoc(uid))
                if (snap.exists()) {
                    val cur = (snap.get("completedVideosCount") as? Number)?.toLong() ?: 0L
                    tx.update(
                        userDoc(uid),
                        mapOf(
                            "completedVideosCount" to (cur + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordDownload(
        projectId: String,
        projectTitle: String,
        resolutionLabel: String,
        durationMs: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val dlId = "dl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(userDoc(uid))
                if (snap.exists()) {
                    val cur = (snap.get("downloadCount") as? Number)?.toLong() ?: 0L
                    tx.update(
                        userDoc(uid),
                        mapOf(
                            "downloadCount" to (cur + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.set(
                    downloadsCollection(uid).document(dlId),
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId.take(128),
                        "projectTitle" to projectTitle.trim().ifBlank { "Untitled Film" }.take(120),
                        "resolutionLabel" to resolutionLabel.take(140),
                        "durationMs" to durationMs.coerceIn(0L, 200000L),
                        "savedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Admin-Only Operations (enforced by Firestore Security Rules) ---

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> = flow {
        if (!isCurrentUserAdmin()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    fun observeGlobalTransactionsAdmin(): Flow<List<CreditTransaction>> = flow {
        if (!isCurrentUserAdmin()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collectionGroup("credit_transactions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CreditTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun updateCreditsPolicy(policy: CreditsPolicy): Result<Unit> {
        if (!isCurrentUserAdmin()) {
            return Result.failure(SecurityException("Only the verified administrator can change credit settings."))
        }
        val path = "config/$CREDITS_POLICY_DOC_ID"
        return try {
            val payload = mapOf(
                "unlimitedCreditsMode" to policy.unlimitedCreditsMode,
                "unlimitedAppliesToAll" to policy.unlimitedAppliesToAll,
                "starterCredits" to policy.starterCredits.coerceIn(0L, 10000L),
                "freeTierEnabled" to policy.freeTierEnabled,
                "emergencyShutdown" to policy.emergencyShutdown,
                "spendingLimitUsd" to policy.spendingLimitUsd.coerceIn(0.0, 100000.0),
                "estimatedSpendUsd" to policy.estimatedSpendUsd.coerceIn(0.0, 1000000.0),
                "totalOwnerFundedRuns" to policy.totalOwnerFundedRuns.coerceAtLeast(0L),
                "totalCreditsGrantedByAdmin" to policy.totalCreditsGrantedByAdmin.coerceAtLeast(0L),
                "updatedByEmail" to (auth.currentUser?.email ?: ADMIN_OWNER_EMAIL).take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            policyDoc().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun grantBonusCredits(targetUid: String, amount: Long, note: String): Result<Unit> {
        if (!isCurrentUserAdmin()) {
            return Result.failure(SecurityException("Only the verified administrator can grant credits."))
        }
        val cleanAmount = amount.coerceIn(1L, 50000L)
        val path = "users/$targetUid"
        return try {
            val txId = "bonus_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            db.runTransaction { tx ->
                val snap = tx.get(userDoc(targetUid))
                val profile = snap.toObject(UserProfile::class.java)
                    ?: throw IllegalArgumentException("User profile not found.")
                val newCredits = (profile.credits + cleanAmount).coerceAtMost(1_000_000L)
                val newGranted = (profile.lifetimeGrantedCredits + cleanAmount).coerceAtMost(1_000_000L)
                tx.update(
                    userDoc(targetUid),
                    mapOf(
                        "credits" to newCredits,
                        "lifetimeGrantedCredits" to newGranted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    txCollection(targetUid).document(txId),
                    mapOf(
                        "userId" to targetUid,
                        "type" to CreditTxType.OWNER_BONUS.name,
                        "amount" to cleanAmount,
                        "balanceAfter" to newCredits,
                        "description" to note.trim().ifBlank { "Owner-funded bonus credits" }.take(240),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setUserUnlimitedEligible(targetUid: String, eligible: Boolean): Result<Unit> {
        if (!isCurrentUserAdmin()) {
            return Result.failure(SecurityException("Only the verified administrator can change eligibility."))
        }
        val path = "users/$targetUid"
        return try {
            userDoc(targetUid).update(
                mapOf(
                    "unlimitedEligible" to eligible,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
