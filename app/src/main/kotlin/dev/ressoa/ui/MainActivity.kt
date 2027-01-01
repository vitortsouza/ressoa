package dev.ressoa.ui

import android.content.ClipboardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.ressoa.Runner
import dev.ressoa.ServiceLocator

class MainActivity : ComponentActivity() {
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        ServiceLocator.clipboard.onLocalClipboardChanged()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Runner.start(this)
        setContent {
            RessoaTheme {
                val vm: RessoaViewModel = viewModel()
                RessoaRoot(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        getSystemService(ClipboardManager::class.java)?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onPause() {
        getSystemService(ClipboardManager::class.java)?.removePrimaryClipChangedListener(clipListener)
        super.onPause()
    }
}
