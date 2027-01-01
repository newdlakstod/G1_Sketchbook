package com.g1.sketchbook.brush

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrushRollTest {
    @Test
    fun everyBrushHasOneTool() = assertEquals(BrushType.entries.toSet(), BrushArt.map { it.first }.toSet().also { assertEquals(BrushArt.size, it.size) })

    @Test
    fun toolDrawingsParseAndShowTheChosenColor() {
        BrushArt.forEach { (type, art) ->
            assertTrue(art.parts.any { it.tone == ToolTone.INK }, "$type has no ink part")
            art.parts.forEach { part ->
                val nodes = PathParser().parsePathString(part.path).toNodes()
                assertTrue(nodes.first() is PathNode.MoveTo && nodes.last() == PathNode.Close, "$type: ${part.path}")
            }
        }
    }
}
