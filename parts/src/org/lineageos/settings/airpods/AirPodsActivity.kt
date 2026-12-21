/*
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.lineageos.settings.airpods

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.preference.PreferenceManager
import org.lineageos.settings.R
import org.lineageos.settings.ui.AboutCard
import org.lineageos.settings.ui.AmethystScaffold
import org.lineageos.settings.ui.AmethystTheme
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.HeroCard
import org.lineageos.settings.ui.SectionCard
import org.lineageos.settings.ui.SwitchCard

class AirPodsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AirPodsController.init(this)
        enableEdgeToEdge()
        setContent {
            AmethystTheme {
                AirPodsScreen(onBack = { finish() })
            }
        }
    }
}

fun listeningModeLabel(mode: Int): Int = when (mode) {
    AacpProtocol.ListeningMode.OFF -> R.string.airpods_mode_off
    AacpProtocol.ListeningMode.TRANSPARENCY -> R.string.airpods_mode_transparency
    AacpProtocol.ListeningMode.ADAPTIVE -> R.string.airpods_mode_adaptive
    else -> R.string.airpods_mode_noise_cancellation
}

fun batterySummary(context: Context, state: AirPodsState): String =
    listOf(
        AacpProtocol.Component.LEFT to R.string.airpods_left,
        AacpProtocol.Component.RIGHT to R.string.airpods_right,
        AacpProtocol.Component.CASE to R.string.airpods_case,
    ).mapNotNull { (component, label) ->
        state.batteries[component]?.let { "${context.getString(label)} ${it.level}%" }
    }.joinToString(" · ")

private val SETTINGS = listOf(
    Triple(AacpProtocol.Control.CONVERSATION_DETECT,
        R.string.airpods_conversation_awareness,
        R.string.airpods_conversation_awareness_summary),
    Triple(AacpProtocol.Control.ADAPTIVE_VOLUME,
        R.string.airpods_personalized_volume,
        R.string.airpods_personalized_volume_summary),
    Triple(AacpProtocol.Control.ONE_BUD_ANC,
        R.string.airpods_one_bud_anc,
        R.string.airpods_one_bud_anc_summary),
    Triple(AacpProtocol.Control.ALLOW_OFF_OPTION,
        R.string.airpods_allow_off,
        R.string.airpods_allow_off_summary),
)

@Composable
private fun AirPodsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state by AirPodsController.state.collectAsState()
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var earDetection by remember {
        mutableStateOf(prefs.getBoolean(AirPodsController.PREF_EAR_DETECTION, true))
    }

    AmethystScaffold(
        title = stringResource(R.string.airpods_title),
        onBack = onBack
    ) {
        val current = state
        item {
            Entrance(0) {
                if (current == null) {
                    HeroCard(
                        icon = Icons.Default.Headphones,
                        title = stringResource(R.string.airpods_not_connected),
                        subtitle = stringResource(R.string.airpods_not_connected_summary)
                    )
                } else {
                    val label = { component: Int ->
                        current.batteries[component]?.let {
                            "${it.level}%" + if (it.charging) " ⚡" else ""
                        } ?: "—"
                    }
                    HeroCard(
                        icon = Icons.Default.Headphones,
                        title = current.name,
                        subtitle = current.listeningMode?.let { stringResource(listeningModeLabel(it)) },
                        stats = listOf(
                            stringResource(R.string.airpods_left) to label(AacpProtocol.Component.LEFT),
                            stringResource(R.string.airpods_right) to label(AacpProtocol.Component.RIGHT),
                            stringResource(R.string.airpods_case) to label(AacpProtocol.Component.CASE),
                        )
                    )
                }
            }
        }
        if (current != null) {
            if (current.supportsListeningMode) {
                item {
                    Entrance(1) { ListeningModeCard(current) }
                }
            }
            item {
                Entrance(2) {
                    SwitchCard(
                        title = stringResource(R.string.airpods_ear_detection),
                        subtitle = stringResource(R.string.airpods_ear_detection_summary),
                        checked = earDetection,
                        onCheckedChange = {
                            earDetection = it
                            prefs.edit().putBoolean(AirPodsController.PREF_EAR_DETECTION, it).apply()
                        }
                    )
                }
            }
            // Settings the AirPods did not report are not supported by them.
            SETTINGS.filter { current.isOn(it.first) != null }
                .forEachIndexed { index, (identifier, title, summary) ->
                    item {
                        Entrance(3 + index) {
                            SwitchCard(
                                title = stringResource(title),
                                subtitle = stringResource(summary),
                                checked = current.isOn(identifier) == true,
                                onCheckedChange = { AirPodsController.setControl(identifier, it) }
                            )
                        }
                    }
                }
        }
        item {
            Entrance(8) {
                AboutCard(
                    title = stringResource(R.string.airpods_title),
                    text = stringResource(R.string.airpods_credit)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListeningModeCard(state: AirPodsState) {
    SectionCard(
        icon = Icons.Default.Hearing,
        title = stringResource(R.string.airpods_listening_mode)
    ) {
        val modes = state.availableModes()
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.listeningMode == mode,
                    onClick = { AirPodsController.setListeningMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                    label = { Text(stringResource(listeningModeLabel(mode)), maxLines = 1) }
                )
            }
        }
    }
}
