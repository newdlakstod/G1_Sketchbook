package com.g1.sketchbook.brush

import java.io.File
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaintStrokeTest {
    private class Board(override val width: Int, override val height: Int, fill: Int = 0) : PixelBoard {
        val px = IntArray(width * height) { fill }
        override fun read(into: IntArray, left: Int, top: Int, w: Int, h: Int) {
            for (y in 0 until h) px.copyInto(into, y * w, (top + y) * width + left, (top + y) * width + left + w)
        }
        override fun write(from: IntArray, left: Int, top: Int, w: Int, h: Int) {
            for (y in 0 until h) from.copyInto(px, (top + y) * width + left, y * w, y * w + w)
        }
        fun alpha(x: Int, y: Int) = px[y * width + x] ushr 24
    }

    private val navy = 0xFF1E2D4C.toInt()

    private fun Board.draw(look: PaintLook, width: Float, color: Int, vararg p: Pair<Float, Float>, seed: Int = 3, painted: (Int, Int, Int, Int) -> Unit = { _, _, _, _ -> }) {
        val s = PaintStroke(look, width, color, seed, this, painted)
        s.moveTo(p[0].first, p[0].second)
        p.drop(1).forEach { s.lineTo(it.first, it.second) }
        s.finish()
    }

    /** BrushView.dropPaintShadow와 같은 값으로 그림자를 흉내 낸다(시안 그림용). */
    private fun Board.drawWithShadow(w: Float, color: Int, vararg p: Pair<Float, Float>, seed: Int) {
        val layer = Board(width, height).apply { draw(PaintLook.OIL, w, color, *p, seed = seed) }
        fun lay(at: Int, rgb: Int, alpha: Float) {
            px[at] = (0xFF shl 24) or listOf(16, 8, 0).sumOf { n ->
                val under = px[at] shr n and 255
                (under + ((rgb shr n and 255) - under) * alpha).toInt() shl n
            }
        }
        PaintShadow.steps.asReversed().forEach { (far, strength) ->
            val shift = PaintShadow.reach(w) * far
            val d = shift.toInt(); val f = shift - d
            for (y in d + 1 until height) for (x in d + 1 until width) {
                val a = (layer.alpha(x - d, y - d) * (1 - f) + layer.alpha(x - d - 1, y - d) * f) * (1 - f) +
                    (layer.alpha(x - d, y - d - 1) * (1 - f) + layer.alpha(x - d - 1, y - d - 1) * f) * f
                if (a > 0) lay(y * width + x, PaintShadow.COLOR, a / 255f * strength / 255f)
            }
        }
        layer.px.forEachIndexed { i, c -> if (c ushr 24 > 0) lay(i, c, (c ushr 24) / 255f) }
    }

    private fun line(x0: Int, x1: Int, y: Float) = (x0..x1 step 9).map { it.toFloat() to y }.toTypedArray()

    @Test
    fun sameSeedDrawsTheSameStroke() {
        val a = Board(400, 120).apply { draw(PaintLook.OIL, 40f, navy, *line(50, 350, 60f)) }
        val b = Board(400, 120).apply { draw(PaintLook.OIL, 40f, navy, *line(50, 350, 60f)) }
        assertContentEquals(a.px, b.px)
    }

    @Test
    fun oilCoversTheMiddleWithoutGapsEvenOnCurves() {
        val b = Board(700, 300)
        val pts = (0..60).map { 50f + it * 10f to 150f + 80f * sin(it / 6f) }
        b.draw(PaintLook.OIL, 50f, navy, *pts.toTypedArray())
        pts.drop(3).dropLast(3).forEach { (x, y) -> assertTrue(b.alpha(x.toInt(), y.toInt()) > 200, "gap at $x,$y") }
    }

    @Test
    fun everyChangedPixelIsInsideTheReportedArea() {
        for (look in PaintLook.entries) {
            val b = Board(500, 400)
            val seen = BooleanArray(b.px.size)
            b.draw(look, 60f, navy, 80f to 80f, 200f to 90f, 420f to 300f, 90f to 310f, 300f to 60f) { l, t, r, bt ->
                for (y in t until bt) for (x in l until r) seen[y * 500 + x] = true
            }
            assertTrue(b.px.indices.all { b.px[it] == 0 || seen[it] })
        }
    }

    @Test
    fun gouacheStaysSolidHoweverLongTheStroke() {
        val b = Board(3000, 120).apply { draw(PaintLook.GOUACHE, 40f, navy, *line(60, 2940, 60f)) }
        for (x in 100..2900) for (y in 46..74) assertEquals(255, b.alpha(x, y), "gap at $x,$y")
    }

    @Test
    fun tapLeavesADotAndEdgesAreSafe() {
        val b = Board(200, 200).apply { draw(PaintLook.OIL, 30f, navy, 100f to 100f) }
        assertTrue(b.alpha(100, 100) > 200)
        b.draw(PaintLook.GOUACHE, 90f, navy, -300f to -40f, 5f to 5f, 260f to 400f, 199f to 199f)
        assertEquals(0, Board(50, 50).apply { draw(PaintLook.OIL, 20f, navy, 500f to 500f, 700f to 500f) }.px.count { it != 0 })
    }

    /** 터치 한 번(초당 120번)에 걸리는 시간을 잰다. 환경 변수 `PAINT_BENCH`가 있을 때만 돈다. */
    @Test
    fun timeEachTouchWhenAsked() {
        System.getenv("PAINT_BENCH") ?: return
        val b = Board(1654, 2339)
        for (round in 0..1) for (look in PaintLook.entries) for (w in listOf(20f, 48f, 100f, 190f)) {
            val times = ArrayList<Long>()
            repeat(12) { n ->
                val s = PaintStroke(look, w, navy, n, b) { _, _, _, _ -> }
                s.moveTo(300f, 300f)
                // 빠르게 휘갈기는 속도: 터치마다 약 30px.
                for (i in 1..120) {
                    val t = System.nanoTime()
                    s.lineTo(827f + 500f * sin(i / 17f + 4.3f), 300f + i * 13f)
                    times += System.nanoTime() - t
                }
                s.finish()
            }
            times.sort()
            if (round == 1) println("bench $look ${w.toInt()}px avg ${"%.3f".format(times.average() / 1e6)} ms, p95 ${"%.3f".format(times[times.size * 95 / 100] / 1e6)} ms")
        }
    }

    /** 눈으로 볼 샘플을 만든다. 평소에는 건너뛰고, 환경 변수 `PAINT_SHEET`에 저장할 BMP 경로를 줄 때만 그린다. */
    @Test
    fun drawSheetWhenAsked() {
        val out = System.getenv("PAINT_SHEET") ?: return
        val b = Board(1680, 1180, 0xFFFAF6EC.toInt())
        var ms = 0L
        PaintLook.entries.forEachIndexed { row, look ->
            val y0 = row * 590f
            fun go(w: Float, c: Long, vararg p: Pair<Float, Float>, seed: Int) {
                val t = System.nanoTime()
                if (look == PaintLook.OIL) b.drawWithShadow(w, c.toInt(), *p, seed = seed) else b.draw(look, w, c.toInt(), *p, seed = seed)
                ms += System.nanoTime() - t
            }
            go(64f, 0xFF2F5D8C, *(0..75).map { 60f + it * 10f to y0 + 100f + 45f * sin(it / 9f) }.toTypedArray(), seed = 1)
            go(26f, 0xFFB5473C, *(0..75).map { 60f + it * 10f to y0 + 205f + 8f * sin(it / 12f) }.toTypedArray(), seed = 2)
            listOf(0xFF22345A, 0xFFD0694C, 0xFF6F9470, 0xFF111111).forEachIndexed { i, c ->
                go(92f, c, *(0..26).map { 130f + i * 150f + 4f * sin(it / 5f) to y0 + 270f + it * 11f }.toTypedArray(), seed = 10 + i)
            }
            go(56f, 0xFFF0C25A, *(0..62).map { 60f + it * 10f to y0 + 370f + 8f * sin(it / 9f) }.toTypedArray(), seed = 20)
            go(56f, 0xFFF6EDDC, *(0..62).map { 60f + it * 10f to y0 + 490f + 6f * sin(it / 8f) }.toTypedArray(), seed = 21)
            listOf(10f, 16f, 24f, 40f, 80f, 150f).forEachIndexed { i, w ->
                val y = y0 + listOf(45f, 80f, 120f, 175f, 260f, 410f)[i]
                go(w, 0xFF33543F, *(0..68).map { 900f + it * 10f to y + 6f * sin(it / 7f) }.toTypedArray(), seed = 30 + i)
            }
            go(36f, 0xFFB5473C, 920f to y0 + 540f, 1010f to y0 + 510f, 930f to y0 + 520f, 1060f to y0 + 540f, 1000f to y0 + 560f, seed = 50)
            listOf(14f, 30f, 60f).forEachIndexed { i, w -> go(w, 0xFF2F5D8C, 1160f + i * 90f to y0 + 535f, seed = 60 + i) }
            go(40f, 0xFF6F9470, *(0..40).map { 1500f + 50f * sin(it / 5f) to y0 + 535f + 28f * sin(it / 5f + 1.57f) }.toTypedArray(), seed = 70)
        }
        println("paint sheet: ${ms / 1_000_000} ms")
        val row = (b.width * 3 + 3) / 4 * 4
        val bytes = ByteArray(54 + row * b.height)
        fun int(at: Int, v: Int) { for (n in 0..3) bytes[at + n] = (v shr (n * 8)).toByte() }
        bytes[0] = 'B'.code.toByte(); bytes[1] = 'M'.code.toByte(); int(2, bytes.size); int(10, 54); int(14, 40)
        int(18, b.width); int(22, -b.height); bytes[26] = 1; bytes[28] = 24
        for (y in 0 until b.height) for (x in 0 until b.width) for (n in 0..2) bytes[54 + y * row + x * 3 + n] = (b.px[y * b.width + x] shr (n * 8)).toByte()
        File(out).writeBytes(bytes)
    }
}
