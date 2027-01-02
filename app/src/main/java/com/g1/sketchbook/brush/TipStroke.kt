package com.g1.sketchbook.brush

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** 둥근 촉으로 긋는 붓(볼펜, 만년필, 크레파스, 수채화, 질감 잉크)의 질감 설정. 길이 값은 모두 선 반지름에 대한 비율이다. */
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
    /** 빈 곳이 긋는 방향으로 길게 긁히는 정도. 0이면 점처럼 흩어진다. */
    val streak: Float = 0f,
    /** 길게 긁힌 틈 하나의 크기(결 알갱이를 1로). */
    val sliver: Float = 1f,
    /** 가장자리가 종이 결을 따라 끊기는 깊이(화면 px). */
    val ragged: Float = 0f,
    /** 번지는 너비가 자리마다 다른 정도. 어떤 곳은 또렷하고 어떤 곳은 넓게 번진다. */
    val bleed: Float = 0f,
    /** 종이 결을 따라 물감이 알갱이로 앉는 정도. */
    val speckle: Float = 0f,
    /** 얼룩 하나의 크기(화면 px). 0이면 선 굵기에 맞춘다. */
    val cloud: Float = 0f,
    /** 종이 결 알갱이의 크기(고운 결을 1로). */
    val tooth: Float = 1f,
    /** 왼쪽 위에서 빛을 받은 것처럼 결을 따라 오톨도톨해 보이는 정도. [opaque]와 같이 쓴다. */
    val relief: Float = 0f,
    /** 자리마다 색이 살짝 따뜻하거나 차가워지는 정도(0~255 중 몇). [opaque]와 같이 쓴다. */
    val warmth: Float = 0f,
    /** 얼룩을 진하기가 아니라 색의 밝고 어두움으로 낼지. 그러면 안쪽이 완전히 덮여 뒤에 그린 것이 비치지 않는다. */
    val opaque: Boolean = false,
) {
    companion object {
        val Pen = TipLook(body = 1f)
        /** 크레파스: 색이 도톰하게 덮이고 종이 결이 오톨도톨 비친다. 가끔 남는 흰 틈은 덧칠하면 채워진다. */
        val Crayon = TipLook(body = 1f, opaque = true, band = 0.15f, feather = true, press = 0.90f, lift = 0.22f, soft = 0.22f, wobble = 0.06f, ragged = 4f,
            streak = 0.9f, sliver = 1.8f, tooth = 1.3f, mottle = 0.05f, speckle = 0.06f, relief = 0.40f, warmth = 8f)
        /** 물이 많은 수채화: 옅고, 가장자리가 종이로 번지고, 군데군데 물감이 고인다. */
        val Wet = TipLook(body = 0.40f, band = 0.34f, rim = 0.10f, feather = true, mottle = 0.48f, wobble = 0.42f, ragged = 1.6f, bleed = 0.85f, speckle = 0.06f)
        /** 물이 적은 수채화: 진하고, 가장자리가 종이 결을 따라 또렷하게 끊기고, 결 사이에 물감이 앉는다. */
        val Damp = TipLook(body = 0.64f, band = 0.07f, rim = 0.20f, mottle = 0.26f, wobble = 0.16f, ragged = 3.2f, speckle = 0.11f)
        /** 질감 잉크: 안쪽이 완전히 덮이고, 잔잔한 얼룩이 색의 밝고 어두움으로 남는다. */
        val Ink = TipLook(body = 1f, opaque = true, band = 0.08f, mottle = 0.17f, wobble = 0.03f, ragged = 1.3f, speckle = 0.07f, cloud = 13f)

        fun of(brush: BrushType): TipLook? = when (brush) {
            BrushType.BALL, BrushType.PEN -> Pen
            BrushType.CRAYON -> Crayon
            BrushType.WATER -> Wet
            BrushType.WATER_DRY -> Damp
            BrushType.INK -> Ink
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
 * 번짐 무늬는 깊이가 더 깊어진 픽셀에서만 계산한다.
 * 그래서 같은 자리를 여러 구간이 지나가도 이음매나 겹친 자국이 생기지 않고, 이미 다 찬 픽셀은 건너뛰어 가볍다.
 * 종이 결이 있는 붓([TipLook.press])은 촉이 떠났다가 다시 지나간 자리를 새로 칠한 것으로 보고([visit]) 빈 곳의 위치를 바꿔,
 * 한 선 안에서든 다른 선으로든 덧칠할수록 채워진다.
 *
 * [cover]는 그림판과 같은 크기이고 선을 시작할 때 모두 0이어야 한다. [grainPx]는 화면 1px이 캔버스에서 차지하는 px.
 */
internal class TipStroke(
    private val look: TipLook, width: Float, color: Int, seed: Int, grainPx: Float,
    private val cover: ShortArray, private val board: PixelBoard, private val onPainted: (Int, Int, Int, Int) -> Unit,
) : LiveStroke {
    private val r = max(0.5f, width / 2f)
    private val rgb = color and 0xFFFFFF
    private val bandPx = max(1.5f, r * look.band)
    private val wob = look.wobble * r
    private val rag = min(look.ragged * grainPx, r * 0.5f)
    private val ragScale = 1f / max(1f, grainPx * 0.9f)
    private val spread = wob + rag
    /** [cover]의 0~255가 나타내는 깊이(px). 가장 바깥으로 번진 자리부터 무늬와 상관없이 꽉 차는 자리까지다. */
    private val span = spread + bandPx * (1f + look.bleed)
    private val patient = if (look.bleed > 0f) 0.2f else 0.12f
    // 번짐 무늬의 한 얼룩(64px)을 선 굵기에 맞춘다.
    private val wobScale = min(1.6f, 64f / max(8f, r * 1.3f))
    private val mottleScale = if (look.cloud > 0f) 64f / (look.cloud * grainPx) else min(1f, 64f / max(56f, r * 1.7f))
    // 굵은 선일수록 결도 조금 굵어진다.
    private val grainScale = 1f / max(0.8f, grainPx * 0.6f * if (look.press > 0f) (r / 30f).coerceIn(0.7f, 1.05f) * look.tooth else 1f)
    private val sliverScale = grainScale / look.sliver
    private val layered = look.press > 0f
    private val grainX = if (layered) seed ushr 8 and 255 else 0
    private val grainY = if (layered) seed ushr 16 and 255 else 0
    /** 촉이 한 자리를 벗어나는 데 걸리는 길이. 이만큼 지난 뒤에 다시 닿으면 덧칠이다. */
    private val window = r * 2.4f + 4f
    /** 지금까지 그은 길이. */
    private var travel = 0f
    private val shift = seed and 255
    private val plain = look.mottle == 0f && look.press == 0f && look.speckle == 0f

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
        if (hypot(x - px, y - py) < max(1f, r * patient)) return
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
        val pad = r + spread / 2f + 1.5f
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
        val reach = max(ra, rb) + spread / 2f + 0.5f
        val slab = reach * sqrt(lengthSq)
        val grain = PaintNoise.fineTooth
        val length = sqrt(lengthSq)
        val unit = if (length > 1e-3f) 1f / length else 0f
        val flow = PaintNoise.bleed
        val ragTooth = PaintNoise.coarseTooth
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
            val wobY = (y + shift) * wobScale
            val bandRow = ((wobY + 90f).toInt() and 255) * 256
            val mottleRow = (((y + shift) * mottleScale).toInt() and 255) * 256
            val ragRow = ((y * ragScale).toInt() and 255) * 256
            val grainRow = ((y * grainScale).toInt() and 255) * 256
            for (x in from..to) {
                val kept = cover[row + x].toInt() and 0xFFFF
                var old = kept and 0xFF
                if (old == 255 && !layered) continue
                val ox = x - ax
                var t = (ox * dx + oy * dy) * perLength
                if (t < 0f) t = 0f else if (t > 1f) t = 1f
                var visit = 0
                var pass = 0
                if (layered) {
                    // [cover]의 위쪽 비트: 몇 번째 덧칠인지(3비트)와 언제 닿았는지(5비트).
                    pass = ((travel + length * t) / window).toInt() and 31
                    if (kept != 0) {
                        visit = kept ushr 13
                        if ((pass - (kept ushr 8) and 31) > 1) { if (visit == 7) continue; visit++; old = 0 }
                        else if (old == 255) continue
                    }
                }
                val ex = ox - dx * t
                val ey = oy - dy * t
                val distSq = ex * ex + ey * ey
                val rr = ra + (rb - ra) * t + 0.5f + spread / 2f
                if (distSq >= rr * rr) continue
                val full = rr - span
                val depth = if (full > 0f && distSq <= full * full) 255 else min(255, ((rr - sqrt(distSq)) / span * 255f).toInt())
                if (depth <= old) continue
                cover[row + x] = (depth or (pass shl 8) or (visit shl 13)).toShort()
                touched = true      // 색이 안 묻어도 [cover]를 적었으면 알려야 다음 선 전에 지워진다
                var v = depth
                if (spread > 0f && depth < 255) {
                    var inside = depth * span / 255f - spread / 2f
                    inside += (smooth(flow, (x + shift) * wobScale, wobY) - 0.5f) * wob + (ragTooth[ragRow + ((x * ragScale).toInt() and 255)] - 0.5f) * rag
                    if (inside <= 0f) continue
                    val band = if (look.bleed == 0f) bandPx
                    else max(1.5f, bandPx * (1f + (flow[bandRow + (((x + shift) * wobScale + 40f).toInt() and 255)] - 0.5f) * 2f * look.bleed))
                    v = min(255, (inside / band * 255f).toInt())
                }
                touched = true
                if (plain) { buf[out + x] = solid[v]; continue }
                var alpha = if (look.opaque) 1f else strength[v]
                var warm = 0f
                if (look.mottle > 0f) {
                    var n = flow[mottleRow + (((x + shift) * mottleScale).toInt() and 255)]
                    // 잔 얼룩은 같은 무늬가 금방 되풀이되므로, 크기가 다른 것을 돌려서 겹친다.
                    if (look.cloud > 0f) n = (n + flow[(((x - y + 4096) * mottleScale * 0.43f).toInt() and 255) * 256 + (((x + y) * mottleScale * 0.43f).toInt() and 255)]) * 0.5f
                    alpha *= 1f + (n - 0.5f) * look.mottle * 2f
                }
                if (look.speckle > 0f) alpha *= 1f + (0.5f - grain[grainRow + ((x * grainScale).toInt() and 255)]) * look.speckle * 2f
                if (look.relief > 0f) {
                    val gx = x * grainScale; val gy = y * grainScale
                    alpha -= (smooth(grain, gx + 1.1f, gy + 1.1f) - smooth(grain, gx, gy)) * look.relief
                    warm = (ragTooth[((y * grainScale * 0.9f).toInt() + 77 and 255) * 256 + ((x * grainScale * 0.9f).toInt() and 255)] - 0.5f) * 2f * look.warmth
                }
                // 불투명한 붓은 여기까지의 값이 색의 밝고 어두움이고, 진하기는 따로 정한다.
                val tone = alpha - 1f
                if (look.opaque) alpha = strength[v]
                if (look.press > 0f) {
                    val gx = x * grainScale + grainX + visit * 83
                    val gy = y * grainScale + grainY + visit * 149
                    var tooth = smooth(grain, gx, gy)
                    if (look.streak > 0f) {
                        val q = (ox * dy - oy * dx) * unit * sliverScale + 4096 + grainX + visit * 61
                        val s = (travel + length * t) * sliverScale * 0.12f + grainY
                        tooth += (smooth(grain, q, s) - tooth) * look.streak
                    }
                    val k = (hold[v] - tooth) / look.soft + 0.5f
                    alpha *= if (k >= 1f) 1f else if (k <= 0f) look.floor else look.floor + (1f - look.floor) * k * k * (3f - 2f * k)
                }
                var a = (alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                if (layered) a = max(a, buf[out + x] ushr 24)
                buf[out + x] = (a shl 24) or if (look.opaque) tinted(tone, warm) else rgb
            }
        }
        travel += length
    }

    /** 물감 색을 [by]만큼 바꾼다. 옅은 자리는 흰 쪽으로, 진한 자리는 같은 색이 짙어지게 해서 회색 얼룩이 끼지 않게 한다. */
    private fun tinted(by: Float, warm: Float): Int {
        var c = 0
        for (k in 0..16 step 8) {
            val v = (rgb shr k and 0xFF).toFloat()
            c = c or ((if (by < 0f) v - (255f - v) * by else v * (1f - by * (255f - v) / 255f) + warm * (k / 8 - 1)).toInt().coerceIn(0, 255) shl k)
        }
        return c
    }

    /** 256칸 무늬를 칸 사이까지 부드럽게 읽는다. 그냥 읽으면 굵은 붓의 가장자리가 계단처럼 보인다. */
    private fun smooth(tile: FloatArray, x: Float, y: Float): Float {
        val xi = x.toInt(); val yi = y.toInt()
        val u = x - xi; val v = y - yi
        val x0 = xi and 255; val x1 = xi + 1 and 255
        val a = (yi and 255) * 256; val b = (yi + 1 and 255) * 256
        val top = tile[a + x0] + (tile[a + x1] - tile[a + x0]) * u
        val low = tile[b + x0] + (tile[b + x1] - tile[b + x0]) * u
        return top + (low - top) * v
    }
}
