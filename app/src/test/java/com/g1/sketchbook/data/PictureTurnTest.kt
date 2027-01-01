package com.g1.sketchbook.data

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PictureTurnTest {
    private val picture = ByteArray(40) { it.toByte() }

    @Test
    fun turnIsReadBackFromTheEndOfThePicture() {
        for (turn in listOf(0, 1, 2, 3, null)) assertEquals(turn, readTurn(picture + turnMark(turn)))
    }

    @Test
    fun uprightPicturesAreWrittenExactlyAsBefore() = assertArrayEquals(ByteArray(0), turnMark(0))

    @Test
    fun picturesWithoutAMarkAreUpright() {
        assertEquals(0, readTurn(picture))
        assertEquals(0, readTurn(ByteArray(0)))
        assertEquals(0, readTurn(byteArrayOf(1, 2)))
    }

    @Test
    fun fileCopiesKeepTheTurn() {
        val a = File.createTempFile("turn", ".png"); val b = File.createTempFile("turn", ".png")
        try {
            a.writeBytes(picture + turnMark(3)); a.copyTo(b, overwrite = true)
            assertEquals(3, readTurn(b))
            a.writeBytes(picture + turnMark(null))
            assertNull(readTurn(a))
            a.writeBytes(ByteArray(0))
            assertEquals(0, readTurn(a))
        } finally { a.delete(); b.delete() }
    }
}
