package com.g1.sketchbook.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.g1.sketchbook.brush.BrushControls
import com.g1.sketchbook.brush.BrushPalette
import com.g1.sketchbook.brush.BrushType
import com.g1.sketchbook.brush.BrushView
import com.g1.sketchbook.brush.GestureAction
import com.g1.sketchbook.brush.GestureHud
import com.g1.sketchbook.brush.GestureOverlay
import com.g1.sketchbook.brush.connectGestures
import com.g1.sketchbook.brush.defaultGesture
import com.g1.sketchbook.brush.watchPen
import com.g1.sketchbook.brush.ScreenControls
import com.g1.sketchbook.brush.ToolbarDock
import com.g1.sketchbook.brush.alignment
import com.g1.sketchbook.sketchbook.MAX_PAGES
import com.g1.sketchbook.ui.theme.DaymoryTheme
import com.g1.sketchbook.ui.theme.ThemeMode
import kotlin.math.roundToInt

@Preview(
    name = "13 Personal canvas",
    showBackground = true,
    widthDp = 475,
    heightDp = 751,
)
@Composable
private fun BrushCanvasPreview() {
    var view by remember { mutableStateOf<BrushView?>(null) }
    var brush by remember { mutableStateOf(BrushType.PEN) }
    var color by remember { mutableLongStateOf(BrushPalette.first()) }
    var sizeDp by remember { mutableFloatStateOf(20f) }
    var opacity by remember { mutableFloatStateOf(100f) }
    var erasing by remember { mutableStateOf(false) }
    var lassoActive by remember { mutableStateOf(false) }
    var fillActive by remember { mutableStateOf(false) }
    var lassoDeleteAt by remember { mutableStateOf<Offset?>(null) }
    var preStylusErasing by remember { mutableStateOf(false) }
    var preStylusLasso by remember { mutableStateOf(false) }
    var preStylusFill by remember { mutableStateOf(false) }
    var eraserOpacity by remember { mutableFloatStateOf(100f) }
    var eraserBlur by remember { mutableFloatStateOf(0f) }
    val effectiveOpacity = if (erasing) eraserOpacity else opacity
    val hud = remember { GestureHud() }
    var eyedropArmed by remember { mutableStateOf(false) }
    var eyedropPreview by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
    var locked by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(true) }
    var collapsed by remember { mutableStateOf(false) }
    // 고른 붓·지우개를 한 번 더 누르면 열리는 붓 종류 창. 그리기 시작하면 닫힌다.
    var brushPanelOpen by remember { mutableStateOf(false) }
    var dock by remember { mutableStateOf(ToolbarDock.TOP) }
    var dragPx by remember { mutableStateOf(Offset.Zero) }
    var toolbarContainerRootPos by remember { mutableStateOf(Offset.Zero) }
    var layers by remember { mutableStateOf(emptyList<com.g1.sketchbook.data.LayerInfo>()) }
    var activeLayer by remember { mutableIntStateOf(1) }
    var pagesOpen by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }
    var readModeOpen by remember { mutableStateOf(false) }
    // 2026-08-30: SketchbookCanvasScreen에 추가된 두 기능(올가미 선택 저장, 페이지 다운로드)을
    // 미리보기에도 같이 반영 — "실제 화면과 같은 구조" 원칙(위 BoxWithConstraints 주석 참고).
    var showDownloadSheet by remember { mutableStateOf(false) }

    DaymoryTheme(mode = ThemeMode.LIGHT) {
        // 실제 화면과 같은 구조: 캔버스가 전체를 채우고, 버튼바는 그 위에 떠 있는 오버레이
        // (기존엔 Column으로 버튼바를 캔버스 아래 고정시켰는데, 그러면 dock/드래그 손잡이를
        // 미리보기에서 확인할 수 없어서 실제와 동일한 BoxWithConstraints 오버레이 구조로 바꿈).
        BoxWithConstraints(
            Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                .onGloballyPositioned { toolbarContainerRootPos = it.positionInRoot() },
        ) {
            val toolbarContainerWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
            val toolbarContainerHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxHeight.toPx() }
            val topInset = com.g1.sketchbook.brush.topBarInsetPx(dock, fullscreen)
            AndroidView(
                modifier = Modifier.fillMaxSize().watchPen { view },
                factory = { context ->
                    BrushView(context).apply {
                        initCanvas(390, 600)
                        onLayersChanged = { infos, active -> layers = infos; activeLayer = active }
                        view = this
                    }
                },
                update = { v ->
                    v.topInset = topInset
                    v.onTouchDown = { brushPanelOpen = false; pagesOpen = false }
                    v.brush = brush
                    v.color = color.toInt()
                    v.strokeSize = sizeDp
                    v.opacity = effectiveOpacity / 100f
                    v.erasing = erasing
                    v.locked = locked
                    v.eraserBlur = eraserBlur
                    v.lassoMode = lassoActive
                    v.fillMode = fillActive
                    v.onLassoSelectionChanged = { has, x, y -> lassoDeleteAt = if (has) Offset(x, y) else null }
                    v.onStylusButtonChanged = { pressed ->
                        if (pressed) {
                            preStylusErasing = erasing; preStylusLasso = lassoActive; preStylusFill = fillActive
                            erasing = true; lassoActive = false; fillActive = false
                        } else {
                            erasing = preStylusErasing; lassoActive = preStylusLasso; fillActive = preStylusFill
                        }
                    }
                    v.eyedropArmed = eyedropArmed
                    v.onEyedropPreview = { c, x, y -> eyedropPreview = Triple(c, x, y) }
                    v.onEyedrop = { c -> color = (c.toLong() and 0xFFFFFFFFL); erasing = false; eyedropArmed = false; eyedropPreview = null }
                    v.onEyedropCancel = { eyedropArmed = false; eyedropPreview = null }
                    v.connectGestures(hud, ::defaultGesture, brush, erasing, color, sizeDp, effectiveOpacity, { sizeDp = it },
                        { if (erasing) eraserOpacity = it else opacity = it }, { color = it; erasing = false }) { action ->
                        when (action) {
                            GestureAction.EYEDROP -> eyedropArmed = true
                            GestureAction.ERASER -> { erasing = !erasing; if (erasing) { lassoActive = false; fillActive = false } }
                            GestureAction.TOGGLE_TOOLBARS -> collapsed = !collapsed
                            else -> {}
                        }
                    }
                },
            )
            eyedropPreview?.let { (c, x, y) -> com.g1.sketchbook.brush.EyedropFloatingPreview(c, x, y) }
            lassoDeleteAt?.let { p -> com.g1.sketchbook.brush.LassoDeleteButton(p.x, p.y, onDelete = { view?.deleteLassoSelection() }) }
            // 실제 저장(saveImage)은 로컬 저장소를 건드리는 부작용이라 미리보기 규칙상 안 함 —
            // 버튼이 뜨고 눌리는지만 확인하는 자리(MockReadModeOverlay와 같은 이유).
            lassoDeleteAt?.let { p -> com.g1.sketchbook.brush.LassoSaveButton(p.x, p.y, onSave = {}) }
            fun barModifier(barDock: ToolbarDock, barCollapsed: Boolean, barDragPx: Offset) = Modifier
                .align(barDock.alignment())
                .let {
                    val horizontal = barDock == ToolbarDock.TOP || barDock == ToolbarDock.BOTTOM
                    if (!barCollapsed && horizontal) it.fillMaxWidth() else it
                }
                .offset { IntOffset(barDragPx.x.roundToInt(), barDragPx.y.roundToInt()) }
            GestureOverlay(hud, brush, Color(color), erasing, sizeDp, effectiveOpacity, { s -> view?.onScreen(s) ?: s },
                top = com.g1.sketchbook.share.belowBar(dock, fullscreen), leftBar = dock == ToolbarDock.LEFT, onEraser = { erasing = true; lassoActive = false; fillActive = false }) {
                brush = it; erasing = false; lassoActive = false; fillActive = false
            }
            BrushControls(
                brush = brush,
                color = color,
                sizeDp = sizeDp,
                opacity = effectiveOpacity,
                erasing = erasing,
                onBrush = { brush = it; erasing = false; lassoActive = false; fillActive = false },
                onColor = { color = it },
                onSize = { sizeDp = it },
                onOpacity = { if (erasing) eraserOpacity = it else opacity = it },
                onToggleErase = { erasing = !erasing; if (erasing) { lassoActive = false; fillActive = false } },
                eraserBlur = eraserBlur,
                onEraserBlur = { eraserBlur = it },
                onUndo = { view?.undo() },
                onRedo = { view?.redo() },
                onClear = { view?.clearCanvas() },
                eyedropArmed = eyedropArmed,
                onToggleEyedrop = { eyedropArmed = !eyedropArmed },
                lassoActive = lassoActive,
                onToggleLasso = { lassoActive = !lassoActive; if (lassoActive) { erasing = false; fillActive = false } },
                fillActive = fillActive,
                onToggleFill = { fillActive = !fillActive; if (fillActive) { erasing = false; lassoActive = false } },
                collapsed = collapsed,
                onToggleCollapsed = { collapsed = !collapsed },
                onDragBar = { d -> dragPx += d },
                onDragBarEnd = { targetDock ->
                    dock = targetDock
                    dragPx = Offset.Zero
                },
                containerRootPos = toolbarContainerRootPos,
                containerWidthPx = toolbarContainerWidthPx,
                containerHeightPx = toolbarContainerHeightPx,
                dock = dock,
                panelOpen = brushPanelOpen, onPanelOpen = { brushPanelOpen = it },
                layered = layers.size > 1,
                trailing = {
                    com.g1.sketchbook.brush.LayerButton(layers, activeLayer, currentPage, { view }, dock)
                    Text("${currentPage + 1}/$MAX_PAGES", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    ScreenControls(
                        onOpenPages = { pagesOpen = true },
                        onReadMode = { readModeOpen = true },
                        onRotate = { view?.rotate() },
                        locked = locked, onToggleLock = { locked = !locked },
                        fullscreen = fullscreen, onToggleFullscreen = { fullscreen = !fullscreen },
                        onDownload = { showDownloadSheet = true },
                        onCollapseBar = if (collapsed) null else { { brushPanelOpen = false; collapsed = true } },
                        onExit = {},
                        dock = dock,
                    )
                },
                modifier = barModifier(dock, collapsed, dragPx),
            )
            // 미리보기는 저장소를 읽지 않으므로 그림 없는 빈 쪽으로 보인다.
            com.g1.sketchbook.sketchbook.PageStrip(
                pagesOpen, currentPage, MAX_PAGES, thumb = { null }, stamp = { 0L },
                onSelect = { currentPage = it }, onReorder = { order -> currentPage = order.indexOf(currentPage); true },
                onDismiss = { pagesOpen = false }, modifier = Modifier.align(Alignment.BottomCenter),
                lift = if (dock == ToolbarDock.BOTTOM) com.g1.sketchbook.brush.TopBarSpace else 0.dp,
            )
        }
        if (readModeOpen) {
            MockReadModeOverlay(onClose = { readModeOpen = false })
        }
        if (showDownloadSheet) {
            // 실제 저장 창(SketchbookScreens.kt)을 그대로 재사용 — 저장은 하지 않고 닫기만 한다.
            com.g1.sketchbook.sketchbook.SketchbookDownloadSheet(
                "preview", loadPlain = { view?.uprightBitmap() }, loadTransparent = { view?.uprightContent() },
                onDismiss = { showDownloadSheet = false },
                previewMode = true,
            )
        }
    }
}

/** 실제 `ReadModeScreen`(readmode/ReadModeScreen.kt)은 `SketchbookRepository`+실제 그림 비트맵으로
 *  GLSurfaceView 페이지-커얼을 그리는데, Preview는 로컬 저장소를 건드리지 않는다는 규칙이라
 *  그대로 못 쓴다 — Interactive Preview에서 "화면 설정 → 읽기모드"
 *  버튼을 눌렀을 때 진입 자체는 되는지만 확인하는 자리표시자(실제 페이지 넘기기 손맛·GL 렌더링은
 *  실기기/에뮬레이터에서 확인). */
@Composable
private fun MockReadModeOverlay(onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Text("읽기모드 (미리보기 자리표시자)", color = Color.White)
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp).size(40.dp)
                .clip(RoundedCornerShape(50)).background(Color(0x66000000)),
        ) {
            Icon(Icons.Filled.Close, "닫기", tint = Color.White)
        }
    }
}

