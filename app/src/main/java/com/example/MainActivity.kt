package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.blik.core.crypto.SecurityIntegrity
import app.blik.core.data.BlikAppContainer
import app.blik.core.data.BlikUserPreferences
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikLogoMark
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import app.blik.core.ui.theme.BlikTheme
import app.blik.feature.auth.AuthViewModel
import app.blik.feature.auth.OnboardingFlow
import app.blik.feature.calls.CallScreen
import app.blik.feature.chats.ChatDetailScreen
import app.blik.feature.chats.ChatsScreen
import app.blik.feature.chats.ChatsViewModel
import app.blik.feature.people.PeopleScreen
import app.blik.feature.people.PeopleViewModel
import app.blik.feature.profile.ProfileScreen
import app.blik.feature.profile.ProfileViewModel
import app.blik.feature.settings.SettingsScreen
import app.blik.feature.settings.SettingsViewModel
import kotlinx.serialization.Serializable

@Serializable object RouteOnboarding
@Serializable object RouteMain
@Serializable data class RouteChat(val chatId: String)
@Serializable data class RouteCall(
    val peerName: String,
    val peerBid: String,
    val isVideo: Boolean,
    val chatId: String,
    val callId: String = "",
)

enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    CHATS(R.string.nav_chats, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "tab_chats"),
    PEOPLE(R.string.nav_people, Icons.Rounded.Group, Icons.Outlined.Group, "tab_people"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "tab_settings"),
    PROFILE(R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.PersonOutline, "tab_profile"),
}

class MainActivity : AppCompatActivity() {

    private var deepLinkChatId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLink(intent)

        val container = BlikAppContainer.get(this)

        setContent {
            val prefsState by container.preferencesStore.preferences.collectAsStateWithLifecycle(
                initialValue = null,
            )

            val loadedPrefs = prefsState
            if (loadedPrefs == null) {
                BlikTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        BlikLogoMark(
                            size = 84.dp,
                            containerColor = BlikPalette.TurquoisePrimary,
                            letterColor = Color.White,
                            showGlow = true,
                        )
                    }
                }
                return@setContent
            }

            LaunchedEffect(loadedPrefs.languageSelected, loadedPrefs.language) {
                if (loadedPrefs.languageSelected) {
                    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
                    if (!current.contains(loadedPrefs.language.code)) {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(loadedPrefs.language.code))
                    }
                }
            }

            var unlocked by remember {
                mutableStateOf(!loadedPrefs.biometricLock)
            }

            BlikTheme(
                themeMode = loadedPrefs.themeMode,
                fontScale = loadedPrefs.fontScale,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    if (!unlocked && loadedPrefs.isLoggedIn) {
                        BiometricLockGate(
                            onRequestAuth = {
                                promptBiometric { unlocked = true }
                            },
                        )
                    } else {
                        BlikRootNavHost(
                            container = container,
                            prefs = loadedPrefs,
                            deepLinkChatId = deepLinkChatId,
                            onClearDeepLink = { deepLinkChatId = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.pathSegments.size >= 2 && data.pathSegments[0] == "c") {
            deepLinkChatId = data.pathSegments[1]
        }
    }

    private fun promptBiometric(onSuccess: () -> Unit) {
        val manager = BiometricManager.from(this)
        val canAuth = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onSuccess()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Blik")
            .setSubtitle("Verify identity to access encrypted chats")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun BlikRootNavHost(
    container: BlikAppContainer,
    prefs: BlikUserPreferences,
    deepLinkChatId: String?,
    onClearDeepLink: () -> Unit,
) {
    val navController = rememberNavController()
    val isLoggedIn = prefs.isLoggedIn
    val startDestination: Any = remember { if (isLoggedIn) RouteMain else RouteOnboarding }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            container.authRepository.ensureWorkspaceReady()
        }
    }

    val authVm = remember { AuthViewModel(container.authRepository, container.preferencesStore) }
    val chatsVm = remember {
        ChatsViewModel(
            chatRepository = container.chatRepository,
            peopleRepository = container.peopleRepository,
            prefsStore = container.preferencesStore,
            authRepository = container.authRepository,
            settingsRepository = container.settingsRepository,
            transport = container.messageTransport,
        )
    }
    val peopleVm = remember {
        PeopleViewModel(container.peopleRepository, container.chatRepository, container.preferencesStore)
    }
    val settingsVm = remember {
        SettingsViewModel(
            container.preferencesStore,
            container.settingsRepository,
            container.authRepository,
            container.tokenStore,
        )
    }
    val profileVm = remember {
        ProfileViewModel(container.preferencesStore, container.chatRepository, container.authRepository)
    }

    LaunchedEffect(deepLinkChatId, isLoggedIn) {
        if (deepLinkChatId != null && isLoggedIn) {
            navController.navigate(RouteChat(deepLinkChatId))
            onClearDeepLink()
        }
    }

    val isRooted = remember { SecurityIntegrity.isDevicePotentiallyRooted() }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isRooted) {
            Surface(
                color = BlikPalette.WarningAmber.copy(alpha = 0.16f),
                contentColor = BlikPalette.WarningAmber,
                modifier = Modifier.fillMaxWidth().statusBarsPadding(),
            ) {
                Text(
                    text = "Security notice: device environment appears modified",
                    style = MaterialTheme.typography.bodySmall,
                    color = BlikPalette.WarningAmber,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.weight(1f),
        ) {
            composable<RouteOnboarding> {
                OnboardingFlow(
                    viewModel = authVm,
                    onAuthenticated = {
                        navController.navigate(RouteMain) {
                            popUpTo(RouteOnboarding) { inclusive = true }
                        }
                    },
                )
            }

            composable<RouteMain> {
                MainShell(
                    chatsVm = chatsVm,
                    peopleVm = peopleVm,
                    settingsVm = settingsVm,
                    profileVm = profileVm,
                    onOpenChat = { chatId -> navController.navigate(RouteChat(chatId)) },
                    onStartCall = { peerName, peerBid, isVideo, chatId, callId ->
                        navController.navigate(RouteCall(peerName, peerBid, isVideo, chatId, callId))
                    },
                    onResetToOnboarding = {
                        navController.navigate(RouteOnboarding) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                )
            }

            composable<RouteChat> { backStack ->
                val route = backStack.toRoute<RouteChat>()
                ChatDetailScreen(
                    chatId = route.chatId,
                    viewModel = chatsVm,
                    onBack = { navController.popBackStack() },
                    onStartCall = { peerName, peerBid, isVideo ->
                        peopleVm.recordCallFromChat(
                            chatId = route.chatId,
                            peerName = peerName,
                            peerBid = peerBid,
                            isVideo = isVideo,
                        ) { callId ->
                            navController.navigate(RouteCall(peerName, peerBid, isVideo, route.chatId, callId))
                        }
                    },
                    onOpenChat = { targetChatId ->
                        if (targetChatId != route.chatId) {
                            navController.navigate(RouteChat(targetChatId))
                        }
                    },
                )
            }

            composable<RouteCall> { backStack ->
                val route = backStack.toRoute<RouteCall>()
                CallScreen(
                    peerName = route.peerName,
                    peerBid = route.peerBid,
                    isVideoInitial = route.isVideo,
                    screenSecurityEnabled = prefs.screenSecurityEnabled,
                    onEndCall = { missed, durationSec ->
                        peopleVm.updateCallOutcome(route.callId, missed, durationSec)
                        if (route.chatId.isNotBlank()) {
                            chatsVm.recordCallSummary(route.chatId, route.isVideo, missed, durationSec)
                        }
                        navController.popBackStack()
                    },
                )
            }
        }
    }
}

@Composable
private fun MainShell(
    chatsVm: ChatsViewModel,
    peopleVm: PeopleViewModel,
    settingsVm: SettingsViewModel,
    profileVm: ProfileViewModel,
    onOpenChat: (String) -> Unit,
    onStartCall: (peerName: String, peerBid: String, isVideo: Boolean, chatId: String, callId: String) -> Unit,
    onResetToOnboarding: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(MainTab.CHATS) }
    var previousTabOrdinal by remember { mutableIntStateOf(0) }
    var settingsFocusSection by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    Spacer(Modifier.height(16.dp))
                    MainTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        NavigationRailItem(
                            selected = active,
                            onClick = {
                                previousTabOrdinal = selectedTab.ordinal
                                selectedTab = tab
                            },
                            icon = {
                                Icon(
                                    imageVector = if (active) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes),
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    TabContent(
                        selectedTab = selectedTab,
                        previousOrdinal = previousTabOrdinal,
                        chatsVm = chatsVm,
                        peopleVm = peopleVm,
                        settingsVm = settingsVm,
                        profileVm = profileVm,
                        settingsFocusSection = settingsFocusSection,
                        onSelectTab = {
                            previousTabOrdinal = selectedTab.ordinal
                            selectedTab = it
                        },
                        onFocusPrivacy = {
                            settingsFocusSection = "privacy"
                            previousTabOrdinal = selectedTab.ordinal
                            selectedTab = MainTab.SETTINGS
                        },
                        onOpenChat = onOpenChat,
                        onStartCall = onStartCall,
                        onResetToOnboarding = onResetToOnboarding,
                        modifier = Modifier.widthIn(max = 720.dp),
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0),
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding(),
                ) {
                    TabContent(
                        selectedTab = selectedTab,
                        previousOrdinal = previousTabOrdinal,
                        chatsVm = chatsVm,
                        peopleVm = peopleVm,
                        settingsVm = settingsVm,
                        profileVm = profileVm,
                        settingsFocusSection = settingsFocusSection,
                        onSelectTab = {
                            previousTabOrdinal = selectedTab.ordinal
                            selectedTab = it
                        },
                        onFocusPrivacy = {
                            settingsFocusSection = "privacy"
                            previousTabOrdinal = selectedTab.ordinal
                            selectedTab = MainTab.SETTINGS
                        },
                        onOpenChat = onOpenChat,
                        onStartCall = onStartCall,
                        onResetToOnboarding = onResetToOnboarding,
                    )

                    FloatingPillBottomBar(
                        selectedTab = selectedTab,
                        onSelect = { tab ->
                            previousTabOrdinal = selectedTab.ordinal
                            selectedTab = tab
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    selectedTab: MainTab,
    previousOrdinal: Int,
    chatsVm: ChatsViewModel,
    peopleVm: PeopleViewModel,
    settingsVm: SettingsViewModel,
    profileVm: ProfileViewModel,
    settingsFocusSection: String?,
    onSelectTab: (MainTab) -> Unit,
    onFocusPrivacy: () -> Unit,
    onOpenChat: (String) -> Unit,
    onStartCall: (peerName: String, peerBid: String, isVideo: Boolean, chatId: String, callId: String) -> Unit,
    onResetToOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = selectedTab,
        transitionSpec = {
            val forward = targetState.ordinal >= previousOrdinal
            (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
        },
        modifier = modifier.fillMaxSize(),
        label = "mainTabTransition",
    ) { tab ->
        when (tab) {
            MainTab.CHATS -> ChatsScreen(
                viewModel = chatsVm,
                onOpenChat = onOpenChat,
                onPanicWiped = onResetToOnboarding,
                onNewChat = { onSelectTab(MainTab.PEOPLE) },
            )

            MainTab.PEOPLE -> PeopleScreen(
                viewModel = peopleVm,
                onOpenChat = onOpenChat,
                onStartCall = onStartCall,
            )

            MainTab.SETTINGS -> SettingsScreen(
                viewModel = settingsVm,
                initialExpandedSection = settingsFocusSection,
                onPanicWiped = onResetToOnboarding,
            )

            MainTab.PROFILE -> ProfileScreen(
                viewModel = profileVm,
                onOpenDevices = onFocusPrivacy,
                onLoggedOut = onResetToOnboarding,
            )
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(BlikRadius.xl),
                ambientColor = Color.Black.copy(alpha = 0.45f),
            ),
        shape = RoundedCornerShape(BlikRadius.xl),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                val active = tab == selectedTab
                val iconScale by animateFloatAsState(
                    targetValue = if (active) 1.1f else 1.0f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = 400f),
                    label = "tabScale",
                )
                val gearRotation by animateFloatAsState(
                    targetValue = if (active && tab == MainTab.SETTINGS) 25f else 0f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = 400f),
                    label = "gearRotate",
                )
                val label = stringResource(tab.labelRes)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(BlikRadius.lg))
                        .background(
                            if (active) BlikPalette.TurquoisePrimary else Color.Transparent,
                        )
                        .testTag(tab.tag)
                        .blikSpringClickable(pressedScale = 0.92f) {
                            onSelect(tab)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (active) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = label,
                            tint = if (active) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                    rotationZ = gearRotation
                                },
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BiometricLockGate(onRequestAuth: () -> Unit) {
    LaunchedEffect(Unit) { onRequestAuth() }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BlikLogoMark(size = 84.dp, containerColor = BlikPalette.TurquoisePrimary, letterColor = Color.White, showGlow = true)
            Spacer(Modifier.height(24.dp))
            Text("Blik is Locked", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "Verify biometrics to decrypt local messages",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onRequestAuth,
                shape = RoundedCornerShape(BlikRadius.md),
                colors = ButtonDefaults.buttonColors(containerColor = BlikPalette.TurquoisePrimary, contentColor = Color.Black),
            ) {
                Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Unlock")
            }
        }
    }
}
