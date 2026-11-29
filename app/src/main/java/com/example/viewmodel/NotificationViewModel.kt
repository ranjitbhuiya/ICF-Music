package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AppPreferencesStore
import com.example.data.local.NotificationDao
import com.example.notifications.AuthAccountState
import com.example.notifications.CloudAnnouncement
import com.example.notifications.GoogleSignInOutcome
import com.example.notifications.NotificationCategory
import com.example.notifications.NotificationCloudRepository
import com.example.notifications.NotificationComposeDraft
import com.example.notifications.NotificationFilter
import com.example.notifications.NotificationItem
import com.example.notifications.OwnerAuthManager
import com.example.notifications.PushNotificationHelper
import com.example.notifications.toUiModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationViewModel(
    private val appContext: Context,
    private val notificationDao: NotificationDao,
    private val preferencesStore: AppPreferencesStore,
    private val authManager: OwnerAuthManager,
    private val cloudRepository: NotificationCloudRepository
) : ViewModel() {

    private val _authState = MutableStateFlow(AuthAccountState())
    val authState: StateFlow<AuthAccountState> = _authState.asStateFlow()

    private val _selectedFilter = MutableStateFlow(NotificationFilter.ALL)
    val selectedFilter: StateFlow<NotificationFilter> = _selectedFilter.asStateFlow()

    private val _composeDraft = MutableStateFlow(NotificationComposeDraft())
    val composeDraft: StateFlow<NotificationComposeDraft> = _composeDraft.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _lastDeliveryMessage = MutableStateFlow<String?>(null)
    val lastDeliveryMessage: StateFlow<String?> = _lastDeliveryMessage.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val pushNotificationsEnabled: StateFlow<Boolean> = preferencesStore.preferencesFlow
        .map { it.pushNotificationsEnabled }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val allNotifications: StateFlow<List<NotificationItem>> = notificationDao.observeAllVisible()
        .map { list -> list.map { it.toUiModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadCount: StateFlow<Int> = notificationDao.observeUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val filteredNotifications: StateFlow<List<NotificationItem>> = combine(
        allNotifications,
        _selectedFilter
    ) { items, filter ->
        when (filter) {
            NotificationFilter.ALL -> items
            NotificationFilter.UNREAD -> items.filter { !it.isRead }
            NotificationFilter.READ -> items.filter { it.isRead }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Strictly gated behind verified owner account — never queries Firestore unless signed in & verified owner
    val adminAnnouncements: StateFlow<List<CloudAnnouncement>> = _authState
        .map { state -> if (state.isVerifiedOwner) state.uid.orEmpty() else "" }
        .distinctUntilChanged()
        .flatMapLatest { ownerUid ->
            if (ownerUid.isBlank()) {
                flowOf(emptyList())
            } else {
                cloudRepository.observeAdminAnnouncements(ownerUid)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var hasHydratedCloudAnnouncements = false

    init {
        PushNotificationHelper.ensureNotificationChannel(appContext)
        observeAuthAndStartSync()
    }

    private fun observeAuthAndStartSync() {
        // 1. Observe Firebase Auth state and verify owner privileges
        viewModelScope.launch {
            authManager.observeAuthUser().collect { firebaseUser ->
                if (firebaseUser == null) {
                    hasHydratedCloudAnnouncements = false
                    _authState.value = AuthAccountState()
                } else {
                    val isOwner = cloudRepository.verifyOwnerAccess(
                        uid = firebaseUser.uid,
                        email = firebaseUser.email,
                        emailVerified = firebaseUser.isEmailVerified
                    )
                    _authState.value = AuthAccountState(
                        uid = firebaseUser.uid,
                        email = firebaseUser.email,
                        displayName = firebaseUser.displayName,
                        photoUrl = firebaseUser.photoUrl?.toString(),
                        emailVerified = firebaseUser.isEmailVerified,
                        isVerifiedOwner = isOwner,
                        isAuthLoading = false
                    )
                    val enabled = pushNotificationsEnabled.value
                    cloudRepository.syncTopicSubscription(enabled)
                    cloudRepository.registerCurrentDeviceToken(firebaseUser.uid, enabled)
                }
            }
        }

        // 2. Sync published cloud announcements into Room ONLY when signed in
        viewModelScope.launch {
            _authState
                .map { it.uid.orEmpty() }
                .distinctUntilChanged()
                .flatMapLatest { uid ->
                    if (uid.isBlank()) {
                        flowOf(emptyList())
                    } else {
                        cloudRepository.observePublishedAnnouncements(uid)
                    }
                }
                .collect { cloudItems ->
                    if (cloudItems.isEmpty() && _authState.value.uid.isNullOrBlank()) {
                        return@collect
                    }
                    val notifyLive = hasHydratedCloudAnnouncements && pushNotificationsEnabled.value
                    val newlyAdded = cloudRepository.syncAnnouncementsToLocal(
                        announcements = cloudItems,
                        notifyForNewlyArrived = notifyLive
                    )
                    hasHydratedCloudAnnouncements = true
                    if (notifyLive && newlyAdded.isNotEmpty()) {
                        for (item in newlyAdded.take(3)) {
                            val bitmap = if (item.hasValidImageUrl) {
                                withContext(Dispatchers.IO) {
                                    PushNotificationHelper.loadHttpsImageBitmap(item.imageUrl)
                                }
                            } else {
                                null
                            }
                            PushNotificationHelper.showSystemNotification(
                                context = appContext,
                                item = item,
                                optionalBitmap = bitmap
                            )
                        }
                    }
                }
        }

        // 3. Keep FCM topic subscription synchronized with user preference
        viewModelScope.launch {
            pushNotificationsEnabled.collect { enabled ->
                cloudRepository.syncTopicSubscription(enabled)
                val uid = _authState.value.uid
                if (!uid.isNullOrBlank()) {
                    cloudRepository.registerCurrentDeviceToken(uid, enabled)
                }
            }
        }
    }

    fun attemptSilentSignIn(activityContext: Context) {
        if (_authState.value.isSignedIn || _authState.value.isAuthLoading) return
        viewModelScope.launch {
            authManager.attemptSilentSignIn(activityContext)
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_authState.value.isAuthLoading) return
        viewModelScope.launch {
            _authState.update { it.copy(isAuthLoading = true) }
            when (val outcome = authManager.signInInteractive(activityContext)) {
                is GoogleSignInOutcome.Success -> {
                    val user = outcome.user
                    val isOwner = cloudRepository.verifyOwnerAccess(
                        uid = user.uid,
                        email = user.email,
                        emailVerified = user.isEmailVerified
                    )
                    _authState.value = AuthAccountState(
                        uid = user.uid,
                        email = user.email,
                        displayName = user.displayName,
                        photoUrl = user.photoUrl?.toString(),
                        emailVerified = user.isEmailVerified,
                        isVerifiedOwner = isOwner,
                        isAuthLoading = false
                    )
                    val welcome = if (isOwner) {
                        appContext.getString(R.string.notif_owner_signed_in)
                    } else {
                        appContext.getString(R.string.notif_user_signed_in)
                    }
                    _events.tryEmit(welcome)
                }

                GoogleSignInOutcome.Cancelled -> {
                    _authState.update { it.copy(isAuthLoading = false) }
                }

                is GoogleSignInOutcome.Error -> {
                    _authState.update { it.copy(isAuthLoading = false) }
                    _events.tryEmit(outcome.message)
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager.signOut()
            _authState.value = AuthAccountState()
            _events.tryEmit(appContext.getString(R.string.notif_signed_out))
        }
    }

    fun setPushNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setPushNotificationsEnabled(enabled)
            cloudRepository.syncTopicSubscription(enabled)
            val uid = _authState.value.uid
            if (!uid.isNullOrBlank()) {
                cloudRepository.registerCurrentDeviceToken(uid, enabled)
            }
            val msgRes = if (enabled) {
                R.string.notif_push_enabled_msg
            } else {
                R.string.notif_push_disabled_msg
            }
            _events.tryEmit(appContext.getString(msgRes))
        }
    }

    fun setFilter(filter: NotificationFilter) {
        _selectedFilter.value = filter
    }

    fun observeNotificationById(notificationId: String): Flow<NotificationItem?> {
        return notificationDao.observeById(notificationId).map { it?.toUiModel() }
    }

    fun markAsRead(notificationId: String) {
        viewModelScope.launch {
            notificationDao.markAsRead(notificationId)
        }
    }

    fun markAllAsRead() {
        viewModelScope.launch {
            notificationDao.markAllAsRead()
            _events.tryEmit(appContext.getString(R.string.notif_all_marked_read))
        }
    }

    fun clearNotificationHistory() {
        viewModelScope.launch {
            notificationDao.clearAllHistory()
            _events.tryEmit(appContext.getString(R.string.notif_history_cleared))
        }
    }

    fun updateDraft(transform: (NotificationComposeDraft) -> NotificationComposeDraft) {
        _composeDraft.update(transform)
        _lastDeliveryMessage.value = null
    }

    fun selectDraftCategory(category: NotificationCategory) {
        updateDraft { it.copy(category = category) }
    }

    fun resetDraft() {
        _composeDraft.value = NotificationComposeDraft()
        _lastDeliveryMessage.value = null
    }

    fun sendNotification() {
        val currentAuth = _authState.value
        if (!currentAuth.isSignedIn || !currentAuth.isVerifiedOwner || currentAuth.uid.isNullOrBlank()) {
            _events.tryEmit(appContext.getString(R.string.notif_admin_denied))
            return
        }
        if (_isSending.value) return

        val draft = _composeDraft.value
        viewModelScope.launch {
            _isSending.value = true
            _lastDeliveryMessage.value = null
            val result = cloudRepository.publishAnnouncement(
                draft = draft,
                authorUid = currentAuth.uid,
                authorEmail = currentAuth.email.orEmpty()
            )
            _isSending.value = false
            result.fold(
                onSuccess = {
                    val statusMsg = if (draft.scheduleEnabled && draft.scheduleDelayMinutes > 0) {
                        appContext.getString(
                            R.string.notif_admin_scheduled_success,
                            draft.scheduleDelayMinutes
                        )
                    } else {
                        appContext.getString(R.string.notif_admin_sent_success)
                    }
                    _lastDeliveryMessage.value = statusMsg
                    _events.tryEmit(statusMsg)
                    _composeDraft.value = NotificationComposeDraft(category = draft.category)
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage
                        ?: appContext.getString(R.string.notif_admin_send_failed)
                    _lastDeliveryMessage.value = errMsg
                    _events.tryEmit(errMsg)
                }
            )
        }
    }

    fun deleteCloudAnnouncement(notificationId: String) {
        if (!_authState.value.isVerifiedOwner) {
            _events.tryEmit(appContext.getString(R.string.notif_admin_denied))
            return
        }
        viewModelScope.launch {
            val result = cloudRepository.deleteAnnouncement(notificationId)
            result.fold(
                onSuccess = {
                    _events.tryEmit(appContext.getString(R.string.notif_admin_deleted))
                },
                onFailure = { error ->
                    _events.tryEmit(
                        error.localizedMessage
                            ?: appContext.getString(R.string.notif_admin_delete_failed)
                    )
                }
            )
        }
    }

    class Factory(
        private val appContext: Context,
        private val notificationDao: NotificationDao,
        private val preferencesStore: AppPreferencesStore,
        private val authManager: OwnerAuthManager,
        private val cloudRepository: NotificationCloudRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NotificationViewModel(
                appContext = appContext,
                notificationDao = notificationDao,
                preferencesStore = preferencesStore,
                authManager = authManager,
                cloudRepository = cloudRepository
            ) as T
        }
    }
}
