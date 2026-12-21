package dev.ressoa.core

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * Le e escreve quadros: 4 bytes com o tamanho (big-endian) + JSON em UTF-8.
 */
object FrameCodec {
    const val MAX_FRAME = 512 * 1024

    fun write(output: OutputStream, frame: Frame) {
        val bytes = Wire.json.encodeToString(Frame.serializer(), frame).toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_FRAME) { "quadro grande demais: ${bytes.size}" }
        val header = ByteBuffer.allocate(4).putInt(bytes.size).array()
        output.write(header)
        output.write(bytes)
        output.flush()
    }

    fun read(input: InputStream): Frame? {
        val data = DataInputStream(input)
        val length = try {
            data.readInt()
        } catch (e: EOFException) {
            return null
        }
        if (length <= 0 || length > MAX_FRAME) return null
        val buffer = ByteArray(length)
        try {
            data.readFully(buffer)
        } catch (e: EOFException) {
            return null
        }
        val text = String(buffer, Charsets.UTF_8)
        return runCatching { Wire.json.decodeFromString(Frame.serializer(), text) }.getOrNull()
    }
}
