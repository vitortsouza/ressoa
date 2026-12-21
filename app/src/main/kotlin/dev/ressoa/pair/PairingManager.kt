package dev.ressoa.pair

import android.content.Context
import dev.ressoa.core.Connection
import dev.ressoa.core.Crypto
import dev.ressoa.core.Discovery
import dev.ressoa.core.DiscoveryResponder
import dev.ressoa.core.Frame
import dev.ressoa.core.Prefs
import dev.ressoa.core.RingLog
import dev.ressoa.core.Role
import dev.ressoa.core.SourceServer
import dev.ressoa.core.Tls
import dev.ressoa.core.TlsIdentity
import dev.ressoa.core.Types
import dev.ressoa.core.decodeBody
import dev.ressoa.core.toBody
import dev.ressoa.core.PairRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket

data class PairingState(
    val active: Boolean = false,
    val role: Role = Role.UNSET,
    val code: String = "",
    val expiresAt: Long = 0L,
    val sas: String = "",
    val waitingConfirm: Boolean = false,
    val tabletName: String = "",
    val done: Boolean = false,
    val error: String = "",
)

/**
 * Pareamento com um codigo curto e um codigo de 6 digitos para comparar nas duas telas.
 */
class PairingManager(
    private val context: Context,
    private val prefs: Prefs,
    private val identity: TlsIdentity,
    private val log: RingLog,
) {
    private val _state = MutableStateFlow(PairingState())
    val state: StateFlow<PairingState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server: SourceServer? = null
    private var responder: DiscoveryResponder? = null
    private var acceptSignal: CompletableDeferred<Boolean>? = null
    private var windowCode: String = ""
    private var attempts: Int = 0

    fun startSource(): PairingState {
        stopServing()
        acceptSignal = CompletableDeferred()
        attempts = 0
        val code = Crypto.randomCode(8)
        windowCode = code
        _state.value = PairingState(
            active = true,
            role = Role.SOURCE,
            code = code,
            expiresAt = System.currentTimeMillis() + WINDOW_MS,
        )
        responder = DiscoveryResponder({ prefs.deviceName }, prefs.deviceId, Prefs.PORT, { true }, context).also { it.start() }
        server = SourceServer(identity, null, true, log) { connection ->
            scope.launch { handleSourceConnection(connection) }
        }.also { it.start(Prefs.PORT) }
        scope.launch {
            delay(WINDOW_MS)
            if (_state.value.active) {
                stopServing()
                _state.value = PairingState(error = "O codigo expirou. Gere outro.")
            }
        }
        return _state.value
    }

    private suspend fun handleSourceConnection(connection: Connection) {
        try {
            val frame = connection.readFrame() ?: return
            if (frame.type != Types.PAIR_REQUEST) return
            val request = runCatching { frame.body.decodeBody<PairRequest>() }.getOrNull() ?: return
            if (attempts >= MAX_ATTEMPTS) {
                connection.send(Frame(type = Types.PAIR_REJECT))
                connection.close()
                return
            }
            attempts++
            val expected = Crypto.hmacHex(windowCode, "pair|${request.deviceId}|${connection.peerKeyHash}")
            if (!Crypto.sameValue(expected, request.proof)) {
                log.add("pareamento recusado: codigo errado")
                connection.send(Frame(type = Types.PAIR_REJECT))
                connection.close()
                return
            }
            val sas = Crypto.sas(identity.publicKeyHash, connection.peerKeyHash, windowCode)
            _state.update { it.copy(sas = sas, waitingConfirm = true, tabletName = request.name) }
            connection.send(Frame(type = Types.PAIR_CHALLENGE, body = buildJsonObject { put("sas", sas) }))
            val confirmed = withTimeoutOrNull(WINDOW_MS) { acceptSignal?.await() } ?: false
            if (!confirmed) {
                connection.close()
                return
            }
            prefs.savePair(request.deviceId, request.name, connection.peerKeyHash)
            log.add("pareado com ${request.name}")
            connection.send(
                Frame(
                    type = Types.PAIR_ACCEPT,
                    body = buildJsonObject {
                        put("deviceId", prefs.deviceId)
                        put("name", prefs.deviceName)
                        put("keyHash", identity.publicKeyHash)
                    },
                ),
            )
            _state.update { it.copy(done = true, active = false, waitingConfirm = false) }
            stopServing()
            connection.close()
        } catch (e: Exception) {
            log.add("pareamento falhou: ${e.message}")
            connection.close()
        }
    }

    fun confirmSource() {
        acceptSignal?.complete(true)
    }

    fun cancel() {
        stopServing()
        acceptSignal = null
        if (!_state.value.done) _state.value = PairingState()
    }

    private fun stopServing() {
        server?.stop()
        server = null
        responder?.stop()
        responder = null
    }

    /**
     * Lado do tablet. Retorna "" quando deu certo, ou a mensagem de erro.
     */
    suspend fun pairAsTarget(code: String): String {
        val clean = code.trim().uppercase()
        _state.value = PairingState(active = true, role = Role.TARGET, code = clean)
        if (clean.length != 8) return fail("O codigo tem 8 caracteres.")
        val found = withContext(Dispatchers.IO) { Discovery.find(3000) }
            ?: return fail("Nao achei o celular na rede. Confira se os dois estao no mesmo Wi-Fi.")
        return withContext(Dispatchers.IO) {
            var socket: SSLSocket? = null
            try {
                val raw = Socket()
                raw.connect(InetSocketAddress(found.ip, found.port), 5000)
                val context = Tls.clientContext(identity, null, true)
                socket = context.socketFactory.createSocket(raw, found.ip, found.port, true) as SSLSocket
                Tls.configure(socket)
                socket.soTimeout = WINDOW_TIMEOUT_MS
                socket.startHandshake()
                val connection = Connection(socket)
                val peerHash = connection.peerKeyHash
                val proof = Crypto.hmacHex(clean, "pair|${prefs.deviceId}|${identity.publicKeyHash}")
                connection.send(
                    Frame(
                        type = Types.PAIR_REQUEST,
                        body = PairRequest(prefs.deviceId, prefs.deviceName, proof).toBody(),
                    ),
                )
                val challenge = connection.readFrame() ?: return@withContext fail("O celular nao respondeu.")
                if (challenge.type != Types.PAIR_CHALLENGE) {
                    connection.close()
                    return@withContext fail("O celular recusou o codigo.")
                }
                val remoteSas = challenge.body["sas"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val sas = Crypto.sas(peerHash, identity.publicKeyHash, clean)
                if (remoteSas != sas) {
                    connection.close()
                    return@withContext fail("Os codigos nao batem. Pode haver outro aparelho na rede.")
                }
                _state.update { it.copy(sas = sas) }
                val accepted = connection.readFrame() ?: return@withContext fail("O pareamento nao foi confirmado no celular.")
                if (accepted.type != Types.PAIR_ACCEPT) {
                    connection.close()
                    return@withContext fail("O celular nao confirmou o pareamento.")
                }
                val deviceId = accepted.body["deviceId"]?.jsonPrimitive?.contentOrNull
                    ?: return@withContext fail("Resposta invalida do celular.")
                val name = accepted.body["name"]?.jsonPrimitive?.contentOrNull ?: "Celular"
                prefs.savePair(deviceId, name, peerHash)
                log.add("pareado com $name")
                _state.value = PairingState(done = true)
                ""
            } catch (e: Exception) {
                fail("Falhou: ${e.message ?: "sem conexao"}")
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    private fun fail(message: String): String {
        _state.update { it.copy(active = false, waitingConfirm = false, error = message) }
        return message
    }

    companion object {
        private const val WINDOW_MS = 120_000L
        private const val WINDOW_TIMEOUT_MS = 130_000
        private const val MAX_ATTEMPTS = 5
    }
}
