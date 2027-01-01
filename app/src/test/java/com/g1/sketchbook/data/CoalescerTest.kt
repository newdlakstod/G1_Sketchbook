package com.g1.sketchbook.data

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoalescerTest {
    /** 저장이 선 긋는 속도보다 느릴 때 동시에 살아 있는 사본 수. */
    private class Copies {
        private val live = AtomicInteger(); val peak = AtomicInteger(); val made = AtomicInteger()
        fun add() { made.incrementAndGet(); val n = live.incrementAndGet(); peak.updateAndGet { maxOf(it, n) } }
        fun drop() { live.decrementAndGet() }
    }

    @Test
    fun fastStrokesDoNotPileUpCopies() = runBlocking {
        val before = Copies()
        val files = LatestWriter()
        val jobs = List(40) {
            before.add()
            val ticket = files.ticket("p")
            launch(Dispatchers.IO) { files.write("p", ticket) { Thread.sleep(200) }; before.drop() }.also { delay(10) }
        }
        jobs.joinAll()

        val after = Copies()
        val writing = AtomicInteger()
        val saver = Coalescer(this, 25, 100, { writing.get() > 0 }) {
            after.add(); writing.incrementAndGet()
            launch(Dispatchers.IO) { Thread.sleep(200); after.drop(); writing.decrementAndGet() }
        }
        repeat(40) { saver.request(); delay(10) }
        delay(400)
        println("copies alive: before ${before.peak}, after ${after.peak}; made: before ${before.made}, after ${after.made}")
        assertTrue(before.peak.get() > 8)
        assertEquals(1, after.peak.get())
        assertTrue(!saver.pending)
    }

    @Test
    fun nowRunsOnceAndOnlyWhenSomethingWaits() = runBlocking {
        var runs = 0
        val c = Coalescer(this, 30, 200) { runs++ }
        c.now()
        assertEquals(0, runs)
        c.request(); c.request()
        c.now()
        assertEquals(1, runs)
        delay(80)
        assertEquals(1, runs)
        c.request(); delay(120)
        assertEquals(2, runs)
    }
}
