package com.g1.sketchbook.brush

import org.junit.Assert.assertEquals
import org.junit.Test

class FillSpreadTest {
    @Test
    fun paintsTheRegionAndTheLineEdgeOnceButNotEmptyNeighbours() {
        // 채운 칸 | 흐린 선 | 진한 선 | 빈 곳
        val seen = intArrayOf(0, 0x80000000.toInt(), 0xFF000000.toInt(), 0)
        val hits = mutableListOf<Pair<Int, Float>>()
        fillSpread(seen, 4, 1, booleanArrayOf(true, false, false, false)) { i, e -> hits += i to e }
        assertEquals(listOf(0 to 0f, 1 to 128 / 255f), hits)
        hits.clear()
        fillSpread(intArrayOf(0, 0), 2, 1, booleanArrayOf(true, false)) { i, e -> hits += i to e }
        assertEquals(listOf(0 to 0f), hits)
    }
}
