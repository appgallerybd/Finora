package com.example.util

import java.security.MessageDigest

object SecurityUtils {
    fun hashPin(pin: String): String {
        val salt = "finora_local_lock_v1"
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, expectedHash: String): Boolean {
        if (expectedHash.isBlank()) return false
        return hashPin(pin) == expectedHash
    }
}
