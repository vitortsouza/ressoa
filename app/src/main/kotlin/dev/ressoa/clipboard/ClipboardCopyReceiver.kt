package dev.ressoa.clipboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import dev.ressoa.R
import dev.ressoa.ServiceLocator

/** Acao "Copiar" da notificacao de texto recebido. */
class ClipboardCopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (ServiceLocator.clipboard.copyLastReceived()) {
            Toast.makeText(context.applicationContext, R.string.clipboard_copied, Toast.LENGTH_SHORT).show()
        }
    }
}
