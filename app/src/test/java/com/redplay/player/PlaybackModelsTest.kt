package com.redplay.player

import com.redplay.player.core.model.AbRepeatState
import com.redplay.player.core.model.AspectMode
import com.redplay.player.core.model.DecoderChoice
import com.redplay.player.core.model.SpeedSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackModelsTest {

    @Test
    fun speedSteps_containsExactSixSteps() {
        assertEquals(listOf(0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f), SpeedSteps.ALL)
    }

    @Test
    fun speedSteps_horizontalDragClampsCorrectly() {
        assertEquals(3, SpeedSteps.indexForHorizontalDelta(3, 0f, 100f))
        assertEquals(5, SpeedSteps.indexForHorizontalDelta(3, 500f, 100f))
        assertEquals(0, SpeedSteps.indexForHorizontalDelta(3, -500f, 100f))
        assertEquals(2, SpeedSteps.indexForHorizontalDelta(3, -120f, 100f))
        assertEquals(4, SpeedSteps.indexForHorizontalDelta(3, 120f, 100f))
    }

    @Test
    fun decoderChoice_cyclesHwPlusHwSw() {
        assertEquals(DecoderChoice.HW, DecoderChoice.HW_PLUS.next())
        assertEquals(DecoderChoice.SW, DecoderChoice.HW.next())
        assertEquals(DecoderChoice.HW_PLUS, DecoderChoice.SW.next())
    }

    @Test
    fun aspectMode_cyclesAllFourModes() {
        assertEquals(AspectMode.FILL, AspectMode.FIT.next())
        assertEquals(AspectMode.STRETCH, AspectMode.FILL.next())
        assertEquals(AspectMode.ORIGINAL, AspectMode.STRETCH.next())
        assertEquals(AspectMode.FIT, AspectMode.ORIGINAL.next())
    }

    @Test
    fun abRepeat_advancesSetAThenSetBThenClears() {
        val empty = AbRepeatState()
        assertFalse(empty.isActive)

        val setA = empty.advance(10_000L)
        assertEquals(10_000L, setA.startMs)
        assertNull(setA.endMs)
        assertFalse(setA.isActive)

        val setB = setA.advance(25_000L)
        assertEquals(10_000L, setB.startMs)
        assertEquals(25_000L, setB.endMs)
        assertTrue(setB.isActive)

        val cleared = setB.advance(30_000L)
        assertNull(cleared.startMs)
        assertNull(cleared.endMs)
        assertFalse(cleared.isActive)
    }
}
