package com.vocablearn.data.p2p

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.vocablearn.data.local.DeviceMetaDao
import com.vocablearn.data.local.DeviceMetaEntity
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Device identity for LAN peers.
 *
 * // ponytail: software EC identity wrapped by an Android Keystore AES key instead of
 * // full mutual-TLS X.509 (would need a cert library). Upgrade: Keystore-backed TLS certs.
 */
@Singleton
class DeviceIdentityStore @Inject constructor(
    private val deviceMetaDao: DeviceMetaDao,
) {
    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val WRAP_ALIAS = "vocab_quest_p2p_wrap"
        private const val META_DEVICE_ID = "device_id"
        private const val META_FAMILY_ID = "family_id"
        private const val META_DISPLAY = "device_display_name"
        private const val META_PRIV = "identity_priv_wrapped"
        private const val META_PUB = "identity_pub"
    }

    suspend fun ensureDeviceId(): String {
        deviceMetaDao.get(META_DEVICE_ID)?.let { return it }
        val id = UUID.randomUUID().toString()
        deviceMetaDao.upsert(DeviceMetaEntity(META_DEVICE_ID, id))
        return id
    }

    suspend fun familyId(): String? = deviceMetaDao.get(META_FAMILY_ID)

    suspend fun ensureFamilyId(): String {
        familyId()?.let { return it }
        val id = UUID.randomUUID().toString()
        deviceMetaDao.upsert(DeviceMetaEntity(META_FAMILY_ID, id))
        return id
    }

    suspend fun setFamilyId(id: String) {
        deviceMetaDao.upsert(DeviceMetaEntity(META_FAMILY_ID, id))
    }

    suspend fun displayName(): String =
        deviceMetaDao.get(META_DISPLAY) ?: "Vocab Quest"

    suspend fun setDisplayName(name: String) {
        deviceMetaDao.upsert(DeviceMetaEntity(META_DISPLAY, name.take(40)))
    }

    suspend fun ensureKeyPair(): KeyPair {
        val pubB64 = deviceMetaDao.get(META_PUB)
        val privWrapped = deviceMetaDao.get(META_PRIV)
        if (pubB64 != null && privWrapped != null) {
            val pub = decodePublic(Base64.decode(pubB64, Base64.NO_WRAP))
            val priv = unwrapPrivate(Base64.decode(privWrapped, Base64.NO_WRAP))
            return KeyPair(pub, priv)
        }
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val pair = kpg.generateKeyPair()
        deviceMetaDao.upsert(
            DeviceMetaEntity(META_PUB, Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)),
        )
        deviceMetaDao.upsert(
            DeviceMetaEntity(
                META_PRIV,
                Base64.encodeToString(wrapPrivate(pair.private.encoded), Base64.NO_WRAP),
            ),
        )
        return pair
    }

    suspend fun publicKeyPin(): String = sha256Hex(ensureKeyPair().public.encoded)

    suspend fun publicKeyBytes(): ByteArray = ensureKeyPair().public.encoded

    fun decodePublic(encoded: ByteArray): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded))

    fun pairingFingerprint(
        localPub: ByteArray,
        remotePub: ByteArray,
        localNonce: String,
        remoteNonce: String,
    ): String {
        val ordered = listOf(
            sha256Hex(localPub) + localNonce,
            sha256Hex(remotePub) + remoteNonce,
        ).sorted()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(ordered.joinToString("|").toByteArray(Charsets.UTF_8))
        val n = ((digest[0].toInt() and 0xff) shl 16) or
            ((digest[1].toInt() and 0xff) shl 8) or
            (digest[2].toInt() and 0xff)
        return (n % 1_000_000).toString().padStart(6, '0')
    }

    suspend fun deriveSessionKey(remotePublicEncoded: ByteArray): SecretKey {
        val local = ensureKeyPair()
        val remote = decodePublic(remotePublicEncoded)
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(local.private)
        ka.doPhase(remote, true)
        val shared = ka.generateSecret()
        val digest = MessageDigest.getInstance("SHA-256").digest(shared)
        return SecretKeySpec(digest, "AES")
    }

    fun encrypt(sessionKey: SecretKey, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, sessionKey)
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        return iv + ct
    }

    fun decrypt(sessionKey: SecretKey, blob: ByteArray): ByteArray {
        require(blob.size > 12) { "ciphertext too short" }
        val iv = blob.copyOfRange(0, 12)
        val ct = blob.copyOfRange(12, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, sessionKey, GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    private fun ensureWrapKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        if (!ks.containsAlias(WRAP_ALIAS)) {
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            kg.init(
                KeyGenParameterSpec.Builder(
                    WRAP_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            kg.generateKey()
        }
        return (ks.getEntry(WRAP_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
    }

    private fun wrapPrivate(raw: ByteArray): ByteArray {
        val key = ensureWrapKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(raw)
    }

    private fun unwrapPrivate(blob: ByteArray): PrivateKey {
        val key = ensureWrapKey()
        val iv = blob.copyOfRange(0, 12)
        val ct = blob.copyOfRange(12, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val raw = cipher.doFinal(ct)
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(raw))
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
