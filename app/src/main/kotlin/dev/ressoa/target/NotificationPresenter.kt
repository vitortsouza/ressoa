package dev.ressoa.target

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import dev.ressoa.Channels
import dev.ressoa.R
import dev.ressoa.core.MirrorNotification
import dev.ressoa.core.Prefs
import java.util.UUID

/**
 * Desenha a notificacao espelhada no tablet, com a acao de responder.
 */
class NotificationPresenter(private val context: Context, private val prefs: Prefs) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun show(notification: MirrorNotification, status: String? = null) {
        runCatching { manager.notify(idFor(notification.notifKey), build(notification, status)) }
    }

    fun cancel(notifKey: String) {
        runCatching { manager.cancel(idFor(notifKey)) }
    }

    fun idFor(notifKey: String): Int = notifKey.hashCode() and 0x7FFFFFFF

    private fun build(notification: MirrorNotification, status: String?): Notification {
        val from = prefs.pairedName.ifBlank { "celular" }
        val person = Person.Builder().setName(from).setImportant(true).build()
        val builder = NotificationCompat.Builder(context, Channels.MIRROR)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(notification.title.ifBlank { notification.appLabel })
            .setContentText(status ?: notification.text)
            .setSubText("${notification.appLabel} · de $from")
            .setWhen(if (notification.postedAt > 0) notification.postedAt else System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(status != null)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setGroup("ressoa")

        if (notification.messages.isNotEmpty()) {
            val style = NotificationCompat.MessagingStyle(person)
            notification.messages.forEach { message ->
                val sender = Person.Builder()
                    .setName(message.sender.ifBlank { notification.appLabel })
                    .build()
                style.addMessage(message.text, message.timestamp, sender)
            }
            builder.setStyle(style)
        }

        val reply = notification.actions.firstOrNull { it.type == "reply" }
        if (reply != null) {
            val remoteInput = RemoteInput.Builder(KEY_REPLY)
                .setLabel("Responder")
                .build()
            val requestId = UUID.randomUUID().toString()
            val intent = Intent(context, ReplyReceiver::class.java).apply {
                putExtra(EXTRA_NOTIF_KEY, notification.notifKey)
                putExtra(EXTRA_ACTION_ID, reply.actionId)
                putExtra(EXTRA_REQUEST_ID, requestId)
                putExtra(EXTRA_NOTIF_ID, idFor(notification.notifKey))
            }
            val pending = PendingIntent.getBroadcast(
                context,
                idFor(notification.notifKey),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            val action = NotificationCompat.Action.Builder(0, "Responder", pending)
                .addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(false)
                .build()
            builder.addAction(action)
        }

        if (notification.canDismiss) {
            val delete = Intent(context, DismissReceiver::class.java).apply {
                putExtra(EXTRA_NOTIF_KEY, notification.notifKey)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                idFor(notification.notifKey) + 1,
                delete,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setDeleteIntent(pending)
        }

        return builder.build()
    }

    companion object {
        const val KEY_REPLY = "ressoa_reply"
        const val EXTRA_NOTIF_KEY = "notif_key"
        const val EXTRA_ACTION_ID = "action_id"
        const val EXTRA_REQUEST_ID = "request_id"
        const val EXTRA_NOTIF_ID = "notif_id"
    }
}
