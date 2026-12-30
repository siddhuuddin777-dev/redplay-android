package com.redplay.player.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.util.Formatters
import com.redplay.player.ui.theme.RedPlayColors

/**
 * Classic MX Player bottom control bar:
 * - Full-width crisp Red (#FF2A3C) seekbar with tabular `tnum` HH:MM:SS timestamps left & right.
 * - Far left: Lock screen button.
 * - Center: Previous | Play/Pause | Next.
 * - Far right: Aspect Ratio / Zoom fit + PiP (Picture-in-Picture).
 */
@Composable
fun PlayerBottomBar(
    positionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onSeek: (Long, Boolean) -> Unit,
    onLock: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleAspect: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    val activeFraction = if (isDragging) {
        dragFraction
    } else if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val bufferedFraction = if (durationMs > 0L) {
        (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val displayedPositionMs = if (isDragging) (dragFraction * durationMs).toLong() else positionMs
    val tabularStyle = remember {
        TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            fontFeatureSettings = "tnum",
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x88000000), Color(0xEB000000)),
                ),
            )
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
    ) {
        // Timestamps + Full-width crisp Red seekbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = Formatters.formatDurationFull(displayedPositionMs),
                style = tabularStyle,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .padding(horizontal = 12.dp)
                    .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(durationMs) {
                        detectTapGestures { offset ->
                            if (durationMs > 0L) {
                                val f = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                onSeek((f * durationMs).toLong(), true)
                            }
                        }
                    }
                    .pointerInput(durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (durationMs > 0L) {
                                    isDragging = true
                                    dragFraction = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                }
                            },
                            onDragEnd = {
                                if (isDragging && durationMs > 0L) {
                                    onSeek((dragFraction * durationMs).toLong(), true)
                                }
                                isDragging = false
                            },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (durationMs > 0L) {
                                    dragFraction = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
                    val trackHeight = if (isDragging) 4.dp.toPx() else 3.dp.toPx()
                    val yCenter = size.height / 2f
                    val top = yCenter - trackHeight / 2f
                    val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                    // Base track
                    drawRoundRect(
                        color = Color(0x4DFFFFFF),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, trackHeight),
                        cornerRadius = radius,
                    )

                    // Buffered track (for HLS / network streams)
                    if (bufferedFraction > 0f) {
                        drawRoundRect(
                            color = Color(0x73FFFFFF),
                            topLeft = Offset(0f, top),
                            size = Size(size.width * bufferedFraction, trackHeight),
                            cornerRadius = radius,
                        )
                    }

                    // Active Red (#FF2A3C) track
                    val activeWidth = (size.width * activeFraction).coerceAtLeast(0f)
                    if (activeWidth > 0f) {
                        drawRoundRect(
                            color = RedPlayColors.AccentRed,
                            topLeft = Offset(0f, top),
                            size = Size(activeWidth, trackHeight),
                            cornerRadius = radius,
                        )
                    }

                    // Crisp Red thumb (no shiny halo)
                    val thumbRadius = if (isDragging) 8.dp.toPx() else 6.dp.toPx()
                    drawCircle(
                        color = RedPlayColors.AccentRed,
                        radius = thumbRadius,
                        center = Offset(activeWidth.coerceIn(0f, size.width), yCenter),
                    )
                }
            }

            Text(
                text = Formatters.formatDurationFull(durationMs),
                style = tabularStyle.copy(color = RedPlayColors.TextSecondary),
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Bottom control row: Lock (left) | Prev Play/Pause Next (center) | Aspect + PiP (right)
        Box(modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = onLock,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(42.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = "Lock controls",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }

            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevious,
                    enabled = hasPrevious || positionMs > 4_000L,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous video",
                        tint = if (hasPrevious || positionMs > 4_000L) Color.White else Color(0x55FFFFFF),
                        modifier = Modifier.size(30.dp),
                    )
                }

                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(50.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp),
                    )
                }

                IconButton(
                    onClick = onNext,
                    enabled = hasNext,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next video",
                        tint = if (hasNext) Color.White else Color(0x55FFFFFF),
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCycleAspect, modifier = Modifier.size(42.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.AspectRatio,
                        contentDescription = "Aspect ratio",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))

                IconButton(onClick = onEnterPip, modifier = Modifier.size(42.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = "Picture-in-picture",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}
