package com.g1.sketchbook.diary

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/** 달력의 줌 단계. 사이의 값은 두 손가락으로 오므리거나 벌리는 중이다. */
internal const val DAY_LEVEL = -1
internal const val MONTH_LEVEL = 0
internal const val HALF_LEVEL = 1
internal const val YEAR_LEVEL = 2

/** 월 달력 한 칸의 세로는 가로의 이 배까지만 길어진다. */
private const val MONTH_CELL_RATIO = 1.65f

internal class Box4(val left: Float, val top: Float, val width: Float, val height: Float)

/** 연력의 좌표를 화면의 좌표로 옮기는 자리. 가로와 세로 배율이 따로다(월의 칸과 연의 칸은 비율이 다르다). */
internal class ZoomPlace(private val ax: Float, private val ay: Float, private val px: Float, private val py: Float, val sx: Float, val sy: Float) {
    fun x(v: Float) = px + (v - ax) * sx
    fun y(v: Float) = py + (v - ay) * sy
    fun map(c: YearLayout.Cell) = YearLayout.Cell(x(c.left), y(c.top), c.width * sx, c.height * sy)
    fun layoutX(screen: Float) = ax + (screen - px) / sx
    fun layoutY(screen: Float) = ay + (screen - py) / sy

    /** (cx, cy)를 (tx, ty)로 옮기면서 [k]배로 키운다. */
    fun zoomed(cx: Float, cy: Float, tx: Float, ty: Float, k: Float) = ZoomPlace(ax, ay, tx + (px - cx) * k, ty + (py - cy) * k, sx * k, sy * k)
}

/**
 * 달력 한 장. 하루, 월, 반년, 연이 한 달([place]의 focus)을 붙잡고 이어진다. 월 달력은 그 한 달을 [month] 자리에 꽉 차게 키운 것이고,
 * 하루는 거기서 한 칸을 화면에 꽉 차게 키운 것이다. [half]와 [year]는 각각 ([halfLeft], [halfTop]), ([yearLeft], [yearTop])에 놓인다.
 */
internal class CalendarSpace(
    val year: YearLayout, private val yearLeft: Float, private val yearTop: Float,
    val half: YearLayout, private val halfLeft: Float, private val halfTop: Float,
    val month: Box4, val width: Float, val height: Float,
) {
    /** 어느 단계에서 focus월의 첫 칸 자리와 칸 크기. */
    private class Frame(val x: Float, val y: Float, val w: Float, val h: Float)

    val monthCellWidth = month.width / 7f

    private fun frame(focus: Int, level: Int): Frame = when (level) {
        MONTH_LEVEL -> Frame(month.left, month.top, monthCellWidth, min(month.height / year.weeks(focus), monthCellWidth * MONTH_CELL_RATIO))
        HALF_LEVEL -> half.label(focus).let { Frame(halfLeft + it.left, halfTop + it.top + it.height, half.cellWidth, half.cellHeight) }
        else -> year.label(focus).let { Frame(yearLeft + it.left, yearTop + it.top + it.height, year.cellWidth, year.cellHeight) }
    }

    /** 배율이 고르게 변하도록 지수로 잇고, 배율이 변한 만큼 자리도 옮긴다. 그래야 한 점을 잡고 줌하는 것처럼 보인다. */
    private fun between(a: Frame, b: Frame, t: Float): Frame {
        fun size(from: Float, to: Float) = from * exp(ln(to / from) * t)
        fun part(from: Float, to: Float, now: Float) = if (abs(to / from - 1f) < 0.01f) t else (now - from) / (to - from)
        val w = size(a.w, b.w)
        val h = size(a.h, b.h)
        return Frame(a.x + (b.x - a.x) * part(a.w, b.w, w), a.y + (b.y - a.y) * part(a.h, b.h, h), w, h)
    }

    /** [layout]([half]나 [year])의 [focus]월을 [zoom] 단계의 자리에 맞춘 자리. 두 장 모두 그달이 같은 곳에 놓인다. */
    fun place(layout: YearLayout, focus: Int, day: Int, zoom: Float): ZoomPlace {
        val z = zoom.coerceIn(MONTH_LEVEL.toFloat(), YEAR_LEVEL.toFloat())
        val low = z.toInt().coerceAtMost(YEAR_LEVEL - 1)
        val f = between(frame(focus, low), frame(focus, low + 1), z - low)
        val first = layout.label(focus)
        val base = ZoomPlace(first.left, first.top + first.height, f.x, f.y, f.w / layout.cellWidth, f.h / layout.cellHeight)
        if (zoom > YEAR_LEVEL) return base.zoomed(width / 2f, height / 2f, width / 2f, height / 2f, 1f - (zoom - YEAR_LEVEL) * 0.4f)
        if (zoom >= 0f) return base
        val cell = base.map(layout.cell(focus, day))
        val full = min(width * 0.9f / cell.width, height * 0.7f / cell.height).coerceAtLeast(1.01f)
        val k = exp(ln(full) * -zoom)
        val go = (k - 1f) / (full - 1f)
        return base.zoomed(cell.centerX, cell.centerY, cell.centerX + (width / 2f - cell.centerX) * go, cell.centerY + (height / 2f - cell.centerY) * go, k)
    }

    /** 반년이나 연에서 (x, y)에 있는 달. */
    fun monthAt(level: Int, x: Float, y: Float) = if (level == HALF_LEVEL) half.monthAt(x - halfLeft, y - halfTop) else year.monthAt(x - yearLeft, y - yearTop)

    /** 반년이나 연에서 (x, y)에 가까운, [dates]에 있는 날. */
    fun nearest(level: Int, x: Float, y: Float, dates: Set<String>): String? =
        if (level == HALF_LEVEL) half.nearest(x - halfLeft, y - halfTop, dates, half.cellWidth * 2f)
        else year.nearest(x - yearLeft, y - yearTop, dates, year.cellWidth * 2f)

    /** 월 달력에서 (x, y)에 있는 날. 날짜가 없는 자리면 null. */
    fun dayAt(focus: Int, x: Float, y: Float): Int? {
        val p = place(year, focus, 1, 0f)
        val lx = p.layoutX(x)
        val ly = p.layoutY(y)
        return (1..year.days(focus)).firstOrNull { d -> year.cell(focus, d).let { lx >= it.left && lx < it.left + it.width && ly >= it.top && ly < it.top + it.height } }
    }
}

/**
 * 손을 뗐을 때 머물 단계. 조금만 움직였으면 [from]으로 돌아오고, 빠르게 튕겼으면 조금만 움직여도 넘어간다.
 * 아무리 크게 움직여도 한 번에 한 단계만 간다. [speed]는 1초에 움직인 단계.
 */
internal fun settleLevel(from: Int, zoom: Float, speed: Float): Int {
    val way = if (zoom >= from) 1 else -1
    val moved = (zoom - from) * way
    val fast = speed * way
    val go = moved > 0.04f && fast > 1.6f || moved > 0.35f && fast > -1f
    return (if (go) from + way else from).coerceIn(DAY_LEVEL, YEAR_LEVEL)
}

/**
 * 옆으로 밀고 손을 뗐을 때 넘길 방향. 왼쪽으로 밀었으면 다음(1), 오른쪽이면 이전(-1), 덜 밀었거나 되돌렸으면 0. 한 번에 한 장만 넘긴다.
 * [moved]는 이번에 민 거리, [speed]는 1초에 움직인 거리, [flick]은 튕긴 것으로 보는 빠르기다.
 */
internal fun swipeTurn(moved: Float, speed: Float, width: Float, flick: Float): Int {
    val way = if (moved < 0f) -1 else 1
    val go = speed * way > flick || abs(moved) > width * 0.18f && speed * way > -flick
    return if (moved != 0f && go) -way else 0
}

internal enum class TwoFingers { SWIPE, ZOOM }

/**
 * 두 손가락이 옆으로 미는 중인지 줌하는 중인지. 아직 모르면 null. 한 번 정하면 손을 뗄 때까지 바꾸지 않는다.
 * [dx], [dy]는 두 손가락의 가운데가 움직인 거리, [spread]는 가운데에서 손가락까지의 거리가 변한 만큼이다.
 */
internal fun twoFingerMove(dx: Float, dy: Float, spread: Float, slop: Float): TwoFingers? {
    val side = abs(dx)
    val pinch = abs(spread)
    return when {
        side > slop && side > pinch * 1.5f && side > abs(dy) -> TwoFingers.SWIPE
        pinch > slop && pinch * 1.5f >= side -> TwoFingers.ZOOM
        else -> null
    }
}
