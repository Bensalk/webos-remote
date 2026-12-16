package com.bensalk.lgremote.extras

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.bensalk.lgremote.tv.TvManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

abstract class TvTile(private val command: String, private val message: String) : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        TvManager.init(applicationContext)
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        tileScope.launch { withTimeoutOrNull(12_000) { TvManager.runQuick(command) } }
    }
}

class PowerTile : TvTile("power", "TV power")
class MuteTile : TvTile("mute", "TV mute")
