package com.custom.athercompanion

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile (modeled on Ather v14.0.0 BTTileService).
 * Shows live BLE link status in the notification shade and toggles
 * Pillion scanning / disconnect with one tap.
 */
class PillionTileService : TileService() {

    private val stateListener: () -> Unit = {
        updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        AtherBleService.tileStateListener = stateListener
        updateTile()
    }

    override fun onStopListening() {
        if (AtherBleService.tileStateListener === stateListener) {
            AtherBleService.tileStateListener = null
        }
        super.onStopListening()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (AtherBleService.isRunning || AtherBleService.isScooterConnected) {
            val stopIntent = Intent(this, AtherBleService::class.java).apply {
                action = AtherBleService.ACTION_STOP
            }
            try {
                startService(stopIntent)
            } catch (_: Exception) {
            }
        } else {
            val prefs = getSharedPreferences("ather_companion", MODE_PRIVATE)
            val key = prefs.getString("key", "")?.trim().orEmpty()
            val pairing = prefs.getBoolean("pairing_mode", false)
            val startIntent = Intent(this, AtherBleService::class.java).apply {
                putExtra(AtherBleService.EXTRA_KEY, key)
                putExtra(AtherBleService.EXTRA_PAIRING_MODE, pairing)
                putExtra(AtherBleService.EXTRA_AUTO_FALLBACK, true)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(startIntent)
                } else {
                    startService(startIntent)
                }
            } catch (_: Exception) {
            }
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        tile.label = "Pillion"
        when {
            AtherBleService.isScooterConnected -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = AtherBleService.connectedDeviceName.take(24)
                }
            }
            AtherBleService.isRunning -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Waiting"
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to connect"
                }
            }
        }
        try {
            tile.updateTile()
        } catch (_: Exception) {
        }
    }
}
