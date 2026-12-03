package com.assetboard.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The refresh token for one profile, encrypted with a key the Android Keystore keeps. The access
 * token never reaches disk. When the Keystore is unavailable (some test runners, a broken
 * provider) the token lives in memory only: syncing works until the process ends, and then the
 * user signs in again, rather than the token being written in the clear.
 */
class SessionStore(context: Context, private val profileId: String) {
    private val prefs = context.getSharedPreferences("sessions", Context.MODE_PRIVATE)
    private val key = "refresh_$profileId"
    private val attemptKey = "attempt_$profileId"

    fun save(refreshToken: String, accessToken: String? = null, accessUntilMs: Long = 0L) {
        // Shared across instances: a profile switch builds a new store before the Keystore has
        // necessarily written anything, and a test runner may have no Keystore at all.
        memory[profileId] = refreshToken
        pendingAttempts.remove(profileId)
        if (accessToken != null && accessUntilMs > 0L) {
            accessMemory[profileId] = accessToken to accessUntilMs
        }
        // commit, not apply: this token is the only way back into the account after a process
        // death, and losing it just makes the user sign in again.
        val enc = TokenCipher.encrypt(refreshToken)
        if (enc != null) {
            prefs.edit(commit = true) {
                putString(key, enc)
                remove(attemptKey)
            }
        } else {
            prefs.edit(commit = true) { remove(attemptKey) }
        }
    }

    /** Carries an already-minted access token across a profile container rebuild. */
    fun cachedAccess(): Pair<String, Long>? = accessMemory[profileId]

    fun clearCachedAccess() {
        accessMemory.remove(profileId)
    }

    /**
     * Returns a stable Idempotency-Key for an in-flight refresh of the current refresh token,
     * persisted until [save] replaces the token or [clear] ends the session. If a mobile network
     * drops the server's HTTP 200, the next attempt sends this same key so the server recovers
     * cleanly instead of treating the retry as token theft.
     */
    fun refreshAttemptId(): String {
        pendingAttempts[profileId]?.let { return it }
        prefs.getString(attemptKey, null)?.takeIf { it.isNotBlank() }?.let {
            pendingAttempts[profileId] = it
            return it
        }
        val id = java.util.UUID.randomUUID().toString()
        pendingAttempts[profileId] = id
        prefs.edit(commit = true) { putString(attemptKey, id) }
        return id
    }

    fun load(): String? {
        memory[profileId]?.let { return it }
        val stored = prefs.getString(key, null) ?: return null
        val plain = TokenCipher.decrypt(stored) ?: return null
        memory[profileId] = plain
        return plain
    }

    fun has(): Boolean = load() != null

    fun clear() {
        memory.remove(profileId)
        pendingAttempts.remove(profileId)
        accessMemory.remove(profileId)
        prefs.edit(commit = true) {
            remove(key)
            remove(attemptKey)
        }
    }

    companion object {
        private val memory = java.util.concurrent.ConcurrentHashMap<String, String>()
        private val pendingAttempts = java.util.concurrent.ConcurrentHashMap<String, String>()
        private val accessMemory = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()
    }
}

internal object TokenCipher {
    private const val ALIAS = "assetboard.session.v1"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12

    @Synchronized
    fun encrypt(plain: String): String? = runCatching {
        val secret = key(recreate = false) ?: return null
        val encoded = seal(plain, secret)
        // Verify round-trip once; if a corrupted OEM Keystore entry produces unreadable bytes,
        // recreate the alias and seal again so the caller never persists an unrecoverable blob.
        if (unseal(encoded, secret) == plain) return@runCatching encoded
        val fresh = key(recreate = true) ?: return null
        seal(plain, fresh)
    }.recoverCatching {
        val fresh = key(recreate = true) ?: return null
        seal(plain, fresh)
    }.getOrNull()

    @Synchronized
    fun decrypt(encoded: String): String? = runCatching {
        val secret = key(recreate = false) ?: return null
        unseal(encoded, secret)
    }.getOrNull()

    private fun seal(plain: String, secret: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(cipher.iv + body)
    }

    private fun unseal(encoded: String, secret: SecretKey): String? {
        val bytes = Base64.getDecoder().decode(encoded)
        if (bytes.size <= IV_BYTES) return null
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }

    private fun key(recreate: Boolean): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (recreate) runCatching { store.deleteEntry(ALIAS) }
        else (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}