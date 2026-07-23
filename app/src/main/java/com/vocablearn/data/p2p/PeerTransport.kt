package com.vocablearn.data.p2p

import com.vocablearn.data.p2p.protocol.P2pEnvelope
import com.vocablearn.data.p2p.protocol.P2pProtocol
import com.vocablearn.data.p2p.protocol.ProtocolLimits
import com.vocablearn.data.p2p.protocol.ProtocolValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Length-prefixed LAN framing with optional AES-GCM after ECDH pairing.
 */
@Singleton
class PeerTransport @Inject constructor(
    private val identity: DeviceIdentityStore,
) {
    data class PeerConnection(
        val deviceId: String,
        val socket: Socket,
        val input: DataInputStream,
        val output: DataOutputStream,
        @Volatile var sessionKey: SecretKey? = null,
    )

    private val connections = ConcurrentHashMap<String, PeerConnection>()
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile var listenPort: Int = 0
        private set

    suspend fun startServer(onAccept: suspend (PeerConnection) -> Unit): Int =
        withContext(Dispatchers.IO) {
            if (serverSocket != null) return@withContext listenPort
            val server = ServerSocket(0)
            listenPort = server.localPort
            serverSocket = server
            Thread({
                try {
                    while (!server.isClosed) {
                        val raw = server.accept()
                        raw.soTimeout = 30_000
                        val conn = PeerConnection(
                            deviceId = "pending:${raw.inetAddress.hostAddress}:${System.nanoTime()}",
                            socket = raw,
                            input = DataInputStream(raw.inputStream),
                            output = DataOutputStream(raw.outputStream),
                        )
                        connections[conn.deviceId] = conn
                        kotlinx.coroutines.runBlocking { onAccept(conn) }
                    }
                } catch (_: Exception) {
                    // closed
                }
            }, "vq-p2p-accept").apply { isDaemon = true }.start()
            listenPort
        }

    fun stopServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        connections.values.forEach { runCatching { it.socket.close() } }
        connections.clear()
    }

    suspend fun connect(host: String, port: Int, peerDeviceId: String): PeerConnection =
        withContext(Dispatchers.IO) {
            val socket = Socket(InetAddress.getByName(host), port)
            socket.soTimeout = 30_000
            val conn = PeerConnection(
                deviceId = peerDeviceId,
                socket = socket,
                input = DataInputStream(socket.inputStream),
                output = DataOutputStream(socket.outputStream),
            )
            connections[peerDeviceId] = conn
            conn
        }

    fun registerConnection(deviceId: String, conn: PeerConnection) {
        connections.remove(conn.deviceId)
        val upgraded = conn.copy(deviceId = deviceId).also { it.sessionKey = conn.sessionKey }
        connections[deviceId] = upgraded
    }

    fun connection(deviceId: String): PeerConnection? = connections[deviceId]

    fun connectedDeviceIds(): Set<String> =
        connections.keys.filterNot { it.startsWith("pending:") }.toSet()

    suspend fun send(deviceId: String, envelope: P2pEnvelope) = withContext(Dispatchers.IO) {
        val conn = connections[deviceId] ?: error("Not connected to $deviceId")
        send(conn, envelope)
    }

    suspend fun send(conn: PeerConnection, envelope: P2pEnvelope) = withContext(Dispatchers.IO) {
        require(ProtocolValidator.validateEnvelope(envelope)) { "Invalid envelope" }
        writeFrame(conn, envelope)
    }

    suspend fun receive(conn: PeerConnection): P2pEnvelope = withContext(Dispatchers.IO) {
        readFrame(conn)
    }

    fun disconnect(deviceId: String) {
        connections.remove(deviceId)?.let { runCatching { it.socket.close() } }
    }

    private fun writeFrame(conn: PeerConnection, envelope: P2pEnvelope) {
        val body = P2pProtocol.json.encodeToString(P2pEnvelope.serializer(), envelope)
            .toByteArray(Charsets.UTF_8)
        val payload = conn.sessionKey?.let { identity.encrypt(it, body) } ?: body
        require(payload.size <= ProtocolLimits.MAX_FRAME_BYTES) { "Frame too large" }
        conn.output.writeInt(payload.size)
        conn.output.write(payload)
        conn.output.flush()
    }

    private fun readFrame(conn: PeerConnection): P2pEnvelope {
        val size = conn.input.readInt()
        require(size in 1..ProtocolLimits.MAX_FRAME_BYTES) { "Invalid frame size $size" }
        val bytes = ByteArray(size)
        conn.input.readFully(bytes)
        val plain = conn.sessionKey?.let { identity.decrypt(it, bytes) } ?: bytes
        return try {
            P2pProtocol.json.decodeFromString(P2pEnvelope.serializer(), plain.toString(Charsets.UTF_8))
        } catch (e: SerializationException) {
            throw IllegalArgumentException("Malformed envelope", e)
        }
    }
}
