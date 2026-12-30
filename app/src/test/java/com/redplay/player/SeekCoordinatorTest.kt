package com.redplay.player

import com.redplay.player.core.util.SeekCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekCoordinatorTest {

    @Test
    fun `clampTargetMs never collapses positive target to zero when ExoPlayer duration is unset`() {
        val coord = SeekCoordinator()
        val timeUnset = Long.MIN_VALUE + 1L

        // Player duration unset, fallback known
        assertEquals(
            3_242_000L,
            coord.clampTargetMs(targetMs = 3_242_000L, playerDurationMs = timeUnset, fallbackDurationMs = 5_400_000L),
        )
        // Both unset -> preserve positive user target instead of snapping to 0
        assertEquals(
            3_242_000L,
            coord.clampTargetMs(targetMs = 3_242_000L, playerDurationMs = 0L, fallbackDurationMs = 0L),
        )
        // Known duration clamps upper bound cleanly
        assertEquals(
            5_400_000L,
            coord.clampTargetMs(targetMs = 6_000_000L, playerDurationMs = 5_400_000L, fallbackDurationMs = 0L),
        )
        // Negative target clamps to zero
        assertEquals(
            0L,
            coord.clampTargetMs(targetMs = -5_000L, playerDurationMs = 5_400_000L, fallbackDurationMs = 0L),
        )
    }

    @Test
    fun `polling pauses during user drag and ignores stale 0L during post-seek grace window`() {
        val coord = SeekCoordinator(defaultGraceMs = 1_500L, settleToleranceMs = 3_000L)

        coord.beginUserSeek()
        assertTrue(coord.isUserSeeking)
        assertNull(coord.onPolledPosition(positionMs = 10_000L, playbackEnded = false, nowMs = 1_000L))

        // Commit 00:54:02 BEFORE ending drag
        val clamped = coord.clampTargetMs(3_242_000L, 5_400_000L, 5_400_000L)
        coord.registerCommittedSeek(clamped, nowMs = 1_000L)
        coord.finishUserSeek()
        assertFalse(coord.isUserSeeking)

        // Spurious 0L or stale pre-seek position inside grace window must be ignored
        assertNull(coord.onPolledPosition(positionMs = 0L, playbackEnded = false, nowMs = 1_200L))
        assertNull(coord.onPolledPosition(positionMs = 12_000L, playbackEnded = false, nowMs = 1_400L))
        assertNull(coord.onSeekDiscontinuity(newPositionMs = 0L, nowMs = 1_300L))

        // Decoder lands near target keyframe -> accepted & clears pending
        assertEquals(3_241_200L, coord.onPolledPosition(positionMs = 3_241_200L, playbackEnded = false, nowMs = 1_500L))
        assertNull(coord.pendingTargetMs)
    }

    @Test
    fun `grace window expires cleanly so legitimate later positions update`() {
        val coord = SeekCoordinator(defaultGraceMs = 1_500L, settleToleranceMs = 3_000L)
        coord.registerCommittedSeek(clampedTargetMs = 120_000L, nowMs = 10_000L)
        assertNull(coord.onPolledPosition(positionMs = 5_000L, playbackEnded = false, nowMs = 11_000L))
        assertEquals(5_000L, coord.onPolledPosition(positionMs = 5_000L, playbackEnded = false, nowMs = 11_600L))
        assertNull(coord.pendingTargetMs)
    }

    @Test
    fun `rapid relative double-taps accumulate from pending target instead of stale player position`() {
        val coord = SeekCoordinator(defaultGraceMs = 1_500L)
        coord.registerCommittedSeek(clampedTargetMs = 100_000L, nowMs = 1_000L)

        // Second +10s tap arrives 250ms later while player.currentPosition is still 90s
        val base = coord.basePositionForRelativeSeek(playerCurrentPosMs = 90_000L, nowMs = 1_250L)
        assertEquals(100_000L, base)
        coord.registerCommittedSeek(clampedTargetMs = base + 10_000L, nowMs = 1_250L)
        assertEquals(110_000L, coord.pendingTargetMs)

        // After grace window expires, uses live player position
        assertEquals(115_000L, coord.basePositionForRelativeSeek(playerCurrentPosMs = 115_000L, nowMs = 5_000L))
    }

    @Test
    fun `seek discontinuity accepts real landed position and clears pending target`() {
        val coord = SeekCoordinator(defaultGraceMs = 1_500L)
        coord.registerCommittedSeek(clampedTargetMs = 500_000L, nowMs = 2_000L)
        assertEquals(498_500L, coord.onSeekDiscontinuity(newPositionMs = 498_500L, nowMs = 2_200L))
        assertNull(coord.pendingTargetMs)
    }
}
