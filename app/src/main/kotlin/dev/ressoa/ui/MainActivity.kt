package dev.ressoa.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.ressoa.Runner

class MainActivity : ComponentActivity() {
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
}
