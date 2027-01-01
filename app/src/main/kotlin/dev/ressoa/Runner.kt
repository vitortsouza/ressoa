package dev.ressoa

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dev.ressoa.core.Role
import dev.ressoa.source.SourceService
import dev.ressoa.target.TargetService

/**
 * Liga e desliga o espelhamento conforme o papel e o estado de pausa.
 */
object Runner {

    fun start(context: Context) {
        val prefs = ServiceLocator.prefs
        if (!prefs.isPaired() || prefs.paused) return
        val service = when (prefs.role) {
            Role.SOURCE -> SourceService::class.java
            Role.TARGET -> TargetService::class.java
            Role.UNSET -> return
        }
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, service))
        }
    }

    fun stop(context: Context) {
        runCatching { context.stopService(Intent(context, SourceService::class.java)) }
        runCatching { context.stopService(Intent(context, TargetService::class.java)) }
        ServiceLocator.hub.stop()
    }

    fun setPaused(context: Context, paused: Boolean) {
        ServiceLocator.prefs.paused = paused
        if (paused) {
            stop(context)
            ServiceLocator.target.clearAll()
            ServiceLocator.clipboard.clear()
        } else {
            start(context)
        }
    }
}
