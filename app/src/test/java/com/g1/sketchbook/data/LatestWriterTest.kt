package com.g1.sketchbook.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestWriterTest {
    @Test
    fun olderRequestIsSkippedOnceANewerOneExists() {
        val writer = LatestWriter()
        var saved = ""
        val stroke = writer.ticket("day")
        val undo = writer.ticket("day")
        assertTrue(writer.write("day", undo) { saved = "undone" })
        assertFalse(writer.write("day", stroke) { saved = "stroke" })
        assertEquals("undone", saved)
    }

    @Test
    fun differentPagesDoNotCancelEachOther() {
        val writer = LatestWriter()
        val first = writer.ticket("book/0")
        val second = writer.ticket("book/1")
        assertTrue(writer.write("book/0", first) {})
        assertTrue(writer.write("book/1", second) {})
    }
}
