package com.bastion.kiosk.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2WithHmacSHA256 hashing for the admin PIN (data-model.md AdminCredential.pinHash, pinSalt). */
object PinHasher {
    const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    data class Hashed(val hash: String, val salt: String)

    fun hash(pin: String, salt: ByteArray = newSalt()): Hashed {
        val key = derive(pin, salt)
        return Hashed(b64(key), b64(salt))
    }

    fun verify(pin: String, hashed: Hashed): Boolean {
        val salt = Base64.getDecoder().decode(hashed.salt)
        val expected = Base64.getDecoder().decode(hashed.hash)
        return MessageDigest.isEqual(derive(pin, salt), expected)
    }

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
}
