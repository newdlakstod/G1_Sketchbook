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
            assertTrue(art.parts.any { it.tone == ToolTone.INK || it.tone == ToolTone.INK_PALE }, "$type has no ink part")
            art.parts.forEach { part ->
                val nodes = PathParser().parsePathString(part.path).toNodes()
                assertTrue(nodes.first() is PathNode.MoveTo && nodes.last() == PathNode.Close, "$type: ${part.path}")
            }
        }
    }

    @Test
    fun paintStaysInsideItsWellAndEveryWellLooksDifferent() {
        val fills = (0 until 21).map(::paintFill)
        assertEquals(21, fills.toSet().size)
        fills.forEach { d ->
            val n = Regex("-?[0-9.]+").findAll(d).map { it.value.toFloat() }.toList()
            n.chunked(2).forEach { (x, y) -> assertTrue(x in 2f..46f && y in 1.5f..62f, "$x,$y in $d") }
        }
        System.getenv("PALETTE_DUMP")?.let { java.io.File(it).writeText(fills.joinToString("\n")) }
    }
}
