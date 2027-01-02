package com.g1.sketchbook.data

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LayerFilesTest {
    private val root = createTempDirectory("layers").toFile()
    private val dir = File(root, "2027-01-02_layers")
    private val files = LayerFiles(dir)

    @AfterTest
    fun clean() { root.deleteRecursively() }

    @Test
    fun orderAndSettingsComeBack() {
        val infos = listOf(LayerInfo(2, opacity = 0.5f, blend = true), LayerInfo(1, visible = false))
        files.save(PageLayers(infos, 2) { null })
        val back = files.load()
        assertEquals(infos, back?.infos)
        assertEquals(2, back?.active)
    }

    @Test
    fun unchangedPicturesStayAndRemovedLayersGo() {
        dir.mkdirs()
        for (n in 1..3) File(dir, "$n.png").writeText("picture $n")
        files.save(PageLayers(listOf(LayerInfo(1), LayerInfo(3)), 3) { null })
        assertEquals("picture 1", File(dir, "1.png").readText())
        assertFalse(File(dir, "2.png").exists())
        assertTrue(File(dir, "3.png").exists())
    }

    @Test
    fun nothingLeftAfterDelete() {
        files.save(PageLayers(listOf(LayerInfo(1), LayerInfo(2)), 1) { null })
        files.delete()
        assertNull(files.load())
        assertFalse(dir.exists())
    }
}
