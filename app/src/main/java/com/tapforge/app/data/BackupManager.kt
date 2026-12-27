package com.tapforge.app.data

import com.tapforge.app.ui.theme.ThemeConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class FullBackupBundle(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val cards: List<SavedItem> = emptyList(),
    val rules: List<TriggerRule> = emptyList(),
    val variables: Map<String, String> = emptyMap(),
    val theme: ThemeConfig = ThemeConfig(),
)

/**
 * Exports and restores complete TapForge workspaces (Cards, Trigger Rules, Variables, Theme)
 * either as readable JSON or AES-256-GCM passphrase-encrypted `.tfbackup` envelopes.
 */
object BackupManager {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private const val ENCRYPTED_PREFIX = "TAPFORGE_AESGCM_V1:"

    fun exportPlain(bundle: FullBackupBundle): String = json.encodeToString(bundle)

    fun importPlain(raw: String): FullBackupBundle = json.decodeFromString(raw)

    fun exportEncrypted(bundle: FullBackupBundle, passphrase: String): String {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters" }
        val plain = exportPlain(bundle).toByteArray(Charsets.UTF_8)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plain)
        val b64 = Base64.getEncoder()
        return "$ENCRYPTED_PREFIX${b64.encodeToString(salt)}:${b64.encodeToString(iv)}:${b64.encodeToString(ciphertext)}"
    }

    fun importAny(raw: String, passphrase: String = ""): FullBackupBundle {
        val trimmed = raw.trim()
        if (!trimmed.startsWith(ENCRYPTED_PREFIX)) return importPlain(trimmed)
        require(passphrase.isNotBlank()) { "Passphrase required for encrypted backup" }
        val parts = trimmed.removePrefix(ENCRYPTED_PREFIX).split(':')
        require(parts.size == 3) { "Corrupted encrypted backup" }
        val b64 = Base64.getDecoder()
        val salt = b64.decode(parts[0])
        val iv = b64.decode(parts[1])
        val ciphertext = b64.decode(parts[2])
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        return importPlain(plain)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 65_536, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
