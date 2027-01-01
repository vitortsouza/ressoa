package dev.ressoa.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import dev.ressoa.core.ChannelHub
import dev.ressoa.core.ClipboardAck
import dev.ressoa.core.ClipboardSend
import dev.ressoa.core.Frame
import dev.ressoa.core.Prefs
import dev.ressoa.core.RingLog
import dev.ressoa.core.Role
import dev.ressoa.core.Types
import dev.ressoa.core.decodeBody
import dev.ressoa.core.toBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Compartilhamento de texto do clipboard entre os dois aparelhos.
 * Envio manual (precisa de foco); recebimento automatico com notificacao.
 */
class ClipboardController(
    context: Context,
    private val prefs: Prefs,
    private val hub: ChannelHub,
    private val log: RingLog,
) {
    private val clipboard = context.getSystemService(ClipboardManager::class.java)
    private val notifier = ClipboardNotifier(context)
    private val dedupe = ClipboardDedupe()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var lastReceivedText: String? = null

    private val _sentCount = MutableStateFlow(0)
    val sentCount: StateFlow<Int> = _sentCount.asStateFlow()

    private val _receivedCount = MutableStateFlow(0)
    val receivedCount: StateFlow<Int> = _receivedCount.asStateFlow()

    /** Trata quadros de clipboard. Devolve true se o quadro era de clipboard. */
    suspend fun handleFrame(frame: Frame): Boolean {
        if (frame.type == Types.CLIPBOARD_ACK) {
            val ack = runCatching { frame.body.decodeBody<ClipboardAck>() }.getOrNull()
            log.add("clipboard: confirmado ${ack?.status.orEmpty()}".trim())
            return true
        }
        if (frame.type != Types.CLIPBOARD_SEND) return false
        val body = runCatching { frame.body.decodeBody<ClipboardSend>() }.getOrNull() ?: return true
        receive(frame.msgId, body)
        return true
    }

    private suspend fun receive(frameMsgId: String, body: ClipboardSend) {
        if (!prefs.clipboardEnabled || prefs.paused) {
            ack(frameMsgId, "ignored")
            return
        }
        if (body.contentType != "text/plain" || body.text.isEmpty() || ClipboardLogic.isTooLarge(body.text)) {
            ack(frameMsgId, "too_large")
            return
        }
        val hash = ClipboardLogic.hash(body.text)
        if (dedupe.matches(hash)) {
            ack(frameMsgId, "ignored")
            return
        }
        dedupe.mark(hash)
        lastReceivedText = body.text
        if (prefs.clipboardAutoCopy) {
            setClipboard(body.text)
        }
        val from = prefs.pairedName.ifBlank {
            if (prefs.role == Role.TARGET) "celular" else "tablet"
        }
        notifier.show(from, ClipboardLogic.preview(body.text))
        _receivedCount.update { it + 1 }
        log.add("clipboard: recebido")
        ack(frameMsgId, "ok")
    }

    private suspend fun ack(frameMsgId: String, status: String) {
        hub.send(
            Frame(
                type = Types.CLIPBOARD_ACK,
                body = ClipboardAck(msgId = frameMsgId, status = status).toBody(),
            ),
        )
    }

    /** Le o clipboard local e envia. Chamar com o app em foco. */
    suspend fun sendCurrentClipboard(): SendStatus {
        if (!prefs.clipboardEnabled) return SendStatus.DISABLED
        if (prefs.paused) return SendStatus.PAUSED
        val text = readClipboard() ?: return SendStatus.EMPTY
        return sendText(text)
    }

    /** Envia um texto qualquer pelo canal. */
    suspend fun sendText(text: String): SendStatus {
        if (!prefs.clipboardEnabled) return SendStatus.DISABLED
        if (prefs.paused) return SendStatus.PAUSED
        if (text.isEmpty()) return SendStatus.EMPTY
        if (ClipboardLogic.isTooLarge(text)) return SendStatus.TOO_LARGE
        val hash = ClipboardLogic.hash(text)
        if (dedupe.matches(hash)) return SendStatus.IGNORED
        val sent = hub.send(
            Frame(
                type = Types.CLIPBOARD_SEND,
                body = ClipboardSend(text = text, hash = hash).toBody(),
            ),
        )
        if (!sent) return SendStatus.NO_CHANNEL
        dedupe.mark(hash)
        _sentCount.update { it + 1 }
        log.add("clipboard: enviado")
        return SendStatus.SENT
    }

    /** Chamado quando o clipboard muda com o app aberto (envio automatico opcional). */
    fun onLocalClipboardChanged() {
        if (!prefs.clipboardEnabled || !prefs.clipboardAutoSend || prefs.paused) return
        if (!hub.isConnected) return
        scope.launch {
            val status = sendCurrentClipboard()
            if (status == SendStatus.SENT) log.add("clipboard: enviado (automatico)")
        }
    }

    /** Acao "Copiar" da notificacao. Roda na thread principal. */
    fun copyLastReceived(): Boolean {
        val text = lastReceivedText ?: return false
        writeOnMain(text)
        notifier.cancel()
        return true
    }

    /** Limpa notificacao e estado em memoria (pausa ou desparear). */
    fun clear() {
        notifier.cancel()
        dedupe.clear()
        lastReceivedText = null
    }

    private suspend fun readClipboard(): String? = withContext(Dispatchers.Main) {
        runCatching {
            val clip = clipboard.primaryClip ?: return@runCatching null
            if (clip.itemCount == 0) return@runCatching null
            clip.getItemAt(0).coerceToText(null)?.toString()
        }.getOrNull()
    }

    private suspend fun setClipboard(text: String) = withContext(Dispatchers.Main) {
        writeOnMain(text)
    }

    private fun writeOnMain(text: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            write(text)
        } else {
            Handler(Looper.getMainLooper()).post { write(text) }
        }
    }

    private fun write(text: String) {
        runCatching {
            clipboard.setPrimaryClip(ClipData.newPlainText("Ressoa", text))
        }
    }
}
