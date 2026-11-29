package app.blik.feature.auth

import android.content.Context
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.blik.core.data.AuthRepository
import app.blik.core.data.BlikBidUtils
import app.blik.core.data.BlikPreferencesStore
import app.blik.core.ui.components.BlikLanguage
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale

enum class OnboardingStep {
    LANGUAGE,
    GOOGLE_SIGN_IN,
    PROFILE,
    BID,
}

data class AuthUiState(
    val step: OnboardingStep = OnboardingStep.LANGUAGE,
    val selectedLanguage: BlikLanguage = BlikLanguage.fromCode(Locale.getDefault().language),
    val authErrorMessage: String? = null,
    val signedInEmail: String? = null,
    val nickname: String = "",
    val avatarUri: String? = null,
    val bidHandle: String = "",
    val bidChecking: Boolean = false,
    val bidAvailable: Boolean? = null,
    val isLoading: Boolean = false,
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val prefsStore: BlikPreferencesStore,
    private val firebaseAuth: FirebaseAuth = Firebase.auth,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var bidCheckJob: Job? = null
    private var autoSignInTried = false

    init {
        viewModelScope.launch {
            val prefs = prefsStore.preferences.first()
            val currentUser = firebaseAuth.currentUser
            if (currentUser != null) {
                prefillFromFirebaseUser(currentUser.displayName, currentUser.email, currentUser.photoUrl?.toString())
                _uiState.update {
                    it.copy(
                        selectedLanguage = prefs.language,
                        step = OnboardingStep.PROFILE,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        selectedLanguage = prefs.language,
                        step = if (prefs.languageSelected) OnboardingStep.GOOGLE_SIGN_IN else OnboardingStep.LANGUAGE,
                    )
                }
            }
        }
    }

    private fun prefillFromFirebaseUser(displayName: String?, email: String?, photoUrl: String?) {
        _uiState.update { state ->
            state.copy(
                signedInEmail = email,
                nickname = state.nickname.ifBlank { displayName.orEmpty().trim().take(32) },
                avatarUri = state.avatarUri ?: photoUrl,
            )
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
        val currentUser = firebaseAuth.currentUser
        _uiState.update {
            it.copy(step = if (currentUser != null) OnboardingStep.PROFILE else OnboardingStep.GOOGLE_SIGN_IN)
        }
    }

    fun attemptAutoSignIn(
        activityContext: Context,
        webClientId: String,
        onExistingProfileFound: () -> Unit,
    ) {
        if (autoSignInTried || webClientId.isBlank() || firebaseAuth.currentUser != null) return
        autoSignInTried = true
        viewModelScope.launch {
            try {
                val credentialManager = CredentialManager.create(activityContext)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(true)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(true)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = credentialManager.getCredential(activityContext, request)
                handleGoogleCredentialResult(result.credential, onExistingProfileFound)
            } catch (e: CancellationException) {
                throw e
            } catch (_: NoCredentialException) {
                Log.d("Auth", "No authorized credential for silent auto-sign-in")
            } catch (_: GetCredentialCancellationException) {
                Log.w("Auth", "Silent auto-sign-in cancelled")
            } catch (e: GetCredentialException) {
                Log.d("Auth", "Silent auto-sign-in skipped: ${e.message}")
            } catch (e: Exception) {
                Log.w("Auth", "Silent auto-sign-in failed", e)
            }
        }
    }

    fun signInWithGoogle(
        activityContext: Context,
        webClientId: String,
        onExistingProfileFound: () -> Unit,
    ) {
        if (_uiState.value.isLoading) return
        if (webClientId.isBlank()) {
            _uiState.update { it.copy(authErrorMessage = "Missing Google OAuth client configuration.") }
            return
        }
        _uiState.update { it.copy(isLoading = true, authErrorMessage = null) }
        viewModelScope.launch {
            try {
                val credentialManager = CredentialManager.create(activityContext)
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val result = credentialManager.getCredential(activityContext, request)
                handleGoogleCredentialResult(result.credential, onExistingProfileFound)
            } catch (e: CancellationException) {
                throw e
            } catch (_: GetCredentialCancellationException) {
                Log.w("Auth", "Google sign-in cancelled by user")
                _uiState.update { it.copy(isLoading = false) }
            } catch (e: GetCredentialException) {
                Log.e("Auth", "Google sign-in credential error", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authErrorMessage = e.errorMessage?.toString() ?: "Google sign-in failed. Please try again.",
                    )
                }
            } catch (e: Exception) {
                Log.e("Auth", "Google sign-in failed", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authErrorMessage = e.localizedMessage ?: "Sign-in failed. Please try again.",
                    )
                }
            }
        }
    }

    private suspend fun handleGoogleCredentialResult(
        credential: androidx.credentials.Credential,
        onExistingProfileFound: () -> Unit,
    ) {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = firebaseAuth.signInWithCredential(firebaseCred).await()
            val user = authResult.user
            if (user == null) {
                _uiState.update { it.copy(isLoading = false, authErrorMessage = "Authentication failed.") }
                return
            }

            prefillFromFirebaseUser(
                displayName = user.displayName ?: googleCred.displayName,
                email = user.email ?: googleCred.id,
                photoUrl = user.photoUrl?.toString() ?: googleCred.profilePictureUri?.toString(),
            )

            authRepository.syncOrCheckRemoteProfile(user.uid)
                .onSuccess { existingProfile ->
                    _uiState.update { it.copy(isLoading = false, authErrorMessage = null) }
                    if (existingProfile != null) {
                        onExistingProfileFound()
                    } else {
                        _uiState.update { it.copy(step = OnboardingStep.PROFILE) }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            authErrorMessage = err.localizedMessage ?: "Could not load your Blik profile.",
                        )
                    }
                }
        } else {
            _uiState.update {
                it.copy(isLoading = false, authErrorMessage = "Unsupported credential type returned.")
            }
        }
    }

    fun onNicknameChanged(value: String) {
        _uiState.update { it.copy(nickname = value.take(32), authErrorMessage = null) }
    }

    fun onAvatarPicked(uriString: String?) {
        _uiState.update { it.copy(avatarUri = uriString) }
    }

    fun proceedToBidStep() {
        if (_uiState.value.nickname.trim().length >= 2) {
            _uiState.update { it.copy(step = OnboardingStep.BID, authErrorMessage = null) }
        }
    }

    fun onBidChanged(raw: String) {
        val filtered = BlikBidUtils.normalizeHandleOnly(raw)
        val syntaxValid = BlikBidUtils.isValidHandleOnly(filtered)
        _uiState.update {
            it.copy(
                bidHandle = filtered,
                bidChecking = syntaxValid,
                bidAvailable = if (!syntaxValid && filtered.length >= 4) false else null,
                authErrorMessage = null,
            )
        }
        bidCheckJob?.cancel()
        if (!syntaxValid) return
        bidCheckJob = viewModelScope.launch {
            delay(350L)
            val available = authRepository.checkBidAvailable(filtered)
            _uiState.update { it.copy(bidChecking = false, bidAvailable = available) }
        }
    }

    fun completeRegistration(onDone: () -> Unit) {
        val state = _uiState.value
        if (state.bidAvailable != true || state.isLoading) return
        _uiState.update { it.copy(isLoading = true, authErrorMessage = null) }
        viewModelScope.launch {
            authRepository.claimProfileAndBid(
                nickname = state.nickname,
                rawHandle = state.bidHandle,
                email = state.signedInEmail ?: firebaseAuth.currentUser?.email,
                avatarUrl = state.avatarUri,
            ).onSuccess {
                _uiState.update { it.copy(isLoading = false) }
                onDone()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authErrorMessage = err.localizedMessage ?: "Could not create profile.",
                    )
                }
            }
        }
    }

    fun goBackStep() {
        _uiState.update { state ->
            when (state.step) {
                OnboardingStep.GOOGLE_SIGN_IN -> state.copy(step = OnboardingStep.LANGUAGE, authErrorMessage = null)
                OnboardingStep.PROFILE -> if (firebaseAuth.currentUser == null) {
                    state.copy(step = OnboardingStep.GOOGLE_SIGN_IN, authErrorMessage = null)
                } else {
                    state
                }
                OnboardingStep.BID -> state.copy(step = OnboardingStep.PROFILE, authErrorMessage = null)
                OnboardingStep.LANGUAGE -> state
            }
        }
    }
}
