package dev.ressoa.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.ressoa.Runner

/** Acao "Pausar" na notificacao do servico em primeiro plano. */
class PauseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Runner.setPaused(context, true)
    }
}
