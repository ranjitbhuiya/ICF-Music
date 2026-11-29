package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.ProfilePhotoStorageManager
import com.example.profile.ActiveProfileUiState
import com.example.profile.ProfileValidators
import com.example.profile.UsernameValidationResult
import com.example.ui.components.ProfileAvatarWithBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorScreen(
    isGoogleProfile: Boolean,
    profileState: ActiveProfileUiState,
    draftPhotoPath: String?,
    onBack: () -> Unit,
    onRequestCropPhoto: (Uri) -> Unit,
    onClearDraftPhoto: () -> Unit,
    onSaveLocalProfile: (
        fullName: String,
        username: String,
        dobEpochMs: Long,
        city: String,
        photoPath: String?
    ) -> Unit,
    onSaveGoogleProfile: (
        fullName: String,
        username: String,
        dobEpochMs: Long,
        city: String
    ) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val existingLocal = profileState.localProfile
    val initialFullName = if (isGoogleProfile) {
        profileState.googleFullName.orEmpty()
    } else {
        existingLocal?.fullName.orEmpty()
    }
    val initialUsername = if (isGoogleProfile) {
        profileState.googleUsername
    } else {
        existingLocal?.username.orEmpty()
    }
    val initialDob = if (isGoogleProfile) {
        profileState.googleDobEpochMs
    } else {
        existingLocal?.dobEpochMs ?: 0L
    }
    val initialCity = if (isGoogleProfile) {
        profileState.googleCity
    } else {
        existingLocal?.city.orEmpty()
    }

    var fullName by rememberSaveable(isGoogleProfile, existingLocal?.id) {
        mutableStateOf(initialFullName)
    }
    var username by rememberSaveable(isGoogleProfile, existingLocal?.id) {
        mutableStateOf(initialUsername)
    }
    var dobEpochMs by rememberSaveable(isGoogleProfile, existingLocal?.id) {
        mutableLongStateOf(initialDob)
    }
    var city by rememberSaveable(isGoogleProfile, existingLocal?.id) {
        mutableStateOf(initialCity)
    }
    var showDobPicker by remember { mutableStateOf(false) }
    var showValidationErrors by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val effectivePhotoPath = draftPhotoPath ?: if (isGoogleProfile) {
        profileState.googleLocalPhotoPath
    } else {
        existingLocal?.photoPath
    }
    val remotePhotoUrl = if (isGoogleProfile) profileState.effectiveRemotePhotoUrl else null

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onRequestCropPhoto(uri)
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (success && captured != null) {
            onRequestCropPhoto(captured)
        } else {
            ProfilePhotoStorageManager.cleanupTempCameraFile(context)
        }
    }

    val launchCamera: () -> Unit = {
        runCatching {
            val (captureUri, _) = ProfilePhotoStorageManager.createCameraCaptureUri(context)
            pendingCameraUri = captureUri
            cameraCaptureLauncher.launch(captureUri)
        }.onFailure {
            pendingCameraUri = null
            ProfilePhotoStorageManager.cleanupTempCameraFile(context)
            onMessage(context.getString(R.string.profile_photo_no_camera))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera()
        else onMessage(context.getString(R.string.profile_photo_camera_perm))
    }

    val startCameraFlow: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCamera()
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val isFullNameValid = ProfileValidators.isValidFullName(fullName)
    val usernameValidation = remember(username, isGoogleProfile, profileState.registeredLocalUsernames, existingLocal?.username) {
        if (isGoogleProfile) {
            ProfileValidators.validateOptionalGoogleUsername(username)
        } else {
            ProfileValidators.validateLocalUsername(
                raw = username,
                existingTakenUsernames = profileState.registeredLocalUsernames,
                currentProfileUsername = existingLocal?.username
            )
        }
    }
    val isUsernameValid = usernameValidation == UsernameValidationResult.Valid
    val canSubmit = isFullNameValid && isUsernameValid && !profileState.isSavingProfile

    val screenTitle = when {
        isGoogleProfile -> stringResource(R.string.profile_editor_edit_google_title)
        existingLocal?.isConfigured == true -> stringResource(R.string.profile_editor_edit_local_title)
        else -> stringResource(R.string.profile_editor_create_local_title)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding()
            .testTag("profile_editor_screen")
    ) {
        // Top Bar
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
                    .testTag("profile_editor_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = screenTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (isGoogleProfile) {
                        if (profileState.isVerifiedOwner) {
                            stringResource(R.string.profile_badge_verified_owner)
                        } else {
                            stringResource(R.string.profile_badge_google)
                        }
                    } else {
                        stringResource(R.string.profile_badge_local)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isGoogleProfile && profileState.isVerifiedOwner) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("profile_editor_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Avatar Upload & Crop Card
            item(key = "avatar_picker") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatarWithBadge(
                            listenerName = fullName.ifBlank { profileState.effectiveFullName },
                            profilePhotoPath = effectivePhotoPath,
                            remotePhotoUrl = remotePhotoUrl,
                            size = 92.dp,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("profile_editor_gallery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (effectivePhotoPath != null) {
                                        stringResource(R.string.profile_editor_photo_change)
                                    } else {
                                        stringResource(R.string.profile_editor_photo_cta)
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = startCameraFlow,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("profile_editor_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = stringResource(R.string.profile_photo_camera),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (!isGoogleProfile && effectivePhotoPath != null) {
                            TextButton(
                                onClick = onClearDraftPhoto,
                                modifier = Modifier.testTag("profile_editor_remove_photo_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_photo_remove),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Verified Google Email (Read-only info pill when editing Google profile)
            if (isGoogleProfile && !profileState.googleEmail.isNullOrBlank()) {
                item(key = "google_email_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (profileState.isVerifiedOwner) Icons.Filled.VerifiedUser else Icons.Filled.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.profile_editor_google_email_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = profileState.googleEmail,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Full Name
            item(key = "field_fullname") {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { if (it.length <= ProfileValidators.MAX_FULL_NAME_LENGTH) fullName = it },
                    label = { Text(stringResource(R.string.profile_editor_fullname_label)) },
                    placeholder = { Text(stringResource(R.string.profile_editor_fullname_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    isError = showValidationErrors && !isFullNameValid,
                    supportingText = if (showValidationErrors && !isFullNameValid) {
                        { Text(stringResource(R.string.profile_editor_fullname_err)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_editor_fullname_input")
                )
            }

            // Username
            item(key = "field_username") {
                val usernameErrorText = when (usernameValidation) {
                    UsernameValidationResult.Valid -> null
                    UsernameValidationResult.Blank -> stringResource(R.string.profile_editor_username_err_blank)
                    UsernameValidationResult.TooShortOrLong -> stringResource(R.string.profile_editor_username_err_length)
                    UsernameValidationResult.InvalidCharacters -> stringResource(R.string.profile_editor_username_err_chars)
                    UsernameValidationResult.AlreadyTaken -> stringResource(R.string.profile_editor_username_err_taken)
                }
                val displayUsernameError = usernameErrorText != null && (showValidationErrors || username.isNotBlank())

                OutlinedTextField(
                    value = username,
                    onValueChange = { raw ->
                        if (raw.length <= ProfileValidators.MAX_USERNAME_LENGTH) {
                            username = raw.replace(" ", "")
                        }
                    },
                    label = {
                        Text(
                            text = if (isGoogleProfile) {
                                stringResource(R.string.profile_editor_username_optional_label)
                            } else {
                                stringResource(R.string.profile_editor_username_label)
                            }
                        )
                    },
                    placeholder = { Text(stringResource(R.string.profile_editor_username_hint)) },
                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                    singleLine = true,
                    isError = displayUsernameError,
                    supportingText = {
                        Text(
                            text = if (displayUsernameError && usernameErrorText != null) {
                                usernameErrorText
                            } else {
                                stringResource(R.string.profile_editor_username_helper)
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_editor_username_input")
                )
            }

            // Date of Birth (Date Picker Trigger)
            item(key = "field_dob") {
                val formattedDob = remember(dobEpochMs) { ProfileValidators.formatDobDisplay(dobEpochMs) }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .clickable { showDobPicker = true }
                        .testTag("profile_editor_dob_picker_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cake,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profile_editor_dob_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formattedDob.ifBlank { stringResource(R.string.profile_editor_dob_hint) },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (formattedDob.isNotBlank()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (dobEpochMs > 0L) {
                            IconButton(
                                onClick = { dobEpochMs = 0L },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("profile_editor_dob_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.profile_editor_dob_clear),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // City
            item(key = "field_city") {
                OutlinedTextField(
                    value = city,
                    onValueChange = { if (it.length <= ProfileValidators.MAX_CITY_LENGTH) city = it },
                    label = { Text(stringResource(R.string.profile_editor_city_label)) },
                    placeholder = { Text(stringResource(R.string.profile_editor_city_hint)) },
                    leadingIcon = { Icon(Icons.Filled.LocationCity, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_editor_city_input")
                )
            }

            // Save Button
            item(key = "save_action") {
                Button(
                    onClick = {
                        showValidationErrors = true
                        if (canSubmit) {
                            if (isGoogleProfile) {
                                onSaveGoogleProfile(
                                    fullName.trim(),
                                    ProfileValidators.normalizeUsername(username),
                                    dobEpochMs,
                                    city.trim()
                                )
                            } else {
                                onSaveLocalProfile(
                                    fullName.trim(),
                                    ProfileValidators.normalizeUsername(username),
                                    dobEpochMs,
                                    city.trim(),
                                    effectivePhotoPath
                                )
                            }
                        }
                    },
                    enabled = !profileState.isSavingProfile,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("profile_editor_save_button")
                ) {
                    if (profileState.isSavingProfile) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isGoogleProfile || existingLocal?.isConfigured == true) {
                                stringResource(R.string.profile_editor_save_changes)
                            } else {
                                stringResource(R.string.profile_editor_save_local)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showDobPicker) {
        val nowMs = remember { System.currentTimeMillis() }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dobEpochMs.takeIf { it > 0L },
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis in ProfileValidators.MIN_DOB_EPOCH_MS..nowMs
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDobPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { dobEpochMs = it }
                        showDobPicker = false
                    },
                    modifier = Modifier.testTag("profile_dob_confirm_button")
                ) {
                    Text(stringResource(R.string.profile_editor_dob_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDobPicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
