package com.redplay.player.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.model.LongPressSpeedBehavior
import com.redplay.player.core.model.SpeedSteps
import com.redplay.player.core.util.Formatters
import com.redplay.player.ui.theme.RedPlayColors

/**
 * Floating red speed pill shown at the top during long-press variable speed gestures.
 * Displays active speed plus the full 6-step strip (`0.5x` .. `3.0x`).
 */
@Composable
fun LongPressSpeedHud(
    visible: Boolean,
    selectedSpeed: Float,
    behavior: LongPressSpeedBehavior,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(120)),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(RedPlayColors.AccentRed)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = SpeedSteps.formatLower(selectedSpeed),
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Text(
                    text = if (behavior == LongPressSpeedBehavior.DRAG_LOCK) "Release to lock" else "Slide to change",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(RedPlayColors.FrostedTint)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeedSteps.ALL.forEach { step ->
                    val isSelected = kotlin.math.abs(step - selectedSpeed) < 0.01f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) RedPlayColors.AccentRed else Color.Transparent)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = SpeedSteps.formatLower(step),
                            style = TextStyle(
                                color = if (isSelected) Color.White else RedPlayColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** Compact floating pill for Brightness (left swipe) or Volume up to 200% (right swipe). */
@Composable
fun VerticalLevelHud(
    visible: Boolean,
    isVolume: Boolean,
    percent: Int,
    maxPercent: Int = if (isVolume) 200 else 100,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(90)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        val fraction = (percent.toFloat() / maxPercent.toFloat()).coerceIn(0f, 1f)
        val isBoosted = isVolume && percent > 100
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(RedPlayColors.FrostedTint)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = when {
                    !isVolume -> Icons.Rounded.BrightnessHigh
                    percent == 0 -> Icons.AutoMirrored.Rounded.VolumeMute
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                },
                contentDescription = null,
                tint = if (isBoosted) RedPlayColors.AccentRed else Color.White,
                modifier = Modifier.size(20.dp),
            )
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x40FFFFFF)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(96.dp * fraction)
                        .clip(RoundedCornerShape(50))
                        .background(RedPlayColors.AccentRed),
                )
            }
            Text(
                text = "$percent%",
                style = TextStyle(
                    color = if (isBoosted) RedPlayColors.AccentRed else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

/** Center preview pill shown during horizontal swipe seek (`+00:15` / `01:24:10`). */
@Composable
fun SeekPreviewHud(
    visible: Boolean,
    deltaMs: Long,
    targetPositionMs: Long,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(80)),
        exit = fadeOut(tween(150)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(RedPlayColors.FrostedTint)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = Formatters.formatSeekDelta(deltaMs),
                style = TextStyle(
                    color = RedPlayColors.AccentRed,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = Formatters.formatDurationFull(targetPositionMs),
                style = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

/** Minimal left/right ripple overlay on double-tap seek (`-10s` / `+10s`). */
@Composable
fun DoubleTapRippleOverlay(
    side: Int, // -1 left, +1 right, 0 hidden
    accumulatedSeconds: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = side < 0,
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(190.dp)
                    .clip(RoundedCornerShape(topEnd = 120.dp, bottomEnd = 120.dp))
                    .background(Color(0x55121212)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = null,
                        tint = RedPlayColors.AccentRed,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "-${accumulatedSeconds}s",
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = side > 0,
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(190.dp)
                    .clip(RoundedCornerShape(topStart = 120.dp, bottomStart = 120.dp))
                    .background(Color(0x55121212)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = RedPlayColors.AccentRed,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "+${accumulatedSeconds}s",
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }
    }
}

/** Brief status feedback toast pill (`HW+`, `Auto-switched to SW`, `Fit`, `Screenshot saved`). */
@Composable
fun StatusToastPill(
    message: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        if (message != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(RedPlayColors.FrostedTint)
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            ) {
                Text(
                    text = message,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** Floating unlock button shown when the player controls are locked. */
@Composable
fun LockUnlockPill(
    visible: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(RedPlayColors.FrostedTint)
                .clickable(onClick = onUnlock)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Unlock screen",
                tint = RedPlayColors.AccentRed,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Locked • Tap to unlock",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
