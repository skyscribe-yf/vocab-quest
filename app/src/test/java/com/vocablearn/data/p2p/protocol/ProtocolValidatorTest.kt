package com.vocablearn.data.p2p.protocol

import com.vocablearn.domain.race.RaceLevel
import com.vocablearn.domain.race.RacePlayerStatus
import com.vocablearn.domain.race.RaceStanding
import com.vocablearn.domain.sync.SyncManifestEntry
import com.vocablearn.domain.sync.SyncRecordKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ProtocolValidatorTest {
    @Test
    fun rejectsWrongProtocolVersion() {
        val msg = HeartbeatMessage(
            protocolVersion = 99,
            messageId = "1",
            sentAt = 0,
            deviceId = "d",
        )
        assertFalse(ProtocolValidator.validateEnvelope(msg))
    }

    @Test
    fun acceptsValidPairConfirm() {
        val msg = PairConfirmMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = 1,
            deviceId = "d",
            fingerprint = "123456",
            accepted = true,
        )
        assertTrue(ProtocolValidator.validateEnvelope(msg))
    }

    @Test
    fun rejectsBadFingerprint() {
        val msg = PairConfirmMessage(
            messageId = "1",
            sentAt = 1,
            deviceId = "d",
            fingerprint = "12ab56",
            accepted = true,
        )
        assertFalse(ProtocolValidator.validateEnvelope(msg))
    }

    @Test
    fun rejectsOversizedManifest() {
        val entries = List(ProtocolLimits.MAX_MANIFEST_ENTRIES + 1) { i ->
            SyncManifestEntry(
                syncId = "id$i",
                kind = SyncRecordKind.WORD,
                lamport = 1,
                deviceId = "d",
                updatedAt = 0,
            )
        }
        val msg = SyncManifestMessage(
            messageId = "1",
            sentAt = 0,
            deviceId = "d",
            entries = entries,
        )
        assertFalse(ProtocolValidator.validateEnvelope(msg))
    }

    @Test
    fun detectsDuplicateLearner() {
        val players = listOf(
            RaceStanding("d1", "learner-a", "Ann", status = RacePlayerStatus.READY),
        )
        assertTrue(ProtocolValidator.isDuplicateLearner(players, "learner-a"))
        assertFalse(ProtocolValidator.isDuplicateLearner(players, "learner-b"))
    }

    @Test
    fun lobbyRejectsTooManyPlayers() {
        val players = (1..5).map {
            RaceStanding("d$it", "l$it", "P$it", status = RacePlayerStatus.JOINED)
        }
        val msg = RaceLobbyMessage(
            messageId = "1",
            sentAt = 0,
            raceId = "r",
            hostDeviceId = "d1",
            level = RaceLevel.EASY,
            players = players,
        )
        assertFalse(ProtocolValidator.validateEnvelope(msg))
    }
}
