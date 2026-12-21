package dev.ressoa.ui

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.ressoa.R
import dev.ressoa.Runner
import dev.ressoa.ServiceLocator

class PauseTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    override fun onClick() {
        super.onClick()
        Runner.setPaused(this, !ServiceLocator.prefs.paused)
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val paused = ServiceLocator.prefs.paused
        tile.state = if (paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.label = getString(if (paused) R.string.resume else R.string.pause)
        tile.updateTile()
    }
}
