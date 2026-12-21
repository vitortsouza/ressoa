package dev.ressoa.source

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.ressoa.ServiceLocator

class MirrorNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        ServiceLocator.source.onListenerChanged(true)
    }

    override fun onListenerDisconnected() {
        instance = null
        ServiceLocator.source.onListenerChanged(false)
        runCatching {
            requestRebind(ComponentName(this, MirrorNotificationListener::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        ServiceLocator.source.onPosted(notification)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        val notification = sbn ?: return
        ServiceLocator.source.onRemoved(notification, reason)
    }

    companion object {
        @Volatile
        var instance: MirrorNotificationListener? = null
            private set
    }
}
