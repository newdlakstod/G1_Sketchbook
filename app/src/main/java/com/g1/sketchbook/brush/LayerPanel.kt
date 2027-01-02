package com.g1.sketchbook.brush

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.g1.sketchbook.data.LayerInfo
import com.g1.sketchbook.data.MAX_LAYERS
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.theme.DaymoryTeal
import kotlin.math.roundToInt

/** 버튼바의 레이어 버튼과 그 창. [layers]는 [BrushView.onLayersChanged]가 알려 준 아래에서 위 순서. 레이어가 둘 이상이면 청록색이 된다. */
@Composable
internal fun LayerButton(layers: List<LayerInfo>, active: Int, page: Int, view: () -> BrushView?, dock: ToolbarDock) {
    var open by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val edge = with(LocalDensity.current) { 12.dp.roundToPx() }
    Box {
        IconBtn(IconLayersLine, "레이어", tint = if (layers.size > 1) DaymoryTeal else MaterialTheme.colorScheme.onSurface) { open = true }
        if (open) Popup(
            when (dock) {
                ToolbarDock.TOP -> BelowAnchor(gap, edge)
                ToolbarDock.BOTTOM -> AboveAnchor(gap, edge)
                ToolbarDock.LEFT -> SideAnchor(gap, toRight = true, edgeMarginPx = edge)
                ToolbarDock.RIGHT -> SideAnchor(gap, toRight = false, edgeMarginPx = edge)
            }, { open = false }, PopupProperties(focusable = true),
        ) { LayerPanel(layers, active, page, view) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayerPanel(layers: List<LayerInfo>, active: Int, page: Int, view: () -> BrushView?) {
    val context = LocalContext.current
    var deleting by remember { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Column(
            Modifier.width(264.dp).verticalScroll(rememberScrollState()).padding(12.dp).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("레이어", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("  ${layers.size}/$MAX_LAYERS", fontSize = 13.sp, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (layers.size < MAX_LAYERS) IconBtn(Icons.Filled.Add, "레이어 추가") {
                    if (view()?.addLayer() == false) Toast.makeText(context, "메모리가 모자라 레이어를 더 놓을 수 없어요", Toast.LENGTH_SHORT).show()
                }
            }
            for (l in layers.asReversed()) key(l.id) {
                val on = l.id == active
                // 창이 열려 있는 동안에는 그림이 바뀌지 않으므로, 합치거나 지워서 목록이 달라질 때만 다시 만든다.
                val thumb = remember(page, layers.map { it.id }.toSet()) { view()?.layerThumb(l.id, 132)?.asImageBitmap() }
                val back by animateColorAsState(if (on) DaymoryTeal.copy(alpha = 0.14f) else Color.Transparent, label = "고른 레이어")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(back)
                        .clickable(role = Role.Button, onClickLabel = "이 레이어에 그리기") { view()?.selectLayer(l.id) }
                        .semantics { selected = on }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).border(if (on) 2.dp else 1.dp, if (on) DaymoryTeal else colors.outlineVariant, RoundedCornerShape(10.dp))) {
                        thumb?.let { Image(it, null, Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit) }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("레이어 ${l.id}", fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                        val notes = listOfNotNull("${(l.opacity * 100).roundToInt()}%".takeIf { l.opacity < 1f }, "색 섞기".takeIf { l.blend })
                        if (notes.isNotEmpty()) Text(notes.joinToString(" · "), fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                    if (layers.size > 1) IconBtn(if (l.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, if (l.visible) "레이어 ${l.id} 숨기기" else "레이어 ${l.id} 보이기",
                        tint = if (l.visible) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.5f)) { view()?.toggleLayer(l.id) }
                }
            }
            val now = layers.firstOrNull { it.id == active }
            // 혼자 남은 레이어도 흐리게 해 둔 것은 되돌릴 수 있어야 한다.
            if (now != null && (layers.size > 1 || now.opacity < 1f)) {
                val at = layers.indexOf(now)
                Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("불투명도", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    Slider(now.opacity, { view()?.setLayerOpacity(now.id, it) }, Modifier.weight(1f).height(36.dp).padding(horizontal = 8.dp).semantics { contentDescription = "레이어 불투명도" },
                        thumb = { Box(Modifier.size(16.dp).background(DaymoryTeal, CircleShape).border(2.dp, colors.surface, CircleShape)) },
                        track = { state ->
                            Box(Modifier.fillMaxWidth().height(4.dp).background(colors.surfaceVariant, CircleShape)) {
                                Box(Modifier.fillMaxWidth(state.value.coerceIn(0f, 1f)).height(4.dp).background(DaymoryTeal, CircleShape))
                            }
                        })
                    Text("${(now.opacity * 100).roundToInt()}%", fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
                }
                Row(Modifier.fillMaxWidth()) {
                    LayerAction(Icons.Filled.ArrowUpward, "위로", at < layers.lastIndex) { view()?.moveLayer(now.id, 1) }
                    LayerAction(Icons.Filled.ArrowDownward, "아래로", at > 0) { view()?.moveLayer(now.id, -1) }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                        LayerAction(Icons.Filled.InvertColors, "색 섞기", at > 0 || now.blend, on = now.blend) { view()?.setLayerBlend(now.id, !now.blend) }
                    LayerAction(Icons.Filled.VerticalAlignBottom, "합치기", at > 0 && layers[at - 1].visible) { view()?.mergeDown(now.id) }
                    LayerAction(Icons.Filled.Delete, "삭제", layers.size > 1) { if (view()?.layerBlank(now.id) == false) deleting = now.id else view()?.deleteLayer(now.id) }
                }
            }
        }
    }
    if (deleting != 0) AlertDialog(
        onDismissRequest = { deleting = 0 },
        title = { Text("레이어 삭제") },
        text = { Text("레이어 ${deleting}의 그림을 지울까요? 되돌릴 수 없어요.") },
        confirmButton = { TextButton(onClick = { view()?.deleteLayer(deleting); deleting = 0 }) { Text("삭제", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { deleting = 0 }) { Text("취소") } },
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.LayerAction(icon: ImageVector, label: String, enabled: Boolean, on: Boolean = false, onClick: () -> Unit) {
    val tint = (if (on) DaymoryTeal else MaterialTheme.colorScheme.onSurface).copy(alpha = if (enabled) 1f else 0.3f)
    Column(
        Modifier.weight(1f).bounceClick(enabled, onClick = onClick).semantics(mergeDescendants = true) { selected = on }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 11.sp, color = tint, maxLines = 1)
    }
}
