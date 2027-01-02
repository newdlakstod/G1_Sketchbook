package com.g1.sketchbook.ui

import com.g1.sketchbook.ui.main.phoneCoverHeight
import com.g1.sketchbook.ui.main.tabletCoverHeight
import com.g1.sketchbook.ui.theme.Dimens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletCoverTest {
    @Test
    fun fillsHalfTheWidthOfAPortraitTablet() =
        assertEquals(400f, tabletCoverHeight(800f, 850f) * Dimens.Home.coverRatio, 0.5f)

    @Test
    fun staysInsideALowAreaAndNeverSmallerThanOnAPhone() {
        assertTrue(tabletCoverHeight(800f, 500f) <= 500f - 32f)
        assertEquals(Dimens.Home.carouselCenterH.value, tabletCoverHeight(600f, 200f), 0f)
    }

    @Test
    fun phoneCoverGrowsWithTheRoomButNotPastTheScreen() {
        assertEquals(411f * 0.6f, phoneCoverHeight(411f, 480f) * Dimens.Home.coverRatio, 0.5f)
        assertEquals(310f, phoneCoverHeight(411f, 350f), 0.01f)
        assertEquals(Dimens.Home.carouselCenterH.value, phoneCoverHeight(360f, 280f), 0f)
    }
}
