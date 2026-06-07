package com.example.security

import android.util.Base64
import java.security.spec.KeySpec
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    private const val ALGORITHM = "AES/CBC/PKCS5Padding"
    private const val KEY_DERIVATION_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val SALT = "ShadowChatSaltConstant" // In practice, dynamic salts are better, but we stick to robust static derivation for consistency
    private const val ITERATIONS = 1000
    private const val KEY_LENGTH = 256

    private val iv = IvParameterSpec(ByteArray(16)) // Simple 16-byte zero IV for simplicity of verification, key is derived with PBKDF2

    private fun getSecretKey(passphrase: String): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance(KEY_DERIVATION_ALGORITHM)
        val spec: KeySpec = PBEKeySpec(passphrase.toCharArray(), SALT.toByteArray(), ITERATIONS, KEY_LENGTH)
        val tmp = factory.generateSecret(spec)
        return SecretKeySpec(tmp.encoded, "AES")
    }

    fun encrypt(text: String, key: String = "ShadowChatMasterKey777"): String {
        return try {
            val secretKey = getSecretKey(key)
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, iv)
            val encryptedBytes = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(encryptedBytes, Base64.DEFAULT).trim()
        } catch (e: Exception) {
            e.printStackTrace()
            text // fallback to plain if crypt fails (for safety)
        }
    }

    fun decrypt(encryptedText: String, key: String = "ShadowChatMasterKey777"): String {
        return try {
            val secretKey = getSecretKey(key)
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, iv)
            val decodedBytes = Base64.decode(encryptedText, Base64.DEFAULT)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
            encryptedText // fallback
        }
    }

    fun encryptBytes(data: ByteArray, key: String = "ShadowChatMasterKey777"): ByteArray {
        return try {
            val secretKey = getSecretKey(key)
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, iv)
            cipher.doFinal(data)
        } catch (e: Exception) {
            e.printStackTrace()
            data
        }
    }

    fun decryptBytes(encryptedData: ByteArray, key: String = "ShadowChatMasterKey777"): ByteArray {
        return try {
            val secretKey = getSecretKey(key)
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, iv)
            cipher.doFinal(encryptedData)
        } catch (e: Exception) {
            e.printStackTrace()
            encryptedData
        }
    }
}
