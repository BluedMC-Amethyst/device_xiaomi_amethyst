/*
 * Copyright (C) 2025 kenway214
 *           (C) 2026 BluedMC-Amethyst
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.saturation

import android.os.Bundle
import android.os.Parcel
import android.os.RemoteException
import android.os.ServiceManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import org.lineageos.settings.Constants
import org.lineageos.settings.R
import org.lineageos.settings.ui.AboutCard
import org.lineageos.settings.ui.AmethystScaffold
import org.lineageos.settings.ui.AmethystTheme
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.SectionCard
import org.lineageos.settings.utils.TileUtils

class SaturationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AmethystTheme { SaturationScreen(onBack = { finish() }) } }
    }
}

private const val DEFAULT_SATURATION = 100
private const val MAX_SATURATION = 200

/** Sets the SurfaceFlinger saturation; 100 is the panel default. */
private fun applySaturation(value: Int) {
    val surfaceFlinger = ServiceManager.getService("SurfaceFlinger") ?: return
    val data = Parcel.obtain()
    try {
        data.writeInterfaceToken("android.ui.ISurfaceComposer")
        data.writeFloat(if (value == DEFAULT_SATURATION) 1.001f else value / 100f)
        surfaceFlinger.transact(1022, data, null, 0)
    } catch (e: RemoteException) {
        Log.e("Saturation", "Failed to set saturation", e)
    } finally {
        data.recycle()
    }
}

private val PREVIEWS = listOf(
    R.drawable.image_preview1,
    R.drawable.image_preview2,
    R.drawable.image_preview3,
)

@Composable
private fun SaturationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var value by remember {
        mutableIntStateOf(prefs.getInt(Constants.KEY_SATURATION, DEFAULT_SATURATION))
    }

    fun set(newValue: Int) {
        value = newValue.coerceIn(0, MAX_SATURATION)
        prefs.edit().putInt(Constants.KEY_SATURATION, value).apply()
        applySaturation(value)
    }

    AmethystScaffold(
        title = stringResource(R.string.saturation_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = {
                TileUtils.requestAddTileService(
                    context, SaturationTileService::class.java,
                    R.string.saturation_title, R.drawable.ic_saturation_tile
                )
            }) {
                Icon(Icons.Default.AddCircleOutline, contentDescription = stringResource(R.string.tile_add))
            }
        }
    ) {
        item {
            Entrance(0) { PreviewCard() }
        }
        item {
            Entrance(1) {
                SectionCard(
                    icon = Icons.Default.Palette,
                    title = "Saturation",
                    subtitle = if (value == DEFAULT_SATURATION) "$value% (default)" else "$value%"
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalIconButton(onClick = { set(value - 1) }) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease")
                        }
                        Slider(
                            value = value.toFloat(),
                            onValueChange = { set(it.toInt()) },
                            valueRange = 0f..MAX_SATURATION.toFloat(),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(onClick = { set(value + 1) }) {
                            Icon(Icons.Default.Add, contentDescription = "Increase")
                        }
                        FilledTonalIconButton(onClick = { set(DEFAULT_SATURATION) }) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset")
                        }
                    }
                }
            }
        }
        item {
            Entrance(2) {
                AboutCard(
                    title = "About Display Saturation",
                    text = stringResource(R.string.saturation_footer_summary)
                )
            }
        }
    }
}

@Composable
private fun PreviewCard() {
    val pagerState = rememberPagerState { PREVIEWS.size }
    // No bounce here: it would fight the swipe.
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Box {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
            ) { page ->
                Image(
                    painter = painterResource(PREVIEWS[page]),
                    contentDescription = stringResource(R.string.image_preview_content_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(PREVIEWS.size) { index ->
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == pagerState.currentPage) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                    )
                }
            }
        }
    }
}
