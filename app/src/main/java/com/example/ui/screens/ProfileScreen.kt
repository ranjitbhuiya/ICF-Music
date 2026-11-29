package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.local.ProfilePhotoStorageManager
import com.example.localization.LanguageManager
import com.example.model.AccentPreset
import com.example.model.AppPreferences
import com.example.model.AppThemeMode
import com.example.model.PlaybackUiState
import com.example.model.SortOption
import com.example.profile.ActiveProfileUiState
import com.example.profile.ProfileAccountMode
import com.example.profile.ProfileValidators
import com.example.ui.components.IcfBrandLogo
import com.example.ui.components.ProfileAvatarWithBadge
import com.example.ui.components.ProfilePhotoOptionsSheet
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldWave
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RoyalPurple

@Composable
fun ProfileScreen(
    preferences: AppPreferences,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    totalSongsCount: Int,
    favoritesCount: Int,
    playlistsCount: Int,
    recentHistoryCount: Int,
    onUpdateListenerName: (String) -> Unit,
    onOpenPhotoViewer: () -> Unit,
    onOpenPhotoCropper: (Uri) -> Unit,
    onRemoveProfilePhoto: () -> Unit,
    onProfileMessage: (String) -> Unit,
    openPhotoMenuSignal: Int = 0,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onToggleAutoScan: (Boolean) -> Unit,
    onRescanMusic: () -> Unit,
    onRequestOrOpenPermissions: () -> Unit,
    onSelectDefaultSort: (SortOption) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenRecentHistory: () -> Unit,
    onClearPlayHistory: () -> Unit,
    onOpenQuickShare: () -> Unit,
    onOpenLanguageSettings: () -> Unit = {},
    unreadNotificationsCount: Int = 0,
    isVerifiedOwner: Boolean = false,
    onOpenNotifications: () -> Unit = {},
    onOpenOwnerAdminPanel: () -> Unit = {},
    onOpenOwnerPlayStudio: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    profileState: ActiveProfileUiState = ActiveProfileUiState(),
    onOpenCreateLocalProfile: () -> Unit = {},
    onOpenEditProfile: (isGoogleProfile: Boolean) -> Unit = {},
    onContinueWithGoogle: () -> Unit = {},
    onSwitchGoogleAccount: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onDeleteLocalProfile: () -> Unit = {},
    onDeleteCloudAccount: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showPhotoMenu by remember { mutableStateOf(false) }
    var showDeleteLocalDialog by remember { mutableStateOf(false) }
    var showDeleteCloudDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val selectedLanguage = remember(preferences.appLanguageTag) {
        LanguageManager.findLanguage(preferences.appLanguageTag)
    }
    val systemResolvedLanguageLabel = remember(preferences.appLanguageTag) {
        val systemLocale = LanguageManager.resolveEffectiveLocale(LanguageManager.SYSTEM_DEFAULT_TAG)
        LanguageManager.findLanguage(systemLocale.toLanguageTag())?.nativeName
            ?: systemLocale.getDisplayLanguage(systemLocale).replaceFirstChar { it.uppercase() }
    }

    LaunchedEffect(openPhotoMenuSignal) {
        if (openPhotoMenuSignal > 0) {
            showPhotoMenu = true
        }
    }

    val effectivePhotoPath = profileState.effectiveLocalPhotoPath ?: preferences.profilePhotoPath
    val effectiveRemotePhotoUrl = profileState.effectiveRemotePhotoUrl
    val hasValidLocalPhoto = remember(effectivePhotoPath) {
        ProfilePhotoStorageManager.isValidExistingPhoto(effectivePhotoPath)
    }
    val hasCustomPhotoToRemove = if (profileState.isGoogleConnected) {
        hasValidLocalPhoto || !profileState.googleCustomPhotoUrl.isNullOrBlank()
    } else {
        hasValidLocalPhoto
    }
    val ownerAccessGranted = isVerifiedOwner || profileState.isVerifiedOwner

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onOpenPhotoCropper(uri)
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        pendingCameraUri = null
        if (success && capturedUri != null) {
            onOpenPhotoCropper(capturedUri)
        } else {
            ProfilePhotoStorageManager.cleanupTempCameraFile(context)
        }
    }

    val launchSystemCamera: () -> Unit = {
        runCatching {
            val (captureUri, _) = ProfilePhotoStorageManager.createCameraCaptureUri(context)
            pendingCameraUri = captureUri
            cameraCaptureLauncher.launch(captureUri)
        }.onFailure {
            pendingCameraUri = null
            ProfilePhotoStorageManager.cleanupTempCameraFile(context)
            onProfileMessage(context.getString(R.string.profile_photo_no_camera))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSystemCamera()
        } else {
            onProfileMessage(context.getString(R.string.profile_photo_camera_perm))
        }
    }

    val startTakePhotoFlow: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchSystemCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("profile_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.nav_profile),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("profile_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Session Expired Notice Banner (when Google session expires/revoked)
            if (profileState.sessionExpiredNotice) {
                item(key = "session_expired_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                            .testTag("profile_session_expired_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.profile_session_expired_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.profile_session_expired_msg),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = onContinueWithGoogle,
                                enabled = !profileState.isAuthLoading
                            ) {
                                Text(stringResource(R.string.profile_session_signin_again))
                            }
                        }
                    }
                }
            }

            // Profile Header Card: Two Login Options (NONE) OR Active Local Profile OR Active Google Profile
            item(key = "profile_identity_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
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
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            RoundedCornerShape(22.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (profileState.mode) {
                            ProfileAccountMode.NONE -> {
                                // Two-option Profile Setup Card
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AccountCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.profile_setup_title),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.testTag("profile_setup_header")
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = stringResource(R.string.profile_setup_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Option A: Create Local Profile
                                OutlinedButton(
                                    onClick = onOpenCreateLocalProfile,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("profile_create_local_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.profile_option_local_title),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                // Option B: Continue with Google
                                Button(
                                    onClick = onContinueWithGoogle,
                                    enabled = !profileState.isAuthLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("profile_continue_google_button")
                                ) {
                                    if (profileState.isAuthLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Login,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.profile_option_google_title),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            ProfileAccountMode.LOCAL -> {
                                val local = profileState.localProfile
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ProfileAvatarWithBadge(
                                        listenerName = profileState.effectiveFullName,
                                        profilePhotoPath = effectivePhotoPath,
                                        onClick = { showPhotoMenu = true }
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profileState.effectiveFullName,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("profile_listener_name")
                                        )
                                        if (!local?.username.isNullOrBlank()) {
                                            Text(
                                                text = "@${local?.username}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.testTag("profile_username_label")
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.profile_badge_local),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("profile_local_offline_badge")
                                        )
                                    }
                                    IconButton(
                                        onClick = { onOpenEditProfile(false) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("profile_edit_profile_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = stringResource(R.string.profile_edit_profile),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // City & DOB metadata pills
                                val dobFormatted = ProfileValidators.formatDobDisplay(local?.dobEpochMs ?: 0L)
                                if (!local?.city.isNullOrBlank() || dobFormatted.isNotBlank()) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!local?.city.isNullOrBlank()) {
                                            ProfileMetaChip(
                                                icon = Icons.Filled.LocationCity,
                                                text = local?.city.orEmpty()
                                            )
                                        }
                                        if (dobFormatted.isNotBlank()) {
                                            ProfileMetaChip(
                                                icon = Icons.Filled.Cake,
                                                text = dobFormatted
                                            )
                                        }
                                    }
                                }

                                // Option to Connect Google Account anytime
                                Button(
                                    onClick = onContinueWithGoogle,
                                    enabled = !profileState.isAuthLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("profile_continue_google_button")
                                ) {
                                    if (profileState.isAuthLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Login,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.profile_connect_google),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            ProfileAccountMode.GOOGLE -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ProfileAvatarWithBadge(
                                        listenerName = profileState.effectiveFullName,
                                        profilePhotoPath = effectivePhotoPath,
                                        remotePhotoUrl = effectiveRemotePhotoUrl,
                                        onClick = { showPhotoMenu = true }
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profileState.effectiveFullName,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("profile_listener_name")
                                        )
                                        if (!profileState.googleEmail.isNullOrBlank()) {
                                            Text(
                                                text = profileState.googleEmail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("profile_google_email_label")
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = if (ownerAccessGranted) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            },
                                            modifier = Modifier.testTag(
                                                if (ownerAccessGranted) "profile_owner_badge" else "profile_google_badge"
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (ownerAccessGranted) {
                                                    Icon(
                                                        imageVector = Icons.Filled.VerifiedUser,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (ownerAccessGranted) {
                                                        stringResource(R.string.profile_badge_verified_owner)
                                                    } else {
                                                        stringResource(R.string.profile_badge_google)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (ownerAccessGranted) {
                                                        Color.White
                                                    } else {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { onOpenEditProfile(true) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("profile_edit_profile_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = stringResource(R.string.profile_edit_profile),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // Optional username, city & DOB chips
                                val dobFormatted = ProfileValidators.formatDobDisplay(profileState.googleDobEpochMs)
                                if (profileState.googleUsername.isNotBlank() ||
                                    profileState.googleCity.isNotBlank() ||
                                    dobFormatted.isNotBlank()
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (profileState.googleUsername.isNotBlank()) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                Text(
                                                    text = "@${profileState.googleUsername}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        if (profileState.googleCity.isNotBlank()) {
                                            ProfileMetaChip(
                                                icon = Icons.Filled.LocationCity,
                                                text = profileState.googleCity
                                            )
                                        }
                                        if (dobFormatted.isNotBlank()) {
                                            ProfileMetaChip(
                                                icon = Icons.Filled.Cake,
                                                text = dobFormatted
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ProfileStatPill(value = "$totalSongsCount", label = stringResource(R.string.tab_songs))
                            ProfileStatPill(value = "$favoritesCount", label = stringResource(R.string.tab_favorites))
                            ProfileStatPill(value = "$playlistsCount", label = stringResource(R.string.tab_playlists))
                            ProfileStatPill(value = "$recentHistoryCount", label = stringResource(R.string.profile_stat_played))
                        }
                    }
                }
            }

            // Account Management Section (when Local or Google Profile is active)
            if (profileState.mode != ProfileAccountMode.NONE) {
                item(key = "sec_account_management") {
                    ProfileSectionCard(title = stringResource(R.string.profile_section_account)) {
                        ProfileSettingsRow(
                            icon = Icons.Filled.Edit,
                            title = stringResource(R.string.profile_edit_profile),
                            subtitle = if (profileState.isGoogleConnected) {
                                profileState.googleEmail ?: stringResource(R.string.profile_badge_google)
                            } else {
                                stringResource(R.string.profile_badge_local)
                            },
                            trailing = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { onOpenEditProfile(profileState.isGoogleConnected) },
                            testTag = "profile_manage_edit_row"
                        )
                        if (profileState.isGoogleConnected) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileSettingsRow(
                                icon = Icons.Filled.SwitchAccount,
                                title = stringResource(R.string.profile_switch_google),
                                subtitle = stringResource(R.string.profile_option_google_desc),
                                onClick = onSwitchGoogleAccount,
                                testTag = "profile_switch_google_button"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileSettingsRow(
                                icon = Icons.Filled.Logout,
                                title = stringResource(R.string.profile_sign_out),
                                subtitle = profileState.googleEmail.orEmpty(),
                                onClick = onSignOutGoogle,
                                testTag = "profile_sign_out_button"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileSettingsRow(
                                icon = Icons.Filled.DeleteForever,
                                title = stringResource(R.string.profile_delete_account),
                                subtitle = stringResource(R.string.profile_delete_cloud_dialog_title),
                                onClick = { showDeleteCloudDialog = true },
                                testTag = "profile_delete_account_button"
                            )
                        } else {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileSettingsRow(
                                icon = Icons.Filled.DeleteForever,
                                title = stringResource(R.string.profile_delete_local),
                                subtitle = stringResource(R.string.profile_delete_local_dialog_title),
                                onClick = { showDeleteLocalDialog = true },
                                testTag = "profile_delete_local_button"
                            )
                        }
                    }
                }
            }

            // ICF Music Brand & Quick Share Entry Card (100% Offline)
            item(key = "icf_domain_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            RoundedCornerShape(18.dp)
                        )
                        .clickable(onClick = onOpenQuickShare)
                        .testTag("profile_quick_share_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IcfBrandLogo(size = 44.dp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.icf_domain_label),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.profile_offline_version_badge, BuildConfig.VERSION_NAME),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = stringResource(R.string.icf_domain_future_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.quick_share_title),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Notifications & Official Updates
            item(key = "sec_notifications") {
                ProfileSectionCard(title = stringResource(R.string.settings_section_notifications)) {
                    ProfileSettingsRow(
                        icon = Icons.Filled.Notifications,
                        title = stringResource(R.string.settings_notifications_title),
                        subtitle = if (unreadNotificationsCount > 0) {
                            stringResource(R.string.settings_notifications_unread_sub, unreadNotificationsCount)
                        } else {
                            stringResource(R.string.settings_notifications_all_read_sub)
                        },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (unreadNotificationsCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Text(
                                            text = unreadNotificationsCount.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        onClick = onOpenNotifications,
                        testTag = "settings_notifications_button"
                    )
                    if (ownerAccessGranted) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ProfileSettingsRow(
                            icon = Icons.Filled.AdminPanelSettings,
                            title = stringResource(R.string.settings_owner_admin_title),
                            subtitle = stringResource(R.string.settings_owner_admin_sub),
                            trailing = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = onOpenOwnerAdminPanel,
                            testTag = "settings_owner_admin_button"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ProfileSettingsRow(
                            icon = Icons.Filled.PlayCircle,
                            title = stringResource(R.string.settings_owner_play_cms_title),
                            subtitle = stringResource(R.string.settings_owner_play_cms_sub),
                            trailing = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = onOpenOwnerPlayStudio,
                            testTag = "settings_owner_play_cms_button"
                        )
                    }
                }
            }

            // Theme, Language & Appearance Settings
            item(key = "sec_appearance") {
                val appLanguageSubtitle = if (selectedLanguage != null) {
                    if (selectedLanguage.nativeName == selectedLanguage.englishName) {
                        "${selectedLanguage.flagEmoji} ${selectedLanguage.nativeName}"
                    } else {
                        "${selectedLanguage.flagEmoji} ${selectedLanguage.nativeName} • ${selectedLanguage.englishName}"
                    }
                } else {
                    stringResource(R.string.settings_app_language_subtitle_system, systemResolvedLanguageLabel)
                }

                ProfileSectionCard(title = stringResource(R.string.settings_section_appearance)) {
                    ProfileSettingsRow(
                        icon = Icons.Filled.Language,
                        title = stringResource(R.string.settings_app_language),
                        subtitle = appLanguageSubtitle,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = onOpenLanguageSettings,
                        testTag = "settings_app_language_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.DarkMode,
                        title = stringResource(R.string.settings_dark_mode),
                        subtitle = if (preferences.themeMode.isDarkPreference) {
                            stringResource(R.string.settings_enabled)
                        } else {
                            stringResource(R.string.settings_disabled)
                        },
                        trailing = {
                            Switch(
                                checked = preferences.themeMode.isDarkPreference,
                                onCheckedChange = onToggleDarkMode,
                                modifier = Modifier.testTag("settings_dark_mode_switch")
                            )
                        },
                        onClick = { onToggleDarkMode(!preferences.themeMode.isDarkPreference) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.Palette,
                        title = stringResource(R.string.settings_app_theme),
                        subtitle = stringResource(preferences.themeMode.labelRes),
                        onClick = { showThemeDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = stringResource(R.string.settings_accent_color),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AccentPreset.entries.forEach { preset ->
                                val swatchColor = when (preset) {
                                    AccentPreset.ROYAL_PURPLE -> RoyalPurple
                                    AccentPreset.ELECTRIC_BLUE -> ElectricBlue
                                    AccentPreset.CYAN_PULSE -> CyanPulse
                                    AccentPreset.EMERALD_WAVE -> EmeraldWave
                                }
                                val selected = preferences.accentPreset == preset
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) Color.White else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectAccent(preset) }
                                        .testTag("accent_${preset.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = stringResource(preset.labelRes),
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Music Scanning & Audio Permissions
            item(key = "sec_scanning") {
                ProfileSectionCard(title = stringResource(R.string.settings_section_library)) {
                    ProfileSettingsRow(
                        icon = Icons.Filled.Autorenew,
                        title = stringResource(R.string.settings_auto_refresh),
                        subtitle = if (preferences.autoScanOnLaunch) {
                            stringResource(R.string.settings_auto_refresh_on)
                        } else {
                            stringResource(R.string.settings_auto_refresh_off)
                        },
                        trailing = {
                            Switch(
                                checked = preferences.autoScanOnLaunch,
                                onCheckedChange = onToggleAutoScan,
                                modifier = Modifier.testTag("settings_autoscan_switch")
                            )
                        },
                        onClick = { onToggleAutoScan(!preferences.autoScanOnLaunch) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.Refresh,
                        title = stringResource(R.string.action_rescan_music),
                        subtitle = if (isScanning) {
                            stringResource(R.string.settings_scanning_storage)
                        } else {
                            stringResource(R.string.settings_tracks_indexed, totalSongsCount)
                        },
                        trailing = {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        },
                        onClick = onRescanMusic,
                        testTag = "settings_rescan_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.Download,
                        title = stringResource(R.string.nav_downloads),
                        subtitle = stringResource(R.string.downloads_subtitle),
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = onOpenDownloads,
                        testTag = "settings_downloads_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.FolderOpen,
                        title = stringResource(R.string.settings_audio_permissions),
                        subtitle = if (hasAudioPermission) {
                            stringResource(R.string.settings_permission_granted)
                        } else {
                            stringResource(R.string.settings_permission_denied)
                        },
                        onClick = onRequestOrOpenPermissions,
                        testTag = "settings_permissions_button"
                    )
                }
            }

            // Playback Settings & History
            item(key = "sec_playback") {
                ProfileSectionCard(title = stringResource(R.string.settings_section_playback)) {
                    ProfileSettingsRow(
                        icon = Icons.AutoMirrored.Filled.Sort,
                        title = stringResource(R.string.settings_default_sorting),
                        subtitle = stringResource(preferences.defaultSort.labelRes),
                        onClick = { showSortDialog = true },
                        testTag = "settings_default_sort_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.Shuffle,
                        title = stringResource(R.string.settings_shuffle_playback),
                        subtitle = if (playbackState.shuffleEnabled) {
                            stringResource(R.string.settings_on)
                        } else {
                            stringResource(R.string.settings_off)
                        },
                        trailing = {
                            Switch(
                                checked = playbackState.shuffleEnabled,
                                onCheckedChange = { onToggleShuffle() }
                            )
                        },
                        onClick = onToggleShuffle
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.Repeat,
                        title = stringResource(R.string.settings_repeat_mode),
                        subtitle = stringResource(playbackState.repeatMode.labelRes),
                        onClick = onCycleRepeat
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.History,
                        title = stringResource(R.string.settings_recent_history),
                        subtitle = stringResource(R.string.settings_recent_history_count, recentHistoryCount),
                        onClick = onOpenRecentHistory,
                        testTag = "settings_recent_history_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileSettingsRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = stringResource(R.string.settings_clear_history),
                        subtitle = stringResource(R.string.settings_clear_history_sub),
                        onClick = { showClearHistoryDialog = true },
                        testTag = "settings_clear_history_button"
                    )
                }
            }

            // About ICF Music
            item(key = "sec_about") {
                ProfileSectionCard(title = stringResource(R.string.settings_section_about)) {
                    ProfileSettingsRow(
                        icon = Icons.Filled.PrivacyTip,
                        title = stringResource(R.string.settings_privacy_policy),
                        subtitle = stringResource(R.string.settings_privacy_policy_sub),
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { showPrivacyPolicyDialog = true },
                        testTag = "settings_privacy_policy_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(
                                R.string.about_app_version_header,
                                stringResource(R.string.app_name),
                                stringResource(R.string.app_version_label)
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.about_offline_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.about_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.settings_supported_formats),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showEditNameDialog) {
        var nameInput by remember(preferences.listenerName) { mutableStateOf(preferences.listenerName) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.dialog_edit_name_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.dialog_display_name_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_display_name_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = nameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onUpdateListenerName(trimmed)
                            showEditNameDialog = false
                        }
                    },
                    enabled = nameInput.trim().isNotEmpty()
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.dialog_choose_theme_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    AppThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectThemeMode(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferences.themeMode == mode,
                                onClick = {
                                    onSelectThemeMode(mode)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(mode.labelRes),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = stringResource(mode.subtitleRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showSortDialog) {
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.dialog_default_sort_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    SortOption.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectDefaultSort(option)
                                    showSortDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferences.defaultSort == option,
                                onClick = {
                                    onSelectDefaultSort(option)
                                    showSortDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSortDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.dialog_clear_history_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_clear_history_msg),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearPlayHistory()
                        showClearHistoryDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.privacy_policy_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.privacy_policy_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyPolicyDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showDeleteLocalDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteLocalDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.profile_delete_local_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.profile_delete_local_dialog_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteLocalDialog = false
                        onDeleteLocalProfile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteLocalDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDeleteCloudDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteCloudDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.profile_delete_cloud_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.profile_delete_cloud_dialog_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteCloudDialog = false
                        onDeleteCloudAccount()
                    },
                    enabled = !profileState.isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCloudDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showPhotoMenu) {
        ProfilePhotoOptionsSheet(
            hasProfilePhoto = hasCustomPhotoToRemove,
            onDismiss = { showPhotoMenu = false },
            onViewPhoto = onOpenPhotoViewer,
            onUploadFromGallery = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onTakePhoto = startTakePhotoFlow,
            onRemovePhoto = onRemoveProfilePhoto,
            subtitleText = if (profileState.isGoogleConnected) {
                stringResource(R.string.profile_photo_google_note)
            } else {
                stringResource(R.string.profile_photo_offline_note)
            },
            removeLabelText = if (profileState.isGoogleConnected) {
                stringResource(R.string.profile_photo_revert_google)
            } else {
                stringResource(R.string.profile_photo_remove)
            }
        )
    }
}

@Composable
private fun ProfileMetaChip(
    icon: ImageVector,
    text: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProfileStatPill(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProfileSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun ProfileSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .let { if (testTag != null) it.testTag(testTag) else it }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}
