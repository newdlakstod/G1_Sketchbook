package com.g1.sketchbook.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class BookOpeningTest {
    @Test fun portraitPageFillsPortraitScreen() {
        val r = fitPage(Rect(20f, 40f, 420f, 1040f), 0.5f)
        assertEquals(400f, r.width, 0.01f)
        assertEquals(800f, r.height, 0.01f)
        assertEquals(220f, r.center.x, 0.01f)
        assertEquals(540f, r.center.y, 0.01f)
    }

    @Test fun pageTurnsToFollowTheLongSideOfTheScreen() {
        val r = fitPage(Rect(0f, 0f, 400f, 1000f), 2f)
        assertEquals(400f, r.width, 0.01f)
        assertEquals(800f, r.height, 0.01f)
    }
}
