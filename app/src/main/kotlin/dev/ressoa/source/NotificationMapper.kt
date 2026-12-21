package dev.ressoa.source

import android.app.Notification
import android.content.Context
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import dev.ressoa.core.MirrorAction
import dev.ressoa.core.MirrorMessage
import dev.ressoa.core.MirrorNotification
import java.util.UUID

/**
 * Converte uma notificacao do sistema no que o tablet precisa ver.
 * Nao guarda o PendingIntent: ele fica no ActionRegistry.
 */
class NotificationMapper(private val context: Context) {

    fun map(sbn: StatusBarNotification, registry: ActionRegistry): MirrorNotification? {
        val notification = sbn.notification ?: return null
        if (sbn.packageName == context.packageName) return null

        val flags = notification.flags
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        if (flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return null
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return null

        when (notification.category) {
            Notification.CATEGORY_CALL,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            -> return null
        }

        val extras = notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (
            extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            )?.toString().orEmpty().trim()

        val style = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        }.getOrNull()
        val messages = style?.messages.orEmpty().takeLast(MAX_MESSAGES).map { message ->
            MirrorMessage(
                sender = message.sender?.toString().orEmpty(),
                text = message.text?.toString().orEmpty(),
                timestamp = message.timestamp,
            )
        }

        if (title.isEmpty() && text.isEmpty() && messages.isEmpty()) return null

        val actions = mutableListOf<MirrorAction>()
        val live = mutableListOf<LiveAction>()
        notification.actions.orEmpty().forEach { action ->
            val inputs = action.remoteInputs.orEmpty()
            val reply = inputs.firstOrNull { it.allowFreeFormInput } ?: return@forEach
            val intent = action.actionIntent ?: return@forEach
            val actionId = UUID.randomUUID().toString().take(8)
            val actionTitle = action.title?.toString()?.ifBlank { "Responder" } ?: "Responder"
            actions += MirrorAction(actionId = actionId, type = "reply", title = actionTitle, freeForm = true)
            live += LiveAction(
                actionId = actionId,
                intent = intent,
                remoteInputs = inputs.toList(),
                resultKey = reply.resultKey,
                semantic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) action.semanticAction else 0,
            )
        }

        if (live.isNotEmpty()) registry.put(sbn.key, live) else registry.remove(sbn.key)

        val label = appLabel(sbn.packageName)
        return MirrorNotification(
            notifKey = sbn.key,
            packageName = sbn.packageName,
            appLabel = label,
            title = title.ifEmpty { label },
            text = text,
            messages = messages,
            actions = actions,
            canDismiss = notification.deleteIntent != null,
            postedAt = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis(),
        )
    }

    fun appLabel(packageName: String): String = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

    private companion object {
        const val MAX_MESSAGES = 5
    }
}
