package app.blik.feature.auth

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.blik.core.data.AuthRepository
import app.blik.core.data.BlikPreferencesStore
import app.blik.core.ui.components.BlikLanguage
import com.google.i18n.phonenumbers.PhoneNumberUtil
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class OnboardingStep {
    LANGUAGE,
    PHONE,
    OTP,
    PROFILE,
    BID,
}

data class CountryEntry(
    val iso: String,
    val name: String,
    val dialCode: Int,
    val flag: String,
)

data class AuthUiState(
    val step: OnboardingStep = OnboardingStep.LANGUAGE,
    val selectedLanguage: BlikLanguage = BlikLanguage.fromCode(Locale.getDefault().language),
    val selectedCountry: CountryEntry = defaultRuCountry(),
    val phoneDigits: String = "",
    val formattedPhone: String = "",
    val isPhoneValid: Boolean = false,
    val otpDigits: String = "",
    val otpErrorShakeTrigger: Int = 0,
    val otpErrorMessage: String? = null,
    val resendSecondsLeft: Int = 30,
    val nickname: String = "",
    val avatarUri: String? = null,
    val bidHandle: String = "",
    val bidChecking: Boolean = false,
    val bidAvailable: Boolean? = null,
    val isLoading: Boolean = false,
    val smsPreviewCode: String? = null,
    val smsSentViaRemote: Boolean = false,
)

private fun defaultRuCountry(): CountryEntry = CountryEntry("RU", "Russia", 7, "🇷🇺")

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val prefsStore: BlikPreferencesStore,
) : ViewModel() {

    private val phoneUtil = PhoneNumberUtil.getInstance()
    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val countries: List<CountryEntry> by lazy { buildCountryList() }

    val autofillCodes = authRepository.autofillCodes

    private var resendJob: Job? = null
    private var bidCheckJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = prefsStore.preferences.first()
            _uiState.update {
                it.copy(
                    selectedLanguage = prefs.language,
                    step = if (prefs.languageSelected) OnboardingStep.PHONE else OnboardingStep.LANGUAGE,
                )
            }
        }
        viewModelScope.launch {
            authRepository.smsDeliveryEvents.collect { event ->
                if (event != null) {
                    _uiState.update {
                        it.copy(
                            smsPreviewCode = event.code,
                            smsSentViaRemote = event.viaRemoteServer,
                        )
                    }
                }
            }
        }
    }

    fun selectLanguage(lang: BlikLanguage) {
        _uiState.update { it.copy(selectedLanguage = lang) }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang.code))
        viewModelScope.launch {
            prefsStore.setLanguage(lang, markSelected = true)
        }
    }

    fun confirmLanguage() {
        _uiState.update { it.copy(step = OnboardingStep.PHONE) }
    }

    fun selectCountry(country: CountryEntry) {
        _uiState.update { it.copy(selectedCountry = country) }
        onPhoneChanged(_uiState.value.phoneDigits)
    }

    fun onPhoneChanged(rawInput: String) {
        val digits = rawInput.filter { it.isDigit() }.take(15)
        val country = _uiState.value.selectedCountry
        val e164 = "+${country.dialCode}$digits"
        val valid = runCatching {
            val parsed = phoneUtil.parse(e164, country.iso)
            phoneUtil.isValidNumber(parsed)
        }.getOrDefault(false)

        val formatted = runCatching {
            val formatter = phoneUtil.getAsYouTypeFormatter(country.iso)
            var out = ""
            "+${country.dialCode}$digits".forEach { ch -> out = formatter.inputDigit(ch) }
            out
        }.getOrDefault(e164)

        _uiState.update {
            it.copy(
                phoneDigits = digits,
                formattedPhone = formatted,
                isPhoneValid = valid,
            )
        }
    }

    fun submitPhone() {
        val state = _uiState.value
        if (!state.isPhoneValid || state.isLoading) return
        val fullE164 = "+${state.selectedCountry.dialCode}${state.phoneDigits}"
        _uiState.update { it.copy(isLoading = true, otpErrorMessage = null) }
        viewModelScope.launch {
            authRepository.requestOtp(fullE164)
                .onSuccess { retryAfter ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            step = OnboardingStep.OTP,
                            otpDigits = "",
                            resendSecondsLeft = retryAfter,
                        )
                    }
                    startResendCountdown()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, otpErrorMessage = err.message) }
                }
        }
    }

    fun resendOtp() {
        if (_uiState.value.resendSecondsLeft > 0) return
        val fullE164 = "+${_uiState.value.selectedCountry.dialCode}${_uiState.value.phoneDigits}"
        viewModelScope.launch {
            authRepository.requestOtp(fullE164)
            _uiState.update { it.copy(resendSecondsLeft = 30, otpErrorMessage = null) }
            startResendCountdown()
        }
    }

    private fun startResendCountdown() {
        resendJob?.cancel()
        resendJob = viewModelScope.launch {
            while (_uiState.value.resendSecondsLeft > 0) {
                delay(1000L)
                _uiState.update { it.copy(resendSecondsLeft = maxOf(0, it.resendSecondsLeft - 1)) }
            }
        }
    }

    fun onOtpChanged(input: String, onLoggedInExistingUser: () -> Unit) {
        val digits = input.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(otpDigits = digits, otpErrorMessage = null) }
        if (digits.length == 6) {
            verifyOtp(digits, onLoggedInExistingUser)
        }
    }

    private fun verifyOtp(code: String, onLoggedInExistingUser: () -> Unit) {
        val state = _uiState.value
        val fullE164 = "+${state.selectedCountry.dialCode}${state.phoneDigits}"
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            authRepository.verifyOtp(fullE164, code)
                .onSuccess { exists ->
                    _uiState.update { it.copy(isLoading = false) }
                    if (exists) {
                        onLoggedInExistingUser()
                    } else {
                        _uiState.update { it.copy(step = OnboardingStep.PROFILE) }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            otpDigits = "",
                            otpErrorShakeTrigger = it.otpErrorShakeTrigger + 1,
                            otpErrorMessage = err.message ?: "Invalid code. Please try again.",
                        )
                    }
                }
        }
    }

    fun onNicknameChanged(value: String) {
        _uiState.update { it.copy(nickname = value.take(32)) }
    }

    fun onAvatarPicked(uriString: String?) {
        _uiState.update { it.copy(avatarUri = uriString) }
    }

    fun proceedToBidStep() {
        if (_uiState.value.nickname.trim().length >= 2) {
            _uiState.update { it.copy(step = OnboardingStep.BID) }
        }
    }

    fun onBidChanged(raw: String) {
        val filtered = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20)
        _uiState.update {
            it.copy(
                bidHandle = filtered,
                bidChecking = filtered.length >= 4,
                bidAvailable = null,
            )
        }
        bidCheckJob?.cancel()
        if (filtered.length < 4) return
        bidCheckJob = viewModelScope.launch {
            delay(400L)
            val available = authRepository.checkBidAvailable(filtered)
            _uiState.update { it.copy(bidChecking = false, bidAvailable = available) }
        }
    }

    fun completeRegistration(onDone: () -> Unit) {
        val state = _uiState.value
        if (state.bidAvailable != true || state.isLoading) return
        val fullE164 = "+${state.selectedCountry.dialCode}${state.phoneDigits}"
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            authRepository.completeRegistration(
                phone = fullE164,
                nickname = state.nickname,
                rawHandle = state.bidHandle,
                avatarUrl = state.avatarUri,
            ).onSuccess {
                _uiState.update { it.copy(isLoading = false) }
                onDone()
            }.onFailure {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun goBackStep() {
        _uiState.update { state ->
            when (state.step) {
                OnboardingStep.PHONE -> state.copy(step = OnboardingStep.LANGUAGE)
                OnboardingStep.OTP -> state.copy(step = OnboardingStep.PHONE, otpDigits = "")
                OnboardingStep.PROFILE -> state.copy(step = OnboardingStep.OTP)
                OnboardingStep.BID -> state.copy(step = OnboardingStep.PROFILE)
                OnboardingStep.LANGUAGE -> state
            }
        }
    }

    private fun buildCountryList(): List<CountryEntry> {
        val list = Locale.getISOCountries().mapNotNull { iso ->
            val dial = phoneUtil.getCountryCodeForRegion(iso)
            if (dial <= 0) return@mapNotNull null
            val name = Locale("", iso).getDisplayCountry(Locale.ENGLISH)
            CountryEntry(
                iso = iso,
                name = name,
                dialCode = dial,
                flag = isoToFlag(iso),
            )
        }.sortedWith(
            compareBy<CountryEntry> {
                when (it.iso) {
                    "RU" -> 0
                    "KZ" -> 1
                    "US" -> 2
                    else -> 3
                }
            }.thenBy { it.name },
        )
        return list
    }

    private fun isoToFlag(iso: String): String {
        if (iso.length != 2) return "🌐"
        val first = Character.codePointAt(iso.uppercase(), 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(iso.uppercase(), 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}
