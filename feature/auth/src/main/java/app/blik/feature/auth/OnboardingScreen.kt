package app.blik.feature.auth

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.blik.core.data.AvatarStorage
import app.blik.core.ui.R
import app.blik.core.ui.components.BlikLanguage
import app.blik.core.ui.components.BlikLogoMark
import app.blik.core.ui.components.BlikWordmark
import app.blik.core.ui.components.blikSpringClickable
import app.blik.core.ui.theme.BlikPalette
import app.blik.core.ui.theme.BlikRadius
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun OnboardingFlow(
    viewModel: AuthViewModel,
    webClientId: String,
    onAuthenticated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.step, webClientId) {
        if (state.step == OnboardingStep.GOOGLE_SIGN_IN) {
            viewModel.attemptAutoSignIn(
                activityContext = context,
                webClientId = webClientId,
                onExistingProfileFound = onAuthenticated,
            )
        }
    }

    BackHandler(enabled = state.step != OnboardingStep.LANGUAGE) {
        viewModel.goBackStep()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (state.step != OnboardingStep.LANGUAGE) {
                    IconButton(
                        onClick = { viewModel.goBackStep() },
                        modifier = Modifier.testTag("auth_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
                BlikWordmark()
                Spacer(Modifier.size(48.dp))
            }

            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    (slideInHorizontally { it / 3 } + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut(tween(180)))
                },
                modifier = Modifier.weight(1f),
                label = "onboardingStep",
            ) { step ->
                when (step) {
                    OnboardingStep.LANGUAGE -> LanguageStep(
                        selected = state.selectedLanguage,
                        onSelect = viewModel::selectLanguage,
                        onContinue = viewModel::confirmLanguage,
                    )

                    OnboardingStep.GOOGLE_SIGN_IN -> GoogleSignInStep(
                        isLoading = state.isLoading,
                        errorMessage = state.authErrorMessage,
                        onSignInClick = {
                            viewModel.signInWithGoogle(
                                activityContext = context,
                                webClientId = webClientId,
                                onExistingProfileFound = onAuthenticated,
                            )
                        },
                    )

                    OnboardingStep.PROFILE -> ProfileSetupStep(
                        nickname = state.nickname,
                        avatarUri = state.avatarUri,
                        signedInEmail = state.signedInEmail,
                        onNicknameChanged = viewModel::onNicknameChanged,
                        onAvatarPicked = viewModel::onAvatarPicked,
                        onNext = viewModel::proceedToBidStep,
                    )

                    OnboardingStep.BID -> BidSetupStep(
                        handle = state.bidHandle,
                        checking = state.bidChecking,
                        available = state.bidAvailable,
                        isLoading = state.isLoading,
                        errorMessage = state.authErrorMessage,
                        onHandleChanged = viewModel::onBidChanged,
                        onFinish = { viewModel.completeRegistration(onAuthenticated) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageStep(
    selected: BlikLanguage,
    onSelect: (BlikLanguage) -> Unit,
    onContinue: () -> Unit,
) {
    var touched by remember { mutableStateOf(true) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_choose_language),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.onboarding_language_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(BlikLanguage.entries) { lang ->
                    val isSelected = lang == selected
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lang_${lang.code}")
                            .blikSpringClickable {
                                touched = true
                                onSelect(lang)
                            },
                        shape = RoundedCornerShape(BlikRadius.md),
                        color = if (isSelected) {
                            BlikPalette.TurquoisePrimary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.outline,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(text = lang.flag, fontSize = 24.sp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = lang.englishName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AnimatedVisibility(visible = isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = BlikPalette.TurquoisePrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = touched,
            enter = slideInVertically { it } + fadeIn(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("language_continue_button"),
                shape = RoundedCornerShape(BlikRadius.md),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BlikPalette.TurquoisePrimary,
                    contentColor = Color.Black,
                ),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_continue),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun GoogleSignInStep(
    isLoading: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        BlikLogoMark(
            size = 96.dp,
            containerColor = BlikPalette.TurquoisePrimary,
            letterColor = Color.White,
            showGlow = true,
        )
        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.auth_google_title),
            style = MaterialTheme.typography.displayLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.auth_google_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(BlikRadius.lg),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = BlikPalette.TurquoisePrimary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = BlikPalette.TurquoisePrimary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "bID_ • Curve25519 • Real-time sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(16.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(BlikRadius.md),
                color = BlikPalette.DangerRed.copy(alpha = 0.14f),
                contentColor = BlikPalette.DangerRed,
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = BlikPalette.DangerRed,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onSignInClick,
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
                .height(54.dp)
                .testTag("google_sign_in_button"),
            shape = RoundedCornerShape(BlikRadius.md),
            colors = ButtonDefaults.buttonColors(
                containerColor = BlikPalette.TurquoisePrimary,
                contentColor = Color.Black,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.Black,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_google_signing_in),
                    style = MaterialTheme.typography.labelLarge,
                )
            } else {
                Text(
                    text = "G",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_google_button),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ProfileSetupStep(
    nickname: String,
    avatarUri: String?,
    signedInEmail: String?,
    onNicknameChanged: (String) -> Unit,
    onAvatarPicked: (String?) -> Unit,
    onNext: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val persisted = AvatarStorage.persistAvatarUri(context, uri)
                onAvatarPicked(persisted ?: uri.toString())
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_profile_title),
            style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!signedInEmail.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = signedInEmail,
                style = MaterialTheme.typography.bodySmall,
                color = BlikPalette.TurquoisePrimary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .size(116.dp)
                .testTag("profile_avatar_picker")
                .blikSpringClickable {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            contentAlignment = Alignment.Center,
        ) {
            if (avatarUri != null) {
                AsyncImage(
                    model = avatarUri,
                    contentDescription = "Profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            } else {
                BlikLogoMark(
                    size = 116.dp,
                    containerColor = BlikPalette.TurquoisePrimary,
                    letterColor = Color.White,
                    showGlow = true,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(BlikPalette.TurquoisePrimary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = "Choose photo",
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        OutlinedTextField(
            value = nickname,
            onValueChange = onNicknameChanged,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("nickname_input"),
            label = { Text(stringResource(R.string.onboarding_nickname_hint)) },
            singleLine = true,
            supportingText = {
                Text(
                    text = "${nickname.trim().length} / 32",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                )
            },
            shape = RoundedCornerShape(BlikRadius.md),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedBorderColor = BlikPalette.TurquoisePrimary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedLabelColor = BlikPalette.TurquoisePrimary,
                cursorColor = BlikPalette.TurquoisePrimary,
            ),
        )

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onNext,
            enabled = nickname.trim().length >= 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
                .height(54.dp)
                .testTag("profile_next_button"),
            shape = RoundedCornerShape(BlikRadius.md),
            colors = ButtonDefaults.buttonColors(
                containerColor = BlikPalette.TurquoisePrimary,
                contentColor = Color.Black,
            ),
        ) {
            Text(stringResource(R.string.onboarding_next), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun BidSetupStep(
    handle: String,
    checking: Boolean,
    available: Boolean?,
    isLoading: Boolean,
    errorMessage: String?,
    onHandleChanged: (String) -> Unit,
    onFinish: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_bid_title),
            style = MaterialTheme.typography.displayLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_bid_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(28.dp))

        Surface(
            shape = RoundedCornerShape(BlikRadius.md),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                1.5.dp,
                when {
                    available == true -> BlikPalette.TurquoisePrimary
                    available == false -> BlikPalette.DangerRed
                    else -> MaterialTheme.colorScheme.outline
                },
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(BlikRadius.sm),
                    color = BlikPalette.TurquoisePrimary.copy(alpha = 0.16f),
                    contentColor = BlikPalette.TurquoisePrimary,
                ) {
                    Text(
                        text = "bID_",
                        color = BlikPalette.TurquoisePrimary,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = handle,
                    onValueChange = onHandleChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    cursorBrush = SolidColor(BlikPalette.TurquoisePrimary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bid_input"),
                    decorationBox = { inner ->
                        if (handle.isEmpty()) {
                            Text(
                                "handle_123",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        inner()
                    },
                )
                Spacer(Modifier.width(8.dp))
                when {
                    checking -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = BlikPalette.TurquoisePrimary,
                        strokeWidth = 2.dp,
                    )
                    available == true -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Available",
                        tint = BlikPalette.TurquoisePrimary,
                    )
                    available == false -> Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Unavailable",
                        tint = BlikPalette.DangerRed,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (handle.isNotBlank()) {
            Text(
                text = stringResource(R.string.onboarding_bid_preview, "bID_$handle"),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = BlikPalette.TurquoisePrimary,
            )
            if (available != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        if (available) R.string.onboarding_bid_available else R.string.onboarding_bid_taken,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (available) BlikPalette.TurquoisePrimary else BlikPalette.DangerRed,
                )
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = BlikPalette.DangerRed,
            )
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onFinish,
            enabled = available == true && !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
                .height(54.dp)
                .testTag("bid_finish_button"),
            shape = RoundedCornerShape(BlikRadius.md),
            colors = ButtonDefaults.buttonColors(
                containerColor = BlikPalette.TurquoisePrimary,
                contentColor = Color.Black,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.onboarding_finish), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
