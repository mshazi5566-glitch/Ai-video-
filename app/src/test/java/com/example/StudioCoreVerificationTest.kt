package com.example

import com.example.data.ai.VeoVideoService
import com.example.data.model.ADMIN_OWNER_EMAIL
import com.example.data.model.CharacterProfile
import com.example.data.model.CreditPricing
import com.example.data.model.CreditsPolicy
import com.example.data.model.DurationPlanner
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.CreatorFormState
import com.example.ui.viewmodel.StudioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioCoreVerificationTest {

    @Test
    fun `duration planner hits exact 60s and 90s totals in 8s-locked mode`() {
        val slots60 = DurationPlanner.planSlots(targetDurationSeconds = 60, requiresEightSecondClips = true)
        assertTrue(slots60.all { it.clipDurationSeconds == 8 })
        assertEquals(60_000L, slots60.sumOf { it.trimEndMs })

        val slots90 = DurationPlanner.planSlots(targetDurationSeconds = 90, requiresEightSecondClips = true)
        assertTrue(slots90.all { it.clipDurationSeconds == 8 })
        assertEquals(90_000L, slots90.sumOf { it.trimEndMs })
    }

    @Test
    fun `duration planner hits exact 60s and 90s totals in flexible mode`() {
        val slots60 = DurationPlanner.planSlots(targetDurationSeconds = 60, requiresEightSecondClips = false)
        assertEquals(60_000L, slots60.sumOf { it.trimEndMs })

        val slots90 = DurationPlanner.planSlots(targetDurationSeconds = 90, requiresEightSecondClips = false)
        assertEquals(90_000L, slots90.sumOf { it.trimEndMs })
    }

    @Test
    fun `credits policy grants unlimited to verified owner and honors safety caps`() {
        val owner = UserProfile(
            userId = "owner_1",
            email = ADMIN_OWNER_EMAIL,
            role = "admin",
            credits = 0L
        )
        val regular = UserProfile(
            userId = "user_1",
            email = "creator@example.com",
            role = "user",
            credits = 100L,
            unlimitedEligible = false
        )

        val defaultPolicy = CreditsPolicy(
            unlimitedCreditsMode = false,
            emergencyShutdown = false,
            spendingLimitUsd = 50.0,
            estimatedSpendUsd = 0.0
        )
        assertTrue(defaultPolicy.isUnlimitedFor(owner))
        assertFalse(defaultPolicy.isUnlimitedFor(regular))

        val shutdownPolicy = defaultPolicy.copy(emergencyShutdown = true)
        assertFalse(shutdownPolicy.isUnlimitedFor(owner))

        val overBudgetPolicy = defaultPolicy.copy(estimatedSpendUsd = 50.0)
        assertFalse(overBudgetPolicy.isUnlimitedFor(owner))

        val eligibleUser = regular.copy(unlimitedEligible = true)
        assertTrue(defaultPolicy.isUnlimitedFor(eligibleUser))
    }

    @Test
    fun `credit pricing matches documented tiers`() {
        assertEquals(10L, CreditPricing.costForDuration(10))
        assertEquals(25L, CreditPricing.costForDuration(30))
        assertEquals(50L, CreditPricing.costForDuration(60))
        assertEquals(75L, CreditPricing.costForDuration(90))
        assertEquals(100L, CreditPricing.costForDuration(120))
    }

    @Test
    fun `character manager accepts zero to twenty optional profiles`() {
        val emptyForm = CreatorFormState(prompt = "A calm sunrise over the ocean.")
        assertEquals(0, emptyForm.characterProfiles.size)
        assertTrue(emptyForm.prompt.isNotBlank())

        val twentyProfiles = (1..StudioViewModel.MAX_CHARACTER_PROFILES).map { idx ->
            CharacterProfile(id = "c_$idx", name = "Character $idx", visualTraits = "", voiceProfile = "Natural")
        }
        val fullForm = emptyForm.copy(characterProfiles = twentyProfiles)
        assertEquals(20, fullForm.characterProfiles.size)
        assertTrue(fullForm.allVeoReferences.isEmpty()) // optional photos
    }

    @Test
    fun `veo service reports unconfigured honestly when secret is placeholder`() {
        val svc = VeoVideoService()
        val key = try { BuildConfig.VEO_API_KEY.trim() } catch (_: Throwable) { "" }
        val expectedConfigured = key.isNotBlank() && key != "MY_VEO_API_KEY"
        assertEquals(expectedConfigured, svc.isConfigured())
    }
}
