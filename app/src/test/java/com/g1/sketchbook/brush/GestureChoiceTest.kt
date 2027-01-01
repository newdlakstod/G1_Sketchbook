package com.g1.sketchbook.brush

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureChoiceTest {
    @Test
    fun adjustingActionsNeedMovement() {
        assertFalse(GestureAction.SIZE.fits(GestureMotion.TAP))
        assertFalse(GestureAction.OPACITY.fits(GestureMotion.TAP))
        for (m in GestureMotion.entries - GestureMotion.TAP) assertTrue(GestureAction.SIZE.fits(m))
        assertTrue(GestureAction.BRUSHES.fits(GestureMotion.TAP))
    }

    @Test
    fun sizeSurvivesTheRoundTripAndStaysInRange() {
        for (type in BrushType.entries) {
            val range = brushSizeRange(type)
            val middle = (range.start + range.endInclusive) / 2f
            assertEquals(middle, fractionToSize(sizeToFraction(middle, range), range), 0.01f)
            assertEquals(range.endInclusive, fractionToSize(3f, range), 0.01f)
            assertEquals(range.start, fractionToSize(-3f, range), 0.01f)
        }
    }
}
