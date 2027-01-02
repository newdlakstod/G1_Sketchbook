package com.g1.sketchbook.diary.export

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExportLayoutTest {
    @Test
    fun posterMonthFitsInsideTheImage() {
        for ((month, weeks) in listOf(1 to 4, 11 to 5, 7 to 6)) {   // 2026년 2월, 12월, 8월
            val layout = PosterSpec.layout(2026, month)
            assertEquals(weeks, layout.weeks(month))
            val top = PosterSpec.CALENDAR_TOP + PosterSpec.shift(layout)
            val last = layout.cell(month, layout.days(month))
            assertTrue(top + last.top + last.height <= PosterSpec.HEIGHT - 100f)
            assertEquals(PosterSpec.WIDTH - PosterSpec.SIDE * 2, layout.cellWidth * 7, 0.1f)
            assertTrue(layout.cellHeight > layout.cellWidth)
        }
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
}
