package dev.ressoa.source

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import dev.ressoa.core.RingLog

/**
 * Injeta o texto no RemoteInput da notificacao original.
 * Retorna: delivered | expired | error.
 */
class ReplyExecutor(private val context: Context, private val log: RingLog) {

    fun reply(action: LiveAction, text: String): String {
        return try {
            val fillIn = Intent()
            val results = Bundle().apply { putCharSequence(action.resultKey, text) }
            RemoteInput.addResultsToIntent(action.remoteInputs.toTypedArray(), fillIn, results)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                RemoteInput.setResultsSource(fillIn, RemoteInput.SOURCE_FREE_FORM_INPUT)
            }
            action.intent.send(context, 0, fillIn)
            "delivered"
        } catch (e: PendingIntent.CanceledException) {
            "expired"
        } catch (e: Exception) {
            log.add("resposta falhou: ${e.javaClass.simpleName}")
            "error"
        }
    }
}
