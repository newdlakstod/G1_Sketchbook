package com.g1.sketchbook.sketchbook

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoverEditSelectionTest {
    @Test
    fun pickingAColorTakesThePhotoOff() {
        val picked = CoverEditSelection(color = 0xFF112233).withColor(0xFF445566)

        assertEquals(0xFF445566, picked.color)
        assertTrue(picked.removeCover)
    }

    @Test
    fun pickingAnImageAfterAColorKeepsTheImageAndTheColor() {
        val image = CoverEditSelection(color = null).withColor(0xFF445566).imageApplied()

        assertFalse(image.removeCover)
        assertEquals(0xFF445566, image.color)
        assertTrue(image.requestImageRemoval().removeCover)
    }
}
