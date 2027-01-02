package com.g1.sketchbook.brush

import com.g1.sketchbook.brush.FingerGestures.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerGesturesTest {
    private fun gestures(vararg on: Pair<Int, GestureMotion>) = FingerGestures(20f, 50f) { n, m -> (n to m) in on }

    /** 손가락이 차례로 닿는다. */
    private fun FingerGestures.land(count: Int, at: Long = 0) { for (n in 2..count) down(n, 100f, 100f, 80f, at + (n - 2) * 40) }

    @Test
    fun everyDirectionWorksForEveryFingerCount() {
        val ways = mapOf(GestureMotion.LEFT to (-60f to 5f), GestureMotion.RIGHT to (60f to 5f), GestureMotion.UP to (5f to -60f), GestureMotion.DOWN to (5f to 60f))
        for (n in GestureFingers) for ((way, d) in ways) {
            val g = gestures(n to way)
            g.land(n)
            assertNull(g.move(100f + d.first * 0.5f, 100f + d.second * 0.5f, 80f, false))
            assertEquals("$n $way", way, g.move(100f + d.first, 100f + d.second, 80f, false))
            assertNull("한 번만 실행", g.move(100f + d.first * 3, 100f + d.second * 3, 80f, false))
            assertNull(g.up(n, 300))
        }
    }

    @Test
    fun tapAndHoldUseTheLargestFingerCount() {
        val tap = gestures(2 to GestureMotion.TAP, 3 to GestureMotion.TAP)
        tap.land(3)
        assertEquals(GestureMotion.TAP, tap.up(3, 200))
        assertEquals(3, tap.fingers)
        assertNull("남은 손가락은 두 손가락 터치가 아니다", tap.up(2, 220))

        val hold = gestures(4 to GestureMotion.HOLD, 4 to GestureMotion.TAP)
        hold.land(4)
        assertEquals(GestureMotion.HOLD, hold.hold())
        assertNull(hold.up(4, 500))
    }

    @Test
    fun movingCancelsTapAndHold() {
        val g = gestures(2 to GestureMotion.TAP, 2 to GestureMotion.HOLD, 2 to GestureMotion.LEFT)
        g.land(2)
        g.move(70f, 100f, 80f, false)
        assertNull(g.hold())
        assertNull(g.up(2, 200))
    }

    @Test
    fun pinchAndZoomedPanStayWithTheCanvas() {
        val pinch = gestures(2 to GestureMotion.LEFT)
        pinch.land(2)
        pinch.move(95f, 100f, 130f, false)
        assertEquals(Phase.CANVAS, pinch.phase)

        val pan = gestures(2 to GestureMotion.LEFT)
        pan.land(2)
        assertNull(pan.move(30f, 100f, 80f, true))
        assertEquals(Phase.CANVAS, pan.phase)

        val free = gestures()
        free.land(2)
        free.move(30f, 100f, 80f, false)
        assertEquals("기능이 없으면 화면 이동", Phase.CANVAS, free.phase)
    }

    @Test
    fun lateFingerTurnsAnAccidentalZoomIntoASwipe() {
        val g = gestures(3 to GestureMotion.LEFT)
        g.down(2, 100f, 100f, 80f, 0)
        g.move(70f, 100f, 80f, false)
        assertEquals(Phase.CANVAS, g.phase)
        assertTrue("살짝 움직인 화면을 되돌린다", g.down(3, 80f, 100f, 80f, 120))
        assertEquals(GestureMotion.LEFT, g.move(20f, 100f, 80f, false))

        val zooming = gestures(3 to GestureMotion.LEFT)
        zooming.down(2, 100f, 100f, 80f, 0)
        zooming.move(100f, 100f, 160f, false)
        assertFalse(zooming.down(3, 80f, 100f, 80f, 900))
        assertNull(zooming.move(0f, 100f, 80f, false))
        assertEquals(Phase.CANVAS, zooming.phase)
    }

    @Test
    fun pinchCanStartAgainWhileOneFingerStays() {
        val g = gestures(2 to GestureMotion.TAP)
        g.land(2)
        g.move(100f, 100f, 160f, false)
        g.up(2, 500)
        assertEquals(Phase.IDLE, g.phase)
        g.down(2, 100f, 100f, 80f, 900)
        assertEquals(GestureMotion.TAP, g.up(2, 1000))
    }

    @Test
    fun tapsWorkSoonAfterThePenLeaves() {
        assertEquals("쓰다 잠깐 뗀 사이", HandUse.NONE, handNearPen(1100, 1000, 1000, false))
        assertEquals("펜을 떼고 바로 되돌리기", HandUse.TAPS, handNearPen(1400, 1000, 1000, false))
        assertEquals("펜이 떠 있는 동안", HandUse.TAPS, handNearPen(5000, 4990, 1000, false))
        assertEquals("펜이 닿아 있는 동안", HandUse.NONE, handNearPen(5000, 4000, 1000, true))
        assertEquals(HandUse.ALL, handNearPen(1700, 1000, 1000, false))
        assertEquals(HandUse.ALL, handNearPen(9000, 1000, 0, true))
    }

    @Test
    fun pressureOnlyNarrowsTheLine() {
        assertEquals(1f, pressWidth(0.5f), 0f)
        assertEquals(1f, pressWidth(1f), 0f)
        assertTrue(pressWidth(0.1f) < 0.5f)
    }
}
