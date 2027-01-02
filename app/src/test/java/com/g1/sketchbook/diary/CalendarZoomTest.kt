package com.g1.sketchbook.diary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarZoomTest {
    private fun space(month: Int) = CalendarSpace(
        YearLayout(2026, 1000f, 1700f, 3), 40f, 150f, YearLayout(2026, 1000f, 1700f, 2, first = month / 6 * 6, count = 6), 40f, 160f,
        Box4(60f, 800f, 960f, 900f), 1080f, 1900f,
    )

    @Test
    fun theMonthFitsEachLevel() {
        for (m in 0..11) {
            val s = space(m)
            for (page in listOf(s.half, s.year)) {
                val month = s.place(page, m, 1, 0f)
                val sunday = (1..7).first { page.cell(m, it).left == page.label(m).left }
                assertEquals(60f, month.map(page.cell(m, sunday)).left, 0.5f)
                assertEquals(960f / 7, month.map(page.cell(m, 9)).width, 0.5f)
                val last = month.map(page.cell(m, page.days(m)))
                assertTrue(last.top + last.height <= 1700.5f)
            }
            val h = s.half.cell(m, 10)
            val atHalf = s.place(s.half, m, 1, 1f).map(h)
            assertEquals(40f + h.left, atHalf.left, 0.5f)
            assertEquals(160f + h.top, atHalf.top, 0.5f)
            val y = s.year.cell(m, 10)
            val atYear = s.place(s.year, m, 1, 2f).map(y)
            assertEquals(40f + y.left, atYear.left, 0.5f)
            assertEquals(150f + y.top, atYear.top, 0.5f)
        }
    }

    @Test
    fun halfYearHoldsSixMonthsLargerThanTheYear() {
        val s = space(8)
        assertEquals(6..11, s.half.months)
        assertTrue(s.half.height <= 1701f && s.half.cellWidth > s.year.cellWidth * 1.4f)
    }

    @Test
    fun zoomingMovesSteadilyAndBothPagesAgree() {
        for (m in listOf(0, 3, 4, 7, 11)) {
            val s = space(m)
            var before = s.place(s.year, m, 12, -1f).map(s.year.cell(m, 12))
            for (i in -99..200) {
                val now = s.place(s.year, m, 12, i / 100f).map(s.year.cell(m, 12))
                val other = s.place(s.half, m, 12, i / 100f).map(s.half.cell(m, 12))
                assertEquals(now.centerX, other.centerX, 0.5f)
                assertEquals(now.centerY, other.centerY, 0.5f)
                assertTrue("$i", now.width < before.width && before.width / now.width < 1.05f)
                assertTrue("$i", kotlin.math.abs(now.centerX - before.centerX) < 30f && kotlin.math.abs(now.centerY - before.centerY) < 30f)
                before = now
            }
        }
    }

    @Test
    fun aDayGrowsIntoTheMiddleOfTheScreen() {
        val s = space(7)
        val c = s.place(s.half, 7, 30, -1f).map(s.half.cell(7, 30))
        assertEquals(540f, c.centerX, 0.5f)
        assertEquals(950f, c.centerY, 0.5f)
        assertTrue(c.width <= 1080f && c.height <= 1900f)
    }

    @Test
    fun touchFindsTheDayAndTheMonth() {
        val s = space(9)
        for (d in listOf(1, 14, 31)) {
            val c = s.place(s.half, 9, 1, 0f).map(s.half.cell(9, d))
            assertEquals(d, s.dayAt(9, c.centerX, c.centerY))
        }
        assertNull(s.dayAt(9, 70f, 810f))   // 2026년 10월 1일은 목요일
        for (m in 6..11) s.place(s.half, 9, 1, 1f).map(s.half.cell(m, 15)).let { assertEquals(m, s.monthAt(HALF_LEVEL, it.centerX, it.centerY)) }
        for (m in 0..11) s.place(s.year, 9, 1, 2f).map(s.year.cell(m, 15)).let { assertEquals(m, s.monthAt(YEAR_LEVEL, it.centerX, it.centerY)) }
    }

    @Test
    fun twoFingersEitherSwipeOrZoom() {
        assertEquals(TwoFingers.SWIPE, twoFingerMove(-60f, 10f, 12f, 20f))
        assertEquals(TwoFingers.ZOOM, twoFingerMove(25f, 0f, 30f, 20f))
        assertEquals(TwoFingers.ZOOM, twoFingerMove(30f, 0f, 30f, 20f))   // 한 손가락만 움직여 벌릴 때
        assertNull(twoFingerMove(10f, 0f, 5f, 20f))
        assertNull(twoFingerMove(15f, 90f, 4f, 20f))
    }

    @Test
    fun aSwipeTurnsOnePage() {
        assertEquals(1, swipeTurn(-300f, 0f, 1080f, 1500f))
        assertEquals(-1, swipeTurn(300f, 0f, 1080f, 1500f))
        assertEquals(1, swipeTurn(-900f, -9000f, 1080f, 1500f))
        assertEquals(1, swipeTurn(-60f, -2000f, 1080f, 1500f))   // 짧게 튕기기
        assertEquals(0, swipeTurn(-60f, 0f, 1080f, 1500f))
        assertEquals(0, swipeTurn(-300f, 2000f, 1080f, 1500f))   // 밀다가 되돌리기
        assertEquals(0, swipeTurn(0f, 0f, 1080f, 1500f))
    }

    @Test
    fun smallPinchesComeBackAndFlicksGoOn() {
        assertEquals(0, settleLevel(0, 0.2f, 0f))
        assertEquals(1, settleLevel(0, 0.5f, 0f))
        assertEquals(1, settleLevel(0, 0.1f, 3f))
        assertEquals(0, settleLevel(0, 0.5f, -2f))
        assertEquals(-1, settleLevel(0, -0.5f, 0f))
        assertEquals(1, settleLevel(0, 1.6f, 5f))   // 크게 오므려도 한 단계만
        assertEquals(1, settleLevel(2, 0f, -5f))
        assertEquals(1, settleLevel(2, 0.3f, 0f))
        assertEquals(2, settleLevel(2, 2.4f, 2f))
    }
}
