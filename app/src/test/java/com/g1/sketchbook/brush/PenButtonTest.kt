package com.g1.sketchbook.brush

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PenButtonTest {
    @Test
    fun samsungPenButtonSignalsBecomeOrdinaryTouches() {
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL), (211..214).map { penButtonAction(it) })
        (0..12).forEach { assertNull(penButtonAction(it)) }
    }
}
