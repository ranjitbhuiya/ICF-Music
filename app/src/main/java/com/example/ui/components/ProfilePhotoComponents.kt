package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.ProfilePhotoStorageManager
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.max
import kotlin.math.min

@Composable
fun ProfileAvatarWithBadge(
    listenerName: String,
    profilePhotoPath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
    remotePhotoUrl: String? = null,
    showCameraBadge: Boolean = true
) {
    val context = LocalContext.current
    val initial = listenerName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "I"
    val hasValidFile = remember(profilePhotoPath) {
        ProfilePhotoStorageManager.isValidExistingPhoto(profilePhotoPath)
    }
    val validRemoteUrl = remember(remotePhotoUrl) {
        remotePhotoUrl?.trim()?.takeIf { it.startsWith("https://") }
    }
    val imageData: Any? = when {
        hasValidFile && profilePhotoPath != null -> File(profilePhotoPath)
        validRemoteUrl != null -> validRemoteUrl
        else -> null
    }

    Box(
        modifier = modifier
            .size(size)
            .clickable(onClick = onClick)
            .testTag("profile_avatar_button"),
        contentAlignment = Alignment.Center
    ) {
        if (imageData != null) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageData)
                    .crossfade(250)
                    .build(),
                contentDescription = stringResource(R.string.cd_profile_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), CircleShape),
                loading = {
                    DefaultInitialAvatarCircle(initial = initial)
                },
                error = {
                    DefaultInitialAvatarCircle(initial = initial)
                }
            )
        } else {
            DefaultInitialAvatarCircle(initial = initial)
        }

        // Subtle camera edit badge
        if (showCameraBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun DefaultInitialAvatarCircle(initial: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilePhotoOptionsSheet(
    hasProfilePhoto: Boolean,
    onDismiss: () -> Unit,
    onViewPhoto: () -> Unit,
    onUploadFromGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    subtitleText: String? = null,
    removeLabelText: String? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
                .testTag("profile_photo_menu_sheet")
        ) {
            Text(
                text = stringResource(R.string.profile_photo_menu_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)
            )
            Text(
                text = subtitleText ?: stringResource(R.string.profile_photo_offline_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 22.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))

            ProfilePhotoSheetRow(
                icon = Icons.Filled.Visibility,
                label = stringResource(R.string.profile_photo_view),
                tint = MaterialTheme.colorScheme.primary,
                onClick = {
                    onDismiss()
                    onViewPhoto()
                },
                testTag = "profile_photo_option_view"
            )
            ProfilePhotoSheetRow(
                icon = Icons.Filled.PhotoLibrary,
                label = stringResource(R.string.profile_photo_gallery),
                tint = MaterialTheme.colorScheme.primary,
                onClick = {
                    onDismiss()
                    onUploadFromGallery()
                },
                testTag = "profile_photo_option_gallery"
            )
            ProfilePhotoSheetRow(
                icon = Icons.Filled.CameraAlt,
                label = stringResource(R.string.profile_photo_camera),
                tint = MaterialTheme.colorScheme.secondary,
                onClick = {
                    onDismiss()
                    onTakePhoto()
                },
                testTag = "profile_photo_option_camera"
            )
            ProfilePhotoSheetRow(
                icon = Icons.Filled.DeleteOutline,
                label = removeLabelText ?: stringResource(R.string.profile_photo_remove),
                tint = MaterialTheme.colorScheme.error,
                enabled = hasProfilePhoto,
                onClick = {
                    onDismiss()
                    onRemovePhoto()
                },
                testTag = "profile_photo_option_remove"
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            ProfilePhotoSheetRow(
                icon = Icons.Filled.Close,
                label = stringResource(R.string.action_cancel),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onDismiss,
                testTag = "profile_photo_option_cancel"
            )
        }
    }
}

@Composable
private fun ProfilePhotoSheetRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (tint == MaterialTheme.colorScheme.error && enabled) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
fun ProfilePhotoViewerOverlay(
    listenerName: String,
    profilePhotoPath: String?,
    onDismiss: () -> Unit,
    onChangePhoto: () -> Unit,
    remotePhotoUrl: String? = null
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val initial = listenerName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "I"
    val hasValidFile = remember(profilePhotoPath) {
        ProfilePhotoStorageManager.isValidExistingPhoto(profilePhotoPath)
    }
    val validRemoteUrl = remember(remotePhotoUrl) {
        remotePhotoUrl?.trim()?.takeIf { it.startsWith("https://") }
    }
    val imageData: Any? = when {
        hasValidFile && profilePhotoPath != null -> File(profilePhotoPath)
        validRemoteUrl != null -> validRemoteUrl
        else -> null
    }
    val hasZoomableImage = imageData != null
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    Scaffold(
        containerColor = Color(0xFF050508),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_photo_viewer_dialog"),
        topBar = {
            Surface(
                color = Color(0xFF0A0910),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White
                        )
                    }
                    Text(
                        text = listenerName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    TextButton(
                        onClick = {
                            onDismiss()
                            onChangePhoto()
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_change), color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .clipToBounds()
                .pointerInput(hasZoomableImage) {
                    if (hasZoomableImage) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            val newZoom = (zoom * zoomChange).coerceIn(1f, 3.5f)
                            zoom = newZoom
                            pan = if (newZoom > 1f) {
                                Offset(
                                    x = (pan.x + panChange.x).coerceIn(-350f, 350f),
                                    y = (pan.y + panChange.y).coerceIn(-350f, 350f)
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (imageData != null) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageData)
                        .crossfade(250)
                        .build(),
                    contentDescription = stringResource(R.string.profile_photo_view),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(300.dp)
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                        }
                        .clip(CircleShape)
                        .border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = stringResource(R.string.profile_photo_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
fun ProfilePhotoCropperScreen(
    sourceUri: Uri?,
    previousPhotoPath: String?,
    onCancel: () -> Unit,
    onSaved: (String) -> Unit,
    onError: (String) -> Unit,
    preloadedBitmap: Bitmap? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary

    var decodedBitmap by remember(sourceUri, preloadedBitmap) { mutableStateOf(preloadedBitmap) }
    var isDecoding by remember(sourceUri, preloadedBitmap) { mutableStateOf(preloadedBitmap == null) }
    var isSaving by remember { mutableStateOf(false) }

    var zoomScale by remember(sourceUri, preloadedBitmap) { mutableFloatStateOf(1f) }
    var panOffset by remember(sourceUri, preloadedBitmap) { mutableStateOf(Offset.Zero) }
    var latestViewportSizePx by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = !isSaving) {
        onCancel()
    }

    LaunchedEffect(sourceUri, preloadedBitmap) {
        if (preloadedBitmap != null) {
            decodedBitmap = preloadedBitmap
            isDecoding = false
            return@LaunchedEffect
        }
        val uri = sourceUri
        if (uri == null) {
            onError(context.getString(R.string.profile_photo_decode_error))
            onCancel()
            return@LaunchedEffect
        }
        isDecoding = true
        val bmp = ProfilePhotoStorageManager.decodeBitmapForCrop(context, uri)
        if (bmp == null) {
            onError(context.getString(R.string.profile_photo_decode_error))
            onCancel()
        } else {
            decodedBitmap = bmp
            isDecoding = false
        }
    }

    Scaffold(
        containerColor = Color(0xFF050508),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_photo_cropper_dialog"),
        topBar = {
            Surface(
                color = Color(0xFF0A0910),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { if (!isSaving) onCancel() },
                            enabled = !isSaving,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("crop_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = Color.White
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.profile_photo_crop_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.profile_photo_crop_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                        IconButton(
                            onClick = {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            },
                            enabled = !isSaving,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("crop_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.cd_reset_crop),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    HorizontalDivider(color = primaryColor.copy(alpha = 0.25f))
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color(0xFF100E18),
                shadowElevation = 16.dp,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("crop_bottom_bar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    HorizontalDivider(color = primaryColor.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(26.dp),
                            border = BorderStroke(1.5.dp, primaryColor),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFF1A1626),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF1A1626).copy(alpha = 0.5f),
                                disabledContentColor = Color.White.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("crop_cancel_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = {
                                val bmp = decodedBitmap ?: return@Button
                                if (isSaving) return@Button
                                isSaving = true
                                scope.launch {
                                    val (left, top, cropSide) = ProfilePhotoStorageManager.computeCropRectPx(
                                        bitmapWidth = bmp.width,
                                        bitmapHeight = bmp.height,
                                        viewportSizePx = latestViewportSizePx,
                                        scale = zoomScale,
                                        offsetX = panOffset.x,
                                        offsetY = panOffset.y
                                    )
                                    val savedPath = ProfilePhotoStorageManager.cropAndSaveProfilePhoto(
                                        context = context,
                                        sourceBitmap = bmp,
                                        cropLeftPx = left,
                                        cropTopPx = top,
                                        cropSizePx = cropSide,
                                        previousPhotoPath = previousPhotoPath
                                    )
                                    isSaving = false
                                    if (savedPath != null) {
                                        onSaved(savedPath)
                                    } else {
                                        onError(context.getString(R.string.profile_photo_save_error))
                                    }
                                }
                            },
                            enabled = !isDecoding && !isSaving && decodedBitmap != null,
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryColor,
                                contentColor = Color.White,
                                disabledContainerColor = primaryColor.copy(alpha = 0.45f),
                                disabledContentColor = Color.White.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(52.dp)
                                .testTag("crop_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.profile_photo_saving),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.profile_photo_save),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        // Flexible central crop area strictly bounded between top toolbar and bottom action bar
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clipToBounds()
                .testTag("crop_viewport_container"),
            contentAlignment = Alignment.Center
        ) {
            val minSideDp = min(maxWidth.value, maxHeight.value).dp
            val cropDiameterDp = (minSideDp - 40.dp).coerceAtLeast(140.dp)
            val cropDiameterPx = with(density) { cropDiameterDp.toPx() }.coerceAtLeast(100f)
            latestViewportSizePx = cropDiameterPx

            val bmp = decodedBitmap
            if (isDecoding || bmp == null) {
                CircularProgressIndicator(color = primaryColor)
            } else {
                val baseScale = max(
                    cropDiameterPx / bmp.width.toFloat(),
                    cropDiameterPx / bmp.height.toFloat()
                )
                val baseDisplayedW = bmp.width * baseScale
                val baseDisplayedH = bmp.height * baseScale

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .pointerInput(bmp, cropDiameterPx) {
                            detectTransformGestures { _, panChange, zoomChange, _ ->
                                val newScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                val maxOffsetX = ((baseDisplayedW * newScale - cropDiameterPx) / 2f).coerceAtLeast(0f)
                                val maxOffsetY = ((baseDisplayedH * newScale - cropDiameterPx) / 2f).coerceAtLeast(0f)
                                zoomScale = newScale
                                panOffset = Offset(
                                    x = (panOffset.x + panChange.x).coerceIn(-maxOffsetX, maxOffsetX),
                                    y = (panOffset.y + panChange.y).coerceIn(-maxOffsetY, maxOffsetY)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.cd_selected_photo_crop),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .requiredSize(
                                width = with(density) { baseDisplayedW.toDp() },
                                height = with(density) { baseDisplayedH.toDp() }
                            )
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                    )

                    // Dimmed mask with crisp circular cutout + purple guide ring
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    ) {
                        drawRect(color = Color.Black.copy(alpha = 0.68f))
                        val radius = cropDiameterPx / 2f
                        drawCircle(
                            color = Color.Transparent,
                            radius = radius,
                            center = center,
                            blendMode = BlendMode.Clear
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = radius,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        val bounds = Rect(
                            left = center.x - radius,
                            top = center.y - radius,
                            right = center.x + radius,
                            bottom = center.y + radius
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.25f),
                            radius = radius - 2.dp.toPx(),
                            center = bounds.center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}
