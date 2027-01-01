package com.g1.sketchbook.brush

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.GenericShape

/** 나무 팔레트. 도형은 모두 [PaletteWidth]x[PaletteHeight] 칸에서 dp 단위로 그린다. */
internal const val PaletteWidth = 284f
internal const val PaletteHeight = 236f
internal const val PaletteOutline =
    "M42 5Q150 -3 244 6 281 11 280 58L281 142Q281 170 262 177 242 183 237 204 230 231 192 231L44 231Q4 230 4 188L4 48Q4 9 42 5z"
internal const val PaletteGrain =
    "M4 40Q90 30 160 40T281 34M4 92Q70 102 150 92T281 98M4 150Q100 140 170 152T281 144M6 206Q90 198 140 208T236 206"
/** 지금 쓰는 색을 문질러 둔 자국과 붓결. */
internal const val PaletteSmear = "M22 200Q34 182 66 187 96 177 132 184 168 183 160 195 172 203 142 207 112 217 80 210 40 219 22 200z"
internal const val PaletteSmearLines = "M34 197Q80 189 148 192M44 205Q90 199 138 202"

/** 튜브에서 짜 놓은 물감 한 덩이(32x32 칸): 위에서 본 윤곽, 눌린 골, 빛 받는 자리. 세 가지 모양을 돌려 쓴다. */
internal val PaintBlobs = listOf(
    listOf("M4 19Q3 9 13 6 22 2 28 8 31 13 26 16 22 18 25 22 26 28 16 28 5 28 4 19z",
        "M22 9Q25 11 21 14 15 17 18 22 19 25 15 25", "M8 18Q8 12 14 10"),
    listOf("M5 13Q7 4 17 5 28 5 28 14 29 20 24 21 20 22 19 26 14 30 9 25 3 20 5 13z",
        "M24 12Q25 17 19 17 14 18 15 23", "M9 15Q10 9 16 9"),
    listOf("M3 17Q3 10 10 9 13 3 20 5 29 7 29 15 30 26 20 27 15 27 13 24 4 25 3 17z",
        "M25 14Q26 23 19 23 15 22 15 19 13 18 9 20", "M8 15Q10 13 13 12 15 9 18 9"),
)

private fun path(d: String) = PathParser().parsePathString(d).toPath()

private val PaletteShape = GenericShape { size, _ ->
    val board = path(PaletteOutline).apply {
        fillType = PathFillType.EvenOdd
        addOval(Rect(182f, 180f, 214f, 206f))      // 엄지 구멍
    }
    addPath(board)
    fillType = PathFillType.EvenOdd
    transform(androidx.compose.ui.graphics.Matrix().apply { scale(size.width / PaletteWidth, size.height / PaletteHeight) })
}

internal val PaletteInk = Color(0xFF6B4A2B)

/** 나무 팔레트 바탕. 아래쪽에는 지금 쓰는 색([color])을 문질러 둔 자국이 있다. */
@Composable
internal fun PaletteBoard(color: Color, content: @Composable BoxScope.() -> Unit) {
    Surface(Modifier.size(PaletteWidth.dp, PaletteHeight.dp), shape = PaletteShape, color = Color(0xFFE6C596), contentColor = PaletteInk, shadowElevation = 10.dp) {
        val art = remember { listOf(PaletteGrain, PaletteOutline, PaletteSmear, PaletteSmearLines).map(::path) }
        Box {
            Canvas(Modifier.fillMaxSize()) {
                inDp {
                    drawPath(art[0], Color(0x1F8A5A2B), style = Stroke(1.5f))
                    drawPath(art[1], Color(0x338A5A2B), style = Stroke(4f))
                    drawOval(Color(0x4D8A5A2B), Offset(182f, 180f), androidx.compose.ui.geometry.Size(32f, 26f), style = Stroke(3f))
                    drawPath(art[2], color)
                    drawPath(art[3], lerp(color, Color.White, 0.28f), style = Stroke(2f, cap = StrokeCap.Round))
                }
            }
            content()
        }
    }
}

/** 팔레트에 짜 놓은 물감 하나. 고른 색에는 테두리를 두른다. */
@Composable
internal fun PaintBlob(color: Color, index: Int, selected: Boolean, modifier: Modifier) {
    val art = remember(index) { PaintBlobs[index % PaintBlobs.size].map(::path) }
    val ring = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        scale(size.minDimension / 32f, Offset.Zero) {
            if (selected) {
                drawPath(art[0], Color.White, style = Stroke(6f))
                drawPath(art[0], ring, style = Stroke(3.5f))
            }
            translate(0.5f, 1.3f) { drawPath(art[0], Color(0x40402000)) }
            drawPath(art[0], color)
            drawPath(art[1], lerp(color, Color.Black, 0.20f), style = Stroke(1.6f, cap = StrokeCap.Round))
            drawPath(art[2], lerp(color, Color.White, 0.38f), style = Stroke(1.5f, cap = StrokeCap.Round))
        }
    }
}

private inline fun DrawScope.inDp(crossinline block: DrawScope.() -> Unit) = scale(density, Offset.Zero) { block() }
