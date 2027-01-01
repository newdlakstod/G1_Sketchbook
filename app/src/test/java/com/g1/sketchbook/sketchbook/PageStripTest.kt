package com.g1.sketchbook.sketchbook

import kotlin.test.Test
import kotlin.test.assertEquals

class PageStripTest {
    @Test
    fun movingAPageShiftsTheOnesBetween() {
        assertEquals(listOf(1, 2, 0, 3), listOf(0, 1, 2, 3).moved(0, 2))
        assertEquals(listOf(3, 0, 1, 2), listOf(0, 1, 2, 3).moved(3, 0))
    }

    @Test
    fun aSecondMoveCountsFromTheAlreadySavedOrder() {
        val first = listOf(0, 1, 2, 3).moved(0, 2)
        val files = pageMoves(listOf(0, 1, 2, 3), first).map { "그림$it" }
        assertEquals(listOf("그림1", "그림2", "그림0", "그림3"), files)
        val second = first.moved(3, 0)
        assertEquals(listOf(3, 0, 1, 2), pageMoves(first, second))
        assertEquals(listOf("그림3", "그림1", "그림2", "그림0"), pageMoves(first, second).map(files::get))
    }
}
