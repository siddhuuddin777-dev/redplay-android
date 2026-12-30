package com.redplay.player.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.model.AbRepeatState
import com.redplay.player.core.model.RepeatModeChoice
import com.redplay.player.core.model.SpeedSteps
import com.redplay.player.ui.theme.FrostedCircleButton
import com.redplay.player.ui.theme.FrostedPill

/**
 * Floating left-aligned quick-action row directly under the top bar:
 * Equalizer, Speed (1X pill), Screenshot, Background Play / Headphones, Screen Rotation, Expand (>)
 * Expanding reveals: Night mode, Loop, A–B repeat, Mirror, Sleep timer.
 */
@Composable
fun PlayerQuickActions(
    playbackSpeed: Float,
    eqActive: Boolean,
    backgroundPlayEnabled: Boolean,
    expanded: Boolean,
    nightModeEnabled: Boolean,
    repeatMode: RepeatModeChoice,
    abRepeat: AbRepeatState,
    mirrorEnabled: Boolean,
    sleepActive: Boolean,
    onOpenEqualizer: () -> Unit,
    onOpenSpeed: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onCycleRotation: () -> Unit,
    onToggleExpand: () -> Unit,
    onToggleNightMode: () -> Unit,
    onCycleRepeat: () -> Unit,
    onCycleAbRepeat: () -> Unit,
    onToggleMirror: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Equalizer / Audio
        FrostedCircleButton(
            onClick = onOpenEqualizer,
            active = eqActive,
            contentDescription = "Equalizer and audio boost",
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
        }

        // 2. Speed pill (`1X`)
        FrostedPill(
            active = kotlin.math.abs(playbackSpeed - 1.0f) > 0.01f,
            horizontalPadding = 12.dp,
            verticalPadding = 0.dp,
            modifier = Modifier.size(width = 48.dp, height = 38.dp),
            onClick = onOpenSpeed,
        ) {
            Text(
                text = SpeedSteps.format(playbackSpeed),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
            )
        }

        // 3. Screenshot
        FrostedCircleButton(
            onClick = onTakeScreenshot,
            contentDescription = "Capture screenshot",
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }

        // 4. Background Play / Headphones
        FrostedCircleButton(
            onClick = onToggleBackgroundPlay,
            active = backgroundPlayEnabled,
            contentDescription = "Background play",
        ) {
            Icon(
                imageVector = Icons.Rounded.Headphones,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
        }

        // 5. Screen Rotation
        FrostedCircleButton(
            onClick = onCycleRotation,
            contentDescription = "Screen rotation",
        ) {
            Icon(
                imageVector = Icons.Rounded.ScreenRotation,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }

        // Expandable extra tools (Night mode, Loop, A–B, Mirror, Sleep timer)
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + expandHorizontally(tween(160)),
            exit = fadeOut(tween(120)) + shrinkHorizontally(tween(140)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FrostedCircleButton(
                    onClick = onToggleNightMode,
                    active = nightModeEnabled,
                    contentDescription = "Night mode",
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }

                FrostedCircleButton(
                    onClick = onCycleRepeat,
                    active = repeatMode != RepeatModeChoice.OFF,
                    contentDescription = "Loop mode",
                ) {
                    Icon(
                        imageVector = if (repeatMode == RepeatModeChoice.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }

                FrostedPill(
                    active = abRepeat.startMs != null,
                    horizontalPadding = 10.dp,
                    verticalPadding = 0.dp,
                    modifier = Modifier.size(width = 48.dp, height = 38.dp),
                    onClick = onCycleAbRepeat,
                ) {
                    Text(
                        text = when {
                            abRepeat.isActive -> "A-B"
                            abRepeat.startMs != null -> "A.."
                            else -> "A-B"
                        },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                FrostedCircleButton(
                    onClick = onToggleMirror,
                    active = mirrorEnabled,
                    contentDescription = "Mirror video",
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flip,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }

                FrostedCircleButton(
                    onClick = onOpenSleepTimer,
                    active = sleepActive,
                    contentDescription = "Sleep timer",
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // 6. Expand chevron (>)
        FrostedCircleButton(
            onClick = onToggleExpand,
            size = 34.dp,
            contentDescription = if (expanded) "Collapse tools" else "More tools",
        ) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
