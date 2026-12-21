/*
 * Copyright (C) 2022 CannedShroud
 *           (C) 2026 BluedMC-Amethyst
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.kprofiles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import org.lineageos.settings.ui.DropdownField
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.HeroCard
import org.lineageos.settings.ui.SectionCard
import org.lineageos.settings.ui.SwitchCard

class KprofilesSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AmethystTheme { KProfilesScreen(onBack = { finish() }) } }
    }
}

@Composable
private fun KProfilesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val supported = KProfiles.IS_SUPPORTED
    val autoSupported = remember { KProfiles.AUTO_SUPPORTED }
    var mode by remember { mutableStateOf(if (supported) KProfiles.mode() else "0") }
    var auto by remember { mutableStateOf(autoSupported && KProfiles.isAuto()) }

    // The Quick Settings tile changes the mode too.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (supported) mode = KProfiles.mode()
            }
        }
        context.registerReceiver(receiver, IntentFilter(KProfiles.INTENT_ACTION),
            Context.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val modeOptions = KProfiles.MODES.map { (value, label) -> value to stringResource(label) }
    val modeLabel = modeOptions.find { it.first == mode }?.second ?: mode

    AmethystScaffold(title = stringResource(R.string.kprofiles_title), onBack = onBack) {
        item {
            Entrance(0) {
                HeroCard(
                    icon = Icons.Default.Speed,
                    title = if (supported) modeLabel else stringResource(R.string.kprofiles_not_supported),
                    subtitle = if (supported) stringResource(KProfiles.description(mode)) else null,
                    stats = if (supported) listOf(
                        "Active profile" to modeLabel,
                        "Auto switching" to if (auto) "On" else "Off",
                    ) else emptyList()
                )
            }
        }
        item {
            Entrance(1) {
                SwitchCard(
                    title = stringResource(R.string.kprofiles_auto_title),
                    subtitle = stringResource(R.string.kprofiles_auto_summary),
                    checked = auto,
                    enabled = autoSupported,
                    onCheckedChange = {
                        KProfiles.setAuto(context, it)
                        auto = KProfiles.isAuto()
                    }
                )
            }
        }
        item {
            Entrance(2) {
                SectionCard(
                    icon = Icons.Default.Tune,
                    title = stringResource(R.string.kprofiles_modes_title),
                    subtitle = "Selected: $modeLabel"
                ) {
                    DropdownField(
                        label = "Select profile",
                        options = modeOptions,
                        selected = mode,
                        enabled = supported,
                        onSelected = {
                            KProfiles.setMode(context, it)
                            mode = KProfiles.mode()
                        }
                    )
                }
            }
        }
        item {
            Entrance(3) {
                AboutCard(
                    title = "About KProfiles",
                    text = stringResource(R.string.kprofiles_modes_none_description)
                )
            }
        }
    }
}
