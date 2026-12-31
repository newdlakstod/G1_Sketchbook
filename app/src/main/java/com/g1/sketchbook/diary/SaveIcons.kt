package com.g1.sketchbook.diary

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// 저장 창 아이콘 다섯 개 — 사용자가 준 그림(2026-12-31)을 300×300 좌표의 벡터로 옮긴 것. 모두 같은 "해와 산"
// 그림을 담고 테두리만 달라서, 같은 일기를 어떤 모양으로 저장하는지 보인다.

private fun saveIcon(name: String, lines: List<Pair<Float, String>>, fills: String): ImageVector =
    ImageVector.Builder(name, 30.dp, 30.dp, 300f, 300f).apply {
        lines.forEach { (width, data) ->
            addPath(addPathNodes(data), stroke = SolidColor(Color.Black), strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        addPath(addPathNodes(fills), fill = SolidColor(Color.Black))
    }.build()

val IconSaveSketch: ImageVector by lazy {
    saveIcon("SaveSketch", listOf(
        16f to "M56 25H244A24 24 0 0 1 268 49V251A24 24 0 0 1 244 275H56A24 24 0 0 1 32 251V49A24 24 0 0 1 56 25Z",
        14f to "M77 197L123 162L176 199L198 178L228 196",
    ), "M84 100A17 17 0 1 0 118 100A17 17 0 1 0 84 100Z")
}

val IconSaveTransparent: ImageVector by lazy {
    saveIcon("SaveTransparent", listOf(
        14f to "M61 26H55A22 22 0 0 0 33 48V51M99 26H131M170 26H200M239 26H244A22 22 0 0 1 266 48V51M33 85V116M33 151V184M33 221V248A22 22 0 0 0 55 270H61M266 85V116M266 151V178M96 270H125M160 270H182",
        14f to "M78 195L123 161L174 197L195 177L215 189",
        6f to "M209 210H276V276H209Z",
    ), "M80 101A17 17 0 1 0 114 101A17 17 0 1 0 80 101ZM209 210H243V243H209ZM243 243H276V276H243Z")
}

val IconSavePolaroid: ImageVector by lazy {
    saveIcon("SavePolaroid", listOf(
        15f to "M49 23H251A24 24 0 0 1 275 47V251A24 24 0 0 1 251 275H49A24 24 0 0 1 25 251V47A24 24 0 0 1 49 23Z",
        14f to "M56 54H246V215H56Z",
        12f to "M94 182L131 154L171 183L189 167L211 181",
    ), "M97 107A15 15 0 1 0 127 107A15 15 0 1 0 97 107Z")
}

val IconSaveFrame: ImageVector by lazy {
    saveIcon("SaveFrame", listOf(
        12f to "M18 21H283V277H18ZM58 62H243V238H58ZM18 21L58 62M283 21L243 62M18 277L58 238M283 277L243 238",
        12f to "M87 192L126 162L172 195L190 176L215 191",
    ), "M92 110A15 15 0 1 0 122 110A15 15 0 1 0 92 110Z")
}

val IconSaveCalendar: ImageVector by lazy {
    saveIcon("SaveCalendar", listOf(
        15f to "M52 37H249A24 24 0 0 1 273 61V263A24 24 0 0 1 249 287H52A24 24 0 0 1 28 263V61A24 24 0 0 1 52 37ZM28 94H273",
        20f to "M94 16V60M209 16V60",
        13f to "M79 232L125 197L176 233L200 212L231 232",
    ), "M84 149A15 15 0 1 0 114 149A15 15 0 1 0 84 149Z")
}
