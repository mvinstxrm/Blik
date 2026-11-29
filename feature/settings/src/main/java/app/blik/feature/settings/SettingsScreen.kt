package app.blik.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.blik.core.crypto.BlikSignalCryptoProvider
import app.blik.core.crypto.SecureTokenStore
import app.blik.core.data.AuthRepository
import app.blik.core.data.BlikPreferencesStore
import app.blik.core.data.BlikUserPreferences
import app.blik.core.data.SettingsRepository
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikIconVariant
import app.blik.core.ui.components.BlikLanguage
import app.blik.core.ui.components.BlikLogoMark
import app.blik.core.ui.components.BlikWallpapers
import app.blik.core.ui.components.QrCodeCard
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import app.blik.core.ui.theme.BlikThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.security.SecureRandom

class SettingsViewModel(
    private val prefsStore: BlikPreferencesStore,
    private val settingsRepo: SettingsRepository,
    private val authRepository: AuthRepository,
    private val tokenStore: SecureTokenStore,
) : ViewModel() {

    val prefs = prefsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        BlikUserPreferences(),
    )
    val sessions = settingsRepo.sessions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    fun setTheme(mode: BlikThemeMode) {
        viewModelScope.launch { prefsStore.setThemeMode(mode) }
    }

    fun setWallpaper(id: String) {
        viewModelScope.launch { prefsStore.setWallpaper(id) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { prefsStore.setFontScale(scale) }
    }

    fun setIconVariant(context: Context, variant: BlikIconVariant) {
        applyLauncherIconAlias(context, variant)
        viewModelScope.launch { prefsStore.setIconVariant(variant) }
    }

    fun setLanguage(lang: BlikLanguage) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang.code))
        viewModelScope.launch { prefsStore.setLanguage(lang) }
    }

    fun setDisappearing(seconds: Long) {
        viewModelScope.launch { prefsStore.setDisappearingSeconds(seconds) }
    }

    fun setGhostMode(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setGhostMode(enabled) }
    }

    fun setFlashDefault(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setFlashDefault(enabled) }
    }

    fun setAllowPhoneSearch(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAllowPhoneSearch(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setBiometricLock(enabled) }
    }

    fun setScreenSecurity(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setScreenSecurity(enabled) }
    }

    fun saveTwoStepPassword(password: String) {
        if (password.length < 4) return
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = BlikSignalCryptoProvider.hashTwoStepPassword(password, salt)
        tokenStore.putString("two_step_hash", hash)
        viewModelScope.launch { prefsStore.setTwoStepEnabled(true) }
    }

    fun disableTwoStep() {
        tokenStore.putString("two_step_hash", null)
        viewModelScope.launch { prefsStore.setTwoStepEnabled(false) }
    }

    fun terminateSession(id: String) {
        viewModelScope.launch { settingsRepo.terminateSession(id) }
    }

    fun setNotifications(sound: Boolean, vibration: Boolean, preview: Boolean) {
        viewModelScope.launch { prefsStore.setNotificationPrefs(sound, vibration, preview) }
    }

    fun setSilentHours(enabled: Boolean, from: Int, to: Int) {
        viewModelScope.launch { prefsStore.setSilentHours(enabled, from, to) }
    }

    fun setAutoDownload(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoDownload(enabled) }
    }

    fun getSafetyNumber(): String = settingsRepo.getSafetyNumber()

    fun getCacheSizeKb(context: Context): Long = settingsRepo.getCacheSizeBytes(context) / 1024L

    fun clearCache(context: Context): Long = settingsRepo.clearLocalCache(context) / 1024L

    fun panicWipe(credentialManager: androidx.credentials.CredentialManager? = null, onWiped: () -> Unit) {
        viewModelScope.launch {
            authRepository.panicWipe(credentialManager)
            onWiped()
        }
    }

    fun scheduleDeleteAccount() {
        viewModelScope.launch {
            val graceEnd = System.currentTimeMillis() + 7L * 86_400_000L
            prefsStore.scheduleAccountDeletion(graceEnd)
        }
    }

    companion object {
        fun applyLauncherIconAlias(context: Context, variant: BlikIconVariant) {
            val pm = context.packageManager
            val map = mapOf(
                BlikIconVariant.WHITE to "com.example.LauncherWhite",
                BlikIconVariant.BLACK to "com.example.LauncherBlack",
                BlikIconVariant.TURQUOISE to "com.example.LauncherTurquoise",
                BlikIconVariant.OUTLINE to "com.example.LauncherOutline",
            )
            map.forEach { (key, className) ->
                val state = if (key == variant) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                runCatching {
                    pm.setComponentEnabledSetting(
                        ComponentName(context.packageName, className),
                        state,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    initialExpandedSection: String? = null,
    onPanicWiped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()

    var expandedSection by remember(initialExpandedSection) {
        mutableStateOf(initialExpandedSection ?: "appearance")
    }
    var showSafetyDialog by remember { mutableStateOf(false) }
    var showTwoStepDialog by remember { mutableStateOf(false) }
    var showPanicConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var cacheKb by remember { mutableStateOf(viewModel.getCacheSizeKb(context)) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // 1. Appearance
        item {
            SettingsAccordion(
                title = stringResource(R.string.settings_appearance),
                icon = Icons.Rounded.Palette,
                expanded = expandedSection == "appearance",
                onToggle = { expandedSection = if (expandedSection == "appearance") "" else "appearance" },
            ) {
                Text("Theme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                ThemeSegmentedControl(
                    selected = prefs.themeMode,
                    onSelect = viewModel::setTheme,
                )

                Spacer(Modifier.height(16.dp))
                Text("Chat Wallpaper", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BlikWallpapers.all.forEach { wp ->
                        val active = wp.id == prefs.wallpaperId
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .blikSpringClickable { viewModel.setWallpaper(wp.id) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(BlikRadius.sm))
                                    .background(Brush.verticalGradient(wp.darkColors))
                                    .border(
                                        width = if (active) 2.dp else 1.dp,
                                        color = if (active) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(BlikRadius.sm),
                                    ),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = wp.name.substringBefore(" "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Text Size (${(prefs.fontScale * 100).toInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = prefs.fontScale,
                    onValueChange = viewModel::setFontScale,
                    valueRange = 0.85f..1.25f,
                    colors = SliderDefaults.colors(
                        thumbColor = BlikPalette.TurquoisePrimary,
                        activeTrackColor = BlikPalette.TurquoisePrimary,
                    ),
                )
            }
        }

        // 2. App Icon
        item {
            SettingsAccordion(
                title = stringResource(R.string.settings_app_icon),
                icon = Icons.Rounded.Apps,
                expanded = expandedSection == "icon",
                onToggle = { expandedSection = if (expandedSection == "icon") "" else "icon" },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BlikIconVariant.entries.forEach { variant ->
                        val isSelected = prefs.iconVariant == variant
                        val bounce by animateFloatAsState(
                            targetValue = if (isSelected) 1.06f else 1f,
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = 400f),
                            label = "iconBounce",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    scaleX = bounce
                                    scaleY = bounce
                                }
                                .testTag("icon_variant_${variant.id}")
                                .blikSpringClickable {
                                    viewModel.setIconVariant(context, variant)
                                    Toast.makeText(context, "App icon switched to ${variant.label}", Toast.LENGTH_SHORT).show()
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(BlikRadius.md))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(BlikRadius.md),
                                    )
                                    .padding(4.dp),
                            ) {
                                when (variant) {
                                    BlikIconVariant.WHITE -> BlikLogoMark(size = 54.dp, containerColor = Color.White, letterColor = BlikPalette.TurquoisePrimary)
                                    BlikIconVariant.BLACK -> BlikLogoMark(size = 54.dp, containerColor = Color.Black, letterColor = BlikPalette.TurquoisePrimary)
                                    BlikIconVariant.TURQUOISE -> BlikLogoMark(size = 54.dp, containerColor = BlikPalette.TurquoisePrimary, letterColor = Color.White)
                                    BlikIconVariant.OUTLINE -> BlikLogoMark(size = 54.dp, containerColor = Color(0xFF0A0A0A), letterColor = BlikPalette.TurquoisePrimary, outlineOnly = true)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = variant.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 3. Language
        item {
            SettingsAccordion(
                title = stringResource(R.string.settings_language),
                icon = Icons.Rounded.Language,
                expanded = expandedSection == "language",
                onToggle = { expandedSection = if (expandedSection == "language") "" else "language" },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BlikLanguage.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { lang ->
                                val selected = prefs.language == lang
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .blikSpringClickable { viewModel.setLanguage(lang) },
                                    shape = RoundedCornerShape(BlikRadius.sm),
                                    color = if (selected) BlikPalette.TurquoisePrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (selected) BlikPalette.TurquoisePrimary else Color.Transparent,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(lang.flag)
                                        Spacer(Modifier.width(8.dp))
                                        Text(lang.nativeName, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Privacy & Security
        item {
            SettingsAccordion(
                title = stringResource(R.string.settings_privacy),
                icon = Icons.Rounded.Security,
                expanded = expandedSection == "privacy",
                onToggle = { expandedSection = if (expandedSection == "privacy") "" else "privacy" },
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .blikSpringClickable { showSafetyDialog = true },
                    shape = RoundedCornerShape(BlikRadius.sm),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = BlikPalette.TurquoisePrimary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Safety Number / Fingerprint", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text("Verify Curve25519 identity key via QR", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Disappearing messages default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                val timers = listOf(0L to "Off", 3600L to "1h", 86400L to "1d", 604800L to "1w")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    timers.forEach { (sec, label) ->
                        val active = prefs.disappearingSeconds == sec
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .blikSpringClickable { viewModel.setDisappearing(sec) },
                            shape = RoundedCornerShape(BlikRadius.pill),
                            color = if (active) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (active) Color.Black else MaterialTheme.colorScheme.onSurface,
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    color = if (active) Color.Black else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                SettingToggleRow(
                    title = stringResource(R.string.settings_ghost_mode),
                    subtitle = "Hide read receipts, typing, online & last seen",
                    checked = prefs.ghostMode,
                    onCheckedChange = viewModel::setGhostMode,
                    testTag = "ghost_mode_switch",
                )
                SettingToggleRow(
                    title = stringResource(R.string.settings_flash_default),
                    subtitle = "Send view-once disappearing messages by default",
                    checked = prefs.flashDefault,
                    onCheckedChange = viewModel::setFlashDefault,
                )
                SettingToggleRow(
                    title = stringResource(R.string.settings_phone_search),
                    subtitle = "Opt-in discovery by hashed phone number",
                    checked = prefs.allowPhoneSearch,
                    onCheckedChange = viewModel::setAllowPhoneSearch,
                )
                SettingToggleRow(
                    title = "Biometric App Lock",
                    subtitle = "Require fingerprint/face unlock on launch",
                    checked = prefs.biometricLock,
                    onCheckedChange = viewModel::setBiometricLock,
                )
                SettingToggleRow(
                    title = stringResource(R.string.settings_screen_security),
                    subtitle = "Apply FLAG_SECURE inside chats and calls",
                    checked = prefs.screenSecurityEnabled,
                    onCheckedChange = viewModel::setScreenSecurity,
                )
                SettingToggleRow(
                    title = "Two-Step Verification",
                    subtitle = if (prefs.twoStepEnabled) "Password active on top of OTP" else "Add secondary password protection",
                    checked = prefs.twoStepEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) showTwoStepDialog = true else viewModel.disableTwoStep()
                    },
                )

                Spacer(Modifier.height(10.dp))
                Text("Active Devices", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                sessions.forEach { session ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Devices, contentDescription = null, tint = BlikPalette.TurquoisePrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(session.deviceName, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (session.isCurrent) "${session.platform} • Current" else session.platform,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (session.isCurrent) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!session.isCurrent) {
                            TextButton(onClick = { viewModel.terminateSession(session.id) }) {
                                Text("Terminate", color = BlikPalette.DangerRed, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // 5. Notifications & Silent Hours
        item {
            SettingsAccordion(
                title = stringResource(R.string.settings_notifications),
                icon = Icons.Rounded.Notifications,
                expanded = expandedSection == "notifications",
                onToggle = { expandedSection = if (expandedSection == "notifications") "" else "notifications" },
            ) {
                SettingToggleRow(
                    title = "Sound",
                    subtitle = "In-app and push chimes",
                    checked = prefs.soundEnabled,
                    onCheckedChange = { viewModel.setNotifications(it, prefs.vibrationEnabled, prefs.showPreview) },
                )
                SettingToggleRow(
                    title = "Vibration",
                    subtitle = "Haptic alerts on new messages",
                    checked = prefs.vibrationEnabled,
                    onCheckedChange = { viewModel.setNotifications(prefs.soundEnabled, it, prefs.showPreview) },
                )
                SettingToggleRow(
                    title = "Show message preview",
                    subtitle = "Decrypt preview in notifications",
                    checked = prefs.showPreview,
                    onCheckedChange = { viewModel.setNotifications(prefs.soundEnabled, prefs.vibrationEnabled, it) },
                )
                SettingToggleRow(
                    title = "Silent Hours",
                    subtitle = "Suppress pushes & show moon badge (${prefs.silentFromHour}:00 – ${prefs.silentToHour}:00)",
                    checked = prefs.silentHoursEnabled,
                    onCheckedChange = { viewModel.setSilentHours(it, prefs.silentFromHour, prefs.silentToHour) },
                )
                AnimatedVisibility(visible = prefs.silentHoursEnabled) {
                    var range by remember(prefs.silentFromHour, prefs.silentToHour) {
                        mutableStateOf(prefs.silentFromHour.toFloat()..prefs.silentToHour.toFloat().coerceAtLeast(prefs.silentFromHour + 1f))
                    }
                    Column {
                        RangeSlider(
                            value = range,
                            onValueChange = { range = it },
                            valueRange = 0f..23f,
                            steps = 22,
                            onValueChangeFinished = {
                                viewModel.setSilentHours(true, range.start.toInt(), range.endInclusive.toInt())
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = BlikPalette.TurquoisePrimary,
                                activeTrackColor = BlikPalette.TurquoisePrimary,
                            ),
                        )
                    }
                }
            }
        }

        // 6. Data & Storage
        item {
            SettingsAccordion(
                title = stringResource(R.string.settings_data_storage),
                icon = Icons.Rounded.Storage,
                expanded = expandedSection == "storage",
                onToggle = { expandedSection = if (expandedSection == "storage") "" else "storage" },
            ) {
                SettingToggleRow(
                    title = "Auto-download encrypted media",
                    subtitle = "Fetch photos and voice notes on Wi-Fi",
                    checked = prefs.autoDownloadMedia,
                    onCheckedChange = viewModel::setAutoDownload,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Encrypted cache: $cacheKb KB", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = {
                            cacheKb = viewModel.clearCache(context)
                            Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(BlikRadius.sm),
                    ) {
                        Text("Clear cache")
                    }
                }
            }
        }

        // 7. Danger Zone
        item {
            SettingsAccordion(
                title = stringResource(R.string.settings_danger_zone),
                icon = Icons.Rounded.Warning,
                accentColor = BlikPalette.DangerRed,
                expanded = expandedSection == "danger",
                onToggle = { expandedSection = if (expandedSection == "danger") "" else "danger" },
            ) {
                HoldToPanicWipeButton(
                    onTriggered = { showPanicConfirmDialog = true },
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showDeleteAccountDialog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(BlikRadius.md),
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = BlikPalette.DangerRed)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (prefs.pendingDeletionEpochMs != null) "Deletion scheduled (7-day grace)" else stringResource(R.string.settings_delete_account),
                        color = BlikPalette.DangerRed,
                    )
                }
            }
        }
    }

    if (showSafetyDialog) {
        val fp = remember { viewModel.getSafetyNumber() }
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            title = { Text("Safety Number") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    QrCodeCard(content = fp, size = 160.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(fp, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Safety Number", fp))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    showSafetyDialog = false
                }) {
                    Text("Copy", color = BlikPalette.TurquoisePrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSafetyDialog = false }) { Text("Close") }
            },
        )
    }

    if (showTwoStepDialog) {
        var pwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTwoStepDialog = false },
            title = { Text("Two-Step Verification") },
            text = {
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("Password (min 4 chars)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = BlikPalette.TurquoisePrimary,
                        focusedLabelColor = BlikPalette.TurquoisePrimary,
                        cursorColor = BlikPalette.TurquoisePrimary,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = pwd.length >= 4,
                    onClick = {
                        viewModel.saveTwoStepPassword(pwd)
                        showTwoStepDialog = false
                    },
                ) {
                    Text("Enable", color = BlikPalette.TurquoisePrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTwoStepDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showPanicConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showPanicConfirmDialog = false },
            title = { Text("Confirm Panic Wipe") },
            text = {
                Text("This permanently crypto-erases your Android Keystore keys, SQLCipher database, EncryptedSharedPreferences, and requests server account deletion.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPanicConfirmDialog = false
                        val cm = androidx.credentials.CredentialManager.create(context)
                        viewModel.panicWipe(cm, onPanicWiped)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BlikPalette.DangerRed),
                ) {
                    Text("Wipe Everything", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPanicConfirmDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Delete Account") },
            text = { Text("Your account enters a 7-day grace period before irreversible deletion. Logging back in cancels deletion.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.scheduleDeleteAccount()
                        showDeleteAccountDialog = false
                        Toast.makeText(context, "7-day deletion scheduled", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BlikPalette.DangerRed),
                ) {
                    Text("Schedule Deletion", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsAccordion(
    title: String,
    icon: ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    accentColor: Color = BlikPalette.TurquoisePrimary,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BlikRadius.lg),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = accentColor)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun ThemeSegmentedControl(
    selected: BlikThemeMode,
    onSelect: (BlikThemeMode) -> Unit,
) {
    val options = listOf(
        BlikThemeMode.SYSTEM to "System",
        BlikThemeMode.LIGHT to "Light",
        BlikThemeMode.DARK to "Dark",
    )
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(BlikRadius.pill))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
    ) {
        val tabWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.75f, stiffness = 400f),
            label = "themeThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(BlikRadius.pill))
                .background(BlikPalette.TurquoisePrimary),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEach { (mode, label) ->
                val active = mode == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("theme_${mode.name.lowercase()}")
                        .clickable { onSelect(mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (active) Color.Black else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = BlikPalette.TurquoisePrimary,
            ),
        )
    }
}

@Composable
private fun HoldToPanicWipeButton(onTriggered: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .testTag("panic_wipe_hold_button")
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        val job = scope.launch {
                            progress.animateTo(1f, androidx.compose.animation.core.tween(1100))
                            if (progress.value >= 0.98f) {
                                progress.snapTo(0f)
                                onTriggered()
                            }
                        }
                        tryAwaitRelease()
                        if (progress.value < 0.98f) {
                            job.cancel()
                            progress.animateTo(0f)
                        }
                    },
                )
            },
        shape = RoundedCornerShape(BlikRadius.md),
        color = BlikPalette.DangerRed.copy(alpha = 0.14f),
        contentColor = BlikPalette.DangerRed,
        border = androidx.compose.foundation.BorderStroke(1.dp, BlikPalette.DangerRed),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = BlikPalette.DangerRed.copy(alpha = 0.3f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawArc(
                        color = BlikPalette.DangerRed,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.value,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Hold to Panic Wipe",
                color = BlikPalette.DangerRed,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
