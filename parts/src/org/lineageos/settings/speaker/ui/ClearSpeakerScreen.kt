/*
 * SPDX-FileCopyrightText: 2025 Paranoid Android
 *                         2026 zylhdrXP
 *                         2026 BluedMC-Amethyst
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.speaker.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.settings.R
import org.lineageos.settings.speaker.ClearSpeakerViewModel
import org.lineageos.settings.ui.AboutCard
import org.lineageos.settings.ui.AmethystScaffold
import org.lineageos.settings.ui.Entrance
import org.lineageos.settings.ui.HeroCard

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClearSpeakerScreen(
    viewModel: ClearSpeakerViewModel,
    onBackPressed: () -> Unit
) {
    val isPlaying by viewModel.isPlaying.collectAsState()

    val progress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (isPlaying) tween(30000, easing = LinearEasing) else tween(800, easing = FastOutSlowInEasing),
        label = "progress"
    )

    AmethystScaffold(title = stringResource(R.string.clear_speaker_title), onBack = onBackPressed) {
        item {
            Entrance(0) {
                HeroCard(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    title = if (isPlaying) "Clearing speaker…" else "Ready",
                    subtitle = stringResource(R.string.clear_speaker_summary)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                            amplitude = { if (isPlaying) 1f else 0.1f }
                        )

                        var isPressedDown by remember { mutableStateOf(false) }
                        val fabScale by animateFloatAsState(
                            targetValue = if (isPressedDown) 0.88f else 1f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "fab_scale"
                        )

                        LargeFloatingActionButton(
                            onClick = { viewModel.toggleClearSpeaker(!isPlaying) },
                            shape = CircleShape,
                            containerColor = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 4.dp),
                            modifier = Modifier
                                .size(120.dp)
                                .scale(fabScale)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        isPressedDown = true
                                        waitForUpOrCancellation()
                                        isPressedDown = false
                                    }
                                }
                        ) {
                            AnimatedPlayPauseIcon(
                                isPlaying = isPlaying,
                                color = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }
                }
            }
        }
        item {
            Entrance(1) {
                AboutCard(
                    title = "How to use",
                    text = stringResource(R.string.clear_speaker_description)
                )
            }
        }
    }
}
