/*
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.corecontrol

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.lineageos.settings.R
import org.lineageos.settings.ui.AboutCard
import org.lineageos.settings.ui.AmethystScaffold
import org.lineageos.settings.ui.AmethystTheme
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.HeroCard
import org.lineageos.settings.ui.SwitchCard
import org.lineageos.settings.utils.FileUtils

class CoreControlActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AmethystTheme { CoreControlScreen(onBack = { finish() }) } }
    }
}

private val CORE_NAMES = listOf(
    R.string.core_0, R.string.core_1, R.string.core_2, R.string.core_3,
    R.string.core_4, R.string.core_5, R.string.core_6, R.string.core_7
)
private val LITTLE_CORES = 0..3

private fun onlineNode(core: Int) = "/sys/devices/system/cpu/cpu$core/online"

private fun readOnline(): List<Boolean> =
    CORE_NAMES.indices.map { it == 0 || FileUtils.readOneLine(onlineNode(it)) == "1" }

@Composable
private fun CoreControlScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var online by remember { mutableStateOf(readOnline()) }

    fun setOnline(core: Int, value: Boolean) {
        // Keep at least two little cores online.
        if (!value && core in LITTLE_CORES &&
            LITTLE_CORES.count { it != core && online[it] } < 2
        ) {
            Toast.makeText(context, "At least 2 little cores must remain online", Toast.LENGTH_SHORT).show()
            return
        }
        FileUtils.writeLine(onlineNode(core), if (value) "1" else "0")
        online = readOnline()
    }

    AmethystScaffold(title = stringResource(R.string.core_control_title), onBack = onBack) {
        item {
            Entrance(0) {
                HeroCard(
                    icon = Icons.Default.Memory,
                    title = "${online.count { it }} of ${online.size} cores online",
                    subtitle = "Efficiency · Performance · Prime",
                    stats = listOf(
                        "Efficiency" to "${(0..3).count { online[it] }}/4",
                        "Performance" to "${(4..6).count { online[it] }}/3",
                        "Prime" to "${if (online[7]) 1 else 0}/1",
                    )
                )
            }
        }
        itemsIndexed(CORE_NAMES) { core, name ->
            Entrance(core + 1) {
                SwitchCard(
                    title = stringResource(name),
                    subtitle = if (core == 0) "Primary boot core (always online)" else null,
                    checked = online[core],
                    enabled = core != 0,
                    onCheckedChange = { setOnline(core, it) }
                )
            }
        }
        item {
            Entrance(CORE_NAMES.size + 1) {
                AboutCard(
                    title = "About Core Control",
                    text = stringResource(R.string.core_control_description)
                )
            }
        }
    }
}
