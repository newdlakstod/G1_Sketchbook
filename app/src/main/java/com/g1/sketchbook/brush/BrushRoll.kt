package com.g1.sketchbook.brush

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 도구 그림의 색면. 지금 고른 색, 금속, 나무 손잡이를 기본으로 단순하게만 쓴다. */
internal enum class ToolTone(val argb: Long?) {
    INK(null),
    /** 흰 바탕에 고른 색을 반만 얹은 옅은 색. */
    INK_PALE(null), METAL(0xFFB9BDB9), WOOD(0xFFD3A066), DARK(0xFF4A525C), PAPER(0xFFFFFAF0), RAW_WOOD(0xFFF6DCAE), RUBBER(0xFFE39A90)
}

internal class ToolPart(val tone: ToolTone, val path: String)

/** 필통에 꽂히는 도구 하나. 그림은 44×110 칸에 그리고, 이름은 화면 읽기에서만 쓴다.
 *  모두 촉을 확대한 모양(촉, 목, 굵은 몸통)으로 맞춘다. 버튼바의 붓 아이콘(`brush_*`)도 같은 기준이다. */
internal class ToolArt(val name: String, vararg val parts: ToolPart)

internal val EraserArt = ToolArt("지우개",
    ToolPart(ToolTone.RUBBER, "M12 30V10q0-5 5-5h10q5 0 5 5v20z"),
    ToolPart(ToolTone.DARK, "M12 30h20v80H12z"),
)

internal val BrushArt: List<Pair<BrushType, ToolArt>> = listOf(
    BrushType.BALL to ToolArt("볼펜",
        ToolPart(ToolTone.INK, "M20 12V6a2 2 0 0 1 4 0v6z"),
        ToolPart(ToolTone.METAL, "M15 32l4.5-20h5L29 32z"),
        ToolPart(ToolTone.DARK, "M14 32h16v78H14z")),
    BrushType.PEN to ToolArt("만년필",
        ToolPart(ToolTone.INK, "M22 3L32 22 28 37H16L12 22z"),
        ToolPart(ToolTone.PAPER, "M21.3 9h1.4v12a2.4 2.4 0 1 1-1.4 0z"),
        ToolPart(ToolTone.METAL, "M15 37h14v10H15z"),
        ToolPart(ToolTone.DARK, "M14 47h16v63H14z")),
    BrushType.CRAYON to ToolArt("크레파스",
        ToolPart(ToolTone.INK, "M15 27l2-17q.8-6 5-6t5 6l2 17z"),
        ToolPart(ToolTone.PAPER, "M12 27h20v83H12z"),
        ToolPart(ToolTone.INK, "M12 36h20v5H12z")),
    BrushType.WATER to ToolArt("수채화 (물 많이)",
        ToolPart(ToolTone.INK_PALE, "M16 36Q11 22 19 10L22 2l3 8q8 12 3 26z"),
        ToolPart(ToolTone.METAL, "M15 36h14l1 13H14z"),
        ToolPart(ToolTone.WOOD, "M14 49h16v61H14z")),
    BrushType.WATER_DRY to ToolArt("수채화 (물 적게)",
        ToolPart(ToolTone.INK, "M16 36Q11 22 19 10L22 2l3 8q8 12 3 26z"),
        ToolPart(ToolTone.METAL, "M15 36h14l1 13H14z"),
        ToolPart(ToolTone.DARK, "M14 49h16v61H14z")),
    // 둥근 스펀지로 눌러 바르는 잉크 도장.
    BrushType.INK to ToolArt("질감 잉크",
        ToolPart(ToolTone.INK, "M9 31Q7 6 22 6T35 31z"),
        ToolPart(ToolTone.PAPER, "M14.5 17a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0zM21.8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0-2.4 0zM26.4 19a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0zM18.8 24a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0-2.4 0z"),
        ToolPart(ToolTone.METAL, "M9 31h26v7H9z"),
        ToolPart(ToolTone.WOOD, "M12 38h20l-4 9v63H16V47z")),
    BrushType.GOUACHE to ToolArt("과슈",
        ToolPart(ToolTone.INK, "M10 32V9q0-4 4-4h16q4 0 4 4v23z"),
        ToolPart(ToolTone.METAL, "M10 32h24v13H10z"),
        ToolPart(ToolTone.WOOD, "M10 45h24l-3 9v56H13V54z")),
    BrushType.OIL to ToolArt("유화",
        ToolPart(ToolTone.INK, "M15 42V9q0-6.5 5-5.5Q33 8 31 29q-.5 8-4 13z"),
        ToolPart(ToolTone.METAL, "M19 42h6v8h-6z"),
        ToolPart(ToolTone.WOOD, "M13 54q0-4 4-4h10q4 0 4 4v56H13z")),
)

private val RollHeight = 100.dp
/** 그림자와 튀어 오르는 도구가 잘리지 않게 팝업 안쪽에 두는 여백. */
private val RollShadowRoom = 10.dp
private val PocketHeight = 24.dp
private val SlotMax = 44.dp
private val SlotMin = 34.dp
private val RollShape = RoundedCornerShape(16.dp)
private val LinenInside = Color(0xFFF1E7D3)
private val LinenPocket = Color(0xFFD9C6A1)
private val LinenStitch = Color(0xFFB89D6E)

/** 붓을 고르는 낮은 천 필통. 옆으로 펼쳐지며 도구가 차례로 올라오고, 고른 도구는 쏙 올라와 있다.
 *  버튼바가 접혀 있을 때만 [onEraser]로 지우개도 함께 꽂아 둔다. [open]이 꺼지면 접히는 모습을 보이고 사라진다. */
@Composable
internal fun BrushRoll(
    open: MutableTransitionState<Boolean>, current: BrushType, erasing: Boolean, ink: Color, maxWidth: Dp,
    onPick: (BrushType) -> Unit, onEraser: (() -> Unit)?,
) {
    val transition = rememberTransition(open, "필통")
    val unrolled by transition.animateFloat({ tween(if (targetState) 340 else 180) }, "펼침") { if (it) 1f else 0f }
    val count = BrushArt.size + if (onEraser != null) 1 else 0
    val slot = ((maxWidth - 8.dp) / count).coerceIn(SlotMin, SlotMax)
    val width = (slot * count + 8.dp).coerceAtMost(maxWidth)
    Box(
        Modifier.drawWithContent { clipRect(right = size.width * unrolled) { this@drawWithContent.drawContent() } }
            .padding(start = RollShadowRoom, end = RollShadowRoom, bottom = RollShadowRoom).width(width).height(RollHeight),
    ) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(76.dp).shadow(4.dp, RollShape).background(LinenInside))
        Row(Modifier.clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)).horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp).selectableGroup()) {
            BrushArt.forEachIndexed { i, (type, art) ->
                val up by transition.animateFloat({ tween(260, if (targetState) 80 + i * 30 else 0) }, art.name) { if (it) 1f else 0f }
                RollTool(art, ink, !erasing && type == current, { up }, slot) { onPick(type) }
            }
            onEraser?.let { pick ->
                val up by transition.animateFloat({ tween(260, if (targetState) 80 + BrushArt.size * 30 else 0) }, "지우개") { if (it) 1f else 0f }
                RollTool(EraserArt, ink, erasing, { up }, slot, pick)
            }
        }
        // 도구 앞을 덮는 주머니. 터치를 받지 않아 그 위를 눌러도 도구가 골라진다.
        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(PocketHeight)
            .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))) {
            drawRect(LinenPocket)
            drawLine(LinenStitch, Offset(12.dp.toPx(), 7.dp.toPx()), Offset(size.width - 12.dp.toPx(), 7.dp.toPx()), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())))
        }
    }
}

internal fun ToolArt.paths(): List<Pair<ToolTone, Path>> = parts.map { it.tone to PathParser().parsePathString(it.path).toPath() }

/** 도구 그림을 44×110 좌표로 그린다. */
internal fun DrawScope.drawTool(parts: List<Pair<ToolTone, Path>>, ink: Color) {
    // 흰색처럼 밝은 색은 바탕에 묻히므로 가는 테두리를 둘러 준다.
    val rim = if (ink.luminance() > 0.6f) Color.Black.copy(alpha = 0.22f) else Color.Transparent
    parts.forEach { (tone, path) ->
        if (tone == ToolTone.INK_PALE) {
            drawPath(path, Color.White)
            drawPath(path, ink.copy(alpha = 0.5f))
            drawPath(path, Color.Black.copy(alpha = 0.16f), style = Stroke(0.9f, cap = StrokeCap.Round))
        } else drawPath(path, tone.argb?.let { Color(it) } ?: ink)
        if (tone == ToolTone.INK && rim != Color.Transparent) drawPath(path, rim, style = Stroke(0.9f, cap = StrokeCap.Round))
    }
}

@Composable
private fun RollTool(art: ToolArt, ink: Color, selected: Boolean, up: () -> Float, slot: Dp, onClick: () -> Unit) {
    val rise by animateFloatAsState(if (selected) 1f else 0f, spring(0.5f, Spring.StiffnessMediumLow), label = "올라옴")
    val sway = remember { Animatable(0f) }
    LaunchedEffect(selected) {
        if (selected) sway.animateTo(0f, keyframes { durationMillis = 480; -5f at 140; 4f at 290; -1.5f at 400 })
    }
    val parts = remember(art) { art.paths() }
    Canvas(
        Modifier.width(slot).fillMaxHeight()
            .selectable(selected, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = art.name },
    ) {
        val scale = size.width / 37.5f
        // 쉬는 높이, 고른 높이, 접혔을 때 주머니 아래로 숨는 높이.
        val top = (22.dp.toPx() * (1f - rise) - 1.dp.toPx() * rise) + (1f - up()) * size.height
        withTransform({
            translate((size.width - 44f * scale) / 2f, top)
            scale(scale, scale, Offset.Zero)
            rotate(sway.value, Offset(22f, 110f))
        }) {
            drawTool(parts, ink)
        }
    }
}
