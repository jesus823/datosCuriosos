package com.example.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "datodia_prefs"
)

data class DeviceIdentityKeys(
    val publicKeyBase64: String,
    val privateKeyBase64: String,
    val fingerprint: String
)

data class EncryptedPayload(
    val ciphertextBase64: String,
    val ivBase64: String
)

class VaultCryptoManager(private val appContext: Context) {

    private val secureRandom = SecureRandom()

    private fun userKeyPriv(uid: String) = stringPreferencesKey("ec_priv_enc_$uid")
    private fun userKeyIv(uid: String) = stringPreferencesKey("ec_priv_iv_$uid")
    private fun userKeyPub(uid: String) = stringPreferencesKey("ec_pub_$uid")
    private fun customSaltKey(uid: String, convId: String) = stringPreferencesKey("conv_salt_${uid}_$convId")
    private fun customSaltIvKey(uid: String, convId: String) = stringPreferencesKey("conv_salt_iv_${uid}_$convId")

    private val likedFactsKey = stringSetPreferencesKey("liked_fact_ids")
    private val savedFactsKey = stringSetPreferencesKey("saved_fact_ids")
    private val notificationsEnabledKey = booleanPreferencesKey("notifications_enabled")
    private val lastNotifiedMessageKey = stringPreferencesKey("last_notified_msg_id")

    val likedFactIdsFlow = appContext.vaultDataStore.data.map { prefs ->
        prefs[likedFactsKey] ?: emptySet()
    }

    val savedFactIdsFlow = appContext.vaultDataStore.data.map { prefs ->
        prefs[savedFactsKey] ?: emptySet()
    }

    val notificationsEnabledFlow = appContext.vaultDataStore.data.map { prefs ->
        prefs[notificationsEnabledKey] ?: true
    }

    suspend fun toggleLikedFact(factId: String) {
        appContext.vaultDataStore.edit { prefs ->
            val current = prefs[likedFactsKey]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(factId)) current.remove(factId)
            prefs[likedFactsKey] = current
        }
    }

    suspend fun toggleSavedFact(factId: String) {
        appContext.vaultDataStore.edit { prefs ->
            val current = prefs[savedFactsKey]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(factId)) current.remove(factId)
            prefs[savedFactsKey] = current
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        appContext.vaultDataStore.edit { prefs ->
            prefs[notificationsEnabledKey] = enabled
        }
    }

    suspend fun getLastNotifiedMessageId(): String? =
        appContext.vaultDataStore.data.first()[lastNotifiedMessageKey]

    suspend fun setLastNotifiedMessageId(msgId: String) {
        appContext.vaultDataStore.edit { prefs ->
            prefs[lastNotifiedMessageKey] = msgId
        }
    }

    suspend fun getOrCreateIdentityKeys(uid: String): DeviceIdentityKeys {
        val prefs = appContext.vaultDataStore.data.first()
        val storedPub = prefs[userKeyPub(uid)]
        val storedPrivEnc = prefs[userKeyPriv(uid)]
        val storedPrivIv = prefs[userKeyIv(uid)]

        if (!storedPub.isNullOrBlank() && !storedPrivEnc.isNullOrBlank() && !storedPrivIv.isNullOrBlank()) {
            val decryptedPriv = unwrapWithKeystore(storedPrivEnc, storedPrivIv)
            if (decryptedPriv != null) {
                val privB64 = Base64.encodeToString(decryptedPriv, Base64.NO_WRAP)
                return DeviceIdentityKeys(
                    publicKeyBase64 = storedPub,
                    privateKeyBase64 = privB64,
                    fingerprint = computeFingerprint(storedPub)
                )
            }
        }

        val keyPair = generateEcKeyPair()
        val pubB64 = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)
        val privBytes = keyPair.private.encoded
        val privB64 = Base64.encodeToString(privBytes, Base64.NO_WRAP)
        val (wrappedPriv, wrapIv) = wrapWithKeystore(privBytes)

        appContext.vaultDataStore.edit { editable ->
            editable[userKeyPub(uid)] = pubB64
            editable[userKeyPriv(uid)] = wrappedPriv
            editable[userKeyIv(uid)] = wrapIv
        }

        return DeviceIdentityKeys(
            publicKeyBase64 = pubB64,
            privateKeyBase64 = privB64,
            fingerprint = computeFingerprint(pubB64)
        )
    }

    suspend fun saveCustomPassphrase(uid: String, convId: String, passphrase: String) {
        appContext.vaultDataStore.edit { prefs ->
            if (passphrase.isBlank()) {
                prefs.remove(customSaltKey(uid, convId))
                prefs.remove(customSaltIvKey(uid, convId))
            } else {
                val (enc, iv) = wrapWithKeystore(passphrase.toByteArray(StandardCharsets.UTF_8))
                prefs[customSaltKey(uid, convId)] = enc
                prefs[customSaltIvKey(uid, convId)] = iv
            }
        }
    }

    suspend fun getCustomPassphrase(uid: String, convId: String): String {
        val prefs = appContext.vaultDataStore.data.first()
        val enc = prefs[customSaltKey(uid, convId)] ?: return ""
        val iv = prefs[customSaltIvKey(uid, convId)] ?: return ""
        val plain = unwrapWithKeystore(enc, iv) ?: return ""
        return String(plain, StandardCharsets.UTF_8)
    }

    fun deriveConversationKey(
        myPrivateKeyBase64: String,
        peerPublicKeyBase64: String,
        conversationId: String,
        optionalPassphrase: String = ""
    ): SecretKey {
        val keyFactory = KeyFactory.getInstance("EC")
        val myPriv = keyFactory.generatePrivate(
            PKCS8EncodedKeySpec(Base64.decode(myPrivateKeyBase64, Base64.NO_WRAP))
        )
        val peerPub = keyFactory.generatePublic(
            X509EncodedKeySpec(Base64.decode(peerPublicKeyBase64, Base64.NO_WRAP))
        )

        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(myPriv)
        agreement.doPhase(peerPub, true)
        val sharedSecret = agreement.generateSecret()

        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(sharedSecret)
        digest.update("|".toByteArray(StandardCharsets.UTF_8))
        digest.update(conversationId.toByteArray(StandardCharsets.UTF_8))
        if (optionalPassphrase.isNotBlank()) {
            digest.update("|".toByteArray(StandardCharsets.UTF_8))
            digest.update(optionalPassphrase.trim().toByteArray(StandardCharsets.UTF_8))
        }
        val keyBytes = digest.digest()
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptMessage(plaintext: String, secretKey: SecretKey): EncryptedPayload {
        val iv = ByteArray(GCM_IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun decryptMessage(ciphertextBase64: String, ivBase64: String, secretKey: SecretKey): Result<String> {
        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val plain = cipher.doFinal(ciphertext)
            Result.success(String(plain, StandardCharsets.UTF_8))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun generateEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun wrapWithKeystore(plainBytes: ByteArray): Pair<String, String> {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val encrypted = cipher.doFinal(plainBytes)
        return Base64.encodeToString(encrypted, Base64.NO_WRAP) to
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    }

    private fun unwrapWithKeystore(encBase64: String, ivBase64: String): ByteArray? {
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val encrypted = Base64.decode(encBase64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.doFinal(encrypted)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "datodia_master_aes_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128

        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        fun generateInviteCode(seed: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(seed.toByteArray(StandardCharsets.UTF_8))
            val chars = buildString {
                for (i in 0 until 6) {
                    val idx = (digest[i].toInt() and 0xFF) % CODE_ALPHABET.length
                    append(CODE_ALPHABET[idx])
                }
            }
            return "DT-$chars"
        }

        fun computeFingerprint(publicKeyBase64: String): String {
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(publicKeyBase64.toByteArray(StandardCharsets.UTF_8))
            val hex = hash.take(6).joinToString("") { "%02X".format(it) }
            return hex.chunked(4).joinToString("-")
        }
    }
}
