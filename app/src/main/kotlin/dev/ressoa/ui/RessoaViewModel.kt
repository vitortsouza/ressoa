package dev.ressoa.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.ressoa.Runner
import dev.ressoa.ServiceLocator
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

    fun unpair() {
        Runner.stop(getApplication())
        ServiceLocator.pairing.cancel()
        prefs.clearPair()
        refresh()
    }
}
