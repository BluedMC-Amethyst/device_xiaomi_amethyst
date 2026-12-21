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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import org.lineageos.settings.R

class AirPodsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AirPodsController.init(this)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context)
                else dynamicLightColorScheme(context)
            ) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AirPodsScreen(onBack: () -> Unit) {
    val state by AirPodsController.state.collectAsState()

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text(state?.name ?: stringResource(R.string.airpods_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val current = state
            if (current == null) {
                Card {
                    Text(
                        stringResource(R.string.airpods_not_connected_summary),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                BatteryCard(current)
                if (current.supportsListeningMode) ListeningModeCard(current)
                SettingsCard(current)
            }
            Text(
                stringResource(R.string.airpods_credit),
                modifier = Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { content() }
    }
}

@Composable
private fun BatteryCard(state: AirPodsState) {
    Card {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf(
                AacpProtocol.Component.LEFT to R.string.airpods_left,
                AacpProtocol.Component.RIGHT to R.string.airpods_right,
                AacpProtocol.Component.CASE to R.string.airpods_case,
            ).forEach { (component, label) ->
                val battery = state.batteries[component]
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        battery?.let { "${it.level}%" } ?: "—",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        stringResource(label) +
                            if (battery?.charging == true) " ⚡" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListeningModeCard(state: AirPodsState) {
    Card {
        Text(
            stringResource(R.string.airpods_listening_mode),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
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

@Composable
private fun SettingsCard(state: AirPodsState) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var earDetection by remember {
        mutableStateOf(prefs.getBoolean(AirPodsController.PREF_EAR_DETECTION, true))
    }

    Card {
        SwitchRow(
            title = R.string.airpods_ear_detection,
            summary = R.string.airpods_ear_detection_summary,
            checked = earDetection,
            onCheckedChange = {
                earDetection = it
                prefs.edit().putBoolean(AirPodsController.PREF_EAR_DETECTION, it).apply()
            }
        )
        // Settings the AirPods did not report are not supported by them.
        listOf(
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
        ).forEach { (identifier, title, summary) ->
            val checked = state.isOn(identifier) ?: return@forEach
            SwitchRow(title, summary, checked) {
                AirPodsController.setControl(identifier, it)
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: Int,
    summary: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
