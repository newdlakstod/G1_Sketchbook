package com.g1.sketchbook.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.brush.IconEraserLine
import com.g1.sketchbook.brush.GestureAction
import com.g1.sketchbook.brush.GestureFingers
import com.g1.sketchbook.brush.GestureMotion
import com.g1.sketchbook.brush.fits
import com.g1.sketchbook.data.SessionStore
import com.g1.sketchbook.ui.theme.DaymoryTeal
import kotlinx.coroutines.launch

private val GestureMotion.title: String
    get() = when (this) {
        GestureMotion.TAP -> "한 번 터치"
        GestureMotion.HOLD -> "꾹 누르기"
        GestureMotion.UP -> "위로 밀기"
        GestureMotion.DOWN -> "아래로 밀기"
        GestureMotion.LEFT -> "왼쪽으로 밀기"
        GestureMotion.RIGHT -> "오른쪽으로 밀기"
    }

private fun fingerName(n: Int) = when (n) { 2 -> "두 손가락"; 3 -> "세 손가락"; else -> "네 손가락" }

private class ActionText(val label: String, val detail: String, val icon: ImageVector)

private val GestureAction.text: ActionText
    get() = when (this) {
        GestureAction.UNDO -> ActionText("되돌리기", "방금 그은 선을 지웁니다", Icons.AutoMirrored.Filled.Undo)
        GestureAction.REDO -> ActionText("다시 실행", "되돌린 선을 다시 살립니다", Icons.AutoMirrored.Filled.Redo)
        GestureAction.SIZE -> ActionText("브러시 굵기 조절", "손을 떼지 않고 위·오른쪽은 굵게, 아래·왼쪽은 가늘게", Icons.Filled.LineWeight)
        GestureAction.OPACITY -> ActionText("브러시 투명도 조절", "손을 떼지 않고 위·오른쪽은 진하게, 아래·왼쪽은 투명하게", Icons.Filled.Opacity)
        GestureAction.HUE -> ActionText("색조 조절", "손을 떼지 않고 밀면 빨강, 노랑, 초록, 파랑 순서로 색이 돌아갑니다", Icons.Filled.Palette)
        GestureAction.SATURATION -> ActionText("채도 조절", "손을 떼지 않고 위·오른쪽은 선명하게, 아래·왼쪽은 흐리게", Icons.Filled.InvertColors)
        GestureAction.BRIGHTNESS -> ActionText("명도 조절", "손을 떼지 않고 위·왼쪽은 밝게, 아래·오른쪽은 어둡게", Icons.Filled.BrightnessMedium)
        GestureAction.BRUSHES -> ActionText("브러시 고르기", "옆으로 넘기며 붓과 지우개를 고르는 목록을 엽니다", Icons.Filled.Brush)
        GestureAction.ERASER -> ActionText("지우개", "지우개로 바꾸고, 다시 하면 쓰던 붓으로 돌아옵니다", IconEraserLine)
        GestureAction.PAGE_NEXT -> ActionText("다음 페이지", "스케치북을 한 장 넘깁니다", Icons.AutoMirrored.Filled.KeyboardArrowRight)
        GestureAction.PAGE_PREV -> ActionText("이전 페이지", "스케치북을 한 장 되넘깁니다", Icons.AutoMirrored.Filled.KeyboardArrowLeft)
        GestureAction.EYEDROP -> ActionText("색상 스포이드", "다음에 누르는 곳의 색을 고릅니다", Icons.Filled.Colorize)
        GestureAction.TOGGLE_TOOLBARS -> ActionText("버튼바 접기와 펼치기", "그리는 자리를 넓게 씁니다", Icons.Filled.UnfoldLess)
        GestureAction.NONE -> ActionText("사용 안 함", "이 동작에 아무 일도 하지 않습니다", Icons.Filled.Block)
    }

private val ActionOrder = listOf(
    GestureAction.UNDO, GestureAction.REDO, GestureAction.SIZE, GestureAction.OPACITY,
    GestureAction.HUE, GestureAction.SATURATION, GestureAction.BRIGHTNESS, GestureAction.BRUSHES, GestureAction.ERASER,
    GestureAction.PAGE_NEXT, GestureAction.PAGE_PREV, GestureAction.EYEDROP, GestureAction.TOGGLE_TOOLBARS, GestureAction.NONE,
)

/** 켜진 동작에 쓰는 민트색. 어두운 화면에서는 글씨가 묻히지 않게 밝은 쪽을 쓴다. */
@Composable
private fun accent(): Color = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF5CC4BE) else DaymoryTeal

/** 설정의 제스처. 위에서 손가락 수를 고르면 그 손가락으로 하는 동작이 한 줄씩 나오고, 누르면 기능을 고르는 창이 올라온다. */
@Composable
internal fun GestureSettings(session: SessionStore) {
    var fingers by rememberSaveable { mutableIntStateOf(2) }
    var version by remember { mutableIntStateOf(0) }   // 고를 때마다 다시 읽는다
    var choosing by remember { mutableStateOf<GestureMotion?>(null) }

    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(12.dp).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), MaterialTheme.shapes.small)
            .padding(4.dp).selectableGroup()) {
            GestureFingers.forEach { n ->
                val on = n == fingers
                Text(fingerName(n), fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1,
                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.small).background(if (on) DaymoryTeal else Color.Transparent)
                        .selectable(on, role = Role.Tab) { fingers = n }.padding(vertical = 11.dp))
            }
        }
        GestureMotion.entries.forEachIndexed { i, motion ->
            val action = remember(fingers, motion, version) { session.gesture(fingers, motion) }
            val on = action != GestureAction.NONE
            if (i > 0) HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "기능 고르기", role = Role.Button) { choosing = motion }.heightIn(min = 60.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                GesturePicture(fingers, motion, on)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(motion.title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(action.text.label, fontSize = 13.sp, color = if (on) accent() else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (fingers == 2) Text("화면을 확대해 둔 동안에는 두 손가락 밀기가 화면 이동으로 쓰여요.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp))
    }

    choosing?.let { motion ->
        ActionSheet(fingers, motion, session.gesture(fingers, motion), onClose = { choosing = null }) { session.setGesture(fingers, motion, it); version++ }
    }
}

/** 손가락이 닿는 자리를 점으로, 움직임을 화살표나 번지는 원으로 보여 주는 작은 그림. */
@Composable
private fun GesturePicture(fingers: Int, motion: GestureMotion, on: Boolean) {
    val ink = if (on) accent() else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Canvas(Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), MaterialTheme.shapes.small)) {
        val u = size.width / 44f
        val side = motion == GestureMotion.LEFT || motion == GestureMotion.RIGHT
        val upright = motion == GestureMotion.UP || motion == GestureMotion.DOWN
        val gap = if (fingers == 4) 7.6f else 9f
        val r = if (fingers == 4) 2.9f else 3.5f
        val cx = if (upright) 17f else 22f
        val cy = if (side) 16f else 22f
        for (i in 0 until fingers) {
            val t = i - (fingers - 1) / 2f
            val p = Offset((cx + t * gap * (if (upright) 0.85f else 1f)) * u, (cy + t * t * 1.6f - (if (fingers == 2) t * 2f else 1.5f)) * u)
            drawCircle(ink, r * u, p)
            if (motion == GestureMotion.HOLD) drawCircle(ink.copy(alpha = ink.alpha * 0.45f), (r + 2.6f) * u, p, style = Stroke(1.2f * u))
        }
        if (side || upright) {
            val d = if (side) Offset(if (motion == GestureMotion.LEFT) -1f else 1f, 0f) else Offset(0f, if (motion == GestureMotion.UP) -1f else 1f)
            val mid = if (side) Offset(22f, 31f) else Offset(36f, 22f)
            val tip = mid + d * 9f
            val n = Offset(-d.y, d.x)
            fun line(a: Offset, b: Offset) = drawLine(ink, a * u, b * u, 1.9f * u, StrokeCap.Round)
            line(mid - d * 9f, tip); line(tip, tip - d * 4f + n * 3.6f); line(tip, tip - d * 4f - n * 3.6f)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionSheet(fingers: Int, motion: GestureMotion, current: GestureAction, onClose: () -> Unit, onPick: (GestureAction) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GesturePicture(fingers, motion, on = true)
                Spacer(Modifier.width(14.dp))
                Text("${fingerName(fingers)} ${motion.title}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.selectableGroup()) {
                ActionOrder.filter { it.fits(motion) }.forEach { action ->
                    val selected = action == current
                    val text = action.text
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(MaterialTheme.shapes.small)
                            .background(if (selected) accent().copy(alpha = 0.10f) else Color.Transparent)
                            .selectable(selected, role = Role.RadioButton) { onPick(action); scope.launch { sheet.hide(); onClose() } }
                            .heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(text.icon, null, Modifier.size(24.dp), tint = if (selected) accent() else MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(text.label, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            Text(text.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selected) Icon(Icons.Filled.Check, null, tint = accent())
                    }
                }
            }
        }
    }
}
