package com.g1.sketchbook.brush

import android.view.MotionEvent

/** 삼성 기기가 S펜 버튼을 누른 채 닿았을 때 보내는 전용 신호(211~214)를 표준 터치로 옮긴다. 그 밖의 신호면 null. */
internal fun penButtonAction(action: Int): Int? = when (action) {
    211 -> MotionEvent.ACTION_DOWN
    212 -> MotionEvent.ACTION_UP
    213 -> MotionEvent.ACTION_MOVE
    214 -> MotionEvent.ACTION_CANCEL
    else -> null
}

/**
 * S펜 버튼 전용 신호면 버튼이 눌린 표준 터치로 새로 만들고, 아니면 null.
 * 안드로이드는 ACTION_DOWN으로 시작한 터치만 안쪽 화면에 전달하므로 액티비티가 받자마자 바꿔야 한다.
 */
internal fun penButtonTouch(e: MotionEvent): MotionEvent? {
    val action = penButtonAction(e.actionMasked) ?: return null
    val n = e.pointerCount
    val props = Array(n) { i -> MotionEvent.PointerProperties().also { e.getPointerProperties(i, it) } }
    val coords = Array(n) { MotionEvent.PointerCoords() }
    val past = if (action == MotionEvent.ACTION_MOVE) e.historySize else 0
    fun read(h: Int) { for (i in 0 until n) if (h < past) e.getHistoricalPointerCoords(i, h, coords[i]) else e.getPointerCoords(i, coords[i]) }
    fun time(h: Int) = if (h < past) e.getHistoricalEventTime(h) else e.eventTime
    read(0)
    val out = MotionEvent.obtain(e.downTime, time(0), action, n, props, coords, e.metaState,
        e.buttonState or MotionEvent.BUTTON_STYLUS_PRIMARY, e.xPrecision, e.yPrecision, e.deviceId, e.edgeFlags, e.source, e.flags)
    for (h in 1..past) { read(h); out.addBatch(time(h), coords, e.metaState) }
    return out
}
