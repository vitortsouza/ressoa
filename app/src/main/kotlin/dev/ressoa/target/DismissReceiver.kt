package dev.ressoa.target

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.ressoa.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DismissReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val notifKey = intent.getStringExtra(NotificationPresenter.EXTRA_NOTIF_KEY) ?: return
        val notification = ServiceLocator.target.find(notifKey) ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ServiceLocator.target.dismiss(notification)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
