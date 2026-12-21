package dev.ressoa.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.cert.X509Certificate
import javax.net.ssl.SSLSocket

/**
 * Canal aberto com o outro aparelho. Le e escreve quadros no mesmo socket TLS.
 */
class Connection(private val socket: SSLSocket) {
    val peerKeyHash: String = runCatching {
        val peer = socket.session.peerCertificates.firstOrNull() as? X509Certificate
        peer?.let { Crypto.sha256Hex(it.publicKey.encoded) } ?: ""
    }.getOrDefault("")

    private val writeLock = Mutex()

    suspend fun send(frame: Frame): Boolean = withContext(Dispatchers.IO) {
        try {
            writeLock.withLock { FrameCodec.write(socket.outputStream, frame) }
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun readFrame(): Frame? = withContext(Dispatchers.IO) {
        runCatching { FrameCodec.read(socket.inputStream) }.getOrNull()
    }

    fun frames(): Flow<Frame> = flow {
        while (true) {
            val frame = runCatching { FrameCodec.read(socket.inputStream) }.getOrNull() ?: break
            emit(frame)
        }
    }.flowOn(Dispatchers.IO)

    fun close() {
        runCatching { socket.close() }
    }
}
