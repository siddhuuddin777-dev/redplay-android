package com.redplay.player.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import com.redplay.player.core.model.SpeedSteps
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private enum class GestureKind {
    UNDECIDED,
    PINCH_ZOOM,
    LONG_PRESS_SPEED,
    HORIZONTAL_SEEK,
    VERTICAL_BRIGHTNESS,
    VERTICAL_VOLUME,
}

/**
 * Unified MX-Player gesture handler:
 * - Two-finger pinch-to-zoom & pan (cancels pending swipe-seek without jumping to 0).
 * - Single-finger long-press (320ms) → variable speed switcher (`0.5x` .. `3.0x`) with horizontal drag stepping.
 * - Left-half vertical swipe → Brightness (0–100%).
 * - Right-half vertical swipe → Volume (0–200% with LoudnessEnhancer boost).
 * - Horizontal swipe → Frame-accurate seek preview (never commits `0L` if duration is unknown or unmoved).
 * - Single-tap / Double-tap (left/right ±10s seek with accumulation).
 */
suspend fun PointerInputScope.detectPlayerGestures(
    isLocked: () -> Boolean,
    onLockedTap: () -> Unit,
    onSingleTap: () -> Unit,
    onDoubleTapSide: (side: Int) -> Unit,
    onLongPressSpeedStart: () -> Float, // returns initial hold speed
    onLongPressSpeedChange: (Float) -> Unit,
    onLongPressSpeedEnd: (finalSpeed: Float) -> Unit,
    onHorizontalSeekStart: () -> Long, // returns current positionMs
    onHorizontalSeekDelta: (targetMs: Long, deltaMs: Long) -> Unit,
    onHorizontalSeekEnd: (targetMs: Long) -> Unit,
    onHorizontalSeekCancel: () -> Unit,
    onBrightnessStart: () -> Float, // 0f..1f
    onBrightnessChange: (Float) -> Unit,
    onBrightnessEnd: () -> Unit,
    onVolumeStart: () -> Float, // 0f..maxFrac (1f..2f)
    onVolumeChange: (Float) -> Unit,
    onVolumeEnd: () -> Unit,
    onPinchTransform: (zoomFactor: Float, pan: Offset) -> Unit,
    getDurationMs: () -> Long,
    getMaxVolumeFrac: () -> Float,
    haptic: HapticFeedback,
) {
    val touchSlop = viewConfiguration.touchSlop
    val longPressMs = 320L
    val doubleTapTimeoutMs = 240L
    var lastTapTime = 0L
    var lastTapSide = 0

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.isConsumed) return@awaitEachGesture

        if (isLocked()) {
            var moved = false
            do {
                val ev = awaitPointerEvent()
                if (ev.changes.any { (it.position - down.position).getDistance() > touchSlop }) {
                    moved = true
                }
            } while (ev.changes.any { it.pressed })
            if (!moved) onLockedTap()
            return@awaitEachGesture
        }

        val width = size.width.toFloat().coerceAtLeast(1f)
        val height = size.height.toFloat().coerceAtLeast(1f)
        val startPos = down.position
        val startXFraction = startPos.x / width
        var kind = GestureKind.UNDECIDED

        var seekStartMs = 0L
        var seekTargetMs = 0L
        var seekDidMove = false
        var startBrightness = 0.5f
        var startVolumeFrac = 0.5f
        var speedStartIndex = SpeedSteps.ALL.indexOf(2.0f).coerceAtLeast(0)
        var currentStepIndex = speedStartIndex
        val stepWidthPx = (width * 0.085f).coerceAtLeast(60f)

        // Phase 1: Wait up to longPressMs to distinguish tap, drag, pinch, or long-press speed.
        val phase1Result = withTimeoutOrNull(longPressMs) {
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.any { it.isConsumed }) {
                    return@withTimeoutOrNull "consumed"
                }
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    kind = GestureKind.PINCH_ZOOM
                    return@withTimeoutOrNull "pinch"
                }
                if (pressed.isEmpty()) {
                    return@withTimeoutOrNull "up"
                }
                val change = pressed.first()
                val delta = change.position - startPos
                if (abs(delta.x) > touchSlop || abs(delta.y) > touchSlop) {
                    kind = if (abs(delta.x) > abs(delta.y) * 1.15f) {
                        if (getDurationMs() > 0L) GestureKind.HORIZONTAL_SEEK else return@withTimeoutOrNull "consumed"
                    } else if (startXFraction < 0.5f) {
                        GestureKind.VERTICAL_BRIGHTNESS
                    } else {
                        GestureKind.VERTICAL_VOLUME
                    }
                    return@withTimeoutOrNull "drag"
                }
            }
        }

        when (phase1Result) {
            "consumed" -> return@awaitEachGesture

            "up" -> {
                val now = System.currentTimeMillis()
                val side = when {
                    startXFraction < 0.36f -> -1
                    startXFraction > 0.64f -> 1
                    else -> 0
                }
                if (side != 0 && side == lastTapSide && (now - lastTapTime) <= doubleTapTimeoutMs) {
                    lastTapTime = now
                    onDoubleTapSide(side)
                } else {
                    lastTapTime = now
                    lastTapSide = side
                    onSingleTap()
                }
                return@awaitEachGesture
            }

            null -> {
                kind = GestureKind.LONG_PRESS_SPEED
                val initialSpeed = onLongPressSpeedStart()
                speedStartIndex = SpeedSteps.ALL.indexOfFirst { abs(it - initialSpeed) < 0.05f }
                    .takeIf { it >= 0 } ?: 3
                currentStepIndex = speedStartIndex
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }

            "drag" -> {
                when (kind) {
                    GestureKind.HORIZONTAL_SEEK -> {
                        seekStartMs = onHorizontalSeekStart()
                        seekTargetMs = seekStartMs
                    }
                    GestureKind.VERTICAL_BRIGHTNESS -> startBrightness = onBrightnessStart()
                    GestureKind.VERTICAL_VOLUME -> startVolumeFrac = onVolumeStart()
                    else -> Unit
                }
            }

            "pinch" -> Unit
        }

        // Phase 2: Stream pointer updates until all fingers lift.
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break

            if (pressed.size >= 2 && kind != GestureKind.PINCH_ZOOM) {
                when (kind) {
                    GestureKind.LONG_PRESS_SPEED -> onLongPressSpeedEnd(SpeedSteps.ALL[currentStepIndex])
                    GestureKind.HORIZONTAL_SEEK -> onHorizontalSeekCancel()
                    GestureKind.VERTICAL_BRIGHTNESS -> onBrightnessEnd()
                    GestureKind.VERTICAL_VOLUME -> onVolumeEnd()
                    else -> Unit
                }
                kind = GestureKind.PINCH_ZOOM
            }

            when (kind) {
                GestureKind.PINCH_ZOOM -> {
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    if (event.calculateCentroid(useCurrent = true) != Offset.Unspecified) {
                        onPinchTransform(zoom, pan)
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }

                GestureKind.LONG_PRESS_SPEED -> {
                    val change = pressed.first()
                    val deltaX = change.position.x - startPos.x
                    val newIndex = SpeedSteps.indexForHorizontalDelta(
                        startIndex = speedStartIndex,
                        deltaPx = deltaX,
                        stepWidthPx = stepWidthPx,
                    )
                    if (newIndex != currentStepIndex) {
                        currentStepIndex = newIndex
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLongPressSpeedChange(SpeedSteps.ALL[newIndex])
                    }
                    change.consume()
                }

                GestureKind.HORIZONTAL_SEEK -> {
                    val change = pressed.first()
                    val deltaX = change.position.x - startPos.x
                    val duration = getDurationMs()
                    if (duration > 0L) {
                        val spanMs = minOf(maxOf(duration, 10_000L), 120_000L).toFloat()
                        val deltaMs = ((deltaX / width) * spanMs).toLong()
                        seekTargetMs = (seekStartMs + deltaMs).coerceIn(0L, duration)
                        seekDidMove = true
                        onHorizontalSeekDelta(seekTargetMs, seekTargetMs - seekStartMs)
                    }
                    change.consume()
                }

                GestureKind.VERTICAL_BRIGHTNESS -> {
                    val change = pressed.first()
                    val deltaY = startPos.y - change.position.y
                    val changeFrac = deltaY / (height * 0.65f)
                    onBrightnessChange((startBrightness + changeFrac).coerceIn(0.01f, 1.0f))
                    change.consume()
                }

                GestureKind.VERTICAL_VOLUME -> {
                    val change = pressed.first()
                    val deltaY = startPos.y - change.position.y
                    val maxVol = getMaxVolumeFrac()
                    val changeFrac = (deltaY / (height * 0.65f)) * maxVol
                    onVolumeChange((startVolumeFrac + changeFrac).coerceIn(0f, maxVol))
                    change.consume()
                }

                GestureKind.UNDECIDED -> Unit
            }
        }

        // Phase 3: Finalize active gesture cleanly.
        when (kind) {
            GestureKind.LONG_PRESS_SPEED -> onLongPressSpeedEnd(SpeedSteps.ALL[currentStepIndex])
            GestureKind.HORIZONTAL_SEEK -> {
                if (seekDidMove && getDurationMs() > 0L) {
                    onHorizontalSeekEnd(seekTargetMs)
                } else {
                    onHorizontalSeekCancel()
                }
            }
            GestureKind.VERTICAL_BRIGHTNESS -> onBrightnessEnd()
            GestureKind.VERTICAL_VOLUME -> onVolumeEnd()
            else -> Unit
        }
    }
}
