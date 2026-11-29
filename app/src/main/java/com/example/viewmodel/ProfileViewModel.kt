package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AppPreferencesStore
import com.example.data.local.ProfilePhotoStorageManager
import com.example.notifications.GoogleSignInOutcome
import com.example.notifications.NotificationCloudRepository
import com.example.notifications.OwnerAuthManager
import com.example.notifications.SessionRefreshOutcome
import com.example.profile.AccountRole
import com.example.profile.ActiveProfileUiState
import com.example.profile.CloudUserProfile
import com.example.profile.CloudUserProfileRepository
import com.example.profile.LocalProfileSnapshot
import com.example.profile.LocalProfileStore
import com.example.profile.ProfileAccountMode
import com.example.profile.ProfileValidators
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel(
    private val appContext: Context,
    private val localProfileStore: LocalProfileStore,
    private val preferencesStore: AppPreferencesStore,
    private val authManager: OwnerAuthManager,
    private val cloudProfileRepository: CloudUserProfileRepository,
    private val notificationCloudRepository: NotificationCloudRepository
) : ViewModel() {

    private data class AuthSessionMeta(
        val user: FirebaseUser? = null,
        val role: AccountRole = AccountRole.NORMAL_USER
    )

    private val _authMeta = MutableStateFlow(AuthSessionMeta())
    private val _isAuthLoading = MutableStateFlow(false)
    private val _isSavingProfile = MutableStateFlow(false)
    private val _isDeletingAccount = MutableStateFlow(false)
    private val _sessionExpiredNotice = MutableStateFlow(false)

    private val _uiState = MutableStateFlow(ActiveProfileUiState())
    val uiState: StateFlow<ActiveProfileUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        observeAuthAndProfiles()
    }

    private fun observeAuthAndProfiles() {
        // 1. Observe Firebase Auth state, verify backend Owner role, and sync Google profile + photo
        viewModelScope.launch {
            authManager.observeAuthUser().collect { firebaseUser ->
                if (firebaseUser == null) {
                    _authMeta.value = AuthSessionMeta()
                } else {
                    val isOwner = notificationCloudRepository.verifyOwnerAccess(
                        uid = firebaseUser.uid,
                        email = firebaseUser.email,
                        emailVerified = firebaseUser.isEmailVerified
                    )
                    val assignedRole = if (isOwner) AccountRole.OWNER else AccountRole.NORMAL_USER
                    _authMeta.value = AuthSessionMeta(user = firebaseUser, role = assignedRole)
                    _sessionExpiredNotice.value = false

                    // Sync Google identity + latest profile picture URL into /users/{uid}
                    cloudProfileRepository.syncGoogleUserProfile(firebaseUser, isOwner)

                    // Mirror Google display name into preferences for Quick Share / Home greeting
                    val googleName = firebaseUser.displayName?.trim()
                    if (!googleName.isNullOrBlank()) {
                        preferencesStore.setListenerName(googleName)
                    }
                }
            }
        }

        // 2. Observe live /users/{uid} Firestore document when signed in
        val cloudProfileFlow = _authMeta
            .map { it.user?.uid.orEmpty() }
            .distinctUntilChanged()
            .flatMapLatest { uid ->
                if (uid.isBlank()) flowOf<CloudUserProfile?>(null)
                else cloudProfileRepository.observeUserProfile(uid)
            }

        // 3. Combine LocalProfileStore + AuthSessionMeta + CloudUserProfile + loading flags
        viewModelScope.launch {
            val baseCombined = combine(
                localProfileStore.snapshotFlow,
                _authMeta,
                cloudProfileFlow
            ) { localSnap, authMeta, cloudProfile ->
                Triple(localSnap, authMeta, cloudProfile)
            }

            combine(
                baseCombined,
                _isAuthLoading,
                _isSavingProfile,
                _isDeletingAccount,
                _sessionExpiredNotice
            ) { (localSnap, authMeta, cloudProfile), authLoading, saving, deleting, expired ->
                buildProfileUiState(
                    localSnap = localSnap,
                    authMeta = authMeta,
                    cloudProfile = cloudProfile,
                    isAuthLoading = authLoading,
                    isSaving = saving,
                    isDeleting = deleting,
                    sessionExpired = expired
                )
            }.collect { nextState ->
                _uiState.value = nextState
            }
        }
    }

    private fun buildProfileUiState(
        localSnap: LocalProfileSnapshot,
        authMeta: AuthSessionMeta,
        cloudProfile: CloudUserProfile?,
        isAuthLoading: Boolean,
        isSaving: Boolean,
        isDeleting: Boolean,
        sessionExpired: Boolean
    ): ActiveProfileUiState {
        val fbUser = authMeta.user
        val localProfile = localSnap.activeProfile
        val mode = when {
            fbUser != null -> ProfileAccountMode.GOOGLE
            localProfile?.isConfigured == true -> ProfileAccountMode.LOCAL
            else -> ProfileAccountMode.NONE
        }

        val googleProviderId = fbUser?.providerData
            ?.firstOrNull { it.providerId == GoogleAuthProvider.PROVIDER_ID }
            ?.uid
            ?.takeIf { it.isNotBlank() }
            ?: cloudProfile?.googleAccountId
            ?: fbUser?.uid.orEmpty()

        val freshGooglePhoto = ProfileValidators.sanitizeOptionalHttpsUrl(
            fbUser?.photoUrl?.toString()
        ).ifBlank { cloudProfile?.photoUrl.orEmpty() }

        val customCloudPhoto = cloudProfile?.customPhotoUrl?.takeIf { it.isNotBlank() }
        val localGooglePhoto = fbUser?.uid?.let { uid ->
            localSnap.googleLocalPhotoByUid[uid]?.takeIf { ProfilePhotoStorageManager.isValidExistingPhoto(it) }
        }

        val effectiveGoogleName = cloudProfile?.fullName?.takeIf { it.isNotBlank() }
            ?: fbUser?.displayName?.takeIf { it.isNotBlank() }
            ?: fbUser?.email?.substringBefore('@')

        // Role is strictly derived from backend-verified authMeta.role — never blindly trusted from client
        val role = if (fbUser != null) authMeta.role else AccountRole.NORMAL_USER

        return ActiveProfileUiState(
            mode = mode,
            role = role,
            localProfile = localProfile,
            registeredLocalUsernames = localSnap.registeredUsernames,
            googleUid = fbUser?.uid,
            googleAccountId = googleProviderId,
            googleEmail = fbUser?.email ?: cloudProfile?.email,
            googleFullName = effectiveGoogleName,
            googleUsername = cloudProfile?.username.orEmpty(),
            googlePhotoUrl = freshGooglePhoto.takeIf { it.isNotBlank() },
            googleCustomPhotoUrl = customCloudPhoto,
            googleLocalPhotoPath = localGooglePhoto,
            googleCity = cloudProfile?.city.orEmpty(),
            googleDobEpochMs = cloudProfile?.dobEpochMs ?: 0L,
            isAuthLoading = isAuthLoading,
            isSavingProfile = isSaving,
            isDeletingAccount = isDeleting,
            sessionExpiredNotice = sessionExpired
        )
    }

    /**
     * Checks whether the existing Google session is still valid and refreshes Google profile photo
     * if the user changed their Google account avatar.
     */
    fun refreshGoogleSessionOnResume() {
        viewModelScope.launch {
            when (val outcome = authManager.refreshCurrentUserSession()) {
                SessionRefreshOutcome.NoSession -> Unit
                is SessionRefreshOutcome.Active -> {
                    val user = outcome.user
                    val isOwner = notificationCloudRepository.verifyOwnerAccess(
                        uid = user.uid,
                        email = user.email,
                        emailVerified = user.isEmailVerified
                    )
                    _authMeta.value = AuthSessionMeta(
                        user = user,
                        role = if (isOwner) AccountRole.OWNER else AccountRole.NORMAL_USER
                    )
                    cloudProfileRepository.syncGoogleUserProfile(user, isOwner)
                }
                SessionRefreshOutcome.Expired -> {
                    _authMeta.value = AuthSessionMeta()
                    _sessionExpiredNotice.value = true
                    _events.tryEmit(appContext.getString(R.string.profile_session_expired_msg))
                }
            }
        }
    }

    fun continueWithGoogle(activityContext: Context) {
        if (_isAuthLoading.value) return
        viewModelScope.launch {
            _isAuthLoading.value = true
            _sessionExpiredNotice.value = false
            when (val outcome = authManager.signInInteractive(activityContext)) {
                is GoogleSignInOutcome.Success -> {
                    handleSignedInUser(outcome.user)
                }
                GoogleSignInOutcome.Cancelled -> {
                    _isAuthLoading.value = false
                }
                is GoogleSignInOutcome.Error -> {
                    _isAuthLoading.value = false
                    _events.tryEmit(outcome.message)
                }
            }
        }
    }

    fun switchGoogleAccount(activityContext: Context) {
        if (_isAuthLoading.value) return
        viewModelScope.launch {
            _isAuthLoading.value = true
            _sessionExpiredNotice.value = false
            when (val outcome = authManager.switchAccountInteractive(activityContext)) {
                is GoogleSignInOutcome.Success -> {
                    handleSignedInUser(outcome.user, isSwitch = true)
                }
                GoogleSignInOutcome.Cancelled -> {
                    _isAuthLoading.value = false
                }
                is GoogleSignInOutcome.Error -> {
                    _isAuthLoading.value = false
                    _events.tryEmit(outcome.message)
                }
            }
        }
    }

    private suspend fun handleSignedInUser(user: FirebaseUser, isSwitch: Boolean = false) {
        val isOwner = notificationCloudRepository.verifyOwnerAccess(
            uid = user.uid,
            email = user.email,
            emailVerified = user.isEmailVerified
        )
        val role = if (isOwner) AccountRole.OWNER else AccountRole.NORMAL_USER
        _authMeta.value = AuthSessionMeta(user = user, role = role)
        cloudProfileRepository.syncGoogleUserProfile(user, isOwner)
        user.displayName?.trim()?.takeIf { it.isNotBlank() }?.let {
            preferencesStore.setListenerName(it)
        }
        _isAuthLoading.value = false
        val msg = when {
            isOwner -> appContext.getString(R.string.notif_owner_signed_in)
            isSwitch -> appContext.getString(R.string.profile_account_switched_msg, user.email.orEmpty())
            else -> appContext.getString(R.string.profile_google_connected_toast)
        }
        _events.tryEmit(msg)
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            authManager.signOut()
            _authMeta.value = AuthSessionMeta()
            // Restore local profile name into greeting preferences if a local profile exists
            val localName = _uiState.value.localProfile?.fullName
            if (!localName.isNullOrBlank()) {
                preferencesStore.setListenerName(localName)
            }
            _events.tryEmit(appContext.getString(R.string.notif_signed_out))
        }
    }

    fun saveLocalProfile(
        fullName: String,
        username: String,
        dobEpochMs: Long,
        city: String,
        photoPath: String?,
        onSaved: () -> Unit = {}
    ) {
        if (_isSavingProfile.value) return
        viewModelScope.launch {
            _isSavingProfile.value = true
            val result = localProfileStore.saveLocalProfile(
                fullName = fullName,
                username = username,
                dobEpochMs = dobEpochMs,
                city = city,
                photoPath = photoPath
            )
            _isSavingProfile.value = false
            result.fold(
                onSuccess = { saved ->
                    if (!_uiState.value.isGoogleConnected) {
                        preferencesStore.setListenerName(saved.fullName)
                        preferencesStore.setProfilePhotoPath(saved.photoPath)
                    }
                    _events.tryEmit(appContext.getString(R.string.profile_local_saved_msg))
                    onSaved()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: appContext.getString(R.string.profile_save_failed))
                }
            )
        }
    }

    fun updateGoogleProfile(
        fullName: String,
        username: String,
        dobEpochMs: Long,
        city: String,
        onSaved: () -> Unit = {}
    ) {
        val uid = _uiState.value.googleUid
        if (uid.isNullOrBlank() || _isSavingProfile.value) return
        viewModelScope.launch {
            _isSavingProfile.value = true
            val result = cloudProfileRepository.updateCloudUserProfile(
                uid = uid,
                fullName = fullName,
                username = username,
                dobEpochMs = dobEpochMs,
                city = city
            )
            _isSavingProfile.value = false
            result.fold(
                onSuccess = {
                    preferencesStore.setListenerName(fullName.trim())
                    _events.tryEmit(appContext.getString(R.string.profile_google_updated_msg))
                    onSaved()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: appContext.getString(R.string.profile_save_failed))
                }
            )
        }
    }

    fun onCroppedProfilePhotoSaved(savedPath: String, forceLocalTarget: Boolean = false) {
        viewModelScope.launch {
            val state = _uiState.value
            if (!forceLocalTarget && state.isGoogleConnected && !state.googleUid.isNullOrBlank()) {
                val uid = state.googleUid
                localProfileStore.setGoogleAccountLocalPhotoPath(uid, savedPath)
                // Attempt cloud Storage upload so custom photo syncs across devices if Storage is active
                val file = File(savedPath)
                if (file.exists()) {
                    cloudProfileRepository.uploadCustomAvatar(uid, file).onSuccess { remoteUrl ->
                        if (remoteUrl.isNotBlank()) {
                            cloudProfileRepository.updateCloudCustomPhotoUrl(uid, remoteUrl)
                        }
                    }
                }
            } else {
                localProfileStore.updateLocalPhotoPath(savedPath)
                preferencesStore.setProfilePhotoPath(savedPath)
            }
            _events.tryEmit(appContext.getString(R.string.msg_profile_photo_saved))
        }
    }

    fun removeCurrentProfilePhoto() {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isGoogleConnected && !state.googleUid.isNullOrBlank()) {
                val uid = state.googleUid
                val oldLocal = state.googleLocalPhotoPath
                localProfileStore.setGoogleAccountLocalPhotoPath(uid, null)
                ProfilePhotoStorageManager.deleteProfilePhoto(appContext, oldLocal)
                cloudProfileRepository.updateCloudCustomPhotoUrl(uid, "")
                _events.tryEmit(appContext.getString(R.string.profile_photo_reverted_google))
            } else {
                val oldLocal = state.localProfile?.photoPath
                localProfileStore.updateLocalPhotoPath(null)
                preferencesStore.setProfilePhotoPath(null)
                ProfilePhotoStorageManager.deleteProfilePhoto(appContext, oldLocal)
                _events.tryEmit(appContext.getString(R.string.msg_profile_photo_removed))
            }
        }
    }

    fun deleteLocalProfile(onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val oldPhoto = localProfileStore.deleteLocalProfile()
            ProfilePhotoStorageManager.deleteProfilePhoto(appContext, oldPhoto)
            if (!_uiState.value.isGoogleConnected) {
                preferencesStore.setListenerName("ICF Listener")
                preferencesStore.setProfilePhotoPath(null)
            }
            _events.tryEmit(appContext.getString(R.string.profile_local_deleted_msg))
            onDeleted()
        }
    }

    fun deleteCloudAccount(onDeleted: () -> Unit = {}) {
        val uid = _uiState.value.googleUid
        if (uid.isNullOrBlank() || _isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            val oldLocal = _uiState.value.googleLocalPhotoPath
            cloudProfileRepository.deleteCloudAccountData(uid)
            val authDeleteResult = authManager.deleteCurrentFirebaseUser()
            _isDeletingAccount.value = false
            authDeleteResult.fold(
                onSuccess = {
                    localProfileStore.setGoogleAccountLocalPhotoPath(uid, null)
                    ProfilePhotoStorageManager.deleteProfilePhoto(appContext, oldLocal)
                    _authMeta.value = AuthSessionMeta()
                    val fallbackName = _uiState.value.localProfile?.fullName ?: "ICF Listener"
                    preferencesStore.setListenerName(fallbackName)
                    _events.tryEmit(appContext.getString(R.string.profile_cloud_deleted_msg))
                    onDeleted()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: appContext.getString(R.string.profile_cloud_delete_failed))
                }
            )
        }
    }

    class Factory(
        private val appContext: Context,
        private val localProfileStore: LocalProfileStore,
        private val preferencesStore: AppPreferencesStore,
        private val authManager: OwnerAuthManager,
        private val cloudProfileRepository: CloudUserProfileRepository,
        private val notificationCloudRepository: NotificationCloudRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(
                appContext = appContext,
                localProfileStore = localProfileStore,
                preferencesStore = preferencesStore,
                authManager = authManager,
                cloudProfileRepository = cloudProfileRepository,
                notificationCloudRepository = notificationCloudRepository
            ) as T
        }
    }
}
