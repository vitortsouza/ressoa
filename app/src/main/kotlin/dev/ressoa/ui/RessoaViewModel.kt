package dev.ressoa.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.ressoa.Runner
import dev.ressoa.ServiceLocator
import dev.ressoa.clipboard.message
import dev.ressoa.core.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class Snapshot(
    val role: Role = Role.UNSET,
    val paused: Boolean = false,
    val paired: Boolean = false,
    val peerName: String = "",
    val deviceName: String = "",
    val lastSeenAt: Long = 0L,
    val clipboardEnabled: Boolean = false,
    val clipboardAutoCopy: Boolean = true,
    val clipboardAutoSend: Boolean = false,
)

class RessoaViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = ServiceLocator.prefs

    private fun read() = Snapshot(
        role = prefs.role,
        paused = prefs.paused,
        paired = prefs.isPaired(),
        peerName = prefs.pairedName,
        deviceName = prefs.deviceName,
        lastSeenAt = prefs.lastSeenAt,
        clipboardEnabled = prefs.clipboardEnabled,
        clipboardAutoCopy = prefs.clipboardAutoCopy,
        clipboardAutoSend = prefs.clipboardAutoSend,
    )

    private val _snapshot = MutableStateFlow(read())
    val snapshot: StateFlow<Snapshot> = _snapshot.asStateFlow()

    val hubState = ServiceLocator.hub.state
    val pairing = ServiceLocator.pairing.state
    val listenerActive = ServiceLocator.source.listenerActive
    val apps = ServiceLocator.source.apps
    val lines = ServiceLocator.log.lines
    val shown = ServiceLocator.target.shown
    val sentCount = ServiceLocator.source.sentCount
    val replyCount = ServiceLocator.source.replyCount
    val receivedCount = ServiceLocator.target.receivedCount
    val clipboardSent = ServiceLocator.clipboard.sentCount
    val clipboardReceived = ServiceLocator.clipboard.receivedCount

    private val _clipboardMessage = MutableStateFlow<String?>(null)
    val clipboardMessage: StateFlow<String?> = _clipboardMessage.asStateFlow()

    init {
        viewModelScope.launch {
            pairing.collect { state ->
                if (state.done) {
                    refresh()
                    Runner.start(getApplication())
                }
            }
        }
    }

    fun refresh() {
        _snapshot.value = read()
    }

    fun chooseRole(role: Role) {
        prefs.role = role
        refresh()
    }

    fun setPaused(paused: Boolean) {
        Runner.setPaused(getApplication(), paused)
        refresh()
    }

    fun generateCode() {
        ServiceLocator.pairing.startSource()
        refresh()
    }

    fun confirmPairing() {
        ServiceLocator.pairing.confirmSource()
    }

    fun cancelPairing() {
        ServiceLocator.pairing.cancel()
        refresh()
    }

    fun pairAsTarget(code: String) {
        viewModelScope.launch { ServiceLocator.pairing.pairAsTarget(code) }
    }

    fun setBlocked(packageName: String, blocked: Boolean) {
        ServiceLocator.source.setBlocked(packageName, blocked)
    }

    fun setClipboardEnabled(enabled: Boolean) {
        prefs.clipboardEnabled = enabled
        if (!enabled) ServiceLocator.clipboard.clear()
        refresh()
    }

    fun setClipboardAutoCopy(enabled: Boolean) {
        prefs.clipboardAutoCopy = enabled
        refresh()
    }

    fun setClipboardAutoSend(enabled: Boolean) {
        prefs.clipboardAutoSend = enabled
        refresh()
    }

    fun sendClipboard() {
        viewModelScope.launch {
            _clipboardMessage.value = ServiceLocator.clipboard.sendCurrentClipboard().message()
        }
    }

    fun consumeClipboardMessage() {
        _clipboardMessage.value = null
    }

    fun unpair() {
        Runner.stop(getApplication())
        ServiceLocator.pairing.cancel()
        prefs.clearPair()
        ServiceLocator.clipboard.clear()
        refresh()
    }
}
