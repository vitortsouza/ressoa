package dev.ressoa.clipboard

import dev.ressoa.core.ClipboardSend
import dev.ressoa.core.decodeBody
import dev.ressoa.core.toBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardLogicTest {

    @Test
    fun `clipboard send ida e volta`() {
        val text = "ola mundo"
        val body = ClipboardSend(text = text, hash = ClipboardLogic.hash(text)).toBody()
        val decoded: ClipboardSend = body.decodeBody()
        assertEquals(text, decoded.text)
        assertEquals("text/plain", decoded.contentType)
        assertEquals(ClipboardLogic.hash(text), decoded.hash)
    }

    @Test
    fun `limite de 16 KB`() {
        assertFalse(ClipboardLogic.isTooLarge("a".repeat(16 * 1024)))
        assertTrue(ClipboardLogic.isTooLarge("a".repeat(16 * 1024 + 1)))
        assertTrue(ClipboardLogic.isTooLarge("é".repeat(8193)))
    }

    @Test
    fun `preview limpa espacos e corta`() {
        assertEquals("a b c", ClipboardLogic.preview("a\n\n b\t c"))
        assertEquals(10, ClipboardLogic.preview("x".repeat(50), 10).length)
    }

    @Test
    fun `dedupe ignora o mesmo hash`() {
        val dedupe = ClipboardDedupe()
        assertFalse(dedupe.matches("h1"))
        dedupe.mark("h1")
        assertTrue(dedupe.matches("h1"))
        assertFalse(dedupe.matches("h2"))
        dedupe.clear()
        assertFalse(dedupe.matches("h1"))
    }
}
