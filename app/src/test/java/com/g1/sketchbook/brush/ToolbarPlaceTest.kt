package com.g1.sketchbook.brush

import org.junit.Assert.assertEquals
import org.junit.Test

class ToolbarPlaceTest {
    private val a4 = 1f / 1.4142f

    @Test
    fun goesLeftWhenThereIsRoomBesideThePaper() = assertEquals(ToolbarDock.LEFT, startDock(1280f, 800f, a4))

    @Test
    fun staysOnTopWhenThePaperFillsTheWidth() = assertEquals(ToolbarDock.TOP, startDock(1024f, 768f, a4))

    @Test
    fun staysOnTopOnUprightScreens() = assertEquals(ToolbarDock.TOP, startDock(800f, 1280f, a4))
}
