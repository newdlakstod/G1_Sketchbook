package com.g1.sketchbook.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.LifecycleStartEffect
import com.g1.sketchbook.data.readTurn
import com.g1.sketchbook.data.turnMark
import com.g1.sketchbook.data.upright
import com.g1.sketchbook.brush.BrushControls
import com.g1.sketchbook.brush.BrushType
import com.g1.sketchbook.brush.BrushView
import com.g1.sketchbook.brush.connectGestures
import com.g1.sketchbook.brush.watchPen
import com.g1.sketchbook.brush.IconBigViewLine
import com.g1.sketchbook.brush.IconGridViewLine
import com.g1.sketchbook.brush.IconOverlayLine
import com.g1.sketchbook.brush.IconPeopleLine
import com.g1.sketchbook.brush.IconSwapLine
import com.g1.sketchbook.brush.IconTeacherLine
import com.g1.sketchbook.brush.alignment
import com.g1.sketchbook.sketchbook.MAX_PAGES
import com.g1.sketchbook.sketchbook.SketchbookRepository
import com.g1.sketchbook.sketchbook.bgDrawable
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.excludeSystemGestureEdges
import com.g1.sketchbook.ui.theme.Dimens
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How the (up to 4) canvases are laid out. GRID auto-switches between a simple 2-pane split (2
 *  people) and a 2x2 grid (3-4 people) based on how many are actually in the session — no manual
 *  toggle needed for that part. MAXIMIZE shows one big pane plus a small floating popup, with a
 *  picker for who's in the popup and a switch to swap big<->popup. */
private enum class ViewMode { GRID, MAXIMIZE }

/**
 * A shared sketchbook: same 15-page book as a personal one, shown with a selectable view mode —
 * GRID (auto 2-pane/2x2 split) or MAXIMIZE (one big + a floating popup). My canvas is interactive;
 * everyone else's is a live snapshot. Pages save locally; each stroke pushes a snapshot so others
 * see my current page. Fixed to A4 + watercolor paper. Up to ShareRepository.MAX_SLOTS participants.
 */
@Composable
fun SharedBookScreen(
    bookId: String,
    code: String,
    myUid: String,
    myName: String,
    /** 목록/공유 탭 3열 페이지 썸네일 더블탭 전용 — 이 페이지를 펼친 채로 시작한다(null이면 마지막으로 보던 페이지). */
    startPage: Int? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val sbRepo = remember { SketchbookRepository(context) }
    val share = remember { ShareRepository() }
    val book = remember(bookId) { sbRepo.get(bookId) }
    if (book == null) { LaunchedEffect(Unit) { onBack() }; return }
    val scope = rememberCoroutineScope()
    val backup = remember { com.g1.sketchbook.backup.BackupRepository() }

    // 되돌리기를 연달아 누를 때 옛 그림이 최신 그림보다 늦게 저장·전송되지 않게 한다.
    val snapshotWriter = remember { com.g1.sketchbook.data.LatestWriter() }

    var view by remember { mutableStateOf<BrushView?>(null) }
    // 색상/굵기/투명도는 SessionStore에 저장(개인 스케치북과 동일한 키)해 앱을 다시 켜도, 개인·공유
    // 화면을 오가도 이어서 쓸 수 있게 한다.
    val session = remember { com.g1.sketchbook.data.SessionStore(context) }
    var brush by remember { mutableStateOf(session.lastBrush) }
    LaunchedEffect(brush) { session.lastBrush = brush }
    var color by remember { mutableLongStateOf(session.brushColor) }
    var erasing by remember { mutableStateOf(false) }
    var lassoActive by remember { mutableStateOf(false) }
    var fillActive by remember { mutableStateOf(false) }
    var lassoDeleteAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    // S펜 버튼을 누르고 있는 동안만 지우개로 전환했다가, 떼면 누르기 직전 도구로 되돌린다.
    var preStylusErasing by remember { mutableStateOf(false) }
    var preStylusLasso by remember { mutableStateOf(false) }
    var preStylusFill by remember { mutableStateOf(false) }
    val sizeByBrush = remember { mutableStateMapOf(*BrushType.entries.map { it to session.brushSize(it) }.toTypedArray()) }
    val opacityByBrush = remember { mutableStateMapOf(*BrushType.entries.map { it to session.brushOpacity(it) }.toTypedArray()) }
    var eraserSize by remember { mutableFloatStateOf(session.eraserSize) }
    var eraserOpacity by remember { mutableFloatStateOf(session.eraserOpacity) }
    var eraserBlur by remember { mutableFloatStateOf(session.eraserBlur) }
    val sizeDp = if (erasing) eraserSize else sizeByBrush[brush] ?: 10f
    val opacity = if (erasing) eraserOpacity else opacityByBrush[brush] ?: 100f
    fun setSize(s: Float) { if (erasing) eraserSize = s else sizeByBrush[brush] = s }
    fun setOpacity(o: Float) { if (erasing) eraserOpacity = o else opacityByBrush[brush] = o }
    // 손을 움직이는 내내 설정 파일을 쓰지 않도록, 값이 멈춘 뒤에 한 번만 저장한다.
    LaunchedEffect(brush, erasing, sizeDp, opacity) {
        kotlinx.coroutines.delay(400)
        if (erasing) { session.eraserSize = sizeDp; session.eraserOpacity = opacity }
        else { session.setBrushSize(brush, sizeDp); session.setBrushOpacity(brush, opacity) }
    }
    val hud = remember { com.g1.sketchbook.brush.GestureHud() }
    var libraries by remember { mutableStateOf(session.libraries) }
    var activeLibraryIds by remember { mutableStateOf(session.activeLibraryIds) }
    var eyedropArmed by remember { mutableStateOf(false) }
    var eyedropPreview by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
    val onPageShown = remember { mutableStateOf({}) }
    val onPageLeave = remember { mutableStateOf({}) }
    val deck = remember {
        com.g1.sketchbook.sketchbook.PageDeck(sbRepo, book.id, startPage ?: sbRepo.lastPage(book.id), book.pageCount, scope, { view },
            onLeave = { onPageLeave.value() }, onShown = { onPageShown.value() })
    }
    val page = deck.page
    androidx.lifecycle.compose.LifecycleStartEffect(deck) { deck.retry(); onStopOrDispose { deck.onStop() } }
    LaunchedEffect(page) { sbRepo.setLastPage(book.id, page) }
    val pageCount = book.pageCount   // fixed at MAX_PAGES from creation — no add/remove anymore
    var pagesOpen by remember { mutableStateOf(false) }
    // 공유모드는 항상 전체화면 — 여러 명이 같이 보는 캔버스라 상태/내비게이션 바 자리까지 그림 영역으로 쓴다.
    val fullscreen = true
    var locked by remember { mutableStateOf(false) }
    var toolbarCollapsed by remember { mutableStateOf(false) }
    // 고른 붓·지우개를 한 번 더 누르면 열리는 붓 종류 창. 그리기 시작하면 닫힌다.
    var brushPanelOpen by remember { mutableStateOf(false) }
    var toolbarDock by com.g1.sketchbook.brush.rememberToolbarPlace(session, "share", null)
    var toolbarDragPx by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    // 버튼바 도킹 판정에 쓰는, 버튼바가 떠 있는 BoxWithConstraints(캔버스 영역)의 화면(루트) 좌표 —
    // DragHandle이 손을 뗀 절대 위치를 이 컨테이너 기준 상대 좌표로 바꾸는 데 필요하다.
    var toolbarContainerRootPos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val cw = book.size.pxW(); val ch = book.size.pxH()

    var others by remember { mutableStateOf<List<ShareRepository.Slot>>(emptyList()) }
    // 내가 올려 둔 페이지 그림 — 페이지 순서를 바꿀 때 서버의 그림도 같이 옮기는 데 쓴다.
    var mySnapshots by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var host by remember { mutableStateOf<String?>(null) }
    var teacherMode by remember { mutableStateOf(false) }
    // 선생님모드 투명도는 공유받는 쪽(뷰어)이 자기 화면에서 직접 조절 — host나 서버로 동기화되지
    // 않는 순전히 로컬 취향값이라 SessionStore에 저장하지 않고 화면 안에서만 기억한다.
    var teacherOverlayOpacity by remember { mutableFloatStateOf(50f) }
    val isHost = myUid == host
    var showDownloadSheet by remember { mutableStateOf(false) }
    val savedPhotos = com.g1.sketchbook.ui.LocalSavedPhotos.current
    var inviteOpen by remember { mutableStateOf(false) }
    // 이름을 바꿨거나 이름 저장 전에 만든 세션이면 여기서 맞춰둔다 — 다음에 참여하는 사람이 이 이름을 받는다.
    LaunchedEffect(isHost, code) { if (isHost && book.name != "공유 스케치북") share.setBookName(code, book.name) }
    var mode by remember { mutableStateOf(ViewMode.GRID) }
    // MAXIMIZE mode: null = "나", else a participant's uid. popupUid is just a preference — the
    // effective value (popupDisplay, computed below near the layout code) self-heals if the person
    // it points to has left the session or is now the same as whoever's maximized.
    var maximizedUid by remember { mutableStateOf<String?>(null) }
    var popupUid by remember { mutableStateOf<String?>(null) }
    // host가 게스트 패널을 길게 눌러 호스트를 넘길 대상(확인 다이얼로그 표시용, 2026-08-30 요청).
    var transferHostTarget by remember { mutableStateOf<ShareRepository.Slot?>(null) }

    LaunchedEffect(code) {
        share.observeSession(code).collect { st ->
            others = st.slots.filter { it.uid != myUid }
            mySnapshots = st.slots.firstOrNull { it.uid == myUid }?.snapshots.orEmpty()
            host = st.host
            teacherMode = st.teacherMode
        }
    }

    // 이 화면을 보고 있는 동안만 접속 중으로 표시한다 — 홈으로 나가거나 화면을 꺼도 나간 것으로 본다.
    LifecycleStartEffect(code, myUid) {
        val leave = share.trackPresence(code, myUid)
        onStopOrDispose { leave() }
    }

    // 선생님모드: host가 아닌 참가자가, host와 같은 페이지를 보고 있을 때만 host의 최신 스냅샷을
    // 뷰어가 고른 투명도로 내 캔버스 위에 겹쳐 보여준다. host 본인 화면엔 표시하지 않는다.
    val hostSlot = others.firstOrNull { it.uid == host }
    val teacherOverlayBmp = if (!isHost && teacherMode && hostSlot != null && hostSlot.currentPage == page) {
        participantBitmap(hostSlot, page, upright = false)
    } else null
    LaunchedEffect(view, teacherOverlayBmp, teacherOverlayOpacity) {
        view?.teacherOverlay = teacherOverlayBmp
        view?.teacherOverlayOpacity = teacherOverlayOpacity / 100f
    }

    val sending = remember { java.util.concurrent.atomic.AtomicInteger() }
    fun sendMine() {
        val b = view?.exportBitmap() ?: return
        val turn = view?.drawnTurn
        val pg = deck.page
        val ticket = snapshotWriter.ticket("$pg")
        sending.incrementAndGet()
        scope.launch(Dispatchers.Default + kotlinx.coroutines.NonCancellable) {
            try { snapshotWriter.write("$pg", ticket) { share.pushSnapshot(code, myUid, pg, encodeSnapshot(b, turn)) } } finally { sending.decrementAndGet() }
        }
    }
    // 선마다 보내면 그림 사본이 쌓이므로 손이 잠깐 쉴 때 한 번에 보낸다.
    val currentSend = androidx.compose.runtime.rememberUpdatedState(::sendMine)
    val sender = remember { com.g1.sketchbook.data.Coalescer(scope, 250, 1500, { sending.get() > 0 || view?.drawing == true }) { if (view?.pageLoading == false) currentSend.value() } }
    fun pushMine() = sender.request()
    SideEffect { onPageShown.value = { pushMine() }; onPageLeave.value = { if (sender.pending) { sender.cancel(); sendMine() } } }

    // 선생님모드가 켜져 있는 동안엔 host가 페이지를 넘기면 참가자도 자동으로 같은 페이지를 따라간다 —
    // 안 그러면 host가 이미 다른 페이지에서 그리고 있는 도중 참가자가 들어오거나(항상 0페이지부터
    // 시작) 참가자가 다른 페이지를 보고 있던 채로 host가 페이지를 넘기면, 위 teacherOverlayBmp의
    // "같은 페이지일 때만" 조건이 계속 false로 남아 오버레이가 아예 반영 안 되는 것처럼 보였다
    // (2026-08-29).
    LaunchedEffect(teacherMode, hostSlot?.currentPage) {
        val hp = hostSlot?.currentPage
        if (!isHost && teacherMode && hp != null) deck.go(hp)
    }

    // Share my current page as soon as the canvas is ready.
    LaunchedEffect(view) { if (view != null) pushMine() }
    // Apply brush settings via an effect rather than AndroidView.update: the pane is wrapped in
    // movableContent, and after it's moved (rotation / view-mode change) update() stops re-observing
    // state — so selections would silently stop applying. This effect always re-syncs.
    LaunchedEffect(view, brush, color, sizeDp, opacity, erasing, lassoActive, fillActive, eyedropArmed, locked, page) {
        val v = view ?: return@LaunchedEffect
        v.onTouchDown = { brushPanelOpen = false; pagesOpen = false }
        v.brush = brush; v.color = color.toInt(); v.strokeSize = sizeDp; v.opacity = opacity / 100f
        v.erasing = erasing; v.locked = locked; v.eraserBlur = eraserBlur
        v.lassoMode = lassoActive; v.fillMode = fillActive
        v.onLassoSelectionChanged = { has, x, y -> lassoDeleteAt = if (has) androidx.compose.ui.geometry.Offset(x, y) else null }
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
        v.onEyedrop = { c ->
            val col = c.toLong() and 0xFFFFFFFFL
            color = col; session.brushColor = col; erasing = false; eyedropArmed = false; eyedropPreview = null
        }
        v.onEyedropCancel = { eyedropArmed = false; eyedropPreview = null }
        v.connectGestures(hud, session::gesture, brush, erasing, color, sizeDp, opacity, { setSize(it) }, { setOpacity(it) },
                        { color = it; erasing = false; session.brushColor = it }) { action ->
            when (action) {
                com.g1.sketchbook.brush.GestureAction.EYEDROP -> eyedropArmed = true
                com.g1.sketchbook.brush.GestureAction.ERASER -> { erasing = !erasing; if (erasing) { lassoActive = false; fillActive = false } }
                com.g1.sketchbook.brush.GestureAction.TOGGLE_TOOLBARS -> toolbarCollapsed = !toolbarCollapsed
                com.g1.sketchbook.brush.GestureAction.PAGE_NEXT -> deck.turn(1)
                com.g1.sketchbook.brush.GestureAction.PAGE_PREV -> deck.turn(-1)
                else -> {}
            }
        }
        v.onStrokeEnd = { deck.keep(); pushMine() }   // 내 파일에는 필기만, 상대에게는 종이까지
    }
    com.g1.sketchbook.ui.ImmersiveModeEffect(hidden = fullscreen)
    // 저장을 기다리는 동안 또 눌러도 한 번만 나간다.
    val leaving = remember { java.util.concurrent.atomic.AtomicBoolean() }
    var askLeave by remember { mutableStateOf(false) }
    val exit: () -> Unit = {
        if (!leaving.getAndSet(true)) {
            view?.drawEnabled = false
            scope.launch {
                sender.now()
                if (deck.finish()) onBack() else { leaving.set(false); view?.drawEnabled = true; askLeave = true }
            }
        }
    }
    com.g1.sketchbook.sketchbook.SaveFailed(deck, askLeave, onStay = { askLeave = false; deck.retry() }, onLeave = { askLeave = false; onBack() })
    BackHandler { exit() }

    // 뒤로가기 버튼·상단 헤더 바를 없애고 캔버스에 화면을 최대한 내줬다(2026-08-20) — 나가기는
    // 시스템 뒤로가기(BackHandler, 위에서 처리)로만. 스케치북 이름은 화면 맨 위에 참가자 캔버스
    // 위로 겹쳐서 떠 있는 작은 라벨 하나로 대신한다.
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .let { if (fullscreen) it else it.systemBarsPadding() }
            // 버튼바를 좌/우 가장자리로 끌어 도킹하려는 드래그가 시스템 뒤로가기 스와이프에 터치를
            // 뺏길 수 있었다(2026-08-29).
            .excludeSystemGestureEdges(),
    ) {
        // 가용 영역 전부를 스케치북으로 — 바깥 여백 없음, 칸 사이 구분도 간격이 아니라 PaneFrame
        // 자체 테두리 선 하나로만(2026-08-20).
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { toolbarContainerRootPos = it.positionInRoot() }) {
            val toolbarContainerWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
            val toolbarContainerHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
            val landscape = maxWidth > maxHeight
            // 화면 맨 위에 닿는 칸에서 버튼바에 가려지지 않는 첫 자리.
            val barBottom = belowBar(toolbarDock)
            // 두 번째 값은 버튼바가 가리는 높이(화면 맨 위에 닿는 자리에 놓일 때만 0보다 크다), 세 번째는
            // 이름표를 작은 창 옆으로 비킬 거리.
            val mine = remember {
                movableContentOf<Modifier, Dp, Dp> { m, covered, nameStart ->
                    val coveredPx = with(LocalDensity.current) { covered.toPx() }
                    LaunchedEffect(view, coveredPx) { view?.topInset = coveredPx }
                    PaneFrame(m, "나 · $myName", accent = true, isHost = host == myUid, nameTop = covered, nameStart = nameStart) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize().watchPen { view },
                            factory = { ctx ->
                                BrushView(ctx).also { v ->
                                    v.paper = BitmapFactory.decodeResource(ctx.resources, bgDrawable(book.bgKey))
                                    v.initCanvas(cw, ch)
                                    v.loadContent(sbRepo.loadPage(book.id, deck.page), sbRepo.pageTurn(book.id, deck.page))
                                    view = v
                                }
                            },
                            update = { /* brush state is applied via LaunchedEffect (movableContent-safe) */ },
                        )
                        com.g1.sketchbook.ui.PageTurnNotice(deck.turns, page, pageCount)
                        eyedropPreview?.let { (c, x, y) -> com.g1.sketchbook.brush.EyedropFloatingPreview(c, x, y) }
                        lassoDeleteAt?.let { p -> com.g1.sketchbook.brush.LassoDeleteButton(p.x, p.y, onDelete = { view?.deleteLassoSelection() }) }
                    }
                }
            }

            when (mode) {
                ViewMode.GRID -> when {
                    // 2인 이하: 반반 분할(세로면 상대=위/나=아래 — 시안 "2인 모드"와 동일).
                    others.size <= 1 -> {
                        val other = others.getOrNull(0)
                        if (landscape) {
                            Row(Modifier.fillMaxSize()) {
                                OtherPane(other, code, Modifier.weight(1f).fillMaxSize(), isHost, host, book.name, barBottom) { transferHostTarget = it }
                                mine(Modifier.weight(1f).fillMaxSize(), barBottom, 0.dp)
                            }
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                OtherPane(other, code, Modifier.weight(1f).fillMaxWidth(), isHost, host, book.name, barBottom) { transferHostTarget = it }
                                mine(Modifier.weight(1f).fillMaxWidth(), 0.dp, 0.dp)
                            }
                        }
                    }
                    // 3~4인: 2x2 그리드 — 나는 항상 우하단 고정, 나머지는 좌상→우상→좌하
                    // 순서(3인이면 좌하단은 초대 칸).
                    else -> {
                        val cellSlots = (others.take(3) + listOf(null, null, null)).take(3)
                        val invite = { inviteOpen = true }
                        Column(Modifier.fillMaxSize()) {
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                GridCell(cellSlots[0], code, Modifier.weight(1f).fillMaxHeight(), isHost, host, barBottom, invite) { transferHostTarget = it }
                                GridCell(cellSlots[1], code, Modifier.weight(1f).fillMaxHeight(), isHost, host, barBottom, invite) { transferHostTarget = it }
                            }
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                GridCell(cellSlots[2], code, Modifier.weight(1f).fillMaxHeight(), isHost, host, 0.dp, invite) { transferHostTarget = it }
                                mine(Modifier.weight(1f).fillMaxHeight(), 0.dp, 0.dp)
                            }
                        }
                    }
                }
                ViewMode.MAXIMIZE -> {
                    // bigUid/popupUid are just preferences — recomputed each render so a participant
                    // leaving (or the picker landing on the currently-maximized person) self-heals
                    // instead of leaving stale state around.
                    val bigUid = maximizedUid.takeIf { it == null || others.any { o -> o.uid == it } }
                    val popupCandidates = buildList {
                        if (bigUid != null) add(null)
                        addAll(others.filter { it.uid != bigUid }.map { it.uid })
                    }
                    val popupDisplay = popupUid.takeIf { it in popupCandidates } ?: popupCandidates.firstOrNull()
                    var pickerOpen by remember { mutableStateOf(false) }
                    // 버튼바를 왼쪽에 붙였으면 작은 창은 오른쪽에 둔다.
                    val popupOnRight = toolbarDock == com.g1.sketchbook.brush.ToolbarDock.LEFT
                    // 작은 창이 왼쪽 위에 있으면 큰 화면의 이름표가 그 뒤로 숨으므로 창 옆으로 비킨다.
                    val bigNameStart = if (popupCandidates.isEmpty() || popupOnRight) 0.dp else PopupWidth + 12.dp
                    Box(Modifier.fillMaxSize()) {
                        if (bigUid == null) mine(Modifier.fillMaxSize(), barBottom, bigNameStart)
                        else OtherPane(others.first { it.uid == bigUid }, code, Modifier.fillMaxSize(), isHost, host, nameTop = barBottom, nameStart = bigNameStart) { transferHostTarget = it }

                        // popupCandidates is only empty when bigUid==null AND there's nobody else —
                        // in that case there's nothing left to show in the popup (calling mine() again
                        // here would violate movableContentOf's one-placement-per-composition rule).
                        if (popupCandidates.isNotEmpty()) {
                            Column(
                                Modifier.align(if (popupOnRight) Alignment.TopEnd else Alignment.TopStart)
                                    .padding(top = barBottom, start = 8.dp, end = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    Modifier.size(width = PopupWidth, height = 170.dp)
                                        .shadow(8.dp, RectangleShape)
                                        .background(MaterialTheme.colorScheme.background, RectangleShape),
                                ) {
                                    if (popupDisplay == null) mine(Modifier.fillMaxSize(), 0.dp, 0.dp)
                                    else OtherPane(others.first { it.uid == popupDisplay }, code, Modifier.fillMaxSize(), isHost, host) { transferHostTarget = it }
                                }
                                PopupButtons(
                                    onPick = { pickerOpen = true },
                                    // 시안의 "내 화면 최대화"/"참가자 최대화" 두 상태 — 큰 화면과 작은 창을 맞바꾼다.
                                    onSwap = { maximizedUid = popupDisplay; popupUid = bigUid },
                                ) {
                                    DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
                                        popupCandidates.forEach { uid ->
                                            DropdownMenuItem(
                                                text = { Text(if (uid == null) "나" else others.first { it.uid == uid }.name) },
                                                onClick = { popupUid = uid; pickerOpen = false },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            BookNameLabel(book.name, Modifier.align(Alignment.TopCenter).padding(top = barBottom))

            // 버튼바 둘 다: 캔버스 분할 영역 위에 떠 있는 오버레이라 패널 레이아웃은 그대로다. 손잡이를
            // 길게 눌러 드래그하면 자유 2D로 움직이다가 놓은 위치에서 가장 가까운 가장자리로 옮겨
            // 붙는다(최소화 상태여도 동일).
            fun barModifier(dock: com.g1.sketchbook.brush.ToolbarDock, collapsed: Boolean, dragPx: androidx.compose.ui.geometry.Offset) = Modifier
                .align(dock.alignment())
                .let {
                    val horizontal = dock == com.g1.sketchbook.brush.ToolbarDock.TOP || dock == com.g1.sketchbook.brush.ToolbarDock.BOTTOM
                    if (!collapsed && horizontal) it.fillMaxWidth() else it
                }
                .offset { IntOffset(dragPx.x.roundToInt(), dragPx.y.roundToInt()) }
            com.g1.sketchbook.brush.GestureOverlay(hud, brush, androidx.compose.ui.graphics.Color(color), erasing, sizeDp, opacity, { s -> view?.onScreen(s) ?: s },
                top = belowBar(toolbarDock, fullscreen), leftBar = toolbarDock == com.g1.sketchbook.brush.ToolbarDock.LEFT, onEraser = { erasing = true; lassoActive = false; fillActive = false }) {
                brush = it; erasing = false; lassoActive = false; fillActive = false
            }
            BrushControls(
                brush, color, sizeDp, opacity, erasing,
                onBrush = { brush = it; erasing = false; lassoActive = false; fillActive = false },
                onColor = { color = it; erasing = false; session.brushColor = it },
                onSize = { setSize(it) },
                onOpacity = { setOpacity(it) },
                onToggleErase = { erasing = !erasing; if (erasing) { lassoActive = false; fillActive = false } },
                eraserBlur = eraserBlur, onEraserBlur = { eraserBlur = it; session.eraserBlur = it },
                onUndo = { view?.undo() }, onRedo = { view?.redo() },
                onClear = { view?.clearCanvas(); deck.keep(); pushMine() },
                libraries = libraries,
                activeLibraryIds = activeLibraryIds,
                onToggleActiveLibrary = { id ->
                    val next = com.g1.sketchbook.data.toggleActiveLibrary(session.activeLibraryIds, id)
                    activeLibraryIds = next; session.activeLibraryIds = next
                },
                onCreateLibrary = { name -> libraries = com.g1.sketchbook.data.createLibrarySynced(scope, session, backup, myUid, name) },
                onRenameLibrary = { id, name -> libraries = com.g1.sketchbook.data.renameLibrarySynced(scope, session, backup, myUid, id, name) },
                onDeleteLibrary = { id ->
                    libraries = com.g1.sketchbook.data.removeLibrarySynced(scope, session, backup, myUid, id)
                    activeLibraryIds = session.activeLibraryIds
                },
                onEditLibraryColor = { id, i, c -> libraries = com.g1.sketchbook.data.updateLibraryColorSynced(scope, session, backup, myUid, id, i, c) },
                eyedropArmed = eyedropArmed, onToggleEyedrop = { eyedropArmed = !eyedropArmed },
                lassoActive = lassoActive,
                onToggleLasso = { lassoActive = !lassoActive; if (lassoActive) { erasing = false; fillActive = false } },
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
                    if (isHost) {
                        TeacherModeButton(teacherMode) { share.setTeacherMode(code, !teacherMode) }
                    } else if (teacherMode) {
                        TeacherOpacityButton(teacherOverlayOpacity) { teacherOverlayOpacity = it }
                    }
                    ModeToggleButton(mode == ViewMode.GRID) { mode = if (mode == ViewMode.GRID) ViewMode.MAXIMIZE else ViewMode.GRID }
                    com.g1.sketchbook.brush.ScreenControls(
                        onOpenPages = { scope.launch { deck.settle(); pagesOpen = true } },
                        onRotate = { view?.rotate() },
                        locked = locked, onToggleLock = { locked = !locked },
                        onDownload = { showDownloadSheet = true },
                        onInvite = { inviteOpen = true },
                        onCollapseBar = if (toolbarCollapsed) null else { { brushPanelOpen = false; toolbarCollapsed = true } },
                        onExit = exit,
                        dock = toolbarDock,
                    )
                },
                modifier = barModifier(toolbarDock, toolbarCollapsed, toolbarDragPx),
            )
            com.g1.sketchbook.sketchbook.PageStrip(
                pagesOpen, page, pageCount, thumb = { sbRepo.loadPageThumb(book.id, it) }, stamp = { sbRepo.pageUpdatedAt(book.id, it) },
                onSelect = { deck.go(it) },
                onReorder = onReorder@{ order ->
                    if (!deck.reorder(order) { sbRepo.applyPageOrder(book.id, order) }) return@onReorder false
                    // 상대에게 보이는 순서도 같이 옮긴다. 옛 번호로 전송을 기다리던 그림은 무효로 하고, 지금
                    // 페이지는 아래 pushMine이 최신 그림으로 다시 올린다.
                    order.indices.forEach { snapshotWriter.ticket("$it") }
                    // 아직 서버의 내 그림을 못 받았으면 옮기지 않는다 — 빈 목록으로 쓰면 올려 둔 그림이 지워진다.
                    if (mySnapshots.isNotEmpty()) {
                        val moved = movedPages(mySnapshots, order)
                        mySnapshots = moved
                        snapshotWriter.write("order", snapshotWriter.ticket("order")) { share.reorderSnapshots(code, myUid, moved, pageCount, deck.page) }
                    }
                    pushMine()
                    true
                },
                onDismiss = { pagesOpen = false },
                modifier = Modifier.align(Alignment.BottomCenter),
                lift = if (toolbarDock == com.g1.sketchbook.brush.ToolbarDock.BOTTOM) com.g1.sketchbook.brush.TopBarSpace else 0.dp,
            )
        }
    }
    if (inviteOpen) InviteDialog(book.name, code, onDismiss = { inviteOpen = false })
    if (showDownloadSheet) {
        com.g1.sketchbook.sketchbook.SketchbookDownloadSheet(
            "sketchbook_${book.id}_p${page}", loadPlain = { view?.uprightBitmap() }, loadTransparent = { view?.uprightContent() },
            onDismiss = { showDownloadSheet = false },
        )
    }
    // 게스트 패널 길게눌러 호스트 넘기기 — 내 권한을 잃는 중요한 결정이라 확인 다이얼로그를 거친다
    // (2026-08-30 요청). transferHostTarget이 세션에서 이미 나갔다면(관측 갱신으로 others에서
    // 사라짐) 확인 문구가 낡은 이름을 보여줄 수 있으니, 뜨는 동안 최신 슬롯으로 다시 맞춘다.
    transferHostTarget?.let { staleTarget ->
        val target = others.firstOrNull { it.uid == staleTarget.uid }
        if (target == null) {
            transferHostTarget = null
        } else {
            AlertDialog(
                onDismissRequest = { transferHostTarget = null },
                title = { Text("호스트 넘기기") },
                text = { Text("${target.name} 님에게 호스트를 넘길까요? 넘긴 뒤엔 참가자로 바뀌어요.") },
                confirmButton = {
                    TextButton(onClick = {
                        share.transferHost(code, myUid, target.uid)
                        transferHostTarget = null
                    }) { Text("넘기기") }
                },
                dismissButton = { TextButton(onClick = { transferHostTarget = null }) { Text("취소") } },
            )
        }
    }
}

/** 크게 볼 때 작은 창의 너비. */
internal val PopupWidth = 130.dp

/** 캔버스 위에 띄우는 것들이 버튼바와 카메라 구멍에 가려지지 않는 첫 자리. 프리뷰도 같이 쓴다. */
@Composable
internal fun belowBar(dock: com.g1.sketchbook.brush.ToolbarDock, fullscreen: Boolean = true): Dp {
    val density = LocalDensity.current
    val cutout = if (fullscreen) WindowInsets.displayCutout.getTop(density) else 0
    val bar = com.g1.sketchbook.brush.topBarInsetPx(dock, fullscreen)
    return with(density) { maxOf(bar, cutout + 4.dp.toPx()).toDp() }
}

/** 스케치북 이름 — 들어왔을 때 잠깐 보여 주고 사라진다. 계속 떠 있으면 그림을 가린다. */
@Composable
internal fun BookNameLabel(name: String, modifier: Modifier) {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(2500); visible = false }
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        Text(
            name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.background(Color(0x99000000), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp).widthIn(max = 160.dp),
        )
    }
}

/** 작은 창 바로 아래 버튼 두 개 — 창에 띄울 사람 고르기, 큰 화면과 맞바꾸기. [menu]는 사람 고르기에서 펼쳐진다. */
@Composable
internal fun PopupButtons(onPick: () -> Unit, onSwap: () -> Unit, menu: @Composable () -> Unit = {}) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
        Row {
            Box {
                IconButton(onClick = onPick) { Icon(IconPeopleLine, "팝업에 표시할 참가자 선택") }
                menu()
            }
            IconButton(onClick = onSwap) { Icon(IconSwapLine, "큰 화면과 작은 창 바꾸기") }
        }
    }
}

/** 분할/최대화 아이콘 토글 — 화면버튼(ScreenControls)의 닫힌 상태 트리거와 같은 반투명 원형 버튼
 *  스타일로 그 왼쪽에 나란히 둔다(2026-08-20, 예전엔 "분할"/"최대화" 텍스트 세그먼트가 헤더 바에
 *  따로 있었음). 아이콘은 지금 모드가 아니라 탭하면 "바뀔 모드"를 보여준다 — 그래야 눌렀을 때
 *  뭐가 될지 미리 알 수 있다(2026-08-20, 처음엔 반대로 지금 모드를 보여주고 있었음).
 *  반투명은 Modifier.alpha()(레이어 변환)가 아니라 Surface color 자체에 알파를 줘서 낸다 —
 *  alpha()로 감싸면 그 레이어 크기에 맞춰 그림자까지 잘려버리는 문제가 있었다. */
@Composable
internal fun ModeToggleButton(gridMode: Boolean, onToggle: () -> Unit) {
    Box(Modifier.size(30.dp).bounceClick(onClick = onToggle), contentAlignment = Alignment.Center) {
        Icon(
            if (gridMode) IconBigViewLine else IconGridViewLine,
            if (gridMode) "최대화 보기로 전환" else "분할 보기로 전환",
        )
    }
}

/** "선생님모드" 토글 — host에게만 보인다. 켜면 다른 참가자들 캔버스에 내(host) 현재 페이지가
 *  가이드로 겹쳐 뜬다(투명도는 각자 TeacherOpacityButton으로 직접 조절). 아이콘은 그대로 두고, 켜져 있을 때만
 *  강조색과 뒤에 깔린 동그라미로 알려준다(켜짐에 X 그림이 나와 꺼진 것처럼 보였음, 2026-12-31). */
@Composable
private fun TeacherModeButton(active: Boolean, onToggle: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(30.dp).bounceClick(onClick = onToggle)
            // 동그라미는 버튼 자리(30dp)보다 조금 크게 그린다 — 옆 버튼 위치는 그대로.
            .drawBehind { if (active) drawCircle(primary.copy(alpha = 0.16f), radius = 18.dp.toPx()) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            IconTeacherLine, "선생님모드 " + (if (active) "끄기" else "켜기"),
            tint = if (active) primary else LocalContentColor.current,
        )
    }
}

/** 공유받는 쪽(뷰어)이 선생님모드 오버레이 투명도를 직접 조절 — host가 아닌 참가자에게만, teacherMode가
 *  켜져 있을 때만 보인다. 탭하면 슬라이더 팝업이 뜬다. */
@Composable
private fun TeacherOpacityButton(opacity: Float, onOpacity: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val density3 = LocalDensity.current
    Box {
        Box(Modifier.size(30.dp).bounceClick(onClick = { open = !open }), contentAlignment = Alignment.Center) {
            Icon(IconOverlayLine, "선생님모드 투명도 조절")
        }
        if (open) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, with(density3) { 48.dp.roundToPx() }),
                onDismissRequest = { open = false },
            ) {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
                    Box(Modifier.width(248.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
                        com.g1.sketchbook.brush.IconSliderRow(IconOverlayLine, "투명도", "${opacity.toInt()}", opacity, 0f..100f, onOpacity)
                    }
                }
            }
        }
    }
}

/** 참가자 캔버스 프레임(시안 그대로 — 라운드 코너 없음, 활성(나) 칸은 살짝 강조 테두리). 이름표는
 *  더 이상 캔버스 위 별도 줄이 아니라 캔버스 좌측 상단에 겹쳐 뜨는 작은 배지 — 화면 공간을 최대한
 *  캔버스에 내주기 위해(2026-08-20). Slot에는 동기화된 이모지가 없어 모두 같은 사람 아이콘을 쓴다. */
@Composable
internal fun PaneFrame(
    modifier: Modifier, title: String, accent: Boolean,
    /** 호스트면 이름 옆에 "호스트"를 붙인다. */
    isHost: Boolean = false,
    /** 이름표를 버튼바·작은 창에 가려지지 않게 비켜 놓을 거리. */
    nameTop: Dp = 0.dp, nameStart: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .background(MaterialTheme.colorScheme.surface, RectangleShape)
            .border(
                width = if (accent) 2.dp else 1.dp,
                color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RectangleShape,
            )
            .clipToBounds(),
    ) {
        content()
        Row(
            Modifier.align(Alignment.TopStart).padding(start = nameStart, top = nameTop).padding(4.dp)
                .background(Color(0x99000000), RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(12.dp).clip(CircleShape).background(Color(0x33FFFFFF)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(8.dp)) }
            Spacer(Modifier.width(3.dp))
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
            if (isHost) {
                Spacer(Modifier.width(4.dp))
                Text(
                    "호스트", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                )
            }
        }
    }
}

/** Decodes one participant's snapshot for a specific [page] — re-decodes only when that page's
 *  data actually changes. Others' panes are plain images (no BrushView), so unlike `mine` they
 *  don't need movableContentOf: moving between grid/maximize layouts is cheap to just re-render. */
@Composable
private fun participantBitmap(slot: ShareRepository.Slot?, page: Int, upright: Boolean = true): Bitmap? {
    var bmp by remember(slot?.uid, page) { mutableStateOf<Bitmap?>(null) }
    val b64 = slot?.snapshots?.get(page)
    LaunchedEffect(b64) {
        bmp = if (b64 == null) null else withContext(Dispatchers.Default) { decodeSnapshot(b64, upright) }
    }
    return bmp
}

/** One other participant's pane — a snapshot of whichever page is being viewed, or a waiting/
 *  blank-canvas message. [slot] null means "nobody's joined yet" (only meaningful in the 2-pane
 *  branch — [GridCell] renders a plain empty box instead once there's already at least one other
 *  participant). Defaults to their "live" page ([ShareRepository.Slot.currentPage]) — tapping the
 *  page badge lets me pin a look at any of their [MAX_PAGES] pages via [PartnerPagePicker].
 *  [isHost]일 때만 이 패널을 길게 눌러 [onTransferHost]로 호스트 권한을 넘길 수 있다(2026-08-30
 *  요청) — 빈 슬롯([slot]이 null)은 넘길 대상이 없으니 길게눌러도 아무 일 없다. */
@Composable
private fun OtherPane(slot: ShareRepository.Slot?, code: String, modifier: Modifier, isHost: Boolean, hostUid: String?, bookName: String = "",
                      nameTop: Dp = 0.dp, nameStart: Dp = 0.dp, onTransferHost: (ShareRepository.Slot) -> Unit = {}) {
    var viewedPage by remember(slot?.uid) { mutableStateOf<Int?>(null) }
    var pagePickerOpen by remember { mutableStateOf(false) }
    val effectivePage = viewedPage ?: slot?.currentPage ?: 0
    val bmp = participantBitmap(slot, effectivePage)
    val paneModifier = if (isHost && slot != null) modifier.bounceClick(onLongClick = { onTransferHost(slot) }) {} else modifier
    PaneFrame(paneModifier, slot?.name ?: "상대", accent = false, isHost = slot != null && slot.uid == hostUid, nameTop = nameTop, nameStart = nameStart) {
        if (bmp != null) {
            Image(bmp.asImageBitmap(), "${slot?.name ?: "상대"} 그림", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (slot == null) {
                    val context = LocalContext.current
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("아직 아무도 없어요", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(code, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.bounceClick { copyInviteCode(context, code) }.padding(8.dp))
                        Text("코드를 누르면 복사돼요", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { sendInvite(context, bookName, code) }) { Text("초대 보내기", fontWeight = FontWeight.Bold) }
                    }
                } else Text(
                    when {
                        viewedPage != null -> "이 페이지는 아직 안 그렸어요"
                        else -> "아직 그리기 전이에요"
                    },
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
        if (slot != null) {
            // 상대방 페이지 선택 배지 — 우측 하단, 탭하면 상대가 지금까지 올린 페이지들을 골라 볼
            // 수 있는 선택창이 뜬다. LIVE면 지금 접속 중인 상대의 페이지를 실시간으로 따라간다.
            Box(
                Modifier.align(Alignment.BottomEnd).padding(4.dp).bounceClick { pagePickerOpen = true }
                    .background(Color(0x99000000), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text(
                    pageBadgeText(effectivePage, pinned = viewedPage != null, online = slot.online),
                    fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                )
            }
        }
    }
    if (pagePickerOpen && slot != null) {
        PartnerPagePicker(
            name = slot.name, snapshots = slot.snapshots, currentPage = slot.currentPage,
            selected = viewedPage, online = slot.online == true,
            onTransferHost = if (isHost) { { pagePickerOpen = false; onTransferHost(slot) } } else null,
            onSelect = { p -> viewedPage = p; pagePickerOpen = false },
            onDismiss = { pagePickerOpen = false },
        )
    }
}

/** Popup for picking which of a partner's [MAX_PAGES] pages to view — pages they haven't pushed a
 *  snapshot for yet show as blank placeholders (still tappable, just empty). "실시간으로" clears
 *  the pin and goes back to following whichever page they're actively drawing. */
@Composable
private fun PartnerPagePicker(
    name: String, snapshots: Map<Int, String>, currentPage: Int, selected: Int?, online: Boolean,
    /** 내가 호스트일 때만 있다 — 칸을 길게 누르는 것과 같은 일을 눈에 보이는 버튼으로도 할 수 있게 한다. */
    onTransferHost: (() -> Unit)?,
    onSelect: (Int?) -> Unit, onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0x55000000)), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.background,
                shadowElevation = 16.dp, tonalElevation = 3.dp,
                modifier = Modifier.width(292.dp),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("$name 의 페이지", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSelect(null) }, enabled = selected != null) { Text("실시간으로") }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.heightIn(max = 320.dp),
                    ) {
                        items(MAX_PAGES) { index ->
                            PartnerPageCell(
                                index = index, base64 = snapshots[index],
                                isLive = online && index == currentPage,
                                isSelected = (selected ?: currentPage) == index,
                                onClick = { onSelect(index) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        onTransferHost?.let { TextButton(onClick = it) { Text("호스트 넘기기") } }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onDismiss) { Text("닫기") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartnerPageCell(index: Int, base64: String?, isLive: Boolean, isSelected: Boolean, onClick: () -> Unit) {
    var thumb by remember(base64) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(base64) { thumb = base64?.let { b -> withContext(Dispatchers.Default) { decodeSnapshotThumb(b) } } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(Dimens.Home.coverRatio).clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(8.dp),
                ),
        ) {
            thumb?.let {
                Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)))
            }
            if (isLive) {
                Text(
                    "LIVE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text("${index + 1}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A 2x2 grid cell — a participant pane, or (3-person grid's empty 4th slot) a place to invite one more. */
@Composable
private fun GridCell(slot: ShareRepository.Slot?, code: String, modifier: Modifier, isHost: Boolean, hostUid: String?, nameTop: Dp,
                     onInvite: () -> Unit, onTransferHost: (ShareRepository.Slot) -> Unit) {
    if (slot != null) OtherPane(slot, code, modifier, isHost, hostUid, nameTop = nameTop, onTransferHost = onTransferHost)
    else Box(modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RectangleShape), contentAlignment = Alignment.Center) {
        TextButton(onClick = onInvite) {
            Icon(Icons.Filled.PersonAddAlt1, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("초대하기", fontWeight = FontWeight.Bold)
        }
    }
}

// ---- snapshot codec (downscaled JPEG -> Base64, API 24 safe) ----
// 2026-08-23: maxSide 700/quality 70이었을 때 상대방 화면이 눈에 띄게 흐릿하다는 피드백으로 상향
// (A4 캔버스 기준 원본 장변이 ~2300px라 700은 거의 1/3까지 줄던 것) — 스트로크마다 쏘는 스냅샷이라
// 페이로드가 너무 커지지 않는 선(스케치는 대부분 단색 배경이라 JPEG 압축이 잘 먹음)에서 올렸다.
private fun encodeSnapshot(src: Bitmap, turn: Int?): String {
    val maxSide = 1400
    val s = min(1f, maxSide.toFloat() / max(src.width, src.height))
    val bmp = if (s < 1f) Bitmap.createScaledBitmap(src, (src.width * s).toInt(), (src.height * s).toInt(), true) else src
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
    out.write(turnMark(turn))
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

/** [upright]면 그린 사람이 보던 방향으로 세운다. 내 종이 위에 겹쳐 볼 때는 돌리지 않는다. */
private fun decodeSnapshot(b64: String, upright: Boolean): Bitmap? = runCatching {
    val bytes = Base64.decode(b64, Base64.NO_WRAP)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { if (upright) it.upright(readTurn(bytes)) else it }
}.getOrNull()

/** Downsampled decode for [PartnerPageCell] thumbnails — the page picker can decode up to
 *  [MAX_PAGES] snapshots at once, so full-resolution decodes there would be wasteful/janky
 *  (same `inSampleSize` technique as `SketchbookRepository.loadPageThumb`). */
private fun decodeSnapshotThumb(b64: String, reqPx: Int = 200): Bitmap? = runCatching {
    val bytes = Base64.decode(b64, Base64.NO_WRAP)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= reqPx) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.upright(readTurn(bytes))
}.getOrNull()
