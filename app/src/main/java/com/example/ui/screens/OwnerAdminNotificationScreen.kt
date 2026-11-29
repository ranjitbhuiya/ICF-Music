package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.notifications.AuthAccountState
import com.example.notifications.CloudAnnouncement
import com.example.notifications.DeliveryStatus
import com.example.notifications.NotificationCategory
import com.example.notifications.NotificationComposeDraft
import com.example.notifications.NotificationConstants
import com.example.notifications.NotificationUrlValidator
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerAdminNotificationScreen(
    authState: AuthAccountState,
    draft: NotificationComposeDraft,
    isSending: Boolean,
    lastDeliveryMessage: String?,
    adminHistory: List<CloudAnnouncement>,
    onBack: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onUpdateDraft: ((NotificationComposeDraft) -> NotificationComposeDraft) -> Unit,
    onSelectCategory: (NotificationCategory) -> Unit,
    onSendNotification: () -> Unit,
    onDeleteAnnouncement: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var deletingAnnouncement by remember { mutableStateOf<CloudAnnouncement?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding()
            .testTag("owner_admin_screen")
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
                    .testTag("admin_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.notif_admin_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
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
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("admin_signout_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.action_sign_out),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Strict Access Control Gate — Unauthorized users NEVER see admin publishing controls
        if (!authState.isSignedIn || !authState.isVerifiedOwner) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(22.dp)
                        )
                        .testTag("admin_access_guard")
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.notif_admin_restricted_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (authState.isSignedIn) {
                                stringResource(
                                    R.string.notif_admin_wrong_account_desc,
                                    authState.email.orEmpty()
                                )
                            } else {
                                stringResource(R.string.notif_admin_signin_desc)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!authState.isSignedIn) {
                            Button(
                                onClick = onSignInWithGoogle,
                                enabled = !authState.isAuthLoading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("admin_google_signin_button")
                            ) {
                                if (authState.isAuthLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Login,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_sign_in_google))
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(14.dp),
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
            return@Column
        }

        // Verified Owner Tabs
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(stringResource(R.string.notif_admin_tab_compose)) },
                modifier = Modifier.testTag("admin_tab_compose")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Text(
                        stringResource(
                            R.string.notif_admin_tab_history_count,
                            adminHistory.size
                        )
                    )
                },
                modifier = Modifier.testTag("admin_tab_history")
            )
        }

        if (selectedTab == 0) {
            val isImageUrlValid = NotificationUrlValidator.isValidOptionalHttpsUrl(draft.imageUrl)
            val isUpdateUrlValid = NotificationUrlValidator.isValidOptionalHttpsUrl(draft.updateUrl)
            val canSend = draft.title.trim().isNotEmpty() &&
                draft.message.trim().isNotEmpty() &&
                isImageUrlValid &&
                isUpdateUrlValid &&
                !isSending

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("admin_compose_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Target Audience & Verified Owner Banner
                item(key = "owner_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                        MaterialTheme.colorScheme.surfaceContainer
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                RoundedCornerShape(16.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.notif_admin_audience_label),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(
                                        R.string.notif_admin_topic_label,
                                        NotificationConstants.BROADCAST_TOPIC
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Category Picker (all 6 categories)
                item(key = "category_picker") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.notif_admin_category_label),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            NotificationCategory.entries.forEach { category ->
                                FilterChip(
                                    selected = draft.category == category,
                                    onClick = { onSelectCategory(category) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = categoryIcon(category),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(stringResource(category.labelRes)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("admin_cat_${category.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Form Inputs
                item(key = "compose_inputs") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = draft.title,
                            onValueChange = { v ->
                                onUpdateDraft {
                                    it.copy(title = v.take(NotificationConstants.MAX_TITLE_LENGTH))
                                }
                            },
                            label = { Text(stringResource(R.string.notif_field_title)) },
                            placeholder = { Text(stringResource(R.string.notif_field_title_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_title_input")
                        )

                        OutlinedTextField(
                            value = draft.message,
                            onValueChange = { v ->
                                onUpdateDraft {
                                    it.copy(message = v.take(NotificationConstants.MAX_MESSAGE_LENGTH))
                                }
                            },
                            label = { Text(stringResource(R.string.notif_field_message)) },
                            placeholder = { Text(stringResource(R.string.notif_field_message_hint)) },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_message_input")
                        )

                        OutlinedTextField(
                            value = draft.releaseVersion,
                            onValueChange = { v ->
                                onUpdateDraft {
                                    it.copy(releaseVersion = v.take(NotificationConstants.MAX_VERSION_LENGTH))
                                }
                            },
                            label = { Text(stringResource(R.string.notif_field_version)) },
                            placeholder = { Text("1.4.0") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_version_input")
                        )

                        OutlinedTextField(
                            value = draft.updateInfo,
                            onValueChange = { v ->
                                onUpdateDraft {
                                    it.copy(updateInfo = v.take(NotificationConstants.MAX_UPDATE_INFO_LENGTH))
                                }
                            },
                            label = { Text(stringResource(R.string.notif_field_update_info)) },
                            placeholder = { Text(stringResource(R.string.notif_field_update_info_hint)) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_update_info_input")
                        )

                        OutlinedTextField(
                            value = draft.updateUrl,
                            onValueChange = { v ->
                                onUpdateDraft {
                                    it.copy(updateUrl = v.take(NotificationConstants.MAX_URL_LENGTH))
                                }
                            },
                            label = { Text(stringResource(R.string.notif_field_update_url)) },
                            placeholder = { Text("https://icfmusic.app/update") },
                            singleLine = true,
                            isError = !isUpdateUrlValid,
                            supportingText = if (!isUpdateUrlValid) {
                                { Text(stringResource(R.string.notif_https_required_error)) }
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_update_url_input")
                        )

                        OutlinedTextField(
                            value = draft.imageUrl,
                            onValueChange = { v ->
                                onUpdateDraft {
                                    it.copy(imageUrl = v.take(NotificationConstants.MAX_URL_LENGTH))
                                }
                            },
                            label = { Text(stringResource(R.string.notif_field_image_url)) },
                            placeholder = { Text("https://icfmusic.app/banner.png") },
                            singleLine = true,
                            isError = !isImageUrlValid,
                            supportingText = if (!isImageUrlValid) {
                                { Text(stringResource(R.string.notif_https_required_error)) }
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_image_url_input")
                        )
                    }
                }

                // Schedule Option Card
                item(key = "schedule_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(16.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.notif_schedule_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.notif_schedule_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = draft.scheduleEnabled,
                                    onCheckedChange = { enabled ->
                                        onUpdateDraft { it.copy(scheduleEnabled = enabled) }
                                    },
                                    modifier = Modifier.testTag("admin_schedule_switch")
                                )
                            }
                            if (draft.scheduleEnabled) {
                                val presets = listOf(15, 30, 60, 360, 1440)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    presets.forEach { mins ->
                                        val label = when {
                                            mins < 60 -> "${mins}m"
                                            else -> "${mins / 60}h"
                                        }
                                        FilterChip(
                                            selected = draft.scheduleDelayMinutes == mins,
                                            onClick = {
                                                onUpdateDraft { it.copy(scheduleDelayMinutes = mins) }
                                            },
                                            label = { Text("+$label") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Notification Preview Card
                item(key = "live_preview") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.notif_admin_preview_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    RoundedCornerShape(18.dp)
                                )
                                .testTag("admin_live_preview_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${stringResource(R.string.app_name)} • ${stringResource(draft.category.labelRes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (draft.releaseVersion.isNotBlank()) {
                                        Text(
                                            text = "v${draft.releaseVersion.trim()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = draft.title.ifBlank { stringResource(R.string.notif_field_title_hint) },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = draft.message.ifBlank { stringResource(R.string.notif_field_message_hint) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Inline Delivery Status Banner
                if (!lastDeliveryMessage.isNullOrBlank()) {
                    item(key = "delivery_status_banner") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = lastDeliveryMessage,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Send to All Users CTA Button
                item(key = "send_button") {
                    Button(
                        onClick = onSendNotification,
                        enabled = canSend,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("admin_send_notification_button")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = stringResource(R.string.notif_admin_sending))
                        } else {
                            Icon(
                                imageVector = if (draft.scheduleEnabled) {
                                    Icons.Filled.Schedule
                                } else {
                                    Icons.AutoMirrored.Filled.Send
                                },
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (draft.scheduleEnabled) {
                                    stringResource(R.string.notif_admin_schedule_button)
                                } else {
                                    stringResource(R.string.notif_admin_send_all_button)
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }
        } else {
            // Admin Notification History & Delivery Status Tab
            if (adminHistory.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.notif_admin_history_empty),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(adminHistory, key = { it.id }) { item ->
                        AdminHistoryCard(
                            announcement = item,
                            onDeleteClick = { deletingAnnouncement = item }
                        )
                    }
                }
            }
        }
    }

    deletingAnnouncement?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingAnnouncement = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(stringResource(R.string.notif_admin_delete_dialog_title)) },
            text = { Text(stringResource(R.string.notif_admin_delete_dialog_msg, target.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAnnouncement(target.id)
                        deletingAnnouncement = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAnnouncement = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun AdminHistoryCard(
    announcement: CloudAnnouncement,
    onDeleteClick: () -> Unit
) {
    val category = remember(announcement.category) {
        NotificationCategory.fromWire(announcement.category)
    }
    val status = remember(announcement.deliveryStatus) {
        DeliveryStatus.fromWire(announcement.deliveryStatus)
    }
    val dateLabel = remember(announcement.createdAt) {
        val date = announcement.createdAt ?: Date()
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(category.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (status) {
                            DeliveryStatus.SENT -> Color(0xFF1B5E20).copy(alpha = 0.25f)
                            DeliveryStatus.SCHEDULED -> MaterialTheme.colorScheme.secondaryContainer
                            DeliveryStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                            DeliveryStatus.QUEUED -> MaterialTheme.colorScheme.tertiaryContainer
                        }
                    ) {
                        Text(
                            text = stringResource(status.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = when (status) {
                                DeliveryStatus.SENT -> Color(0xFF66BB6A)
                                DeliveryStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = announcement.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = announcement.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(
                        R.string.notif_admin_delivery_stats,
                        announcement.deliveredCount,
                        announcement.failedTokenCount
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
