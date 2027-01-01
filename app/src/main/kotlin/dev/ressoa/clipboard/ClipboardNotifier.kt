package dev.ressoa.clipboard

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import dev.ressoa.Channels
import dev.ressoa.Ids
import dev.ressoa.R
import dev.ressoa.ui.MainActivity

/** Notificacao "Texto recebido", com previa curta e acao Copiar. */
class ClipboardNotifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun show(from: String, preview: String) {
        runCatching { manager.notify(Ids.CLIPBOARD, build(from, preview)) }
    }

    fun cancel() {
        runCatching { manager.cancel(Ids.CLIPBOARD) }
    }

    private fun build(from: String, preview: String) = NotificationCompat.Builder(context, Channels.CLIPBOARD)
        .setSmallIcon(R.drawable.ic_tile)
        .setContentTitle(context.getString(R.string.clipboard_received))
        .setContentText(preview)
        .setSubText(context.getString(R.string.clipboard_from, from))
        .setAutoCancel(true)
        .setOnlyAlertOnce(false)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setContentIntent(openIntent())
        .addAction(0, context.getString(R.string.clipboard_copy), copyIntent())
        .build()

    private fun openIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun copyIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        1,
        Intent(context, ClipboardCopyReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
