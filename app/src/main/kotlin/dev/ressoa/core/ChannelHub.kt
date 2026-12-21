package dev.ressoa.core

import dev.ressoa.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

sealed interface ChannelState {
    data object Idle : ChannelState
    data object Listening : ChannelState
    data object Connecting : ChannelState
    data object Waiting : ChannelState
    data object Connected : ChannelState
    data object Paused : ChannelState
}

/**
 * Dono do canal. No celular escuta; no tablet procura e conecta.
 */
class ChannelHub(
    private val prefs: Prefs,
    private val identity: TlsIdentity,
    private val log: RingLog,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<ChannelState>(ChannelState.Idle)
    val state: StateFlow<ChannelState> = _state.asStateFlow()

    private val _frames = MutableSharedFlow<Frame>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val frames: SharedFlow<Frame> = _frames.asSharedFlow()

    private var server: SourceServer? = null
    private var clientJob: Job? = null
    private var connection: Connection? = null

    @Volatile
    var peerName: String = ""
        private set

    @Volatile
    var started: Boolean = false
        private set

    val isConnected: Boolean get() = connection != null

    fun startSource() {
        if (started) return
        started = true
        if (prefs.paused || !prefs.isPaired()) {
            _state.value = ChannelState.Paused
            return
        }
        val listener = SourceServer(identity, prefs.pairedHash, false, log) { connected ->
            scope.launch { attach(connected) }
        }
        server = listener
        _state.value = ChannelState.Listening
        listener.start(Prefs.PORT)
    }

    fun startTarget() {
        if (started) return
        started = true
        if (prefs.paused || !prefs.isPaired()) {
            _state.value = ChannelState.Paused
            return
        }
        clientJob = scope.launch { connectLoop() }
    }

    private suspend fun connectLoop() {
        var attempt = 0
        while (currentCoroutineContext().isActive && started) {
            _state.value = if (attempt == 0) ChannelState.Connecting else ChannelState.Waiting
            val address = resolve()
            if (address == null) {
                attempt++
                delay(backoff(attempt))
                continue
            }
            val connected = runCatching {
                TargetClient.connect(identity, prefs.pairedHash.orEmpty(), address.first, address.second)
            }.getOrNull()
            if (connected == null) {
                _state.value = ChannelState.Waiting
                attempt++
                delay(backoff(attempt))
                continue
            }
            attempt = 0
            attach(connected)
            if (!started) break
            delay(500)
        }
    }

    private suspend fun attach(connected: Connection) {
        connection?.close()
        connection = connected
        _state.value = ChannelState.Connected
        prefs.lastSeenAt = System.currentTimeMillis()
        log.add("canal aberto")
        send(Frame(type = Types.HELLO, body = hello()))
        try {
            connected.frames().collect { frame ->
                prefs.lastSeenAt = System.currentTimeMillis()
                when (frame.type) {
                    Types.PING -> send(Frame(type = Types.PONG))
                    Types.PONG -> Unit
                    else -> {
                        if (frame.type == Types.HELLO) {
                            peerName = frame.body["name"]?.jsonPrimitive?.contentOrNull ?: peerName
                        }
                        _frames.emit(frame)
                    }
                }
            }
        } catch (e: Exception) {
            log.add("canal caiu")
        } finally {
            if (connection === connected) connection = null
            connected.close()
            if (started) _state.value = ChannelState.Waiting
        }
    }

    suspend fun send(frame: Frame): Boolean {
        val current = connection ?: return false
        return current.send(frame)
    }

    fun stop() {
        started = false
        clientJob?.cancel()
        clientJob = null
        server?.stop()
        server = null
        connection?.close()
        connection = null
        _state.value = ChannelState.Idle
    }

    private suspend fun resolve(): Pair<String, Int>? = withContext(Dispatchers.IO) {
        val found = Discovery.find(1500)
        if (found != null) {
            prefs.lastIp = found.ip
            prefs.lastPort = found.port
            peerName = found.name
            return@withContext found.ip to found.port
        }
        val ip = prefs.lastIp
        if (ip != null) ip to prefs.lastPort else null
    }

    private fun backoff(attempt: Int): Long = (attempt * 1000L).coerceIn(1000L, 5000L)

    private fun hello() = Hello(
        deviceId = prefs.deviceId,
        name = prefs.deviceName,
        role = prefs.role.name.lowercase(),
        appVersion = BuildConfig.VERSION_NAME,
        paused = prefs.paused,
    ).toBody()
}
