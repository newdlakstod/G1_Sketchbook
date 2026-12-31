package com.g1.sketchbook.diary.export

import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExportLayoutTest {
    private fun weeks(year: Int, month: Int): Int {
        val cal = GregorianCalendar(year, month - 1, 1)
        return monthWeeks(cal.get(Calendar.DAY_OF_WEEK) - 1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun weekRowsFollowTheMonth() {
        assertEquals(4, weeks(2026, 2))
        assertEquals(5, weeks(2026, 12))
        assertEquals(6, weeks(2026, 8))
    }

    @Test
    fun frameCropStaysInsideTheImageAndKeepsThePicture() {
        for (showDate in listOf(true, false)) {
            val top = FrameSpec.cropTop(showDate)
            val bottom = top + FrameSpec.OUT_HEIGHT
            assertTrue(top >= 0f && bottom <= FrameSpec.HEIGHT)
            assertTrue(FrameSpec.picture.top > top && FrameSpec.picture.bottom < bottom)
        }
        val dateBottom = FrameSpec.DATE_CENTER_Y + FrameSpec.DATE_SIZE
        assertTrue(dateBottom < FrameSpec.cropTop(true) + FrameSpec.OUT_HEIGHT)
    }

    @Test
    fun polaroidWritingAreaIsInsideTheCardBelowThePhoto() {
        val ink = PolaroidSpec.ink
        assertTrue(ink.top >= PolaroidSpec.photo.bottom)
        assertTrue(ink.left >= 0f && ink.right <= PolaroidSpec.card.width && ink.bottom <= PolaroidSpec.card.height)
        assertTrue(PolaroidSpec.card.right <= PolaroidSpec.WIDTH && PolaroidSpec.card.bottom <= PolaroidSpec.HEIGHT)
    }

    @Test
    fun inkBoundsFindsTheDrawnPart() {
        val black = 0xFF000000.toInt()
        val pixels = IntArray(10 * 8)
        assertNull(inkBounds(pixels, 10, 8))
        pixels[2 * 10 + 3] = black
        pixels[5 * 10 + 6] = black
        assertEquals(ExportRect(3f, 2f, 4f, 4f), inkBounds(pixels, 10, 8))
        assertEquals(ExportRect(0f, 0f, 10f, 8f), inkBounds(IntArray(80) { black }, 10, 8))
    }

    @Test
    fun smallInkIsEnlargedOnlyUpToTheLimit() {
        val area = ExportRect(100f, 200f, 100f, 100f)
        // 종이 100×200을 칸에 맞추면 0.5배 → 점 하나는 0.8배까지만 커지고 칸 가운데에 온다.
        val dot = inkPlacement(100f, 200f, ExportRect(10f, 10f, 10f, 10f), area)
        assertEquals(8f, dot.width, 0.01f)
        assertEquals(150f, dot.left + dot.width / 2, 0.01f)
        assertEquals(250f, dot.top + dot.height / 2, 0.01f)
        // 종이를 꽉 채운 그림은 칸을 넘지 않는다.
        val full = inkPlacement(100f, 200f, ExportRect(0f, 0f, 100f, 200f), area)
        assertEquals(100f, full.height, 0.01f)
        assertEquals(50f, full.width, 0.01f)
    }
}
