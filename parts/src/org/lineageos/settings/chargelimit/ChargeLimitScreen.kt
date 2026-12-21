/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.chargelimit

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import org.lineageos.settings.R
import org.lineageos.settings.charge.ChargeControl
import org.lineageos.settings.ui.AboutCard
import org.lineageos.settings.ui.AmethystScaffold
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.HeroCard
import org.lineageos.settings.ui.SectionCard
import org.lineageos.settings.ui.SwitchCard

@Composable
fun ChargeLimitScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val supported = remember { ChargeLimitUtils.isSupported() }
    var enabled by remember {
        mutableStateOf(prefs.getBoolean(ChargeLimitUtils.PREF_ENABLED, false))
    }
    var limit by remember {
        mutableFloatStateOf(
            prefs.getInt(ChargeLimitUtils.PREF_LIMIT, ChargeLimitUtils.DEFAULT_LIMIT)
                .coerceIn(70, 100)
                .toFloat()
        )
    }

    fun refreshService() {
        val service = Intent(context, ChargeLimitService::class.java)
        if (enabled) {
            context.startService(service)
        } else {
            context.stopService(service)
            ChargeControl.apply(context)
        }
    }

    AmethystScaffold(
        title = stringResource(R.string.charge_limit_title),
        onBack = onBack
    ) {
        item {
            Entrance(0) {
                HeroCard(
                    icon = Icons.Default.BatteryChargingFull,
                    title = when {
                        !supported -> stringResource(R.string.charge_limit_unavailable)
                        enabled -> "Stops at ${limit.toInt()}%"
                        else -> "Charging to 100%"
                    },
                    subtitle = stringResource(R.string.charge_limit_switch_summary),
                    stats = listOf(
                        "Status" to if (enabled) "On" else "Off",
                        "Limit" to "${limit.toInt()}%",
                    )
                )
            }
        }
        item {
            Entrance(1) {
                SwitchCard(
                    title = stringResource(R.string.charge_limit_switch_title),
                    subtitle = if (supported) stringResource(R.string.charge_limit_switch_summary)
                    else stringResource(R.string.charge_limit_unavailable),
                    checked = enabled,
                    enabled = supported,
                    onCheckedChange = {
                        enabled = it
                        prefs.edit().putBoolean(ChargeLimitUtils.PREF_ENABLED, it).apply()
                        refreshService()
                    }
                )
            }
        }
        item {
            Entrance(2) {
                SectionCard(
                    icon = Icons.Default.Tune,
                    title = stringResource(R.string.charge_limit_level),
                    subtitle = stringResource(R.string.charge_limit_range)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${limit.toInt()}%",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            modifier = Modifier.fillMaxWidth(),
                            value = limit,
                            onValueChange = { limit = it },
                            onValueChangeFinished = {
                                prefs.edit().putInt(ChargeLimitUtils.PREF_LIMIT, limit.toInt()).apply()
                                if (enabled) refreshService()
                            },
                            enabled = supported,
                            valueRange = 70f..100f,
                            steps = 29
                        )
                    }
                }
            }
        }
        item {
            Entrance(3) {
                AboutCard(
                    title = stringResource(R.string.charge_limit_title),
                    text = stringResource(R.string.charge_limit_description)
                )
            }
        }
    }
}
