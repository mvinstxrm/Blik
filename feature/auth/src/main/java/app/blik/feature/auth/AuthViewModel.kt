package app.blik.feature.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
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
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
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

    private tailrec fun Context.findActivityContext(): Context {
        return when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivityContext()
            else -> this
        }
    }

    fun attemptAutoSignIn(
        activityContext: Context,
        webClientId: String,
        onExistingProfileFound: () -> Unit,
    ) {
        if (autoSignInTried || webClientId.isBlank() || firebaseAuth.currentUser != null) return
        autoSignInTried = true
        val hostContext = activityContext.findActivityContext()
        viewModelScope.launch {
            try {
                val credentialManager = CredentialManager.create(hostContext)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(true)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(true)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = credentialManager.getCredential(hostContext, request)
                handleGoogleCredentialResult(result.credential, onExistingProfileFound)
            } catch (e: CancellationException) {
                throw e
            } catch (_: NoCredentialException) {
                Log.d("Auth", "No authorized credential for silent auto-sign-in")
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Silent auto-sign-in cancelled or dismissed: ${e.message}", e)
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
        val hostContext = activityContext.findActivityContext()
        _uiState.update { it.copy(isLoading = true, authErrorMessage = null) }
        viewModelScope.launch {
            try {
                val credentialManager = CredentialManager.create(hostContext)
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val result = credentialManager.getCredential(hostContext, request)
                handleGoogleCredentialResult(result.credential, onExistingProfileFound)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google sign-in cancelled or dismissed: ${e.message}", e)
                val detail = e.message?.takeIf { it.isNotBlank() } ?: "cancelled"
                val hint = runCatching {
                    hostContext.getString(app.blik.core.ui.R.string.auth_google_cancelled_hint, detail)
                }.getOrElse {
                    "Google Sign-In did not complete ($detail). If using a Release APK, ensure its SHA-1 is added in Firebase Console."
                }
                val diag = readRuntimeAuthDiagnostics(hostContext)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authErrorMessage = "$hint\n\n$diag",
                    )
                }
            } catch (e: GetCredentialException) {
                Log.e("Auth", "Google sign-in credential error", e)
                val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                    ?: e.message?.takeIf { it.isNotBlank() }
                    ?: "Google sign-in failed. Please try again."
                val diag = readRuntimeAuthDiagnostics(hostContext)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authErrorMessage = "$detail\n\n$diag",
                    )
                }
            } catch (e: Exception) {
                Log.e("Auth", "Google sign-in failed", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        authErrorMessage = e.localizedMessage ?: e.toString(),
                    )
                }
            }
        }
    }

    private fun readRuntimeAuthDiagnostics(context: Context): String {
        val projectId = runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull() ?: "unknown"
        val sha1 = runCatching {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            }
            certBytes?.let { bytes ->
                MessageDigest.getInstance("SHA-1").digest(bytes).joinToString(":") { "%02X".format(it) }
            }
        }.getOrNull() ?: "unknown"
        return "Project: $projectId\nAPK SHA-1: $sha1"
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
                _uiState.update { it.copy(isLoading = false, authErrorMessage = "Firebase sign-in returned no user.") }
                return
            }

            prefillFromFirebaseUser(
                displayName = user.displayName ?: googleCred.displayName,
                email = user.email ?: googleCred.id,
                photoUrl = user.photoUrl?.toString() ?: googleCred.profilePictureUri?.toString(),
            )
            _uiState.update { it.copy(isLoading = false, authErrorMessage = null) }
            onExistingProfileFound()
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
