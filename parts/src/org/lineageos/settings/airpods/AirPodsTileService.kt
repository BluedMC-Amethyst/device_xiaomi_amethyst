/*
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.lineageos.settings.airpods

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import org.lineageos.settings.R

/** Shows the listening mode of the connected AirPods; a tap cycles it. */
class AirPodsTileService : TileService() {

    override fun onCreate() {
        super.onCreate()
        AirPodsController.init(this)
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val state = AirPodsController.state.value ?: return
        if (state.supportsListeningMode) AirPodsController.cycleListeningMode()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val state = AirPodsController.state.value
        tile.icon = Icon.createWithResource(this, R.drawable.ic_airpods)
        if (state == null) {
            tile.label = getString(R.string.airpods_title)
            tile.subtitle = getString(R.string.airpods_not_connected)
            tile.state = Tile.STATE_UNAVAILABLE
        } else {
            tile.label = state.name
            tile.subtitle = state.listeningMode?.let { getString(listeningModeLabel(it)) }
                ?: batterySummary(this, state)
            tile.state = when (state.listeningMode) {
                null, AacpProtocol.ListeningMode.OFF -> Tile.STATE_INACTIVE
                else -> Tile.STATE_ACTIVE
            }
        }
        tile.updateTile()
    }
}
