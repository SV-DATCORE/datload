package com.svdatcore.datload.shared.util

import java.security.SecureRandom
import kotlin.random.asKotlinRandom

object ApiKeyUtil {
    fun isValidKey(key: String): Boolean {
        return key.isNotBlank()
    }

    const val DEFAULT_KEY_LENGTH = 24
    private const val CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    fun generateKey(length: Int = DEFAULT_KEY_LENGTH): String {
        val random = SecureRandom().asKotlinRandom()
        return (1..length)
            .map { CHARS.random(random) }
            .joinToString("")
    }
}
