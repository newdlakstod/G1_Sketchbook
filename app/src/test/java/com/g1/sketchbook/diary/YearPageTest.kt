package com.g1.sketchbook.diary

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearPageTest {
    @Test
    fun everyDayFitsOnThePageWithoutOverlap() {
        for ((w, h, columns) in listOf(Triple(960f, 1900f, 3), Triple(960f, 1200f, 3), Triple(2400f, 1300f, 6))) {
            val page = YearLayout(2026, w, h, columns)
            assertTrue(page.height <= h + 1f)
            val spots = HashSet<Pair<Int, Int>>()
            for (m in 0..11) for (d in 1..page.days(m)) {
                val c = page.cell(m, d)
                assertTrue(c.left >= -0.01f && c.left + c.width <= w + 0.1f && c.top >= 0f && c.top + c.height <= page.height + 0.1f)
                assertTrue(spots.add((c.centerX * 4).toInt() to (c.centerY * 4).toInt()))
                assertEquals(m, page.monthAt(c.centerX, c.centerY))
                val date = dateOf(2026, m, d)
                assertEquals(date, page.nearest(c.centerX, c.centerY, setOf(date, "2026-06-15")))
            }
            assertEquals(365, spots.size)
        }
    }

    @Test
    fun touchFindsTheNextDayButNotFarOnes() {
        val page = YearLayout(2026, 960f, 1900f, 3)
        val c = page.cell(4, 13)
        assertEquals("2026-05-14", page.nearest(c.centerX, c.centerY, setOf("2026-05-14")))
        assertNull(page.nearest(c.centerX, c.centerY, setOf("2026-05-16")))
    }

    @Test
    fun cutoutFollowsTheDrawingButKeepsTinyOnesSmall() {
        fun page(l: Int, t: Int, r: Int, b: Int) = IntArray(100 * 200).also { for (y in t until b) for (x in l until r) it[y * 100 + x] = 0xFF112233.toInt() }
        assertContentEquals(intArrayOf(5, 20, 98, 180), cutoutBounds(page(5, 20, 98, 180), 100, 200))
        assertContentEquals(intArrayOf(0, 55, 90, 145), cutoutBounds(page(0, 98, 4, 102), 100, 200))
        assertNull(cutoutBounds(IntArray(100 * 200), 100, 200))
    }

    @Test
    fun paperBecomesClearAndInkStays() {
        val paper = intArrayOf(0xFFFBF6EA.toInt(), 0xFFF0EBDD.toInt())
        val picture = intArrayOf(0xFFF6F0E3.toInt(), 0xFF1E2D4C.toInt())
        clearPaper(picture, paper)
        assertEquals(0, picture[0] ushr 24)
        assertEquals(0xFF1E2D4C.toInt(), picture[1])
    }
}
