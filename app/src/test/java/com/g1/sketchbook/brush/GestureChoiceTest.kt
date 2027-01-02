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
        assertFalse(GestureAction.SATURATION.fits(GestureMotion.TAP))
        assertFalse(GestureAction.BRIGHTNESS.fits(GestureMotion.TAP))
        for (m in GestureMotion.entries - GestureMotion.TAP) assertTrue(GestureAction.SIZE.fits(m))
        assertTrue(GestureAction.BRUSHES.fits(GestureMotion.TAP))
    }

    @Test
    fun brightnessGrowsToTheLeftAndTheRestToTheRight() {
        for (a in GestureAction.entries.filter { it.adjusts }) {
            val right = a.pull(10f, 0f)
            if (a == GestureAction.BRIGHTNESS) assertTrue(right < 0f) else assertTrue(right > 0f)
            assertTrue(a.pull(0f, -10f) > 0f)   // 위로 밀면 모두 커진다
        }
    }

    @Test
    fun colorsSurviveTheRoundTrip() {
        for (c in listOf(0xFF1E2D4CL, 0xFFFF0000L, 0xFF00FF00L, 0xFF0000FFL, 0xFFE3B7B7L, 0xFFFF00FFL, 0xFF808080L, 0xFF000000L, 0xFFFFFFFFL))
            assertEquals(c, hsvOf(c).toColor())
    }

    @Test
    fun hueIsRememberedThroughGrayAndBlack() {
        for (color in listOf(0xFF1E2D4CL, 0xFFFF0000L)) for (action in listOf(GestureAction.SATURATION, GestureAction.BRIGHTNESS)) {
            val hud = GestureHud()
            hud.take(color)
            val before = hud.tint
            hud.tint = before.with(action, -1f)
            hud.take(hud.tint.toColor())   // 손을 뗐다가 다시 시작
            assertEquals(before.hue, hud.tint.hue)
            assertEquals(color, hud.tint.with(action, if (action == GestureAction.SATURATION) before.sat else before.value).toColor())
        }
    }

    @Test
    fun grayHasNoSaturationToRaiseButCanBeBrightened() {
        assertEquals(0xFF808080L, hsvOf(0xFF808080L).with(GestureAction.SATURATION, 1f).toColor())
        assertEquals(0xFFFFFFFFL, hsvOf(0xFF000000L).with(GestureAction.BRIGHTNESS, 2f).toColor())
    }

    @Test
    fun hueGoesAroundAndLeavesGrayAlone() {
        assertFalse(GestureAction.HUE.fits(GestureMotion.TAP))
        val red = hsvOf(0xFFFF0000L)
        assertEquals(0xFF00FF00L, red.with(GestureAction.HUE, 1f / 3f).toColor())
        assertEquals(0xFF0000FFL, red.with(GestureAction.HUE, -1f / 3f).toColor())   // 빨강에서 왼쪽으로 밀면 파랑 쪽
        assertEquals(red.toColor(), red.with(GestureAction.HUE, 2f).toColor())
        assertEquals(0xFF808080L, hsvOf(0xFF808080L).with(GestureAction.HUE, 0.4f).toColor())
    }

    @Test
    fun draggedLayerLandsOnTheNearestRowAndStaysInTheList() {
        assertEquals(0, layerSteps(-29f, 66f, 0, 3)); assertEquals(1, layerSteps(-40f, 66f, 0, 3)); assertEquals(2, layerSteps(-400f, 66f, 0, 3))
        assertEquals(0, layerSteps(400f, 66f, 0, 3)); assertEquals(-1, layerSteps(66f, 66f, 1, 3)); assertEquals(0, layerSteps(50f, 0f, 1, 3))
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
