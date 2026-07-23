package com.vocablearn.data.p2p

import com.vocablearn.data.local.FamilyMemberDao
import com.vocablearn.data.local.FamilyMemberEntity
import com.vocablearn.data.p2p.protocol.PairConfirmMessage
import com.vocablearn.data.p2p.protocol.PairOfferMessage
import com.vocablearn.data.p2p.protocol.ProtocolLimits
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PendingPairing(
    val peerDeviceId: String,
    val peerHost: String,
    val peerPort: Int,
    val peerPublicKey: ByteArray,
    val localNonce: String,
    val remoteNonce: String,
    val fingerprint: String,
)

@Singleton
class PairingRepository @Inject constructor(
    private val familyMemberDao: FamilyMemberDao,
    private val identity: DeviceIdentityStore,
) {
    fun observeMembers(): Flow<List<FamilyMemberEntity>> = familyMemberDao.observeActive()

    suspend fun activeMembers(): List<FamilyMemberEntity> = familyMemberDao.active()

    suspend fun isTrusted(deviceId: String, publicKeyPin: String): Boolean {
        val member = familyMemberDao.byId(deviceId) ?: return false
        return !member.revoked && member.publicKeyPin == publicKeyPin
    }

    suspend fun trustedPin(deviceId: String): String? =
        familyMemberDao.byId(deviceId)?.takeIf { !it.revoked }?.publicKeyPin

    fun buildOffer(localNonce: String = UUID.randomUUID().toString()): PairOfferMessage =
        // public key filled by caller after suspend ensureKeyPair
        PairOfferMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            deviceId = "",
            nonce = localNonce,
            publicKeyPem = "",
        )

    suspend fun makeOffer(): PairOfferMessage {
        val deviceId = identity.ensureDeviceId()
        val pub = identity.publicKeyBytes()
        return PairOfferMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            deviceId = deviceId,
            nonce = UUID.randomUUID().toString(),
            publicKeyPem = android.util.Base64.encodeToString(pub, android.util.Base64.NO_WRAP),
        )
    }

    suspend fun fingerprintFor(
        localOffer: PairOfferMessage,
        remoteOffer: PairOfferMessage,
    ): String {
        val localPub = identity.publicKeyBytes()
        val remotePub = android.util.Base64.decode(remoteOffer.publicKeyPem, android.util.Base64.NO_WRAP)
        return identity.pairingFingerprint(
            localPub = localPub,
            remotePub = remotePub,
            localNonce = localOffer.nonce,
            remoteNonce = remoteOffer.nonce,
        )
    }

    fun confirmMessage(fingerprint: String, accepted: Boolean, deviceId: String): PairConfirmMessage =
        PairConfirmMessage(
            messageId = UUID.randomUUID().toString(),
            sentAt = System.currentTimeMillis(),
            deviceId = deviceId,
            fingerprint = fingerprint.take(ProtocolLimits.FINGERPRINT_DIGITS),
            accepted = accepted,
        )

    suspend fun completePairing(
        peerDeviceId: String,
        peerDisplayName: String,
        peerPublicKeyPin: String,
        joinFamilyId: String?,
    ): String {
        val familyId = joinFamilyId ?: identity.ensureFamilyId()
        identity.setFamilyId(familyId)
        familyMemberDao.upsert(
            FamilyMemberEntity(
                deviceId = peerDeviceId,
                familyId = familyId,
                displayName = peerDisplayName.take(40),
                publicKeyPin = peerPublicKeyPin,
                pairedAt = System.currentTimeMillis(),
                lastSeenAt = System.currentTimeMillis(),
                revoked = false,
            ),
        )
        return familyId
    }

    suspend fun revoke(deviceId: String) {
        familyMemberDao.revoke(deviceId, System.currentTimeMillis())
    }

    suspend fun touch(deviceId: String) {
        familyMemberDao.touch(deviceId, System.currentTimeMillis())
    }
}
