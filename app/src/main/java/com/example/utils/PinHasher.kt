package com.example.utils

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Penyimpanan PIN lokal aman berbasis salted SHA-256 dengan constant-time verification.
 * Tidak menyimpan PIN teks biasa.
 */
object PinHasher {
    private const val SALT_BYTES = 16
    private const val ITERATIONS = 10_000

    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val saltHex = salt.toHex()
        val hashHex = computeHash(pin, saltHex)
        return hashHex to saltHex
    }

    fun verifyPin(pin: String, expectedHash: String, saltHex: String): Boolean {
        if (expectedHash.isBlank() || saltHex.isBlank()) return false
        val actualHash = computeHash(pin, saltHex)
        return constantTimeEquals(actualHash, expectedHash)
    }

    private fun computeHash(pin: String, saltHex: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var digest = "$saltHex:$pin".toByteArray(Charsets.UTF_8)
        repeat(ITERATIONS) {
            md.reset()
            digest = md.digest(digest)
        }
        return digest.toHex()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
