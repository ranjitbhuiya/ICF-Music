package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.notifications.AuthAccountState
import com.example.notifications.NotificationCategory
import com.example.notifications.NotificationCloudRepository
import com.example.notifications.NotificationComposeDraft
import com.example.notifications.OwnerAuthManager
import com.example.play.PlayCategory
import com.example.play.PlayContentDraft
import com.example.play.PlayContentItem
import com.example.play.PlayContentRepository
import com.example.play.PlayContentType
import com.example.play.PlayFeedFilter
import com.example.play.PlayFeedUiState
import com.example.play.PlaySyncResult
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

@OptIn(ExperimentalCoroutinesApi::class)
class PlayViewModel(
    private val appContext: Context,
    private val authManager: OwnerAuthManager,
    private val playRepository: PlayContentRepository,
    private val notificationCloudRepository: NotificationCloudRepository
) : ViewModel() {

    private val _authState = MutableStateFlow(AuthAccountState())
    val authState: StateFlow<AuthAccountState> = _authState.asStateFlow()

    private val _refreshTrigger = MutableStateFlow(0)

    private val _feedUiState = MutableStateFlow<PlayFeedUiState>(PlayFeedUiState.SignedOut)
    val feedUiState: StateFlow<PlayFeedUiState> = _feedUiState.asStateFlow()

    private val _publishedItems = MutableStateFlow<List<PlayContentItem>>(emptyList())
    val publishedItems: StateFlow<List<PlayContentItem>> = _publishedItems.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(PlayFeedFilter.ALL)
    val selectedFilter: StateFlow<PlayFeedFilter> = _selectedFilter.asStateFlow()

    private val _draft = MutableStateFlow(PlayContentDraft())
    val draft: StateFlow<PlayContentDraft> = _draft.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _isUploadingMedia = MutableStateFlow(false)
    val isUploadingMedia: StateFlow<Boolean> = _isUploadingMedia.asStateFlow()

    private val _uploadProgress = MutableStateFlow(0f)
    val uploadProgress: StateFlow<Float> = _uploadProgress.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val filteredPublishedItems: StateFlow<List<PlayContentItem>> = combine(
        _publishedItems,
        _selectedFilter,
        _searchQuery
    ) { items, filter, query ->
        filterPlayFeed(items, filter, query)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Strictly gated behind verified App Owner — includes private drafts + published content
    val ownerAllItems: StateFlow<List<PlayContentItem>> = _authState
        .map { state -> if (state.isVerifiedOwner) state.uid.orEmpty() else "" }
        .distinctUntilChanged()
        .flatMapLatest { ownerUid ->
            if (ownerUid.isBlank()) {
                flowOf(emptyList())
            } else {
                playRepository.observeAllOwnerContent(ownerUid)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ownerPublishedItems: StateFlow<List<PlayContentItem>> = ownerAllItems
        .map { list -> list.filter { it.published } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ownerDraftItems: StateFlow<List<PlayContentItem>> = ownerAllItems
        .map { list -> list.filter { !it.published } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        observeAuthAndSyncPlayFeed()
    }

    private fun observeAuthAndSyncPlayFeed() {
        viewModelScope.launch {
            authManager.observeAuthUser().collect { firebaseUser ->
                if (firebaseUser == null) {
                    _authState.value = AuthAccountState()
                    _publishedItems.value = emptyList()
                    _feedUiState.value = PlayFeedUiState.SignedOut
                } else {
                    val isOwner = notificationCloudRepository.verifyOwnerAccess(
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
                }
            }
        }

        // Real-time published feed sync — strictly gated behind authenticated UID
        viewModelScope.launch {
            combine(
                _authState.map { it.uid.orEmpty() }.distinctUntilChanged(),
                _refreshTrigger
            ) { uid, _ -> uid }
                .flatMapLatest { uid ->
                    if (uid.isBlank()) {
                        _feedUiState.value = PlayFeedUiState.SignedOut
                        flowOf<PlaySyncResult?>(null)
                    } else {
                        _feedUiState.value = PlayFeedUiState.Loading
                        playRepository.observePublishedContent(uid)
                    }
                }
                .collect { syncResult ->
                    when (syncResult) {
                        null -> Unit
                        is PlaySyncResult.Success -> {
                            _publishedItems.value = syncResult.items
                            _feedUiState.value = PlayFeedUiState.Loaded(syncResult.items)
                        }
                        is PlaySyncResult.Failure -> {
                            _feedUiState.value = PlayFeedUiState.Error(syncResult.message)
                        }
                    }
                }
        }
    }

    fun refreshFeed() {
        if (_authState.value.isSignedIn) {
            _refreshTrigger.update { it + 1 }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilter(filter: PlayFeedFilter) {
        _selectedFilter.value = filter
    }

    fun findContentById(contentId: String): PlayContentItem? {
        return _publishedItems.value.firstOrNull { it.id == contentId }
            ?: if (_authState.value.isVerifiedOwner) {
                ownerAllItems.value.firstOrNull { it.id == contentId }
            } else {
                null
            }
    }

    fun observeUserLiked(contentId: String): Flow<Boolean> {
        val uid = _authState.value.uid.orEmpty()
        if (uid.isBlank()) return flowOf(false)
        return playRepository.observeUserLiked(contentId, uid)
    }

    fun toggleLike(item: PlayContentItem, currentlyLiked: Boolean) {
        val uid = _authState.value.uid.orEmpty()
        if (uid.isBlank() || !item.likesEnabled || !item.published) return
        viewModelScope.launch {
            playRepository.toggleLike(item.id, uid, currentlyLiked).onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: appContext.getString(R.string.play_like_failed))
            }
        }
    }

    // -------------------------------------------------------------------------
    // Owner-Only Content Management Operations
    // -------------------------------------------------------------------------
    fun updateDraft(transform: (PlayContentDraft) -> PlayContentDraft) {
        _draft.update(transform)
        _statusBanner.value = null
    }

    fun selectContentType(type: PlayContentType) {
        updateDraft { current ->
            current.copy(
                contentType = type,
                category = type.defaultCategory
            )
        }
    }

    fun selectCategory(category: PlayCategory) {
        updateDraft { it.copy(category = category) }
    }

    fun startNewVideoUpload() {
        _draft.value = PlayContentDraft(
            contentType = PlayContentType.MUSIC_VIDEO,
            category = PlayCategory.MUSIC_VIDEOS
        )
        _statusBanner.value = null
    }

    fun startNewPostCreation() {
        _draft.value = PlayContentDraft(
            contentType = PlayContentType.PROMOTIONAL_POSTER,
            category = PlayCategory.ANNOUNCEMENTS
        )
        _statusBanner.value = null
    }

    fun loadForEditing(item: PlayContentItem) {
        if (!_authState.value.isVerifiedOwner) return
        _draft.value = PlayContentDraft(
            editingId = item.id,
            title = item.title,
            description = item.description,
            contentType = item.contentType,
            category = item.category,
            streamUrl = item.streamUrl,
            thumbnailUrl = item.thumbnailUrl,
            durationSecText = if (item.durationSec > 0L) item.durationSec.toString() else "",
            featured = item.featured,
            trending = item.trending,
            likesEnabled = item.likesEnabled,
            sendPushNotification = false,
            notificationBody = ""
        )
        _statusBanner.value = null
    }

    fun uploadThumbnailOrImage(uri: Uri) {
        if (!_authState.value.isVerifiedOwner) {
            _events.tryEmit(appContext.getString(R.string.play_owner_only_error))
            return
        }
        if (_isUploadingMedia.value) return
        viewModelScope.launch {
            _isUploadingMedia.value = true
            _uploadProgress.value = 0f
            val hintId = _draft.value.editingId ?: "thumb_${System.currentTimeMillis()}"
            val result = playRepository.uploadMediaToStorage(
                contentHintId = hintId,
                mediaUri = uri,
                isVideo = false,
                onProgress = { _uploadProgress.value = it }
            )
            _isUploadingMedia.value = false
            result.fold(
                onSuccess = { url ->
                    _draft.update { it.copy(thumbnailUrl = url) }
                    val msg = appContext.getString(R.string.play_upload_thumb_success)
                    _statusBanner.value = msg
                    _events.tryEmit(msg)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: appContext.getString(R.string.play_upload_failed)
                    _statusBanner.value = msg
                    _events.tryEmit(msg)
                }
            )
        }
    }

    fun uploadVideoFile(uri: Uri) {
        if (!_authState.value.isVerifiedOwner) {
            _events.tryEmit(appContext.getString(R.string.play_owner_only_error))
            return
        }
        if (_isUploadingMedia.value) return
        viewModelScope.launch {
            _isUploadingMedia.value = true
            _uploadProgress.value = 0f
            val hintId = _draft.value.editingId ?: "video_${System.currentTimeMillis()}"
            val result = playRepository.uploadMediaToStorage(
                contentHintId = hintId,
                mediaUri = uri,
                isVideo = true,
                onProgress = { _uploadProgress.value = it }
            )
            _isUploadingMedia.value = false
            result.fold(
                onSuccess = { url ->
                    _draft.update { it.copy(streamUrl = url) }
                    val msg = appContext.getString(R.string.play_upload_video_success)
                    _statusBanner.value = msg
                    _events.tryEmit(msg)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: appContext.getString(R.string.play_upload_failed)
                    _statusBanner.value = msg
                    _events.tryEmit(msg)
                }
            )
        }
    }

    fun saveOrPublishContent(publishNow: Boolean) {
        val currentAuth = _authState.value
        if (!currentAuth.isSignedIn || !currentAuth.isVerifiedOwner || currentAuth.uid.isNullOrBlank()) {
            _events.tryEmit(appContext.getString(R.string.play_owner_only_error))
            return
        }
        if (_isSubmitting.value) return

        val currentDraft = _draft.value
        viewModelScope.launch {
            _isSubmitting.value = true
            _statusBanner.value = null
            val saveResult = playRepository.saveContent(
                draft = currentDraft,
                publishNow = publishNow,
                authorUid = currentAuth.uid,
                authorEmail = currentAuth.email.orEmpty()
            )
            saveResult.fold(
                onSuccess = {
                    if (publishNow && currentDraft.sendPushNotification) {
                        val notifTitle = if (currentDraft.contentType.isVideoType) {
                            appContext.getString(R.string.play_default_push_title_video)
                        } else {
                            appContext.getString(R.string.play_default_push_title_post)
                        }
                        val notifMessage = currentDraft.notificationBody.trim().ifBlank {
                            appContext.getString(
                                R.string.play_default_push_body,
                                currentDraft.title.trim()
                            )
                        }
                        notificationCloudRepository.publishAnnouncement(
                            draft = NotificationComposeDraft(
                                title = notifTitle,
                                message = notifMessage,
                                category = NotificationCategory.NEW_FEATURES,
                                imageUrl = currentDraft.thumbnailUrl.trim()
                            ),
                            authorUid = currentAuth.uid,
                            authorEmail = currentAuth.email.orEmpty()
                        )
                    }

                    val msg = when {
                        publishNow && currentDraft.sendPushNotification ->
                            appContext.getString(R.string.play_published_with_push_msg)
                        publishNow ->
                            appContext.getString(R.string.play_published_global_msg)
                        else ->
                            appContext.getString(R.string.play_saved_draft_msg)
                    }
                    _isSubmitting.value = false
                    _statusBanner.value = msg
                    _events.tryEmit(msg)
                    _draft.value = PlayContentDraft(
                        contentType = currentDraft.contentType,
                        category = currentDraft.category
                    )
                },
                onFailure = { err ->
                    _isSubmitting.value = false
                    val msg = err.localizedMessage ?: appContext.getString(R.string.play_save_failed)
                    _statusBanner.value = msg
                    _events.tryEmit(msg)
                }
            )
        }
    }

    fun setPublishedStatus(item: PlayContentItem, publish: Boolean) {
        if (!_authState.value.isVerifiedOwner) {
            _events.tryEmit(appContext.getString(R.string.play_owner_only_error))
            return
        }
        viewModelScope.launch {
            playRepository.setPublishedStatus(item.id, publish).fold(
                onSuccess = {
                    val msg = if (publish) {
                        appContext.getString(R.string.play_published_global_msg)
                    } else {
                        appContext.getString(R.string.play_unpublished_msg)
                    }
                    _events.tryEmit(msg)
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: appContext.getString(R.string.play_save_failed))
                }
            )
        }
    }

    fun deleteContent(item: PlayContentItem) {
        if (!_authState.value.isVerifiedOwner) {
            _events.tryEmit(appContext.getString(R.string.play_owner_only_error))
            return
        }
        viewModelScope.launch {
            playRepository.deleteContent(item.id).fold(
                onSuccess = {
                    if (_draft.value.editingId == item.id) {
                        _draft.value = PlayContentDraft()
                    }
                    _events.tryEmit(appContext.getString(R.string.play_deleted_msg))
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: appContext.getString(R.string.play_delete_failed))
                }
            )
        }
    }

    companion object {
        fun filterPlayFeed(
            items: List<PlayContentItem>,
            filter: PlayFeedFilter,
            query: String
        ): List<PlayContentItem> {
            val publishedOnly = items.filter { it.published }
            val byFilter = when (filter) {
                PlayFeedFilter.ALL -> publishedOnly
                PlayFeedFilter.FEATURED -> publishedOnly.filter { it.featured }
                PlayFeedFilter.TRENDING -> publishedOnly.filter { it.trending }
                PlayFeedFilter.ENTERTAINMENT -> publishedOnly.filter { it.category == PlayCategory.ENTERTAINMENT }
                PlayFeedFilter.MUSIC_VIDEOS -> publishedOnly.filter { it.category == PlayCategory.MUSIC_VIDEOS }
                PlayFeedFilter.DEVOTIONAL_VIDEOS -> publishedOnly.filter { it.category == PlayCategory.DEVOTIONAL_VIDEOS }
                PlayFeedFilter.SHORT_VIDEOS -> publishedOnly.filter { it.category == PlayCategory.SHORT_VIDEOS }
                PlayFeedFilter.MOVIE_TRAILERS -> publishedOnly.filter { it.category == PlayCategory.MOVIE_TRAILERS }
                PlayFeedFilter.ANNOUNCEMENTS -> publishedOnly.filter { it.category == PlayCategory.ANNOUNCEMENTS }
            }
            val cleaned = query.trim().lowercase()
            val matching = if (cleaned.isEmpty()) {
                byFilter
            } else {
                byFilter.filter { item ->
                    item.title.lowercase().contains(cleaned) ||
                        item.description.lowercase().contains(cleaned) ||
                        item.category.name.lowercase().contains(cleaned) ||
                        item.contentType.name.lowercase().contains(cleaned)
                }
            }
            return matching.sortedByDescending { it.sortTimestampMs }
        }
    }

    class Factory(
        private val appContext: Context,
        private val authManager: OwnerAuthManager,
        private val playRepository: PlayContentRepository,
        private val notificationCloudRepository: NotificationCloudRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayViewModel(
                appContext = appContext,
                authManager = authManager,
                playRepository = playRepository,
                notificationCloudRepository = notificationCloudRepository
            ) as T
        }
    }
}
