package com.g1.sketchbook.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageLayersTest {
    @Test
    fun settingsSurviveTheRoundTrip() {
        val infos = listOf(LayerInfo(2), LayerInfo(1, visible = false, opacity = 0.35f), LayerInfo(3, blend = true))
        assertEquals(infos to 1, readLayerText(layerText(infos, 1)))
    }

    @Test
    fun brokenSettingsFallBackToTheMergedPicture() {
        for (t in listOf("", "1", "1;", "1;1,1,100", "1;4,1,100,0", "1;1,1,100,0;1,1,100,0", "1;1,1,300,0", "x;1,1,100,0")) assertNull(t, readLayerText(t))
    }

    @Test
    fun anUnknownActiveLayerBecomesTheTopOne() {
        assertEquals(2, readLayerText("3;1,1,100,0;2,1,100,0")?.second)
    }

    @Test
    fun aMissingPictureMeansNoLayers() {
        assertNull(PageLayers(listOf(LayerInfo(1)), 1) { null }.loaded())
    }
}
