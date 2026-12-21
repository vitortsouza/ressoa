package dev.ressoa.target

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.ressoa.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val text = results.getCharSequence(NotificationPresenter.KEY_REPLY)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return

        val notifKey = intent.getStringExtra(NotificationPresenter.EXTRA_NOTIF_KEY) ?: return
        val actionId = intent.getStringExtra(NotificationPresenter.EXTRA_ACTION_ID)
        val requestId = intent.getStringExtra(NotificationPresenter.EXTRA_REQUEST_ID) ?: return

        val notification = ServiceLocator.target.find(notifKey) ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ServiceLocator.target.sendReply(notification, actionId, text, requestId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
