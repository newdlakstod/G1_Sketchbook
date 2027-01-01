package com.g1.sketchbook.brush

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** 물감 붓(과슈, 유화)의 질감 설정. 값은 모두 "폭 62px짜리 선"을 기준으로 정했고, 실제 폭에 맞춰 늘이고 줄인다.
 *  샘플과 같은 값이다(`docs/reviews/2027-01-01-paint-brushes.html`의 과슈 1, 유화 2). */
internal enum class PaintLook(
    /** 붓털 한 가닥의 굵기. */
    val bristle: Float,
    /** 옆 가장자리가 들쭉날쭉한 정도. */
    val edge: Float,
    /** 선 양끝이 갈라지는 길이. */
    val tip: Float,
    /** 물감이 마르기까지의 길이(선 폭의 몇 배). */
    val load: Float,
    /** 다 말랐을 때 종이가 비치는 정도. 0이면 아무리 길게 그어도 마르지 않고 빈틈없이 덮는다. */
    val dry: Float,
    /** 붓털마다 밝기가 다른 정도. */
    val tone: Float,
    /** 넓게 얼룩지는 정도. */
    val mottle: Float,
    /** 붓털마다 색감이 다른 정도. */
    val hue: Float,
    /** 가장자리에 물감이 솟은 높이. */
    val ridge: Float,
    /** 붓털 자국의 높이. */
    val relief: Float,
    /** 높이를 빛과 그림자로 바꾸는 세기. */
    val light: Float,
    /** 반짝임. */
    val gloss: Float,
) {
    GOUACHE(5f, 3.5f, 10f, 1f, 0f, 0.06f, 0.09f, 0f, 0f, 0f, 0f, 0f),
    OIL(10f, 6f, 26f, 26f, 0.10f, 0.16f, 0.05f, 0.16f, 3.4f, 5f, 0.13f, 0.45f),
}

/** [PaintStroke]가 칠하는 그림판. 좌표는 캔버스 px, 색은 ARGB(알파를 곱하지 않은 값). */
internal interface PixelBoard {
    val width: Int
    val height: Int
    fun read(into: IntArray, left: Int, top: Int, w: Int, h: Int)
    fun write(from: IntArray, left: Int, top: Int, w: Int, h: Int)
}

/**
 * 물감 붓으로 긋는 선 하나. 붓털 결이 손가락이 움직인 방향을 따라 이어져야 해서, 점을 찍는 다른 붓과 달리 선을 짧은
 * 구간으로 나눠 그 안의 픽셀마다 "선을 따라 얼마나 왔고 가운데서 얼마나 벗어났는지"를 구해 칠한다.
 * 새로 지나간 구간만 칠하므로 선이 길어져도 느려지지 않는다. 손가락을 바로 따라와야 하므로 그림판은 한 번에 한 번만 읽고
 * 쓰며([paint]), 구간마다 줄별로 칠할 자리만 골라 계산한다([fill]).
 *
 * [moveTo]로 시작해 [lineTo]를 부르고 [finish]로 끝낸다. 칠할 때마다 [onPainted]로 바뀐 범위(왼쪽, 위, 오른쪽, 아래)를 알린다.
 */
internal class PaintStroke(
    private val look: PaintLook, width: Float, color: Int, private val seed: Int, private val board: PixelBoard,
    private val onPainted: (Int, Int, Int, Int) -> Unit,
) : LiveStroke {
    private val r = max(1f, width / 2f)
    private val k = r * 2f / 62f
    // 아주 굵은 선은 붓털까지 같이 커지면 끝이 뾰족하게 튄다 — 결의 크기는 어느 정도에서 멈춘다.
    private val fine = min(k, 1.3f)
    private val bristle = max(1.6f, look.bristle * fine)
    private val edgeWob = look.edge * fine
    private val tip = look.tip * fine
    private val ridgeAt = 5f * k
    private val ridgeWide = max(0.8f, 4.5f * k)
    private val ridgeSlope = look.ridge * k / ridgeWide
    private val dryLength = max(260f, r * 2f * look.load)
    private val red = (color shr 16 and 0xFF).toFloat()
    private val green = (color shr 8 and 0xFF).toFloat()
    private val blue = (color and 0xFF).toFloat()
    private val step = (r * 0.3f).coerceIn(2.5f, 14f)

    /** 선을 가로지르는 붓털 모양. 선을 따라 조금씩 변하므로 구간 양끝의 값을 이어서 쓴다. */
    private class Ribs(n: Int) {
        val jag = FloatArray(n)
        val tone = FloatArray(n)
        val slope = FloatArray(n)
        val hue = FloatArray(n)
        var wobNeg = 0f
        var wobPos = 0f
    }

    private class Joint(val x: Float, val y: Float, val tx: Float, val ty: Float, val s: Float, val ribs: Ribs)

    private val reach = ceil(r + edgeWob + 1f).toInt()
    private val ribCount = reach * 2 + 2
    private val rib = FloatArray(ribCount + 2)
    private val capReach = hypot(r + edgeWob, r + tip * 1.35f) + 2f
    private var last: Joint? = null
    private var px = 0f
    private var py = 0f
    private var midX = 0f
    private var midY = 0f
    private var moved = false

    // 그림판에서 읽어 온 조각. 이 안에서만 칠하고 한꺼번에 돌려 놓는다.
    private var buf = IntArray(0)
    private var left = 0
    private var top = 0
    private var right = 0
    private var bottom = 0
    private var touched = false

    // 구간 양끝의 붓털 모양은 동시에 두 개만 쓰이므로 돌려 가며 다시 쓴다(긋는 동안 메모리를 새로 잡지 않게).
    private val spare = Array(3) { Ribs(ribCount) }
    private var nextSpare = 0

    override fun moveTo(x: Float, y: Float) { px = x; py = y; midX = x; midY = y }

    /** 물감 붓은 속도로 굵기가 변하지 않아 [width]를 쓰지 않는다. */
    override fun lineTo(x: Float, y: Float, width: Float) {
        // 아주 짧은 움직임은 손떨림이라 방향이 마구 바뀐다 — 모아서 처리한다.
        if (hypot(x - px, y - py) < max(2f, r * 0.2f)) return
        val mx = (px + x) / 2f
        val my = (py + y) / 2f
        curve(midX, midY, px, py, mx, my)
        px = x; py = y; midX = mx; midY = my
    }

    override fun finish() {
        if (!moved) {
            // 제자리에서 톡 찍은 점.
            val j = joint(px, py, 0.96f, -0.28f, 0f)
            paint(px, py, px, py, capReach) {
                fill(j, j, CAP_START, 1f, 0.15f)
                fill(j, j, CAP_END, 1f, 0.15f)
            }
            return
        }
        curve(midX, midY, (midX + px) / 2f, (midY + py) / 2f, px, py)
        last?.let { paint(it.x, it.y, it.x, it.y, capReach) { fill(it, it, CAP_END, 0.35f, 1f) } }
    }

    /** 두 점을 감싸고 사방으로 [pad]만큼 넓힌 자리를 읽어 와 [draw]로 칠하고 돌려 놓는다. */
    private inline fun paint(x0: Float, y0: Float, x1: Float, y1: Float, pad: Float, draw: () -> Unit) {
        left = max(0, floor(min(x0, x1) - pad).toInt())
        top = max(0, floor(min(y0, y1) - pad).toInt())
        right = min(board.width, ceil(max(x0, x1) + pad).toInt() + 1)
        bottom = min(board.height, ceil(max(y0, y1) + pad).toInt() + 1)
        val w = right - left
        val h = bottom - top
        val visible = w > 0 && h > 0
        if (visible) {
            if (buf.size < w * h) buf = IntArray(w * h * 5 / 4)
            board.read(buf, left, top, w, h)
        } else { right = left; bottom = top }
        touched = false
        draw()
        if (visible && touched) {
            board.write(buf, left, top, w, h)
            onPainted(left, top, right, bottom)
        }
    }

    private fun curve(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float) {
        val length = (hypot(cx - x0, cy - y0) + hypot(x1 - cx, y1 - cy) + hypot(x1 - x0, y1 - y0)) / 2f
        if (length < 0.01f) return
        val n = ceil(length / step).toInt().coerceIn(1, 4000)
        // 아주 길게 그은 구간은 나눠서, 비스듬한 선의 빈 곳까지 읽어 오지 않게 한다.
        val chunk = max(1, (max(r * 2f, 64f) / step).toInt())
        var i = if (moved) 1 else 0
        while (i <= n) {
            val to = min(n, i + chunk - 1)
            var minX = last?.x ?: x0
            var minY = last?.y ?: y0
            var maxX = minX
            var maxY = minY
            for (m in i..to) {
                val t = m.toFloat() / n
                val u = 1f - t
                val x = u * u * x0 + 2 * u * t * cx + t * t * x1
                val y = u * u * y0 + 2 * u * t * cy + t * t * y1
                minX = min(minX, x); maxX = max(maxX, x); minY = min(minY, y); maxY = max(maxY, y)
            }
            paint(minX, minY, maxX, maxY, if (moved) r + edgeWob + 2f else capReach) {
                for (m in i..to) {
                    val t = m.toFloat() / n
                    val u = 1f - t
                    var dx = u * (cx - x0) + t * (x1 - cx)
                    var dy = u * (cy - y0) + t * (y1 - cy)
                    var d = hypot(dx, dy)
                    if (d < 1e-4f) { dx = x1 - x0; dy = y1 - y0; d = hypot(dx, dy) }
                    if (d >= 1e-4f) advance(u * u * x0 + 2 * u * t * cx + t * t * x1, u * u * y0 + 2 * u * t * cy + t * t * y1, dx / d, dy / d)
                }
            }
            i = to + 1
        }
    }

    private fun advance(x: Float, y: Float, tx: Float, ty: Float) {
        val a = last
        if (a == null) {
            val j = joint(x, y, tx, ty, 0f)
            fill(j, j, CAP_START, 0.35f, 0.9f)
            last = j; moved = true
            return
        }
        val b = joint(x, y, tx, ty, a.s + hypot(x - a.x, y - a.y))
        if (a.tx * tx + a.ty * ty < 0.3f) {
            // 되꺾은 자리는 두 구간 사이가 비므로 둥글게 메운다.
            fill(a, a, CAP_END, 1f, 0f)
            fill(b, b, CAP_START, 1f, 0f)
        } else fill(a, b, SECTION, 0.35f, 0.9f)
        last = b
    }

    private fun joint(x: Float, y: Float, tx: Float, ty: Float, s: Float): Joint {
        val ribs = spare[nextSpare]
        nextSpare = (nextSpare + 1) % spare.size
        for (i in rib.indices) {
            val q = (i - 1 - reach).toFloat()
            val f1 = noise(q / bristle + 50f, s / (220f * k), seed)
            val f2 = noise(q / (bristle * 0.45f) + 90f, s / (130f * k), seed + 7)
            rib[i] = (f1 * 0.6f + f2 * 0.4f) * look.relief * fine
            if (i in 1..ribCount) {
                ribs.jag[i - 1] = f1 - 0.5f
                ribs.tone[i - 1] = f1 * 0.5f + f2 * 0.25f + noise(q / (bristle * 2.6f) + 20f, s / (300f * k), seed + 13) * 0.25f
                ribs.hue[i - 1] = if (look.hue == 0f) 0f else (noise(q / (bristle * 1.5f) + 7f, s / (420f * k), seed + 21) - 0.5f) * look.hue
            }
        }
        for (i in 0 until ribCount) ribs.slope[i] = (rib[i + 2] - rib[i]) / 2f
        val slow = max(step * 2f, 26f * k)
        val quick = max(step * 1.5f, 7f * k)
        ribs.wobNeg = ((noise(s / slow, 9f, seed) - 0.5f) + (noise(s / quick, 8f, seed) - 0.5f) * 0.5f) * edgeWob
        ribs.wobPos = ((noise(s / slow, 3f, seed) - 0.5f) + (noise(s / quick, 4f, seed) - 0.5f) * 0.5f) * edgeWob
        return Joint(x, y, tx, ty, s, ribs)
    }

    /** [a]에서 [b]까지의 구간, 또는 [a]의 앞뒤 끝을 칠한다. [round]는 끝이 둥근 정도(1이면 반원), [jagged]는 끝이 갈라지는 정도. */
    private fun fill(a: Joint, b: Joint, part: Int, round: Float, jagged: Float) {
        val w = right - left
        if (w <= 0) return
        val section = part == SECTION
        val dx = b.x - a.x
        val dy = b.y - a.y
        val turnX = b.tx - a.tx
        val turnY = b.ty - a.ty
        val turn = abs(turnX) + abs(turnY)
        val ra = a.ribs
        val rb = b.ribs
        // 시작점 가까이에서만 끝 모양을 따진다.
        val nearStart = section && a.s < r * round + tip + ridgeAt + ridgeWide * 3f
        val long = if (section) 0f else r * round + tip * 1.35f * jagged + 1f
        val wide = reach + if (section) abs(dx) + abs(dy) + reach * turn else 0f
        val pad = if (section) r + edgeWob + 2f else hypot(r + edgeWob, long) + 1f
        val y0 = max(top, floor(min(a.y, b.y) - pad).toInt())
        val y1 = min(bottom - 1, ceil(max(a.y, b.y) + pad).toInt())
        val grain = PaintNoise.grain
        val blotch = PaintNoise.blotch
        val lit = look.light > 0f
        val colored = look.hue > 0f
        val dries = look.dry > 0f
        val tx0 = a.tx
        val ty0 = a.ty
        val flip = if (part == CAP_START) -1f else 1f
        for (y in y0..y1) {
            val ay = y - a.y
            // 이 줄에서 칠할 가로 범위: 구간의 앞뒤 경계와 선 폭 안쪽.
            lo = left - a.x; hi = right - 1 - a.x
            clip(tx0 * flip, ay * ty0 * flip)
            if (section) clip(-b.tx, dx * b.tx - (ay - dy) * b.ty) else clip(-tx0 * flip, long - ay * ty0 * flip)
            clip(ty0, wide - ay * tx0)
            clip(-ty0, wide + ay * tx0)
            val from = max(left, ceil(lo + a.x - 0.01f).toInt())
            val to = min(right - 1, floor(hi + a.x + 0.01f).toInt())
            val rowAt = (y - top) * w - left
            val cellRow = (y and 255) * 256
            for (x in from..to) {
                val ax = x - a.x
                val d0 = ax * tx0 + ay * ty0
                var u = 0f
                var s = a.s
                var tx = tx0
                var ty = ty0
                var past = 0f       // 끝을 지나 나간 거리
                val q: Float
                if (section) {
                    val d1 = (ax - dx) * b.tx + (ay - dy) * b.ty
                    if (d0 < 0f || d1 >= 0f) continue
                    u = d0 / (d0 - d1)
                    tx += turnX * u; ty += turnY * u
                    if (turn > 0.15f) { val n = 1f / sqrt(tx * tx + ty * ty); tx *= n; ty *= n }
                    q = (ax - dx * u) * ty - (ay - dy * u) * tx
                    s += (b.s - s) * u
                } else {
                    if (if (part == CAP_START) d0 >= 0f else d0 < 0f) continue
                    past = d0 * flip
                    q = ax * ty - ay * tx
                }
                val aq = abs(q)
                if (aq >= reach) continue
                val at = q + reach
                val i = at.toInt()
                val f = at - i
                val side = r - aq - 1f + if (q > 0f) ra.wobPos + (rb.wobPos - ra.wobPos) * u else ra.wobNeg + (rb.wobNeg - ra.wobNeg) * u
                if (side <= 0f) continue
                val across = aq / r
                var end = Float.MAX_VALUE
                if (!section || nearStart) {
                    val bow = sqrt(max(0f, 1f - across * across)) * r * round
                    val jag = mix(ra.jag, rb.jag, i, f, u) * tip
                    end = when (part) {
                        SECTION -> s + jag * jagged + bow
                        CAP_START -> bow + jag * jagged - past
                        else -> bow + max(tip * 0.3f, (jag + tip * 0.15f) * 2f) * jagged - past
                    }
                }
                val rim = if (side < end) side else end
                if (rim <= 0f) continue
                var alpha = if (rim >= 1.6f) 1f else ease(rim * 0.625f)
                val tone = mix(ra.tone, rb.tone, i, f, u)
                val cell = cellRow + (x and 255)
                if (dries) {
                    val age = if (s >= dryLength * 0.92f) 0.92f else s / dryLength
                    val bare = look.dry * (0.12f + 0.88f * age * age) * (0.75f + 0.5f * across) - (tone * 0.828f + grain[cell] * 0.322f) + 0.05f
                    if (bare >= 0.07f) continue
                    if (bare > -0.07f) alpha *= 1f - ease((bare + 0.07f) * 7.142857f)
                }

                val shade = 1f + (tone - 0.5f) * look.tone + (blotch[cell] - 0.5f) * look.mottle
                var cr = red * shade
                var cg = green * shade
                var cb = blue * shade
                if (colored) {
                    val tint = mix(ra.hue, rb.hue, i, f, u)
                    cr += tint * 70f; cg += tint * 18f; cb -= tint * 75f
                }
                if (lit) {
                    // 높이가 바뀌는 방향을 화면 방향으로 돌려, 왼쪽 위에서 빛이 온다고 보고 밝기를 정한다.
                    var alongQ = mix(ra.slope, rb.slope, i, f, u) * 2f
                    var alongS = 0f
                    val z = (rim - ridgeAt) / ridgeWide
                    val zz = z * z
                    if (zz < 8f) {
                        var bump = 1f - zz * 0.125f     // (1 - z²/8)⁸ ≈ exp(-z²)
                        bump *= bump; bump *= bump; bump *= bump
                        val rise = -4f * z * bump * ridgeSlope
                        if (side <= end) alongQ += if (q > 0f) -rise else rise
                        else alongS += if (part == CAP_END) -rise else rise
                    }
                    val lean = (alongQ * (ty - tx) + alongS * (tx + ty)) * 0.5f * look.light
                    if (lean > 0f) {
                        val up = min(lean, 0.30f) * 0.75f
                        val shine = min(lean * 2.2f, 1f).let { it * it } * look.gloss * 127f
                        cr += (255f - cr) * up + shine; cg += (255f - cg) * up + shine; cb += (255f - cb) * up + shine
                    } else {
                        val down = 1f + max(lean, -0.32f)
                        cr *= down; cg *= down; cb *= down
                    }
                }
                val p = rowAt + x
                buf[p] = if (alpha >= 0.996f) (0xFF shl 24) or (byte(cr) shl 16) or (byte(cg) shl 8) or byte(cb) else over(buf[p], cr, cg, cb, alpha)
                touched = true
            }
        }
    }

    private var lo = 0f
    private var hi = 0f

    /** 가로 범위 [lo]..[hi]를 `slope * x + offset >= 0`인 쪽만 남긴다. */
    private fun clip(slope: Float, offset: Float) {
        if (slope > 1e-5f) lo = max(lo, -offset / slope)
        else if (slope < -1e-5f) hi = min(hi, -offset / slope)
        else if (offset < -0.01f) hi = lo - 2f
    }

    private fun mix(a: FloatArray, b: FloatArray, i: Int, f: Float, u: Float): Float {
        val p = a[i] + (a[i + 1] - a[i]) * f
        return p + (b[i] + (b[i + 1] - b[i]) * f - p) * u
    }

    private companion object {
        const val SECTION = 0
        const val CAP_START = 1
        const val CAP_END = 2
    }
}

/** 종이 결과 얼룩. 모든 선이 같은 것을 쓰고, 256px마다 이음매 없이 반복된다. */
internal object PaintNoise {
    val grain: FloatArray by lazy { tile { x, y -> wrapped(x, y, 96, 91) * 0.6f + wrapped(x, y, 43, 92) * 0.4f } }
    val blotch: FloatArray by lazy { tile { x, y -> wrapped(x, y, 5, 5) } }

    /** 마른 붓이 긁고 지나가는 종이 결. 고운 것과 굵은 것. 값이 0~1에 고르게 퍼져 있어, 누르는 힘이 곧 물감이 묻는 넓이의 비율이 된다. */
    val fineTooth: FloatArray by lazy { tooth(0.9f, 71) }
    val coarseTooth: FloatArray by lazy { tooth(1.5f, 72) }

    /** 물이 번지고 고이는 무늬. 큰 얼룩 위에 잔 얼룩이 얹혀 있고, 값이 0~1에 고르게 퍼져 있다. */
    val bleed: FloatArray by lazy {
        // 번진 무늬를 4배로 늘려 큰 얼룩을 만든다.
        val wide = tooth(4.2f, 31, repeat = 64)
        val mid = tooth(1.7f, 32, repeat = 64)
        fun big(a: FloatArray, x: Int, y: Int): Float {
            val x0 = x shr 2; val y0 = y shr 2
            val u = (x and 3) / 4f; val v = (y and 3) / 4f
            fun at(i: Int, j: Int) = a[(j and 63) * 256 + (i and 63)]
            return (at(x0, y0) * (1 - u) + at(x0 + 1, y0) * u) * (1 - v) + (at(x0, y0 + 1) * (1 - u) + at(x0 + 1, y0 + 1) * u) * v
        }
        even(tile { x, y -> big(wide, x, y) * 0.52f + big(mid, x, y) * 0.28f + coarseTooth[y * 256 + x] * 0.06f })
    }

    fun prepare() { grain; blotch; fineTooth; coarseTooth; bleed }

    /** 점 무늬를 둥글게 번지게 한 뒤 순위로 고르게 편다. 격자에 맞춘 무늬는 경계를 자르면 네모나게 보인다. */
    private fun tooth(spread: Float, seed: Int, repeat: Int = 256): FloatArray {
        var a = tile { x, y -> hash(x % repeat, y % repeat, seed) }
        val reach = ceil(spread * 3f).toInt()
        val weight = FloatArray(reach * 2 + 1) { val d = (it - reach) / spread; exp(-d * d / 2f) }
        for (dir in 0..1) {
            val from = a
            a = tile { x, y ->
                var sum = 0f
                for (i in weight.indices) { val o = i - reach; sum += weight[i] * from[if (dir == 0) y * 256 + (x + o and 255) else (y + o and 255) * 256 + x] }
                sum
            }
        }
        return even(a)
    }

    private fun even(a: FloatArray): FloatArray {
        val sorted = a.copyOf().apply { sort() }
        return FloatArray(a.size) { sorted.binarySearch(a[it]).coerceAtLeast(0) / (a.size - 1f) }
    }

    private fun tile(at: (Int, Int) -> Float) = FloatArray(256 * 256) { at(it and 255, it shr 8) }

    private fun wrapped(x: Int, y: Int, cells: Int, seed: Int): Float {
        val fx = x * cells / 256f
        val fy = y * cells / 256f
        val a = fx.toInt()
        val b = fy.toInt()
        val u = ease(fx - a)
        val v = ease(fy - b)
        val a1 = (a + 1) % cells
        val b1 = (b + 1) % cells
        return (hash(a, b, seed) * (1 - u) + hash(a1, b, seed) * u) * (1 - v) + (hash(a, b1, seed) * (1 - u) + hash(a1, b1, seed) * u) * v
    }
}

private fun ease(t: Float) = t * t * (3f - 2f * t)

private fun hash(x: Int, y: Int, seed: Int): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1274126177
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) ushr 8) / 16777216f
}

/** 부드럽게 이어지는 0~1 무작위 값. */
private fun noise(x: Float, y: Float, seed: Int): Float {
    val a = floor(x).toInt()
    val b = floor(y).toInt()
    val u = ease(x - a)
    val v = ease(y - b)
    return (hash(a, b, seed) * (1 - u) + hash(a + 1, b, seed) * u) * (1 - v) + (hash(a, b + 1, seed) * (1 - u) + hash(a + 1, b + 1, seed) * u) * v
}

private fun byte(c: Float): Int = if (c <= 0f) 0 else if (c >= 255f) 255 else (c + 0.5f).toInt()

/** 아래 픽셀 [under] 위에 색을 [alpha]만큼 덮는다. */
private fun over(under: Int, r: Float, g: Float, b: Float, alpha: Float): Int {
    val ua = (under ushr 24) / 255f * (1f - alpha)
    val a = alpha + ua
    fun channel(c: Float, shift: Int): Int =
        ((c.coerceIn(0f, 255f) * alpha + (under shr shift and 0xFF) * ua) / a + 0.5f).toInt().coerceIn(0, 255) shl shift
    return ((a * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24) or channel(r, 16) or channel(g, 8) or channel(b, 0)
}
