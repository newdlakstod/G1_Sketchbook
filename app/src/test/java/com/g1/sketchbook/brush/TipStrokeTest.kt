package com.g1.sketchbook.brush

import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TipStrokeTest {
    private class Board(override val width: Int, override val height: Int) : PixelBoard {
        val px = IntArray(width * height)
        val cover = ByteArray(width * height)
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
    private val looks = listOf(TipLook.Pen, TipLook.Pencil, TipLook.Crayon, TipLook.Water)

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
    fun goingOverTheSamePlaceInOneStrokeDoesNotDarkenIt() = looks.forEach { look ->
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
        b.px.indices.forEach { if (b.px[it] != 0) assertTrue(hit[it]) }
    }

    @Test
    fun pencilAndCrayonShowThePaperWhileWaterCoversIt() {
        fun share(look: TipLook) = Board(400, 120).run { draw(look, 60f, line(40, 360, 60f)); (60..340).flatMap { x -> (50..70).map { alpha(x, it) } }.let { a -> a.count { it > 60 } / a.size.toFloat() } }
        assertTrue(share(TipLook.Pencil) in 0.5f..0.97f, "${share(TipLook.Pencil)}")
        assertTrue(share(TipLook.Crayon) in 0.5f..0.97f, "${share(TipLook.Crayon)}")
        assertEquals(1f, share(TipLook.Water))
    }

    /** `TIP_SHEET` 폴더에 지금 붓과 새 붓 후보를 그린다. 눈으로 확인할 때만 쓴다. */
    @Test
    fun drawSheetWhenAsked() {
        val dir = System.getenv("TIP_SHEET") ?: return
        val marker = TipLook(body = 0.62f)
        val brushPen = TipLook(body = 0.97f, band = 0.5f, press = 1.05f, lift = 0.40f, soft = 0.16f, wobble = 0.08f, coarse = true)
        val pastel = TipLook(body = 0.80f, band = 1f, feather = true, press = 0.70f, lift = 0.25f, soft = 0.80f, floor = 0.25f, mottle = 0.10f)
        val air = TipLook(body = 0.85f, band = 1f, feather = true, press = 0.80f, lift = 0.30f, soft = 0.9f, floor = 0.45f)
        class Row(val look: TipLook, val widths: List<Float>, val multiply: Boolean = false, val nib: Boolean = false, val taper: Boolean = false)
        fun sheet(name: String, rows: List<Row>) {
            val w = 1500; val h = rows.size * 250
            val paper = IntArray(w * h) { 0xFFFAF6EC.toInt() }
            rows.forEachIndexed { i, row ->
                val y0 = i * 250f
                var seed = 1
                fun go(width: Float, color: Long, pts: List<P>) {
                    val b = Board(w, h); seed++
                    val p = if (!row.taper) pts else pts.mapIndexed { n, q -> val t = n / (pts.size - 1f); P(q.x, q.y, (0.12f + 1.1f * sin(PI.toFloat() * minOf(1f, t * 1.15f + 0.05f)).coerceAtLeast(0f)).coerceAtMost(1f)) }
                    if (row.nib) for (k in -10..10) b.draw(row.look, width * 0.22f, p.map { P(it.x + k * width * 0.035f, it.y - k * width * 0.045f) }, color.toInt(), seed = seed)
                    else if (row.taper) { val s = TipStroke(row.look, width, color.toInt(), seed, 2f, b.cover, b) { _, _, _, _ -> }; s.moveTo(p[0].x, p[0].y); p.drop(1).forEach { s.lineTo(it.x, it.y, it.w) }; s.finish() }
                    else b.draw(row.look, width, p, color.toInt(), seed = seed)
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
                go(thin, 0xFF222222, (0..28).map { P(1310f + it * 5f, y0 + 60f + 22f * sin(it / 2.2f)) }); go(mid, 0xFF222222, (0..16).map { P(1320f + it * 8f, y0 + 190f - it * 4f) })
            }
            val out = java.nio.ByteBuffer.allocate(54 + w * h * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            out.put("BM".toByteArray()).putInt(out.capacity()).putInt(0).putInt(54).putInt(40).putInt(w).putInt(-h).putShort(1).putShort(32)
            out.position(54); paper.forEach { out.putInt(it) }
            File(dir, name).writeBytes(out.array())
        }
        sheet("tips-now.bmp", listOf(Row(TipLook.Pen, listOf(4f, 10f, 24f)), Row(TipLook.Pencil, listOf(6f, 16f, 46f)), Row(TipLook.Crayon, listOf(12f, 26f, 60f)), Row(TipLook.Water, listOf(18f, 44f, 84f), multiply = true)))
        sheet("tips-new.bmp", listOf(Row(marker, listOf(14f, 30f, 62f), multiply = true, nib = true), Row(brushPen, listOf(12f, 30f, 62f), taper = true), Row(pastel, listOf(18f, 40f, 84f)), Row(air, listOf(30f, 64f, 110f))))
        PaintNoise.prepare()
        listOf("pen 30" to (TipLook.Pen to 30f), "pencil 60" to (TipLook.Pencil to 60f), "crayon 120" to (TipLook.Crayon to 120f), "water 60" to (TipLook.Water to 60f), "water 570" to (TipLook.Water to 570f)).forEach { (n, l) ->
            val b = Board(1654, 2339); var ms = 0L; var c = 0
            repeat(6) { k -> b.cover.fill(0); val t = System.nanoTime(); b.draw(l.first, l.second, (0..150).map { P(300f + it * 7f, 1100f + 300f * sin(it / 20f)) }); if (k > 2) { ms += System.nanoTime() - t; c += 150 } }
            println("SPEED $n: ${"%.3f".format(ms / 1e6 / c)} ms/touch")
        }
    }
}
