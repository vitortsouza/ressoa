package dev.ressoa.core

import java.net.InetSocketAddress
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/**
 * Escuta no celular. Aceita um tablet por vez. O TLS exige certificado dos dois lados.
 */
class SourceServer(
    private val identity: TlsIdentity,
    private val pinnedHash: String?,
    private val allowAny: Boolean,
    private val log: RingLog,
    private val onClient: (Connection) -> Unit,
) {
    private var socket: SSLServerSocket? = null
    private var worker: Thread? = null

    @Volatile
    private var running = false

    fun start(port: Int) {
        if (worker != null) return
        running = true
        worker = thread(name = "ressoa-server") {
            var server: SSLServerSocket? = null
            try {
                val context = Tls.serverContext(identity, pinnedHash, allowAny)
                server = context.serverSocketFactory.createServerSocket() as SSLServerSocket
                server.reuseAddress = true
                server.needClientAuth = true
                server.bind(InetSocketAddress(port))
                socket = server
                log.add("escutando na porta $port")
                while (running) {
                    val client = try {
                        server.accept() as SSLSocket
                    } catch (e: Exception) {
                        break
                    }
                    thread(name = "ressoa-client") {
                        try {
                            Tls.configure(client)
                            client.startHandshake()
                            val connection = Connection(client)
                            onClient(connection)
                        } catch (e: Exception) {
                            log.add("conexao recusada")
                            runCatching { client.close() }
                        }
                    }
                }
            } catch (e: Exception) {
                log.add("nao consegui escutar na porta $port: ${e.message}")
            }
        }
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        socket = null
        worker = null
    }
}

object TargetClient {
    fun connect(identity: TlsIdentity, pinnedHash: String, host: String, port: Int, timeoutMs: Int = 4000): Connection {
        val raw = java.net.Socket()
        raw.tcpNoDelay = true
        raw.connect(InetSocketAddress(host, port), timeoutMs)
        val context = Tls.clientContext(identity, pinnedHash, false)
        val socket = context.socketFactory.createSocket(raw, host, port, true) as SSLSocket
        Tls.configure(socket)
        socket.soTimeout = 0
        socket.startHandshake()
        return Connection(socket)
    }
}
