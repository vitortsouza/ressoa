package dev.ressoa.core

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class FrameCodecTest {

    @Test
    fun `ida e volta de um quadro`() {
        val frame = Frame(type = Types.POST, body = buildJsonObject { put("notifKey", "abc") })
        val output = ByteArrayOutputStream()
        FrameCodec.write(output, frame)
        val read = FrameCodec.read(ByteArrayInputStream(output.toByteArray()))
        assertNotNull(read)
        assertEquals(Types.POST, read!!.type)
        assertEquals(frame.msgId, read.msgId)
        assertEquals("abc", read.stringBody("notifKey"))
    }

    @Test
    fun `dois quadros no mesmo fluxo sao lidos em ordem`() {
        val output = ByteArrayOutputStream()
        FrameCodec.write(output, Frame(type = Types.PING))
        FrameCodec.write(output, Frame(type = Types.PONG))
        val input = ByteArrayInputStream(output.toByteArray())
        assertEquals(Types.PING, FrameCodec.read(input)?.type)
        assertEquals(Types.PONG, FrameCodec.read(input)?.type)
        assertNull(FrameCodec.read(input))
    }

    @Test
    fun `fluxo vazio devolve null`() {
        assertNull(FrameCodec.read(ByteArrayInputStream(ByteArray(0))))
    }

    @Test
    fun `quadro cortado devolve null`() {
        val output = ByteArrayOutputStream()
        FrameCodec.write(output, Frame(type = Types.HELLO))
        val bytes = output.toByteArray()
        val cut = bytes.copyOf(bytes.size - 5)
        assertNull(FrameCodec.read(ByteArrayInputStream(cut)))
    }

    @Test
    fun `json de corpo desconhecido e ignorado`() {
        val frame = Frame(
            type = Types.POST,
            body = buildJsonObject {
                put("notifKey", "k")
                put("campoNovo", "x")
            },
        )
        val output = ByteArrayOutputStream()
        FrameCodec.write(output, frame)
        val read = FrameCodec.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals("k", read?.stringBody("notifKey"))
    }
}
