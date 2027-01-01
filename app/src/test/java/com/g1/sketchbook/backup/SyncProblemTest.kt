package com.g1.sketchbook.backup

import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SyncProblemTest {
    @Test
    fun oneBlockedPictureDoesNotStopTheRest() = runBlocking {
        val misses = Misses { null }
        var done = 0
        misses.attempt { throw SocketTimeoutException() }
        repeat(5) { misses.attempt { done++; true } }
        assertEquals(5, done)
        try { misses.report(); fail() } catch (e: BackupIncomplete) { assertEquals(1, e.count) }
    }

    @Test
    fun stopsAfterThreeInARow() = runBlocking {
        val misses = Misses { null }
        repeat(2) { misses.attempt { false } }
        misses.attempt { true }
        repeat(2) { misses.attempt { false } }
        try { misses.attempt { false }; fail() } catch (e: BackupIncomplete) { assertEquals(5, e.count) }
    }

    @Test
    fun nothingMissedReportsNothing() = Misses { null }.report()

    @Test
    fun explainsTheCause() {
        assertTrue("다시 로그인" in syncProblem(BackupDenied("401")))
        assertTrue("다시 로그인" in syncProblem(RuntimeException("Firebase Database error: Permission denied")))
        assertTrue("인터넷" in syncProblem(IOException("reset")))
        val partly = syncProblem(BackupIncomplete(2, SocketTimeoutException()))
        assertTrue("2장" in partly && "인터넷" in partly)
        assertTrue("IllegalState" in syncProblem(IllegalStateException("x")))
    }
}
