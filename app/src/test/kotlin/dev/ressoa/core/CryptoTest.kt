package dev.ressoa.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoTest {

    @Test
    fun `sas e igual nos dois aparelhos, em qualquer ordem`() {
        val phone = "aa11bb22"
        val tablet = "cc33dd44"
        val one = Crypto.sas(phone, tablet, "ABC23456")
        val two = Crypto.sas(tablet, phone, "ABC23456")
        assertEquals(one, two)
        assertEquals(6, one.length)
        assertTrue(one.all { it.isDigit() })
    }

    @Test
    fun `sas muda quando o segredo muda`() {
        assertFalse(Crypto.sas("aa", "bb", "SEGREDO1") == Crypto.sas("aa", "bb", "SEGREDO2"))
    }

    @Test
    fun `hmac do pedido de pareamento confere`() {
        val code = "K7M4PQ2X"
        val deviceId = "dev_tablet"
        val hash = "9f2c"
        val expected = Crypto.hmacHex(code, "pair|$deviceId|$hash")
        assertTrue(Crypto.sameValue(expected, Crypto.hmacHex(code, "pair|$deviceId|$hash")))
        assertFalse(Crypto.sameValue(expected, Crypto.hmacHex("OUTROCOD", "pair|$deviceId|$hash")))
    }

    @Test
    fun `codigo gerado usa o alfabeto sem letras ambiguas`() {
        repeat(50) {
            val code = Crypto.randomCode(8)
            assertEquals(8, code.length)
            assertTrue(code.all { it in "23456789ABCDEFGHJKLMNPQRSTUVWXYZ" })
        }
    }
}
