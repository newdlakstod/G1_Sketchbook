package com.g1.sketchbook.diary

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Calendar
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal fun dateOf(year: Int, month: Int, day: Int) = "%04d-%02d-%02d".format(java.util.Locale.US, year, month + 1, day)

/** 여러 달을 모은 한 장의 자리. [first]월부터 [count]달을 [columns]칸씩 놓는다(연력은 열두 달, 반년은 여섯 달). 좌표는 모두 왼쪽 위가 0인 px. */
internal class YearLayout(val year: Int, val width: Float, maxHeight: Float, val columns: Int, val first: Int = 0, count: Int = 12) {
    class Cell(val left: Float, val top: Float, val width: Float, val height: Float) {
        val centerX get() = left + width / 2f
        val centerY get() = top + height / 2f
    }

    val months = first until first + count
    private val rows = count / columns
    val cellWidth = width / (columns * 7 + MONTH_GAP * (columns - 1))
    private val labelHeight = cellWidth * 0.9f
    private val gapY = cellWidth * 0.3f
    private val firstDay = IntArray(12)
    private val days = IntArray(12)
    /** 달 한 줄마다의 위쪽 자리. 마지막 값은 맨 아래 달 다음 줄의 자리다. */
    private val tops = FloatArray(rows + 1)
    val cellHeight: Float
    val height: Float

    init {
        val cal = Calendar.getInstance()
        for (m in 0..11) {
            cal.clear(); cal.set(year, m, 1)
            firstDay[m] = cal.get(Calendar.DAY_OF_WEEK) - 1
            days[m] = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        // 달이 쓰는 주의 수(4~6)만큼만 자리를 주어 위아래 달 사이가 벌어지지 않게 한다.
        val weeks = IntArray(rows) { r -> (first + r * columns until first + (r + 1) * columns).maxOf { (firstDay[it] + days[it] + 6) / 7 } }
        // 그림은 세로가 긴 것이 많아 칸도 세로로 조금 길게 둔다.
        cellHeight = min(cellWidth * 1.5f, (maxHeight - labelHeight * rows - gapY * (rows - 1)) / weeks.sum()).coerceAtLeast(1f)
        for (r in 0 until rows) tops[r + 1] = tops[r] + labelHeight + cellHeight * weeks[r] + gapY
        height = tops[rows] - gapY
    }

    fun days(month: Int) = days[month]
    /** [month]가 걸치는 주의 수(4~6). */
    fun weeks(month: Int) = (firstDay[month] + days[month] + 6) / 7
    private fun left(month: Int) = ((month - first) % columns) * cellWidth * (7 + MONTH_GAP)
    private fun top(month: Int) = tops[(month - first) / columns]

    /** 달 숫자가 놓이는 자리. 1일이 있는 줄 바로 위 왼쪽. */
    fun label(month: Int) = Cell(left(month), top(month), cellWidth * 7, labelHeight)

    fun cell(month: Int, day: Int): Cell {
        val i = firstDay[month] + day - 1
        return Cell(left(month) + (i % 7) * cellWidth, top(month) + labelHeight + (i / 7) * cellHeight, cellWidth, cellHeight)
    }

    /** ([x], [y])가 속한 달. 달 사이의 틈은 가까운 쪽으로 본다. */
    fun monthAt(x: Float, y: Float): Int {
        val column = ((x + cellWidth * MONTH_GAP / 2f) / (cellWidth * (7 + MONTH_GAP))).toInt().coerceIn(0, columns - 1)
        val row = (rows - 1 downTo 0).firstOrNull { y >= tops[it] } ?: 0
        return first + row * columns + column
    }

    /** ([x], [y])에서 가장 가까운, [dates]에 있는 날. 칸이 작아 손가락이 빗나가도 옆 칸까지는 찾아 준다. */
    fun nearest(x: Float, y: Float, dates: Set<String>, reach: Float = cellWidth * 1.3f): String? {
        var best: String? = null
        var least = reach
        for (m in months) for (d in 1..days[m]) {
            val c = cell(m, d)
            val away = hypot(c.centerX - x, c.centerY - y)
            if (away < least) dateOf(year, m, d).takeIf { it in dates }?.let { best = it; least = away }
        }
        return best
    }

    private companion object { const val MONTH_GAP = 0.55f }   // 칸 너비에 대한 비율
}

/** 연력을 그린다. 표의 선과 칸은 없고, 그림이 없는 날은 작은 점, 앞으로 올 날은 더 옅은 점이다. 화면과 저장용 이미지가 같이 쓴다. */
internal class YearPainter(typeface: Typeface) {
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = TEAL }
    private val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()

    /**
     * [picture]는 배경을 뺀 작은 그림. 아직 읽는 중인 날은 비워 둔다. [today]가 null이면 오늘을 표시하지 않는다.
     * [focus]월은 [zoom]에 따라 바뀐다. 1 이상이면 다른 달과 같은 작은 달, 0이면 월 달력(그림 없는 날은 점 대신 숫자), -1이면 [day]일만 남는다.
     * 나머지 달은 [others]만큼 진하게 그린다. [withFocus]가 false면 나머지 달만 그린다. [place]는 그때의 자리다.
     */
    fun draw(
        canvas: Canvas, layout: YearLayout, marked: Set<String>, picture: (String) -> Bitmap?, now: String, today: String?,
        place: ZoomPlace = ZoomPlace(0f, 0f, 0f, 0f, 1f, 1f), zoom: Float = 1f, focus: Int = 0, day: Int = 1, others: Float = 1f, withFocus: Boolean = true,
        /** 숫자 크기. 칸 너비에 대한 비율. */ numberSize: Float = 0f, ringWidth: Float = Float.MAX_VALUE, ink: Int = INK,
        /** 달 숫자를 쓸지. */ labels: Boolean = true, /** 그림이 칸을 채우는 비율. 작을수록 그림 사이가 벌어진다. */ fill: Float = 0.95f,
    ) {
        val numbers = part(1f - kotlin.math.abs(zoom) * 2.2f)
        for (m in layout.months) {
            val here = m == focus
            if (if (here) !withFocus else others <= 0f) continue
            val name = place.map(layout.label(m))
            val w = name.width / 7f
            paint(label, if (today != null && today.startsWith(dateOf(layout.year, m, 1).take(7))) TEAL else MONTH, if (here) part(zoom * 2f - 1f) else others)
            label.textSize = w * 0.95f
            label.textAlign = Paint.Align.LEFT
            if (labels && label.alpha > 0) canvas.drawText("${m + 1}", name.left + w * 0.2f, name.top + name.height * 0.82f, label)
            for (d in 1..layout.days(m)) {
                val c = place.map(layout.cell(m, d))
                if (c.left > canvas.width || c.top > canvas.height || c.left + c.width < 0 || c.top + c.height < 0) continue
                val date = dateOf(layout.year, m, d)
                val shown = when {
                    !here -> others
                    zoom >= 0f -> 1f
                    d == day -> part((1f + zoom) * 4f)   // 들어갈 그림은 거의 다 커질 때까지 남는다.
                    else -> part(1f + zoom * 1.7f)
                }
                val image = picture(date)
                if (image != null) {
                    val fit = min(c.width * fill / image.width, c.height * fill / image.height)
                    val hw = image.width * fit / 2f
                    val hh = image.height * fit / 2f
                    box.set(c.centerX - hw, c.centerY - hh, c.centerX + hw, c.centerY + hh)
                    picturePaint.alpha = (shown * 255).toInt()
                    canvas.drawBitmap(image, null, box, picturePaint)
                } else if (date !in marked) {
                    paint(dot, when { date == today -> TEAL; date > now -> LATER; else -> EMPTY }, if (here) part(zoom * 2.5f - 1f) else others)
                    if (dot.alpha > 0) canvas.drawCircle(c.centerX, c.centerY, min(c.width, c.height) * (if (date == today) 0.13f else 0.07f), dot)
                    if (here && numbers > 0f) {
                        paint(label, if (date == today) TEAL else ink, numbers * (if (date == today) 1f else if (date > now) 0.3f else 0.65f))
                        label.textSize = c.width * numberSize
                        label.textAlign = Paint.Align.CENTER
                        canvas.drawText("$d", c.centerX, c.centerY + label.textSize * 0.34f, label)
                    }
                }
                if (date == today && date in marked) {
                    box.set(c.left, c.top, c.left + c.width, c.top + c.height)
                    paint(ring, TEAL, shown * part(1f + zoom * 2f))
                    ring.strokeWidth = min(c.width * 0.08f, ringWidth)
                    canvas.drawRoundRect(box, c.width * 0.18f, c.width * 0.18f, ring)
                }
            }
        }
    }

    private fun part(v: Float) = v.coerceIn(0f, 1f)
    private fun paint(p: Paint, color: Int, alpha: Float) { p.color = color; p.alpha = (alpha * 255).toInt() }

    companion object {
        /** 투명한 그림의 어두운 선이 묻히지 않게 연력은 늘 밝은 바탕에 그린다. */
        const val GROUND = 0xFFF4F0E7.toInt()
        const val INK = 0xFF1E2D4C.toInt()
        private const val TEAL = 0xFF008484.toInt()
        private const val MONTH = 0xFFA39C8D.toInt()
        private const val EMPTY = 0xFFC4BCAB.toInt()
        private const val LATER = 0xFFE3DDD0.toInt()
    }
}

/** 연도와 연력을 담은 저장용 이미지. */
internal fun renderYearPoster(typeface: Typeface, year: Int, marked: Set<String>, pictures: Map<String, Bitmap>, now: String): Bitmap {
    val width = 2160
    val side = 120f
    val head = 330f
    val layout = YearLayout(year, width - side * 2, Float.MAX_VALUE / 4, 3)
    val out = Bitmap.createBitmap(width, (head + layout.height + side).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(YearPainter.GROUND)
    val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = 170f; color = YearPainter.INK; textAlign = Paint.Align.CENTER }
    canvas.drawText("$year", width / 2f, 230f, title)
    canvas.translate(side, head)
    YearPainter(typeface).draw(canvas, layout, marked, pictures::get, now, null)
    return out
}

/** 그림이 있는 범위 [left, top, right, bottom)에 맞춰 자를 자리. 아주 작은 그림은 너무 커지지 않게 둘레를 남긴다. 빈 그림이면 null. */
internal fun cutoutBounds(pixels: IntArray, width: Int, height: Int): IntArray? {
    var l = width; var t = height; var r = 0; var b = 0
    for (y in 0 until height) for (x in 0 until width) if (pixels[y * width + x] ushr 24 > 24) {
        if (x < l) l = x
        if (x >= r) r = x + 1
        if (y < t) t = y
        b = y + 1
    }
    if (r <= l) return null
    val least = (max(width, height) * 0.45f).toInt()
    fun widen(from: Int, to: Int, limit: Int): Pair<Int, Int> {
        val size = max(to - from, min(least, limit))
        val start = ((from + to - size) / 2).coerceIn(0, limit - size)
        return start to start + size
    }
    val (x0, x1) = widen(l, r, width)
    val (y0, y1) = widen(t, b, height)
    return intArrayOf(x0, y0, x1, y1)
}

/** 종이와 한 장으로 합쳐진 옛 일기에서 종이를 걷어 낸다. 종이와 색이 비슷한 곳일수록 투명해진다. [picture]를 바로 고친다. */
internal fun clearPaper(picture: IntArray, paper: IntArray) {
    for (i in picture.indices) {
        var far = 0
        for (k in 0..16 step 8) far = max(far, kotlin.math.abs((picture[i] shr k and 255) - (paper[i] shr k and 255)))
        val keep = ((far - 16) * 255 / 32).coerceIn(0, 255)
        picture[i] = (picture[i] and 0xFFFFFF) or (keep shl 24)
    }
}
