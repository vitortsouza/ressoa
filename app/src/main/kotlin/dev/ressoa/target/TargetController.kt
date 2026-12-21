package dev.ressoa.target

import android.content.Context
import dev.ressoa.core.ActionResult
import dev.ressoa.core.ChannelHub
import dev.ressoa.core.DismissNotify
import dev.ressoa.core.Frame
import dev.ressoa.core.MirrorNotification
import dev.ressoa.core.Prefs
import dev.ressoa.core.ReplyInvoke
import dev.ressoa.core.RingLog
import dev.ressoa.core.Snapshot
import dev.ressoa.core.Types
import dev.ressoa.core.decodeBody
import dev.ressoa.core.stringBody
import dev.ressoa.core.toBody
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Motor de destino: mostra, responde e sincroniza o que o celular mandou.
 */
class TargetController(
    context: Context,
    private val prefs: Prefs,
    private val hub: ChannelHub,
    private val log: RingLog,
) {
    private val presenter = NotificationPresenter(context, prefs)
    private val pending = ConcurrentHashMap<String, MirrorNotification>()

    private val _shown = MutableStateFlow<List<MirrorNotification>>(emptyList())
    val shown: StateFlow<List<MirrorNotification>> = _shown.asStateFlow()

    val receivedCount = MutableStateFlow(0)

    suspend fun handleFrame(frame: Frame) {
        when (frame.type) {
            Types.HELLO -> {
                log.add("conectado ao celular")
                hub.send(Frame(type = Types.SYNC_REQUEST))
            }

            Types.POST -> {
                val notification = runCatching { frame.body.decodeBody<MirrorNotification>() }.getOrNull() ?: return
                presenter.show(notification)
                _shown.update { current ->
                    (current.filterNot { it.notifKey == notification.notifKey } + notification).takeLast(MAX_SHOWN)
                }
                receivedCount.update { it + 1 }
            }

            Types.REMOVE -> {
                val key = frame.stringBody("notifKey") ?: return
                presenter.cancel(key)
                _shown.update { current -> current.filterNot { it.notifKey == key } }
            }

            Types.RESULT -> {
                val result = runCatching { frame.body.decodeBody<ActionResult>() }.getOrNull() ?: return
                val notification = pending.remove(result.requestId) ?: return
                presenter.show(notification, statusLabel(result.status))
            }

            Types.SYNC_SNAPSHOT -> {
                val snapshot = runCatching { frame.body.decodeBody<Snapshot>() }.getOrNull() ?: return
                applySnapshot(snapshot.notifications)
            }

            Types.PING -> hub.send(Frame(type = Types.PONG))
        }
    }

    suspend fun sendReply(notification: MirrorNotification, actionId: String?, text: String, requestId: String) {
        pending[requestId] = notification
        val sent = hub.send(
            Frame(
                type = Types.REPLY,
                body = ReplyInvoke(requestId, notification.notifKey, actionId, text).toBody(),
            ),
        )
        presenter.show(notification, if (sent) "Enviando…" else "Sem conexao com o celular")
        if (!sent) pending.remove(requestId)
    }

    suspend fun dismiss(notification: MirrorNotification) {
        hub.send(
            Frame(
                type = Types.DISMISS,
                body = DismissNotify(UUID.randomUUID().toString(), notification.notifKey).toBody(),
            ),
        )
        presenter.cancel(notification.notifKey)
        _shown.update { current -> current.filterNot { it.notifKey == notification.notifKey } }
    }

    fun find(notifKey: String): MirrorNotification? = _shown.value.firstOrNull { it.notifKey == notifKey }

    fun clearAll() {
        _shown.value.forEach { presenter.cancel(it.notifKey) }
        _shown.value = emptyList()
    }

    private fun applySnapshot(notifications: List<MirrorNotification>) {
        val keys = notifications.map { it.notifKey }.toSet()
        _shown.value.filterNot { it.notifKey in keys }.forEach { presenter.cancel(it.notifKey) }
        notifications.forEach { presenter.show(it) }
        _shown.value = notifications.takeLast(MAX_SHOWN)
    }

    private fun statusLabel(status: String): String = when (status) {
        "delivered" -> "Enviada"
        "expired" -> "Nao deu: a notificacao expirou. Responda pelo celular."
        "not_found" -> "Nao deu: a notificacao mudou. Responda pelo celular."
        "error" -> "Nao deu. Tente de novo."
        else -> "Enviada"
    }

    private companion object {
        const val MAX_SHOWN = 20
    }
}
