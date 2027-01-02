package com.g1.sketchbook.brush

import kotlin.math.abs
import kotlin.math.hypot

/** 제스처에 연결할 수 있는 기능. 이름은 설정과 백업에 저장되므로 바꾸지 않는다. */
enum class GestureAction { NONE, UNDO, REDO, EYEDROP, TOGGLE_TOOLBARS, SIZE, OPACITY, PAGE_NEXT, PAGE_PREV, BRUSHES, ERASER, SATURATION, BRIGHTNESS, HUE }

/** 여러 손가락으로 하는 동작. 이름은 설정과 백업에 저장되므로 바꾸지 않는다. */
enum class GestureMotion { TAP, HOLD, UP, DOWN, LEFT, RIGHT }

/** 제스처로 쓰는 손가락 수. 한 손가락은 그리기 전용이다. */
val GestureFingers = 2..4

/** 설정에서 고른 적이 없을 때의 기능. */
fun defaultGesture(fingers: Int, motion: GestureMotion): GestureAction = when {
    fingers == 2 && motion == GestureMotion.TAP -> GestureAction.UNDO
    fingers == 3 && motion == GestureMotion.LEFT -> GestureAction.PAGE_NEXT
    fingers == 3 && motion == GestureMotion.RIGHT -> GestureAction.PAGE_PREV
    else -> GestureAction.NONE
}

/** 쓰는 색을 바꾸는 기능. */
val GestureAction.tints: Boolean
    get() = this == GestureAction.HUE || this == GestureAction.SATURATION || this == GestureAction.BRIGHTNESS

/** 손을 떼지 않고 움직인 만큼 값이 바뀌는 기능. */
val GestureAction.adjusts: Boolean
    get() = this == GestureAction.SIZE || this == GestureAction.OPACITY || tints

/** 손가락이 [dx], [dy](아래가 +)만큼 움직였을 때 값이 커지는 정도. 위쪽과 오른쪽이 +이고, 명도만 왼쪽이 밝은 쪽이다. */
fun GestureAction.pull(dx: Float, dy: Float): Float = (if (this == GestureAction.BRIGHTNESS) -dx else dx) - dy

/** 움직인 만큼 바뀌는 기능은 한 번 터치에 연결할 수 없다. */
fun GestureAction.fits(motion: GestureMotion) = motion != GestureMotion.TAP || !adjusts

/**
 * 손가락 둘 이상이 닿은 뒤의 움직임이 한 번 터치, 꾹 누르기, 밀기, 화면 확대·이동 중 무엇인지 정한다.
 * 한 번 정해지면([Phase.DONE]) 손을 모두 뗄 때까지 다른 동작으로 바뀌지 않는다.
 * 좌표는 닿은 손가락 전체의 가운데(화면 px), [slop]은 움직였다고 보는 거리, [reach]는 밀기로 보는 거리.
 */
internal class FingerGestures(private val slop: Float, private val reach: Float, private val assigned: (Int, GestureMotion) -> Boolean) {
    enum class Phase { IDLE, WAIT, CANVAS, DONE }

    var phase = Phase.IDLE; private set
    var fingers = 0; private set
    private var startTime = 0L
    private var moved = false
    private var x0 = 0f
    private var y0 = 0f
    private var spread0 = 0f

    fun reset() { phase = Phase.IDLE; fingers = 0 }

    /** 손가락이 더 닿아 [count]개가 됐다. 손가락은 조금씩 어긋나게 닿으므로, 그사이 시작된 확대·이동을 되돌려야 하면 true. */
    fun down(count: Int, x: Float, y: Float, spread: Float, time: Long): Boolean {
        if (count < 2 || phase == Phase.DONE) return false
        val late = phase == Phase.CANVAS
        if (late && time - startTime > JOIN_MS) return false
        if (phase == Phase.IDLE) startTime = time
        phase = Phase.WAIT
        fingers = count; moved = false
        x0 = x; y0 = y; spread0 = spread
        return late
    }

    /** 밀기가 정해진 순간 그 방향을 돌려준다. [zoomed]면 두 손가락 밀기는 화면 이동으로 둔다. */
    fun move(x: Float, y: Float, spread: Float, zoomed: Boolean): GestureMotion? {
        if (phase != Phase.WAIT) return null
        val dx = x - x0
        val dy = y - y0
        val travel = hypot(dx, dy)
        val stretch = abs(spread - spread0)
        if (travel > slop || stretch > slop) moved = true
        if (!moved) return null
        val way = when {
            abs(dx) >= abs(dy) -> if (dx < 0) GestureMotion.LEFT else GestureMotion.RIGHT
            dy < 0 -> GestureMotion.UP
            else -> GestureMotion.DOWN
        }
        if (fingers == 2 && (zoomed || stretch > travel * 0.6f || !assigned(2, way))) { phase = Phase.CANVAS; return null }
        // 비스듬하면 방향이 분명해질 때까지 기다린다.
        if (travel < reach || maxOf(abs(dx), abs(dy)) < minOf(abs(dx), abs(dy)) * 1.3f) return null
        phase = Phase.DONE
        return way.takeIf { assigned(fingers, it) }
    }

    /** 손가락 하나가 떨어지기 직전, [count]는 아직 닿아 있던 수. */
    fun up(count: Int, time: Long): GestureMotion? {
        if (phase == Phase.CANVAS) { if (count <= 2) reset(); return null }
        if (phase != Phase.WAIT) return null
        phase = Phase.DONE
        return GestureMotion.TAP.takeIf { !moved && time - startTime < TAP_MS && assigned(fingers, it) }
    }

    /** 마지막 손가락이 닿고 [HOLD_MS]가 지났다. */
    fun hold(): GestureMotion? {
        if (phase != Phase.WAIT || moved || !assigned(fingers, GestureMotion.HOLD)) return null
        phase = Phase.DONE
        return GestureMotion.HOLD
    }

    companion object {
        const val JOIN_MS = 220L
        const val TAP_MS = 380L
        const val HOLD_MS = 450L
    }
}

/** S펜을 쓰는 동안 화면에 닿은 손으로 할 수 있는 일. */
internal enum class HandUse { ALL, TAPS, NONE }

/**
 * [now]에 새로 닿은 손을 어디까지 받을지. [penSeen]은 펜이 마지막으로 닿거나 떠 있던 때, [penLift]는 화면에서 뗀 때, [penDown]은 닿아 있는지.
 * 펜이 가까이 있으면 손바닥일 수 있어 그리기는 막되, 글씨를 쓰다 잠깐 뗀 사이가 아니면 여러 손가락 터치는 받는다.
 */
internal fun handNearPen(now: Long, penSeen: Long, penLift: Long, penDown: Boolean): HandUse = when {
    now - penSeen >= (if (penDown) 2000 else 700) -> HandUse.ALL
    !penDown && now - penLift >= 250 -> HandUse.TAPS
    else -> HandUse.NONE
}

/** S펜을 누르는 힘(0~1)을 선 굵기 비율로 바꾼다. 보통 힘(0.5)이면 고른 굵기 그대로다. */
internal fun pressWidth(pressure: Float) = (0.25f + 1.5f * pressure).coerceIn(0.25f, 1f)
