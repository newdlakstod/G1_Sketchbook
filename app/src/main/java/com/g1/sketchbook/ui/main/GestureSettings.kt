package com.g1.sketchbook.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.brush.GestureAction
import com.g1.sketchbook.data.SessionStore
import com.g1.sketchbook.ui.theme.DaymoryTeal
import kotlinx.coroutines.launch

/** 손가락 동작 하나. 그림은 [GesturePicture]가 그린다. */
private enum class Gesture(val title: String) {
    TAP2("두 손가락으로 톡"), TAP3("세 손가락으로 톡"), HOLD("한 손가락으로 꾹"), SWIPE3("세 손가락으로 밀기")
}

private class ActionText(val label: String, val detail: String, val icon: ImageVector)

private val GestureAction.text: ActionText
    get() = when (this) {
        GestureAction.UNDO -> ActionText("되돌리기", "방금 그은 선을 지웁니다", Icons.AutoMirrored.Filled.Undo)
        GestureAction.REDO -> ActionText("다시 실행", "되돌린 선을 다시 살립니다", Icons.AutoMirrored.Filled.Redo)
        GestureAction.EYEDROP -> ActionText("색상 스포이드", "닿은 곳의 색을 붓 색으로 고릅니다", Icons.Filled.Colorize)
        GestureAction.TOGGLE_TOOLBARS -> ActionText("버튼바 접기와 펼치기", "그리는 자리를 넓게 씁니다", Icons.Filled.UnfoldLess)
        GestureAction.NONE -> ActionText("사용 안 함", "이 동작에 아무 일도 하지 않습니다", Icons.Filled.Block)
    }

/** 켜진 동작에 쓰는 민트색. 어두운 화면에서는 글씨가 묻히지 않게 밝은 쪽을 쓴다. */
@Composable
private fun accent(): Color = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF5CC4BE) else DaymoryTeal

/** 설정의 제스처 목록. 한 줄에 동작 하나와 지금 기능을 보여 주고, 누르면 기능을 고르는 창이 올라온다. */
@Composable
internal fun GestureSettings(session: SessionStore) {
    var tap2 by remember { mutableStateOf(session.twoFingerTapAction) }
    var tap3 by remember { mutableStateOf(session.threeFingerTapAction) }
    var hold by remember { mutableStateOf(session.longPressAction) }
    var swipe by remember { mutableStateOf(session.swipePages) }
    var choosing by remember { mutableStateOf<Gesture?>(null) }

    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        listOf(Gesture.TAP2 to tap2, Gesture.TAP3 to tap3, Gesture.HOLD to hold).forEach { (gesture, action) ->
            val on = action != GestureAction.NONE
            GestureRow(gesture, action.text.label, on, Modifier.clickable(onClickLabel = "기능 고르기", role = Role.Button) { choosing = gesture }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(Modifier.padding(start = 76.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        GestureRow(Gesture.SWIPE3, if (swipe) "스케치북 페이지 넘기기" else "사용 안 함", swipe,
            Modifier.toggleable(swipe, role = Role.Switch) { swipe = it; session.swipePages = it }) {
            Switch(swipe, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = DaymoryTeal, checkedThumbColor = Color.White))
        }
    }

    choosing?.let { gesture ->
        val current = when (gesture) { Gesture.TAP2 -> tap2; Gesture.TAP3 -> tap3; else -> hold }
        ActionSheet(gesture, current, onClose = { choosing = null }) { picked ->
            when (gesture) {
                Gesture.TAP2 -> { tap2 = picked; session.twoFingerTapAction = picked }
                Gesture.TAP3 -> { tap3 = picked; session.threeFingerTapAction = picked }
                else -> { hold = picked; session.longPressAction = picked }
            }
        }
    }
}

@Composable
private fun GestureRow(gesture: Gesture, value: String, on: Boolean, modifier: Modifier, end: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        GesturePicture(gesture, on)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(gesture.title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(value, fontSize = 13.sp, color = if (on) accent() else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        end()
    }
}

/** 손가락이 닿는 자리를 점으로 보여 주는 작은 그림. 꾹 누르기는 번지는 원, 밀기는 양쪽 화살표를 더한다. */
@Composable
private fun GesturePicture(gesture: Gesture, on: Boolean) {
    val ink = if (on) accent() else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Canvas(Modifier.size(46.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), MaterialTheme.shapes.small)) {
        val u = size.width / 46f
        val line = Stroke(1.8f * u, cap = StrokeCap.Round)
        fun finger(x: Float, y: Float) = drawCircle(ink, 4.4f * u, Offset(x * u, y * u))
        when (gesture) {
            Gesture.TAP2 -> { finger(16.5f, 25f); finger(29.5f, 21f) }
            Gesture.TAP3 -> { finger(11.5f, 26f); finger(23f, 20f); finger(34.5f, 24f) }
            Gesture.HOLD -> {
                finger(23f, 23f)
                drawCircle(ink.copy(alpha = ink.alpha * 0.6f), 9f * u, Offset(23f * u, 23f * u), style = line)
                drawCircle(ink.copy(alpha = ink.alpha * 0.3f), 14f * u, Offset(23f * u, 23f * u), style = line)
            }
            Gesture.SWIPE3 -> {
                finger(11.5f, 19f); finger(23f, 14f); finger(34.5f, 17f)
                fun stroke(x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(ink, Offset(x0 * u, y0 * u), Offset(x1 * u, y1 * u), 1.8f * u, StrokeCap.Round)
                stroke(11f, 33f, 35f, 33f); stroke(11f, 33f, 15f, 29.5f); stroke(11f, 33f, 15f, 36.5f); stroke(35f, 33f, 31f, 29.5f); stroke(35f, 33f, 31f, 36.5f)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionSheet(gesture: Gesture, current: GestureAction, onClose: () -> Unit, onPick: (GestureAction) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                GesturePicture(gesture, on = true)
                Spacer(Modifier.width(14.dp))
                Text(gesture.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.selectableGroup()) {
                (GestureAction.entries - GestureAction.NONE + GestureAction.NONE).forEach { action ->
                    val selected = action == current
                    val text = action.text
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                            .background(if (selected) accent().copy(alpha = 0.10f) else Color.Transparent, MaterialTheme.shapes.small)
                            .selectable(selected, role = Role.RadioButton) { onPick(action); scope.launch { sheet.hide(); onClose() } }
                            .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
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
