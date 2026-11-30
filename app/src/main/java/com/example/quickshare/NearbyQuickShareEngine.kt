package com.example.quickshare

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

interface NearbyQuickShareListener {
    fun onPeerDiscovered(endpointId: String, deviceName: String)
    fun onPeerLost(endpointId: String)
    fun onConnectionInitiated(endpointId: String, peerName: String, authPin4Digit: String, isIncoming: Boolean)
    fun onConnectionEstablished(endpointId: String)
    fun onConnectionRejectedOrFailed(endpointId: String, reason: String)
    fun onPeerDisconnected(endpointId: String)
    fun onControlMessageReceived(endpointId: String, bytes: ByteArray)
    fun onIncomingFilePayloadStarted(endpointId: String, payloadId: Long)
    fun onPayloadProgress(payloadId: Long, bytesTransferred: Long, totalBytes: Long)
    fun onPayloadCompleted(payloadId: Long, isIncoming: Boolean, inputStreamProvider: (() -> InputStream?)?, cleanup: () -> Unit)
    fun onPayloadFailedOrCancelled(payloadId: Long, cancelled: Boolean)
}

/**
 * Wraps Google Play Services Nearby Connections API using Strategy.P2P_POINT_TO_POINT
 * for encrypted, high-throughput, direct device-to-device offline file sharing.
 */
class NearbyQuickShareEngine(
    private val context: Context,
    private val listener: NearbyQuickShareListener
) {
    companion object {
        const val SERVICE_ID = "com.icfmusic.player.QUICK_SHARE"
    }

    @Volatile
    private var connectionsClient: ConnectionsClient? = null

    private fun getOrCreateClient(): ConnectionsClient {
        return connectionsClient ?: synchronized(this) {
            connectionsClient ?: Nearby.getConnectionsClient(context.applicationContext).also {
                connectionsClient = it
            }
        }
    }

    private val incomingFilePayloads = ConcurrentHashMap<Long, Payload>()
    private val outgoingOpenFds = ConcurrentHashMap<Long, ParcelFileDescriptor>()

    fun isPlayServicesAvailable(): Boolean {
        return runCatching {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        }.getOrDefault(false)
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    payload.asBytes()?.let { bytes ->
                        listener.onControlMessageReceived(endpointId, bytes)
                    }
                }
                Payload.Type.FILE -> {
                    incomingFilePayloads[payload.id] = payload
                    listener.onIncomingFilePayloadStarted(endpointId, payload.id)
                }
                else -> Unit
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val payloadId = update.payloadId
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    listener.onPayloadProgress(
                        payloadId = payloadId,
                        bytesTransferred = update.bytesTransferred,
                        totalBytes = update.totalBytes
                    )
                }
                PayloadTransferUpdate.Status.SUCCESS -> {
                    val incoming = incomingFilePayloads.remove(payloadId)
                    if (incoming != null) {
                        val provider: () -> InputStream? = {
                            openIncomingPayloadStream(incoming)
                        }
                        val cleanup: () -> Unit = {
                            cleanupIncomingPayload(incoming)
                        }
                        listener.onPayloadCompleted(
                            payloadId = payloadId,
                            isIncoming = true,
                            inputStreamProvider = provider,
                            cleanup = cleanup
                        )
                    } else {
                        closeOutgoingFd(payloadId)
                        listener.onPayloadCompleted(
                            payloadId = payloadId,
                            isIncoming = false,
                            inputStreamProvider = null,
                            cleanup = {}
                        )
                    }
                }
                PayloadTransferUpdate.Status.CANCELED -> {
                    incomingFilePayloads.remove(payloadId)?.let(::cleanupIncomingPayload)
                    closeOutgoingFd(payloadId)
                    listener.onPayloadFailedOrCancelled(payloadId, cancelled = true)
                }
                PayloadTransferUpdate.Status.FAILURE -> {
                    incomingFilePayloads.remove(payloadId)?.let(::cleanupIncomingPayload)
                    closeOutgoingFd(payloadId)
                    listener.onPayloadFailedOrCancelled(payloadId, cancelled = false)
                }
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Security requirement: NEVER auto-accept. Always present 4-digit PIN for manual user confirmation.
            val digits = info.authenticationDigits.ifBlank { "0000" }
            listener.onConnectionInitiated(
                endpointId = endpointId,
                peerName = info.endpointName.ifBlank { "ICF Music Device" },
                authPin4Digit = digits,
                isIncoming = info.isIncomingConnection
            )
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            when (resolution.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    listener.onConnectionEstablished(endpointId)
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    listener.onConnectionRejectedOrFailed(endpointId, "Connection was declined by the other device.")
                }
                else -> {
                    listener.onConnectionRejectedOrFailed(
                        endpointId,
                        resolution.status.statusMessage ?: "Could not establish direct peer connection."
                    )
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            clearTrackedPayloads()
            listener.onPeerDisconnected(endpointId)
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            listener.onPeerDiscovered(
                endpointId = endpointId,
                deviceName = info.endpointName.ifBlank { "ICF Music Receiver" }
            )
        }

        override fun onEndpointLost(endpointId: String) {
            listener.onPeerLost(endpointId)
        }
    }

    fun startAdvertising(
        deviceName: String,
        onStarted: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isPlayServicesAvailable()) {
            onError("Google Play Services is required for Nearby Connections offline discovery.")
            return
        }
        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_POINT_TO_POINT)
            .build()
        getOrCreateClient().startAdvertising(deviceName, SERVICE_ID, connectionLifecycleCallback, options)
            .addOnSuccessListener { onStarted() }
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Failed to start receiving session. Check Wi-Fi & Bluetooth.")
            }
    }

    fun stopAdvertising() {
        val activeClient = connectionsClient ?: return
        runCatching { activeClient.stopAdvertising() }
    }

    fun startDiscovery(
        onStarted: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isPlayServicesAvailable()) {
            onError("Google Play Services is required for Nearby Connections offline discovery.")
            return
        }
        val options = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_POINT_TO_POINT)
            .build()
        getOrCreateClient().startDiscovery(SERVICE_ID, discoveryCallback, options)
            .addOnSuccessListener { onStarted() }
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Failed to scan for nearby ICF Music devices. Check Wi-Fi & Bluetooth.")
            }
    }

    fun stopDiscovery() {
        val activeClient = connectionsClient ?: return
        runCatching { activeClient.stopDiscovery() }
    }

    fun requestConnection(
        localDeviceName: String,
        endpointId: String,
        onError: (String) -> Unit
    ) {
        getOrCreateClient().requestConnection(localDeviceName, endpointId, connectionLifecycleCallback)
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Unable to request connection with selected device.")
            }
    }

    fun acceptConnection(endpointId: String, onError: (String) -> Unit) {
        getOrCreateClient().acceptConnection(endpointId, payloadCallback)
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Failed to accept connection.")
            }
    }

    fun rejectConnection(endpointId: String) {
        val activeClient = connectionsClient ?: return
        runCatching { activeClient.rejectConnection(endpointId) }
    }

    fun sendControlMessage(
        endpointId: String,
        bytes: ByteArray,
        onError: (String) -> Unit = {}
    ) {
        val payload = Payload.fromBytes(bytes)
        getOrCreateClient().sendPayload(endpointId, payload)
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Failed to send control message to peer.")
            }
    }

    /**
     * Opens a read-only ParcelFileDescriptor for a SAF/PhotoPicker/MediaStore Uri and prepares
     * a Nearby FILE Payload so we can send FILE_META with its payloadId before streaming bytes.
     */
    fun prepareFilePayload(uri: Uri): Payload? {
        return runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            val payload = Payload.fromFile(pfd)
            outgoingOpenFds[payload.id] = pfd
            payload
        }.getOrNull()
    }

    fun sendPreparedPayload(
        endpointId: String,
        payload: Payload,
        onError: (String) -> Unit
    ) {
        getOrCreateClient().sendPayload(endpointId, payload)
            .addOnFailureListener { e ->
                closeOutgoingFd(payload.id)
                onError(e.localizedMessage ?: "Failed to stream file payload.")
            }
    }

    fun cancelPayload(payloadId: Long) {
        connectionsClient?.let { activeClient ->
            runCatching { activeClient.cancelPayload(payloadId) }
        }
        closeOutgoingFd(payloadId)
        incomingFilePayloads.remove(payloadId)?.let(::cleanupIncomingPayload)
    }

    fun disconnectFromEndpoint(endpointId: String) {
        connectionsClient?.let { activeClient ->
            runCatching { activeClient.disconnectFromEndpoint(endpointId) }
        }
        clearTrackedPayloads()
    }

    fun stopAll() {
        connectionsClient?.let { activeClient ->
            runCatching { activeClient.stopDiscovery() }
            runCatching { activeClient.stopAdvertising() }
            runCatching { activeClient.stopAllEndpoints() }
        }
        clearTrackedPayloads()
    }

    private fun openIncomingPayloadStream(payload: Payload): InputStream? {
        val filePayload = payload.asFile() ?: return null
        val uri = filePayload.asUri()
        if (uri != null) {
            val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            if (stream != null) return stream
        }
        val pfd = filePayload.asParcelFileDescriptor()
        if (pfd != null) {
            return ParcelFileDescriptor.AutoCloseInputStream(pfd)
        }
        return null
    }

    private fun cleanupIncomingPayload(payload: Payload) {
        runCatching {
            val filePayload = payload.asFile() ?: return
            filePayload.asUri()?.let { uri ->
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
            @Suppress("DEPRECATION")
            filePayload.asJavaFile()?.let { javaFile ->
                if (javaFile.exists()) javaFile.delete()
            }
        }
    }

    private fun closeOutgoingFd(payloadId: Long) {
        outgoingOpenFds.remove(payloadId)?.let { fd ->
            runCatching { fd.close() }
        }
    }

    private fun clearTrackedPayloads() {
        incomingFilePayloads.values.forEach(::cleanupIncomingPayload)
        incomingFilePayloads.clear()
        outgoingOpenFds.values.forEach { fd -> runCatching { fd.close() } }
        outgoingOpenFds.clear()
    }
}
