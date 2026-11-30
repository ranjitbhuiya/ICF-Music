package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Unpublished
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.notifications.AuthAccountState
import com.example.play.PlayCategory
import com.example.play.PlayConstants
import com.example.play.PlayContentDraft
import com.example.play.PlayContentItem
import com.example.play.PlayContentType
import com.example.play.PlayUrlValidator

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OwnerContentDashboardScreen(
    authState: AuthAccountState,
    draft: PlayContentDraft,
    publishedItems: List<PlayContentItem>,
    draftItems: List<PlayContentItem>,
    isSubmitting: Boolean,
    isUploadingMedia: Boolean,
    uploadProgress: Float,
    statusBanner: String?,
    onBack: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onStartNewVideo: () -> Unit,
    onStartNewPost: () -> Unit,
    onUpdateDraft: ((PlayContentDraft) -> PlayContentDraft) -> Unit,
    onSelectContentType: (PlayContentType) -> Unit,
    onSelectCategory: (PlayCategory) -> Unit,
    onUploadThumbnail: (Uri) -> Unit,
    onUploadVideoFile: (Uri) -> Unit,
    onSaveOrPublish: (Boolean) -> Unit,
    onEditItem: (PlayContentItem) -> Unit,
    onSetPublishedStatus: (PlayContentItem, Boolean) -> Unit,
    onDeleteItem: (PlayContentItem) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var itemPendingDelete by remember { mutableStateOf<PlayContentItem?>(null) }

    // Zero-permission Android Photo Picker (Google Play Policy compliant)
    val thumbnailPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadThumbnail(uri)
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadVideoFile(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("play_owner_dashboard_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("play_admin_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.play_owner_studio_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (authState.isVerifiedOwner && !authState.email.isNullOrBlank()) {
                    Text(
                        text = authState.email,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (authState.isSignedIn) {
                TextButton(onClick = onSignOut) {
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        }

        // Strict Owner Verification Gate — NEVER render CMS forms to non-owners
        if (!authState.isSignedIn || !authState.isVerifiedOwner) {
            OwnerPlayAccessGuardCard(
                authState = authState,
                onSignInWithGoogle = onSignInWithGoogle,
                onSignOut = onSignOut
            )
            return
        }

        // Verified Owner 3-Tab Switcher
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Text(
                        text = if (draft.editingId != null) {
                            stringResource(R.string.play_admin_tab_editing)
                        } else {
                            stringResource(R.string.play_admin_tab_create)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("play_admin_tab_create")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Text(
                        text = stringResource(R.string.play_admin_tab_published_count, publishedItems.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("play_admin_tab_published")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = {
                    Text(
                        text = stringResource(R.string.play_admin_tab_drafts_count, draftItems.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("play_admin_tab_drafts")
            )
        }

        when (selectedTab) {
            0 -> OwnerCreateUploadTab(
                draft = draft,
                isSubmitting = isSubmitting,
                isUploadingMedia = isUploadingMedia,
                uploadProgress = uploadProgress,
                statusBanner = statusBanner,
                onStartNewVideo = onStartNewVideo,
                onStartNewPost = onStartNewPost,
                onUpdateDraft = onUpdateDraft,
                onSelectContentType = onSelectContentType,
                onSelectCategory = onSelectCategory,
                onPickThumbnail = {
                    runCatching {
                        thumbnailPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                },
                onPickVideo = {
                    runCatching {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                },
                onSaveOrPublish = onSaveOrPublish
            )

            1 -> OwnerManageContentList(
                items = publishedItems,
                isDraftList = false,
                onEdit = { item ->
                    onEditItem(item)
                    selectedTab = 0
                },
                onTogglePublish = { item -> onSetPublishedStatus(item, false) },
                onRequestDelete = { itemPendingDelete = it }
            )

            2 -> OwnerManageContentList(
                items = draftItems,
                isDraftList = true,
                onEdit = { item ->
                    onEditItem(item)
                    selectedTab = 0
                },
                onTogglePublish = { item -> onSetPublishedStatus(item, true) },
                onRequestDelete = { itemPendingDelete = it }
            )
        }
    }

    itemPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text(stringResource(R.string.play_admin_delete_dialog_title)) },
            text = { Text(stringResource(R.string.play_admin_delete_dialog_msg, target.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(target)
                        itemPendingDelete = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { itemPendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun OwnerPlayAccessGuardCard(
    authState: AuthAccountState,
    onSignInWithGoogle: () -> Unit,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .testTag("play_admin_access_guard"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(22.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.notif_admin_restricted_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (authState.isSignedIn) {
                        stringResource(
                            R.string.play_admin_wrong_account_desc,
                            authState.email.orEmpty()
                        )
                    } else {
                        stringResource(R.string.play_admin_signin_desc)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                if (!authState.isSignedIn) {
                    Button(
                        onClick = onSignInWithGoogle,
                        enabled = !authState.isAuthLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("play_admin_signin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_sign_in_google))
                    }
                } else {
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_sign_out))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnerCreateUploadTab(
    draft: PlayContentDraft,
    isSubmitting: Boolean,
    isUploadingMedia: Boolean,
    uploadProgress: Float,
    statusBanner: String?,
    onStartNewVideo: () -> Unit,
    onStartNewPost: () -> Unit,
    onUpdateDraft: ((PlayContentDraft) -> PlayContentDraft) -> Unit,
    onSelectContentType: (PlayContentType) -> Unit,
    onSelectCategory: (PlayCategory) -> Unit,
    onPickThumbnail: () -> Unit,
    onPickVideo: () -> Unit,
    onSaveOrPublish: (Boolean) -> Unit
) {
    val streamUrlValid = PlayUrlValidator.isValidOptionalHttpsUrl(draft.streamUrl)
    val thumbUrlValid = PlayUrlValidator.isValidOptionalHttpsUrl(draft.thumbnailUrl)
    val canSubmit = !isSubmitting &&
        !isUploadingMedia &&
        draft.title.trim().isNotEmpty() &&
        streamUrlValid &&
        thumbUrlValid

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("play_admin_create_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Verified Owner Global Publishing Banner
        item(key = "owner_verified_banner") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.play_admin_global_banner_title),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.play_admin_global_banner_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Quick Mode Buttons (Upload New Video / Create New Post)
        item(key = "quick_mode_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onStartNewVideo,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("play_admin_mode_video")
                ) {
                    Icon(
                        imageVector = Icons.Filled.VideoFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.play_admin_upload_new_video), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onStartNewPost,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("play_admin_mode_post")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Campaign,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.play_admin_create_new_post), maxLines = 1)
                }
            }
        }

        // Editing Notice
        if (draft.editingId != null) {
            item(key = "editing_notice") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.play_admin_editing_notice),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        TextButton(onClick = onStartNewVideo) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                }
            }
        }

        // Content Type Selector (10 types)
        item(key = "content_type_selector") {
            Text(
                text = stringResource(R.string.play_admin_content_type_label),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayContentType.entries.forEach { type ->
                    FilterChip(
                        selected = draft.contentType == type,
                        onClick = { onSelectContentType(type) },
                        label = { Text(stringResource(type.labelRes)) }
                    )
                }
            }
        }

        // Category Selector (6 categories)
        item(key = "category_selector") {
            Text(
                text = stringResource(R.string.play_admin_category_label),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = draft.category == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(stringResource(cat.labelRes)) }
                    )
                }
            }
        }

        // Title & Description
        item(key = "title_and_desc") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { value ->
                        if (value.length <= PlayConstants.MAX_TITLE_LENGTH) {
                            onUpdateDraft { it.copy(title = value) }
                        }
                    },
                    label = { Text(stringResource(R.string.play_admin_field_title)) },
                    placeholder = { Text(stringResource(R.string.play_admin_field_title_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("play_admin_title_input")
                )

                OutlinedTextField(
                    value = draft.description,
                    onValueChange = { value ->
                        if (value.length <= PlayConstants.MAX_DESCRIPTION_LENGTH) {
                            onUpdateDraft { it.copy(description = value) }
                        }
                    },
                    label = { Text(stringResource(R.string.play_admin_field_desc)) },
                    placeholder = { Text(stringResource(R.string.play_admin_field_desc_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("play_admin_desc_input")
                )
            }
        }

        // Media Uploads (Zero-Permission Android Photo Picker -> Firebase Storage) + HTTPS URLs
        item(key = "media_uploads") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.play_admin_media_section),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickThumbnail,
                            enabled = !isUploadingMedia,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("play_admin_upload_thumb_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.play_admin_upload_thumb), maxLines = 1)
                        }

                        if (draft.contentType.isVideoType) {
                            OutlinedButton(
                                onClick = onPickVideo,
                                enabled = !isUploadingMedia,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("play_admin_upload_video_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.play_admin_upload_video), maxLines = 1)
                            }
                        }
                    }

                    if (isUploadingMedia) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { uploadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = stringResource(
                                    R.string.play_admin_uploading_progress,
                                    (uploadProgress * 100).toInt()
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (draft.contentType.isVideoType) {
                        OutlinedTextField(
                            value = draft.streamUrl,
                            onValueChange = { value -> onUpdateDraft { it.copy(streamUrl = value) } },
                            label = { Text(stringResource(R.string.play_admin_field_stream_url)) },
                            placeholder = { Text("https://...") },
                            singleLine = true,
                            isError = !streamUrlValid,
                            supportingText = if (!streamUrlValid) {
                                { Text(stringResource(R.string.notif_https_required_error)) }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("play_admin_stream_url_input")
                        )
                    }

                    OutlinedTextField(
                        value = draft.thumbnailUrl,
                        onValueChange = { value -> onUpdateDraft { it.copy(thumbnailUrl = value) } },
                        label = { Text(stringResource(R.string.play_admin_field_thumb_url)) },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        isError = !thumbUrlValid,
                        supportingText = if (!thumbUrlValid) {
                            { Text(stringResource(R.string.notif_https_required_error)) }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("play_admin_thumb_url_input")
                    )

                    if (draft.thumbnailUrl.isNotBlank() && thumbUrlValid) {
                        AsyncImage(
                            model = draft.thumbnailUrl.trim(),
                            contentDescription = stringResource(R.string.play_admin_thumb_preview_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }

                    if (draft.contentType.isVideoType) {
                        OutlinedTextField(
                            value = draft.durationSecText,
                            onValueChange = { raw ->
                                val digitsOnly = raw.filter { it.isDigit() }.take(5)
                                onUpdateDraft { it.copy(durationSecText = digitsOnly) }
                            },
                            label = { Text(stringResource(R.string.play_admin_field_duration)) },
                            placeholder = { Text("e.g. 240") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Visibility & Highlight Toggles
        item(key = "publishing_toggles") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    OwnerToggleRow(
                        title = stringResource(R.string.play_admin_toggle_featured),
                        subtitle = stringResource(R.string.play_admin_toggle_featured_sub),
                        checked = draft.featured,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(featured = v) } },
                        testTag = "play_admin_featured_switch"
                    )
                    OwnerToggleRow(
                        title = stringResource(R.string.play_admin_toggle_trending),
                        subtitle = stringResource(R.string.play_admin_toggle_trending_sub),
                        checked = draft.trending,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(trending = v) } },
                        testTag = "play_admin_trending_switch"
                    )
                    OwnerToggleRow(
                        title = stringResource(R.string.play_admin_toggle_likes),
                        subtitle = stringResource(R.string.play_admin_toggle_likes_sub),
                        checked = draft.likesEnabled,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(likesEnabled = v) } },
                        testTag = "play_admin_likes_switch"
                    )
                }
            }
        }

        // Optional Push Notification Integration
        item(key = "push_notification_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.play_admin_push_toggle_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.play_admin_push_toggle_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = draft.sendPushNotification,
                            onCheckedChange = { enabled ->
                                onUpdateDraft { it.copy(sendPushNotification = enabled) }
                            },
                            modifier = Modifier.testTag("play_admin_push_switch")
                        )
                    }

                    if (draft.sendPushNotification) {
                        OutlinedTextField(
                            value = draft.notificationBody,
                            onValueChange = { body -> onUpdateDraft { it.copy(notificationBody = body) } },
                            label = { Text(stringResource(R.string.play_admin_push_custom_msg)) },
                            placeholder = { Text(stringResource(R.string.play_admin_push_custom_hint)) },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (!statusBanner.isNullOrBlank()) {
            item(key = "status_banner") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Save as Draft & Publish Now Actions
        item(key = "submit_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onSaveOrPublish(false) },
                    enabled = canSubmit,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("play_admin_save_draft_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.play_admin_save_draft))
                }

                Button(
                    onClick = { onSaveOrPublish(true) },
                    enabled = canSubmit,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("play_admin_publish_now_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Publish,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.play_admin_publish_now))
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun OwnerManageContentList(
    items: List<PlayContentItem>,
    isDraftList: Boolean,
    onEdit: (PlayContentItem) -> Unit,
    onTogglePublish: (PlayContentItem) -> Unit,
    onRequestDelete: (PlayContentItem) -> Unit
) {
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isDraftList) {
                    stringResource(R.string.play_admin_no_drafts)
                } else {
                    stringResource(R.string.play_admin_no_published)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { it.id }) { item ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("play_admin_item_${item.id}")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayThumbnailBox(
                            item = item,
                            modifier = Modifier
                                .width(104.dp)
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDraftList) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Text(
                                        text = if (isDraftList) {
                                            stringResource(R.string.play_admin_badge_draft)
                                        } else {
                                            stringResource(R.string.play_admin_badge_live)
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isDraftList) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(item.category.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onEdit(item) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.play_admin_edit), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onTogglePublish(item) },
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Icon(
                                imageVector = if (isDraftList) Icons.Filled.Publish else Icons.Filled.Unpublished,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isDraftList) {
                                    stringResource(R.string.play_admin_publish_short)
                                } else {
                                    stringResource(R.string.play_admin_unpublish)
                                },
                                maxLines = 1
                            )
                        }
                        IconButton(
                            onClick = { onRequestDelete(item) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
