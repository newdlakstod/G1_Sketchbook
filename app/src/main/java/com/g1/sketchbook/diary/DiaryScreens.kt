package com.g1.sketchbook.diary

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.g1.sketchbook.R
import com.g1.sketchbook.brush.BrushControls
import com.g1.sketchbook.brush.BrushType
import com.g1.sketchbook.brush.BrushView
import com.g1.sketchbook.brush.connectGestures
import com.g1.sketchbook.brush.defaultGesture
import com.g1.sketchbook.brush.watchPen
import com.g1.sketchbook.brush.ColorPickerCard
import com.g1.sketchbook.brush.IconSliderRow
import com.g1.sketchbook.brush.alignment
import com.g1.sketchbook.diary.export.FrameStrip
import com.g1.sketchbook.diary.export.FrameStyle
import com.g1.sketchbook.diary.export.MonthPosterScreen
import com.g1.sketchbook.diary.export.PolaroidScreen
import com.g1.sketchbook.diary.export.PosterDay
import com.g1.sketchbook.diary.export.handwriting
import com.g1.sketchbook.diary.export.loadFrameImage
import com.g1.sketchbook.diary.export.rememberExporter
import com.g1.sketchbook.diary.export.renderFrame
import com.g1.sketchbook.diary.export.renderPolaroid
import com.g1.sketchbook.sketchbook.Catalog
import com.g1.sketchbook.ui.IconSaveCalendar
import com.g1.sketchbook.ui.IconSaveFrame
import com.g1.sketchbook.ui.IconSavePolaroid
import com.g1.sketchbook.ui.IconSaveSketch
import com.g1.sketchbook.ui.IconSaveTransparent
import com.g1.sketchbook.ui.SaveChip
import com.g1.sketchbook.ui.SaveOption
import com.g1.sketchbook.ui.SaveSheet
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.excludeSystemGestureEdges
import com.g1.sketchbook.ui.onCheckerboard
import com.g1.sketchbook.ui.previewSized
import com.g1.sketchbook.ui.saveAndAnnounce
import com.g1.sketchbook.ui.theme.BodoniMTBlack
import com.g1.sketchbook.ui.theme.Cavorting
import com.g1.sketchbook.ui.theme.Dimens
import com.g1.sketchbook.ui.theme.Pretendard
import java.util.Calendar
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------- 그림일기 편집 (full-screen A4 editor for one date) ----------------

@Composable
fun DiaryEditorScreen(date: String, myUid: String = "", onBack: () -> Unit, previewMode: Boolean = false) {
    val ctx = LocalContext.current
    val repo = if (previewMode) null else remember(ctx) { DiaryRepository(ctx) }
    val backup = remember { com.g1.sketchbook.backup.BackupRepository() }
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<BrushView?>(null) }
    // 스케치북과 같은 값을 쓴다. 마지막에 쓰던 붓·색·굵기·투명도로 시작한다.
    val session = if (previewMode) null else remember(ctx) { com.g1.sketchbook.data.SessionStore(ctx) }
    var brush by remember { mutableStateOf(session?.lastBrush ?: BrushType.PEN) }
    LaunchedEffect(brush) { session?.lastBrush = brush }
    var color by remember { mutableLongStateOf(session?.brushColor ?: 0xFF1E2D4CL) }
    LaunchedEffect(color) { session?.brushColor = color }
    var erasing by remember { mutableStateOf(false) }
    var lassoActive by remember { mutableStateOf(false) }
    var fillActive by remember { mutableStateOf(false) }
    var lassoDeleteAt by remember { mutableStateOf<Offset?>(null) }
    var preLassoErasing by remember { mutableStateOf(false) }
    var preLassoFillActive by remember { mutableStateOf(false) }
    // S펜 버튼을 누르고 있는 동안만 지우개로 전환했다가, 떼면 누르기 직전 도구로 되돌린다.
    var preStylusErasing by remember { mutableStateOf(false) }
    var preStylusLasso by remember { mutableStateOf(false) }
    var preStylusFill by remember { mutableStateOf(false) }
    val sizeByBrush = remember { mutableStateMapOf(*BrushType.entries.map { it to (session?.brushSize(it) ?: Dimens.Brush.penWidth) }.toTypedArray()) }
    val opacityByBrush = remember { mutableStateMapOf(*BrushType.entries.map { it to (session?.brushOpacity(it) ?: 100f) }.toTypedArray()) }
    var eraserSize by remember { mutableFloatStateOf(session?.eraserSize ?: Dimens.Brush.eraserWidth) }
    var eraserOpacity by remember { mutableFloatStateOf(session?.eraserOpacity ?: 100f) }
    var eraserBlur by remember { mutableFloatStateOf(session?.eraserBlur ?: 0f) }
    val sizeDp = if (erasing) eraserSize else sizeByBrush[brush] ?: 10f
    val opacity = if (erasing) eraserOpacity else opacityByBrush[brush] ?: 100f
    fun setSize(s: Float) { if (erasing) eraserSize = s else sizeByBrush[brush] = s }
    fun setOpacity(o: Float) { if (erasing) eraserOpacity = o else opacityByBrush[brush] = o }
    val hud = remember { com.g1.sketchbook.brush.GestureHud() }
    // 손을 움직이는 내내 설정 파일을 쓰지 않도록, 값이 멈춘 뒤에 한 번만 저장한다.
    LaunchedEffect(brush, erasing, sizeDp, opacity) {
        if (session == null) return@LaunchedEffect
        delay(400)
        if (erasing) { session.eraserSize = sizeDp; session.eraserOpacity = opacity }
        else { session.setBrushSize(brush, sizeDp); session.setBrushOpacity(brush, opacity) }
    }
    var libraries by remember(session) {
        mutableStateOf(session?.libraries ?: emptyList())
    }
    var activeLibraryIds by remember(session) {
        mutableStateOf(session?.activeLibraryIds ?: emptyList())
    }
    var eyedropArmed by remember { mutableStateOf(false) }
    var eyedropPreview by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
    val size = remember { Catalog.size("a4") }
    val cw = size.pxW(); val ch = size.pxH()
    // 종이+필기를 합성한 exportBitmap()은 새 비트맵 할당 + 종이질감 합성 그리기라 붓질마다 부르면
    // (특히 해칭처럼 짧은 붓질을 연달아 그을 때) 메인 스레드 렉으로 체감된다. 되돌리기에 쓰이는
    // 필기 전용 content는 단순 복사라 가볍고 손실 위험도 없으니 매 붓질 그대로 저장하고, 무거운
    // 합성 저장(달력 썸네일·백업용)만 그리기가 잠시 멈춘 뒤 한 번 모아서 한다(2026-08-26).
    var pendingCompositeJob by remember { mutableStateOf<Job?>(null) }
    val contentWriter = remember { com.g1.sketchbook.data.LatestWriter() }
    // 이번에 실제로 그림이 바뀌었는지 — 열었다 닫기만 했으면 아무것도 저장하지 않는다. 안 그러면 보기만
    // 한 기기의 저장 시각이 최신이 돼서 다른 기기에서 그린 것을 덮어쓸 수 있다.
    var contentChanged by remember { mutableStateOf(false) }
    // 필기 레이어(content)가 이 날의 그림 전체를 담고 있는지. 합성본만 있는 날(구형 일기, 필기 없이 올라온
    // 백업)은 합성본을 바탕에 깔고 그리므로 content엔 새 획만 있다 — 그걸 저장하면 다음에 열 때 content만
    // 보고 이전 그림이 사라지므로, 그런 날은 합성본만 저장한다(투명 저장은 지원 안 됨, 2026-12-31).
    var layered by remember { mutableStateOf(true) }
    val compositeWriter = remember { com.g1.sketchbook.data.LatestWriter() }

    fun saveComposite(ticket: Long, composited: Bitmap) {
        compositeWriter.write(date, ticket) { repo?.save(date, composited) }
        composited.recycle()
    }

    // 계정 백업은 손을 6초쯤 쉴 때, 앞의 것이 다 올라간 뒤에 저장된 파일을 읽어 올린다. 잠깐 쉴 때마다 올리면 못 보낸 그림이 쌓여 앱이 꺼진다.
    val uploading = remember { java.util.concurrent.atomic.AtomicInteger() }
    fun uploadSaved() {
        val r = repo ?: return
        if (myUid.isBlank()) return
        uploading.incrementAndGet()
        scope.launch(Dispatchers.IO + NonCancellable) {
            try {
                val at = r.updatedAt(date)
                compositeWriter.exclusive { r.load(date) }?.let { image ->
                    // content를 빼고 올리면 원격의 필기 레이어가 지워지므로 있으면 항상 같이 올린다.
                    val content = contentWriter.exclusive { r.loadContent(date) }
                    backup.pushDiaryDay(myUid, date, image, at, content)
                    image.recycle(); content?.recycle()
                }
            } finally { uploading.decrementAndGet() }
        }
    }
    val uploader = remember { com.g1.sketchbook.data.Coalescer(scope, 6000, 60_000, { uploading.get() > 0 || view?.drawing == true }) { uploadSaved() } }

    fun scheduleCompositeSave(v: BrushView) {
        pendingCompositeJob?.cancel()
        pendingCompositeJob = scope.launch {
            delay(1500)
            while (v.drawing) delay(100)
            val composited = v.exportBitmap() ?: return@launch
            val ticket = compositeWriter.ticket(date)
            withContext(Dispatchers.IO) { saveComposite(ticket, composited) }
            uploader.request()
        }
    }

    /** 화면을 나가거나 전체 지우기처럼 결과를 바로 반영해야 할 때 — 대기 중인 디바운스를 취소하고
     *  지금 상태로 즉시 한 번 합성 저장한다. 화면이 사라져도 취소되지 않게 NonCancellable로 돌린다. */
    fun flushCompositeSave(v: BrushView) {
        pendingCompositeJob?.cancel()
        val composited = v.exportBitmap() ?: return
        val ticket = compositeWriter.ticket(date)
        // 합성본이 유일한 원본인 날은 나가자마자 다시 열어도 최신이 보이도록 파일부터 바로 쓴다.
        if (!layered) compositeWriter.write(date, ticket) { repo?.save(date, composited) }
        uploader.cancel()
        scope.launch(Dispatchers.IO + NonCancellable) { saveComposite(ticket, composited); uploadSaved() }
    }

    // 선마다 15MB 사본을 만들면 저장보다 빨리 쌓이므로, 손이 잠깐 쉴 때 앞의 저장이 끝난 다음 한 번만 만든다.
    val contentWriting = remember { java.util.concurrent.atomic.AtomicInteger() }
    val contentSaver = remember {
        com.g1.sketchbook.data.Coalescer(scope, 500, 4000, { contentWriting.get() > 0 || view?.drawing == true }) {
            view?.takeIf { layered }?.exportContent()?.let { content ->
                val ticket = contentWriter.ticket(date)
                contentWriting.incrementAndGet()
                scope.launch(Dispatchers.IO + NonCancellable) {
                    try { contentWriter.write(date, ticket) { repo?.saveContent(date, content) } } finally { contentWriting.decrementAndGet(); content.recycle() }
                }
            }
        }
    }
    androidx.lifecycle.compose.LifecycleStartEffect(contentSaver) { onStopOrDispose { contentSaver.now() } }

    fun saveCurrent(v: BrushView) {
        contentChanged = true
        if (layered) contentSaver.request()
        scheduleCompositeSave(v)
    }
    // 스케치북/공유노트와 동일한 오버레이+dock+드래그+최소화+잠금+전체화면 구조로 통일(2026-08-20,
    // 예전엔 캔버스 아래 고정된 단순 바 하나뿐이었음). 다이어리는 하루 단위라 페이지 버튼만 없다.
    // 공유모드와 동일하게 항상 전체화면 — 상태/내비게이션 바 자리까지 그림 영역으로 쓴다.
    val fullscreen = true
    var locked by remember { mutableStateOf(false) }
    var toolbarCollapsed by remember { mutableStateOf(false) }
    // 고른 붓·지우개를 한 번 더 누르면 열리는 붓 종류 창. 그리기 시작하면 닫힌다.
    var brushPanelOpen by remember { mutableStateOf(false) }
    var toolbarDock by remember { mutableStateOf(com.g1.sketchbook.brush.ToolbarDock.TOP) }
    var toolbarDragPx by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    // 버튼바 도킹 판정에 쓰는, 버튼바가 떠 있는 바깥 컨테이너(BoxWithConstraints)의 화면(루트)
    // 좌표 — DragHandle이 손을 뗀 절대 위치를 이 컨테이너 기준 상대 좌표로 바꾸는 데 필요하다.
    var toolbarContainerRootPos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    // 나가기 전엔 디바운스 중이던 합성 저장을 기다리지 않고 바로 한 번 반영 — 마지막 몇 붓질이
    // 최대 800ms 늦게 반영되는 것조차 남지 않도록.
    // 필기 레이어도 여기서 한 번 더 바로 저장한다 — 되돌리기 직후 나가면 화면이 사라지면서 대기 중이던
    // 저장이 취소될 수 있다.
    // 저장을 기다리는 동안 또 눌러도 한 번만 나간다.
    val leaving = remember { java.util.concurrent.atomic.AtomicBoolean() }
    val flushAndBack: () -> Unit = {
        if (!leaving.getAndSet(true)) scope.launch {
            view?.drawEnabled = false
            view?.takeIf { contentChanged }?.let { v ->
                contentSaver.cancel()
                if (layered) v.exportContent()?.let { content ->
                    withContext(Dispatchers.IO) { contentWriter.write(date, contentWriter.ticket(date)) { repo?.saveContent(date, content) } }
                    content.recycle()
                }
                flushCompositeSave(v)
            }
            onBack()
        }
    }
    com.g1.sketchbook.ui.ImmersiveModeEffect(hidden = fullscreen)
    BackHandler { flushAndBack() }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .let { if (fullscreen) it else it.systemBarsPadding() }
            // 버튼바를 좌/우 가장자리로 끌어 도킹하려는 드래그가 시스템 뒤로가기 스와이프에 터치를
            // 뺏길 수 있었다(2026-08-29).
            .excludeSystemGestureEdges()
            .onGloballyPositioned { toolbarContainerRootPos = it.positionInRoot() },
    ) {
        val toolbarContainerWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val toolbarContainerHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        Box(Modifier.fillMaxSize().padding(if (fullscreen) 0.dp else Dimens.Canvas.outerPadding), contentAlignment = Alignment.Center) {
            BoxWithConstraints {
                val ratio = cw.toFloat() / ch
                val w = if (maxWidth / ratio <= maxHeight) maxWidth else maxHeight * ratio
                val h = w / ratio
                Box(Modifier.width(w).height(h)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize().watchPen { view },
                        factory = { c ->
                            BrushView(c).also { v ->
                                // "투명 저장" 이전(구형)에 쓰인 일기는 종이+붓질이 이미 한 장으로
                                // 합쳐진 파일(repo.load)만 있고 붓질만 따로 담은 content 파일이
                                // 없다 — 예전엔 이 합쳐진 파일을 그대로 content에 부어 넣어서, 그
                                // 뒤로 아무리 다시 그려도 content 자체에 종이 질감이 눌러붙어 있는
                                // 채였다(투명 배경으로 저장해도 종이가 같이 나오던 버그, 2026-08-29).
                                // 옛 그림은 다시 붓질만 분리할 수 없으니, 대신 그 합쳐진 이미지를
                                // paper 자리에 "고정 배경"으로 깔고 content는 진짜 빈 투명으로
                                // 시작한다. 이런 날은 layered=false라 새 획도 합성본에만 저장한다.
                                val content = repo?.loadContent(date)
                                val base = if (content == null) repo?.load(date) else null
                                layered = base == null
                                v.paper = base ?: BitmapFactory.decodeResource(c.resources, R.drawable.paper_watercolor)
                                v.initCanvas(cw, ch)
                                v.loadContent(content)
                                view = v
                            }
                        },
                        update = { v ->
                            v.onTouchDown = { brushPanelOpen = false }
                            v.brush = brush; v.color = color.toInt(); v.strokeSize = sizeDp; v.opacity = opacity / 100f
                            v.erasing = erasing; v.locked = locked; v.eraserBlur = eraserBlur
                            v.lassoMode = lassoActive; v.fillMode = fillActive
                            v.onLassoSelectionChanged = { has, x, y -> lassoDeleteAt = if (has) Offset(x, y) else null }
                            v.eyedropArmed = eyedropArmed
                            v.onEyedropPreview = { c, x, y -> eyedropPreview = Triple(c, x, y) }
                            v.onEyedrop = { c -> color = (c.toLong() and 0xFFFFFFFFL); erasing = false; eyedropArmed = false; eyedropPreview = null }
                            v.onEyedropCancel = { eyedropArmed = false; eyedropPreview = null }
                            v.connectGestures(hud, session?.let { it::gesture } ?: ::defaultGesture, brush, erasing, sizeDp, opacity, { setSize(it) }, { setOpacity(it) }) { action ->
                                when (action) {
                                    com.g1.sketchbook.brush.GestureAction.EYEDROP -> eyedropArmed = true
                                    com.g1.sketchbook.brush.GestureAction.ERASER -> { erasing = !erasing; if (erasing) { lassoActive = false; fillActive = false } }
                                    com.g1.sketchbook.brush.GestureAction.TOGGLE_TOOLBARS -> toolbarCollapsed = !toolbarCollapsed
                                    else -> {}
                                }
                            }
                            v.onLassoTapOutside = { lassoActive = false; erasing = preLassoErasing; fillActive = preLassoFillActive }
                            v.onStylusButtonChanged = { pressed ->
                                if (pressed) {
                                    preStylusErasing = erasing; preStylusLasso = lassoActive; preStylusFill = fillActive
                                    erasing = true; lassoActive = false; fillActive = false
                                } else {
                                    erasing = preStylusErasing; lassoActive = preStylusLasso; fillActive = preStylusFill
                                }
                            }
                            v.onStrokeEnd = { saveCurrent(v) }
                        },
                    )
                    eyedropPreview?.let { (c, x, y) -> com.g1.sketchbook.brush.EyedropFloatingPreview(c, x, y) }
                    lassoDeleteAt?.let { p -> com.g1.sketchbook.brush.LassoDeleteButton(p.x, p.y, onDelete = { view?.deleteLassoSelection() }) }
                }
            }
        }
        fun barModifier(dock: com.g1.sketchbook.brush.ToolbarDock, collapsed: Boolean, dragPx: androidx.compose.ui.geometry.Offset) = Modifier
            .align(dock.alignment())
            .let {
                val horizontal = dock == com.g1.sketchbook.brush.ToolbarDock.TOP || dock == com.g1.sketchbook.brush.ToolbarDock.BOTTOM
                if (!collapsed && horizontal) it.fillMaxWidth() else it
            }
            .offset { androidx.compose.ui.unit.IntOffset(dragPx.x.roundToInt(), dragPx.y.roundToInt()) }
        com.g1.sketchbook.brush.GestureOverlay(hud, brush, androidx.compose.ui.graphics.Color(color), erasing, sizeDp, opacity, { s -> view?.onScreen(s) ?: s },
            top = com.g1.sketchbook.share.belowBar(toolbarDock, fullscreen), onEraser = { erasing = true; lassoActive = false; fillActive = false }) {
            brush = it; erasing = false; lassoActive = false; fillActive = false
        }
        BrushControls(brush, color, sizeDp, opacity, erasing,
            onBrush = { brush = it; erasing = false; lassoActive = false; fillActive = false },
            onColor = { color = it; erasing = false },
            onSize = { setSize(it) },
            onOpacity = { setOpacity(it) },
            onToggleErase = { erasing = !erasing; if (erasing) { lassoActive = false; fillActive = false } },
            eraserBlur = eraserBlur, onEraserBlur = { eraserBlur = it; session?.eraserBlur = it },
            onUndo = { view?.undo() }, onRedo = { view?.redo() },
            onClear = {
                view?.clearCanvas()
                view?.let { v -> saveCurrent(v); flushCompositeSave(v) }
            },
            libraries = libraries,
            activeLibraryIds = activeLibraryIds,
            onToggleActiveLibrary = { id ->
                val next = com.g1.sketchbook.data.toggleActiveLibrary(session?.activeLibraryIds ?: activeLibraryIds, id)
                activeLibraryIds = next; session?.let { it.activeLibraryIds = next }
            },
            onCreateLibrary = { name -> session?.let { s -> libraries = com.g1.sketchbook.data.createLibrarySynced(scope, s, backup, myUid, name) } },
            onRenameLibrary = { id, name -> session?.let { s -> libraries = com.g1.sketchbook.data.renameLibrarySynced(scope, s, backup, myUid, id, name) } },
            onDeleteLibrary = { id ->
                session?.let { s ->
                    libraries = com.g1.sketchbook.data.removeLibrarySynced(scope, s, backup, myUid, id)
                    activeLibraryIds = s.activeLibraryIds
                }
            },
            onEditLibraryColor = { id, i, c -> session?.let { s -> libraries = com.g1.sketchbook.data.updateLibraryColorSynced(scope, s, backup, myUid, id, i, c) } },
            eyedropArmed = eyedropArmed, onToggleEyedrop = { eyedropArmed = !eyedropArmed },
            lassoActive = lassoActive,
            onToggleLasso = {
                if (!lassoActive) { preLassoErasing = erasing; preLassoFillActive = fillActive }
                lassoActive = !lassoActive
                if (lassoActive) { erasing = false; fillActive = false }
            },
            fillActive = fillActive,
            onToggleFill = { fillActive = !fillActive; if (fillActive) { erasing = false; lassoActive = false } },
            collapsed = toolbarCollapsed, onToggleCollapsed = { toolbarCollapsed = !toolbarCollapsed },
            onDragBar = { d -> toolbarDragPx += d },
            onDragBarEnd = { targetDock ->
                toolbarDock = targetDock
                toolbarDragPx = androidx.compose.ui.geometry.Offset.Zero
            },
            containerRootPos = toolbarContainerRootPos,
            containerWidthPx = toolbarContainerWidthPx,
            containerHeightPx = toolbarContainerHeightPx,
            dock = toolbarDock,
            panelOpen = brushPanelOpen, onPanelOpen = { brushPanelOpen = it },
            trailing = {
                com.g1.sketchbook.brush.ScreenControls(
                    onRotate = { view?.rotate() },
                    locked = locked, onToggleLock = { locked = !locked },
                    onCollapseBar = if (toolbarCollapsed) null else { { brushPanelOpen = false; toolbarCollapsed = true } },
                    onExit = flushAndBack,
                    dock = toolbarDock,
                )
            },
            modifier = barModifier(toolbarDock, toolbarCollapsed, toolbarDragPx),
        )
    }
}

// ---------------- 일기달력 (browse past diaries) ----------------

/** Slide 2 — calendar tab: huge month title, edit/prev/next, and an airy (borderless) month grid.
 *  Tapping a day opens that day; the calendar button opens the full-screen month (slides 3/4). */
@Composable
fun DiaryCalendarScreen(
    onOpenDiary: (String) -> Unit,
    onOpenDay: (String) -> Unit = {},
    onOpenCalendar: (Int, Int) -> Unit,
    previewMarkedDates: Set<String>? = null,
    /** 계정 동기화가 끝날 때마다 바뀐다. 받아 온 일기가 달력에 바로 보이게 다시 읽는다. */
    syncGeneration: Int = 0,
) {
    val ctx = LocalContext.current
    val repo = if (previewMarkedDates == null) remember(ctx) { DiaryRepository(ctx) } else null
    val today = remember(repo) { repo?.today() ?: "2026-08-17" }
    val now = remember { Calendar.getInstance() }
    var year by remember { mutableIntStateOf(if (previewMarkedDates == null) now.get(Calendar.YEAR) else 2026) }
    var month by remember { mutableIntStateOf(if (previewMarkedDates == null) now.get(Calendar.MONTH) else 7) } // 0-based
    var marked by remember(previewMarkedDates) { mutableStateOf(previewMarkedDates ?: emptySet()) }
    LaunchedEffect(year, month, repo, syncGeneration) {
        if (repo != null) marked = withContext(Dispatchers.IO) { datesWithDiary(repo, year, month) }
    }

    com.g1.sketchbook.ui.main.MainTabPage(
        title = "A piece of today",
        actions = {
            IconButton(onClick = { onOpenCalendar(year, month) }) {
                Icon(Icons.Filled.CalendarMonth, "그림으로 한 달 보기", modifier = Modifier.size(Dimens.Calendar.editIcon))
            }
            IconButton(onClick = { onOpenDiary(today) }) {
                Icon(
                    com.g1.sketchbook.brush.IconDrawLine, "오늘 일기 그리기",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(Dimens.Calendar.editIcon),
                )
            }
        },
    ) {
        Box(Modifier.fillMaxWidth()) {
            Text(
                "$year.${(month + 1).toString().padStart(2, '0')}", fontFamily = Cavorting, fontSize = Dimens.Calendar.yearMonthSp,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.align(Alignment.Center),
            )
            // 화살표 크기(너비/높이)는 Dimens.Calendar.arrowIconW/arrowIconH에서 조절.
            // 화살표 획(선) 두께는 크기와 별개로 ChevronArrow 함수 안의 `w * 0.5f`에서 조절.
            Box(Modifier.align(Alignment.CenterStart).size(48.dp)
                .bounceClick { if (month == 0) { month = 11; year-- } else month-- }, contentAlignment = Alignment.Center) {
                ChevronArrow(pointLeft = true, modifier = Modifier.width(Dimens.Calendar.arrowIconW).height(Dimens.Calendar.arrowIconH))
            }
            Box(Modifier.align(Alignment.CenterEnd).size(48.dp)
                .bounceClick { if (month == 11) { month = 0; year++ } else month++ }, contentAlignment = Alignment.Center) {
                ChevronArrow(pointLeft = false, modifier = Modifier.width(Dimens.Calendar.arrowIconW).height(Dimens.Calendar.arrowIconH))
            }
        }
        Text(
            "이번 달 ${marked.size}일 기록", fontFamily = Cavorting, fontSize = Dimens.Calendar.summarySp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
        Spacer(Modifier.height(Dimens.Calendar.titleGap))
        AiryCalendar(year, month, marked, today, onDay = onOpenDay, Modifier.weight(1f).fillMaxWidth())
    }
}

/** A chevron drawn to exactly fill its (non-square) box — Material's ChevronLeft/Right are a square
 *  viewBox, so forcing them into a narrow 10x20dp box just shrinks the whole glyph to fit the 10dp
 *  width (Fit-scaled), reading as "too small". Drawing the two strokes directly avoids that. */
@Composable
private fun ChevronArrow(pointLeft: Boolean, modifier: Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        // 획 두께(선 굵기) — 박스 너비(w)의 50%. 크기(Dimens.Calendar.arrowIconW/H)와는 별개 값이라
        // 두께만 바꾸고 싶으면 이 배율(0.5f)만 조절하면 된다.
        val stroke = Stroke(width = w * 0.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            if (pointLeft) { moveTo(w, 0f); lineTo(0f, h / 2f); lineTo(w, h) }
            else { moveTo(0f, 0f); lineTo(w, h / 2f); lineTo(0f, h) }
        }
        drawPath(path, color, style = stroke)
    }
}

internal val WeekHeaders = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
internal val MonthNames = listOf("January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December")
private val TodayPink = Color(0xFFE3B7B7)
private val DiaryDot = Color(0xFF8FA07E)
private val DiaryDotToday = Color(0xFF4A6741) // 오늘 + 그림 있음 — 오늘 표시(분홍)를 대신하는 짙은 초록

/** "YYYY-MM-DD" 문자열을 deltaDays만큼(음수면 이전) 이동한 날짜 문자열로 변환 — 월/연 경계도 처리. */
private fun shiftDate(date: String, deltaDays: Int): String {
    val parts = date.split("-")
    val cal = Calendar.getInstance().apply {
        set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
        add(Calendar.DAY_OF_MONTH, deltaDays)
    }
    return "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}

private fun monthCells(year: Int, month: Int): List<Int> {
    val cal = Calendar.getInstance().apply { set(year, month, 1) }
    val firstDow = cal.get(Calendar.DAY_OF_WEEK) - 1
    val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    return buildList {
        repeat(firstDow) { add(0) }
        for (d in 1..days) add(d)
        while (size < 42) add(0)   // 6 week rows × 7 columns
    }
}

/** Airy borderless month: today wears a pink disc, days with a diary get a dot below the number. */
@Composable
private fun AiryCalendar(year: Int, month: Int, marked: Set<String>, today: String, onDay: (String) -> Unit,
                         modifier: Modifier = Modifier) {
    val cells = remember(year, month) { monthCells(year, month) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            WeekHeaders.forEach { wd ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(wd, fontFamily = Cavorting, fontSize = Dimens.Calendar.weekdaySp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                week.forEach { day ->
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (day > 0) {
                            val date = "%04d-%02d-%02d".format(year, month + 1, day)
                            val isToday = date == today
                            val hasDiary = date in marked
                            // 화면이 작으면 숫자 아래 따로 그리던 작은 초록 점이 잘려서 안 보이는
                            // 문제가 있었다(2026-08-26) — 대신 "오늘" 표시와 같은 자리·같은 크기의
                            // 원 하나로 통일: 그림 있음=초록, 오늘=분홍, 오늘+그림 있음=짙은 초록.
                            val circleColor = when {
                                isToday && hasDiary -> DiaryDotToday
                                isToday -> TodayPink
                                hasDiary -> DiaryDot
                                else -> null
                            }
                            // 숫자뿐 아니라 칸 전체가 눌린다 — 휴대폰에서도 손가락으로 고르기 쉽게.
                            Box(Modifier.fillMaxSize().bounceClick { onDay(date) }, contentAlignment = Alignment.Center) {
                                circleColor?.let { Box(Modifier.size(Dimens.Calendar.todayDisc).shadow(4.dp, CircleShape).background(it)) }
                                Text("$day", fontFamily = Cavorting, fontSize = Dimens.Calendar.daySp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Slides 3 & 4 — clean, bar-less. 가로일 때만 좌측 썸네일 달력(6×7) + 우측 지금 고른 날짜의
 *  스케치를 항상 같이 보여준다(2026-08-26). 세로는 원래 방향 그대로: 달력만 전체화면으로 보이다가
 *  날짜를 탭하면 그 스케치로 화면이 통째로 바뀌는 1단계 방식(뒤로가기로 달력으로 돌아옴). */
@Composable
fun CleanCalendarScreen(
    year: Int,
    month: Int,
    onBack: () -> Unit,
    /** 오늘 날짜에 아직 일기가 없을 때 상세 화면에 뜨는 "오늘 그리기 시작" 버튼에서 호출 —
     *  DiaryEditorScreen을 열어 바로 스케치모드로 들어간다(2026-08-29). */
    onOpenDiary: (String) -> Unit = {},
    /** 이 날짜의 상세를 처음부터 보여준다(달력에서 날짜를 바로 탭해 들어온 경우). 이때는 뒤로가기가 한 번에 나간다. */
    initialDate: String? = null,
    previewMode: Boolean = false,
    previewBitmap: Bitmap? = null,
) {
    val ctx = LocalContext.current
    val repo = if (previewMode) null else remember(ctx) { DiaryRepository(ctx) }
    val today = remember(repo) { repo?.today() ?: "2026-08-17" }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // 우측/전체 상세에서 좌우 스와이프로 날짜를 넘기면 월 경계를 넘을 수 있어 연/월을 내부 상태로
    // 들고 있는다(파라미터 year/month는 최초 진입 시점의 값일 뿐).
    var curYear by remember { mutableIntStateOf(year) }
    var curMonth by remember { mutableIntStateOf(month) }
    var thumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(curYear, curMonth, repo) {
        if (repo != null) thumbs = withContext(Dispatchers.IO) { buildThumbs(repo, curYear, curMonth) }
    }
    // null = (세로 전용) 달력만 보이는 상태. 가로에선 null이어도 오늘 날짜를 우측에 띄운다.
    var detailDate by remember(initialDate) { mutableStateOf(initialDate) }
    fun navigate(newDate: String) {
        detailDate = newDate
        val parts = newDate.split("-")
        curYear = parts[0].toInt()
        curMonth = parts[1].toInt() - 1
    }

    fun moveMonth(delta: Int) {
        val m = curYear * 12 + curMonth + delta
        curYear = m / 12
        curMonth = m % 12
    }
    val goBack = { if (!landscape && detailDate != null && initialDate == null) detailDate = null else onBack() }

    BackHandler { goBack() }

    // 꾸미기·미리보기 화면은 세로/가로 분기 바깥에 하나만 둔다 — 분기 안에 두면 기기를 돌릴 때 꾸미던 내용이 사라진다.
    var export by remember { mutableStateOf<DiaryExport?>(null) }
    Box(Modifier.fillMaxSize()) {
        if (landscape) {
            Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Column(
                    Modifier.weight(0.42f).fillMaxHeight().systemBarsPadding()
                        .padding(start = Dimens.CleanCalendar.landscapeSidePadding, end = Dimens.CleanCalendar.landscapeSidePadding,
                            top = Dimens.CleanCalendar.landscapeTopPadding, bottom = Dimens.CleanCalendar.landscapeBottomPadding),
                ) {
                    // 가로는 연·월을 한 줄로 붙여서(세로처럼 두 줄로 쌓지 않고) 위쪽에 남는 높이를
                    // 최소화 — 그만큼 아래 썸네일 달력이 커진다(2026-08-29, 재요청).
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        CalendarBackButton(goBack)
                        MonthArrow(pointLeft = true) { moveMonth(-1) }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                            Text(MonthNames[curMonth], fontFamily = Cavorting, fontSize = Dimens.CleanCalendar.landscapeMonthSp, maxLines = 1)
                            Spacer(Modifier.width(6.dp))
                            Text("$curYear", fontFamily = Cavorting, fontSize = Dimens.CleanCalendar.landscapeYearSp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        MonthArrow(pointLeft = false) { moveMonth(1) }
                        CalendarSaveButton({ export = DiaryExport.Poster(curYear, curMonth) })
                    }
                    Spacer(Modifier.height(Dimens.CleanCalendar.titleGap))
                    CleanGrid(curYear, curMonth, thumbs, Modifier.weight(1f).fillMaxWidth()) { navigate(it) }
                }
                // 우측 상세는 남은 폭을 꽉 채운다 — 그림이 그 안을 채우고 날짜는 그 위 워터마크로만 표시.
                CleanDetailBody(repo, detailDate ?: today, Modifier.weight(0.58f).fillMaxHeight(), today = today, onOpenDiary = onOpenDiary, previewBitmap = previewBitmap, onExport = { export = it }) { navigate(it) }
            }
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if (detailDate == null) {
                    Column(Modifier.fillMaxSize().systemBarsPadding()
                        .padding(start = Dimens.CleanCalendar.sidePadding, end = Dimens.CleanCalendar.sidePadding,
                            top = Dimens.CleanCalendar.topPadding, bottom = Dimens.CleanCalendar.bottomPadding)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            // 이전 달 · 연도 · 다음 달 — 월 이름은 글자가 커서 화살표를 옆에 두면 폭이 모자란다.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MonthArrow(pointLeft = true) { moveMonth(-1) }
                                Text("$curYear", fontFamily = Cavorting, fontSize = Dimens.CleanCalendar.yearSp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp))
                                MonthArrow(pointLeft = false) { moveMonth(1) }
                            }
                            Text(MonthNames[curMonth], fontFamily = Cavorting, fontSize = Dimens.CleanCalendar.monthSp, maxLines = 1)
                        }
                        Spacer(Modifier.height(Dimens.CleanCalendar.titleGap))
                        CleanGrid(curYear, curMonth, thumbs, Modifier.weight(1f).fillMaxWidth()) { navigate(it) }
                    }
                    CalendarBackButton(goBack, Modifier.align(Alignment.TopStart).systemBarsPadding().padding(8.dp))
                    CalendarSaveButton({ export = DiaryExport.Poster(curYear, curMonth) }, Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(8.dp))
                } else {
                    // 일자 상세는 전체화면 — 그림이 화면을 꽉 채우고 날짜는 그 위 워터마크로만 표시(별도 헤더 없음).
                    CleanDetailBody(repo, detailDate!!, Modifier.fillMaxSize(), today = today, onOpenDiary = onOpenDiary, previewBitmap = previewBitmap, onBack = goBack, onExport = { export = it }) { navigate(it) }
                }
            }
        }
        val close = { export = null }
        when (val e = export) {
            is DiaryExport.Polaroid -> PolaroidScreen(e.date, e.bitmap, { loadFullDiary(repo, e.date) }, close, previewMode, e.showDate)
            is DiaryExport.Poster -> MonthPosterScreen(e.year, e.month, { posterDay(repo, it) }, close)
            null -> {}
        }
    }
}

/** 달력 위에 띄우는 내보내기 화면. */
private sealed interface DiaryExport {
    class Polaroid(val date: String, val bitmap: Bitmap, val showDate: Boolean) : DiaryExport
    class Poster(val year: Int, val month: Int) : DiaryExport
}

/** 포스터 한 칸에 넣을 그림. 그림만 따로 저장된 날은 그것을, 예전 일기는 종이까지 합쳐진 그림을 쓴다. */
private fun posterDay(repo: DiaryRepository?, date: String): PosterDay? {
    if (repo == null || !repo.hasEntry(date)) return null
    repo.loadContentSampled(date, POSTER_DAY_PX)?.let { return PosterDay(it, inkOnly = true) }
    return repo.loadDisplay(date, POSTER_DAY_PX)?.let { PosterDay(it, inkOnly = false) }
}

private const val POSTER_DAY_PX = 1200

/** 저장용으로 일기를 줄이지 않고 읽는다. 메모리가 모자라면 null — 화면에 띄운 그림을 대신 쓴다. */
private fun loadFullDiary(repo: DiaryRepository?, date: String): Bitmap? =
    runCatching { repo?.loadDisplay(date, maxSide = 4096) }.getOrNull()

@Composable
internal fun MonthArrow(pointLeft: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).bounceClick(onClick = onClick)
            .semantics { contentDescription = if (pointLeft) "이전 달" else "다음 달" },
        contentAlignment = Alignment.Center,
    ) { ChevronArrow(pointLeft, Modifier.width(Dimens.Calendar.arrowIconW).height(Dimens.Calendar.arrowIconH)) }
}

@Composable
internal fun CalendarBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000))) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** 보고 있는 달을 달력 포스터로 저장하는 버튼. */
@Composable
private fun CalendarSaveButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000))) {
        Icon(Icons.Filled.FileDownload, "이 달을 달력 포스터로 저장", tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun CleanGrid(year: Int, month: Int, thumbs: Map<String, ImageBitmap>, modifier: Modifier, onDay: (String) -> Unit) {
    val cells = remember(year, month) { monthCells(year, month) }
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(modifier) {
        // Same header height as slide 4's weekday/day row so the table below matches the sketch frame.
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            WeekHeaders.forEach { wd ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(wd, fontFamily = Cavorting, fontSize = 21.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).fillMaxWidth().padding(4.dp).border(1.dp, MaterialTheme.colorScheme.outline)) {
            cells.chunked(7).forEach { week ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    week.forEach { day ->
                        Box(Modifier.weight(1f).fillMaxHeight().border(0.5.dp, line)) {
                            if (day > 0) {
                                val date = "%04d-%02d-%02d".format(year, month + 1, day)
                                Box(Modifier.fillMaxSize().clickable { onDay(date) }) {
                                    thumbs[date]?.let {
                                        Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    Text("$day", fontFamily = Cavorting, fontSize = 14.sp,
                                        color = if (thumbs[date] != null) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 5.dp, top = 3.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanDetailBody(
    repo: DiaryRepository?, date: String, modifier: Modifier,
    today: String = date, onOpenDiary: (String) -> Unit = {},
    previewBitmap: Bitmap? = null,
    /** 세로 전체화면 상세에서만 — 좌측 상단에 뒤로 버튼을 띄운다. */
    onBack: (() -> Unit)? = null,
    onExport: (DiaryExport) -> Unit = {},
    onNavigate: (String) -> Unit,
) {
    var bmp by remember(date, repo, previewBitmap) { mutableStateOf(previewBitmap) }
    LaunchedEffect(date, repo, previewBitmap) {
        if (previewBitmap == null) {
            bmp = withContext(Dispatchers.IO) { repo?.loadDisplay(date) }
        }
    }
    val displayBitmap = bmp
    val parts = date.split("-")
    val ctx = LocalContext.current
    val savedPhotos = com.g1.sketchbook.ui.LocalSavedPhotos.current
    var showDownloadSheet by remember { mutableStateOf(false) }
    // 저장하는 동안 창을 닫아도 저장은 끝까지 되도록 창이 아니라 여기에 둔다.
    val exporter = rememberExporter { showDownloadSheet = false }
    var showOverlayPlacement by remember(date) { mutableStateOf(false) }
    // 보기 전용 확대/축소 — 그림 자체는 수정하지 않으므로 BrushView의 캔버스가 아니라 표준 Compose
    // 제스처로 충분(1x~5x, 다 축소하면 팬도 원점으로 되돌림).
    var scale by remember(date) { mutableFloatStateOf(1f) }
    var offsetX by remember(date) { mutableFloatStateOf(0f) }
    var offsetY by remember(date) { mutableFloatStateOf(0f) }
    // 좌우 스와이프로 전날/다음날 이동 — 확대 중(scale>1)일 때는 팬으로 쓰이므로 스와이프를 건드리지
    // 않고, 배율이 1일 때만 누적해서 임계값을 넘으면 즉시 날짜를 바꾼다(release까지 기다리지 않음).
    var swipeAccum by remember(date) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 72.dp.toPx() }
    BackHandler(enabled = showOverlayPlacement) { showOverlayPlacement = false }
    val dateLabel = "${parts[0]}.${parts[1]}.${parts[2]}"
    Box(modifier) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (displayBitmap != null) {
                Image(
                    displayBitmap.asImageBitmap(), date, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                        .pointerInput(date) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                if (scale <= 1f) {
                                    offsetX = 0f; offsetY = 0f
                                    swipeAccum += pan.x
                                    if (swipeAccum > swipeThresholdPx) { onNavigate(shiftDate(date, -1)); swipeAccum = 0f }
                                    else if (swipeAccum < -swipeThresholdPx) { onNavigate(shiftDate(date, 1)); swipeAccum = 0f }
                                } else { offsetX += pan.x; offsetY += pan.y }
                            }
                        }
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX; translationY = offsetY },
                )
                // 날짜는 헤더 줄 없이 이미지 위 워터마크로만 — 스케치가 화면을 그대로 꽉 채운다.
                Text(
                    dateLabel, fontFamily = Cavorting, fontSize = 22.sp,
                    color = Color.Black.copy(alpha = 0.75f),
                    style = TextStyle(shadow = Shadow(Color.White.copy(alpha = 0.5f), blurRadius = 8f)),
                    modifier = Modifier.align(Alignment.TopCenter).systemBarsPadding().padding(top = 18.dp),
                )
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 그릴 수 있는 날([canDrawDiary])에만 — 이미 그린 일기를 다시 열어 이어 그릴 수 있게 저장 버튼
                    // 왼쪽에 그리기 버튼을 둔다.
                    if (canDrawDiary(date, today)) {
                        IconButton(
                            onClick = { onOpenDiary(date) },
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000)),
                        ) {
                            Icon(com.g1.sketchbook.brush.IconDrawLine, "일기 다시 그리기", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    IconButton(
                        onClick = { showDownloadSheet = true },
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000)),
                    ) {
                        Icon(Icons.Filled.FileDownload, "다운로드", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                if (showDownloadSheet) {
                    SaveOptionsSheet(
                        bitmap = displayBitmap, date = date,
                        loadContent = { repo?.loadContentSampled(date, 800) },
                        onDismiss = { showDownloadSheet = false },
                        onPlain = {
                            showDownloadSheet = false
                            saveAndAnnounce(ctx, savedPhotos, displayBitmap, "daymory_$date")
                        },
                        onTransparent = {
                            showDownloadSheet = false
                            val content = repo?.loadContent(date)
                            if (content == null) {
                                Toast.makeText(ctx, "기존 일기는 투명 배경 저장을 지원하지 않아요", Toast.LENGTH_SHORT).show()
                            } else {
                                saveAndAnnounce(ctx, savedPhotos, content, "daymory_${date}_transparent")
                                content.recycle()
                            }
                        },
                        saving = exporter.saving,
                        onPolaroid = { showDate ->
                            exporter.save("daymory_${date}_polaroid") {
                                renderPolaroid(loadFullDiary(repo, date) ?: displayBitmap, null, date.takeIf { showDate }, handwriting(ctx))
                            }
                        },
                        onFramed = { style, showDate ->
                            exporter.save("daymory_${date}_frame") {
                                renderFrame(loadFrameImage(ctx, style, 1), style, loadFullDiary(repo, date) ?: displayBitmap, date.takeIf { showDate }, handwriting(ctx))
                            }
                        },
                        onCalendar = {
                            exporter.save("daymory_${date}_calendar") { renderCalendarOverlayDiaryBitmap(ctx, displayBitmap, date, DefaultOverlayPlacement) }
                        },
                        onWriteOnPolaroid = { showDate ->
                            showDownloadSheet = false
                            onExport(DiaryExport.Polaroid(date, displayBitmap, showDate))
                        },
                        onEditCalendar = {
                            showDownloadSheet = false
                            showOverlayPlacement = true
                        },
                    )
                }
            } else {
                Box(
                    Modifier.fillMaxSize().pointerInput(date) {
                        detectHorizontalDragGestures(onDragCancel = { swipeAccum = 0f }) { change, dragAmount ->
                            swipeAccum += dragAmount
                            if (swipeAccum > swipeThresholdPx) { onNavigate(shiftDate(date, -1)); swipeAccum = 0f }
                            else if (swipeAccum < -swipeThresholdPx) { onNavigate(shiftDate(date, 1)); swipeAccum = 0f }
                            change.consume()
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(dateLabel, fontFamily = Cavorting, fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text("이 날의 일기가 없어요", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        // 그릴 수 있는 날에 아직 일기가 없을 때 — 달력에서 여기까지 들어온 김에 바로
                        // 스케치모드로 진입할 수 있게(2026-08-29, 재요청).
                        if (canDrawDiary(date, today)) {
                            Spacer(Modifier.height(16.dp))
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .bounceClick { onOpenDiary(date) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(com.g1.sketchbook.brush.IconDrawLine, "그리기 시작", tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }
        }
        onBack?.let { CalendarBackButton(it, Modifier.align(Alignment.TopStart).systemBarsPadding().padding(8.dp)) }
        if (showOverlayPlacement && displayBitmap != null) {
            CalendarOverlayPlacementScreen(
                bmp = displayBitmap, date = date,
                onCancel = { showOverlayPlacement = false },
                onSave = { placement ->
                    showOverlayPlacement = false
                    val composited = renderCalendarOverlayDiaryBitmap(ctx, displayBitmap, date, placement)
                    saveAndAnnounce(ctx, savedPhotos, composited, "daymory_${date}_calendar")
                },
            )
        }
    }
}

/** 일기와 노트가 같이 쓰는 저장 창 — 하나를 고르고, 액자 모양도 여기서 바로 고른다. 노트는 [date]가 null이라 날짜와 달력이 없다. "저장"은 어느 종류든 보이는 그대로
 *  바로 저장하고, 글씨 쓰기와 달력 꾸미기는 원할 때만 따로 연다(2027-01-01). */
@Composable
internal fun SaveOptionsSheet(
    bitmap: Bitmap, date: String?, loadContent: () -> Bitmap?, saving: Boolean,
    onDismiss: () -> Unit,
    onPlain: () -> Unit,
    onTransparent: () -> Unit,
    onPolaroid: (showDate: Boolean) -> Unit,
    onFramed: (FrameStyle, showDate: Boolean) -> Unit,
    onWriteOnPolaroid: (showDate: Boolean) -> Unit,
    onCalendar: () -> Unit = {},
    onEditCalendar: () -> Unit = {},
    /** 폴라로이드와 액자에 넣을 그림. 종이 모양이 많이 다르면 [bitmap]을 그대로 쓸 수 없다. */
    photo: Bitmap = bitmap,
) {
    val ctx = LocalContext.current
    var style by remember { mutableStateOf(FrameStyle.ANTIQUE) }
    var showDate by remember { mutableStateOf(date != null) }
    suspend fun make(block: () -> Bitmap?) = withContext(Dispatchers.Default) { block() }
    val dateChip: @Composable () -> Unit = { SaveChip("날짜", checked = showDate) { if (!saving) showDate = !showDate } }
    SaveSheet(
        listOfNotNull(
            SaveOption("스케치", IconSaveSketch, { make { previewSized(bitmap) } }, onPlain),
            SaveOption("투명 배경", IconSaveTransparent, { make { loadContent()?.let(::onCheckerboard) } }, onTransparent),
            SaveOption(
                "폴라로이드", IconSavePolaroid,
                { make { previewSized(renderPolaroid(photo, null, date?.takeIf { showDate }, handwriting(ctx))) } },
                onClick = { onPolaroid(showDate) }, key = showDate,
                controls = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SaveChip("글씨 쓰기", icon = Icons.Filled.Edit) { if (!saving) onWriteOnPolaroid(showDate) }
                        if (date != null) dateChip()
                    }
                },
            ),
            SaveOption(
                "액자", IconSaveFrame,
                { make { previewSized(renderFrame(loadFrameImage(ctx, style, 2), style, photo, date?.takeIf { showDate }, handwriting(ctx))) } },
                onClick = { onFramed(style, showDate) }, key = style to showDate,
                corner = dateChip.takeIf { date != null },
                controls = { FrameStrip(photo, style) { if (!saving) style = it } },
            ),
            if (date == null) null else SaveOption(
                "달력", IconSaveCalendar,
                { make { previewSized(renderCalendarOverlayDiaryBitmap(ctx, bitmap, date, DefaultOverlayPlacement)) } },
                onClick = onCalendar,
                controls = { SaveChip("달력 꾸미기", icon = Icons.Filled.Edit) { if (!saving) onEditCalendar() } },
            ),
        ),
        onDismiss, saving,
    )
}

/** 달력 오버레이의 글자 요소(연/월/일) 하나에 대한 스타일 — 색상·글자 크기·폰트를 각각 독립적으로. */
internal data class OverlayElementStyle(val colorArgb: Long, val fontSp: Float, val fontRes: Int)

/** 달력 오버레이 배치에서 조절 가능한 값들 — 위치(0~1 비율)·표 크기(가로/세로 별도)·연/월/일 각각의
 *  스타일·오늘 날짜 강조 원 표시 여부·배경(껐다 켰다 가능, 켜면 색·불투명도 별도 조절). 배치 화면과
 *  최종 저장 렌더(`renderCalendarOverlayDiaryBitmap`)가 이 하나의 값 묶음을 공유. */
internal data class OverlayPlacement(
    val fracX: Float, val fracY: Float,
    val gridWidthFraction: Float, val gridHeightFraction: Float,
    val year: OverlayElementStyle, val month: OverlayElementStyle, val day: OverlayElementStyle,
    val showYear: Boolean,
    val showTodayCircle: Boolean,
    val backgroundEnabled: Boolean, val backgroundColorArgb: Long, val backgroundOpacity: Float,
)

private enum class OverlayFont(val label: String, val family: FontFamily, val fontRes: Int) {
    HANDWRITTEN("손글씨", Cavorting, R.font.cavorting),
    CLEAN("고딕", Pretendard, R.font.pretendard_medium),
    SERIF("세리프", BodoniMTBlack, R.font.bodoni_mt_black),
}

private fun fontFamilyFor(fontRes: Int): FontFamily = when (fontRes) {
    R.font.pretendard_medium -> Pretendard
    R.font.bodoni_mt_black -> BodoniMTBlack
    else -> Cavorting
}

private val DefaultYearStyle = OverlayElementStyle(0xFF1E2D4CL, 13f, R.font.cavorting)
private val DefaultMonthStyle = OverlayElementStyle(0xFF1E2D4CL, 19f, R.font.cavorting)
private val DefaultDayStyle = OverlayElementStyle(0xFF1E2D4CL, 12f, R.font.cavorting)
/** 배치 화면을 처음 열었을 때의 값 — 저장 창 미리보기도 이 모습으로 보여 준다. */
private val DefaultOverlayPlacement = OverlayPlacement(
    fracX = 0.5f, fracY = 0.5f, gridWidthFraction = 0.42f, gridHeightFraction = 0.3f,
    year = DefaultYearStyle, month = DefaultMonthStyle, day = DefaultDayStyle,
    showYear = true, showTodayCircle = true,
    backgroundEnabled = false, backgroundColorArgb = 0xFFFFFFFFL, backgroundOpacity = 0.75f,
)

private enum class OverlayElement(val letter: String) { YEAR("Y"), MONTH("M"), DAY("D") }
private val OverlayAccentColor = Color(0xFF8A8A8A) // 무채색 슬라이더 강조색(브러시 굵기 슬라이더의 빨강 대신)
private val OverlayFontSizeRange = 8f..60f

/** 달력 오버레이 배치 전용 화면 — 스케치를 원본 비율 그대로 크게 보여주고, 그 위에 미니 달력을
 *  올린다. 상호작용:
 *  - 스티커 본체를 바로 드래그 = 위치 이동(별도 이동 버튼 없음).
 *  - 스티커를 길게 누르면 = "달력 설정" 다이얼로그(연/월/일 각각의 색상·글자크기·폰트, 오늘 강조 원
 *    on/off, 배경 on/off + 색·불투명도).
 *  - 오른쪽 가운데/아래 가운데 필(pill) 손잡이 드래그 = 표의 가로/세로 크기를 각각 독립적으로
 *    (글자 크기는 안 바뀜 — "폰트 폭은 고정").
 *  상단 취소(X)/저장(체크) 버튼만(설정 버튼은 없음 — 길게 누르기로 대체). */
@Composable
internal fun CalendarOverlayPlacementScreen(bmp: Bitmap, date: String, onCancel: () -> Unit, onSave: (OverlayPlacement) -> Unit) {
    val parts = date.split("-")
    val year = parts[0].toInt(); val month = parts[1].toInt() - 1; val day = parts[2].toInt()
    var fracX by remember(date) { mutableFloatStateOf(0.5f) }
    var fracY by remember(date) { mutableFloatStateOf(0.5f) }
    var gridWFrac by remember(date) { mutableFloatStateOf(0.42f) }
    var gridHFrac by remember(date) { mutableFloatStateOf(0.3f) }
    var yearStyle by remember(date) { mutableStateOf(DefaultYearStyle) }
    var monthStyle by remember(date) { mutableStateOf(DefaultMonthStyle) }
    var dayStyle by remember(date) { mutableStateOf(DefaultDayStyle) }
    var showYear by remember(date) { mutableStateOf(true) }
    var showTodayCircle by remember(date) { mutableStateOf(true) }
    var backgroundEnabled by remember(date) { mutableStateOf(false) }
    var backgroundColorArgb by remember(date) { mutableStateOf(0xFFFFFFFFL) }
    var backgroundOpacity by remember(date) { mutableFloatStateOf(0.75f) }
    var showSettings by remember { mutableStateOf(false) }
    var stickerSizePx by remember { mutableStateOf(IntSize.Zero) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        BoxWithConstraints(
            Modifier.align(Alignment.Center).fillMaxWidth()
                .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat()),
        ) {
            val boxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
            val boxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
            Image(bmp.asImageBitmap(), date, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            val gridWidth = maxWidth * gridWFrac
            val gridHeight = maxHeight * gridHFrac
            Box(
                Modifier.offset {
                    IntOffset(
                        (fracX * boxWidthPx - stickerSizePx.width / 2).roundToInt(),
                        (fracY * boxHeightPx - stickerSizePx.height / 2).roundToInt(),
                    )
                }.onGloballyPositioned { stickerSizePx = it.size },
            ) {
                Box(
                    Modifier
                        .pointerInput(date) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                fracX = (fracX + drag.x / boxWidthPx).coerceIn(0f, 1f)
                                fracY = (fracY + drag.y / boxHeightPx).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(date) {
                            detectTapGestures(onLongPress = { showSettings = true })
                        },
                ) {
                    MiniCalendarSticker(
                        year, month, day, gridWidth, gridHeight, yearStyle, monthStyle, dayStyle,
                        showYear, showTodayCircle, backgroundEnabled, backgroundColorArgb, backgroundOpacity,
                    )
                }
                OverlayHandle(Modifier.align(Alignment.CenterEnd).offset(16.dp, 0.dp), pillWidth = 5.dp, pillHeight = 23.dp, "가로 크기") { drag ->
                    gridWFrac = (gridWFrac + drag.x / boxWidthPx).coerceIn(0.12f, 0.9f)
                }
                OverlayHandle(Modifier.align(Alignment.BottomCenter).offset(0.dp, 16.dp), pillWidth = 23.dp, pillHeight = 5.dp, "세로 크기") { drag ->
                    gridHFrac = (gridHFrac + drag.y / boxHeightPx).coerceIn(0.1f, 0.9f)
                }
            }
        }
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().systemBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000)),
            ) { Icon(Icons.Filled.Close, "취소", tint = Color.White) }
            IconButton(
                onClick = {
                    onSave(
                        OverlayPlacement(
                            fracX, fracY, gridWFrac, gridHFrac, yearStyle, monthStyle, dayStyle,
                            showYear, showTodayCircle, backgroundEnabled, backgroundColorArgb, backgroundOpacity,
                        ),
                    )
                },
                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000)),
            ) { Icon(Icons.Filled.Check, "저장", tint = Color.White) }
        }
    }

    if (showSettings) {
        CalendarSettingsDialog(
            year, month, day, yearStyle, monthStyle, dayStyle,
            onYearChange = { yearStyle = it }, onMonthChange = { monthStyle = it }, onDayChange = { dayStyle = it },
            showYear = showYear, onShowYearChange = { showYear = it },
            showTodayCircle = showTodayCircle, onShowTodayCircleChange = { showTodayCircle = it },
            backgroundEnabled = backgroundEnabled, onBackgroundEnabledChange = { backgroundEnabled = it },
            backgroundColorArgb = backgroundColorArgb, onBackgroundColorChange = { backgroundColorArgb = it },
            backgroundOpacity = backgroundOpacity, onBackgroundOpacityChange = { backgroundOpacity = it },
            onDismiss = { showSettings = false },
        )
    }
}

/** 크기 조절 손잡이 — 배경 없이 얇은 필(pill) 막대만. 가로 손잡이는 세로로 긴 필, 세로 손잡이는
 *  가로로 긴 필(드래그 방향을 암시). 크기 50%·불투명도 70%로 눈에 덜 띄게. `onDrag`은 화면 px 단위
 *  누적 드래그 벡터를 그대로 받는다(호출부에서 각자 필요한 비율로 변환). */
@Composable
private fun OverlayHandle(
    modifier: Modifier, pillWidth: Dp, pillHeight: Dp, contentDescription: String, onDrag: (Offset) -> Unit,
) {
    Box(
        modifier.size(40.dp)
            .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); onDrag(drag) } },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(pillWidth, pillHeight).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.7f))
                .border(1.dp, Color.Black.copy(alpha = 0.1f), RoundedCornerShape(50)),
        )
    }
}

/** 달력을 길게 눌러 여는 "달력 설정" 다이얼로그 — 화면 가운데에 뜬다. 위에 실시간 미리보기,
 *  연/월/일 중 어느 걸 편집할지는 Y/M/D 글자 버튼으로 고른다(아이콘은 구분이 잘 안 간다는 피드백
 *  으로 문자로 교체). 글자 크기·색상은 버튼으로 나누지 않고 항상 같이 보인다 — 글자 크기는 브러시
 *  굵기와 같은 슬라이더 디자인(무채색), 값은 슬라이더 썸을 탭하면 직접 숫자로 입력 가능. 색상은
 *  기존 브러시 색상휠(`ColorPickerCard`) 재사용. 서체 칩은 각자의 실제 폰트로 렌더링해서 미리 보인다.
 *  아래에 "오늘 날짜 강조 원"·"달력 배경" on/off 스위치, 배경을 켜면 배경 색·불투명도도 추가로
 *  나온다. 내부 구성요소는 전부 가운데 정렬. */
@Composable
private fun CalendarSettingsDialog(
    year: Int, month: Int, day: Int,
    yearStyle: OverlayElementStyle, monthStyle: OverlayElementStyle, dayStyle: OverlayElementStyle,
    onYearChange: (OverlayElementStyle) -> Unit, onMonthChange: (OverlayElementStyle) -> Unit, onDayChange: (OverlayElementStyle) -> Unit,
    showYear: Boolean, onShowYearChange: (Boolean) -> Unit,
    showTodayCircle: Boolean, onShowTodayCircleChange: (Boolean) -> Unit,
    backgroundEnabled: Boolean, onBackgroundEnabledChange: (Boolean) -> Unit,
    backgroundColorArgb: Long, onBackgroundColorChange: (Long) -> Unit,
    backgroundOpacity: Float, onBackgroundOpacityChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedElement by remember { mutableStateOf(OverlayElement.YEAR) }
    val style: OverlayElementStyle
    val onChange: (OverlayElementStyle) -> Unit
    when (selectedElement) {
        OverlayElement.YEAR -> { style = yearStyle; onChange = onYearChange }
        OverlayElement.MONTH -> { style = monthStyle; onChange = onMonthChange }
        OverlayElement.DAY -> { style = dayStyle; onChange = onDayChange }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
                Column(
                    Modifier.width(280.dp).padding(16.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("달력 설정", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    MiniCalendarSticker(
                        year, month, day, 160.dp, 190.dp, yearStyle, monthStyle, dayStyle,
                        showYear, showTodayCircle, backgroundEnabled, backgroundColorArgb, backgroundOpacity,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OverlayElement.entries.forEach { el ->
                            OverlayToggleText(el.letter, selectedElement == el) { selectedElement = el }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    FontSizeEditor(style, selectedElement, onChange)
                    Spacer(Modifier.height(14.dp))
                    ColorPickerCard(style.colorArgb, onColor = { onChange(style.copy(colorArgb = it)) })
                    Spacer(Modifier.height(14.dp))
                    Text("서체", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverlayFont.entries.forEach { f ->
                            val selected = f.fontRes == style.fontRes
                            Surface(
                                onClick = { onChange(style.copy(fontRes = f.fontRes)) }, shape = MaterialTheme.shapes.small,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    f.label, fontFamily = f.family, fontSize = 13.sp,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    OverlayToggleRow("연도 표시", showYear, onShowYearChange)
                    Spacer(Modifier.height(10.dp))
                    OverlayToggleRow("오늘 날짜 강조 원", showTodayCircle, onShowTodayCircleChange)
                    Spacer(Modifier.height(10.dp))
                    OverlayToggleRow("달력 배경", backgroundEnabled, onBackgroundEnabledChange)
                    if (backgroundEnabled) {
                        Spacer(Modifier.height(14.dp))
                        IconSliderRow(
                            Icons.Filled.Opacity, "배경 불투명도", "${(backgroundOpacity * 100).roundToInt()}",
                            backgroundOpacity, 0f..1f, onChange = onBackgroundOpacityChange, accentColor = OverlayAccentColor,
                        )
                        Spacer(Modifier.height(10.dp))
                        ColorPickerCard(backgroundColorArgb, onColor = onBackgroundColorChange)
                    }
                    Spacer(Modifier.height(16.dp))
                    TextButton(onClick = onDismiss) { Text("완료") }
                }
            }
        }
    }
}

@Composable
private fun OverlayToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun OverlayToggleText(letter: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Text(
                letter, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 글자 크기 편집 — 브러시 굵기 슬라이더와 같은 트랙/썸 디자인(무채색). 상시 노출 입력칸은 없고,
 *  슬라이더 썸(동그란 손잡이)을 탭하면 그 자리에서 숫자를 직접 입력하는 모드로 바뀐다(완료 또는
 *  키보드 확인으로 다시 슬라이더로 복귀). `selectedElement`가 바뀔 때만 편집 모드를 초기화한다. */
@Composable
private fun FontSizeEditor(style: OverlayElementStyle, selectedElement: OverlayElement, onChange: (OverlayElementStyle) -> Unit) {
    var editingText by remember(selectedElement) { mutableStateOf(false) }
    var ptText by remember(selectedElement) { mutableStateOf(style.fontSp.roundToInt().toString()) }
    fun commit() {
        ptText.toFloatOrNull()?.let { onChange(style.copy(fontSp = it.coerceIn(OverlayFontSizeRange.start, OverlayFontSizeRange.endInclusive))) }
        editingText = false
    }
    if (editingText) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.FormatSize, "글자 크기", modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(
                value = ptText, onValueChange = { ptText = it },
                modifier = Modifier.width(100.dp).focusRequester(focusRequester),
                singleLine = true, textStyle = TextStyle(fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                suffix = { Text("pt", fontSize = 12.sp) },
            )
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { commit() }) { Icon(Icons.Filled.Check, "확인", modifier = Modifier.size(20.dp)) }
        }
    } else {
        IconSliderRow(
            Icons.Filled.FormatSize, "글자 크기", "${style.fontSp.roundToInt()}", style.fontSp, OverlayFontSizeRange,
            onChange = { v -> onChange(style.copy(fontSp = v)) },
            accentColor = OverlayAccentColor,
            onThumbClick = { ptText = style.fontSp.roundToInt().toString(); editingText = true },
        )
    }
}

/** 미니 달력 스티커 — 연도·월·요일 헤더·6주 그리드, 지금 보고 있는 날짜는 `showTodayCircle`이 켜져
 *  있을 때만 분홍 원으로 강조(다른 날의 기록 여부는 표시 안 함). 전체 크기는 `widthDp`×`heightDp`
 *  고정이고 그 안에서 연/월/요일 줄은 각자 글자 크기만큼만 차지, 날짜 그리드가 나머지를 채운다 —
 *  그래서 표 크기(가로/세로)를 조절해도 글자 크기는 안 바뀐다("폰트 폭은 고정"). `backgroundEnabled`가
 *  켜져 있으면 둥근 사각형 배경(지정한 색·불투명도)을 깔고 내용에 살짝 안쪽 여백을 준다. 배치 화면·
 *  설정 다이얼로그 미리보기 양쪽 모두 이 컴포저블 하나를 그대로 재사용(순수 미리보기 — 자체 탭/드래그
 *  없음). */
@Composable
private fun MiniCalendarSticker(
    year: Int, month: Int, day: Int, widthDp: Dp, heightDp: Dp,
    yearStyle: OverlayElementStyle, monthStyle: OverlayElementStyle, dayStyle: OverlayElementStyle,
    showYear: Boolean, showTodayCircle: Boolean, backgroundEnabled: Boolean, backgroundColorArgb: Long, backgroundOpacity: Float,
) {
    val cells = remember(year, month) { monthCells(year, month) }
    Column(
        Modifier.size(widthDp, heightDp)
            .let {
                if (backgroundEnabled) {
                    it.background(Color(backgroundColorArgb).copy(alpha = backgroundOpacity), RoundedCornerShape(12.dp))
                        .padding(6.dp)
                } else it
            },
    ) {
        if (showYear) {
            Text(
                "$year", fontFamily = fontFamilyFor(yearStyle.fontRes), fontSize = yearStyle.fontSp.sp,
                color = Color(yearStyle.colorArgb), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            MonthNames[month], fontFamily = fontFamilyFor(monthStyle.fontRes), fontSize = monthStyle.fontSp.sp,
            color = Color(monthStyle.colorArgb), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth()) {
            WeekHeaders.forEach { wd ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        wd, fontFamily = fontFamilyFor(dayStyle.fontRes), fontSize = (dayStyle.fontSp * 0.7f).sp,
                        color = Color(dayStyle.colorArgb).copy(alpha = 0.6f),
                    )
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth()) {
            cells.chunked(7).forEach { week ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    week.forEach { d ->
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (d > 0) {
                                if (d == day && showTodayCircle) Box(Modifier.fillMaxSize(0.75f).clip(CircleShape).background(TodayPink))
                                Text("$d", fontFamily = fontFamilyFor(dayStyle.fontRes), fontSize = dayStyle.fontSp.sp, color = Color(dayStyle.colorArgb))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val OverlayLineHeightMultiplier = 1.3f

/** 다운로드 옵션 "달력 오버레이" — 배치 화면에서 고른 `OverlayPlacement`(위치·표 크기·연/월/일 각각의
 *  색상·글자크기·폰트) 그대로 미니 달력을 원본 해상도로 다시 그려 스케치 비트맵 위에 합성한다(배경
 *  없이 텍스트만). 연/월/요일 줄 높이는 Compose 쪽과 마찬가지로 각 줄의 글자 크기(fontSp × 화면
 *  밀도)에서 유도 — 표 크기를 조절해도 글자 크기 자체는 안 바뀐다는 규칙을 저장 결과에도 그대로 반영. */
private fun renderCalendarOverlayDiaryBitmap(ctx: Context, bmp: Bitmap, date: String, placement: OverlayPlacement): Bitmap {
    val parts = date.split("-")
    val year = parts[0].toInt(); val month = parts[1].toInt() - 1; val day = parts[2].toInt()
    val out = bmp.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(out)
    val density = ctx.resources.displayMetrics.density

    fun paint(style: OverlayElementStyle, sizePx: Float, alphaOverride: Int? = null) =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = style.colorArgb.toInt()
            if (alphaOverride != null) alpha = alphaOverride
            typeface = androidx.core.content.res.ResourcesCompat.getFont(ctx, style.fontRes)
            textSize = sizePx
            textAlign = android.graphics.Paint.Align.CENTER
        }

    val gridW = bmp.width * placement.gridWidthFraction
    val stickerH = bmp.height * placement.gridHeightFraction
    val cellW = gridW / 7f

    val yearPx = placement.year.fontSp * density
    val monthPx = placement.month.fontSp * density
    val dayPx = placement.day.fontSp * density
    val weekdayPx = dayPx * 0.7f

    // 연도를 끄면(showYear=false) 그 줄이 차지하던 공간을 그리드 쪽으로 돌려준다 — 아래 미리보기용
    // MiniCalendarSticker도 Column에서 그냥 Text를 안 넣는 방식으로 같은 효과를 낸다.
    val yearRowH = if (placement.showYear) yearPx * OverlayLineHeightMultiplier else 0f
    val monthRowH = monthPx * OverlayLineHeightMultiplier
    val weekdayRowH = weekdayPx * OverlayLineHeightMultiplier
    val gridH = (stickerH - yearRowH - monthRowH - weekdayRowH).coerceAtLeast(cellW)
    val cellH = gridH / 6f

    val left = (placement.fracX * bmp.width - gridW / 2).coerceIn(0f, (bmp.width - gridW).coerceAtLeast(0f))
    val top = (placement.fracY * bmp.height - stickerH / 2).coerceIn(0f, (bmp.height - stickerH).coerceAtLeast(0f))

    if (placement.backgroundEnabled) {
        val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = placement.backgroundColorArgb.toInt()
            alpha = (placement.backgroundOpacity * 255).roundToInt().coerceIn(0, 255)
        }
        val radius = gridW * 0.05f
        canvas.drawRoundRect(android.graphics.RectF(left, top, left + gridW, top + stickerH), radius, radius, bgPaint)
    }

    if (placement.showYear) canvas.drawText("$year", left + gridW / 2, top + yearRowH * 0.75f, paint(placement.year, yearPx))
    canvas.drawText(MonthNames[month], left + gridW / 2, top + yearRowH + monthRowH * 0.75f, paint(placement.month, monthPx))

    val weekdayPaint = paint(placement.day, weekdayPx, alphaOverride = 160)
    val weekdayY = top + yearRowH + monthRowH + weekdayRowH * 0.75f
    WeekHeaders.forEachIndexed { i, wd -> canvas.drawText(wd, left + cellW * i + cellW / 2, weekdayY, weekdayPaint) }

    val dayPaint = paint(placement.day, dayPx)
    val todayPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#E3B7B7")
    }
    val gridTop = top + yearRowH + monthRowH + weekdayRowH
    monthCells(year, month).chunked(7).forEachIndexed { row, week ->
        week.forEachIndexed { col, d ->
            if (d > 0) {
                val cx = left + cellW * col + cellW / 2
                val cy = gridTop + cellH * row + cellH / 2
                if (d == day && placement.showTodayCircle) canvas.drawCircle(cx, cy, minOf(cellW, cellH) * 0.38f, todayPaint)
                canvas.drawText("$d", cx, cy + dayPaint.textSize * 0.35f, dayPaint)
            }
        }
    }
    return out
}

private fun datesWithDiary(repo: DiaryRepository, year: Int, month: Int): Set<String> {
    val cal = Calendar.getInstance().apply { set(year, month, 1) }
    val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val set = HashSet<String>()
    for (d in 1..days) {
        val date = "%04d-%02d-%02d".format(year, month + 1, d)
        if (repo.hasEntry(date)) set.add(date)
    }
    return set
}

private fun buildThumbs(repo: DiaryRepository, year: Int, month: Int): Map<String, ImageBitmap> {
    val cal = Calendar.getInstance().apply { set(year, month, 1) }
    val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val map = HashMap<String, ImageBitmap>()
    for (d in 1..days) {
        val date = "%04d-%02d-%02d".format(year, month + 1, d)
        repo.loadThumb(date)?.let { map[date] = it.asImageBitmap() }
    }
    return map
}
