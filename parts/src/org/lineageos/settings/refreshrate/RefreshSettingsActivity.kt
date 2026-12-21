/*
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.refreshrate

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lineageos.settings.R
import org.lineageos.settings.ui.AmethystScaffold
import org.lineageos.settings.ui.AmethystTheme
import org.lineageos.settings.ui.AppOptionCard
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.HeroCard
import org.lineageos.settings.ui.SearchField

class RefreshSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AmethystTheme { RefreshScreen(onBack = { finish() }) } }
    }
}

private class LauncherApp(val packageName: String, val label: String, val icon: Drawable?)

/** Apps with a launcher entry, sorted by name. */
private fun loadLauncherApps(context: Context): List<LauncherApp> {
    val pm = context.packageManager
    return pm.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
    ).map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .map { LauncherApp(it.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun RefreshScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val utils = remember { RefreshUtils(context) }
    val modeLabels = stringArrayResource(R.array.refresh_modes)
    val options = modeLabels.mapIndexed { index, label -> index to label }

    var apps by remember { mutableStateOf<List<LauncherApp>?>(null) }
    var query by remember { mutableStateOf("") }
    // Bumped on every change so the summary and chips re-read the prefs.
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadLauncherApps(context) }
    }

    val peak = remember {
        Settings.System.getFloat(context.contentResolver, "peak_refresh_rate", 120f).toInt()
    }
    val customized = remember(apps, revision) {
        apps?.count { utils.getStateForPackage(it.packageName) != RefreshUtils.STATE_DEFAULT } ?: 0
    }
    val filtered = apps?.filter {
        query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true)
    }

    AmethystScaffold(title = stringResource(R.string.refresh_title), onBack = onBack) {
        item {
            Entrance(0) {
                HeroCard(
                    icon = Icons.Default.DisplaySettings,
                    title = stringResource(R.string.refresh_title),
                    subtitle = stringResource(R.string.refresh_summary),
                    stats = listOf(
                        "Customized apps" to customized.toString(),
                        "System peak rate" to "$peak Hz",
                    )
                )
            }
        }
        item { Entrance(1) { SearchField(query = query, onQueryChange = { query = it }) } }
        when {
            filtered == null -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            filtered.isEmpty() -> item {
                Text(
                    "No apps found",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
            else -> items(filtered, key = { it.packageName }) { app ->
                val state = remember(app.packageName, revision) {
                    utils.getStateForPackage(app.packageName)
                }
                AppOptionCard(
                    icon = app.icon,
                    label = app.label,
                    options = options,
                    selected = state,
                    onSelected = {
                        utils.writePackage(app.packageName, it)
                        revision++
                    }
                )
            }
        }
    }
}
