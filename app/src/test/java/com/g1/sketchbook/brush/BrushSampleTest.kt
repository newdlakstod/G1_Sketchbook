package com.g1.sketchbook.brush

import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/** 아직 앱에 넣지 않은 붓의 견본. `TIP_SHEET` 폴더를 줄 때만 그린다. */
class BrushSampleTest {
    private class Board(override val width: Int, override val height: Int) : PixelBoard {
        val px = IntArray(width * height)
        val cover = ByteArray(width * height)
        override fun read(into: IntArray, left: Int, top: Int, w: Int, h: Int) { for (y in 0 until h) px.copyInto(into, y * w, (top + y) * width + left, (top + y) * width + left + w) }
        override fun write(from: IntArray, left: Int, top: Int, w: Int, h: Int) { for (y in 0 until h) from.copyInto(px, (top + y) * width + left, y * w, y * w + w) }
    }
    private val ink = TipLook(body = 1f, opaque = true, band = 0.08f, mottle = 0.17f, wobble = 0.03f, ragged = 1.3f, speckle = 0.07f, cloud = 13f)

    private inner class Sheet(val w: Int, val h: Int, paper: Int) {
        val out = IntArray(w * h) { paper }
        var seed = 5
        var n = 0
        fun go(kind: String, width: Float, color: Long, pts: List<Pair<Float, Float>>) {
            val b = Board(w, h); seed++
            val s: LiveStroke = when (kind) {
                "relief", "soft" -> ReliefStroke(PaintLook.OIL, width, color.toInt(), 5 + n++ % 6, b, b.cover, if (kind == "soft") 0.3f else 0.5f) { _, _, _, _ -> }
                "oil" -> PaintStroke(PaintLook.OIL, width, color.toInt(), seed, b) { _, _, _, _ -> }
                else -> TipStroke(ink, width, color.toInt(), seed, 2f, b.cover, b) { _, _, _, _ -> }
            }
            s.moveTo(pts[0].first, pts[0].second); pts.drop(1).forEach { s.lineTo(it.first, it.second) }; s.finish()
            for (n in out.indices) { val a = (b.px[n] ushr 24) / 255f; if (a == 0f) continue
                fun ch(k: Int): Int { val u = out[n] shr k and 255; val c = b.px[n] shr k and 255; return (u + (c - u) * a).toInt() shl k }
                out[n] = (0xFF shl 24) or ch(16) or ch(8) or ch(0) }
        }
        fun save(f: File) {
            val o = java.nio.ByteBuffer.allocate(54 + w * h * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            o.put("BM".toByteArray()).putInt(o.capacity()).putInt(0).putInt(54).putInt(40).putInt(w).putInt(-h).putShort(1).putShort(32)
            o.position(54); out.forEach { o.putInt(it) }; f.writeBytes(o.array())
        }
    }

    @Test
    fun inkHidesWhatIsBehindItButKeepsItsTexture() {
        val b = Board(400, 120)
        TipStroke(ink, 60f, 0xFF66834F.toInt(), 3, 2f, b.cover, b) { _, _, _, _ -> }.run { moveTo(40f, 60f); for (x in 48..360 step 8) lineTo(x.toFloat(), 60f); finish() }
        val inside = (60..340).flatMap { x -> (45..75).map { b.px[it * 400 + x] } }
        assertTrue(inside.all { it ushr 24 == 255 })
        assertTrue(inside.toSet().size > 20)
    }

    @Test
    fun drawSamplesWhenAsked() {
        val dir = System.getenv("TIP_SHEET") ?: return
        Sheet(2100, 760, 0xFFE9E8E4.toInt()).apply {
            for ((i, kind) in listOf("oil", "relief", "soft").withIndex()) {
                val x = 40f + i * 700f
                go(kind, 62f, 0xFFDCC62A, (0..12).map { x + 80f - it * 3f to 50f + it * 9f }); go(kind, 62f, 0xFFDCC62A, (0..12).map { x + 175f - it * 3f to 70f + it * 9f })
                go(kind, 74f, 0xFFDCC62A, (0..190).map { x + 70f + it * 1.75f + 62f * cos(it / 6.2f) to 340f - 120f * sin(it / 6.2f) })
                go(kind, 70f, 0xFF3F6FA8, (0..30).map { x + 290f + it * 10f to 90f + 22f * sin(it / 5f) })
                go(kind, 70f, 0xFFC8472F, (0..18).map { x + 460f + it * 2f to 30f + it * 9f })
                go(kind, 60f, 0xFF2F7D6B, (0..66).map { x + 60f + it * 8f to 640f + 60f * (if (it / 4 % 2 == 0) it % 4 / 2f - 1f else 1f - it % 4 / 2f) })
            }
            save(File(dir, "s-oil.bmp"))
        }
        Sheet(1400, 760, 0xFFF4F1DF.toInt()).apply {
            fun blob(cx: Float, cy: Float, rx: Float, ry: Float, lean: Float, color: Long, width: Float) {
                val a = ArrayList<Pair<Float, Float>>(); val ix = rx - width / 2; val iy = ry - width / 2
                for (i in 0..60) { val t = i / 60f * 6.2832f; a += cx + ix * cos(t) - lean * sin(t) to cy + iy * sin(t) }
                var y = -iy; var side = 1f
                while (y <= iy) { val half = ix * sqrt(1f - y * y / (iy * iy)); for (k in 0..8) a += cx + side * half * (k / 4f - 1f) - lean * y / iy to cy + y; side = -side; y += width * 0.86f }
                go("ink", width, color, a)
            }
            blob(200f, 130f, 170f, 62f, 0f, 0xFFA5CDE0, 30f); blob(620f, 110f, 200f, 70f, 0f, 0xFFA5CDE0, 30f)
            for ((i, x) in listOf(180f, 480f, 780f).withIndex()) { go("ink", 54f, 0xFFA0785F, listOf(x to 530f, x - 2f to 590f, x - 2f to 690f)); blob(x, 400f, 110f + i * 5f, 150f, 26f - i * 10f, 0xFF66834F, 34f) }
            go("ink", 7f, 0xFFB49CC4, (0..60).map { 980f + it * 6f to 90f + 24f * sin(it / 3f) }); go("ink", 18f, 0xFFD0694C, (0..44).map { 980f + it * 8f to 190f + 16f * sin(it / 6f) })
            go("ink", 60f, 0xFFE0A53C, (0..40).map { 1000f + it * 8f to 300f + 16f * sin(it / 7f) }); go("ink", 60f, 0xFF2F5D8C, (0..20).map { 1060f to 400f + it * 12f }); go("ink", 60f, 0xFFD0694C, (0..30).map { 1000f + it * 10f to 520f })
            save(File(dir, "s-ink.bmp"))
        }
        PaintNoise.prepare()
        for ((kind, width) in listOf("oil" to 70f, "relief" to 70f, "oil" to 200f, "relief" to 200f, "ink" to 60f, "ink" to 200f)) {
            val b = Board(1654, 2339); var ns = 0L; var c = 0
            repeat(6) { k ->
                b.cover.fill(0); b.px.fill(0); val t = System.nanoTime()
                val s: LiveStroke = when (kind) { "relief" -> ReliefStroke(PaintLook.OIL, width, -0x1000000, 3, b, b.cover, 0.5f) { _, _, _, _ -> }; "oil" -> PaintStroke(PaintLook.OIL, width, -0x1000000, 3, b) { _, _, _, _ -> }; else -> TipStroke(ink, width, -0x1000000, 3, 2f, b.cover, b) { _, _, _, _ -> } }
                s.moveTo(300f, 1100f); for (i in 1..150) s.lineTo(300f + i * 7f, 1100f + 300f * sin(i / 20f)); s.finish()
                if (k > 2) { ns += System.nanoTime() - t; c += 150 }
            }
            println("SPEED $kind ${width.toInt()}: ${"%.3f".format(ns / 1e6 / c)} ms/touch")
        }
    }
}
