package com.g1.sketchbook.brush

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** 둥근 촉으로 긋는 붓(볼펜, 연필, 크레파스, 수채화)의 질감 설정. 길이 값은 모두 선 반지름에 대한 비율이다. */
internal class TipLook(
    /** 선 안쪽의 진하기(0~1). */
    val body: Float,
    /** 가장자리에서 안쪽으로 진하기가 변하는 너비. 0이면 가장자리가 또렷하다. */
    val band: Float = 0f,
    /** 가장자리에 물감이 몰려 더 진해지는 정도. */
    val rim: Float = 0f,
    /** 가장자리로 갈수록 흐려지는지. */
    val feather: Boolean = false,
    /** 넓게 얼룩지는 정도. */
    val mottle: Float = 0f,
    /** 가장자리가 울퉁불퉁한 정도. */
    val wobble: Float = 0f,
    /** 종이 결을 누르는 힘. 클수록 결 사이까지 채운다. 0이면 종이 결을 쓰지 않는다. */
    val press: Float = 0f,
    /** 가장자리에서 누르는 힘이 빠지는 정도. */
    val lift: Float = 0f,
    /** 결의 경계가 부드러운 정도. */
    val soft: Float = 0.2f,
    /** 결 사이에도 남는 진하기. */
    val floor: Float = 0f,
    /** 굵은 종이 결을 쓸지. */
    val coarse: Boolean = false,
) {
    companion object {
        val Pen = TipLook(body = 1f)
        val Pencil = TipLook(body = 0.84f, band = 0.9f, press = 0.66f, lift = 0.42f, soft = 0.50f)
        val Crayon = TipLook(body = 0.95f, band = 0.5f, press = 0.74f, lift = 0.50f, soft = 0.24f, wobble = 0.12f, coarse = true)
        val Water = TipLook(body = 0.50f, band = 0.16f, rim = 0.20f, mottle = 0.26f, wobble = 0.22f)

        fun of(brush: BrushType): TipLook? = when (brush) {
            BrushType.PEN -> Pen
            BrushType.PENCIL -> Pencil
            BrushType.CRAYON -> Crayon
            BrushType.WATER -> Water
            BrushType.GOUACHE, BrushType.OIL -> null
        }
    }
}

/** 손가락을 따라 그려지는 선 하나. [moveTo]로 시작해 [lineTo]를 부르고 [finish]로 끝낸다. */
internal interface LiveStroke {
    fun moveTo(x: Float, y: Float)
    /** [width]는 처음 굵기에 대한 이 자리의 굵기 비율. */
    fun lineTo(x: Float, y: Float, width: Float = 1f)
    fun finish()
}

/**
 * 둥근 촉으로 긋는 선 하나. 픽셀마다 "가장자리에서 얼마나 안쪽인지"의 최댓값만 [cover]에 남기고 그 값으로 진하기를 정한다.
 * 그래서 같은 자리를 여러 구간이 지나가도 이음매나 겹친 자국이 생기지 않고, 이미 다 찬 픽셀은 건너뛰어 가볍다.
 * 종이 결은 캔버스에 고정돼 있어 여러 번 칠하면 같은 결이 점점 진해진다.
 *
 * [cover]는 그림판과 같은 크기이고 선을 시작할 때 모두 0이어야 한다. [grainPx]는 화면 1px이 캔버스에서 차지하는 px.
 */
internal class TipStroke(
    private val look: TipLook, width: Float, color: Int, seed: Int, grainPx: Float,
    private val cover: ByteArray, private val board: PixelBoard, private val onPainted: (Int, Int, Int, Int) -> Unit,
) : LiveStroke {
    private val r = max(0.5f, width / 2f)
    private val rgb = color and 0xFFFFFF
    private val bandPx = max(1.5f, r * look.band)
    private val wob = look.wobble * r
    private val wobScale = min(1f, 51f / max(6f, r * 0.7f))
    private val mottleScale = min(1f, 51f / max(40f, r * 1.2f))
    private val grainScale = 1f / max(1f, grainPx * 0.6f)
    private val shift = seed and 255
    private val plain = look.mottle == 0f && look.press == 0f

    // 안쪽 깊이(0~255)마다 미리 계산해 둔 진하기와, 그 깊이에서 물감이 묻는 종이 결의 높이.
    private val strength = FloatArray(256)
    private val hold = FloatArray(256)
    private val solid = IntArray(256)

    private var px = 0f
    private var py = 0f
    private var pw = 1f
    private var midX = 0f
    private var midY = 0f
    private var midW = 1f
    private var moved = false

    private var buf = IntArray(0)
    private var left = 0
    private var top = 0
    private var right = 0
    private var bottom = 0
    private var touched = false

    init {
        // 가는 선은 결에 끊기면 읽기 어려워서 더 세게 누른다.
        val firm = 0.22f * (1f - r / 14f).coerceIn(0f, 1f)
        for (v in 0..255) {
            val p = v / 255f
            val edge = if (look.feather) p * p * (3f - 2f * p) else min(1f, p * bandPx)
            val ring = if (look.rim == 0f) 0f else (1f - p) * look.rim
            strength[v] = (look.body + ring) * edge
            hold[v] = look.press + firm - look.lift * (1f - p)
            solid[v] = ((strength[v].coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24) or rgb
        }
    }

    override fun moveTo(x: Float, y: Float) { px = x; py = y; midX = x; midY = y }

    override fun lineTo(x: Float, y: Float, width: Float) {
        // 아주 짧은 움직임은 모아서 한 번에 그린다.
        if (hypot(x - px, y - py) < max(1f, r * 0.12f)) return
        if (!moved) { pw = width; midW = width }
        val mx = (px + x) / 2f
        val my = (py + y) / 2f
        val mw = (pw + width) / 2f
        // 뾰족하게 꺾은 모서리는 둥글리지 않고 끝까지 갔다가 돌아온다.
        if ((px - midX) * (x - px) + (py - midY) * (y - py) < 0f) {
            curve((midX + px) / 2f, (midY + py) / 2f, px, py, pw)
            curve((px + mx) / 2f, (py + my) / 2f, mx, my, mw)
        } else curve(px, py, mx, my, mw)
        px = x; py = y; pw = width
        moved = true
    }

    override fun finish() {
        if (moved) curve((midX + px) / 2f, (midY + py) / 2f, px, py, pw)
        else paint(px, py, px, py) { segment(px, py, r, px, py, r) }
    }

    /** 지난번에 멈춘 자리에서 ([x1], [y1])까지 부드럽게 휘는 선을 짧은 구간으로 나눠 그린다. */
    private fun curve(cx: Float, cy: Float, x1: Float, y1: Float, w1: Float) {
        val x0 = midX
        val y0 = midY
        val w0 = midW
        val length = hypot(cx - x0, cy - y0) + hypot(x1 - cx, y1 - cy)
        // 곧은 구간은 나눌 필요가 없다. 휘어진 만큼만 잘게 나눈다.
        val bend = abs((cx - x0) * (y1 - y0) - (cy - y0) * (x1 - x0)) / max(1f, hypot(x1 - x0, y1 - y0))
        val n = ceil(max(sqrt(bend) * 2f, length / max(64f, r * 2f))).toInt().coerceIn(1, 400)
        var ax = x0
        var ay = y0
        var ar = r * w0
        for (i in 1..n) {
            val t = i.toFloat() / n
            val u = 1f - t
            val bx = u * u * x0 + 2 * u * t * cx + t * t * x1
            val by = u * u * y0 + 2 * u * t * cy + t * t * y1
            val br = r * (w0 + (w1 - w0) * t)
            paint(ax, ay, bx, by) { segment(ax, ay, ar, bx, by, br) }
            ax = bx; ay = by; ar = br
        }
        midX = x1; midY = y1; midW = w1
    }

    private inline fun paint(x0: Float, y0: Float, x1: Float, y1: Float, draw: () -> Unit) {
        val pad = r + wob / 2f + 1.5f
        left = max(0, floor(min(x0, x1) - pad).toInt())
        top = max(0, floor(min(y0, y1) - pad).toInt())
        right = min(board.width, ceil(max(x0, x1) + pad).toInt() + 1)
        bottom = min(board.height, ceil(max(y0, y1) + pad).toInt() + 1)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return
        if (buf.size < w * h) buf = IntArray(w * h * 5 / 4)
        board.read(buf, left, top, w, h)
        touched = false
        draw()
        if (touched) {
            board.write(buf, left, top, w, h)
            onPainted(left, top, right, bottom)
        }
    }

    private fun segment(ax: Float, ay: Float, ra: Float, bx: Float, by: Float, rb: Float) {
        val dx = bx - ax
        val dy = by - ay
        val lengthSq = dx * dx + dy * dy
        val perLength = if (lengthSq > 1e-6f) 1f / lengthSq else 0f
        val reach = max(ra, rb) + wob / 2f + 0.5f
        val slab = reach * sqrt(lengthSq)
        val grain = if (look.coarse) PaintNoise.coarseTooth else PaintNoise.fineTooth
        val blotch = PaintNoise.blotch
        val w = right - left
        for (y in top until bottom) {
            val oy = y - ay
            var from = left
            var to = right - 1
            if (abs(dy) > 0.01f) {
                // 선을 감싸는 띠 밖은 계산하지 않는다.
                val a = ax + (oy * dx - slab) / dy
                val b = ax + (oy * dx + slab) / dy
                from = max(from, floor(min(a, b)).toInt())
                to = min(to, ceil(max(a, b)).toInt())
            }
            val row = y * board.width
            val out = (y - top) * w - left
            val wobRow = (((y + shift) * wobScale).toInt() and 255) * 256
            val mottleRow = (((y + shift) * mottleScale).toInt() and 255) * 256
            val grainRow = ((y * grainScale).toInt() and 255) * 256
            for (x in from..to) {
                val old = cover[row + x].toInt() and 0xFF
                if (old == 255) continue
                val ox = x - ax
                var t = (ox * dx + oy * dy) * perLength
                if (t < 0f) t = 0f else if (t > 1f) t = 1f
                val ex = ox - dx * t
                val ey = oy - dy * t
                val distSq = ex * ex + ey * ey
                var rr = ra + (rb - ra) * t + 0.5f
                if (wob > 0f) rr += (blotch[wobRow + (((x + shift) * wobScale).toInt() and 255)] - 0.5f) * wob
                if (rr <= 0f || distSq >= rr * rr) continue
                val deep = rr - bandPx
                val v = if (deep > 0f && distSq <= deep * deep) 255 else min(255, ((rr - sqrt(distSq)) / bandPx * 255f).toInt())
                if (v <= old) continue
                cover[row + x] = v.toByte()
                touched = true
                if (plain) { buf[out + x] = solid[v]; continue }
                var alpha = strength[v]
                if (look.mottle > 0f) alpha *= 1f + (blotch[mottleRow + (((x + shift) * mottleScale).toInt() and 255)] - 0.5f) * look.mottle * 2f
                if (look.press > 0f) {
                    val k = (hold[v] - grain[grainRow + ((x * grainScale).toInt() and 255)]) / look.soft + 0.5f
                    alpha *= if (k >= 1f) 1f else if (k <= 0f) look.floor else look.floor + (1f - look.floor) * k * k * (3f - 2f * k)
                }
                buf[out + x] = ((alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24) or rgb
            }
        }
    }
}
