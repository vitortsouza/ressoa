package dev.ressoa.source

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.service.notification.StatusBarNotification
import dev.ressoa.core.ActionResult
import dev.ressoa.core.AppEntry
import dev.ressoa.core.ChannelHub
import dev.ressoa.core.DismissNotify
import dev.ressoa.core.Frame
import dev.ressoa.core.MirrorNotification
import dev.ressoa.core.Prefs
import dev.ressoa.core.RemoveNotify
import dev.ressoa.core.ReplyInvoke
import dev.ressoa.core.RingLog
import dev.ressoa.core.Snapshot
import dev.ressoa.core.Types
import dev.ressoa.core.decodeBody
import dev.ressoa.core.toBody
import java.util.concurrent.ConcurrentHashMap

/**
 * Motor de origem: le notificacoes, manda para o tablet e executa as respostas.
 */
class SourceController(
    private val context: Context,
    private val prefs: Prefs,
    private val hub: ChannelHub,
    private val log: RingLog,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registry = ActionRegistry()
    private val mapper = NotificationMapper(context)
    private val executor = ReplyExecutor(context, log)
    private val seenApps = ConcurrentHashMap<String, String>()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    val listenerActive = MutableStateFlow(false)
    val sentCount = MutableStateFlow(0)
    val replyCount = MutableStateFlow(0)

    fun onListenerChanged(active: Boolean) {
        listenerActive.value = active
        if (active) {
            registry.clear()
            log.add("acesso a notificacoes ativo")
        } else {
            registry.clear()
            log.add("acesso a notificacoes caiu")
        }
    }

    fun onPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == context.packageName) return
        seenApps[sbn.packageName] = mapper.appLabel(sbn.packageName)
        refreshApps()
        if (prefs.paused || !prefs.isPaired()) return
        if (prefs.blockedApps.contains(sbn.packageName)) return
        scope.launch {
            val mapped = mapper.map(sbn, registry) ?: return@launch
            val sent = hub.send(Frame(type = Types.POST, body = mapped.toBody()))
            if (sent) {
                sentCount.update { it + 1 }
            } else {
                log.add("sem canal: notificacao descartada")
            }
        }
    }

    fun onRemoved(sbn: StatusBarNotification, reason: Int) {
        registry.remove(sbn.key)
        if (prefs.paused || !prefs.isPaired()) return
        scope.launch {
            hub.send(
                Frame(
                    type = Types.REMOVE,
                    body = RemoveNotify(sbn.key, reasonName(reason), "local").toBody(),
                ),
            )
        }
    }

    suspend fun handleFrame(frame: Frame) {
        when (frame.type) {
            Types.REPLY -> {
                val body = runCatching { frame.body.decodeBody<ReplyInvoke>() }.getOrNull() ?: return
                val action = registry.find(body.notifKey, body.actionId)
                val status = if (action == null) "not_found" else executor.reply(action, body.text)
                if (status == "delivered") replyCount.update { it + 1 }
                log.add("resposta: $status")
                hub.send(
                    Frame(
                        type = Types.RESULT,
                        body = ActionResult(body.requestId, status, body.notifKey).toBody(),
                    ),
                )
            }

            Types.DISMISS -> {
                val body = runCatching { frame.body.decodeBody<DismissNotify>() }.getOrNull() ?: return
                runCatching { MirrorNotificationListener.instance?.cancelNotification(body.notifKey) }
                registry.remove(body.notifKey)
                hub.send(
                    Frame(
                        type = Types.RESULT,
                        body = ActionResult(body.requestId, "delivered", body.notifKey).toBody(),
                    ),
                )
            }

            Types.SYNC_REQUEST -> {
                hub.send(Frame(type = Types.SYNC_SNAPSHOT, body = Snapshot(snapshot()).toBody()))
            }

            Types.PING -> hub.send(Frame(type = Types.PONG))
        }
    }

    fun snapshot(): List<MirrorNotification> = runCatching {
        MirrorNotificationListener.instance?.activeNotifications.orEmpty()
            .mapNotNull { mapper.map(it, registry) }
            .filter { !prefs.blockedApps.contains(it.packageName) }
    }.getOrDefault(emptyList())

    fun setBlocked(packageName: String, blocked: Boolean) {
        prefs.blockedApps = if (blocked) prefs.blockedApps + packageName else prefs.blockedApps - packageName
        refreshApps()
    }

    fun refreshApps() {
        _apps.value = seenApps.entries
            .sortedBy { it.value.lowercase() }
            .map { AppEntry(it.key, it.value, prefs.blockedApps.contains(it.key)) }
    }

    private fun reasonName(reason: Int): String = when (reason) {
        REASON_CLICK -> "click"
        REASON_CANCEL -> "user_cancel"
        REASON_APP_CANCEL -> "app_cancel"
        REASON_CANCEL_ALL -> "user_cancel"
        REASON_APP_CANCEL_ALL -> "app_cancel"
        REASON_GROUP_SUMMARY_CANCELED -> "group_summary_canceled"
        REASON_LISTENER_CANCEL -> "app_cancel"
        else -> "unknown"
    }

    private companion object {
        const val REASON_CLICK = 1
        const val REASON_CANCEL = 2
        const val REASON_APP_CANCEL = 3
        const val REASON_CANCEL_ALL = 4
        const val REASON_APP_CANCEL_ALL = 8
        const val REASON_GROUP_SUMMARY_CANCELED = 5
        const val REASON_LISTENER_CANCEL = 10
    }
}
