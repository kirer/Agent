package com.github.kirer.agent.memory

import com.github.kirer.agent.data.settings.SecretCipher

object MemoryCrypto {
    private const val PREFIX = "enc:"

    fun encrypt(plain: String): String = PREFIX + SecretCipher.encrypt(plain)

    fun decrypt(value: String): String {
        if (!value.startsWith(PREFIX)) return value
        val decrypted = SecretCipher.decrypt(value.removePrefix(PREFIX))
        return decrypted.ifEmpty { "[无法解密]" }
    }
}
