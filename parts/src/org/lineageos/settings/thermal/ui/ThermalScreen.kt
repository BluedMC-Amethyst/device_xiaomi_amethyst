/*
 * SPDX-FileCopyrightText: 2025 Paranoid Android
 *                         2026 BluedMC-Amethyst
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.thermal.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.settings.R
import org.lineageos.settings.thermal.ThermalUtils.ThermalState
import org.lineageos.settings.thermal.ThermalViewModel
import org.lineageos.settings.ui.AmethystScaffold
import org.lineageos.settings.ui.AppOptionCard
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.HeroCard
import org.lineageos.settings.ui.SearchField
import org.lineageos.settings.ui.SwitchCard

@Composable
fun ThermalScreen(
    viewModel: ThermalViewModel,
    onBackPressed: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var showResetDialog by remember { mutableStateOf(false) }

    // Default first, so the list highlights apps with a custom profile.
    val options = listOf(ThermalState.DEFAULT).plus(ThermalState.values().filter { it != ThermalState.DEFAULT })
        .map { it to stringResource(it.label) }
    val customized = uiState.apps.count { it.currentState != ThermalState.DEFAULT }
    val filtered = remember(uiState.apps, uiState.searchQuery) {
        if (uiState.searchQuery.isBlank()) uiState.apps
        else uiState.apps.filter {
            it.label.contains(uiState.searchQuery, ignoreCase = true) ||
                it.packageName.contains(uiState.searchQuery, ignoreCase = true)
        }
    }

    AmethystScaffold(
        title = stringResource(R.string.thermal_title),
        onBack = onBackPressed,
        actions = {
            IconButton(
                onClick = { showResetDialog = true },
                enabled = uiState.isEnabled && uiState.apps.isNotEmpty()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.thermal_reset))
            }
        }
    ) {
        item {
            Entrance(0) {
                HeroCard(
                    icon = Icons.Default.AcUnit,
                    title = if (uiState.isEnabled) "Per-app profiles active" else "Using the default profile",
                    subtitle = stringResource(R.string.thermal_summary),
                    stats = listOf(
                        "Status" to if (uiState.isEnabled) "On" else "Off",
                        "Customized apps" to customized.toString(),
                    )
                )
            }
        }
        item {
            Entrance(1) {
                SwitchCard(
                    title = stringResource(R.string.thermal_enable),
                    subtitle = stringResource(R.string.thermal_summary),
                    checked = uiState.isEnabled,
                    onCheckedChange = { viewModel.toggleThermalEnabled(it) }
                )
            }
        }
        if (uiState.isEnabled) {
            item {
                Entrance(2) {
                    SearchField(
                        query = uiState.searchQuery,
                        onQueryChange = { viewModel.updateSearchQuery(it) }
                    )
                }
            }
            when {
                uiState.isLoading -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.error != null -> item { Message("Error: ${uiState.error}") }
                filtered.isEmpty() -> item { Message("No apps found") }
                else -> items(filtered, key = { it.packageName }) { app ->
                    AppOptionCard(
                        icon = app.icon,
                        label = app.label,
                        options = options,
                        selected = app.currentState,
                        onSelected = { viewModel.updateAppThermalState(app.packageName, it) }
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        ResetConfirmationDialog(
            onConfirm = {
                viewModel.resetProfiles()
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false }
        )
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp)
    )
}
