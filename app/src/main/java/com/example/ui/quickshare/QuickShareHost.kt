package com.example.ui.quickshare

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.Song
import com.example.quickshare.QuickShareFileCategory
import com.example.quickshare.QuickShareStep
import com.example.quickshare.TransferDirection
import com.example.viewmodel.QuickShareViewModel

fun requiredNearbyPermissions(): Array<String> {
    return buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.POST_NOTIFICATIONS)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }.toTypedArray()
}

fun Context.hasRequiredNearbyPermissions(): Boolean {
    val essential = requiredNearbyPermissions().filterNot {
        it == Manifest.permission.POST_NOTIFICATIONS
    }
    return essential.all { perm ->
        ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }
}

private fun Context.openQuickShareAppSettings() {
    runCatching {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}

@Composable
fun QuickShareHost(
    quickShareViewModel: QuickShareViewModel,
    localSongs: List<Song>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by quickShareViewModel.uiState.collectAsStateWithLifecycle()
    val qrBitmap by quickShareViewModel.qrBitmap.collectAsStateWithLifecycle()
    val transferHistory by quickShareViewModel.transferHistory.collectAsStateWithLifecycle()

    // Permission Launcher for Nearby Connections (Android 8–16)
    val nearbyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = context.hasRequiredNearbyPermissions()
        quickShareViewModel.updateNearbyPermissionStatus(granted)
        if (granted) {
            when (uiState.step) {
                QuickShareStep.NEARBY_DEVICES -> quickShareViewModel.startSenderDiscovery()
                QuickShareStep.DEVICE_CONNECTION -> {
                    if (uiState.direction == TransferDirection.RECEIVED) {
                        quickShareViewModel.startReceiverAdvertising()
                    }
                }
                else -> Unit
            }
        }
    }

    // Zero-Permission Android Photo Picker for Photos & Videos
    val pickPhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        quickShareViewModel.addPickedUris(uris, QuickShareFileCategory.PHOTOS)
    }

    val pickVideosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        quickShareViewModel.addPickedUris(uris, QuickShareFileCategory.VIDEOS)
    }

    // Android Storage Access Framework (SAF) Multi-Document Pickers
    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        quickShareViewModel.addPickedUris(uris, QuickShareFileCategory.MUSIC)
    }

    val pickDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        quickShareViewModel.addPickedUris(uris, QuickShareFileCategory.DOCUMENTS)
    }

    val pickOtherFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        quickShareViewModel.addPickedUris(uris, null)
    }

    // Sync permission state on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                quickShareViewModel.updateNearbyPermissionStatus(context.hasRequiredNearbyPermissions())
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.step) {
        val granted = context.hasRequiredNearbyPermissions()
        quickShareViewModel.updateNearbyPermissionStatus(granted)
        if ((uiState.step == QuickShareStep.NEARBY_DEVICES ||
                (uiState.step == QuickShareStep.DEVICE_CONNECTION && uiState.direction == TransferDirection.RECEIVED)) &&
            !granted
        ) {
            runCatching { nearbyPermissionLauncher.launch(requiredNearbyPermissions()) }
        }
    }

    // Quick Share Home Bottom Sheet (Screen 1)
    if (uiState.isHomeSheetOpen) {
        QuickShareHomeSheet(
            localDeviceName = uiState.localDeviceName,
            playServicesAvailable = uiState.playServicesAvailable,
            historyCount = transferHistory.size,
            onDismiss = quickShareViewModel::closeHomeSheet,
            onSendFiles = quickShareViewModel::openSendFilesFlow,
            onReceiveFiles = quickShareViewModel::openReceiveFilesFlow,
            onOpenHistory = quickShareViewModel::openTransferHistory
        )
    }

    // Full-screen Quick Share Screens (Screens 2–8)
    if (uiState.step != QuickShareStep.CLOSED) {
        BackHandler {
            quickShareViewModel.navigateBackStep()
        }

        Box(modifier = modifier.fillMaxSize()) {
            when (uiState.step) {
                QuickShareStep.SELECT_FILES -> QuickShareSelectFilesScreen(
                    localSongs = localSongs,
                    selectedFiles = uiState.selectedFiles,
                    totalSelectedBytes = uiState.totalSelectedBytes,
                    onBack = quickShareViewModel::navigateBackStep,
                    onPickPhotos = {
                        runCatching {
                            pickPhotosLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    onPickVideos = {
                        runCatching {
                            pickVideosLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                    },
                    onPickAudioFiles = {
                        runCatching { pickAudioLauncher.launch(arrayOf("audio/*")) }
                    },
                    onPickDocuments = {
                        runCatching {
                            pickDocumentsLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/*",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/vnd.ms-excel",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-powerpoint",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                )
                            )
                        }
                    },
                    onPickOtherFiles = {
                        runCatching { pickOtherFilesLauncher.launch(arrayOf("*/*")) }
                    },
                    onToggleLocalSong = quickShareViewModel::toggleLocalSongSelection,
                    onSelectAllLocalSongs = { quickShareViewModel.selectAllLocalSongs(localSongs) },
                    onDeselectAllLocalSongs = quickShareViewModel::deselectAllLocalSongs,
                    onRemoveSelectedFile = quickShareViewModel::removeSelectedFile,
                    onDeselectAllFiles = quickShareViewModel::deselectAllFiles,
                    onContinue = quickShareViewModel::proceedToNearbyDevices
                )

                QuickShareStep.NEARBY_DEVICES -> QuickShareNearbyDevicesScreen(
                    uiState = uiState,
                    onBack = quickShareViewModel::navigateBackStep,
                    onRequestPermissions = {
                        runCatching { nearbyPermissionLauncher.launch(requiredNearbyPermissions()) }
                    },
                    onOpenSettings = { context.openQuickShareAppSettings() },
                    onRetryDiscovery = quickShareViewModel::startSenderDiscovery,
                    onConnectPeer = quickShareViewModel::connectToPeer
                )

                QuickShareStep.DEVICE_CONNECTION -> QuickShareDeviceConnectionScreen(
                    uiState = uiState,
                    qrBitmap = qrBitmap,
                    onBack = quickShareViewModel::navigateBackStep,
                    onRequestPermissions = {
                        runCatching { nearbyPermissionLauncher.launch(requiredNearbyPermissions()) }
                    },
                    onOpenSettings = { context.openQuickShareAppSettings() },
                    onRetryAdvertising = quickShareViewModel::startReceiverAdvertising,
                    onAcceptPairing = quickShareViewModel::acceptPairing,
                    onRejectPairing = quickShareViewModel::rejectPairing
                )

                QuickShareStep.RECEIVING_APPROVAL -> QuickShareReceivingApprovalScreen(
                    senderName = uiState.connectedPeerName ?: stringResource(R.string.qs_nearby_icf_fallback),
                    incomingFiles = uiState.incomingFiles,
                    onUpdateResolution = quickShareViewModel::updateIncomingFileResolution,
                    onApplyDuplicateActionAll = quickShareViewModel::applyDuplicateResolutionToAll,
                    onAcceptTransfer = quickShareViewModel::approveIncomingTransfer,
                    onDeclineTransfer = quickShareViewModel::declineIncomingTransfer
                )

                QuickShareStep.TRANSFER_PROGRESS -> QuickShareTransferProgressScreen(
                    uiState = uiState,
                    onCancelTransfer = quickShareViewModel::cancelActiveTransfer
                )

                QuickShareStep.TRANSFER_COMPLETE -> QuickShareTransferCompleteScreen(
                    uiState = uiState,
                    onOpenFile = quickShareViewModel::openFile,
                    onShareFileAgain = quickShareViewModel::shareFileAgain,
                    onSendMore = quickShareViewModel::openSendFilesFlow,
                    onDone = quickShareViewModel::closeQuickShareFlow
                )

                QuickShareStep.TRANSFER_HISTORY -> QuickShareTransferHistoryScreen(
                    history = transferHistory,
                    onBack = quickShareViewModel::navigateBackStep,
                    onOpenFile = quickShareViewModel::openFile,
                    onShareFileAgain = quickShareViewModel::shareFileAgain,
                    onClearHistory = quickShareViewModel::clearTransferHistory
                )

                QuickShareStep.CLOSED -> Unit
            }
        }
    }
}
