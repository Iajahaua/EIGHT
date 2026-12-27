package com.bynge.data.profile

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import com.bynge.R
import com.bynge.ui.theme.PureWhite
import com.bynge.ui.theme.StarGold
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Profile role types available in Euthopiar.
 */
@Serializable
enum class ProfileType(val displayName: String, val description: String) {
    ADMIN("Master", "Full administrative access & settings"),
    STANDARD("Standard", "Personal watchlists & recommendations"),
    KIDS("Kids", "Curated family & age-filtered catalog"),
    GUEST("Guest", "Temporary session without history"),
}

/**
 * Avatar preset definition for 4-column 2-row avatar selector.
 */
data class ProfileAvatarPreset(
    val id: String,
    val label: String,
    val assetPath: String = "profiles/$id.webp",
    val drawableRes: Int = R.drawable.avatar_retro_cinephile,
)

const val DEFAULT_AVATAR_ID = "default1"

val defaultAvatarPresets = listOf(
    ProfileAvatarPreset("default1", "Default 1"),
    ProfileAvatarPreset("default2", "Default 2"),
    ProfileAvatarPreset("default3", "Default 3"),
    ProfileAvatarPreset("default4", "Default 4"),
    ProfileAvatarPreset("default5", "Default 5"),
    ProfileAvatarPreset("default6", "Default 6"),
    ProfileAvatarPreset("default7", "Default 7"),
    ProfileAvatarPreset("default8", "Default 8"),
)

private val VALID_DEFAULT_AVATAR_IDS = defaultAvatarPresets.map { it.id }.toSet()

/**
 * Normalizes a profile avatar ID onto the current `default1..default8` asset set.
 * Preserves custom user photos (`custom:`, `file://`, `content://`, `/`) and Creator Gift avatars (`gift:`).
 * Switches removed previous default presets (`avatar_1..avatar_8`, legacy names, blank/unknown) cleanly to `default1`.
 */
fun normalizeProfileAvatarId(rawId: String?): String {
    val trimmed = rawId?.trim().orEmpty()
    if (trimmed.isEmpty()) return DEFAULT_AVATAR_ID
    if (trimmed.startsWith("custom:") ||
        trimmed.startsWith("file://") ||
        trimmed.startsWith("content://") ||
        trimmed.startsWith("/")
    ) {
        return trimmed
    }
    val lower = trimmed.removeSuffix(".png").removeSuffix(".webp").lowercase()
    return if (lower in VALID_DEFAULT_AVATAR_IDS) lower else DEFAULT_AVATAR_ID
}

/**
 * Legacy avatar presets for backwards compatibility.
 */
enum class AvatarPreset(val id: String, val title: String, val drawableRes: Int) {
    NOIR("noir", "Noir Detective", R.drawable.avatar_noir),
    CYBER_PILOT("pilot", "Cyber Pilot", R.drawable.avatar_cyber_pilot),
    ANIME_HERO("anime", "Anime Hero", R.drawable.avatar_anime_hero),
    DIRECTOR("director", "Film Director", R.drawable.avatar_classic_director),
    PHANTOM("phantom", "Masked Phantom", R.drawable.avatar_phantom_warrior),
    CINEPHILE("cinephile", "3D Cinephile", R.drawable.avatar_retro_cinephile);

    companion object {
        fun fromId(id: String?): AvatarPreset {
            return entries.firstOrNull { it.id == id } ?: NOIR
        }
    }
}

/**
 * Avatar glow color helper mapping avatar preset IDs to vibrant ambient colors.
 */
fun getAvatarGlowColor(avatarId: String): Color {
    return when (normalizeProfileAvatarId(avatarId)) {
        "default1" -> Color(0xFFE50914) // Crimson
        "default2" -> Color(0xFF00E5FF) // Cyan
        "default3" -> Color(0xFFFF9100) // Amber
        "default4" -> Color(0xFFE040FB) // Neon Purple
        "default5" -> Color(0xFF00E676) // Emerald Green
        "default6" -> Color(0xFFFFD700) // Gold
        "default7" -> Color(0xFF3D5AFE) // Electric Blue
        "default8" -> Color(0xFFFF4081) // Hot Pink
        else -> Color(0xFFD4AF37) // Custom or gifted avatar ambient gold
    }
}

/**
 * SHA-256 PIN hashing helper for secure PIN storage.
 */
fun hashPin(pin: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(pin.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/**
 * Constant-time SHA-256 PIN verification helper. Rejects blank or missing hashes.
 */
fun verifyPinHash(enteredPin: String, storedHash: String?): Boolean {
    val expected = storedHash?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
    if (expected.isEmpty()) return false
    val actual = hashPin(enteredPin)
    return java.security.MessageDigest.isEqual(
        actual.toByteArray(Charsets.UTF_8),
        expected.toByteArray(Charsets.UTF_8),
    )
}

internal fun normalizeProfileId(rawId: String): String {
    return if (rawId == "primary_profile") "default_user" else rawId
}

/**
 * Unified User Profile model for Euthopiar.
 */
@Serializable
data class UserProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ProfileType = ProfileType.STANDARD,
    val isLocked: Boolean = false,
    val pin: String? = null,
    val pinHash: String? = null,
    val avatarId: String = DEFAULT_AVATAR_ID,
    val avatarPresetId: String = DEFAULT_AVATAR_ID,
    val avatarColorIndex: Int = 0,
    val isKids: Boolean = false,
    val equippedCosmetics: Map<String, String> = emptyMap(),
) {
    val isKidsProfile: Boolean get() = isKids || type == ProfileType.KIDS
    val isPinLocked: Boolean get() = isLocked && (!pin.isNullOrBlank() || !pinHash.isNullOrBlank())

    val avatarPreset: ProfileAvatarPreset
        get() = defaultAvatarPresets.find { it.id == avatarId } ?: defaultAvatarPresets.first()

    val legacyAvatarPreset: AvatarPreset
        get() = AvatarPreset.fromId(avatarPresetId)

    fun getAvatarColor(): Color = getAvatarGlowColor(avatarId)

    val initials: String
        get() = name.trim().split(" ")
            .filter { it.isNotEmpty() }
            .take(2)
            .map { it.first().uppercase() }
            .joinToString("")
            .ifEmpty { "U" }
}

/**
 * Core ProfileManager managing profile state and persistence.
 */
class ProfileManager private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("euthopiar_profiles", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private fun notifyProfileSync() = Unit

    fun getPendingDeletedProfileIds(): Set<String> {
        return prefs.getStringSet(KEY_DELETED_PROFILE_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun clearPendingDeletedProfileIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        val updated = getPendingDeletedProfileIds() - ids
        prefs.edit().putStringSet(KEY_DELETED_PROFILE_IDS, updated).apply()
    }

    private fun addPendingDeletedProfileId(id: String) {
        if (id.isBlank() || id == "default_user") return
        val updatedDeleted = getPendingDeletedProfileIds() + id
        val updatedSynced = getSyncedProfileIds() - id
        prefs.edit()
            .putStringSet(KEY_DELETED_PROFILE_IDS, updatedDeleted)
            .putStringSet(KEY_SYNCED_PROFILE_IDS, updatedSynced)
            .apply()
    }

    private fun removePendingDeletedProfileId(id: String) {
        if (id.isBlank()) return
        val current = getPendingDeletedProfileIds()
        if (id in current) {
            prefs.edit().putStringSet(KEY_DELETED_PROFILE_IDS, current - id).apply()
        }
    }

    fun getSyncedProfileIds(): Set<String> {
        return prefs.getStringSet(KEY_SYNCED_PROFILE_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun markProfilesSynced(activeIds: Set<String>) {
        prefs.edit().putStringSet(KEY_SYNCED_PROFILE_IDS, activeIds.toSet()).apply()
    }

    private val _profiles = MutableStateFlow<List<UserProfile>>(emptyList())
    val profiles: StateFlow<List<UserProfile>> = _profiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(
        UserProfile(id = "default_user", name = "Primary", avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID, type = ProfileType.ADMIN)
    )
    val activeProfile: StateFlow<UserProfile> = _activeProfile.asStateFlow()

    private val _activeProfileId = MutableStateFlow("default_user")
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    private val _unlockedProfileIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedProfileIds: StateFlow<Set<String>> = _unlockedProfileIds.asStateFlow()

    fun isProfileUnlocked(profileId: String): Boolean {
        val normId = normalizeProfileId(profileId)
        val profile = _profiles.value.firstOrNull { it.id == normId } ?: return false
        if (!profile.isPinLocked) return true
        return _unlockedProfileIds.value.contains(normId)
    }

    fun unlockProfile(profileId: String) {
        val normId = normalizeProfileId(profileId)
        _unlockedProfileIds.value = _unlockedProfileIds.value + normId
    }

    fun lockProfile(profileId: String) {
        val normId = normalizeProfileId(profileId)
        _unlockedProfileIds.value = _unlockedProfileIds.value - normId
    }

    init {
        loadProfiles()
    }

    private fun normalizeProfile(prof: UserProfile): UserProfile {
        val normProfileId = normalizeProfileId(prof.id)
        val normAvatar = normalizeProfileAvatarId(prof.avatarId.ifBlank { prof.avatarPresetId })
        val rawPin = prof.pin?.takeIf { it.isNotBlank() }
        val migratedPinHash = when {
            !prof.isLocked -> null
            !prof.pinHash.isNullOrBlank() -> prof.pinHash
            rawPin != null -> hashPin(rawPin)
            else -> null
        }
        return prof.copy(
            id = normProfileId,
            avatarId = normAvatar,
            avatarPresetId = normAvatar,
            pin = null,
            pinHash = migratedPinHash,
            isLocked = prof.isLocked && !migratedPinHash.isNullOrBlank(),
        )
    }

    private fun inMemoryDefaultProfiles(): List<UserProfile> = listOf(
        UserProfile(id = "default_user", name = "Primary", avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID, type = ProfileType.ADMIN),
        UserProfile(id = "cinema_user", name = "Cinema", avatarId = "default2", avatarPresetId = "default2", type = ProfileType.STANDARD)
    )

    private fun loadProfiles() {
        val storedJson = prefs.getString(KEY_PROFILES, null)
        var shouldPersistNormalized = true
        val rawList = if (!storedJson.isNullOrBlank()) {
            try {
                val decoded = json.decodeFromString<List<UserProfile>>(storedJson)
                if (decoded.isEmpty()) {
                    shouldPersistNormalized = false
                    inMemoryDefaultProfiles()
                } else {
                    decoded
                }
            } catch (e: Exception) {
                android.util.Log.w("ProfileManager", "Failed to parse stored profiles JSON; keeping stored data intact", e)
                shouldPersistNormalized = false
                inMemoryDefaultProfiles()
            }
        } else {
            defaultProfiles()
        }
        val normalizedList = rawList.map(::normalizeProfile)
        if (shouldPersistNormalized && normalizedList != rawList) {
            saveProfiles(normalizedList)
        } else {
            _profiles.value = normalizedList
        }

        val rawActiveId = prefs.getString(KEY_ACTIVE_ID, normalizedList.first().id) ?: normalizedList.first().id
        val activeId = normalizeProfileId(rawActiveId)
        if (shouldPersistNormalized && activeId != rawActiveId) {
            prefs.edit().putString(KEY_ACTIVE_ID, activeId).apply()
        }
        _activeProfileId.value = activeId
        _activeProfile.value = normalizedList.firstOrNull { it.id == activeId } ?: normalizedList.first()
    }

    private fun defaultProfiles(): List<UserProfile> {
        val defaults = inMemoryDefaultProfiles()
        saveProfiles(defaults)
        return defaults
    }

    private fun saveProfiles(list: List<UserProfile>) {
        val normalizedList = list.map(::normalizeProfile)
        prefs.edit().putString(KEY_PROFILES, json.encodeToString(normalizedList)).apply()
        _profiles.value = normalizedList
    }

    fun switchProfile(profileId: String): Boolean {
        val normId = normalizeProfileId(profileId)
        val target = _profiles.value.firstOrNull { it.id == normId } ?: return false
        val previousId = _activeProfileId.value
        if (previousId != normId) {
            _unlockedProfileIds.value = _unlockedProfileIds.value - previousId
        }
        _activeProfileId.value = normId
        _activeProfile.value = target
        prefs.edit().putString(KEY_ACTIVE_ID, normId).apply()
        return true
    }

    fun selectProfile(profileId: String): Boolean = switchProfile(profileId)

    fun updateProfile(updated: UserProfile): Boolean {
        val normId = normalizeProfileId(updated.id)
        val currentList = _profiles.value
        val index = currentList.indexOfFirst { it.id == normId }
        if (index == -1) return false
        val finalProfile = when {
            !updated.pin.isNullOrBlank() -> normalizeProfile(
                updated.copy(
                    id = normId,
                    pin = null,
                    pinHash = hashPin(updated.pin),
                    isLocked = true,
                )
            )
            !updated.isLocked -> normalizeProfile(
                updated.copy(
                    id = normId,
                    pin = null,
                    pinHash = null,
                    isLocked = false,
                )
            )
            else -> normalizeProfile(updated.copy(id = normId, pin = null))
        }
        val newList = currentList.toMutableList()
        newList[index] = finalProfile
        saveProfiles(newList)
        removePendingDeletedProfileId(finalProfile.id)
        newList.firstOrNull { it.id == _activeProfile.value.id }?.let { activeUpdated ->
            _activeProfile.value = activeUpdated
            if (activeUpdated.isPinLocked && activeUpdated.id == finalProfile.id) {
                unlockProfile(activeUpdated.id)
            }
        }
        notifyProfileSync()
        return true
    }

    fun addProfile(
        name: String,
        avatarPresetId: String,
        avatarColorIndex: Int = 0,
        pin: String? = null,
        pinHash: String? = null,
        isKids: Boolean = false,
        type: ProfileType = if (isKids) ProfileType.KIDS else ProfileType.STANDARD,
        equippedCosmetics: Map<String, String> = emptyMap(),
    ): UserProfile {
        val finalPinHash = if (!pin.isNullOrBlank()) hashPin(pin) else pinHash
        val newProfile = UserProfile(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Profile" },
            avatarId = avatarPresetId,
            avatarPresetId = avatarPresetId,
            avatarColorIndex = avatarColorIndex,
            pin = null,
            pinHash = finalPinHash,
            isLocked = !finalPinHash.isNullOrBlank(),
            type = type,
            isKids = isKids || type == ProfileType.KIDS,
            equippedCosmetics = equippedCosmetics
        )
        val updated = _profiles.value + newProfile
        saveProfiles(updated)
        updated.firstOrNull { it.id == _activeProfileId.value }?.let { activeUpdated ->
            _activeProfile.value = activeUpdated
        }
        removePendingDeletedProfileId(newProfile.id)
        notifyProfileSync()
        return newProfile
    }

    fun addProfile(profile: UserProfile): UserProfile {
        val finalProfile = if (!profile.pin.isNullOrBlank()) {
            normalizeProfile(
                profile.copy(
                    pin = null,
                    pinHash = hashPin(profile.pin),
                    isLocked = true,
                )
            )
        } else {
            normalizeProfile(profile.copy(pin = null))
        }
        val previousId = _activeProfileId.value
        if (previousId != finalProfile.id) {
            _unlockedProfileIds.value = _unlockedProfileIds.value - previousId
        }
        val updated = _profiles.value + finalProfile
        saveProfiles(updated)
        removePendingDeletedProfileId(finalProfile.id)
        val activeAfter = updated.firstOrNull { it.id == finalProfile.id } ?: finalProfile
        _activeProfileId.value = activeAfter.id
        _activeProfile.value = activeAfter
        if (finalProfile.isPinLocked) {
            unlockProfile(finalProfile.id)
        }
        prefs.edit().putString(KEY_ACTIVE_ID, finalProfile.id).apply()
        notifyProfileSync()
        return finalProfile
    }

    /**
     * Sets the user-created profile during Act 2 onboarding as the initial main profile.
     */
    fun setInitialPrimaryProfile(
        name: String,
        avatarId: String,
        type: ProfileType,
        isLocked: Boolean,
        pin: String?,
        pinHash: String? = null,
    ): UserProfile {
        val existingPrimary = _profiles.value.firstOrNull { it.id == "default_user" }
        val finalPinHash = when {
            !pin.isNullOrBlank() -> hashPin(pin)
            !pinHash.isNullOrBlank() -> pinHash
            isLocked -> existingPrimary?.pinHash
            else -> null
        }
        val cleanAvatarId = normalizeProfileAvatarId(avatarId)
        val mainProfile = UserProfile(
            id = "default_user",
            name = name.trim().ifEmpty { existingPrimary?.name ?: "Cinephile" },
            type = type,
            isLocked = isLocked && !finalPinHash.isNullOrBlank(),
            pin = null,
            pinHash = finalPinHash,
            avatarId = cleanAvatarId,
            avatarPresetId = cleanAvatarId,
            isKids = (type == ProfileType.KIDS),
            equippedCosmetics = existingPrimary?.equippedCosmetics ?: emptyMap()
        )
        val additionalProfiles = _profiles.value
            .filter { it.id != "default_user" && it.id != "cinema_user" }
        saveProfiles(listOf(mainProfile) + additionalProfiles)
        _activeProfileId.value = mainProfile.id
        _activeProfile.value = mainProfile
        prefs.edit().putString(KEY_ACTIVE_ID, mainProfile.id).apply()
        return mainProfile
    }

    /**
     * Atomically restores user profiles from a validated configuration backup.
     * Clears session unlocks so PIN-protected profiles always re-lock after restore.
     */
    fun restoreProfiles(list: List<UserProfile>, activeId: String? = null) {
        if (list.isEmpty()) return
        val normalized = list.map(::normalizeProfile)
        _unlockedProfileIds.value = emptySet()
        saveProfiles(normalized)
        val normActiveId = activeId?.let(::normalizeProfileId)
        val targetActive = if (normActiveId != null && normalized.any { it.id == normActiveId }) {
            normActiveId
        } else {
            normalized.first().id
        }
        switchProfile(targetActive)
    }

    fun deleteProfile(profileId: String): Boolean {
        if (_profiles.value.size <= 1) return false
        val normId = normalizeProfileId(profileId)
        if (_profiles.value.none { it.id == normId }) return false
        val updated = _profiles.value.filter { it.id != normId }
        saveProfiles(updated)
        if (normId != "default_user") {
            addPendingDeletedProfileId(normId)
        }
        if (_activeProfile.value.id == normId) {
            switchProfile(updated.first().id)
        }
        notifyProfileSync()
        return true
    }

    fun verifyPin(profile: UserProfile, enteredPin: String): Boolean {
        if (!profile.isPinLocked) return true
        return verifyPinHash(enteredPin, profile.pinHash)
    }

    companion object {
        private const val KEY_PROFILES = "profiles_list"
        private const val KEY_ACTIVE_ID = "active_profile_id"
        private const val KEY_DELETED_PROFILE_IDS = "deleted_profile_ids"
        private const val KEY_SYNCED_PROFILE_IDS = "synced_profile_ids"

        @Volatile
        private var instance: ProfileManager? = null

        fun getInstance(context: Context): ProfileManager {
            return instance ?: synchronized(this) {
                instance ?: ProfileManager(context.applicationContext).also {
                    instance = it
                    ProfileRepository.bindManager(it)
                }
            }
        }
    }
}

/**
 * Singleton repository matching Detroit's ProfileRepository API.
 */
object ProfileRepository {
    private var manager: ProfileManager? = null

    private val fallbackProfiles = listOf(
        UserProfile(id = "default_user", name = "Primary", avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID)
    )
    private val _profiles = MutableStateFlow(fallbackProfiles)
    val profiles: StateFlow<List<UserProfile>>
        get() = manager?.profiles ?: _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow("default_user")
    val activeProfileId: StateFlow<String>
        get() = manager?.activeProfileId ?: _activeProfileId.asStateFlow()

    fun bindManager(profileManager: ProfileManager) {
        manager = profileManager
    }

    fun initialize(context: Context) {
        ProfileManager.getInstance(context)
    }

    fun selectProfile(id: String) {
        manager?.switchProfile(id)
    }

    fun addProfile(profile: UserProfile) {
        manager?.addProfile(profile)
    }

    fun updateProfile(updated: UserProfile) {
        manager?.updateProfile(updated)
    }

    fun deleteProfile(id: String) {
        manager?.deleteProfile(id)
    }

    fun getActiveProfile(): UserProfile {
        return manager?.activeProfile?.value ?: fallbackProfiles.first()
    }

    fun getProfile(id: String): UserProfile? {
        val normId = normalizeProfileId(id)
        return profiles.value.find { it.id == normId }
    }

    val unlockedProfileIds: StateFlow<Set<String>>
        get() = manager?.unlockedProfileIds ?: MutableStateFlow(emptySet<String>()).asStateFlow()

    fun isProfileUnlocked(id: String): Boolean {
        return manager?.isProfileUnlocked(id) ?: false
    }

    fun unlockProfile(id: String) {
        manager?.unlockProfile(id)
    }

    fun lockProfile(id: String) {
        manager?.lockProfile(id)
    }

    fun verifyPin(profileId: String, pin: String): Boolean {
        val p = getProfile(profileId) ?: return false
        return manager?.verifyPin(p, pin) ?: (!p.isPinLocked || verifyPinHash(pin, p.pinHash))
    }
}
