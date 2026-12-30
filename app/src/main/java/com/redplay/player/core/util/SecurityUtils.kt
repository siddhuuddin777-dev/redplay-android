package com.redplay.player.core.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Salted SHA-256 PIN hashing with constant-time comparison for the Privacy Folder. */
object SecurityUtils {
    private const val SALT_BYTES = 16

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val digest = computeDigest(salt, pin)
        val encoder = Base64.getEncoder().withoutPadding()
        return "${encoder.encodeToString(salt)}:${encoder.encodeToString(digest)}"
    }

    fun verifyPin(pin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        val parts = storedHash.split(':')
        if (parts.size != 2) return false
        return runCatching {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(parts[0])
            val expected = decoder.decode(parts[1])
            val actual = computeDigest(salt, pin)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    private fun computeDigest(salt: ByteArray, pin: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(pin.toByteArray(Charsets.UTF_8))
        return md.digest()
    }
}
