package com.g1.sketchbook.diary

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/** 달력의 줌 단계. 사이의 값은 두 손가락으로 오므리거나 벌리는 중이다. */
internal const val DAY_LEVEL = -1
internal const val MONTH_LEVEL = 0
internal const val YEAR_LEVEL = 1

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
 * 달력 한 장. 월 달력은 연력에서 한 달을 [month] 자리에 꽉 차게 키운 것이고, 하루는 거기서 한 칸을 화면에 꽉 차게 키운 것이다.
 * 연력은 ([yearLeft], [yearTop])에 놓인다.
 */
internal class CalendarSpace(
    val layout: YearLayout, val month: Box4, val yearLeft: Float, val yearTop: Float, val width: Float, val height: Float,
) {
    val monthCellWidth = month.width / 7f
    private fun monthCellHeight(m: Int) = min(month.height / layout.weeks(m), monthCellWidth * 1.5f)

    /** [focus]월과 그달의 [day]일을 가운데 두고 [zoom]만큼 줌한 자리. 배율이 고르게 변하도록 지수로 잇는다. */
    fun place(focus: Int, day: Int, zoom: Float): ZoomPlace {
        val first = layout.label(focus)
        val ax = first.left
        val ay = first.top + first.height
        val wide = monthCellWidth / layout.cellWidth
        val tall = monthCellHeight(focus) / layout.cellHeight
        val z = zoom.coerceIn(0f, 1f)
        val sx = exp(ln(wide) * (1 - z))
        val sy = exp(ln(tall) * (1 - z))
        // 배율이 줄어든 만큼 자리도 옮겨야 한 점을 잡고 줌하는 것처럼 보인다.
        fun part(s: Float, from: Float) = if (from in 0.99f..1.01f) z else (from - s) / (from - 1f)
        val base = ZoomPlace(ax, ay,
            month.left + (yearLeft + ax - month.left) * part(sx, wide),
            month.top + (yearTop + ay - month.top) * part(sy, tall), sx, sy)
        if (zoom > 1f) return base.zoomed(width / 2f, height / 2f, width / 2f, height / 2f, 1f - (zoom - 1f) * 0.4f)
        if (zoom >= 0f) return base
        val cell = base.map(layout.cell(focus, day))
        val full = min(width * 0.9f / cell.width, height * 0.7f / cell.height).coerceAtLeast(1.01f)
        val k = exp(ln(full) * -zoom)
        val go = (k - 1f) / (full - 1f)
        return base.zoomed(cell.centerX, cell.centerY, cell.centerX + (width / 2f - cell.centerX) * go, cell.centerY + (height / 2f - cell.centerY) * go, k)
    }

    fun monthAt(x: Float, y: Float) = layout.monthAt(x - yearLeft, y - yearTop)

    /** 월 달력에서 (x, y)에 있는 날. 날짜가 없는 자리면 null. */
    fun dayAt(focus: Int, x: Float, y: Float): Int? {
        val p = place(focus, 1, 0f)
        val lx = p.layoutX(x)
        val ly = p.layoutY(y)
        return (1..layout.days(focus)).firstOrNull { d -> layout.cell(focus, d).let { lx >= it.left && lx < it.left + it.width && ly >= it.top && ly < it.top + it.height } }
    }
}

/** 손을 뗐을 때 머물 단계. 조금만 움직였으면 [from]으로 돌아오고, 빠르게 튕겼으면 조금만 움직여도 넘어간다. [speed]는 1초에 움직인 단계. */
internal fun settleLevel(from: Int, zoom: Float, speed: Float): Int = when {
    speed > 1.6f && zoom > from + 0.04f || zoom > from + 0.35f && speed > -1f -> from + 1
    speed < -1.6f && zoom < from - 0.04f || zoom < from - 0.35f && speed < 1f -> from - 1
    else -> from
}.coerceIn(DAY_LEVEL, YEAR_LEVEL)
