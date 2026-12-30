package com.redplay.player.core.util

import kotlin.math.abs

/**
 * Pure, unit-testable state machine coordinating seekbar dragging, swipe seeking,
 * rapid double-tap accumulation, and post-seek grace windows so periodic player polling
 * or transient `0L` discontinuity callbacks never snap the UI back to `00:00:00`.
 */
class SeekCoordinator(
    private val defaultGraceMs: Long = 1_500L,
    private val settleToleranceMs: Long = 3_000L,
) {
    var isUserSeeking: Boolean = false
        private set

    var pendingTargetMs: Long? = null
        private set

    private var graceUntilMs: Long = 0L

    fun beginUserSeek() {
        isUserSeeking = true
    }

    fun cancelUserSeek() {
        isUserSeeking = false
    }

    /**
     * Computes a safe clamped seek target without ever collapsing a positive target to `0L`
     * when `ExoPlayer.duration` is `C.TIME_UNSET` (`< 0`) or `0L`.
     */
    fun clampTargetMs(
        targetMs: Long,
        playerDurationMs: Long,
        fallbackDurationMs: Long,
    ): Long {
        val safeTarget = targetMs.coerceAtLeast(0L)
        val safeDuration = maxOf(
            if (playerDurationMs > 0L) playerDurationMs else 0L,
            if (fallbackDurationMs > 0L) fallbackDurationMs else 0L,
        )
        return if (safeDuration > 0L) safeTarget.coerceIn(0L, safeDuration) else safeTarget
    }

    /**
     * Records a committed seek target and activates the post-seek grace period.
     * Caller should invoke `player.seekTo(clamped)` **before** calling [finishUserSeek].
     */
    fun registerCommittedSeek(
        clampedTargetMs: Long,
        nowMs: Long,
        graceMs: Long = defaultGraceMs,
    ) {
        pendingTargetMs = clampedTargetMs.coerceAtLeast(0L)
        graceUntilMs = nowMs + graceMs
    }

    /** Clears the active drag flag after `player.seekTo(...)` has been dispatched. */
    fun finishUserSeek() {
        isUserSeeking = false
    }

    /** Clears any pending seek grace state (e.g., on media item transition or release). */
    fun reset() {
        isUserSeeking = false
        pendingTargetMs = null
        graceUntilMs = 0L
    }

    /** Returns the base timestamp to use for relative seeks (`±10s`) so rapid double-taps accumulate. */
    fun basePositionForRelativeSeek(playerCurrentPosMs: Long, nowMs: Long): Long {
        val pending = pendingTargetMs
        return if (pending != null && nowMs < graceUntilMs) {
            pending
        } else {
            playerCurrentPosMs.coerceAtLeast(0L)
        }
    }

    /**
     * Decides whether a polled `player.currentPosition` should update UI state.
     * Returns `null` when polling is paused or reporting a stale/transient position during grace.
     */
    fun onPolledPosition(
        positionMs: Long,
        playbackEnded: Boolean,
        nowMs: Long,
    ): Long? {
        if (isUserSeeking) return null
        val safePos = positionMs.coerceAtLeast(0L)
        val target = pendingTargetMs ?: return safePos

        if (playbackEnded) {
            pendingTargetMs = null
            graceUntilMs = 0L
            return safePos
        }

        if (nowMs >= graceUntilMs) {
            pendingTargetMs = null
            graceUntilMs = 0L
            return safePos
        }

        if (abs(safePos - target) <= settleToleranceMs) {
            pendingTargetMs = null
            graceUntilMs = 0L
            return safePos
        }

        // Ignore transient 0L or pre-seek stale timestamps while decoder catches up to the keyframe
        return null
    }

    /**
     * Filters `onPositionDiscontinuity` callbacks for seek reasons so spurious `0L`
     * flashes inside the grace window do not overwrite the committed target.
     */
    fun onSeekDiscontinuity(
        newPositionMs: Long,
        nowMs: Long,
    ): Long? {
        if (isUserSeeking) return null
        val safePos = newPositionMs.coerceAtLeast(0L)
        val target = pendingTargetMs ?: return safePos

        if (nowMs < graceUntilMs && target > 2_000L && safePos < 2_000L) {
            return null
        }

        pendingTargetMs = null
        graceUntilMs = 0L
        return safePos
    }
}
