package app.blik.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.blik.core.ui.components.BlikIconVariant
import app.blik.core.ui.components.BlikLanguage
import app.blik.core.ui.theme.BlikThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.Locale

private val Context.blikDataStore: DataStore<Preferences> by preferencesDataStore(name = "blik_settings")

data class BlikUserPreferences(
    val languageSelected: Boolean = false,
    val language: BlikLanguage = BlikLanguage.fromCode(Locale.getDefault().language),
    val themeMode: BlikThemeMode = BlikThemeMode.SYSTEM,
    val iconVariant: BlikIconVariant = BlikIconVariant.WHITE,
    val wallpaperId: String = "obsidian",
    val fontScale: Float = 1.0f,
    val ghostMode: Boolean = false,
    val flashDefault: Boolean = false,
    val disappearingSeconds: Long = 0L,
    val allowPhoneSearch: Boolean = false,
    val biometricLock: Boolean = false,
    val twoStepEnabled: Boolean = false,
    val screenSecurityEnabled: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val showPreview: Boolean = true,
    val silentHoursEnabled: Boolean = false,
    val silentFromHour: Int = 23,
    val silentToHour: Int = 7,
    val autoDownloadMedia: Boolean = true,
    val nearbyBlikOptIn: Boolean = false,
    val isLoggedIn: Boolean = false,
    val userId: String = "",
    val userBid: String = "",
    val userNickname: String = "",
    val userAvatarUrl: String? = null,
    val userStatus: String = "",
    val userPhone: String = "",
    val memberSinceEpochMs: Long = 0L,
    val bCardShares: Int = 0,
    val pendingDeletionEpochMs: Long? = null,
) {
    fun isInSilentHoursNow(): Boolean {
        if (!silentHoursEnabled) return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (silentFromHour <= silentToHour) {
            hour in silentFromHour until silentToHour
        } else {
            hour >= silentFromHour || hour < silentToHour
        }
    }
}

class BlikPreferencesStore(private val context: Context) {
    private val ds = context.blikDataStore

    val preferences: Flow<BlikUserPreferences> = ds.data.map { p ->
        val defaultLang = BlikLanguage.fromCode(Locale.getDefault().language)
        BlikUserPreferences(
            languageSelected = p[KEY_LANGUAGE_SELECTED] ?: false,
            language = p[KEY_LANGUAGE_CODE]?.let { BlikLanguage.fromCode(it) } ?: defaultLang,
            themeMode = p[KEY_THEME_MODE]?.let { runCatching { BlikThemeMode.valueOf(it) }.getOrNull() } ?: BlikThemeMode.SYSTEM,
            iconVariant = p[KEY_ICON_VARIANT]?.let { id -> BlikIconVariant.entries.firstOrNull { it.id == id } } ?: BlikIconVariant.WHITE,
            wallpaperId = p[KEY_WALLPAPER_ID] ?: "obsidian",
            fontScale = p[KEY_FONT_SCALE] ?: 1.0f,
            ghostMode = p[KEY_GHOST_MODE] ?: false,
            flashDefault = p[KEY_FLASH_DEFAULT] ?: false,
            disappearingSeconds = p[KEY_DISAPPEARING_SEC] ?: 0L,
            allowPhoneSearch = p[KEY_ALLOW_PHONE_SEARCH] ?: false,
            biometricLock = p[KEY_BIOMETRIC_LOCK] ?: false,
            twoStepEnabled = p[KEY_TWO_STEP] ?: false,
            screenSecurityEnabled = p[KEY_SCREEN_SECURITY] ?: false,
            soundEnabled = p[KEY_SOUND] ?: true,
            vibrationEnabled = p[KEY_VIBRATION] ?: true,
            showPreview = p[KEY_SHOW_PREVIEW] ?: true,
            silentHoursEnabled = p[KEY_SILENT_ENABLED] ?: false,
            silentFromHour = p[KEY_SILENT_FROM] ?: 23,
            silentToHour = p[KEY_SILENT_TO] ?: 7,
            autoDownloadMedia = p[KEY_AUTO_DOWNLOAD] ?: true,
            nearbyBlikOptIn = p[KEY_NEARBY_OPT_IN] ?: false,
            isLoggedIn = p[KEY_LOGGED_IN] ?: false,
            userId = p[KEY_USER_ID] ?: "",
            userBid = p[KEY_USER_BID] ?: "",
            userNickname = p[KEY_USER_NICKNAME] ?: "",
            userAvatarUrl = p[KEY_USER_AVATAR],
            userStatus = p[KEY_USER_STATUS] ?: "",
            userPhone = p[KEY_USER_PHONE] ?: "",
            memberSinceEpochMs = p[KEY_MEMBER_SINCE] ?: 0L,
            bCardShares = p[KEY_BCARD_SHARES] ?: 0,
            pendingDeletionEpochMs = p[KEY_PENDING_DELETION],
        )
    }

    suspend fun setLanguage(language: BlikLanguage, markSelected: Boolean = true) {
        ds.edit {
            it[KEY_LANGUAGE_CODE] = language.code
            if (markSelected) it[KEY_LANGUAGE_SELECTED] = true
        }
    }

    suspend fun setThemeMode(mode: BlikThemeMode) {
        ds.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setIconVariant(variant: BlikIconVariant) {
        ds.edit { it[KEY_ICON_VARIANT] = variant.id }
    }

    suspend fun setWallpaper(id: String) {
        ds.edit { it[KEY_WALLPAPER_ID] = id }
    }

    suspend fun setFontScale(scale: Float) {
        ds.edit { it[KEY_FONT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    }

    suspend fun setGhostMode(enabled: Boolean) {
        ds.edit { it[KEY_GHOST_MODE] = enabled }
    }

    suspend fun setFlashDefault(enabled: Boolean) {
        ds.edit { it[KEY_FLASH_DEFAULT] = enabled }
    }

    suspend fun setDisappearingSeconds(seconds: Long) {
        ds.edit { it[KEY_DISAPPEARING_SEC] = seconds }
    }

    suspend fun setAllowPhoneSearch(allowed: Boolean) {
        ds.edit { it[KEY_ALLOW_PHONE_SEARCH] = allowed }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        ds.edit { it[KEY_BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setTwoStepEnabled(enabled: Boolean) {
        ds.edit { it[KEY_TWO_STEP] = enabled }
    }

    suspend fun setScreenSecurity(enabled: Boolean) {
        ds.edit { it[KEY_SCREEN_SECURITY] = enabled }
    }

    suspend fun setNotificationPrefs(sound: Boolean, vibration: Boolean, preview: Boolean) {
        ds.edit {
            it[KEY_SOUND] = sound
            it[KEY_VIBRATION] = vibration
            it[KEY_SHOW_PREVIEW] = preview
        }
    }

    suspend fun setSilentHours(enabled: Boolean, fromHour: Int, toHour: Int) {
        ds.edit {
            it[KEY_SILENT_ENABLED] = enabled
            it[KEY_SILENT_FROM] = fromHour.coerceIn(0, 23)
            it[KEY_SILENT_TO] = toHour.coerceIn(0, 23)
        }
    }

    suspend fun setAutoDownload(enabled: Boolean) {
        ds.edit { it[KEY_AUTO_DOWNLOAD] = enabled }
    }

    suspend fun setNearbyOptIn(enabled: Boolean) {
        ds.edit { it[KEY_NEARBY_OPT_IN] = enabled }
    }

    suspend fun incrementBCardShares() {
        ds.edit { it[KEY_BCARD_SHARES] = (it[KEY_BCARD_SHARES] ?: 0) + 1 }
    }

    suspend fun setLoggedInUser(
        userId: String,
        bId: String,
        nickname: String,
        avatarUrl: String?,
        phone: String,
        memberSinceEpochMs: Long,
    ) {
        ds.edit {
            it[KEY_LOGGED_IN] = true
            it[KEY_USER_ID] = userId
            it[KEY_USER_BID] = bId
            it[KEY_USER_NICKNAME] = nickname
            if (avatarUrl != null) it[KEY_USER_AVATAR] = avatarUrl else it.remove(KEY_USER_AVATAR)
            it[KEY_USER_PHONE] = phone
            it[KEY_MEMBER_SINCE] = memberSinceEpochMs
        }
    }

    suspend fun updateProfile(
        nickname: String? = null,
        avatarUrl: String? = null,
        status: String? = null,
    ) {
        ds.edit {
            if (nickname != null) it[KEY_USER_NICKNAME] = nickname
            if (avatarUrl != null) it[KEY_USER_AVATAR] = avatarUrl
            if (status != null) it[KEY_USER_STATUS] = status
        }
    }

    suspend fun scheduleAccountDeletion(graceEndEpochMs: Long) {
        ds.edit { it[KEY_PENDING_DELETION] = graceEndEpochMs }
    }

    suspend fun logout() {
        ds.edit {
            it[KEY_LOGGED_IN] = false
        }
    }

    suspend fun clearAll() {
        ds.edit { it.clear() }
    }

    companion object {
        private val KEY_LANGUAGE_SELECTED = booleanPreferencesKey("language_selected")
        private val KEY_LANGUAGE_CODE = stringPreferencesKey("language_code")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ICON_VARIANT = stringPreferencesKey("icon_variant")
        private val KEY_WALLPAPER_ID = stringPreferencesKey("wallpaper_id")
        private val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        private val KEY_GHOST_MODE = booleanPreferencesKey("ghost_mode")
        private val KEY_FLASH_DEFAULT = booleanPreferencesKey("flash_default")
        private val KEY_DISAPPEARING_SEC = longPreferencesKey("disappearing_seconds")
        private val KEY_ALLOW_PHONE_SEARCH = booleanPreferencesKey("allow_phone_search")
        private val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        private val KEY_TWO_STEP = booleanPreferencesKey("two_step")
        private val KEY_SCREEN_SECURITY = booleanPreferencesKey("screen_security")
        private val KEY_SOUND = booleanPreferencesKey("sound")
        private val KEY_VIBRATION = booleanPreferencesKey("vibration")
        private val KEY_SHOW_PREVIEW = booleanPreferencesKey("show_preview")
        private val KEY_SILENT_ENABLED = booleanPreferencesKey("silent_enabled")
        private val KEY_SILENT_FROM = intPreferencesKey("silent_from")
        private val KEY_SILENT_TO = intPreferencesKey("silent_to")
        private val KEY_AUTO_DOWNLOAD = booleanPreferencesKey("auto_download")
        private val KEY_NEARBY_OPT_IN = booleanPreferencesKey("nearby_opt_in")
        private val KEY_LOGGED_IN = booleanPreferencesKey("logged_in")
        private val KEY_USER_ID = stringPreferencesKey("user_id")
        private val KEY_USER_BID = stringPreferencesKey("user_bid")
        private val KEY_USER_NICKNAME = stringPreferencesKey("user_nickname")
        private val KEY_USER_AVATAR = stringPreferencesKey("user_avatar")
        private val KEY_USER_STATUS = stringPreferencesKey("user_status")
        private val KEY_USER_PHONE = stringPreferencesKey("user_phone")
        private val KEY_MEMBER_SINCE = longPreferencesKey("member_since")
        private val KEY_BCARD_SHARES = intPreferencesKey("bcard_shares")
        private val KEY_PENDING_DELETION = longPreferencesKey("pending_deletion")
    }
}
