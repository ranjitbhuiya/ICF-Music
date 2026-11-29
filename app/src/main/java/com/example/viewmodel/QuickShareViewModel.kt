package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.TransferHistoryDao
import com.example.data.local.TransferHistoryEntity
import com.example.model.Song
import com.example.quickshare.DiscoveredPeer
import com.example.quickshare.DuplicateResolution
import com.example.quickshare.FileTransferProgressItem
import com.example.quickshare.FileTransferStatus
import com.example.quickshare.NearbyQuickShareEngine
import com.example.quickshare.NearbyQuickShareListener
import com.example.quickshare.PendingPairingInfo
import com.example.quickshare.QrCodeGenerator
import com.example.quickshare.QuickShareFileCategory
import com.example.quickshare.QuickShareNotificationHelper
import com.example.quickshare.QuickShareStep
import com.example.quickshare.QuickShareStorageManager
import com.example.quickshare.QuickShareUiState
import com.example.quickshare.QuickShareUtils
import com.example.quickshare.SelectedShareFile
import com.example.quickshare.TransferDirection
import com.example.quickshare.TransferManifestProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

class QuickShareViewModel(
    private val appContext: Context,
    private val transferHistoryDao: TransferHistoryDao,
    private val onAudioFilesReceived: () -> Unit
) : ViewModel(), NearbyQuickShareListener {

    private val storageManager = QuickShareStorageManager(appContext)
    private val notificationHelper = QuickShareNotificationHelper(appContext)
    private val engine = NearbyQuickShareEngine(appContext, this)

    private val _uiState = MutableStateFlow(
        QuickShareUiState(
            localDeviceName = defaultDeviceName(),
            sessionCode = generateSessionCode(),
            playServicesAvailable = engine.isPlayServicesAvailable()
        )
    )
    val uiState: StateFlow<QuickShareUiState> = _uiState.asStateFlow()

    private val _qrBitmap = MutableStateFlow<Bitmap?>(null)
    val qrBitmap: StateFlow<Bitmap?> = _qrBitmap.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val transferHistory: StateFlow<List<TransferHistoryEntity>> = transferHistoryDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Payload tracking
    private val payloadIdToFileId = ConcurrentHashMap<Long, String>()
    private val incomingFileMetaByPayloadId = ConcurrentHashMap<Long, TransferManifestProtocol.FileMetaMessage>()
    private val outgoingPayloadCompletions = ConcurrentHashMap<Long, CompletableDeferred<Boolean>>()
    @Volatile
    private var activePayloadId: Long? = null
    private var sendJob: Job? = null
    private var lastSpeedSampleTimeMs: Long = 0L
    private var lastSpeedSampleBytes: Long = 0L

    fun syncListenerName(listenerName: String) {
        val cleaned = listenerName.trim()
        val displayName = if (cleaned.isNotBlank() && !cleaned.equals("ICF Listener", ignoreCase = true)) {
            "$cleaned's ${Build.MODEL}"
        } else {
            defaultDeviceName()
        }
        _uiState.update { it.copy(localDeviceName = displayName) }
    }

    fun updateNearbyPermissionStatus(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasNearbyPermissions = granted,
                playServicesAvailable = engine.isPlayServicesAvailable()
            )
        }
    }

    fun openHomeSheet() {
        _uiState.update {
            it.copy(
                isHomeSheetOpen = true,
                playServicesAvailable = engine.isPlayServicesAvailable()
            )
        }
    }

    fun closeHomeSheet() {
        _uiState.update { it.copy(isHomeSheetOpen = false) }
    }

    fun openSendFilesFlow() {
        stopActiveSessionOnly()
        _uiState.update {
            it.copy(
                isHomeSheetOpen = false,
                step = QuickShareStep.SELECT_FILES,
                direction = TransferDirection.SENT,
                errorMessage = null,
                wasCancelled = false,
                transferItems = emptyList(),
                incomingFiles = emptyList(),
                discoveredPeers = emptyList(),
                pendingPairing = null,
                connectedEndpointId = null,
                connectedPeerName = null,
                receivedAudioCount = 0
            )
        }
    }

    fun openReceiveFilesFlow() {
        stopActiveSessionOnly()
        val newCode = generateSessionCode()
        val deviceName = _uiState.value.localDeviceName
        _uiState.update {
            it.copy(
                isHomeSheetOpen = false,
                step = QuickShareStep.DEVICE_CONNECTION,
                direction = TransferDirection.RECEIVED,
                sessionCode = newCode,
                errorMessage = null,
                wasCancelled = false,
                transferItems = emptyList(),
                incomingFiles = emptyList(),
                pendingPairing = null,
                connectedEndpointId = null,
                connectedPeerName = null,
                receivedAudioCount = 0,
                connectionStatusMessage = "Preparing discoverable receiving session…"
            )
        }
        generateQrAsync(deviceName, newCode)
        if (_uiState.value.hasNearbyPermissions) {
            startReceiverAdvertising()
        }
    }

    fun openTransferHistory() {
        _uiState.update {
            it.copy(
                isHomeSheetOpen = false,
                step = QuickShareStep.TRANSFER_HISTORY
            )
        }
    }

    fun closeQuickShareFlow() {
        if (_uiState.value.step == QuickShareStep.TRANSFER_PROGRESS) {
            cancelActiveTransfer()
        }
        stopActiveSessionOnly()
        _uiState.update {
            it.copy(
                isHomeSheetOpen = false,
                step = QuickShareStep.CLOSED,
                isDiscovering = false,
                isAdvertising = false,
                pendingPairing = null,
                connectedEndpointId = null,
                connectedPeerName = null,
                connectingPeerName = null,
                errorMessage = null
            )
        }
    }

    fun navigateBackStep() {
        when (_uiState.value.step) {
            QuickShareStep.SELECT_FILES,
            QuickShareStep.TRANSFER_HISTORY,
            QuickShareStep.TRANSFER_COMPLETE -> closeQuickShareFlow()

            QuickShareStep.NEARBY_DEVICES -> {
                engine.stopDiscovery()
                _uiState.update {
                    it.copy(
                        step = QuickShareStep.SELECT_FILES,
                        isDiscovering = false,
                        connectingPeerName = null,
                        pendingPairing = null,
                        errorMessage = null
                    )
                }
            }

            QuickShareStep.DEVICE_CONNECTION -> {
                if (_uiState.value.direction == TransferDirection.SENT) {
                    _uiState.value.pendingPairing?.let { engine.rejectConnection(it.endpointId) }
                    _uiState.value.connectedEndpointId?.let { engine.disconnectFromEndpoint(it) }
                    _uiState.update {
                        it.copy(
                            step = QuickShareStep.NEARBY_DEVICES,
                            pendingPairing = null,
                            connectedEndpointId = null,
                            connectedPeerName = null,
                            connectingPeerName = null,
                            errorMessage = null
                        )
                    }
                    if (_uiState.value.hasNearbyPermissions) startSenderDiscovery()
                } else {
                    closeQuickShareFlow()
                }
            }

            QuickShareStep.RECEIVING_APPROVAL -> {
                declineIncomingTransfer()
            }

            QuickShareStep.TRANSFER_PROGRESS -> {
                cancelActiveTransfer()
            }

            QuickShareStep.CLOSED -> Unit
        }
    }

    // ---- File Selection (Sender Step 1) ----

    fun addPickedUris(uris: List<Uri>, preferredCategory: QuickShareFileCategory? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val extracted = storageManager.extractSelectedFiles(uris, preferredCategory)
            if (extracted.isEmpty()) {
                _events.tryEmit("Could not read selected file(s).")
                return@launch
            }
            _uiState.update { state ->
                val existingUris = state.selectedFiles.map { it.uri.toString() }.toSet()
                val uniqueNew = extracted.filter { it.uri.toString() !in existingUris }
                state.copy(selectedFiles = state.selectedFiles + uniqueNew)
            }
        }
    }

    fun toggleLocalSongSelection(song: Song) {
        val candidate = storageManager.buildSelectedFileFromSong(song)
        _uiState.update { state ->
            val exists = state.selectedFiles.any { it.uri.toString() == candidate.uri.toString() }
            val updated = if (exists) {
                state.selectedFiles.filterNot { it.uri.toString() == candidate.uri.toString() }
            } else {
                state.selectedFiles + candidate
            }
            state.copy(selectedFiles = updated)
        }
    }

    fun selectAllLocalSongs(songs: List<Song>) {
        if (songs.isEmpty()) return
        _uiState.update { state ->
            val existingUris = state.selectedFiles.map { it.uri.toString() }.toSet()
            val toAdd = songs
                .map { storageManager.buildSelectedFileFromSong(it) }
                .filter { it.uri.toString() !in existingUris }
            state.copy(selectedFiles = state.selectedFiles + toAdd)
        }
    }

    fun deselectAllLocalSongs() {
        _uiState.update { state ->
            state.copy(selectedFiles = state.selectedFiles.filterNot { it.id.startsWith("song_") })
        }
    }

    fun removeSelectedFile(fileId: String) {
        _uiState.update { state ->
            state.copy(selectedFiles = state.selectedFiles.filterNot { it.id == fileId })
        }
    }

    fun deselectAllFiles() {
        _uiState.update { it.copy(selectedFiles = emptyList()) }
    }

    fun proceedToNearbyDevices() {
        if (_uiState.value.selectedFiles.isEmpty()) {
            _events.tryEmit("Select at least one file to continue.")
            return
        }
        _uiState.update {
            it.copy(
                step = QuickShareStep.NEARBY_DEVICES,
                discoveredPeers = emptyList(),
                errorMessage = null,
                connectionStatusMessage = "Searching for nearby ICF Music receivers…"
            )
        }
        if (_uiState.value.hasNearbyPermissions) {
            startSenderDiscovery()
        }
    }

    // ---- Nearby Discovery & Advertising ----

    fun startSenderDiscovery() {
        if (!_uiState.value.hasNearbyPermissions) return
        engine.stopDiscovery()
        _uiState.update {
            it.copy(
                isDiscovering = true,
                errorMessage = null,
                connectionStatusMessage = "Scanning for nearby ICF Music devices…"
            )
        }
        engine.startDiscovery(
            onStarted = {
                _uiState.update {
                    it.copy(
                        isDiscovering = true,
                        connectionStatusMessage = "Searching nearby (Wi-Fi & Bluetooth)…"
                    )
                }
            },
            onError = { err ->
                _uiState.update {
                    it.copy(
                        isDiscovering = false,
                        errorMessage = err,
                        connectionStatusMessage = "Discovery paused"
                    )
                }
            }
        )
    }

    fun startReceiverAdvertising() {
        if (!_uiState.value.hasNearbyPermissions) return
        engine.stopAdvertising()
        val deviceName = _uiState.value.localDeviceName
        _uiState.update {
            it.copy(
                isAdvertising = true,
                errorMessage = null,
                connectionStatusMessage = "Starting discoverable receiving session…"
            )
        }
        engine.startAdvertising(
            deviceName = deviceName,
            onStarted = {
                _uiState.update {
                    it.copy(
                        isAdvertising = true,
                        connectionStatusMessage = "Visible to nearby ICF Music devices as \"$deviceName\""
                    )
                }
            },
            onError = { err ->
                _uiState.update {
                    it.copy(
                        isAdvertising = false,
                        errorMessage = err,
                        connectionStatusMessage = "Not discoverable"
                    )
                }
            }
        )
    }

    fun connectToPeer(peer: DiscoveredPeer) {
        engine.stopDiscovery()
        _uiState.update {
            it.copy(
                isDiscovering = false,
                connectingPeerName = peer.deviceName,
                step = QuickShareStep.DEVICE_CONNECTION,
                errorMessage = null,
                connectionStatusMessage = "Requesting encrypted connection with ${peer.deviceName}…"
            )
        }
        engine.requestConnection(
            localDeviceName = _uiState.value.localDeviceName,
            endpointId = peer.endpointId,
            onError = { err ->
                _uiState.update {
                    it.copy(
                        connectingPeerName = null,
                        errorMessage = err,
                        connectionStatusMessage = "Connection request failed"
                    )
                }
            }
        )
    }

    fun acceptPairing() {
        val pending = _uiState.value.pendingPairing ?: return
        _uiState.update {
            it.copy(
                connectionStatusMessage = "Verified PIN ${pending.authPin4Digit} • Waiting for ${pending.peerName} to confirm…"
            )
        }
        engine.acceptConnection(pending.endpointId) { err ->
            _uiState.update {
                it.copy(
                    pendingPairing = null,
                    errorMessage = err
                )
            }
        }
    }

    fun rejectPairing() {
        val pending = _uiState.value.pendingPairing ?: return
        engine.rejectConnection(pending.endpointId)
        _uiState.update {
            it.copy(
                pendingPairing = null,
                connectingPeerName = null,
                connectionStatusMessage = if (it.direction == TransferDirection.RECEIVED) {
                    "Declined ${pending.peerName} • Still discoverable"
                } else {
                    "Pairing cancelled"
                }
            )
        }
        if (_uiState.value.direction == TransferDirection.SENT) {
            _uiState.update { it.copy(step = QuickShareStep.NEARBY_DEVICES) }
            startSenderDiscovery()
        }
    }

    // ---- Receiving Approval (Duplicate Resolution & Consent Gate) ----

    fun updateIncomingFileResolution(fileId: String, resolution: DuplicateResolution) {
        _uiState.update { state ->
            state.copy(
                incomingFiles = state.incomingFiles.map { file ->
                    if (file.fileId == fileId) file.copy(resolution = resolution) else file
                }
            )
        }
    }

    fun applyDuplicateResolutionToAll(resolution: DuplicateResolution) {
        _uiState.update { state ->
            state.copy(
                incomingFiles = state.incomingFiles.map { file ->
                    if (file.hasExistingDuplicate) file.copy(resolution = resolution) else file
                }
            )
        }
    }

    fun approveIncomingTransfer() {
        val state = _uiState.value
        val endpointId = state.connectedEndpointId ?: return
        val resolutions = state.incomingFiles.associate { it.fileId to it.resolution }

        val progressItems = state.incomingFiles.map { file ->
            FileTransferProgressItem(
                fileId = file.fileId,
                displayName = file.displayName,
                mimeType = file.mimeType,
                category = file.category,
                totalBytes = file.sizeBytes,
                status = if (file.resolution == DuplicateResolution.SKIP) {
                    FileTransferStatus.SKIPPED
                } else {
                    FileTransferStatus.PENDING
                }
            )
        }

        val now = System.currentTimeMillis()
        lastSpeedSampleTimeMs = now
        lastSpeedSampleBytes = 0L

        _uiState.update {
            it.copy(
                step = QuickShareStep.TRANSFER_PROGRESS,
                transferItems = progressItems,
                transferStartedAtMs = now,
                transferSpeedBytesPerSec = 0L,
                estimatedRemainingMs = null,
                receivedAudioCount = 0,
                errorMessage = null,
                wasCancelled = false,
                connectionStatusMessage = "Receiving approved files…"
            )
        }

        // Send approval message back to sender so it starts streaming
        val approvalBytes = TransferManifestProtocol.encodeApproval(accepted = true, resolutions = resolutions)
        engine.sendControlMessage(endpointId, approvalBytes) { err ->
            _uiState.update { it.copy(errorMessage = err) }
        }

        // If every file was marked Skip, complete immediately
        if (progressItems.all { it.status == FileTransferStatus.SKIPPED }) {
            finishTransferSession(wasCancelled = false, errorMsg = null)
        }
    }

    fun declineIncomingTransfer() {
        val endpointId = _uiState.value.connectedEndpointId
        if (endpointId != null) {
            val declineBytes = TransferManifestProtocol.encodeApproval(accepted = false, resolutions = emptyMap())
            engine.sendControlMessage(endpointId, declineBytes)
            engine.disconnectFromEndpoint(endpointId)
        }
        _events.tryEmit("Incoming transfer declined.")
        _uiState.update {
            it.copy(
                step = QuickShareStep.DEVICE_CONNECTION,
                incomingFiles = emptyList(),
                connectedEndpointId = null,
                connectedPeerName = null,
                pendingPairing = null,
                connectionStatusMessage = "Transfer declined • Ready for new connections"
            )
        }
        if (_uiState.value.hasNearbyPermissions) {
            startReceiverAdvertising()
        }
    }

    // ---- Transfer Cancellation & History ----

    fun cancelActiveTransfer() {
        sendJob?.cancel()
        sendJob = null
        activePayloadId?.let { engine.cancelPayload(it) }
        activePayloadId = null

        val endpointId = _uiState.value.connectedEndpointId
        if (endpointId != null) {
            engine.sendControlMessage(endpointId, TransferManifestProtocol.encodeCancel("Cancelled by user"))
            engine.disconnectFromEndpoint(endpointId)
        }

        _uiState.update { state ->
            state.copy(
                transferItems = state.transferItems.map { item ->
                    if (item.status == FileTransferStatus.PENDING || item.status == FileTransferStatus.IN_PROGRESS) {
                        item.copy(status = FileTransferStatus.CANCELLED)
                    } else item
                }
            )
        }
        finishTransferSession(wasCancelled = true, errorMsg = "Transfer cancelled.")
    }

    fun clearTransferHistory() {
        viewModelScope.launch {
            transferHistoryDao.clearAll()
            _events.tryEmit("Transfer history cleared.")
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            transferHistoryDao.deleteById(id)
        }
    }

    fun openFile(uriString: String, mimeType: String) {
        val intent = storageManager.createOpenFileIntent(uriString, mimeType)
        runCatching {
            appContext.startActivity(intent)
        }.onFailure {
            _events.tryEmit("No installed app can open this file type.")
        }
    }

    fun shareFileAgain(uriString: String, mimeType: String, fileName: String) {
        val intent = storageManager.createShareFileIntent(uriString, mimeType, fileName)
        runCatching {
            appContext.startActivity(intent)
        }.onFailure {
            _events.tryEmit("Unable to open Android share sheet.")
        }
    }

    // ---- NearbyQuickShareListener Callbacks ----

    override fun onPeerDiscovered(endpointId: String, deviceName: String) {
        _uiState.update { state ->
            val filtered = state.discoveredPeers.filterNot { it.endpointId == endpointId }
            state.copy(
                discoveredPeers = filtered + DiscoveredPeer(endpointId, deviceName)
            )
        }
    }

    override fun onPeerLost(endpointId: String) {
        _uiState.update { state ->
            state.copy(
                discoveredPeers = state.discoveredPeers.filterNot { it.endpointId == endpointId }
            )
        }
    }

    override fun onConnectionInitiated(
        endpointId: String,
        peerName: String,
        authPin4Digit: String,
        isIncoming: Boolean
    ) {
        _uiState.update {
            it.copy(
                step = QuickShareStep.DEVICE_CONNECTION,
                pendingPairing = PendingPairingInfo(
                    endpointId = endpointId,
                    peerName = peerName,
                    authPin4Digit = authPin4Digit,
                    isIncoming = isIncoming
                ),
                connectingPeerName = peerName,
                errorMessage = null,
                connectionStatusMessage = "Confirm matching 4-digit PIN on both devices"
            )
        }
    }

    override fun onConnectionEstablished(endpointId: String) {
        engine.stopDiscovery()
        engine.stopAdvertising()
        val peerName = _uiState.value.pendingPairing?.peerName
            ?: _uiState.value.connectingPeerName
            ?: "ICF Music Device"

        _uiState.update {
            it.copy(
                isDiscovering = false,
                isAdvertising = false,
                pendingPairing = null,
                connectedEndpointId = endpointId,
                connectedPeerName = peerName,
                errorMessage = null,
                connectionStatusMessage = if (it.direction == TransferDirection.SENT) {
                    "Connected to $peerName • Waiting for receiver approval…"
                } else {
                    "Connected to $peerName • Receiving file details…"
                }
            )
        }

        if (_uiState.value.direction == TransferDirection.SENT) {
            val manifestBytes = TransferManifestProtocol.encodeManifest(
                senderName = _uiState.value.localDeviceName,
                files = _uiState.value.selectedFiles
            )
            engine.sendControlMessage(endpointId, manifestBytes) { err ->
                _uiState.update { it.copy(errorMessage = err) }
            }
        }
    }

    override fun onConnectionRejectedOrFailed(endpointId: String, reason: String) {
        _uiState.update {
            it.copy(
                pendingPairing = null,
                connectingPeerName = null,
                connectedEndpointId = null,
                errorMessage = reason,
                connectionStatusMessage = reason
            )
        }
    }

    override fun onPeerDisconnected(endpointId: String) {
        val state = _uiState.value
        if (state.connectedEndpointId != endpointId && state.pendingPairing?.endpointId != endpointId) {
            return
        }
        sendJob?.cancel()
        outgoingPayloadCompletions.values.forEach { it.complete(false) }
        outgoingPayloadCompletions.clear()

        if (state.step == QuickShareStep.TRANSFER_PROGRESS) {
            val allDone = state.transferItems.all {
                it.status == FileTransferStatus.COMPLETED || it.status == FileTransferStatus.SKIPPED
            }
            if (allDone) {
                finishTransferSession(wasCancelled = false, errorMsg = null)
            } else {
                _uiState.update { s ->
                    s.copy(
                        transferItems = s.transferItems.map { item ->
                            if (item.status == FileTransferStatus.PENDING || item.status == FileTransferStatus.IN_PROGRESS) {
                                item.copy(status = FileTransferStatus.FAILED, errorReason = "Connection lost")
                            } else item
                        }
                    )
                }
                finishTransferSession(
                    wasCancelled = false,
                    errorMsg = "Connection interrupted before all files finished transferring."
                )
            }
        } else if (state.step != QuickShareStep.TRANSFER_COMPLETE && state.step != QuickShareStep.CLOSED) {
            _uiState.update {
                it.copy(
                    connectedEndpointId = null,
                    pendingPairing = null,
                    connectingPeerName = null,
                    errorMessage = "Device disconnected.",
                    connectionStatusMessage = "Disconnected"
                )
            }
        }
    }

    override fun onControlMessageReceived(endpointId: String, bytes: ByteArray) {
        val parsed = TransferManifestProtocol.parseType(bytes) ?: return
        val (type, json) = parsed

        when (type) {
            TransferManifestProtocol.TYPE_MANIFEST -> {
                val manifest = TransferManifestProtocol.decodeManifest(json)
                viewModelScope.launch {
                    val annotated = storageManager.annotateDuplicates(manifest.files)
                    _uiState.update {
                        it.copy(
                            step = QuickShareStep.RECEIVING_APPROVAL,
                            connectedPeerName = manifest.senderName.ifBlank { it.connectedPeerName ?: "Nearby Device" },
                            incomingFiles = annotated,
                            errorMessage = null,
                            connectionStatusMessage = "Review incoming files before saving"
                        )
                    }
                }
            }

            TransferManifestProtocol.TYPE_APPROVAL -> {
                val approval = TransferManifestProtocol.decodeApproval(json)
                if (!approval.accepted) {
                    engine.disconnectFromEndpoint(endpointId)
                    _uiState.update {
                        it.copy(
                            step = QuickShareStep.NEARBY_DEVICES,
                            connectedEndpointId = null,
                            connectingPeerName = null,
                            errorMessage = "${it.connectedPeerName ?: "Receiver"} declined the incoming transfer."
                        )
                    }
                    if (_uiState.value.hasNearbyPermissions) startSenderDiscovery()
                } else {
                    startStreamingApprovedFiles(endpointId, approval.resolutions)
                }
            }

            TransferManifestProtocol.TYPE_FILE_META -> {
                val meta = TransferManifestProtocol.decodeFileMeta(json)
                if (meta.payloadId != -1L) {
                    incomingFileMetaByPayloadId[meta.payloadId] = meta
                    payloadIdToFileId[meta.payloadId] = meta.fileId
                    _uiState.update { state ->
                        state.copy(
                            transferItems = state.transferItems.map { item ->
                                if (item.fileId == meta.fileId) {
                                    item.copy(status = FileTransferStatus.IN_PROGRESS)
                                } else item
                            }
                        )
                    }
                }
            }

            TransferManifestProtocol.TYPE_CANCEL -> {
                val reason = json.optString("reason", "Transfer cancelled by peer.")
                sendJob?.cancel()
                activePayloadId?.let { engine.cancelPayload(it) }
                engine.disconnectFromEndpoint(endpointId)
                _uiState.update { state ->
                    state.copy(
                        transferItems = state.transferItems.map { item ->
                            if (item.status == FileTransferStatus.PENDING || item.status == FileTransferStatus.IN_PROGRESS) {
                                item.copy(status = FileTransferStatus.CANCELLED)
                            } else item
                        }
                    )
                }
                finishTransferSession(wasCancelled = true, errorMsg = reason)
            }

            TransferManifestProtocol.TYPE_COMPLETE_ACK -> {
                if (_uiState.value.step == QuickShareStep.TRANSFER_PROGRESS) {
                    finishTransferSession(wasCancelled = false, errorMsg = null)
                }
            }
        }
    }

    override fun onIncomingFilePayloadStarted(endpointId: String, payloadId: Long) {
        activePayloadId = payloadId
    }

    override fun onPayloadProgress(payloadId: Long, bytesTransferred: Long, totalBytes: Long) {
        val fileId = payloadIdToFileId[payloadId] ?: return
        _uiState.update { state ->
            val updatedItems = state.transferItems.map { item ->
                if (item.fileId == fileId) {
                    item.copy(
                        bytesTransferred = bytesTransferred,
                        totalBytes = if (totalBytes > 0L) totalBytes else item.totalBytes,
                        status = FileTransferStatus.IN_PROGRESS
                    )
                } else item
            }

            val now = System.currentTimeMillis()
            val newTotalTransferred = updatedItems
                .filter { it.status != FileTransferStatus.SKIPPED }
                .sumOf {
                    if (it.status == FileTransferStatus.COMPLETED) it.totalBytes else it.bytesTransferred
                }
            val grandTotal = updatedItems
                .filter { it.status != FileTransferStatus.SKIPPED }
                .sumOf { it.totalBytes }

            val elapsed = now - lastSpeedSampleTimeMs
            var speed = state.transferSpeedBytesPerSec
            var eta = state.estimatedRemainingMs
            if (elapsed >= 350L) {
                val deltaBytes = (newTotalTransferred - lastSpeedSampleBytes).coerceAtLeast(0L)
                val remaining = (grandTotal - newTotalTransferred).coerceAtLeast(0L)
                val (newSpeed, newEta) = QuickShareUtils.computeSpeedAndEta(
                    bytesDelta = deltaBytes,
                    elapsedMs = elapsed,
                    previousEmaSpeed = speed,
                    remainingBytes = remaining
                )
                speed = newSpeed
                eta = newEta
                lastSpeedSampleTimeMs = now
                lastSpeedSampleBytes = newTotalTransferred
            }

            state.copy(
                transferItems = updatedItems,
                transferSpeedBytesPerSec = speed,
                estimatedRemainingMs = eta
            )
        }
    }

    override fun onPayloadCompleted(
        payloadId: Long,
        isIncoming: Boolean,
        inputStreamProvider: (() -> InputStream?)?,
        cleanup: () -> Unit
    ) {
        if (!isIncoming) {
            val fileId = payloadIdToFileId.remove(payloadId)
            if (fileId != null) {
                _uiState.update { state ->
                    state.copy(
                        transferItems = state.transferItems.map { item ->
                            if (item.fileId == fileId) {
                                item.copy(
                                    bytesTransferred = item.totalBytes,
                                    status = FileTransferStatus.COMPLETED
                                )
                            } else item
                        }
                    )
                }
            }
            outgoingPayloadCompletions.remove(payloadId)?.complete(true)
            return
        }

        // Receiver: validate & persist received payload into Download/ICF Music/<Category>/
        val meta = incomingFileMetaByPayloadId.remove(payloadId)
        val fileId = meta?.fileId ?: payloadIdToFileId.remove(payloadId)
        payloadIdToFileId.remove(payloadId)

        viewModelScope.launch {
            val savedResult = if (meta != null && inputStreamProvider != null) {
                storageManager.saveReceivedFile(
                    inputStreamProvider = inputStreamProvider,
                    desiredName = meta.displayName,
                    mimeType = meta.mimeType,
                    category = meta.category,
                    resolution = meta.resolution,
                    expectedSizeBytes = meta.sizeBytes
                )
            } else null

            withContext(Dispatchers.IO) { cleanup() }

            if (fileId != null) {
                _uiState.update { state ->
                    val audioIncrement = if (savedResult?.isAudio == true) 1 else 0
                    val updatedItems = state.transferItems.map { item ->
                        if (item.fileId == fileId) {
                            if (savedResult != null) {
                                item.copy(
                                    displayName = savedResult.finalFileName,
                                    bytesTransferred = savedResult.bytesWritten,
                                    totalBytes = savedResult.bytesWritten.coerceAtLeast(item.totalBytes),
                                    status = FileTransferStatus.COMPLETED,
                                    savedUri = savedResult.savedUri.toString(),
                                    savedRelativePath = savedResult.relativePath
                                )
                            } else {
                                item.copy(
                                    status = FileTransferStatus.FAILED,
                                    errorReason = "Could not save file to Download/ICF Music"
                                )
                            }
                        } else item
                    }
                    state.copy(
                        transferItems = updatedItems,
                        receivedAudioCount = state.receivedAudioCount + audioIncrement
                    )
                }
            }

            // Check if all incoming files reached a terminal state
            val currentItems = _uiState.value.transferItems
            val allFinished = currentItems.isNotEmpty() && currentItems.all {
                it.status == FileTransferStatus.COMPLETED ||
                    it.status == FileTransferStatus.SKIPPED ||
                    it.status == FileTransferStatus.FAILED ||
                    it.status == FileTransferStatus.CANCELLED
            }
            if (allFinished) {
                _uiState.value.connectedEndpointId?.let { ep ->
                    engine.sendControlMessage(ep, TransferManifestProtocol.encodeCompleteAck())
                }
                finishTransferSession(wasCancelled = false, errorMsg = null)
            }
        }
    }

    override fun onPayloadFailedOrCancelled(payloadId: Long, cancelled: Boolean) {
        val fileId = payloadIdToFileId.remove(payloadId)
        incomingFileMetaByPayloadId.remove(payloadId)
        if (fileId != null) {
            _uiState.update { state ->
                state.copy(
                    transferItems = state.transferItems.map { item ->
                        if (item.fileId == fileId) {
                            item.copy(
                                status = if (cancelled) FileTransferStatus.CANCELLED else FileTransferStatus.FAILED,
                                errorReason = if (cancelled) "Cancelled" else "Transfer interrupted"
                            )
                        } else item
                    }
                )
            }
        }
        outgoingPayloadCompletions.remove(payloadId)?.complete(false)
    }

    // ---- Internal Sender Streaming Loop ----

    private fun startStreamingApprovedFiles(
        endpointId: String,
        resolutions: Map<String, DuplicateResolution>
    ) {
        val selected = _uiState.value.selectedFiles
        val progressItems = selected.map { file ->
            val action = resolutions[file.id] ?: DuplicateResolution.KEEP_BOTH
            FileTransferProgressItem(
                fileId = file.id,
                displayName = file.displayName,
                mimeType = file.mimeType,
                category = file.category,
                totalBytes = file.sizeBytes,
                status = if (action == DuplicateResolution.SKIP) {
                    FileTransferStatus.SKIPPED
                } else {
                    FileTransferStatus.PENDING
                }
            )
        }

        val now = System.currentTimeMillis()
        lastSpeedSampleTimeMs = now
        lastSpeedSampleBytes = 0L

        _uiState.update {
            it.copy(
                step = QuickShareStep.TRANSFER_PROGRESS,
                transferItems = progressItems,
                transferStartedAtMs = now,
                transferSpeedBytesPerSec = 0L,
                estimatedRemainingMs = null,
                errorMessage = null,
                wasCancelled = false,
                connectionStatusMessage = "Sending files directly…"
            )
        }

        sendJob?.cancel()
        sendJob = viewModelScope.launch(Dispatchers.IO) {
            var hadFailure = false
            for (file in selected) {
                val resolution = resolutions[file.id] ?: DuplicateResolution.KEEP_BOTH
                if (resolution == DuplicateResolution.SKIP) continue

                val payload = engine.prepareFilePayload(file.uri)
                if (payload == null) {
                    hadFailure = true
                    _uiState.update { state ->
                        state.copy(
                            transferItems = state.transferItems.map { item ->
                                if (item.fileId == file.id) {
                                    item.copy(status = FileTransferStatus.FAILED, errorReason = "Unable to open file")
                                } else item
                            }
                        )
                    }
                    continue
                }

                activePayloadId = payload.id
                payloadIdToFileId[payload.id] = file.id
                val completion = CompletableDeferred<Boolean>()
                outgoingPayloadCompletions[payload.id] = completion

                _uiState.update { state ->
                    state.copy(
                        transferItems = state.transferItems.map { item ->
                            if (item.fileId == file.id) item.copy(status = FileTransferStatus.IN_PROGRESS) else item
                        }
                    )
                }

                // 1. Send FILE_META linking payloadId -> file metadata
                val metaBytes = TransferManifestProtocol.encodeFileMeta(
                    TransferManifestProtocol.FileMetaMessage(
                        payloadId = payload.id,
                        fileId = file.id,
                        displayName = file.displayName,
                        mimeType = file.mimeType,
                        sizeBytes = file.sizeBytes,
                        category = file.category,
                        resolution = resolution
                    )
                )
                engine.sendControlMessage(endpointId, metaBytes)

                // 2. Stream actual FILE payload and wait for delivery
                engine.sendPreparedPayload(endpointId, payload) { err ->
                    completion.complete(false)
                    _uiState.update { it.copy(errorMessage = err) }
                }

                val ok = completion.await()
                if (!ok) {
                    hadFailure = true
                    if (_uiState.value.wasCancelled) break
                }
            }

            if (_uiState.value.step == QuickShareStep.TRANSFER_PROGRESS) {
                finishTransferSession(
                    wasCancelled = _uiState.value.wasCancelled,
                    errorMsg = if (hadFailure) "Some files could not be transferred." else null
                )
            }
        }
    }

    private fun finishTransferSession(wasCancelled: Boolean, errorMsg: String?) {
        val state = _uiState.value
        if (state.step == QuickShareStep.TRANSFER_COMPLETE) return

        val finishedAt = System.currentTimeMillis()
        val peerName = state.connectedPeerName ?: state.connectingPeerName ?: "Nearby Device"
        val items = state.transferItems
        val completedItems = items.filter { it.status == FileTransferStatus.COMPLETED }
        val completedBytes = completedItems.sumOf { it.totalBytes }

        _uiState.update {
            it.copy(
                step = QuickShareStep.TRANSFER_COMPLETE,
                transferFinishedAtMs = finishedAt,
                wasCancelled = wasCancelled,
                errorMessage = errorMsg,
                isDiscovering = false,
                isAdvertising = false
            )
        }

        // Persist each transfer record locally in Room
        if (items.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                val records = items.map { item ->
                    TransferHistoryEntity(
                        direction = state.direction.name,
                        peerDeviceName = peerName,
                        fileName = item.displayName,
                        category = item.category.name,
                        mimeType = item.mimeType,
                        sizeBytes = item.totalBytes,
                        savedUri = item.savedUri,
                        relativePath = item.savedRelativePath,
                        status = item.status.name,
                        timestampMs = finishedAt
                    )
                }
                transferHistoryDao.insertAll(records)
            }
        }

        if (completedItems.isNotEmpty()) {
            notificationHelper.notifyTransferComplete(
                direction = state.direction,
                peerName = peerName,
                completedCount = completedItems.size,
                totalBytes = completedBytes
            )
        }

        // Refresh ICF Music library automatically whenever audio tracks were received
        if (state.direction == TransferDirection.RECEIVED && state.receivedAudioCount > 0) {
            onAudioFilesReceived()
        }

        stopActiveSessionOnly()
    }

    private fun stopActiveSessionOnly() {
        sendJob?.cancel()
        sendJob = null
        activePayloadId = null
        payloadIdToFileId.clear()
        incomingFileMetaByPayloadId.clear()
        outgoingPayloadCompletions.values.forEach { it.complete(false) }
        outgoingPayloadCompletions.clear()
        engine.stopAll()
    }

    private fun generateQrAsync(deviceName: String, sessionCode: String) {
        viewModelScope.launch(Dispatchers.Default) {
            val payload = QuickShareUtils.buildQrSessionPayload(deviceName, sessionCode)
            val bmp = QrCodeGenerator.generateBitmap(payload, sizePx = 512)
            _qrBitmap.value = bmp
        }
    }

    private fun defaultDeviceName(): String {
        val model = Build.MODEL?.trim().orEmpty()
        return if (model.isNotBlank()) "ICF • $model" else "ICF Music Device"
    }

    private fun generateSessionCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..4).map { alphabet.random() }.joinToString("")
    }

    override fun onCleared() {
        super.onCleared()
        stopActiveSessionOnly()
    }

    class Factory(
        private val appContext: Context,
        private val transferHistoryDao: TransferHistoryDao,
        private val onAudioFilesReceived: () -> Unit
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return QuickShareViewModel(
                appContext = appContext.applicationContext,
                transferHistoryDao = transferHistoryDao,
                onAudioFilesReceived = onAudioFilesReceived
            ) as T
        }
    }
}
