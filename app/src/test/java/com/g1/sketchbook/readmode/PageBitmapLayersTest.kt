package com.g1.sketchbook.readmode

import kotlin.test.Test
import kotlin.test.assertEquals

class PageBitmapLayersTest {
    @Test
    fun authoredPagesPutTransparentContentOnTopOfPaper() {
        assertEquals(
            listOf(PageBitmapLayer.PAPER, PageBitmapLayer.CONTENT),
            pageBitmapLayers(hasContent = true),
        )
    }

    @Test
    fun emptyPagesStillContainPaper() {
        assertEquals(
            listOf(PageBitmapLayer.PAPER),
            pageBitmapLayers(hasContent = false),
        )
    }

    @Test
    fun sidewaysDrawingKeepsItsShapeInsideThePage() {
        org.junit.Assert.assertArrayEquals(intArrayOf(0, 75, 100, 125), contentPlace(200, 100, 100, 200))
        org.junit.Assert.assertArrayEquals(intArrayOf(0, 0, 100, 200), contentPlace(100, 210, 100, 200))
    }
}
