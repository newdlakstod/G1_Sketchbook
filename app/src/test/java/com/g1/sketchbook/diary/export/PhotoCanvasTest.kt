package com.g1.sketchbook.diary.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoCanvasTest {
    private val want = PolaroidSpec.photo.width / PolaroidSpec.photo.height

    @Test
    fun ordinaryPaperIsLeftAlone() {
        assertNull(photoCanvas(210, 297))
        assertNull(photoCanvas(810, 1080))
    }

    @Test
    fun wideAndNarrowPagesKeepEveryEdge() {
        for ((w, h) in listOf(1920 to 1080, 390 to 844)) {
            val (cw, ch) = photoCanvas(w, h)!!
            assertEquals(want, cw.toFloat() / ch, 0.01f)
            assert(cw >= w && ch >= h)
        }
    }
}
