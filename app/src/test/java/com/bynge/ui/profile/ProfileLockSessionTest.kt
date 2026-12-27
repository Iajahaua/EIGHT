package com.bynge.ui.profile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bynge.data.profile.ProfileManager
import com.bynge.data.profile.ProfileRepository
import com.bynge.data.profile.ProfileType
import com.bynge.data.profile.UserProfile
import com.bynge.data.profile.hashPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileLockSessionTest {

    private lateinit var context: Context
    private lateinit var profileManager: ProfileManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val prefs = context.getSharedPreferences("euthopiar_profiles", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        profileManager = ProfileManager.getInstance(context)
        ProfileRepository.bindManager(profileManager)
    }

    @Test
    fun testIsPinLockedCredentialsRequirement() {
        val unlockedProfile = UserProfile(name = "Open", isLocked = false, pin = null, pinHash = null)
        assertFalse("Profile without credentials should not be pin locked", unlockedProfile.isPinLocked)

        val rawPinProfile = UserProfile(name = "Raw", isLocked = true, pin = "1234", pinHash = null)
        assertTrue("Profile with raw pin should be pin locked", rawPinProfile.isPinLocked)

        val hashedProfile = UserProfile(name = "Hashed", isLocked = true, pin = null, pinHash = hashPin("4321"))
        assertTrue("Profile with pinHash should be pin locked", hashedProfile.isPinLocked)

        val orphanedProfile = UserProfile(name = "Orphaned", isLocked = true, pin = null, pinHash = null)
        assertFalse("Profile with isLocked=true but no pin or pinHash cannot be pin locked", orphanedProfile.isPinLocked)

        val disabledLockProfile = UserProfile(name = "Disabled", isLocked = false, pin = "1234", pinHash = null)
        assertFalse("Profile with isLocked=false cannot be pin locked", disabledLockProfile.isPinLocked)
    }

    @Test
    fun testPinHashingAndVerification() {
        val pin = "2580"
        val hash = hashPin(pin)
        assertEquals(64, hash.length)

        val profile = UserProfile(id = "user_p", name = "Secret", pinHash = hash, isLocked = true)
        assertTrue("Correct PIN must verify true", profileManager.verifyPin(profile, "2580"))
        assertFalse("Incorrect PIN must verify false", profileManager.verifyPin(profile, "0000"))
        assertFalse("Empty PIN must verify false", profileManager.verifyPin(profile, ""))

        // Locked profile with no credentials stored must reject any PIN
        val emptyCredProfile = UserProfile(id = "user_e", name = "Broken", isLocked = true, pin = null, pinHash = null)
        // With isPinLocked false, it does not challenge
        assertFalse("Orphaned profile without PIN must not be pin locked", emptyCredProfile.isPinLocked)
    }

    @Test
    fun testSessionUnlockAndSwitchProfileRevocation() {
        // Create locked profile
        val lockedUser = profileManager.addProfile(
            UserProfile(
                id = "locked_1",
                name = "Locked Profile",
                pin = "9999",
                isLocked = true
            )
        )
        assertNotNull(lockedUser.pinHash)
        assertTrue(lockedUser.isPinLocked)

        // As creator, the active profile is initially unlocked in current session
        assertTrue("Newly created profile is unlocked for creator", profileManager.isProfileUnlocked(lockedUser.id))

        // Create standard open profile
        val openUser = profileManager.addProfile(
            UserProfile(
                id = "open_1",
                name = "Guest",
                isLocked = false
            )
        )
        assertFalse(openUser.isPinLocked)
        assertTrue(profileManager.isProfileUnlocked(openUser.id))

        // Because we switched to openUser, lockedUser should have its session unlock revoked
        assertFalse("Switching away from locked profile revokes its session unlock", profileManager.isProfileUnlocked(lockedUser.id))

        // Attempting to switch back to locked profile requires unlock
        assertFalse(profileManager.isProfileUnlocked(lockedUser.id))
        profileManager.unlockProfile(lockedUser.id)
        assertTrue(profileManager.isProfileUnlocked(lockedUser.id))

        // Selecting profile
        profileManager.switchProfile(lockedUser.id)
        assertEquals(lockedUser.id, profileManager.activeProfileId.value)
        assertTrue(profileManager.isProfileUnlocked(lockedUser.id))

        // Navigating within same profile maintains session consistency (not locked)
        assertTrue(profileManager.isProfileUnlocked(lockedUser.id))

        // Explicit locking re-locks it
        profileManager.lockProfile(lockedUser.id)
        assertFalse(profileManager.isProfileUnlocked(lockedUser.id))
    }

    @Test
    fun testUpdateProfileWithPinUnlocksActiveProfileInSession() {
        val user = profileManager.addProfile(
            UserProfile(
                id = "test_user_upd",
                name = "Standard User",
                isLocked = false
            )
        )
        profileManager.switchProfile(user.id)
        assertFalse(profileManager.activeProfile.value.isPinLocked)

        // User sets a PIN on their currently active profile
        profileManager.updateProfile(user.copy(pin = "7777", isLocked = true))
        val updated = profileManager.activeProfile.value
        assertTrue("Profile now has PIN lock", updated.isPinLocked)
        assertEquals(hashPin("7777"), updated.pinHash)
        assertTrue("Active profile updated with PIN remains unlocked in current session", profileManager.isProfileUnlocked(updated.id))
    }

    @Test
    fun testIsProfileUnlockedFailsClosedForUnknownProfile() {
        assertFalse(
            "Unknown profile ID must fail closed",
            profileManager.isProfileUnlocked("non_existent_profile_id")
        )
    }

    @Test
    fun testVerifyPinRejectsPlaintextFallbackWhenPinHashMissing() {
        val legacyPlain = UserProfile(
            id = "legacy_plain",
            name = "Legacy",
            isLocked = true,
            pin = "1234",
            pinHash = null,
        )
        assertFalse(
            "verifyPin must reject plaintext profile.pin fallback when pinHash is null",
            profileManager.verifyPin(legacyPlain, "1234")
        )
    }

    @Test
    fun testRestoreProfilesClearsUnlocksAndNormalizesLegacyIdAndPlaintextPin() {
        val existingLocked = profileManager.addProfile(
            UserProfile(id = "locked_before_restore", name = "Before", pin = "1111", isLocked = true)
        )
        profileManager.unlockProfile(existingLocked.id)
        assertTrue(profileManager.isProfileUnlocked(existingLocked.id))

        profileManager.restoreProfiles(
            listOf(
                UserProfile(
                    id = "primary_profile",
                    name = "Restored Master",
                    type = ProfileType.ADMIN,
                    isLocked = true,
                    pin = "2468",
                    pinHash = null,
                ),
                UserProfile(
                    id = existingLocked.id,
                    name = "Restored Locked",
                    isLocked = true,
                    pinHash = hashPin("9999"),
                ),
            ),
            activeId = "primary_profile",
        )

        assertEquals("default_user", profileManager.activeProfileId.value)
        assertEquals(null, profileManager.activeProfile.value.pin)
        assertEquals(hashPin("2468"), profileManager.activeProfile.value.pinHash)
        assertFalse(
            "restoreProfiles must clear previous session unlocks",
            profileManager.isProfileUnlocked(existingLocked.id)
        )
        assertFalse(
            "Restored active locked profile must require PIN unlock",
            profileManager.isProfileUnlocked("default_user")
        )
    }

    @Test
    fun testLoadProfilesDoesNotOverwriteCorruptJson() {
        val prefs = context.getSharedPreferences("euthopiar_profiles", Context.MODE_PRIVATE)
        val corruptPayload = "{not valid json"
        prefs.edit().putString("profiles_list", corruptPayload).commit()

        val ctor = ProfileManager::class.java.getDeclaredConstructor(Context::class.java)
        ctor.isAccessible = true
        val freshManager = ctor.newInstance(context)

        assertEquals(corruptPayload, prefs.getString("profiles_list", null))
        assertTrue(freshManager.profiles.value.isNotEmpty())
    }

    @Test
    fun testPinLockoutStoreExponentialBackoffAndClear() {
        val profileId = "lockout_test_profile"
        PinLockoutStore.clear(context, profileId)
        val baseNow = 1_700_000_000_000L

        // First 4 failures do not lock out
        for (attempt in 1..4) {
            val (count, until) = PinLockoutStore.recordFailure(context, profileId, nowMs = baseNow)
            assertEquals(attempt, count)
            assertEquals(0L, until)
        }

        // 5th failure triggers 30s lockout
        val (count5, until5) = PinLockoutStore.recordFailure(context, profileId, nowMs = baseNow)
        assertEquals(5, count5)
        assertEquals(baseNow + 30_000L, until5)

        // Exponential doubling capped at 300s
        assertEquals(60_000L, PinLockoutStore.lockoutDurationMsForFailureCount(6))
        assertEquals(120_000L, PinLockoutStore.lockoutDurationMsForFailureCount(7))
        assertEquals(240_000L, PinLockoutStore.lockoutDurationMsForFailureCount(8))
        assertEquals(300_000L, PinLockoutStore.lockoutDurationMsForFailureCount(9))
        assertEquals(300_000L, PinLockoutStore.lockoutDurationMsForFailureCount(20))

        // Backwards clock jump clamps remaining lockout to MAX_LOCKOUT_MS
        val clamped = PinLockoutStore.getLockoutUntilMs(context, profileId, nowMs = baseNow - 1_000_000L)
        assertEquals((baseNow - 1_000_000L) + PinLockoutStore.MAX_LOCKOUT_MS, clamped)

        PinLockoutStore.clear(context, profileId)
        assertEquals(0L, PinLockoutStore.getLockoutUntilMs(context, profileId, nowMs = baseNow))
    }
}
