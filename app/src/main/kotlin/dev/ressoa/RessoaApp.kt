package dev.ressoa

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

class RessoaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
        Security.addProvider(BouncyCastleProvider())
        ServiceLocator.init(this)
        dev.ressoa.core.Discovery.init(this)
        createChannels()
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        val mirror = NotificationChannel(
            Channels.MIRROR,
            getString(R.string.channel_mirror),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = getString(R.string.channel_mirror_desc)
        }
        val service = NotificationChannel(
            Channels.SERVICE,
            getString(R.string.channel_service),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_service_desc)
            setShowBadge(false)
        }
        val clipboard = NotificationChannel(
            Channels.CLIPBOARD,
            getString(R.string.channel_clipboard),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = getString(R.string.channel_clipboard_desc)
        }
        manager.createNotificationChannels(listOf(mirror, service, clipboard))
    }
}

object Channels {
    const val MIRROR = "mirror"
    const val SERVICE = "service"
    const val CLIPBOARD = "clipboard"
}

object Ids {
    const val SERVICE_SOURCE = 1001
    const val SERVICE_TARGET = 1002
    const val CLIPBOARD = 2001
}
