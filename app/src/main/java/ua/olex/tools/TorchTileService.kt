package ua.olex.tools

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ua.olex.tools.sensors.CameraTorch
import ua.olex.tools.sensors.toggle

/**
 * The Quick Settings tile: it only switches the torch. It listens to the torch while the shade is
 * open and stops when it closes; nothing runs in between. Long press opens the torch page.
 */
class TorchTileService : TileService() {
    private var subscription: AutoCloseable? = null
    private val torch by lazy { CameraTorch.of(this) }

    override fun onStartListening() {
        val t = torch
        if (t == null) { qsTile?.apply { state = Tile.STATE_UNAVAILABLE; updateTile() }; return }
        subscription = t.listen { on, level -> render(on, if (t.maxLevel > 1) level else null) }
        render(t.isOn, null)
    }

    override fun onStopListening() { subscription?.close(); subscription = null }

    override fun onClick() { torch?.toggle() }

    private fun render(on: Boolean, level: Int?) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = if (on && level != null) "Level $level" else null
        tile.updateTile()
    }
}
