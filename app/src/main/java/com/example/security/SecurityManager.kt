package com.example.security

import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic security primitives:
 * - PIN hashing: PBKDF2WithHmacSHA256 (100,000 iterations) + random 16-byte salt + constant-time verify.
 * - Backup encryption: AES-256-GCM authenticated encryption + PBKDF2WithHmacSHA256 key derivation
 *   + SHA-256 integrity hash inside encrypted envelope.
 * Never logs or persists plaintext passwords or PINs.
 */
object SecurityManager {

  private const val PIN_ITERATIONS = 100_000
  private const val BACKUP_ITERATIONS = 120_000
  private const val KEY_LEN_BITS = 256
  private const val SALT_BYTES = 16
  private const val GCM_IV_BYTES = 12
  private const val GCM_TAG_BITS = 128
  private const val MIN_BACKUP_ITERATIONS = 10_000
  private const val MAX_BACKUP_ITERATIONS = 500_000
  private const val BACKUP_FORMAT = "EXPENSE_MANAGER_ENC_V1"

  private val rng = SecureRandom()

  fun hashPin(pin: String): Pair<String, String> {
    val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
    val chars = pin.toCharArray()
    val hash = deriveKey(chars, salt, PIN_ITERATIONS)
    return try {
      encode(hash) to encode(salt)
    } finally {
      hash.fill(0)
    }
  }

  fun verifyPin(pin: String, storedHashB64: String, storedSaltB64: String): Boolean {
    if (storedHashB64.isBlank() || storedSaltB64.isBlank()) return false
    var actual: ByteArray? = null
    return try {
      val salt = decode(storedSaltB64)
      val expected = decode(storedHashB64)
      if (salt.isEmpty() || expected.isEmpty()) return false
      actual = deriveKey(pin.toCharArray(), salt, PIN_ITERATIONS)
      MessageDigest.isEqual(expected, actual)
    } catch (_: Exception) {
      false
    } finally {
      actual?.fill(0)
    }
  }

  fun sha256Hex(content: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(StandardCharsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun encryptBackup(plainJson: String, password: String): String {
    require(password.length >= 6) { "Password must be at least 6 characters" }
    val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
    val iv = ByteArray(GCM_IV_BYTES).also { rng.nextBytes(it) }
    val keyBytes = deriveKey(password.toCharArray(), salt, BACKUP_ITERATIONS)
    val ciphertext = try {
      val secretKey = SecretKeySpec(keyBytes, "AES")
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
    } finally {
      keyBytes.fill(0)
    }

    return JSONObject().apply {
      put("format", BACKUP_FORMAT)
      put("kdf", "PBKDF2WithHmacSHA256")
      put("iterations", BACKUP_ITERATIONS)
      put("cipher", "AES-256-GCM")
      put("salt", encode(salt))
      put("iv", encode(iv))
      put("sha256", sha256Hex(plainJson))
      put("payload", encode(ciphertext))
    }.toString(2)
  }

  fun decryptBackup(encryptedEnvelope: String, password: String): String {
    val root = JSONObject(encryptedEnvelope)
    val format = root.optString("format")
    require(format == BACKUP_FORMAT) { "Unsupported backup file format" }
    val kdf = root.optString("kdf", "PBKDF2WithHmacSHA256")
    require(kdf == "PBKDF2WithHmacSHA256") { "Unsupported key derivation algorithm" }
    val cipherName = root.optString("cipher", "AES-256-GCM")
    require(cipherName == "AES-256-GCM") { "Unsupported backup cipher" }
    val iterations = root.getInt("iterations")
    require(iterations in MIN_BACKUP_ITERATIONS..MAX_BACKUP_ITERATIONS) {
      "Invalid backup KDF iteration count"
    }
    val salt = decode(root.getString("salt"))
    require(salt.size == SALT_BYTES) { "Invalid backup salt length" }
    val iv = decode(root.getString("iv"))
    require(iv.size == GCM_IV_BYTES) { "Invalid backup IV length" }
    val ciphertext = decode(root.getString("payload"))
    require(ciphertext.size >= GCM_TAG_BITS / 8) { "Invalid backup payload" }
    val expectedHash = root.optString("sha256", "")

    val keyBytes = deriveKey(password.toCharArray(), salt, iterations)
    val plainBytes = try {
      val secretKey = SecretKeySpec(keyBytes, "AES")
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.doFinal(ciphertext)
    } finally {
      keyBytes.fill(0)
    }
    val plainJson = String(plainBytes, StandardCharsets.UTF_8)

    if (expectedHash.isNotEmpty()) {
      val actualHash = sha256Hex(plainJson)
      require(
        MessageDigest.isEqual(
          expectedHash.toByteArray(StandardCharsets.UTF_8),
          actualHash.toByteArray(StandardCharsets.UTF_8),
        )
      ) {
        "Backup integrity checksum mismatch"
      }
    }
    return plainJson
  }

  fun isEncryptedEnvelope(raw: String): Boolean {
    return try {
      JSONObject(raw).optString("format") == BACKUP_FORMAT
    } catch (_: Exception) {
      false
    }
  }

  private fun deriveKey(secret: CharArray, salt: ByteArray, iterations: Int): ByteArray {
    val spec = PBEKeySpec(secret, salt, iterations, KEY_LEN_BITS)
    return try {
      SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
      secret.fill('\u0000')
    }
  }

  private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
  private fun decode(str: String): ByteArray = Base64.decode(str, Base64.NO_WRAP)
}
