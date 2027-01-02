package com.g1.sketchbook.brush

import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TipStrokeTest {
    private class Board(override val width: Int, override val height: Int) : PixelBoard {
        val px = IntArray(width * height)
        val cover = ShortArray(width * height)
        override fun read(into: IntArray, left: Int, top: Int, w: Int, h: Int) {
            for (y in 0 until h) px.copyInto(into, y * w, (top + y) * width + left, (top + y) * width + left + w)
        }
        override fun write(from: IntArray, left: Int, top: Int, w: Int, h: Int) {
            for (y in 0 until h) from.copyInto(px, (top + y) * width + left, y * w, y * w + w)
        }
        fun alpha(x: Int, y: Int) = px[y * width + x] ushr 24
    }
    private class P(val x: Float, val y: Float, val w: Float = 1f)

    private val navy = 0xFF1E2D4C.toInt()
    private val looks = listOf(TipLook.Pen, TipLook.Crayon, TipLook.Wet, TipLook.Damp, TipLook.Ink)

    private fun Board.draw(look: TipLook, width: Float, pts: List<P>, color: Int = navy, grain: Float = 2f, seed: Int = 3, painted: (Int, Int, Int, Int) -> Unit = { _, _, _, _ -> }) {
        val s = TipStroke(look, width, color, seed, grain, cover, this, painted)
        s.moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { s.lineTo(it.x, it.y, it.w) }; s.finish()
    }
    private fun line(x0: Int, x1: Int, y: Float) = (x0..x1 step 8).map { P(it.toFloat(), y) }

    @Test
    fun penIsSolidWithoutSeamsAndEndsWhereTheFingerEnds() {
        val b = Board(300, 60).apply { draw(TipLook.Pen, 10f, line(20, 260, 30f)) }
        for (x in 20..258) for (y in 27..32) assertEquals(255, b.alpha(x, y), "$x,$y")
        assertEquals(0, b.alpha(13, 30)); assertEquals(0, b.alpha(270, 30)); assertEquals(0, b.alpha(140, 37))
    }

    @Test
    fun goingOverTheSamePlaceInOneStrokeDoesNotDarkenIt() = (looks - TipLook.Crayon).forEach { look ->
        val once = Board(300, 80).apply { draw(look, 24f, line(30, 262, 40f)) }
        val twice = Board(300, 80).apply { draw(look, 24f, line(30, 262, 40f) + line(30, 262, 40f).reversed()) }
        assertContentEquals(once.px, twice.px)
    }

    @Test
    fun aTapLeavesADot() = looks.forEach { look ->
        val b = Board(80, 80).apply { draw(look, 30f, listOf(P(40f, 40f))) }
        assertTrue((30..50).sumOf { b.alpha(it, 40) } > 300)
    }

    @Test
    fun reportsEveryPixelItChangesAndSurvivesTheEdge() = looks.forEach { look ->
        val b = Board(200, 120)
        val hit = BooleanArray(b.px.size)
        b.draw(look, 50f, (0..40).map { P(-60f + it * 8f, 20f + it * 2.4f) }) { l, t, r, bt -> for (y in t until bt) for (x in l until r) hit[y * 200 + x] = true }
        b.px.indices.forEach { if (b.px[it] != 0 || b.cover[it] != 0.toShort()) assertTrue(hit[it]) }
    }

    @Test
    fun waterCoversThePaper() {
        fun share(look: TipLook, floor: Int = 60) = Board(400, 120).run { draw(look, 60f, line(40, 360, 60f)); (60..340).flatMap { x -> (50..70).map { alpha(x, it) } }.let { a -> a.count { it > floor } / a.size.toFloat() } }
        assertEquals(1f, share(TipLook.Wet, 25)); assertEquals(1f, share(TipLook.Damp, 50))
    }

    @Test
    fun dryTipFillsTheGapsWhenColoredOver() {
        val dry = TipLook(body = 0.97f, band = 0.30f, press = 0.73f, lift = 0.26f, soft = 0.30f, streak = 0.42f)
        fun Board.share() = (80..320).flatMap { x -> (50..70).map { alpha(x, it) } }.let { a -> a.count { it > 128 } / a.size.toFloat() }
        val there = line(40, 360, 60f)
        val once = Board(400, 120).apply { draw(dry, 60f, there) }.share()
        val scrubbed = Board(400, 120).apply { draw(dry, 60f, there + there.reversed() + there + there.reversed()) }.share()
        // 손을 떼고 다시 그은 선은 빈 곳의 위치가 달라야 한다.
        val a = Board(400, 120).apply { draw(dry, 60f, there, seed = 0x123456) }; val b = Board(400, 120).apply { draw(dry, 60f, there, seed = 0x6589ab) }
        val both = Board(400, 120).apply { for (i in px.indices) px[i] = maxOf(a.px[i] ushr 24, b.px[i] ushr 24) shl 24 }.share()
        assertTrue(once in 0.6f..0.95f && scrubbed > 0.985f && both > once + (1 - once) * 0.5f, "$once $scrubbed $both")
    }

    @Test
    fun crayonCoversThePaperInTheChosenColorWithATexture() {
        val b = Board(400, 120).apply { draw(TipLook.Crayon, 60f, line(40, 360, 60f), 0xFF66834F.toInt()) }
        val inside = (60..340).flatMap { x -> (50..70).map { b.px[it * 400 + x] } }
        fun covered(px: List<Int>) = px.count { it ushr 24 > 200 } / px.size.toFloat()
        // 작은 종이 틈이 조금 남고, 같은 자리를 덧칠하면 채워진다.
        assertTrue(covered(inside) in 0.90f..0.97f, "covered ${covered(inside)}")
        val again = Board(400, 120).apply { draw(TipLook.Crayon, 60f, line(40, 360, 60f) + line(40, 360, 60f).reversed()) }
        val over = covered((60..300).flatMap { x -> (50..70).map { again.px[it * 400 + x] } })
        assertTrue(over > 0.98f, "covered twice $over")
        fun mean(shift: Int) = inside.map { it shr shift and 255 }.average()
        assertEquals(0x66.toDouble(), mean(16), 6.0); assertEquals(0x83.toDouble(), mean(8), 6.0); assertEquals(0x4F.toDouble(), mean(0), 6.0)
        assertTrue(inside.map { it shr 8 and 255 }.toSet().size > 30)
    }

    @Test
    fun inkHidesWhatIsBehindItButKeepsItsTexture() {
        val b = Board(400, 120).apply { draw(TipLook.Ink, 60f, line(40, 360, 60f), 0xFF66834F.toInt()) }
        val inside = (60..340).flatMap { x -> (45..75).map { b.px[it * 400 + x] } }
        assertTrue(inside.all { it ushr 24 == 255 })
        assertTrue(inside.toSet().size > 20)
    }

    /** `TIP_SHEET` 폴더에 지금 붓을 그린다. 눈으로 확인할 때만 쓴다. */
    @Test
    fun drawSheetWhenAsked() {
        val dir = System.getenv("TIP_SHEET") ?: return
        class Row(val look: TipLook, val widths: List<Float>, val multiply: Boolean = false)
        fun sheet(name: String, rows: List<Row>) {
            val w = 1500; val h = rows.size * 250 + 130
            val paper = IntArray(w * h) { 0xFFFAF6EC.toInt() }
            rows.forEachIndexed { i, row ->
                val y0 = i * 250f
                var seed = 1
                fun go(width: Float, color: Long, pts: List<P>) {
                    val b = Board(w, h); seed += 0x1F3D57
                    b.draw(row.look, width, pts, color.toInt(), seed = seed)
                    for (n in paper.indices) {
                        val a = (b.px[n] ushr 24) / 255f; if (a == 0f) continue
                        fun ch(s: Int): Int { val u = paper[n] shr s and 255; val c = b.px[n] shr s and 255; val t = if (row.multiply) u * c / 255f else c.toFloat(); return (u + (t - u) * a).toInt() shl s }
                        paper[n] = (0xFF shl 24) or ch(16) or ch(8) or ch(0)
                    }
                }
                val (thin, mid, wide) = row.widths
                fun wave(x: Float, y: Float, n: Int, amp: Float) = (0..n).map { P(x + it * 9f, y + amp * sin(it / 7f)) }
                go(thin, 0xFF22345A, wave(50f, y0 + 45f, 42, 14f)); go(mid, 0xFF2F5D8C, wave(50f, y0 + 110f, 42, 16f)); go(wide, 0xFF2F7D6B, wave(60f, y0 + 190f, 40, 12f))
                go(wide, 0xFFD0694C, (0..22).map { P(540f + it * 9f, y0 + 90f) }); go(wide, 0xFFE0A53C, (0..16).map { P(640f, y0 + 40f + it * 10f) })
                go(mid, 0xFF9775FA, (0..60).map { P(880f + it * 2.2f * 1f, y0 + 120f + 60f * (if (it / 4 % 2 == 0) it % 4 / 2f - 1f else 1f - it % 4 / 2f)) })
                go(mid, 0xFFE05454, (0..70).map { P(1160f + it * 1.1f * cos(it / 6f), y0 + 125f + it * 1.1f * sin(it / 6f)) })
                if (row.look === TipLook.Crayon) {
                    for (n in 0..3) go(wide, 0xFF3F7A3A, (0..7).map { P(60f + n * 110f, y0 + 265f + it * 10f) } .let { l -> (0..n).flatMap { if (it % 2 == 0) l else l.reversed() } })
                    for (n in 0..3) repeat(n + 1) { go(wide, 0xFF7A5040, (0..7).map { P(560f + n * 110f, y0 + 265f + it * 10f) }) }
                }
                go(thin, 0xFF222222, (0..28).map { P(1310f + it * 5f, y0 + 60f + 22f * sin(it / 2.2f)) }); go(mid, 0xFF222222, (0..16).map { P(1320f + it * 8f, y0 + 190f - it * 4f) })
            }
            val out = java.nio.ByteBuffer.allocate(54 + w * h * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            out.put("BM".toByteArray()).putInt(out.capacity()).putInt(0).putInt(54).putInt(40).putInt(w).putInt(-h).putShort(1).putShort(32)
            out.position(54); paper.forEach { out.putInt(it) }
            File(dir, name).writeBytes(out.array())
        }
        sheet("tips-now.bmp", listOf(Row(TipLook.Pen, listOf(4f, 10f, 24f)), Row(TipLook.Crayon, listOf(5f, 22f, 64f))))
        PaintNoise.prepare()
        listOf("pen 30" to (TipLook.Pen to 30f), "crayon 30" to (TipLook.Crayon to 30f), "crayon 120" to (TipLook.Crayon to 120f), "wet 60" to (TipLook.Wet to 60f), "wet 200" to (TipLook.Wet to 200f), "wet 570" to (TipLook.Wet to 570f), "damp 200" to (TipLook.Damp to 200f)).forEach { (n, l) ->
            val b = Board(1654, 2339); var ms = 0L; var c = 0
            repeat(6) { k -> b.cover.fill(0); val t = System.nanoTime(); b.draw(l.first, l.second, (0..150).map { P(300f + it * 7f, 1100f + 300f * sin(it / 20f)) }); if (k > 2) { ms += System.nanoTime() - t; c += 150 } }
            println("SPEED $n: ${"%.3f".format(ms / 1e6 / c)} ms/touch")
        }
    }
}
