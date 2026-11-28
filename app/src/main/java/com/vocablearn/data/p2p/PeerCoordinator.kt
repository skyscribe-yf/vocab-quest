package com.vocablearn.data.p2p

import android.util.Base64
import android.util.Log
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.p2p.protocol.HeartbeatMessage
import com.vocablearn.data.p2p.protocol.HelloMessage
import com.vocablearn.data.p2p.protocol.P2pEnvelope
import com.vocablearn.data.p2p.protocol.PairConfirmMessage
import com.vocablearn.data.p2p.protocol.PairOfferMessage
import com.vocablearn.data.p2p.protocol.RaceAnswerMessage
import com.vocablearn.data.p2p.protocol.RaceEndMessage
import com.vocablearn.data.p2p.protocol.RaceLobbyMessage
import com.vocablearn.data.p2p.protocol.RaceReadyMessage
import com.vocablearn.data.p2p.protocol.RaceStandingsMessage
import com.vocablearn.data.p2p.protocol.RaceStartMessage
import com.vocablearn.data.p2p.protocol.SyncAckMessage
import com.vocablearn.data.p2p.protocol.SyncBatchMessage
import com.vocablearn.data.p2p.protocol.SyncManifestMessage
import com.vocablearn.data.p2p.sync.SyncEngine
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.domain.race.RaceLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class PairingPrompt(
    val peerDeviceId: String,
    val peerHost: String,
    val peerPort: Int,
    val peerPin: String,
    val fingerprint: String,
    val localOffer: PairOfferMessage,
    val remoteOffer: PairOfferMessage,
)

data class PeerCoordinatorState(
    val running: Boolean = false,
    val listenPort: Int = 0,
    val discovered: List<DiscoveredPeer> = emptyList(),
    val connectedIds: Set<String> = emptySet(),
    val pendingPairing: PairingPrompt? = null,
    val lastError: String? = null,
)

/**
 * Foreground LAN lifecycle: advertise, discover, pair, sync, and race fan-out.
 */
@Singleton
class PeerCoordinator @Inject constructor(
    private val discovery: PeerDiscovery,
    private val transport: PeerTransport,
    private val identity: DeviceIdentityStore,
    private val pairing: PairingRepository,
    private val syncEngine: SyncEngine,
    private val raceCoordinator: RaceCoordinator,
    private val userRepository: UserRepository,
) {
    companion object {
        private const val TAG = "PeerCoordinator"
        private const val PROMPT_DEBOUNCE_MS = 2_500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(PeerCoordinatorState())
    val state: StateFlow<PeerCoordinatorState> = _state.asStateFlow()

    private val _prompts = MutableSharedFlow<PairingPrompt>(extraBufferCapacity = 1)
    val pairingPrompts: SharedFlow<PairingPrompt> = _prompts.asSharedFlow()

    private val dismissedUnpaired = ConcurrentHashMap.newKeySet<String>()
    private val offeredNonces = ConcurrentHashMap<String, PairOfferMessage>()
    private var discoveryJob: Job? = null
    private var activeUserId: Long? = null

    fun start(userId: Long) {
        if (_state.value.running && activeUserId == userId) return
        stop()
        activeUserId = userId
        scope.launch {
            try {
                val deviceId = identity.ensureDeviceId()
                identity.ensureKeyPair()
                val user = userRepository.get(userId)
                if (user != null) identity.setDisplayName(user.name)
                val port = transport.startServer { conn -> handleInbound(conn) }
                val pin = identity.publicKeyPin()
                discovery.advertise(port, deviceId, pin, identity.familyId())
                discovery.startDiscovery()
                _state.update { it.copy(running = true, listenPort = port) }
                discoveryJob = scope.launch {
                    discovery.discoveredPeers.collect { peers ->
                        _state.update { it.copy(discovered = peers.filter { p -> p.deviceId != deviceId }) }
                        peers.filter { it.deviceId != deviceId }.forEach { maybePromptOrReconnect(it) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "start failed", e)
                _state.update { it.copy(lastError = e.message, running = false) }
            }
        }
    }

    fun stop() {
        discoveryJob?.cancel()
        discoveryJob = null
        discovery.stopAll()
        transport.stopServer()
        activeUserId = null
        _state.value = PeerCoordinatorState()
    }

    fun dismissPrompt(peerDeviceId: String) {
        dismissedUnpaired.add(peerDeviceId)
        _state.update { it.copy(pendingPairing = null) }
    }

    fun acceptPairing() {
        val prompt = _state.value.pendingPairing ?: return
        scope.launch {
            try {
                val deviceId = identity.ensureDeviceId()
                val confirm = pairing.confirmMessage(prompt.fingerprint, true, deviceId)
                ensureConnected(prompt.peerDeviceId, prompt.peerHost, prompt.peerPort)
                enableSessionKey(prompt.peerDeviceId, prompt.remoteOffer.publicKeyPem)
                transport.send(prompt.peerDeviceId, confirm)
                pairing.completePairing(
                    peerDeviceId = prompt.peerDeviceId,
                    peerDisplayName = "Family device",
                    peerPublicKeyPin = prompt.peerPin,
                    joinFamilyId = null,
                )
                _state.update { it.copy(pendingPairing = null) }
                runSyncWith(prompt.peerDeviceId)
            } catch (e: Exception) {
                _state.update { it.copy(lastError = e.message) }
            }
        }
    }

    fun rejectPairing() {
        val prompt = _state.value.pendingPairing ?: return
        scope.launch {
            val deviceId = identity.ensureDeviceId()
            runCatching {
                ensureConnected(prompt.peerDeviceId, prompt.peerHost, prompt.peerPort)
                transport.send(
                    prompt.peerDeviceId,
                    pairing.confirmMessage(prompt.fingerprint, false, deviceId),
                )
            }
            dismissPrompt(prompt.peerDeviceId)
        }
    }

    suspend fun startRaceAsHost(level: RaceLevel, user: UserEntity) {
        val deviceId = identity.ensureDeviceId()
        raceCoordinator.createLobby(
            level = level,
            hostDeviceId = deviceId,
            hostLearnerSyncId = user.syncId.ifBlank { SyncIds.user(user.id) },
            hostDisplayName = user.name,
            userId = user.id,
        )
    }

    private suspend fun maybePromptOrReconnect(peer: DiscoveredPeer) {
        val trusted = pairing.isTrusted(peer.deviceId, peer.publicKeyPin)
        if (trusted) {
            if (peer.host != null && peer.port > 0) {
                runCatching {
                    ensureConnected(peer.deviceId, peer.host, peer.port)
                    pairing.touch(peer.deviceId)
                    runSyncWith(peer.deviceId)
                }
            }
            return
        }
        if (peer.deviceId in dismissedUnpaired) return
        if (_state.value.pendingPairing != null) return
        delay(PROMPT_DEBOUNCE_MS)
        if (peer.deviceId in dismissedUnpaired) return
        if (peer.host == null || peer.port <= 0) return
        beginPairing(peer)
    }

    private suspend fun beginPairing(peer: DiscoveredPeer) {
        val localOffer = pairing.makeOffer()
        offeredNonces[peer.deviceId] = localOffer
        ensureConnected(peer.deviceId, peer.host!!, peer.port)
        transport.send(peer.deviceId, localOffer)
        // Wait for remote offer via handleMessage; fingerprint assembled there
    }

    private suspend fun ensureConnected(deviceId: String, host: String, port: Int) {
        if (transport.connection(deviceId) != null) return
        val conn = transport.connect(host, port, deviceId)
        scope.launch { readLoop(conn) }
        sendHello(conn.deviceId)
        _state.update { it.copy(connectedIds = transport.connectedDeviceIds()) }
    }

    private suspend fun handleInbound(conn: PeerTransport.PeerConnection) {
        scope.launch { readLoop(conn) }
    }

    private suspend fun readLoop(conn: PeerTransport.PeerConnection) {
        try {
            while (!conn.socket.isClosed) {
                val envelope = transport.receive(conn)
                handleMessage(conn, envelope)
            }
        } catch (e: Exception) {
            Log.w(TAG, "connection closed ${conn.deviceId}: ${e.message}")
            transport.disconnect(conn.deviceId)
            raceCoordinator.markDisconnected(conn.deviceId)
            _state.update { it.copy(connectedIds = transport.connectedDeviceIds()) }
        }
    }

    private suspend fun handleMessage(conn: PeerTransport.PeerConnection, envelope: P2pEnvelope) {
        when (envelope) {
            is HelloMessage -> {
                transport.registerConnection(envelope.deviceId, conn)
                _state.update { it.copy(connectedIds = transport.connectedDeviceIds()) }
            }
            is PairOfferMessage -> onPairOffer(conn, envelope)
            is PairConfirmMessage -> onPairConfirm(envelope)
            is SyncManifestMessage -> {
                val batch = syncEngine.recordsNeededByRemote(envelope)
                transport.send(envelope.deviceId, batch)
            }
            is SyncBatchMessage -> {
                val ack = syncEngine.applyBatch(envelope)
                transport.send(envelope.deviceId, ack)
                // Paged transfer: the sender capped this batch, so ask for the next page by
                // re-sending our manifest with its cursor. The sender filters its stream past
                // that syncId, so the loop ends when a batch arrives with hasMore = false.
                if (envelope.hasMore) runSyncWith(envelope.deviceId, envelope.cursor)
            }
            is SyncAckMessage -> Unit
            is RaceLobbyMessage -> {
                val userId = activeUserId ?: return
                val user = userRepository.get(userId) ?: return
                raceCoordinator.joinLobby(
                    lobby = envelope,
                    deviceId = identity.ensureDeviceId(),
                    learnerSyncId = user.syncId.ifBlank { SyncIds.user(user.id) },
                    displayName = user.name,
                    userId = user.id,
                )
            }
            is RaceReadyMessage -> raceCoordinator.onReadyMessage(envelope)
            is RaceStartMessage -> raceCoordinator.onStartMessage(envelope)
            is RaceAnswerMessage -> raceCoordinator.onAnswerMessage(envelope)
            is RaceStandingsMessage -> raceCoordinator.onStandingsMessage(envelope)
            is RaceEndMessage -> raceCoordinator.onEndMessage(envelope)
            is HeartbeatMessage -> Unit
            else -> Unit
        }
    }

    private suspend fun onPairOffer(conn: PeerTransport.PeerConnection, remote: PairOfferMessage) {
        val local = offeredNonces[remote.deviceId] ?: pairing.makeOffer().also {
            offeredNonces[remote.deviceId] = it
            transport.send(conn, it)
        }
        val fingerprint = pairing.fingerprintFor(local, remote)
        val peerPub = Base64.decode(remote.publicKeyPem, Base64.NO_WRAP)
        val pin = identity.pairingFingerprint(peerPub, peerPub, "", "").let {
            // pin is sha of public key
            java.security.MessageDigest.getInstance("SHA-256").digest(peerPub)
                .joinToString("") { b -> "%02x".format(b) }
        }
        enableSessionKey(conn.deviceId, remote.publicKeyPem)
        val prompt = PairingPrompt(
            peerDeviceId = remote.deviceId,
            peerHost = conn.socket.inetAddress.hostAddress.orEmpty(),
            peerPort = 0,
            peerPin = pin,
            fingerprint = fingerprint,
            localOffer = local,
            remoteOffer = remote,
        )
        _state.update { it.copy(pendingPairing = prompt) }
        _prompts.tryEmit(prompt)
    }

    private suspend fun onPairConfirm(msg: PairConfirmMessage) {
        val pending = _state.value.pendingPairing ?: return
        if (msg.deviceId != pending.peerDeviceId) return
        if (!msg.accepted || msg.fingerprint != pending.fingerprint) {
            dismissPrompt(msg.deviceId)
            return
        }
        pairing.completePairing(
            peerDeviceId = msg.deviceId,
            peerDisplayName = "Family device",
            peerPublicKeyPin = pending.peerPin,
            joinFamilyId = null,
        )
        _state.update { it.copy(pendingPairing = null) }
        runSyncWith(msg.deviceId)
    }

    private suspend fun enableSessionKey(deviceId: String, remotePublicPem: String) {
        val remoteBytes = Base64.decode(remotePublicPem, Base64.NO_WRAP)
        val key = identity.deriveSessionKey(remoteBytes)
        transport.connection(deviceId)?.sessionKey = key
    }

    private suspend fun sendHello(deviceId: String) {
        val hello = HelloMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            deviceId = identity.ensureDeviceId(),
            publicKeyPin = identity.publicKeyPin(),
            familyId = identity.familyId(),
            displayHint = identity.displayName(),
        )
        transport.send(deviceId, hello)
    }

    private suspend fun runSyncWith(deviceId: String, resumeAfter: String? = null) {
        val manifest = syncEngine.buildManifest().copy(resumeAfter = resumeAfter)
        transport.send(deviceId, manifest)
    }
}
