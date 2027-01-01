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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** 물감 칸 하나의 크기(dp). [PaintFills]의 도형도 이 칸에 맞춰 그린다. */
internal const val WellWidth = 36f
internal const val WellHeight = 58f

/** 칸 위쪽부터 짜 넣어 아래로 흘러내린 물감: 윤곽과 빛 받는 자리. 다섯 가지 모양을 돌려 쓴다. */
internal val PaintFills = listOf(
    "M2 3H34V36Q30 41 24 42 22 46 23 53 20 56 19 51 19 45 15 42 7 41 2 35z" to "M8 9Q7 17 9 24",
    "M2 3H34V31Q34 38 28 40 20 43 14 42 12 47 12 52 9 55 8 50 9 44 6 41 2 39 2 33z" to "M9 8Q16 10 21 8",
    "M2 3H34V20Q30 24 33 30 34 38 26 41 15 45 7 41 2 39 2 34z" to "M8 10Q8 18 11 22",
    "M2 3H33Q34 12 31 18 34 26 32 35 28 41 25 46 25 52 22 54 20 49 19 42 11 41 3 38 4 27 2 20 2 12z" to "M9 9Q7 15 10 21",
    "M2 3H34V33Q30 39 27 43 28 50 26 54 23 55 23 48 20 42 14 43 12 46 11 50 8 50 8 45 7 40 2 37z" to "M8 8Q7 16 8 27",
)

private val Enamel = Color(0xFFFBFCFC)
private val EnamelEdge = Color(0xFFD5DBDE)
private val Well = Color(0xFFEEF2F4)
internal val PaletteInk = Color(0xFF4A525C)

private fun path(d: String) = PathParser().parsePathString(d).toPath()

/** 칸막이가 있는 흰 팔레트 바탕. 어두운 화면에서도 물감 색이 그대로 보이도록 늘 흰색이다. */
@Composable
internal fun PaletteBoard(content: @Composable BoxScope.() -> Unit) {
    Surface(Modifier.width((WellWidth * 7 + 28f).dp), shape = RoundedCornerShape(14.dp), color = Enamel, contentColor = PaletteInk,
        shadowElevation = 10.dp, border = BorderStroke(1.5.dp, EnamelEdge)) { Box(content = content) }
}

/** 팔레트 한 칸과 그 안의 물감. 고른 색은 칸에 테두리를 두른다. */
@Composable
internal fun PaintWell(color: Color, index: Int, selected: Boolean, modifier: Modifier) {
    val art = remember(index) { PaintFills[index % PaintFills.size].let { path(it.first) to path(it.second) } }
    val ring = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        scale(size.width / WellWidth, size.height / WellHeight, Offset.Zero) {
            val box = Size(WellWidth, WellHeight)
            drawRect(Brush.verticalGradient(listOf(Color(0xFFDDE3E6), Well, Color.White), endY = WellHeight), size = box)
            drawPath(art.first, color)
            // 흰 물감도 칸과 구분되도록 가장자리에 아주 옅은 선을 둔다.
            drawPath(art.first, Color(0x24000000), style = Stroke(0.8f))
            drawPath(art.second, Color.White.copy(alpha = 0.45f), style = Stroke(2f, cap = StrokeCap.Round))
            // 칸막이: 왼쪽은 빛, 오른쪽은 그늘.
            drawRect(Color.White, size = Size(1.5f, WellHeight))
            drawRect(EnamelEdge, Offset(WellWidth - 1.2f, 0f), Size(1.2f, WellHeight))
            drawRect(EnamelEdge, Offset(0f, WellHeight - 1.2f), Size(WellWidth, 1.2f))
            if (selected) drawRect(ring, Offset(1.5f, 1.5f), Size(WellWidth - 3f, WellHeight - 3f), style = Stroke(3f))
        }
    }
}
