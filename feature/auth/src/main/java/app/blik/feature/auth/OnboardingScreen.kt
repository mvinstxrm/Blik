package app.blik.feature.auth

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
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
import kotlin.math.roundToInt

@Composable
fun OnboardingFlow(
    viewModel: AuthViewModel,
    onAuthenticated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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

                    OnboardingStep.PHONE -> PhoneStep(
                        country = state.selectedCountry,
                        countries = viewModel.countries,
                        digits = state.phoneDigits,
                        formatted = state.formattedPhone,
                        isValid = state.isPhoneValid,
                        isLoading = state.isLoading,
                        onCountrySelected = viewModel::selectCountry,
                        onDigitsChanged = viewModel::onPhoneChanged,
                        onSubmit = viewModel::submitPhone,
                    )

                    OnboardingStep.OTP -> OtpStep(
                        phone = state.formattedPhone.ifBlank { "+${state.selectedCountry.dialCode}${state.phoneDigits}" },
                        otpDigits = state.otpDigits,
                        errorMessage = state.otpErrorMessage,
                        shakeTrigger = state.otpErrorShakeTrigger,
                        resendSecondsLeft = state.resendSecondsLeft,
                        isLoading = state.isLoading,
                        smsPreviewCode = state.smsPreviewCode,
                        smsSentViaRemote = state.smsSentViaRemote,
                        autofillCodes = viewModel.autofillCodes,
                        onOtpChanged = { viewModel.onOtpChanged(it, onAuthenticated) },
                        onResend = viewModel::resendOtp,
                    )

                    OnboardingStep.PROFILE -> ProfileSetupStep(
                        nickname = state.nickname,
                        avatarUri = state.avatarUri,
                        onNicknameChanged = viewModel::onNicknameChanged,
                        onAvatarPicked = viewModel::onAvatarPicked,
                        onNext = viewModel::proceedToBidStep,
                    )

                    OnboardingStep.BID -> BidSetupStep(
                        handle = state.bidHandle,
                        checking = state.bidChecking,
                        available = state.bidAvailable,
                        isLoading = state.isLoading,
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
                        border = androidx.compose.foundation.BorderStroke(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneStep(
    country: CountryEntry,
    countries: List<CountryEntry>,
    digits: String,
    formatted: String,
    isValid: Boolean,
    isLoading: Boolean,
    onCountrySelected: (CountryEntry) -> Unit,
    onDigitsChanged: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val context = LocalContext.current
    var showCountrySheet by remember { mutableStateOf(false) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        onSubmit()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_phone_title),
            style = MaterialTheme.typography.displayLarge,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = BlikPalette.TurquoisePrimary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.onboarding_phone_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier
                    .height(58.dp)
                    .testTag("country_picker_button")
                    .blikSpringClickable { showCountrySheet = true },
                shape = RoundedCornerShape(BlikRadius.md),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = country.flag, fontSize = 20.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "+${country.dialCode}",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Select country",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = digits,
                onValueChange = onDigitsChanged,
                modifier = Modifier
                    .weight(1f)
                    .testTag("phone_input"),
                placeholder = { Text("999 123 45 67") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(BlikRadius.md),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedBorderColor = BlikPalette.TurquoisePrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    cursorColor = BlikPalette.TurquoisePrimary,
                ),
            )
        }

        if (formatted.isNotBlank() && digits.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = formatted,
                style = MaterialTheme.typography.bodySmall,
                color = if (isValid) BlikPalette.TurquoisePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onSubmit()
                }
            },
            enabled = isValid && !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
                .height(54.dp)
                .testTag("phone_continue_button"),
            shape = RoundedCornerShape(BlikRadius.md),
            colors = ButtonDefaults.buttonColors(
                containerColor = BlikPalette.TurquoisePrimary,
                contentColor = Color.Black,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.onboarding_continue), style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showCountrySheet) {
        var search by remember { mutableStateOf("") }
        val filtered = remember(search, countries) {
            if (search.isBlank()) countries
            else countries.filter {
                it.name.contains(search, ignoreCase = true) ||
                    it.dialCode.toString().contains(search) ||
                    it.iso.contains(search, ignoreCase = true)
            }
        }
        ModalBottomSheet(onDismissRequest = { showCountrySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    placeholder = { Text(stringResource(R.string.onboarding_search_country)) },
                    singleLine = true,
                    shape = RoundedCornerShape(BlikRadius.pill),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = BlikPalette.TurquoisePrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        cursorColor = BlikPalette.TurquoisePrimary,
                    ),
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.iso }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(BlikRadius.sm))
                                .clickable {
                                    onCountrySelected(item)
                                    showCountrySheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.flag, fontSize = 20.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(item.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "+${item.dialCode}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = BlikPalette.TurquoisePrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OtpStep(
    phone: String,
    otpDigits: String,
    errorMessage: String?,
    shakeTrigger: Int,
    resendSecondsLeft: Int,
    isLoading: Boolean,
    smsPreviewCode: String?,
    smsSentViaRemote: Boolean,
    autofillCodes: kotlinx.coroutines.flow.Flow<String>,
    onOtpChanged: (String) -> Unit,
    onResend: () -> Unit,
) {
    LaunchedEffect(Unit) {
        autofillCodes.collect { code ->
            onOtpChanged(code)
        }
    }

    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            repeat(3) {
                shakeOffset.animateTo(16f, tween(45))
                shakeOffset.animateTo(-16f, tween(45))
            }
            shakeOffset.animateTo(0f, tween(45))
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "otpPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_otp_title),
            style = MaterialTheme.typography.displayLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_otp_subtitle, phone),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(32.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
        ) {
            BasicTextField(
                value = otpDigits,
                onValueChange = onOtpChanged,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                cursorBrush = SolidColor(Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("otp_input"),
                decorationBox = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        repeat(6) { idx ->
                            val char = otpDigits.getOrNull(idx)?.toString() ?: ""
                            val isActive = idx == otpDigits.length
                            val borderColor = when {
                                errorMessage != null -> BlikPalette.DangerRed
                                isActive -> BlikPalette.TurquoisePrimary.copy(alpha = pulseAlpha)
                                char.isNotEmpty() -> BlikPalette.TurquoisePrimary
                                else -> MaterialTheme.colorScheme.outline
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(60.dp)
                                    .clip(RoundedCornerShape(BlikRadius.md))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(
                                        width = if (isActive) 2.dp else 1.2.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(BlikRadius.md),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = char,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                },
            )
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = errorMessage,
                color = BlikPalette.DangerRed,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (smsSentViaRemote) {
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(BlikRadius.md),
                color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                contentColor = BlikPalette.TurquoisePrimary,
            ) {
                Text(
                    text = stringResource(R.string.sms_banner_remote, phone),
                    style = MaterialTheme.typography.bodySmall,
                    color = BlikPalette.TurquoisePrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        } else if (!smsPreviewCode.isNullOrBlank()) {
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(BlikRadius.md),
                color = BlikPalette.TurquoisePrimary.copy(alpha = 0.14f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.sms_banner_local, smsPreviewCode),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = BlikPalette.TurquoisePrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = { onOtpChanged(smsPreviewCode) },
                        modifier = Modifier.testTag("sms_autofill_banner_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.sms_action_autofill),
                            color = BlikPalette.TurquoisePrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = BlikPalette.TurquoisePrimary,
            )
        } else if (resendSecondsLeft > 0) {
            Text(
                text = stringResource(R.string.onboarding_otp_resend_in, resendSecondsLeft),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            TextButton(onClick = onResend, modifier = Modifier.testTag("otp_resend_button")) {
                Text(
                    text = stringResource(R.string.onboarding_otp_resend_now),
                    color = BlikPalette.TurquoisePrimary,
                )
            }
        }
    }
}

@Composable
private fun ProfileSetupStep(
    nickname: String,
    avatarUri: String?,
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
        Spacer(Modifier.height(28.dp))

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
            border = androidx.compose.foundation.BorderStroke(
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
