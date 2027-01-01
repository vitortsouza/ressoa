package dev.ressoa.target

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import dev.ressoa.Ids
import dev.ressoa.R
import dev.ressoa.ServiceLocator
import dev.ressoa.core.Role
import dev.ressoa.ui.ServiceNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Servico em primeiro plano do tablet. Mantem o canal aberto com o celular.
 */
class TargetService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var collector: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground(getString(R.string.service_connecting))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = ServiceLocator.prefs
        if (prefs.paused || !prefs.isPaired() || prefs.role != Role.TARGET) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground(getString(R.string.service_connecting))
        ServiceLocator.hub.startTarget()

        if (collector == null) {
            collector = scope.launch {
                ServiceLocator.hub.frames.collect { frame ->
                    if (!ServiceLocator.clipboard.handleFrame(frame)) {
                        ServiceLocator.target.handleFrame(frame)
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun startAsForeground(title: String) {
        val notification = ServiceNotifications.build(this, title, getString(R.string.app_name))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                Ids.SERVICE_TARGET,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(Ids.SERVICE_TARGET, notification)
        }
    }

    override fun onDestroy() {
        collector?.cancel()
        collector = null
        ServiceLocator.hub.stop()
        scope.cancel()
        super.onDestroy()
    }
}
