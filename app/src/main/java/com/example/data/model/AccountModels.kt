package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val DEFAULT_STARTER_CREDITS = 100L
const val ADMIN_OWNER_EMAIL = "mshazi5566@gmail.com"
const val CREDITS_POLICY_DOC_ID = "credits_policy"

enum class CreditTxType {
    STARTER_GRANT,
    VIDEO_CHARGE,
    UNLIMITED_RUN,
    OWNER_BONUS,
    REFUND;

    companion object {
        fun fromRaw(raw: String): CreditTxType =
            entries.firstOrNull { it.name == raw } ?: VIDEO_CHARGE
    }
}

enum class FreeGenerationStatus(val label: String) {
    FREE_TIER_ACTIVE("Free Credits Active"),
    UNLIMITED_ACTIVE("Unlimited Credits Mode"),
    BUDGET_LIMIT_REACHED("Owner Budget Limit Reached"),
    EMERGENCY_SHUTDOWN("Generation Paused by Admin"),
    INSUFFICIENT_CREDITS("Insufficient Credits")
}

object CreditPricing {
    /**
     * Transparent credit cost per full video export.
     * Gemini story planning (Firebase AI Logic) is always FREE (0 credits).
     */
    fun costForDuration(targetDurationSeconds: Int): Long = when (targetDurationSeconds) {
        10 -> 10L
        30 -> 25L
        60 -> 50L
        90 -> 75L
        120 -> 100L
        else -> 50L
    }

    /**
     * Estimated backend API spend in USD (used for owner spending limit monitoring).
     * Rough planning estimate based on number of Veo 3.1 clips generated.
     */
    fun estimatedUsdForDuration(targetDurationSeconds: Int): Double = when (targetDurationSeconds) {
        10 -> 0.40
        30 -> 1.20
        60 -> 2.40
        90 -> 3.60
        120 -> 4.80
        else -> 2.40
    }

    val allTiers: List<Triple<String, Long, String>> = listOf(
        Triple("Gemini Story & Script", 0L, "Free"),
        Triple("10s Preview Video", 10L, "10 credits"),
        Triple("30s Short Video", 25L, "25 credits"),
        Triple("60s (1 min) Film", 50L, "50 credits"),
        Triple("90s (1m 30s) Film", 75L, "75 credits"),
        Triple("120s (2 min) Film", 100L, "100 credits")
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val role: String = "user",
    val credits: Long = DEFAULT_STARTER_CREDITS,
    val lifetimeGrantedCredits: Long = DEFAULT_STARTER_CREDITS,
    val totalCreditsSpent: Long = 0L,
    val completedVideosCount: Long = 0L,
    val downloadCount: Long = 0L,
    val unlimitedEligible: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastSignInAt: Timestamp? = null
) {
    val isAdminRole: Boolean
        get() = role == "admin" || email.equals(ADMIN_OWNER_EMAIL, ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class CreditsPolicy(
    @DocumentId val id: String = CREDITS_POLICY_DOC_ID,
    val unlimitedCreditsMode: Boolean = false,
    val unlimitedAppliesToAll: Boolean = true,
    val starterCredits: Long = DEFAULT_STARTER_CREDITS,
    val freeTierEnabled: Boolean = true,
    val emergencyShutdown: Boolean = false,
    val spendingLimitUsd: Double = 50.0,
    val estimatedSpendUsd: Double = 0.0,
    val totalOwnerFundedRuns: Long = 0L,
    val totalCreditsGrantedByAdmin: Long = 0L,
    val updatedByEmail: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isBudgetExceeded: Boolean
        get() = spendingLimitUsd > 0.0 && estimatedSpendUsd >= spendingLimitUsd

    fun isUnlimitedFor(profile: UserProfile?): Boolean {
        if (emergencyShutdown || isBudgetExceeded) return false
        if (profile?.isAdminRole == true || profile?.unlimitedEligible == true) return true
        return unlimitedCreditsMode && unlimitedAppliesToAll
    }

    fun statusFor(profile: UserProfile?, requiredCredits: Long = 50L): FreeGenerationStatus = when {
        emergencyShutdown -> FreeGenerationStatus.EMERGENCY_SHUTDOWN
        isBudgetExceeded -> FreeGenerationStatus.BUDGET_LIMIT_REACHED
        isUnlimitedFor(profile) -> FreeGenerationStatus.UNLIMITED_ACTIVE
        !freeTierEnabled && (profile?.credits ?: 0L) < requiredCredits -> FreeGenerationStatus.INSUFFICIENT_CREDITS
        (profile?.credits ?: 0L) >= requiredCredits -> FreeGenerationStatus.FREE_TIER_ACTIVE
        else -> FreeGenerationStatus.INSUFFICIENT_CREDITS
    }
}

@Keep
@IgnoreExtraProperties
data class CreditTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = CreditTxType.VIDEO_CHARGE.name,
    val amount: Long = 0L,
    val balanceAfter: Long = 0L,
    val description: String = "",
    val projectId: String = "",
    val durationSeconds: Long = 0L,
    val estimatedCostUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DownloadRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val resolutionLabel: String = "",
    val durationMs: Long = 0L,
    @ServerTimestamp val savedAt: Timestamp? = null
)
