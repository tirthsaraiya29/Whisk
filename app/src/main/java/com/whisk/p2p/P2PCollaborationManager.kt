package com.whisk.p2p

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.whisk.data.repository.NotesRepository
import com.whisk.data.local.SecureStorageManager
import com.whisk.domain.model.Note
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.PrintWriter
import java.net.InetAddress
import java.util.UUID
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

@Serializable
data class P2PPeer(
    val id: String,
    val name: String,
    val hostAddress: String,
    val port: Int,
    val lastSeen: Long = System.currentTimeMillis()
)

@Serializable
data class P2PSyncPayload(
    val senderDeviceId: String,
    val senderName: String,
    val notes: List<P2PNoteTransfer>
)

@Serializable
data class P2PNoteTransfer(
    val id: String,
    val title: String,
    val body: String,
    val updatedAt: Long,
    val isArchived: Boolean,
    val isFavorite: Boolean,
    val tags: List<String>,
    val folder: String? = null,
    val typeId: String = "note",
    val aliases: List<String> = emptyList(),
    val isPinned: Boolean = false,
    val accentColor: String? = null,
)

data class P2PUiState(
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val discoveredPeers: List<P2PPeer> = emptyList(),
    val isSyncing: Boolean = false,
    val lastSyncMessage: String? = null
)

class P2PCollaborationManager(
    private val context: Context,
    private val notesRepository: NotesRepository,
    deviceId: String? = null,
    private val deviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}",
) {
    private val hasInjectedDeviceId = !deviceId.isNullOrBlank()
    private val secureStorageManager by lazy { SecureStorageManager(context) }
    private val deviceId: String = deviceId?.takeIf { it.isNotBlank() }
        ?: secureStorageManager.getSecret("p2p_device_id").ifBlank {
            UUID.randomUUID().toString().also { secureStorageManager.saveSecret("p2p_device_id", it) }
        }
    private val nsdManager: NsdManager? by lazy { context.getSystemService(Context.NSD_SERVICE) as? NsdManager }
    private val json = Json { ignoreUnknownKeys = true }

    private val _uiState = MutableStateFlow(P2PUiState())
    val uiState: StateFlow<P2PUiState> = _uiState.asStateFlow()

    private var serverSocket: SSLServerSocket? = null
    private var serverJob: Job? = null
    private val serviceType = "_whisk-sync._tcp."
    private var localPort = 0

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
            _uiState.update { it.copy(isAdvertising = true) }
        }

        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            _uiState.update { it.copy(isAdvertising = false) }
        }

        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
            _uiState.update { it.copy(isAdvertising = false) }
        }

        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            _uiState.update { it.copy(isAdvertising = false) }
        }
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) {
            _uiState.update { it.copy(isDiscovering = true) }
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            if (serviceInfo.serviceType == serviceType && serviceInfo.serviceName.contains("Whisk")) {
                nsdManager?.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}

                    override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                        val host = resolvedInfo.host.hostAddress ?: return
                        val remoteDeviceId = resolvedInfo.attributes["deviceId"]?.toString(Charsets.UTF_8)
                        val peer = P2PPeer(
                            id = remoteDeviceId?.takeIf { it.isNotBlank() } ?: resolvedInfo.serviceName,
                            name = resolvedInfo.serviceName,
                            hostAddress = host,
                            port = resolvedInfo.port
                        )
                        _uiState.update { state ->
                            val existing = state.discoveredPeers.filter { it.hostAddress != host }
                            state.copy(discoveredPeers = existing + peer)
                        }
                    }
                })
            }
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            _uiState.update { state ->
                state.copy(discoveredPeers = state.discoveredPeers.filter { it.name != serviceInfo.serviceName })
            }
        }

        override fun onDiscoveryStopped(serviceType: String) {
            _uiState.update { it.copy(isDiscovering = false) }
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            _uiState.update { it.copy(isDiscovering = false) }
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            _uiState.update { it.copy(isDiscovering = false) }
        }
    }

    fun startServerAndDiscovery(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            try {
                serverSocket = P2PTlsSecurity.createSSLServerSocket(0)
                localPort = serverSocket!!.localPort

                val serviceInfo = NsdServiceInfo().apply {
                    serviceName = "Whisk-${deviceName.take(12)}"
                    serviceType = this@P2PCollaborationManager.serviceType
                    port = localPort
                    setAttribute("deviceId", deviceId.toByteArray(Charsets.UTF_8))
                    setAttribute("deviceName", deviceName.take(64).toByteArray(Charsets.UTF_8))
                }

                nsdManager?.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
                nsdManager?.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)

                listenForIncomingConnections(scope)
            } catch (e: Exception) {
                _uiState.update { it.copy(lastSyncMessage = "P2P Server error: ${e.message}") }
            }
        }
    }

    private fun listenForIncomingConnections(scope: CoroutineScope) {
        serverJob = scope.launch(Dispatchers.IO) {
            while (serverSocket != null && !serverSocket!!.isClosed) {
                try {
                    val client = serverSocket!!.accept() as SSLSocket
                    scope.launch(Dispatchers.IO) { handleIncomingSync(client) }
                } catch (e: Exception) {
                    break
                }
            }
        }
    }

    companion object {
        const val MAX_PAYLOAD_BYTES = 10 * 1024 * 1024 // 10 MB limit for incoming P2P payload line
        const val MAX_SYNC_NOTES = 5_000
        const val MAX_NOTE_BODY_BYTES = 1 * 1024 * 1024
    }

    private val authorizedPeerDeviceIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>().apply {
        if (!hasInjectedDeviceId) {
            addAll(secureStorageManager.getSecret("p2p_authorized_peer_ids")
                .split(",").map { it.trim() }.filter { it.isNotBlank() })
        }
    }

    @Synchronized
    private fun persistAuthorizedPeers() {
        if (!hasInjectedDeviceId) {
            secureStorageManager.saveSecret("p2p_authorized_peer_ids", authorizedPeerDeviceIds.sorted().joinToString(","))
        }
    }

    fun authorizePeerDevice(peerDeviceId: String) {
        if (peerDeviceId.isBlank() || peerDeviceId == deviceId || peerDeviceId.length > 128) return
        authorizedPeerDeviceIds.add(peerDeviceId)
        persistAuthorizedPeers()
    }

    fun revokePeerDevice(peerDeviceId: String) {
        authorizedPeerDeviceIds.remove(peerDeviceId)
        persistAuthorizedPeers()
    }

    fun isPeerAuthorized(peerDeviceId: String): Boolean {
        return peerDeviceId == deviceId || authorizedPeerDeviceIds.contains(peerDeviceId)
    }

    private fun readBoundedLine(input: InputStream, maxBytes: Int): String? {
        val bytes = ByteArrayOutputStream()
        while (true) {
            val next = input.read()
            if (next == -1) {
                if (bytes.size() == 0) return null
                break
            }
            if (next == '\n'.code) break
            if (bytes.size() >= maxBytes) {
                throw IllegalStateException("Incoming P2P payload line exceeded maximum allowed size of $maxBytes bytes")
            }
            bytes.write(next)
        }
        val payload = bytes.toByteArray().let { data ->
            if (data.isNotEmpty() && data.last() == '\r'.code.toByte()) data.copyOf(data.size - 1) else data
        }
        return Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(payload))
            .toString()
    }

    private suspend fun handleIncomingSync(socket: SSLSocket) = withContext(Dispatchers.IO) {
        try {
            val writer = PrintWriter(socket.getOutputStream(), true)

            val line = readBoundedLine(socket.getInputStream(), MAX_PAYLOAD_BYTES)
            if (line != null) {
                val payload = json.decodeFromString<P2PSyncPayload>(line)

                if (!isPeerAuthorized(payload.senderDeviceId)) {
                    writer.println("ERROR Unauthorized device: ${payload.senderDeviceId}")
                    _uiState.update {
                        it.copy(lastSyncMessage = "Rejected sync attempt from unauthorized peer ${payload.senderName} (${payload.senderDeviceId})")
                    }
                    return@withContext
                }

                var mergedCount = 0

                require(payload.senderDeviceId.isNotBlank() && payload.senderDeviceId.length <= 128) {
                    "Invalid P2P sender identity"
                }
                require(payload.notes.size <= MAX_SYNC_NOTES) { "P2P sync contains too many notes" }
                val seenNoteIds = mutableSetOf<String>()
                payload.notes.forEach { remoteNote ->
                    if (remoteNote.id.isBlank() || !seenNoteIds.add(remoteNote.id)) return@forEach
                    if (remoteNote.title.isBlank() || remoteNote.body.toByteArray(Charsets.UTF_8).size > MAX_NOTE_BODY_BYTES) return@forEach
                    if (remoteNote.tags.any { it.equals("locked", true) || it.equals("secret", true) }) return@forEach
                    val local = notesRepository.getNoteById(remoteNote.id)
                    // Never let a peer overwrite a locally protected note.
                    if (local?.isLocked == true) return@forEach
                    if (local == null || remoteNote.updatedAt > local.updatedAt) {
                        notesRepository.saveNote(
                            Note(
                                id = remoteNote.id,
                                title = remoteNote.title,
                                body = remoteNote.body,
                                updatedAt = remoteNote.updatedAt,
                                createdAt = local?.createdAt ?: remoteNote.updatedAt,
                                isArchived = remoteNote.isArchived,
                                isFavorite = remoteNote.isFavorite,
                                tags = remoteNote.tags.ifEmpty { local?.tags ?: emptyList() },
                                folder = remoteNote.folder ?: local?.folder,
                                typeId = if (remoteNote.typeId != "note") remoteNote.typeId else (local?.typeId ?: "note"),
                                aliases = remoteNote.aliases.ifEmpty { local?.aliases ?: emptyList() },
                                isPinned = remoteNote.isPinned || (local?.isPinned == true),
                                accentColor = remoteNote.accentColor ?: local?.accentColor,
                            )
                        )
                        mergedCount++
                    }
                }

                writer.println("OK $mergedCount")
                _uiState.update { it.copy(lastSyncMessage = "Synced $mergedCount notes from ${payload.senderName}") }
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(lastSyncMessage = "P2P incoming sync error: ${e.message}") }
        } finally {
            socket.close()
        }
    }

    suspend fun syncWithPeer(peer: P2PPeer) = withContext(Dispatchers.IO) {
        if (!isPeerAuthorized(peer.id)) {
            _uiState.update { it.copy(isSyncing = false, lastSyncMessage = "Peer is not paired or has been revoked.") }
            return@withContext
        }
        _uiState.update { it.copy(isSyncing = true, lastSyncMessage = "Connecting to ${peer.name}...") }
        try {
            val notes = notesRepository.getAllNotesDirect().filter { !it.isLocked }
            val transfers = notes.map {
                P2PNoteTransfer(
                    id = it.id,
                    title = it.title,
                    body = it.body,
                    updatedAt = it.updatedAt,
                    isArchived = it.isArchived,
                    isFavorite = it.isFavorite,
                    tags = it.tags,
                    folder = it.folder,
                    typeId = it.typeId,
                    aliases = it.aliases,
                    isPinned = it.isPinned,
                    accentColor = it.accentColor,
                )
            }
            require(transfers.size <= MAX_SYNC_NOTES) { "Too many notes for a single P2P sync" }
            val payload = P2PSyncPayload(
                senderDeviceId = deviceId,
                senderName = deviceName,
                notes = transfers,
            )
            val serializedPayload = json.encodeToString(payload)
            require(serializedPayload.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES) {
                "P2P sync payload exceeds the maximum allowed size"
            }

            val socket: SSLSocket = P2PTlsSecurity.createSSLSocket(peer.hostAddress, peer.port) // lgtm[java/unsafe-cert-trust]
            val writer = PrintWriter(socket.getOutputStream(), true)

            writer.println(serializedPayload)
            val response = readBoundedLine(socket.getInputStream(), MAX_PAYLOAD_BYTES)
            socket.close()

            _uiState.update {
                it.copy(
                    isSyncing = false,
                    lastSyncMessage = "Synced successfully with ${peer.name} ($response)"
                )
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    lastSyncMessage = "Sync failed with ${peer.name}: ${e.localizedMessage}"
                )
            }
        }
    }

    fun stop() {
        try {
            nsdManager?.unregisterService(registrationListener)
            nsdManager?.stopServiceDiscovery(discoveryListener)
            serverJob?.cancel()
            serverSocket?.close()
        } catch (e: Exception) {
            // ignore cleanup errors
        }
    }
}
