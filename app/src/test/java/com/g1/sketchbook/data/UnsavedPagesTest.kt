package com.g1.sketchbook.data

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnsavedPagesTest {
    private val root = createTempDirectory("pages").toFile()
    private var full = false
    private val saved = mutableMapOf<Int, String>()
    private val pages = UnsavedPages<String> { p, text -> if (full) throw IOException("No space left on device"); saved[p] = text }

    @AfterTest
    fun clean() { root.deleteRecursively() }

    @Test
    fun keepsPicturesWhileFullAndWritesThemLater() {
        full = true
        pages[0] = "a"; pages[3] = "b"
        assertFalse(pages.write(0, "a"))
        assertFalse(pages.writeAll())
        assertEquals(setOf(0, 3), pages.stuck)
        assertEquals("a", pages[0])
        full = false
        assertTrue(pages.writeAll())
        assertEquals(mapOf(0 to "a", 3 to "b"), saved.toMap())
        assertNull(pages[0])
        assertTrue(pages.stuck.isEmpty())
    }

    @Test
    fun newerPictureStaysAfterOlderOneIsWritten() {
        pages[1] = "new"
        assertTrue(pages.write(1, "old"))
        assertEquals("new", pages[1])
        assertTrue(pages.writeAll())
        assertEquals("new", saved[1])
    }

    @Test
    fun failedWriteLeavesTheOldFileAndNothingElse() {
        val file = File(root, "page_0.png").apply { writeText("old") }
        assertFailsWith<IOException> { writeWhole(file) { it.write(1); throw IOException("No space left on device") } }
        // Bitmap.compress는 쓰다가 막혀도 예외 없이 false만 돌려준다.
        assertFailsWith<IOException> { writeWhole(file) { it.write(1); false } }
        assertEquals("old", file.readText())
        assertEquals(listOf("page_0.png"), root.list()?.toList())
    }
}
