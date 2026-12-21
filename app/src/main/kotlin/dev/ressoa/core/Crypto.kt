package dev.ressoa.core

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Crypto {
    private val random = SecureRandom()
    private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun randomCode(chars: Int = 8): String {
        val builder = StringBuilder(chars)
        repeat(chars) { builder.append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        return builder.toString()
    }

    fun hmac(key: String, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    fun hmacHex(key: String, data: String): String = sha256Hex(hmac(key, data))

    fun sameValue(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    /** Codigo de 6 digitos que os dois aparelhos mostram na tela. */
    fun sas(hashA: String, hashB: String, secret: String): String {
        val pair = listOf(hashA, hashB).sorted().joinToString("|")
        val bytes = hmac(secret, pair)
        val number = ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
        return ((number.toLong() and 0xFFFFFFFFL) % 1_000_000L).toString().padStart(6, '0')
    }
}
