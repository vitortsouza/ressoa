package dev.ressoa.clipboard

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import dev.ressoa.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Atividade transparente que abre, le o clipboard e envia.
 * O atalho rapido e a notificacao nao tem foco; esta tela da o foco para ler.
 */
class ClipboardSendActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        if (handled) return
        handled = true
        scope.launch {
            val status = ServiceLocator.clipboard.sendCurrentClipboard()
            Toast.makeText(applicationContext, status.message(), Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
