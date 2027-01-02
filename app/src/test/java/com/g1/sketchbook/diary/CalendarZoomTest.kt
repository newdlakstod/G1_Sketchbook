package com.g1.sketchbook.diary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarZoomTest {
    private val space = YearLayout(2026, 1000f, 1700f, 3).let { CalendarSpace(it, Box4(60f, 800f, 960f, 900f), 40f, 150f, 1080f, 1900f) }

    @Test
    fun monthFillsItsPlaceAndYearSitsWhereItIsDrawn() {
        for (m in 0..11) {
            val month = space.place(m, 1, 0f)
            val sunday = (1..7).first { space.layout.cell(m, it).left == space.layout.label(m).left }
            val a = month.map(space.layout.cell(m, sunday))
            assertEquals(60f, a.left, 0.5f)
            assertEquals(960f / 7, a.width, 0.5f)
            val last = month.map(space.layout.cell(m, space.layout.days(m)))
            assertTrue(last.top + last.height <= 1700.5f)
            val c = space.layout.cell(m, 10)
            val year = space.place(m, 1, 1f).map(c)
            assertEquals(40f + c.left, year.left, 0.5f)
            assertEquals(150f + c.top, year.top, 0.5f)
            assertEquals(c.width, year.width, 0.1f)
        }
    }

    @Test
    fun zoomingMovesSteadilyWithoutJumps() {
        var before = space.place(4, 12, -1f).map(space.layout.cell(4, 12))
        for (i in -99..100) {
            val now = space.place(4, 12, i / 100f).map(space.layout.cell(4, 12))
            assertTrue("$i", now.width < before.width && before.width / now.width < 1.05f)
            assertTrue("$i", kotlin.math.abs(now.centerX - before.centerX) < 30f && kotlin.math.abs(now.centerY - before.centerY) < 30f)
            before = now
        }
    }

    @Test
    fun aDayGrowsIntoTheMiddleOfTheScreen() {
        val c = space.place(7, 30, -1f).map(space.layout.cell(7, 30))
        assertEquals(540f, c.centerX, 0.5f)
        assertEquals(950f, c.centerY, 0.5f)
        assertTrue(c.width <= 1080f && c.height <= 1900f)
    }

    @Test
    fun touchFindsTheDayAndTheMonth() {
        for (d in listOf(1, 14, 31)) {
            val c = space.place(0, 1, 0f).map(space.layout.cell(0, d))
            assertEquals(d, space.dayAt(0, c.centerX, c.centerY))
        }
        assertNull(space.dayAt(0, 70f, 810f))   // 2026년 1월 1일은 목요일
        val c = space.place(0, 1, 1f).map(space.layout.cell(9, 15))
        assertEquals(9, space.monthAt(c.centerX, c.centerY))
    }

    @Test
    fun smallPinchesComeBackAndFlicksGoOn() {
        assertEquals(0, settleLevel(0, 0.2f, 0f))
        assertEquals(1, settleLevel(0, 0.5f, 0f))
        assertEquals(1, settleLevel(0, 0.1f, 3f))
        assertEquals(0, settleLevel(0, 0.5f, -2f))
        assertEquals(-1, settleLevel(0, -0.5f, 0f))
        assertEquals(1, settleLevel(1, 1.6f, 2f))
    }
}
