package com.vocablearn.data.p2p.protocol

import com.vocablearn.domain.race.RaceAnswerReport
import com.vocablearn.domain.race.RaceLevel
import com.vocablearn.domain.race.RacePlayerStatus
import com.vocablearn.domain.race.RaceStanding
import com.vocablearn.domain.sync.SyncManifestEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Versioned length-prefixed JSON envelopes for LAN peers.
 * Keep payloads small and reject anything outside [ProtocolLimits].
 */
object P2pProtocol {
    const val VERSION = 1
    const val SERVICE_TYPE = "_vocabquest._tcp."
    const val SERVICE_NAME_PREFIX = "VQ"

    val json = Json {
        // Forward compatible: family devices update at different times, so a peer running an
        // older build must be able to skip fields it does not know (e.g. sync pagination).
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
}

object ProtocolLimits {
    const val MAX_MANIFEST_ENTRIES = 5_000
    // A manifest entry serializes to ~150 bytes, so the frame must fit MAX_MANIFEST_ENTRIES
    // (5_000 x 150 B ~ 750 KB); at the old 256 KB a device past ~1_800 records could not
    // exchange a manifest at all and its sync died on connect.
    const val MAX_FRAME_BYTES = 1024 * 1024
    const val MAX_BATCH_RECORDS = 200
    const val MAX_PLAYERS = 4
    const val MAX_DISPLAY_NAME = 40
    const val FINGERPRINT_DIGITS = 6
}

@Serializable
sealed interface P2pEnvelope {
    val protocolVersion: Int
    val messageId: String
    val sentAt: Long
}

@Serializable
data class HelloMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val deviceId: String,
    val publicKeyPin: String,
    val familyId: String?,
    val displayHint: String,
) : P2pEnvelope

@Serializable
data class PairOfferMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val deviceId: String,
    val nonce: String,
    val publicKeyPem: String,
) : P2pEnvelope

@Serializable
data class PairConfirmMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val deviceId: String,
    val fingerprint: String,
    val accepted: Boolean,
) : P2pEnvelope

@Serializable
data class SyncManifestMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val deviceId: String,
    val entries: List<SyncManifestEntry>,
    /** Keyset cursor: the peer resumes its record stream strictly after this syncId. */
    val resumeAfter: String? = null,
) : P2pEnvelope

@Serializable
data class SyncBatchMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val deviceId: String,
    val recordsJson: List<String>,
    /** Last syncId in this page; null when the stream is exhausted. */
    val cursor: String? = null,
    /** True when more records follow this page; the receiver re-sends its manifest to continue. */
    val hasMore: Boolean = false,
) : P2pEnvelope

@Serializable
data class SyncAckMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val deviceId: String,
    val cursor: String? = null,
    val ok: Boolean,
) : P2pEnvelope

@Serializable
data class RaceLobbyMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val raceId: String,
    val hostDeviceId: String,
    val level: RaceLevel,
    val players: List<RaceStanding>,
) : P2pEnvelope

@Serializable
data class RaceReadyMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val raceId: String,
    val deviceId: String,
    val learnerSyncId: String,
    val displayName: String,
    val ready: Boolean,
) : P2pEnvelope

@Serializable
data class RaceStartMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val raceId: String,
    val level: RaceLevel,
    val startAtEpochMs: Long,
    val questionCount: Int,
) : P2pEnvelope

@Serializable
data class RaceAnswerMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val report: RaceAnswerReport,
) : P2pEnvelope

@Serializable
data class RaceStandingsMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val raceId: String,
    val questionIndex: Int,
    val standings: List<RaceStanding>,
) : P2pEnvelope

@Serializable
data class RaceEndMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val raceId: String,
    val standings: List<RaceStanding>,
    val cancelled: Boolean = false,
) : P2pEnvelope

@Serializable
data class HeartbeatMessage(
    override val protocolVersion: Int = P2pProtocol.VERSION,
    override val messageId: String,
    override val sentAt: Long,
    val deviceId: String,
) : P2pEnvelope

object ProtocolValidator {
    fun validateEnvelope(envelope: P2pEnvelope): Boolean {
        if (envelope.protocolVersion != P2pProtocol.VERSION) return false
        if (envelope.messageId.isBlank()) return false
        return when (envelope) {
            is SyncManifestMessage ->
                envelope.entries.size <= ProtocolLimits.MAX_MANIFEST_ENTRIES &&
                    envelope.deviceId.isNotBlank()
            is SyncBatchMessage ->
                envelope.recordsJson.size <= ProtocolLimits.MAX_BATCH_RECORDS &&
                    envelope.deviceId.isNotBlank()
            is RaceLobbyMessage ->
                envelope.players.size <= ProtocolLimits.MAX_PLAYERS &&
                    envelope.players.all { it.displayName.length <= ProtocolLimits.MAX_DISPLAY_NAME }
            is RaceReadyMessage ->
                envelope.displayName.length <= ProtocolLimits.MAX_DISPLAY_NAME &&
                    envelope.learnerSyncId.isNotBlank()
            is RaceStandingsMessage ->
                envelope.standings.size <= ProtocolLimits.MAX_PLAYERS
            is RaceEndMessage ->
                envelope.standings.size <= ProtocolLimits.MAX_PLAYERS
            is PairConfirmMessage ->
                envelope.fingerprint.length == ProtocolLimits.FINGERPRINT_DIGITS &&
                    envelope.fingerprint.all { it.isDigit() }
            else -> true
        }
    }

    fun isDuplicateLearner(players: List<RaceStanding>, learnerSyncId: String): Boolean =
        players.any { it.learnerSyncId == learnerSyncId && it.status != RacePlayerStatus.DNF }
}
