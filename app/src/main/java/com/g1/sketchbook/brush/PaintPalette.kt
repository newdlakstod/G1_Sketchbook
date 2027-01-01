package com.g1.sketchbook.brush

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import kotlin.random.Random

internal const val PaletteColumns = 7
/** 물감 칸 하나의 크기(dp). 물감 도형도 이 칸에 맞춰 그린다. */
internal const val WellWidth = 48f
internal const val WellHeight = 68f

/** 칸 위쪽을 채우고 아래가 매끈하게 둥근 물감의 윤곽. 모양은 [seed]마다 다르고 같은 칸은 늘 같은 모양이다. */
internal fun paintFill(seed: Int): String {
    val rnd = Random(seed * 7919 + 17)
    fun r(from: Float, to: Float) = from + rnd.nextFloat() * (to - from)
    val low = r(47f, 57f)          // 물감이 내려온 깊이
    val lean = r(-3.5f, 3.5f)      // 어느 쪽으로 더 흘렀는지
    val dent = rnd.nextInt(4)      // 벽에서 살짝 떨어진 자리
    fun side(i: Int) = if (i == dent) r(3.5f, 6f) else r(0f, 1.2f)
    val p = listOf(
        45f to 2f, 45f - side(0) to 15f, 45f - side(1) to 28f, 43f - r(0f, 2f) to low - 8f + lean,
        34f to low - 1f + lean * 0.7f, 24f + r(-3f, 3f) to low + r(0.5f, 2.5f), 14f to low - 1f - lean * 0.7f,
        5f + r(0f, 2f) to low - 8f - lean, 3f + side(2) to 28f, 3f + side(3) to 15f, 3f to 2f,
    )
    fun f(v: Float) = (v * 100).toInt() / 100f
    // 점들을 부드럽게 잇는다(Catmull-Rom).
    return buildString {
        append("M3 2L45 2")
        for (i in 0 until p.size - 1) {
            val a = p[maxOf(0, i - 1)]; val b = p[i]; val c = p[i + 1]; val d = p[minOf(p.size - 1, i + 2)]
            append("C${f(b.first + (c.first - a.first) / 6)} ${f(b.second + (c.second - a.second) / 6)} ")
            append("${f(c.first - (d.first - b.first) / 6)} ${f(c.second - (d.second - b.second) / 6)} ${f(c.first)} ${f(c.second)}")
        }
        append("z")
    }
}

private val Enamel = Color(0xFFFBFCFC)
private val EnamelEdge = Color(0xFFD5DBDE)
private val Ridge = Color(0xFFC3CBD0)
internal val PaletteInk = Color(0xFF4A525C)

private fun path(d: String) = PathParser().parsePathString(d).toPath()

/** 칸막이가 있는 흰 팔레트 바탕. 어두운 화면에서도 물감 색이 그대로 보이도록 늘 흰색이다. */
@Composable
internal fun PaletteBoard(content: @Composable BoxScope.() -> Unit) {
    // 좁은 휴대폰에서는 화면 안에 들어오는 만큼만 넓힌다.
    val room = LocalConfiguration.current.screenWidthDp - 16f
    Surface(Modifier.width(minOf(WellWidth * PaletteColumns + 28f, room).dp), shape = RoundedCornerShape(14.dp), color = Enamel, contentColor = PaletteInk,
        shadowElevation = 10.dp, border = BorderStroke(1.5.dp, EnamelEdge)) { Box(content = content) }
}

/** 팔레트 한 칸과 그 안의 물감. 위와 왼쪽 벽이 물감 위로 그늘을 드리워 움푹 파여 보인다. 고른 색은 칸에 테두리를 두른다. */
@Composable
internal fun PaintWell(color: Color, index: Int, selected: Boolean, modifier: Modifier) {
    val paint = remember(index) { path(paintFill(index)) }
    val well = remember { Path().apply { addRoundRect(RoundRect(Rect(2f, 2f, WellWidth - 2f, WellHeight - 2f), CornerRadius(6f))) } }
    val shine = remember { path("M12.5 19Q11 26 12 34") }
    val ring = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        scale(size.width / WellWidth, size.height / WellHeight, Offset.Zero) {
            val box = Size(WellWidth, WellHeight)
            translate(0f, 1.2f) { drawPath(well, Color.White, style = Stroke(2f)) }      // 아래 턱에 비친 빛
            clipPath(well) {
                drawRect(Brush.verticalGradient(0f to Color(0xFFCBD3D8), 0.55f to Color(0xFFE6EBED), 1f to Color(0xFFF8FAFA), endY = WellHeight), size = box)
                translate(0.8f, 3f) { drawPath(paint, Color(0x14202830)) }
                translate(0.5f, 1.6f) { drawPath(paint, Color(0x26202830)) }
                drawPath(paint, color)
                drawPath(paint, Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0x26000000), endY = 58f))
                drawPath(paint, Color(0x1F000000), style = Stroke(0.8f))
                drawPath(shine, Color(0x2EFFFFFF), style = Stroke(4f, cap = StrokeCap.Round))
                drawPath(shine, Color(0x47FFFFFF), style = Stroke(1.8f, cap = StrokeCap.Round))
                drawRect(Brush.verticalGradient(listOf(Color(0x6B101820), Color.Transparent), startY = 2f, endY = 13f), size = box)
                drawRect(Brush.horizontalGradient(listOf(Color(0x40101820), Color.Transparent), startX = 2f, endX = 8f), size = box)
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x1F101820)), startX = 42f, endX = 46f), size = box)
            }
            drawPath(well, if (selected) ring else Ridge, style = Stroke(if (selected) 3.2f else 0.9f))
        }
    }
}
