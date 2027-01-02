package com.g1.sketchbook.brush

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.g1.sketchbook.ui.theme.Dimens
import kotlin.math.atan2
import com.g1.sketchbook.data.LayerInfo
import com.g1.sketchbook.data.MAX_LAYERS
import com.g1.sketchbook.data.PageLayers
import com.g1.sketchbook.data.upright
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** [BALL]은 굵기가 일정한 볼펜, [PEN]은 빠르게 그으면 가늘어지는 만년필. 이름은 설정에 저장되므로 바꾸지 않는다. */
enum class BrushType { BALL, PEN, CRAYON, WATER, WATER_DRY, INK, GOUACHE, OIL }

/**
 * Fixed-resolution canvas: strokes are drawn into bitmaps sized to the sketchbook's own pixel
 * dimensions (independent of screen). The content is then fit into the view (with an optional 90°
 * rotation) via a display matrix, and touches are mapped back through its inverse — so every visible
 * part of the paper is drawable, at any screen size, and saves come out at full resolution.
 *
 * One finger (or the S Pen) draws; two fingers pinch to zoom and pan. 2~4손가락 동작은 [FingerGestures]가 가려낸다.
 */
class BrushView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var brush = BrushType.PEN
    var color = 0xFF1E2D4C.toInt()
    // 캔버스 픽셀 기준 고정 지름 — 화면 밀도/줌(fitScale)과 무관하게 항상 같은 실제(종이 기준 mm) 굵기로
    // 찍힌다. 그래서 같은 단계라도 큰 캔버스(A3 등)에서는 화면에 맞춰 더 축소해서 보여주는 만큼
    // 화면상으로는 더 얇게 보임 — 실제 펜으로 큰 종이에 그리는 것과 같은 체감.
    var strokeSize = 20f      // diameter in canvas px
    var opacity = 1f
    // 지우개 전용 부드러움(경계 블러) 반경, 캔버스 px — 0이면 기존처럼 또렷한 경계.
    // 브러시 획에는 쓰이지 않음(지우개만의 개념이라 strokeSize/opacity처럼 공유 필드로 두지 않음).
    var eraserBlur = 0f
    var drawEnabled = true
    var erasing = false
    /** "화면 잠금" toggle from the toolbar — when true, blocks pinch zoom/pan and the 90° rotate
     *  button, but drawing itself is untouched. Guards the transform paths directly rather than the
     *  caller, so it can't be bypassed by any entry point (button, gesture, future ones). */
    var locked = false
    var paper: Bitmap? = null
    /** "선생님모드" 가이드 — 공유그리기 host의 최신 스냅샷을 [teacherOverlayOpacity] 투명도로 내
     *  캔버스 위에 겹쳐 보여준다(공유그리기 전용, 그 외엔 항상 null). content 위에 그려야 하므로
     *  paper처럼 배경이 아니라 onDraw에서 contentBmp 다음에 합성한다. 외부에서 매번 다시 대입하므로
     *  setter에서 직접 invalidate() — 다른 프레임 트리거(스트로크 등)에 얹혀가지 않는 유일한 값이라
     *  필요하다. */
    var teacherOverlay: Bitmap? = null
        set(value) { field = value; invalidate() }
    /** 0f~1f, 공유받는 쪽(뷰어)이 직접 조절 — host가 아니라 보는 사람 화면마다 다를 수 있다. */
    var teacherOverlayOpacity = 0.5f
        set(value) { field = value; teacherOverlayPaint.alpha = (value * 255f).roundToInt().coerceIn(0, 255); invalidate() }
    var onStrokeEnd: (() -> Unit)? = null
    /** 캔버스에 손이 닿는 순간 — 열려 있던 붓 패널을 닫는 데 쓴다. */
    var onTouchDown: (() -> Unit)? = null
    /** 위에 붙은 버튼바가 차지하는 높이(px). 종이 자리를 [pageTop]으로 정한다. */
    var topInset = 0f
        set(value) { if (field != value) { field = value; resetZoom(); computeDisplay(); invalidate() } }

    /** 손가락 수와 동작에 연결된 기능(설정에서 고른다). */
    var gestureFor: (Int, GestureMotion) -> GestureAction = { _, _ -> GestureAction.NONE }
    /** 되돌리기와 다시 실행을 뺀 나머지 기능은 화면 쪽에서 처리한다. */
    var onGesture: ((GestureAction) -> Unit)? = null
    /** 굵기·불투명도·채도·명도 조절. 두 번째 값은 시작한 뒤 움직인 양([pull] 참고, 1이면 전체 범위), 세 번째는 방금 시작했는지. */
    var onAdjust: ((GestureAction, Float, Boolean) -> Unit)? = null
    var onAdjustEnd: (() -> Unit)? = null
    /** Fires continuously while an armed eyedropper drag is in progress: sampled colour + screen pos,
     *  for a floating preview bubble the caller can render (no colour change until release). */
    var onEyedropPreview: ((Int, Float, Float) -> Unit)? = null
    /** Final colour pick on release. */
    var onEyedrop: ((Int) -> Unit)? = null
    /** Armed drag was released outside the canvas / cancelled — caller should hide its preview bubble. */
    var onEyedropCancel: (() -> Unit)? = null
    /** Set true to make the next touch sample a colour instead of drawing (toolbar eyedropper). Stays
     *  armed for the whole press-drag-release; disarmed automatically on release. */
    var eyedropArmed = false
    private var eyedropDragging = false

    /** S펜(스타일러스) 사이드 버튼을 누르고 있는 동안 true, 떼면 false — 지금 어떤 모드든(브러시/
     *  올가미/채우기/스포이드) 상관없이 순수 버튼 상태 변화만 알려준다(2026-08-27). 호출부가 "누르는
     *  동안만 지우개, 떼면 이전 도구로 복귀" 같은 걸 구현하는 용도. 펜 끝이 화면에 닿아 있을 때만
     *  버튼 상태가 들어오는 게 안드로이드 스타일러스 입력의 일반적인 동작이다. */
    var onStylusButtonChanged: ((Boolean) -> Unit)? = null
    private var stylusButtonDown = false

    /** 실제로 지금 지워야 하는지 — [erasing]은 툴바 토글(Compose 쪽 상태, [onStylusButtonChanged]가
     *  콜백으로 "눌렀다"고 알려준 뒤 Compose가 재구성을 돌려 [erasing]을 세팅해줄 때까지 최소 한
     *  프레임이 걸린다)이고 [stylusButtonDown]은 이 터치 이벤트 안에서 방금 막 동기적으로 감지한
     *  값이다. S펜 버튼을 누른 채로(화면에 닿기 전부터) 새 스트로크를 시작하면, 그 스트로크의 첫
     *  ACTION_DOWN을 처리하는 바로 이 순간엔 아직 Compose 재구성이 안 돌아서 [erasing]이 false로
     *  남아있어 — 지우개가 아니라 그냥 그려져 버렸다("드로잉 중에 버튼을 눌러야만 지워지고, 버튼을
     *  누른 채로 그리기 시작하면 안 지워짐" 리포트, 2026-09-08). [stylusButtonDown]을 같이 봐서 그
     *  프레임 지연 없이 즉시 지우개로 취급한다. */
    private val effectiveErasing: Boolean get() = erasing || stylusButtonDown
    /** 같은 이유로, S펜 버튼을 누른 동안에는 페인트통이 켜져 있어도 채우지 않고 지운다. */
    private val filling: Boolean get() = fillMode && !stylusButtonDown

    private fun penButton(pressed: Boolean) {
        if (pressed == stylusButtonDown) return
        if (strokeStarted && filling) discardStroke()
        stylusButtonDown = pressed
        onStylusButtonChanged?.invoke(pressed)
    }

    /** 올가미(라소) 선택 모드 — 켜져 있으면 손가락으로 자유형 영역을 그려 선택하고, 선택 영역
     *  안쪽을 다시 눌러 드래그하면 그 자리로 옮길 수 있다. 다른 브러시로 바꿔 꺼지면(false로
     *  세팅되면) 남아있던 선택은 자동으로 풀린다. */
    var lassoMode: Boolean = false
        set(value) { if (!value && field) clearSelection(); field = value }
    /** 페인트통(채우기) 모드 — 켜져 있으면 손가락을 대는 즉시 그 지점과 이어진 같은 색 영역
     *  전체를 현재 색·불투명도로 채운다(정확히 같은 색만 — 허용오차 없음). */
    var fillMode: Boolean = false
    /** 라소로 선택 영역이 생기면(true, 화면 px 좌표와 함께) / 없어지면(false) 알려준다 — "선택 지우기"
     *  버튼을 툴바가 아니라 선택 영역 바로 위에 뜨는 팝업으로 보여주는 용도(2026-08-26, 드래그로
     *  옮기는 중엔 위치가 안 맞으니 잠시 false로 숨겼다가 손을 떼면 새 위치로 다시 true). */
    var onLassoSelectionChanged: ((Boolean, Float, Float) -> Unit)? = null

    /** 라소 모드에서 캔버스(페이지) 바깥의 여백(줌아웃했을 때 보이는 워크스페이스 영역)을 탭하면
     *  호출된다 — Compose 쪽에서 라소를 끄고 원래 쓰던 브러시로 돌아가는 용도. */
    var onLassoTapOutside: (() -> Unit)? = null

    private var lassoDrawing = false
    private val lassoPath = Path()
    private var selectionPath: Path? = null
    private var selectionRegion: android.graphics.Region? = null
    private var selectionBmp: Bitmap? = null
    private var movingSelection = false
    // 화면좌표계 델타 변환(이동+크기+회전)을 매 프레임 누적한다 — 손 뗄 때 이 하나의 행렬을
    // 캔버스좌표계로 바꿔(disp/inv 사잇값) 실제 픽셀에 한 번에 합성한다(commitMove 참고).
    private var selectionTransform = Matrix()
    private var prevSelX = 0f; private var prevSelY = 0f       // 손가락 1개일 때(이동만)
    private var selTransforming = false                          // 손가락 2개 이상(크기+회전) 진입 여부
    private var prevSelDist = 0f; private var prevSelAngleDeg = 0f
    private var prevSelMidX = 0f; private var prevSelMidY = 0f
    private val selectionOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = Dimens.Canvas.lassoStrokeWidthDp * resources.displayMetrics.density
        color = 0xFF444444.toInt()
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }

    private var cw = 0; private var ch = 0
    /** 겹쳐 놓은 그림들. 아래에서 위 순서. 처음에는 한 장이다. */
    private class Layer(var info: LayerInfo, val bmp: Bitmap) {
        val canvas = Canvas(bmp)
        /** 마지막으로 저장한 뒤에 그림이 바뀌었는지. */
        var changed = true
    }
    private val layers = mutableListOf<Layer>()
    private var activeAt = 0
    private val active: Layer? get() = layers.getOrNull(activeAt)
    /** 저장된 쪽에 레이어별 그림이 있는지. 없으면 다음 저장 때 모두 적는다. */
    private var layersStored = false
    /** 지금 그리는 레이어의 그림. 붓, 지우개, 채우기, 올가미는 모두 여기에만 그린다. */
    private val contentBmp: Bitmap? get() = active?.bmp
    private val content: Canvas? get() = active?.canvas
    private var strokeBmp: Bitmap? = null
    private var strokeLayer: Canvas? = null
    /** 이번 선을 긋기 전의 그림. 선이 끝나면 바뀐 자리만 맞추고, 선이 아닌 일(채우기, 되돌리기, 라소 등)로 그림이 바뀌면
     *  [baseStale]을 켜서 다음 선을 시작할 때 한 번 통째로 맞춘다. 선마다 캔버스 전체를 복사하면 큰 종이에서 버벅거린다. */
    private var base: Bitmap? = null
    private var baseLayer: Canvas? = null
    private var baseStale = true
    /** [TipStroke]가 픽셀마다 칠한 깊이를 적는 자리. 선이 끝나면 지나간 자리만 0으로 되돌린다. */
    private var cover = ShortArray(0)
    private val copyP = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
    private var pendingLoad: (() -> Unit)? = null

    /** [rect] is in canvas px, already clamped to the canvas bounds. Undo used to snapshot the
     *  *entire* canvas on every single stroke (via [pushUndo]) — on a large canvas (A3 200dpi caps
     *  at 3308×3308px, ~44MB/snapshot) that's a heavy synchronous bitmap copy on every stroke start,
     *  and with up to MAX_UNDO of them alive it's real GC pressure that gets worse the more you draw
     *  in one sitting ("선 많이 그으면 렉" report, 2026-09-09). A regular stroke only ever touches a
     *  small part of the canvas, so [commitStrokeUndo] now stores just that touched rect instead —
     *  see [dirtyRect]/[markDirty]. The rare whole-canvas ops (clear, lasso move/delete, flood fill)
     *  still use [pushUndo]'s full-canvas rect; they're infrequent enough that it doesn't matter. */
    private data class UndoEntry(val patch: Bitmap, val rect: Rect, val layer: Int)
    private val undo = ArrayDeque<UndoEntry>()
    private val redo = ArrayDeque<UndoEntry>()

    /** Bounding box (canvas px) touched by the in-progress stroke so far, grown via [markDirty] as
     *  each dot/segment/particle is painted. Reset to null in [strokePrep], consumed by
     *  [commitStrokeUndo] in [endStroke]. */
    private var dirtyRect: RectF? = null
    private fun markDirty(cx: Float, cy: Float, radius: Float) {
        val r = dirtyRect
        if (r == null) dirtyRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        else r.union(cx - radius, cy - radius, cx + radius, cy + radius)
    }

    private var rotationQ = 0                 // 0..3 quarter turns
    private val disp = Matrix()
    private val inv = Matrix()
    private var fitScale = 1f                 // screen px per canvas px
    private val MIN_SCALE = Dimens.Canvas.minZoom   // zoom OUT past fit (PPT-style); see ui.theme.Dimens
    private val MAX_SCALE = Dimens.Canvas.maxZoom
    private val UNDO_BYTES = 96L * 1024 * 1024
    private val MAX_UNDO = 19          // kept snapshots; +1 (the live state) = 20 undoable steps

    private val userM = Matrix()              // view-space pinch zoom/pan on top of the fit
    private var userScale = 1f                // total user zoom (1 = fit, capped at 5)
    /** 두 손가락 확대·이동의 직전 상태. 0이면 다음 움직임에서 다시 잡는다(손가락이 바뀌면 튀지 않게). */
    private var prevDist = 0f
    private var prevMidX = 0f; private var prevMidY = 0f

    private val density = resources.displayMetrics.density
    private val fingers = FingerGestures(16f * density, 44f * density) { n, motion -> gestureFor(n, motion) != GestureAction.NONE }
    private val startM = Matrix(); private var startScale = 1f
    private val holdCheck = Runnable { fingers.hold()?.let { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); fire(it) } }
    private var midAllX = 0f; private var midAllY = 0f; private var spreadAll = 0f
    /** 지금 손을 움직여 조절하고 있는 기능. */
    private var adjusting: GestureAction? = null
    private var adjustX = 0f; private var adjustY = 0f

    /** 다음 페이지 그림을 기다리는 동안 true. 그리기와 저장을 막아 두 페이지가 섞이지 않게 한다. */
    var pageLoading = false; private set

    // S펜을 쓰는 동안 화면에 닿은 손바닥은 그리기에도 제스처에도 쓰지 않는다.
    private var penSeen = -10_000L
    private var penDown = false
    private var palmMuted = false
    /** 막 쓴 S펜 때문에 무시하는 손이라도, 펜을 뗀 뒤 새로 닿았으면 여러 손가락 터치(되돌리기 등)는 받는다. */
    private var tapsOnly = false
    private var penLift = -10_000L
    /** 지금 선을 긋는 S펜의 힘. 손가락이면 -1. */
    private var penPress = -1f
    private var strokeAt = 0L
    private var downX = 0f; private var downY = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    // DST_OUT(CLEAR 아님)이라 paint.alpha가 실제로 "얼마나 지울지"에 반영됨(불투명도) — CLEAR는 항상
    // 완전히 지워서 알파값을 무시하기 때문에 바꿈. 블러(eraserBlur)는 stroke마다 maskFilter로 적용.
    private val eraseStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val eraseFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val compositeP = Paint()
    private val layerP = Paint()
    private val paperPaint = Paint(Paint.FILTER_BITMAP_FLAG)   // smooth, full-quality paper scaling
    private val paperM = Matrix()                              // places/rotates the paper texture to cover the page
    private val teacherOverlayPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 128 }
    private val pageEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1f * resources.displayMetrics.density; color = 0x2E000000
    }
    private val pageRect = RectF()
    private val path = Path()
    private val rnd = Random(7)

    // 지금 긋고 있는 선. 선은 strokeBmp에 쌓고, 새로 칠한 범위([paintFresh])만 화면 그림에 합친다.
    private var liveStroke: LiveStroke? = null
    /** 이번 선이 지우개로 시작했는지. 긋는 중에 S펜 버튼으로 바뀌면 거기서 선을 나눈다. */
    private var strokeErasing = false
    private val paintFresh = Rect()
    private val paintBoard = object : PixelBoard {
        override val width get() = cw
        override val height get() = ch
        override fun read(into: IntArray, left: Int, top: Int, w: Int, h: Int) { strokeBmp?.getPixels(into, 0, w, left, top, w, h) }
        override fun write(from: IntArray, left: Int, top: Int, w: Int, h: Int) { strokeBmp?.setPixels(from, 0, w, left, top, w, h) }
    }

    /** 지금 화면에서 종이를 시계 방향으로 90도씩 몇 번 돌려 보여 주는지. */
    private var shownTurn = 0
    /** 이 그림을 바로 세우려면 몇 번 돌려야 하는지. 빈 종이면 null이고, 처음 긋는 선이 그때 보이던 방향으로 정한다. */
    var drawnTurn: Int? = null; private set
    /** 지우기나 되돌리기로 빈 종이가 되기 전의 방향. */
    private var lastTurn = 0
    private fun recordTurn() { if (drawnTurn == null && !erasing) { drawnTurn = shownTurn; lastTurn = shownTurn } }
    private fun afterUndoRedo() { drawnTurn = if (undo.isEmpty() && contentBlank()) null else drawnTurn ?: lastTurn }
    private fun contentBlank(): Boolean {
        return layers.all { blank(it.bmp) }
    }
    private fun blank(b: Bitmap): Boolean {
        val row = IntArray(cw * 64)
        for (y in 0 until ch step 64) {
            val n = min(64, ch - y)
            b.getPixels(row, 0, cw, 0, y, cw, n)
            for (i in 0 until cw * n) if (row[i] != 0) return false
        }
        return true
    }

    private var strokeStarted = false
    /** 지금 선을 긋는 중인지. */
    val drawing: Boolean get() = strokeStarted
    private var lx = 0f; private var ly = 0f; private var lt = 0L
    // 터치 이벤트 사이 순간속도(dd/dt)는 샘플링 간격이 들쭉날쭉해서 프레임마다 크게 튄다 — 그대로
    // 굵기에 매핑하면 세그먼트마다 굵기가 뚝뚝 끊겨 소세지처럼 보인다(캡슐 모양 선분이 이웃과
    // 부드럽게 안 이어짐). 지수이동평균으로 완만하게 눌러서 굵기 변화가 스트로크를 따라 서서히
    // 일어나게 한다.
    private var smoothedSpeed = 0f

    /** Creates the canvas bitmaps at [w]x[h] px (capped for memory). Call once when opening a page-set. */
    fun initCanvas(w: Int, h: Int) {
        val cap = 3308   // full 200-dpi A3 (2339×3307) fits; smaller sizes stay at their native px
        val s = min(1f, cap.toFloat() / max(w, h))
        val nw = max(1, (w * s).toInt()); val nh = max(1, (h * s).toInt())
        if (nw == cw && nh == ch && layers.isNotEmpty()) return
        cw = nw; ch = nh
        layers.clear(); layers.add(Layer(LayerInfo(1), newBitmap())); activeAt = 0; layersStored = false
        strokeBmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888); strokeLayer = Canvas(strokeBmp!!)
        base = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888); baseLayer = Canvas(base!!); baseStale = true
        cover = ShortArray(cw * ch)
        kotlin.concurrent.thread { PaintNoise.prepare() }   // 첫 선이 멈칫하지 않게 종이 결을 뒤에서 미리 만든다
        undo.clear(); redo.clear()
        clearSelection()
        resetZoom(); computeDisplay(); invalidate()
        pendingLoad?.let { pendingLoad = null; it() }
    }

    private fun resetZoom() { userM.reset(); userScale = 1f; prevDist = 0f }

    fun rotate() { if (locked) return; rotationQ = (rotationQ + 1) % 4; resetZoom(); computeDisplay(); invalidate() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        // A resize (fold/rotate) invalidates the old view-space zoom, so drop back to fit.
        if (cw == 0 && w > 0 && h > 0) initCanvas(w, h) else { resetZoom(); computeDisplay(); invalidate() }
    }

    private fun computeDisplay() {
        if (cw <= 0 || ch <= 0 || width <= 0 || height <= 0) return
        // Auto-turn the page a quarter so its long side follows the screen's long side
        // (a portrait page fills a landscape screen and vice-versa). Manual rotate adds on top.
        val autoQ = if ((width > height) != (cw > ch)) 1 else 0
        val q = (rotationQ + autoQ) % 4
        shownTurn = q
        val rw = if (q % 2 == 0) cw else ch
        val rh = if (q % 2 == 0) ch else cw
        fitScale = min(width.toFloat() / rw, height.toFloat() / rh)
        disp.reset()
        disp.postTranslate(-cw / 2f, -ch / 2f)
        disp.postRotate(q * 90f)
        disp.postScale(fitScale, fitScale)
        val pageH = rh * fitScale
        disp.postTranslate(width / 2f, pageTop(height - pageH, topInset) + pageH / 2f)
        disp.postConcat(userM)          // apply pinch zoom/pan last, in view space
        disp.invert(inv)
    }

    /**
     * Keeps the panned/zoomed canvas usable: you may slide the canvas aside to reveal a strip of
     * background on any side (so the edges/corners are easy to draw), but only up to [revealBudget],
     * and never so far that the screen centre stops covering the canvas — that guarantees you're
     * always drawing on the canvas, not on the empty margin. Does NOT change the canvas size.
     * (Fit recentres via resetZoom when the zoom returns to 1.)
     */
    private fun clampAndRefresh() {
        computeDisplay()
        val r = RectF(0f, 0f, cw.toFloat(), ch.toFloat()); disp.mapRect(r)
        val ax = axisAdjust(r.left, r.right, width.toFloat())
        val ay = axisAdjust(r.top, r.bottom, height.toFloat())
        if (ax != 0f || ay != 0f) { userM.postTranslate(ax, ay); computeDisplay() }
        selectionScreenAnchor()?.let { a -> onLassoSelectionChanged?.invoke(true, a[0], a[1]) }
        invalidate()
    }

    /** Translation needed to keep the canvas span [lo,hi] usable on one axis. */
    private fun axisAdjust(lo: Float, hi: Float, view: Float): Float {
        val size = hi - lo
        return if (size <= view) {
            // Zoomed out (canvas smaller than the screen on this axis): keep it fully on screen,
            // free to sit anywhere inside the surrounding workspace (PowerPoint-style).
            when { lo < 0f -> -lo; hi > view -> view - hi; else -> 0f }
        } else {
            // Zoomed in (larger than the screen): keep the screen centre over the canvas so you're
            // always drawing on paper, while allowing up to half the screen as room on any side.
            val c = view / 2f
            when { lo > c -> c - lo; hi < c -> c - hi; else -> 0f }
        }
    }

    /**
     * Draws the paper bitmap to cover the canvas (centre-crop, filtered). When the paper's
     * orientation doesn't match the page (e.g. a landscape texture on a portrait mobile page),
     * it's rotated 90° first so its long side follows the page's long side — that way far more of
     * the image is used and much less gets cropped.
     */
    private fun drawPaper(c: Canvas) {
        val p = paper ?: run { c.drawColor(0xFFFBF6EA.toInt()); return }
        val rotate = (p.width > p.height) != (cw > ch)     // orientation mismatch → turn the paper
        val pw = if (rotate) p.height else p.width          // footprint after the optional rotation
        val ph = if (rotate) p.width else p.height
        val s = max(cw.toFloat() / pw, ch.toFloat() / ph)   // cover-fit
        paperM.reset()
        paperM.postTranslate(-p.width / 2f, -p.height / 2f)
        if (rotate) paperM.postRotate(90f)
        paperM.postScale(s, s)
        paperM.postTranslate(cw / 2f, ch / 2f)
        c.drawBitmap(p, paperM, paperPaint)
    }

    /** 보이는 레이어를 아래부터 차례로 그린다. [moving]이면 올가미로 옮기는 조각을 제 레이어 바로 위에 함께 그린다. */
    private fun drawLayers(c: Canvas, moving: Boolean = false) {
        for (l in layers) {
            if (!l.info.visible) continue
            val p = layerPaint(l.info)
            c.drawBitmap(l.bmp, 0f, 0f, p)
            if (moving && l === active) selectionBmp?.let { sb ->
                // disp → selectionTransform(화면좌표 델타) → inv, 세 개를 이어붙여 원본 비트맵의
                // 캔버스좌표를 "지금 보이는 자리"의 캔버스좌표로 바꾼다(이 c는 이미 disp가 concat된
                // 상태라 drawBitmap(bitmap, matrix, ..)의 matrix는 그 위에 추가로 적용됨).
                val m = Matrix(disp); m.postConcat(selectionTransform); m.postConcat(inv)
                c.drawBitmap(sb, m, p)
            }
        }
    }
    private fun layerPaint(info: LayerInfo): Paint? {
        if (info.opacity >= 1f && !info.blend) return null
        layerP.alpha = (info.opacity * 255).roundToInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) layerP.blendMode = if (info.blend) BlendMode.MULTIPLY else BlendMode.SRC_OVER
        return layerP
    }
    private val plain: Boolean get() = layers.size == 1 && layerPaint(layers[0].info) == null && layers[0].info.visible
    /** 보이는 레이어를 모두 합친 새 그림(종이 없음). */
    private fun merged(): Bitmap? {
        if (layers.isEmpty()) return null
        return roomy { if (plain) layers[0].bmp.copy(Bitmap.Config.ARGB_8888, false) else newBitmap().also { drawLayers(Canvas(it)) } }
    }
    /** 메모리가 모자라면 되돌리기 기록을 버리고 한 번 더 해 본다. 저장하지 못하고 앱이 꺼지는 것보다 낫다. */
    private inline fun <T> roomy(make: () -> T): T = try { make() } catch (_: OutOfMemoryError) { undo.clear(); redo.clear(); make() }
    private fun newBitmap() = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)

    override fun onDraw(c: Canvas) {
        if (layers.isEmpty()) return
        c.save(); c.concat(disp)
        // Cover-fit paper can overshoot the page rect on one axis; clip so it never spills onto the
        // surrounding zoomed-out workspace (only the canvas-sized area should ever show the texture).
        c.clipRect(0f, 0f, cw.toFloat(), ch.toFloat())
        drawPaper(c)
        // 색을 섞는 레이어가 있으면 종이는 빼고 그림끼리만 섞이게 따로 모아 그린다. 저장되는 그림과 같아진다.
        val apart = layers.any { it.info.visible && it.info.blend }
        if (apart) c.saveLayer(0f, 0f, cw.toFloat(), ch.toFloat(), null)
        drawLayers(c, moving = movingSelection)
        if (apart) c.restore()
        teacherOverlay?.let { c.drawBitmap(it, null, RectF(0f, 0f, cw.toFloat(), ch.toFloat()), teacherOverlayPaint) }
        c.restore()
        // A thin, faint outline (no shadow) so the drawable paper edge is obvious against the
        // surrounding workspace — otherwise the letterbox margins look drawable but silently ignore touches.
        pageRect.set(0f, 0f, cw.toFloat(), ch.toFloat()); disp.mapRect(pageRect)
        c.drawRect(pageRect, pageEdge)
        // 라소 선택 테두리(점선, "marching ants") — 화면 좌표로 옮겨서 그려야 캔버스 크기·줌과
        // 무관하게 항상 같은 두께로 보인다. 드래그 중이면 selectionTransform(이미 화면좌표계)을
        // 그대로 적용한다.
        selectionPath?.let { sp ->
            val screenPath = Path(sp); screenPath.transform(disp)
            if (movingSelection) screenPath.transform(selectionTransform)
            c.drawPath(screenPath, selectionOutline)
        }
        if (lassoDrawing) {
            val screenPath = Path(lassoPath); screenPath.transform(disp)
            c.drawPath(screenPath, selectionOutline)
        }
    }

    fun clearCanvas() { if (pageLoading) return; pushUndo(); redo.clear(); clearSelection(); content?.drawColor(0, PorterDuff.Mode.CLEAR); if (layers.size == 1 || contentBlank()) drawnTurn = null; invalidate() }

    // ---- 레이어 ----
    /** 레이어의 순서, 설정, 고른 레이어가 바뀌면 알려 준다(아래에서 위 순서, 고른 레이어의 id). */
    var onLayersChanged: ((List<LayerInfo>, Int) -> Unit)? = null
        set(value) { field = value; tellLayers() }
    private fun tellLayers() { active?.let { a -> onLayersChanged?.invoke(layers.map { it.info }, a.info.id) } }

    /** 레이어를 바꾸기 전에 긋던 선과 올가미 선택을 마무리한다. 지금 바꿀 수 없으면 false. */
    private fun readyForLayers(): Boolean {
        if (pageLoading || layers.isEmpty()) return false
        if (strokeStarted) { if (filling) discardStroke() else endStroke() }
        if (movingSelection) commitMove()
        clearSelection()
        return true
    }
    private fun activate(at: Int) {
        if (at != activeAt) { activeAt = at; baseStale = true }
        // 안 보이는 레이어에는 그릴 수 없으므로 고르면 보이게 한다.
        layers[at].let { if (!it.info.visible) it.info = it.info.copy(visible = true) }
    }
    private fun layersEdited() { tellLayers(); invalidate(); onStrokeEnd?.invoke() }
    private inline fun editLayer(id: Int, change: (Int) -> Unit) {
        if (!readyForLayers()) return
        val at = layers.indexOfFirst { it.info.id == id }
        if (at >= 0) { change(at); layersEdited() }
    }

    /** 고른 레이어 바로 위에 빈 레이어를 놓고 그것을 고른다. 꽉 찼거나 메모리가 모자라면 false. */
    fun addLayer(): Boolean {
        if (layers.size >= MAX_LAYERS || !readyForLayers()) return false
        val bmp = try { newBitmap() } catch (_: OutOfMemoryError) { return false }
        val id = (1..MAX_LAYERS).first { n -> layers.none { it.info.id == n } }
        layers.add(activeAt + 1, Layer(LayerInfo(id), bmp))
        activate(activeAt + 1)
        layersEdited()
        return true
    }
    fun selectLayer(id: Int) = editLayer(id) { activate(it) }
    fun setLayerOpacity(id: Int, opacity: Float) = editLayer(id) { layers[it].info = layers[it].info.copy(opacity = opacity.coerceIn(0f, 1f)) }
    fun setLayerBlend(id: Int, blend: Boolean) = editLayer(id) { layers[it].info = layers[it].info.copy(blend = blend) }

    /** 보이거나 숨긴다. 그리던 레이어를 숨기면 보이는 다른 레이어로 옮겨 가고, 하나뿐이면 숨기지 않는다. */
    fun toggleLayer(id: Int) = editLayer(id) { at ->
        val l = layers[at]
        if (l.info.visible) {
            val others = layers.indices.filter { it != at && layers[it].info.visible }
            if (others.isEmpty()) return@editLayer
            if (at == activeAt) activate(others.minBy { kotlin.math.abs(it - at) })
        }
        l.info = l.info.copy(visible = !l.info.visible)
    }

    /** [step]칸 위(+)나 아래(-)로 옮긴다. */
    fun moveLayer(id: Int, step: Int) = editLayer(id) { at ->
        val to = at + step
        if (step == 0 || to !in layers.indices) return
        val now = active
        layers.add(to, layers.removeAt(at))
        activeAt = layers.indexOf(now)
    }

    /** 바로 아래 레이어와 합친다. 합친 것은 되돌릴 수 없다. */
    fun mergeDown(id: Int) = editLayer(id) { at ->
        val lower = layers.getOrNull(at - 1) ?: return@editLayer
        val upper = layers[at]
        if (!upper.info.visible || !lower.info.visible) return@editLayer
        if (lower.info.opacity < 1f) lower.canvas.drawColor(android.graphics.Color.argb((lower.info.opacity * 255).roundToInt(), 0, 0, 0), PorterDuff.Mode.DST_IN)
        lower.canvas.drawBitmap(upper.bmp, 0f, 0f, layerPaint(upper.info))
        lower.info = lower.info.copy(opacity = 1f); lower.changed = true
        layers.removeAt(at)
        forget(upper.info.id); forget(lower.info.id)
        activeAt = at - 1; baseStale = true
    }

    /** 레이어를 지운다. 되돌릴 수 없다. 마지막 한 장은 지우지 않는다. */
    fun deleteLayer(id: Int) = editLayer(id) { at ->
        if (layers.size == 1) return@editLayer
        val now = active
        layers.removeAt(at)
        forget(id)
        val next = if (now?.info?.id == id) (at - 1).coerceAtLeast(0) else layers.indexOf(now)
        activeAt = next; activate(next); baseStale = true
        // 혼자 남으면 섞일 그림이 없다.
        if (layers.size == 1) layers[0].info = layers[0].info.copy(blend = false)
        if (contentBlank()) drawnTurn = null
    }
    /** 없어졌거나 합쳐진 레이어의 되돌리기 기록은 더는 맞지 않는다. */
    private fun forget(id: Int) { undo.removeAll { it.layer == id }; redo.removeAll { it.layer == id } }

    fun layerBlank(id: Int): Boolean = layers.firstOrNull { it.info.id == id }?.let { blank(it.bmp) } ?: true

    /** 레이어 목록에 보일 작은 그림. 보이는 방향대로 바로 세운다. */
    fun layerThumb(id: Int, side: Int): Bitmap? {
        val l = layers.firstOrNull { it.info.id == id } ?: return null
        val s = side.toFloat() / max(cw, ch)
        return Bitmap.createScaledBitmap(l.bmp, max(1, (cw * s).toInt()), max(1, (ch * s).toInt()), true).upright(drawnTurn)
    }

    /** 저장할 레이어들. 평범한 한 장이면 null. 지난번 저장 뒤에 바뀐 그림만 복사한다. */
    fun takeLayers(): PageLayers? {
        if (plain) { layersStored = false; return null }
        val copies = layers.filter { it.changed || !layersStored }.associate { l -> l.info.id to roomy { l.bmp.copy(Bitmap.Config.ARGB_8888, false) } }
        layers.forEach { it.changed = false }
        layersStored = true
        return PageLayers(layers.map { it.info }, active!!.info.id, copies::get)
    }

    /** 라소로 선택된 영역의 내용만 지운다(툴바 "선택 지우기" 버튼) — 선택이 없으면 아무 것도 안 한다. */
    fun deleteLassoSelection() {
        val sp = selectionPath ?: return
        pushUndo()
        content?.let { c -> c.save(); c.clipPath(sp); c.drawColor(0, PorterDuff.Mode.CLEAR); c.restore() }
        redo.clear()
        clearSelection()
        invalidate()
        onStrokeEnd?.invoke()
    }

    private fun clearSelection() {
        if (selectionPath == null && !movingSelection) return
        selectionPath = null; selectionRegion = null; selectionBmp = null
        movingSelection = false; selTransforming = false; selectionTransform = Matrix(); lassoDrawing = false
        onLassoSelectionChanged?.invoke(false, 0f, 0f)
        invalidate()
    }

    /** 선택 영역(캔버스 좌표)의 화면 px 상단-중앙 — 삭제 버튼을 그 바로 위에 띄우는 앵커. */
    private fun selectionScreenAnchor(): FloatArray? {
        val bounds = selectionRegion?.bounds ?: return null
        if (bounds.isEmpty) return null
        val rect = RectF(bounds)
        disp.mapRect(rect)
        return floatArrayOf(rect.centerX(), rect.top)
    }
    // 되돌리기/다시 실행도 그림이 바뀐 것이므로 붓질과 똑같이 onStrokeEnd로 저장·전송한다 — 예전엔 안
    // 불러서, 되돌린 뒤 바로 나가면 일기에 지운 선이 남고 공유 상대 화면에도 그대로 보였다(2026-12-31).
    fun undo() {
        val e = undo.removeLastOrNull() ?: return
        showLayerOf(e)
        cropContent(e.rect)?.let { patch -> pushTo(redo, UndoEntry(patch, e.rect, e.layer)) }
        restore(e); afterUndoRedo(); invalidate(); onStrokeEnd?.invoke()
    }
    fun redo() {
        val e = redo.removeLastOrNull() ?: return
        showLayerOf(e)
        cropContent(e.rect)?.let { patch -> pushTo(undo, UndoEntry(patch, e.rect, e.layer)) }
        restore(e); afterUndoRedo(); invalidate(); onStrokeEnd?.invoke()
    }
    /** 되돌릴 일이 다른 레이어에서 있었으면 그 레이어로 옮겨 간다. */
    private fun showLayerOf(e: UndoEntry) {
        val at = layers.indexOfFirst { it.info.id == e.layer }
        if (at < 0 || (at == activeAt && layers[at].info.visible)) return
        clearSelection(); activate(at); tellLayers()
    }
    /** Clears+redraws only [e]'s rect — a whole-canvas entry (rect = full canvas, from [pushUndo])
     *  still works, since clipping to the full canvas rect is a no-op. */
    private fun restore(e: UndoEntry) {
        baseStale = true; active?.changed = true
        content?.let { c ->
            c.save(); c.clipRect(e.rect); c.drawColor(0, PorterDuff.Mode.CLEAR)
            c.drawBitmap(e.patch, e.rect.left.toFloat(), e.rect.top.toFloat(), null); c.restore()
        }
    }
    /** Current pixels within [rect], clamped to the canvas — used to capture the "other direction"
     *  patch when undo/redo swaps a rect in or out. */
    private fun cropContent(rect: Rect): Bitmap? {
        val cb = contentBmp ?: return null
        val r = Rect(rect); if (!r.intersect(0, 0, cw, ch) || r.width() <= 0 || r.height() <= 0) return null
        return Bitmap.createBitmap(cb, r.left, r.top, r.width(), r.height())
    }
    private fun pushTo(stack: ArrayDeque<UndoEntry>, entry: UndoEntry) {
        stack.addLast(entry); if (stack.size > MAX_UNDO) stack.removeFirst()
        // 넓게 칠한 선은 한 번에 15MB까지 차지한다. 합이 [UNDO_BYTES]를 넘으면 오래된 것부터 버리되 몇 번은 남긴다.
        var total = stack.sumOf { it.patch.allocationByteCount.toLong() }
        // 레이어가 늘면 그만큼 되돌리기에 쓸 메모리를 줄인다.
        while (total > UNDO_BYTES / layers.size.coerceAtLeast(1) && stack.size > 4) total -= stack.removeFirst().patch.allocationByteCount
    }
    // NOTE: does NOT clear the redo stack — every touch-down provisionally calls this (via
    // beginStroke) before we know whether it'll become a real stroke or get discarded by a pinch/
    // long-press/multi-tap gesture. Clearing redo here used to wipe it on every touch, silently
    // breaking "redo" whenever it was triggered by a gesture. Redo is invalidated only once a
    // stroke actually commits — see endStroke().
    //
    // Only whole-canvas ops (clear, lasso move/delete, flood fill) call this now — regular strokes
    // commit a small dirty-rect patch instead, see [commitStrokeUndo].
    private fun pushUndo() {
        baseStale = true
        val l = active ?: return
        l.changed = true
        pushTo(undo, UndoEntry(l.bmp.copy(Bitmap.Config.ARGB_8888, false), Rect(0, 0, cw, ch), l.info.id))
    }
    /** Called once per committed stroke (from [endStroke], before [base] catches up) — crops the
     *  pre-stroke pixels out of [base] within [dirtyRect] instead of snapshotting the whole canvas. */
    private fun commitStrokeUndo() {
        val b = base ?: return
        val r = dirtyBounds() ?: return
        pushTo(undo, UndoEntry(Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height()), r, active?.info?.id ?: return))
    }

    /** 페이지를 넘기기 직전에 부른다. 긋던 선을 지금 페이지에 마무리하고 [loadContent]까지 그리기를 멈춘다. */
    fun holdPage() {
        if (strokeStarted) { if (filling) discardStroke() else endStroke() }
        undo.clear(); redo.clear()
        pageLoading = true
    }

    /** 새 페이지가 넘긴 방향에서 살짝 밀려 들어온다. */
    fun slideIn(step: Int) {
        animate().cancel()
        translationX = step.coerceIn(-1, 1) * 56f * density; alpha = 0.35f
        animate().translationX(0f).alpha(1f).setDuration(190L).start()
    }

    /** 굵기 [size]가 지금 화면에서 보이는 지름(px). */
    fun onScreen(size: Float) = size * (if (erasing) EraserScale else scaleFor()) * fitScale * userScale

    /** [turn]은 저장할 때 같이 적어 둔 [drawnTurn]. 아직 그림이 없는 종이면 null. [parts]가 있으면 [saved] 대신 레이어별 그림을 편다. */
    fun loadContent(saved: Bitmap?, turn: Int? = null, parts: PageLayers? = null) {
        if (layers.isEmpty()) { pendingLoad = { loadContent(saved, turn, parts) }; return }
        pageLoading = false
        drawnTurn = turn; lastTurn = turn ?: 0
        undo.clear(); redo.clear()
        clearSelection()
        baseStale = true
        // 이미 만들어 둔 그림판을 다시 쓴다.
        val boards = layers.map { it.bmp }
        layers.clear()
        val infos = parts?.infos ?: listOf(LayerInfo(1))
        try {
            infos.forEachIndexed { i, info -> layers.add(Layer(info, boards.getOrNull(i) ?: newBitmap())) }
            layersStored = parts != null
        } catch (_: OutOfMemoryError) {
            // 레이어를 다 펼 메모리가 없으면 합친 그림 한 장으로 연다.
            layers.clear(); layers.add(Layer(LayerInfo(1), boards[0])); layersStored = false
        }
        val split = layersStored
        for (l in layers) {
            l.canvas.drawColor(0, PorterDuff.Mode.CLEAR)
            (if (split) parts?.picture?.invoke(l.info.id) else saved)?.let { l.canvas.drawBitmap(it, null, RectF(0f, 0f, cw.toFloat(), ch.toFloat()), null) }
            l.changed = !split
        }
        activeAt = if (split) layers.indexOfFirst { it.info.id == parts?.active }.coerceAtLeast(0) else 0
        activate(activeAt)
        tellLayers()
        invalidate()
    }

    /** 종이 위에 필기 전체를 얹어 하나로 합친 최종 이미지 — 실시간 편집 화면([onDraw])은 그대로
     *  일반 블렌드로 두고, 이 "완성해서 내보내는" 시점에만 종이와 Multiply로 합쳐서 종이 질감이
     *  수채화(와 다른 붓들) 아래로 비쳐 보이게 한다(2026-09-09). 붓 종류별로 구분해서 수채화만
     *  곱하는 게 아니라 필기 전체를 곱한다 — 흰색/밝은 종이에서는 펜 등 다른 붓의 결과가 거의 그대로
     *  보이고, 어두운/짙은 색 종이를 쓸 때만 차이가 도드라진다(의도적으로 단순하게 선택, 붓별로
     *  나누려면 어느 픽셀이 수채화인지 별도로 기록해야 해서 지금은 하지 않음). minSdk 24라 이
     *  블렌드 API가 없는 기기(< API 29)에서는 예전처럼 일반 블렌드로 내보낸다. */
    fun exportBitmap(): Bitmap? {
        if (contentBmp == null || cw <= 0) return null
        val out = newBitmap()
        val c = Canvas(out); drawPaper(c)
        val paperBlend = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Paint().apply { blendMode = BlendMode.MULTIPLY } else null
        (if (plain) contentBmp else merged())?.let { c.drawBitmap(it, 0f, 0f, paperBlend) }
        return out
    }

    /** 내보낼 그림들. 그릴 때 보이던 방향으로 바로 세운다. */
    fun uprightBitmap(): Bitmap? = exportBitmap()?.upright(drawnTurn)
    fun uprightContent(): Bitmap? = exportContent()?.upright(drawnTurn)

    /** Just the strokes (no paper) — the right thing to persist for a page you'll reload into the editor. */
    fun exportContent(): Bitmap? = merged()

    // ---- touch (one finger draws, two fingers pinch-zoom/pan) ----
    /** S펜이 가까이 떠 있거나 닿았다. 직전에 손바닥이 그은 점이 있으면 지운다. */
    fun penNear() {
        val now = SystemClock.uptimeMillis()
        penSeen = now
        if (strokeStarted && penPress < 0f && now - strokeAt < 500) { discardStroke(); palmMuted = true }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!drawEnabled) return false
        val now = SystemClock.uptimeMillis()
        val pen = (0 until e.pointerCount).firstOrNull { isPen(e, it) }
        if (pen == null) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                val hand = handNearPen(now, penSeen, penLift, penDown)
                palmMuted = hand != HandUse.ALL
                tapsOnly = hand == HandUse.TAPS
            }
            if (!palmMuted) return touch(e)
            if (tapsOnly) handleTaps(e)
            return true
        }
        penSeen = now
        tapsOnly = false
        palmMuted = true   // 펜과 함께 닿은 손은 모두 뗄 때까지 무시한다
        val action = when (e.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> if (e.actionIndex == pen) MotionEvent.ACTION_DOWN else return true
            MotionEvent.ACTION_POINTER_UP -> if (e.actionIndex == pen) MotionEvent.ACTION_UP else return true
            else -> e.actionMasked
        }
        if (action == MotionEvent.ACTION_DOWN) penDown = true
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) { penDown = false; penLift = now }
        if (e.pointerCount == 1) return touch(e)
        val only = onlyPointer(e, pen, action)
        touch(only)
        only.recycle()
        return true
    }

    private fun isPen(e: MotionEvent, i: Int) =
        e.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS || e.getToolType(i) == MotionEvent.TOOL_TYPE_ERASER

    /** 손바닥이 섞인 터치에서 펜만 남긴다. 묶여 온 중간 점도 그대로 옮긴다. */
    private fun onlyPointer(e: MotionEvent, i: Int, action: Int): MotionEvent {
        val props = arrayOf(MotionEvent.PointerProperties().also { e.getPointerProperties(i, it) })
        val coords = arrayOf(MotionEvent.PointerCoords())
        val past = if (action == MotionEvent.ACTION_MOVE) e.historySize else 0
        fun read(h: Int) = if (h < past) e.getHistoricalPointerCoords(i, h, coords[0]) else e.getPointerCoords(i, coords[0])
        fun time(h: Int) = if (h < past) e.getHistoricalEventTime(h) else e.eventTime
        read(0)
        val out = MotionEvent.obtain(e.downTime, time(0), action, 1, props, coords, e.metaState, e.buttonState,
            e.xPrecision, e.yPrecision, e.deviceId, e.edgeFlags, e.source, e.flags)
        for (h in 1..past) { read(h); out.addBatch(time(h), coords, e.metaState) }
        return out
    }

    /** 그리기와 확대는 빼고 여러 손가락 터치만 알아본다. */
    private fun handleTaps(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> fingers.reset()
            MotionEvent.ACTION_POINTER_DOWN -> { measure(e); fingers.down(e.pointerCount, midAllX, midAllY, spreadAll, e.eventTime) }
            MotionEvent.ACTION_MOVE -> if (e.pointerCount >= 2) { measure(e); fingers.move(midAllX, midAllY, spreadAll, true) }
            MotionEvent.ACTION_POINTER_UP -> fingers.up(e.pointerCount, e.eventTime)?.let { if (!eyedropArmed) fire(it) }
        }
    }

    /** 펜을 떼면 바로 원래 도구로 돌린다. 다음에 닿을 때까지 미루면 새 선의 첫 부분이 지워진다. */
    private fun touch(e: MotionEvent): Boolean {
        val used = handleTouch(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) penButton(false)
        return used
    }

    private fun handleTouch(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            if (strokeStarted) discardStroke()   // 손바닥이 긋던 선 위로 펜이 닿은 경우
            lassoDrawing = false
            stopAdjust(); removeCallbacks(holdCheck); fingers.reset()
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) onTouchDown?.invoke()
        // 지금 어떤 모드(브러시/올가미/채우기/스포이드)든 상관없이 버튼 눌림/뗌 변화만 먼저 감지 —
        // 아래 모드별 분기와 완전히 독립적이라 어느 도구를 쓰던 중이었어도 정확히 반영된다.
        // BUTTON_SECONDARY도 같이 본다 — S펜 사이드 버튼이 기기/OS 버전에 따라 표준
        // BUTTON_STYLUS_PRIMARY가 아니라 마우스 우클릭과 같은 BUTTON_SECONDARY 비트로 들어오는
        // 경우가 실사용에서 흔해서("S펜 버튼 지우개 작동 안 함" 리포트, 2026-08-30), 둘 중 하나만
        // 켜져 있어도 눌린 것으로 인정한다.
        // 뗄 때는 버튼이 먼저 풀려 오기도 하므로 여기서 보지 않고, 선을 마무리한 뒤 [touch]에서 푼다.
        if (e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL)
            penButton(e.isButtonPressed(MotionEvent.BUTTON_STYLUS_PRIMARY) || e.isButtonPressed(MotionEvent.BUTTON_SECONDARY) ||
                e.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER)
        // 처리하는 시각이 아니라 실제로 닿은 시각을 쓴다(SystemClock.uptimeMillis()와 같은 시계). 선을 그은 직후에는 저장용
        // 사본을 뜨느라 터치가 밀려 처리되는데, 그러면 짧은 터치를 길게 누른 것으로 보고 첫 되돌리기를 놓쳤다.
        val now = e.eventTime
        // Eyedropper: while armed (toolbar button) or already dragging, every touch is a colour pick,
        // never a stroke — handled entirely separately from drawing/gestures below.
        if (eyedropArmed || eyedropDragging) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    eyedropDragging = true
                    pickColorAt(e.x, e.y)?.let { c -> onEyedropPreview?.invoke(c, e.x, e.y) }
                }
                MotionEvent.ACTION_MOVE -> if (eyedropDragging) {
                    pickColorAt(e.x, e.y)?.let { c -> onEyedropPreview?.invoke(c, e.x, e.y) }
                }
                MotionEvent.ACTION_UP -> if (eyedropDragging) {
                    eyedropDragging = false; eyedropArmed = false
                    val picked = pickColorAt(e.x, e.y)
                    if (picked != null) { color = picked; onEyedrop?.invoke(picked) } else onEyedropCancel?.invoke()
                    performClick()
                }
                MotionEvent.ACTION_CANCEL -> {
                    eyedropDragging = false; eyedropArmed = false
                    onEyedropCancel?.invoke()
                }
            }
            return true
        }
        // 올가미(라소): 선택 그리기 또는(선택 안쪽을 눌렀으면) 선택 이동/크기조절/회전 — 둘 다 일반
        // 드로잉/핀치줌과 완전히 분리된 별도 제스처(스포이드와 같은 구조). 선택을 옮기는 중 손가락이
        // 하나 더 닿으면 두 손가락 사이 거리·각도 변화로 크기·회전을 함께 조작한다(사진 앱들의 표준
        // 두 손가락 트랜스폼 제스처와 같은 방식 — 손가락 중점을 축으로 매 프레임 회전→확대→이동을
        // 누적 적용).
        // 선택을 옮기는 중이 아닐 때 손가락이 더 닿으면 그리던 올가미를 접고 아래의 확대·제스처로 넘긴다.
        if (lassoMode && (movingSelection || (!stylusButtonDown && e.pointerCount < 2 && fingers.phase == FingerGestures.Phase.IDLE))) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val p = mapPoint(e.x, e.y)
                    if (p[0] < 0f || p[0] > cw || p[1] < 0f || p[1] > ch) {
                        onLassoTapOutside?.invoke()
                        return true
                    }
                    val sr = selectionRegion; val sp = selectionPath
                    if (sr != null && sp != null && sr.contains(p[0].toInt(), p[1].toInt())) {
                        pushUndo()
                        selectionBmp = liftSelection(sp)
                        movingSelection = true
                        selTransforming = false
                        selectionTransform = Matrix()
                        prevSelX = e.x; prevSelY = e.y
                        onLassoSelectionChanged?.invoke(false, 0f, 0f) // 드래그 중엔 옛 위치라 잠시 숨김 — commitMove가 새 위치로 다시 띄운다
                    } else {
                        clearSelection()
                        lassoDrawing = true
                        lassoPath.reset(); lassoPath.moveTo(p[0], p[1])
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (movingSelection && e.pointerCount == 2) {
                        selTransforming = true
                        prevSelDist = spacing(e); prevSelMidX = midX(e); prevSelMidY = midY(e)
                        prevSelAngleDeg = angleDeg(e)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (movingSelection && selTransforming && e.pointerCount >= 2) {
                        val d = spacing(e); val mx = midX(e); val my = midY(e); val a = angleDeg(e)
                        if (prevSelDist > 0f) {
                            val ds = d / prevSelDist
                            selectionTransform.postScale(ds, ds, mx, my)
                            selectionTransform.postRotate(a - prevSelAngleDeg, mx, my)
                            selectionTransform.postTranslate(mx - prevSelMidX, my - prevSelMidY)
                        }
                        prevSelDist = d; prevSelMidX = mx; prevSelMidY = my; prevSelAngleDeg = a
                    } else if (movingSelection) {
                        selectionTransform.postTranslate(e.x - prevSelX, e.y - prevSelY)
                        prevSelX = e.x; prevSelY = e.y
                    } else if (lassoDrawing) {
                        val p = mapPoint(e.x, e.y); lassoPath.lineTo(p[0], p[1])
                    }
                    invalidate()
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if (movingSelection && selTransforming && e.pointerCount == 2) {
                        // 트랜스폼용 손가락 둘 중 하나가 떨어짐 — 남은 손가락 하나로 이동만 계속하되,
                        // 지금 위치를 새 기준점으로 다시 잡아야 다음 MOVE에서 안 튄다(캔버스 3손가락
                        // 스와이프 뒤 2손가락 팬으로 떨어질 때와 같은 이유).
                        selTransforming = false
                        val survivorIndex = if (e.actionIndex == 0) 1 else 0
                        prevSelX = e.getX(survivorIndex); prevSelY = e.getY(survivorIndex)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (movingSelection) commitMove() else if (lassoDrawing) commitLasso()
                    lassoDrawing = false
                    if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
                }
            }
            return true
        }
        // 페인트통은 여기서 따로 가로채지 않는다 — 일반 드로잉과 같은 흐름(아래 when)을 그대로 타되
        // beginStroke/strokeMove/endStroke 안에서 fillMode일 때만 다르게 동작하도록 분기한다. 그래야
        // 핀치줌(두 손가락)·멀티핑거 탭 제스처가 페인트통 선택 중에도 그대로 작동한다(예전엔 이 위치에서
        // 무조건 true를 반환해 다른 제스처를 전부 막고 있었음, 2026-08-20).
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val p = mapPoint(e.x, e.y); lx = p[0]; ly = p[1]; lt = now; smoothedSpeed = 0f
                downX = e.x; downY = e.y; strokeAt = now
                penPress = if (isPen(e, 0)) e.pressure else -1f
                if (!pageLoading) beginStroke(lx, ly)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (strokeStarted) discardStroke()   // 여러 손가락 동작이 시작되면 첫 손가락이 찍은 점을 지운다
                if (lassoDrawing) { lassoDrawing = false; lassoPath.reset(); invalidate() }
                if (fingers.phase == FingerGestures.Phase.IDLE) { startM.set(userM); startScale = userScale }
                measure(e)
                if (fingers.down(e.pointerCount, midAllX, midAllY, spreadAll, now)) {
                    userM.set(startM); userScale = startScale; clampAndRefresh()
                }
                prevDist = 0f
                removeCallbacks(holdCheck)
                if (fingers.phase == FingerGestures.Phase.WAIT) postDelayed(holdCheck, FingerGestures.HOLD_MS)
            }
            MotionEvent.ACTION_MOVE -> {
                val adjust = adjusting
                if (adjust != null) {
                    measure(e)
                    onAdjust?.invoke(adjust, adjust.pull(midAllX - adjustX, midAllY - adjustY) / (260f * density), false)
                } else if (fingers.phase != FingerGestures.Phase.IDLE && e.pointerCount >= 2) {
                    measure(e)
                    fingers.move(midAllX, midAllY, spreadAll, userScale > 1.02f)?.let { fire(it) }
                    pinch(e)
                } else if (strokeStarted) {
                    // 화면 터치 샘플링 주파수(보통 120Hz+)가 프레임 콜백 주기(보통 60Hz)보다 높으면
                    // 한 ACTION_MOVE에 여러 실제 터치 샘플이 배치로 묶여 도착한다 — e.x/e.y만 읽으면
                    // 중간 샘플들이 통째로 버려져서, 한 스텝에 더 큰 거리를 "뭉텅이"로 이동한 것처럼
                    // 찍힌다. historical point를 먼저 다 처리하고 마지막에 최신 좌표를 처리하면 실제
                    // 손가락 궤적에 더 가깝게 찍힌다(2026-08-28).
                    for (i in 0 until e.historySize) {
                        processMovePoint(e.getHistoricalX(i), e.getHistoricalY(i), e.getHistoricalEventTime(i), e.getHistoricalPressure(i))
                    }
                    processMovePoint(e.x, e.y, now, e.pressure)
                    // 묶여 온 점을 모두 그린 뒤 화면에는 한 번만 합친다.
                    compositePaint()
                    invalidate()
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                removeCallbacks(holdCheck)
                stopAdjust()
                fingers.up(e.pointerCount, now)?.let { fire(it) }
                prevDist = 0f
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(holdCheck)
                stopAdjust(); fingers.reset(); prevDist = 0f
                // 시스템이 터치를 가져가면(CANCEL) 손바닥이나 채우기처럼 뜻하지 않은 자국은 남기지 않는다.
                val stray = e.actionMasked == MotionEvent.ACTION_CANCEL &&
                    (filling || (penPress < 0f && (now - strokeAt < 600 || now - penSeen < 700)))
                if (strokeStarted) { if (stray) discardStroke() else endStroke() }
                if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
        }
        return true
    }

    /** 닿은 손가락 전체의 가운데와 벌어진 정도. */
    private fun measure(e: MotionEvent) {
        val n = e.pointerCount
        var x = 0f; var y = 0f
        for (i in 0 until n) { x += e.getX(i); y += e.getY(i) }
        midAllX = x / n; midAllY = y / n
        var away = 0f
        for (i in 0 until n) away += hypot(e.getX(i) - midAllX, e.getY(i) - midAllY)
        spreadAll = away * 2f / n
    }

    /** 두 손가락 확대·이동. 제스처인지 정해지기 전에는 기준점만 따라간다. */
    private fun pinch(e: MotionEvent) {
        val d = spacing(e); val mx = midX(e); val my = midY(e)
        if (fingers.phase == FingerGestures.Phase.CANVAS && prevDist > 0f) {
            // 화면 잠금: 확대·축소는 막되 두 손가락 이동(팬)은 그대로 허용한다.
            if (!locked) {
                var ds = d / prevDist
                val ns = (userScale * ds).coerceIn(MIN_SCALE, MAX_SCALE); ds = ns / userScale; userScale = ns
                userM.postScale(ds, ds, mx, my)
            }
            userM.postTranslate(mx - prevMidX, my - prevMidY)
            clampAndRefresh()
        }
        prevDist = d; prevMidX = mx; prevMidY = my
    }

    private fun fire(motion: GestureMotion) {
        val action = gestureFor(fingers.fingers, motion)
        when {
            action == GestureAction.NONE -> {}
            action == GestureAction.UNDO -> undo()
            action == GestureAction.REDO -> redo()
            action.adjusts -> if (action.fits(motion)) {
                adjusting = action; adjustX = midAllX; adjustY = midAllY
                onAdjust?.invoke(action, 0f, true)
            }
            else -> onGesture?.invoke(action)
        }
    }

    private fun stopAdjust() { if (adjusting != null) { adjusting = null; onAdjustEnd?.invoke() } }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun spacing(e: MotionEvent): Float = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
    private fun midX(e: MotionEvent): Float = (e.getX(0) + e.getX(1)) / 2f
    private fun midY(e: MotionEvent): Float = (e.getY(0) + e.getY(1)) / 2f
    private fun angleDeg(e: MotionEvent): Float =
        Math.toDegrees(atan2((e.getY(1) - e.getY(0)).toDouble(), (e.getX(1) - e.getX(0)).toDouble())).toFloat()

    /** Undo the in-progress stroke without recording it (used when a pinch takes over). Fill mode
     *  never pushed an undo snapshot or touched the canvas in the first place (see [beginStroke]),
     *  so there's nothing to undo here — just drop the pending tap. */
    private fun discardStroke() {
        if (filling) { strokeStarted = false; invalidate(); return }
        dirtyBounds()?.let { r -> base?.let { content?.drawBitmap(it, r, r, copyP) }; wipeStroke(r) }
        liveStroke = null; strokeStarted = false; dirtyRect = null; invalidate()
    }

    /** Samples the colour actually shown at a screen point: strokes first, then the paper texture underneath. */
    private fun pickColorAt(sx: Float, sy: Float): Int? {
        val p = mapPoint(sx, sy)
        val x = p[0].toInt(); val y = p[1].toInt()
        if (x !in 0 until cw || y !in 0 until ch) return null
        inkAt.eraseColor(0)
        Canvas(inkAt).let { c -> c.translate(-x.toFloat(), -y.toFloat()); drawLayers(c) }
        val px = inkAt.getPixel(0, 0); if (((px ushr 24) and 0xFF) > 10) return px or (0xFF shl 24)
        val paperBmp = paper ?: return 0xFFFBF6EA.toInt()
        val rotate = (paperBmp.width > paperBmp.height) != (cw > ch)
        val pw = if (rotate) paperBmp.height else paperBmp.width
        val ph = if (rotate) paperBmp.width else paperBmp.height
        val s = max(cw.toFloat() / pw, ch.toFloat() / ph)
        val m = Matrix()
        m.postTranslate(-paperBmp.width / 2f, -paperBmp.height / 2f)
        if (rotate) m.postRotate(90f)
        m.postScale(s, s)
        m.postTranslate(cw / 2f, ch / 2f)
        val im = Matrix(); if (!m.invert(im)) return 0xFFFBF6EA.toInt()
        val pt = floatArrayOf(x.toFloat(), y.toFloat()); im.mapPoints(pt)
        val ppx = pt[0].toInt().coerceIn(0, paperBmp.width - 1)
        val ppy = pt[1].toInt().coerceIn(0, paperBmp.height - 1)
        return paperBmp.getPixel(ppx, ppy) or (0xFF shl 24)
    }

    private val tmp = FloatArray(2)
    /** 스포이드가 모든 레이어를 합친 색을 읽는 한 점짜리 그림. */
    private val inkAt by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    private fun mapPoint(x: Float, y: Float): FloatArray { tmp[0] = x; tmp[1] = y; inv.mapPoints(tmp); return tmp }

    /** 라소 선택 영역만 선택 bounding box 크기로 잘라 내보낸다(투명 배경, 종이 없이 필기만 —
     *  exportContent()와 같은 소스인 contentBmp를 쓴다). [liftSelection]과 달리 원본 캔버스는 건드리지
     *  않는 non-destructive 내보내기라 "선택 영역 저장" 버튼에서 캔버스를 비우지 않고 그대로 쓸 수
     *  있다. 선택이 없으면 null. */
    fun exportSelection(): Bitmap? {
        val sp = selectionPath ?: return null
        val cb = contentBmp ?: return null
        val bounds = selectionRegion?.bounds ?: return null
        if (bounds.isEmpty) return null
        val out = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        oc.translate(-bounds.left.toFloat(), -bounds.top.toFloat())
        oc.save(); oc.clipPath(sp); oc.drawBitmap(cb, 0f, 0f, null); oc.restore()
        return out.upright(drawnTurn)
    }

    /** 선택 경로 안쪽 픽셀만 복사해 새 비트맵으로 떼어내고, 원본 캔버스에서는 그 자리를 지운다
     *  (드래그 중엔 이 떼어낸 비트맵을 화면 오프셋만큼 옮겨 그리다가, 손을 떼면 실제 위치에 합성). */
    private fun liftSelection(path: Path): Bitmap {
        baseStale = true
        val cb = contentBmp!!
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        oc.save(); oc.clipPath(path); oc.drawBitmap(cb, 0f, 0f, null); oc.restore()
        content?.let { c -> c.save(); c.clipPath(path); c.drawColor(0, PorterDuff.Mode.CLEAR); c.restore() }
        return out
    }

    /** 라소로 그린 경로를 닫고 선택 영역으로 확정 — 너무 작거나 자기 자신과 안 겹쳐 빈 영역이면
     *  선택 없이 취소된다. */
    private fun commitLasso() {
        lassoPath.close()
        val region = android.graphics.Region()
        val clip = android.graphics.Region(0, 0, cw, ch)
        val ok = region.setPath(lassoPath, clip)
        if (!ok || region.isEmpty) { lassoPath.reset(); return }
        selectionPath = Path(lassoPath)
        selectionRegion = region
        lassoPath.reset()
        selectionScreenAnchor()?.let { a -> onLassoSelectionChanged?.invoke(true, a[0], a[1]) }
        invalidate()
    }

    /** 드래그(+선택적 크기/회전)로 바뀐 선택을 실제 캔버스 픽셀에 합성하고, 선택 영역 자체도 새
     *  위치/모양으로 옮겨서 계속 선택된 상태를 유지한다(다시 드래그하거나 지우기를 바로 이어갈 수
     *  있게). onDraw의 미리보기와 정확히 같은 행렬(disp→selectionTransform→inv)을 써서 미리보기와
     *  최종 결과가 한 픽셀도 안 어긋난다. */
    private fun commitMove() {
        val sb = selectionBmp
        if (sb == null) { movingSelection = false; selTransforming = false; return }
        val m = Matrix(disp); m.postConcat(selectionTransform); m.postConcat(inv)
        baseStale = true; active?.changed = true
        content?.drawBitmap(sb, m, null)
        selectionPath?.transform(m)
        selectionPath?.let { sp -> selectionRegion = android.graphics.Region().apply { setPath(sp, android.graphics.Region(0, 0, cw, ch)) } }
        movingSelection = false; selTransforming = false; selectionTransform = Matrix(); selectionBmp = null
        redo.clear()
        selectionScreenAnchor()?.let { a -> onLassoSelectionChanged?.invoke(true, a[0], a[1]) }
        invalidate(); onStrokeEnd?.invoke()
    }

    /** 페인트통: 터치한 지점과 정확히 같은 색으로 이어진 영역 전체를 찾아 현재 색·불투명도로 단색
     *  채운다(스캔라인 방식 flood fill — 픽셀 하나하나가 아니라 가로줄 구간 단위로 채워서 큰
     *  캔버스에서도 감당할 수 있는 속도로 동작). */
    private fun floodFillAt(sx: Float, sy: Float) {
        val p = mapPoint(sx, sy)
        val x0 = p[0].toInt(); val y0 = p[1].toInt()
        if (x0 !in 0 until cw || y0 !in 0 until ch) return
        val bmp = contentBmp ?: return
        if (layers.size > 1) { fillAcrossLayers(bmp, x0, y0); return }
        val pixels = IntArray(cw * ch)
        bmp.getPixels(pixels, 0, cw, 0, 0, cw, ch)
        val target = pixels[y0 * cw + x0]
        val replacement = blendOver(target, color, opacity)
        if (target == replacement) return
        pushUndo()
        val filled = BooleanArray(cw * ch)
        scanlineFill(pixels, cw, ch, x0, y0, target, replacement, filled)
        bleedFillUnderEdges(pixels, cw, ch, filled, replacement)
        bmp.setPixels(pixels, 0, cw, 0, 0, cw, ch)
        redo.clear()
        invalidate()
        onStrokeEnd?.invoke()
    }

    /** 레이어가 여럿이면 보이는 그림 전체에서 칸을 찾고, 색은 고른 레이어에만 칠한다. 선을 다른 레이어에 그려도 칸대로 채워진다. */
    private fun fillAcrossLayers(bmp: Bitmap, x0: Int, y0: Int) {
        val seen = IntArray(cw * ch)
        val all = merged() ?: return
        all.getPixels(seen, 0, cw, 0, 0, cw, ch); all.recycle()
        val filled = BooleanArray(cw * ch)
        val target = seen[y0 * cw + x0]
        scanlineFill(seen, cw, ch, x0, y0, target, target.inv(), filled)
        pushUndo()
        val pixels = IntArray(cw * ch)
        bmp.getPixels(pixels, 0, cw, 0, 0, cw, ch)
        // 선의 흐린 가장자리에도 색을 깔아 실금을 없앤다. 칠하는 레이어가 선 아래면 그대로 깔고, 위면 선이 비치는 만큼만 칠한다.
        fillSpread(seen, cw, ch, filled) { i, edge ->
            val own = (pixels[i] ushr 24) / 255f
            pixels[i] = if (edge > 0f && own > 0f) blendOver(blendOver(0, color, opacity), pixels[i], own)
            else blendOver(pixels[i], color, if (edge == 0f || activeAt == 0) opacity else opacity * (1f - edge))
        }
        bmp.setPixels(pixels, 0, cw, 0, 0, cw, ch)
        redo.clear()
        invalidate()
        onStrokeEnd?.invoke()
    }

    /** 채우기 경계에 안티에일리어싱된 선(부분 투명 픽셀)이 있으면, 정확히 일치하는 색만 채우는
     *  스캔라인 채우기는 그 경계 픽셀들을 "다른 색"으로 보고 건너뛴다 — 그 결과 선과 채워진 면
     *  사이에 채워지지 않은 실핏줄/점이 남는다("선과 면 사이에 작은 점이 생김" 리포트, 2026-09-10).
     *  채워진 영역과 맞닿은, 아직 안 채워졌지만 알파가 0보다 큰 이웃 픽셀(=선의 안티에일리어싱
     *  경계)에는 채우기색을 그 픽셀 "밑에" 한 겹 더 깔아준다 — 선 자체는 그대로 위에 남아 보이고,
     *  그 아래로 비치던 빈틈만 채우기색으로 메워진다. 완전히 투명한(알파=0) 이웃은 절대 건드리지
     *  않는다 — 그건 선의 진짜 틈(채우기가 새는 곳)일 수 있는데, 그런 픽셀은 애초에 스캔라인
     *  채우기 단계에서 이미 연결된 영역으로 채워졌을 것이므로 여기 도달할 일이 없다. */
    private fun bleedFillUnderEdges(pixels: IntArray, w: Int, h: Int, filled: BooleanArray, replacement: Int) {
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (!filled[y * w + x]) continue
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = x + dx; val ny = y + dy
                        if (nx !in 0 until w || ny !in 0 until h) continue
                        val ni = ny * w + nx
                        if (filled[ni]) continue
                        val edge = pixels[ni]
                        val edgeAlpha = (edge ushr 24) and 0xFF
                        if (edgeAlpha == 0) continue
                        pixels[ni] = blendOver(replacement, edge, edgeAlpha / 255f)
                    }
                }
            }
        }
    }

    /** 표준 source-over 알파 합성 — [srcColor]를 [srcAlpha01](0~1) 불투명도로 [dst] 위에 얹는다. */
    private fun blendOver(dst: Int, srcColor: Int, srcAlpha01: Float): Int {
        val sa = srcAlpha01.coerceIn(0f, 1f)
        if (sa <= 0f) return dst
        val sr = (srcColor shr 16) and 0xFF; val sg = (srcColor shr 8) and 0xFF; val sb = srcColor and 0xFF
        val da = ((dst ushr 24) and 0xFF) / 255f
        val dr = (dst shr 16) and 0xFF; val dg = (dst shr 8) and 0xFF; val db = dst and 0xFF
        val outA = sa + da * (1f - sa)
        if (outA <= 0f) return 0
        val outR = ((sr * sa + dr * da * (1f - sa)) / outA).toInt().coerceIn(0, 255)
        val outG = ((sg * sa + dg * da * (1f - sa)) / outA).toInt().coerceIn(0, 255)
        val outB = ((sb * sa + db * da * (1f - sa)) / outA).toInt().coerceIn(0, 255)
        val outAi = (outA * 255f).toInt().coerceIn(0, 255)
        return (outAi shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    private fun scanlineFill(pixels: IntArray, w: Int, h: Int, x0: Int, y0: Int, target: Int, replacement: Int, filled: BooleanArray) {
        val stack = ArrayDeque<IntArray>()
        stack.addLast(intArrayOf(x0, y0))
        while (stack.isNotEmpty()) {
            val (sx, sy) = stack.removeLast()
            if (sx !in 0 until w || sy !in 0 until h) continue
            if (pixels[sy * w + sx] != target) continue
            var xl = sx
            while (xl - 1 >= 0 && pixels[sy * w + xl - 1] == target) xl--
            var xr = sx
            while (xr + 1 < w && pixels[sy * w + xr + 1] == target) xr++
            for (xx in xl..xr) { pixels[sy * w + xx] = replacement; filled[sy * w + xx] = true }
            if (sy - 1 >= 0) seedSpan(pixels, w, xl, xr, sy - 1, target, stack)
            if (sy + 1 < h) seedSpan(pixels, w, xl, xr, sy + 1, target, stack)
        }
    }

    private fun seedSpan(pixels: IntArray, w: Int, xl: Int, xr: Int, y: Int, target: Int, stack: ArrayDeque<IntArray>) {
        var x = xl
        while (x <= xr) {
            if (pixels[y * w + x] == target) {
                stack.addLast(intArrayOf(x, y))
                while (x <= xr && pixels[y * w + x] == target) x++
            } else x++
        }
    }

    /** 페인트통은 손을 뗄 때(endStroke) 딱 한 번만 채운다 — 눌렀다고 바로 칠하지 않는 이유는, 두
     *  손가락 핀치줌으로 이어질 수도 있는 손가락 하나짜리 터치를 다른 브러시들과 똑같이 "잠정적"으로
     *  다뤄야 두 번째 손가락이 닿을 때 discardStroke()로 조용히 취소되고 핀치줌이 정상 작동하기
     *  때문(예전엔 ACTION_DOWN에서 바로 채워서 핀치줌 등 다른 제스처를 아예 못 쓰게 막고 있었음,
     *  2026-08-20). undo 스냅샷도 여기서 남기지 않는다 — floodFillAt이 실제로 채울 때 자체적으로
     *  pushUndo()한다. */
    private fun beginStroke(x: Float, y: Float) {
        if (filling) { strokeStarted = true; return }
        strokePrep(); strokeStart(x, y); strokeStarted = true; invalidate()
    }
    private fun endStroke() {
        strokeStarted = false
        recordTurn(); active?.changed = true
        if (filling) { try { floodFillAt(downX, downY) } catch (_: OutOfMemoryError) { undo.clear(); redo.clear() }; return }   // floodFillAt이 자체적으로 pushUndo/redo.clear/invalidate/onStrokeEnd 처리
        liveStroke?.let { it.finish(); compositePaint(); liveStroke = null }
        commitStrokeUndo()
        dirtyBounds()?.let { r -> contentBmp?.let { baseLayer?.drawBitmap(it, r, r, copyP) }; wipeStroke(r) }
        dirtyRect = null
        redo.clear(); onStrokeEnd?.invoke(); invalidate()
    }
    private fun strokePrep() {
        if (baseStale) { contentBmp?.let { baseLayer?.drawBitmap(it, 0f, 0f, copyP) }; baseStale = false }
        dirtyRect = null
        liveStroke = null; paintFresh.setEmpty()
    }
    /** 이번 선이 바꾼 범위(캔버스 안쪽 px). 없으면 null. */
    private fun dirtyBounds(): Rect? {
        val d = dirtyRect ?: return null
        val r = Rect(floor(d.left).toInt(), floor(d.top).toInt(), ceil(d.right).toInt(), ceil(d.bottom).toInt())
        return if (r.intersect(0, 0, cw, ch) && !r.isEmpty) r else null
    }
    /** 다음 선을 위해 이번 선이 쓰던 자리를 비운다. */
    private fun wipeStroke(r: Rect) {
        strokeLayer?.let { it.save(); it.clipRect(r); it.drawColor(0, PorterDuff.Mode.CLEAR); it.restore() }
        for (y in r.top until r.bottom) cover.fill(0, y * cw + r.left, y * cw + r.right)
    }
    /** 수채화는 밑그림을 덮어 가리는 게 아니라 포토샵 Multiply처럼 아래 색을 어둡게 물들여야 한다는
     *  피드백(2026-09-09) — [content]는 투명 배경 잉크 레이어라(paper는 [onDraw]에서 따로 밑에
     *  깔림), 옛 [PorterDuffXfermode]의 MULTIPLY(프리멀티플라이드 알파라 dst가 투명하면 결과도
     *  통째로 투명해짐 — 빈 종이 위에 그으면 그림 자체가 사라짐)로는 못 만든다. [BlendMode]
     *  (API 29+)는 W3C 합성식(`Co = Cs·(1-αb) + Cb·(1-αs) + αs·αb·Multiply(Cb,Cs)`)이라 dst가
     *  비어 있으면 그냥 평범하게 보이고, dst에 기존 잉크가 있을 때만 곱연산으로 어두워진다 — 정확히
     *  원하는 동작. minSdk 24라 이 API가 없는 기기(< API 29)는 예전처럼 일반 블렌드로 그대로 둔다. */
    private fun composite() {
        val c = content ?: return; val b = base ?: return; val sb = strokeBmp ?: return
        c.drawColor(0, PorterDuff.Mode.CLEAR); c.drawBitmap(b, 0f, 0f, null)
        compositeP.alpha = (inkAlpha() * 255).toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            compositeP.blendMode = if (brush == BrushType.WATER || brush == BrushType.WATER_DRY) BlendMode.MULTIPLY else BlendMode.SRC_OVER
        }
        c.drawBitmap(sb, 0f, 0f, compositeP)
    }

    private fun startPaint(x: Float, y: Float) {
        val painted = { l: Int, t: Int, r: Int, b: Int ->
            paintFresh.union(l, t, r, b)
            val area = dirtyRect
            if (area == null) dirtyRect = RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
            else area.union(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
        }
        val width = strokeSize * scaleFor()
        val tip = TipLook.of(brush)
        liveStroke = (if (tip != null) TipStroke(tip, width, color, rnd.nextInt(), grainPx(), cover, paintBoard, painted)
        else PaintStroke(if (brush == BrushType.OIL) PaintLook.OIL else PaintLook.GOUACHE, width, color, rnd.nextInt(), paintBoard, painted))
            .apply { moveTo(x, y) }
    }

    /** [composite]를 새로 칠한 범위에서만 한다. */
    private fun compositePaint() {
        if (paintFresh.isEmpty) return
        content?.let { it.save(); it.clipRect(paintFresh); composite(); it.restore() }
        paintFresh.setEmpty()
    }

    /** 지우개 페인트에 현재 불투명도·블러를 반영 — DST_OUT이라 alpha가 낮을수록 덜 지워지고,
     *  eraserBlur가 0보다 크면 경계가 부드러워짐(선명하게 딱 잘리지 않음). */
    private fun applyEraseStyle(paint: Paint) {
        paint.alpha = (opacity.coerceIn(0f, 1f) * 255).toInt()
        paint.maskFilter = if (eraserBlur > 0f) BlurMaskFilter(eraserBlur, BlurMaskFilter.Blur.NORMAL) else null
    }

    // 지우개도 브러시들처럼 strokeSize에 배율을 곱한다 — 지우개는 BrushType이 아니라 별도 플래그라
    // scaleFor()의 when절에 못 넣고 여기 따로 둔다.
    private fun eraserDiameter() = strokeSize * EraserScale

    /** ACTION_MOVE 한 번에 실린 실제 터치 샘플 하나(historical 포함)를 처리 — 화면 좌표를 캔버스
     *  좌표로 바꾸고, 속도 EMA를 갱신한 뒤 strokeMove로 찍는다. */
    private fun processMovePoint(screenX: Float, screenY: Float, eventTimeMs: Long, pressure: Float) {
        if (penPress >= 0f) penPress += (pressure - penPress) * 0.5f
        val p = mapPoint(screenX, screenY); val rawX = p[0]; val rawY = p[1]
        val dd = hypot(rawX - lx, rawY - ly); val vRaw = dd / max(1L, eventTimeMs - lt)
        // 지수이동평균(EMA) — 0.35는 반응성:부드러움 비율. 올리면 순간속도에 더 민감하게
        // (더 소세지스럽게), 내리면 더 뭉근하게(더 느리게 두께가 따라옴) 반응한다.
        smoothedSpeed += (vRaw - smoothedSpeed) * 0.05f
        if (!filling && strokeErasing != effectiveErasing) { endStroke(); beginStroke(lx, ly) }
        strokeMove(lx, ly, rawX, rawY, smoothedSpeed); lx = rawX; ly = rawY; lt = eventTimeMs
    }

    /** 지우개가 실제로 지우는 반경(블러 여유 포함) — [markDirty]가 undo에 담을 영역을 계산할 때도 이
     *  값을 써서, eraserBlur로 부드러워진 가장자리까지 undo 패치에 확실히 포함되게 한다. */
    private fun eraserDirtyRadius() = max(1f, eraserDiameter() / 2f) + eraserBlur * 2f

    private fun strokeStart(x: Float, y: Float) {
        strokeErasing = effectiveErasing
        when {
            effectiveErasing -> {
                applyEraseStyle(eraseFill); content?.drawCircle(x, y, max(1f, eraserDiameter() / 2f), eraseFill)
                markDirty(x, y, eraserDirtyRadius())
            }
            else -> startPaint(x, y)
        }
    }
    private fun strokeMove(x0: Float, y0: Float, x1: Float, y1: Float, speed: Float) {
        if (filling) return   // 페인트통은 드래그로 아무것도 안 그림 — 손을 뗄 때 endStroke에서 한 번만 채운다.
        when {
            effectiveErasing -> {
                eraseStroke.strokeWidth = max(1f, eraserDiameter())
                applyEraseStyle(eraseStroke)
                content?.drawLine(x0, y0, x1, y1, eraseStroke)
                markDirty(x1, y1, eraserDirtyRadius())
            }
            brush == BrushType.BALL -> liveStroke?.lineTo(x1, y1)
            // S펜은 누르는 힘이 굵기를 정한다.
            penPress >= 0f -> liveStroke?.lineTo(x1, y1, pressWidth(penPress))
            // 만년필은 빠르게 그을수록 가늘어진다. speed는 캔버스 px/ms.
            brush == BrushType.PEN -> liveStroke?.lineTo(x1, y1, 1 - minOf(0.65f, speed * 0.2f))
            brush == BrushType.CRAYON -> liveStroke?.lineTo(x1, y1, 1 - minOf(0.3f, speed * 0.04f))
            // 수채화는 붓끝이 들리듯 조금만 가늘어진다.
            brush == BrushType.WATER || brush == BrushType.WATER_DRY -> liveStroke?.lineTo(x1, y1, 1 - minOf(0.4f, speed * 0.08f))
            else -> liveStroke?.lineTo(x1, y1)
        }
    }

    private fun scaleFor(): Float = when (brush) {
        BrushType.BALL -> 1f; BrushType.PEN -> 1f; BrushType.CRAYON -> 2f; BrushType.WATER -> 6f; BrushType.WATER_DRY -> 6f; BrushType.INK -> 2f
        BrushType.GOUACHE -> 2f; BrushType.OIL -> 2f
    }
    private val EraserScale = 2f

    // 어두운 색을 낮은 불투명도로 그리면, 슬라이더 숫자(선형 알파)만큼 옅어 보이지 않는다는 피드백
    // (2026-09-08) — 흰 종이 위 검정 잉크 50%는 산술적으로 정확히 RGB 128이지만, 사람 눈에는 그보다
    // 훨씬 안 옅어 보인다. 표시되는 슬라이더 숫자(0~100%)는 그대로 선형으로 두고, 실제로 그릴 때 쓰는
    // 알파만 감마 보정해 체감과 맞춘다 — 지우개(applyEraseStyle)는 대상이 아니다(이건 잉크 농도가
    // 아니라 얼마나 지울지의 개념이라 이번 피드백과 무관).
    private val InkOpacityGamma = 1.6f
    private fun inkAlpha(): Float = opacity.coerceIn(0f, 1f).pow(InkOpacityGamma)

    /** Canvas px per screen px — grains scale by this so they stay visible when the canvas (e.g. A4)
     *  is much larger than the view it's shown in (like a small split pane). */
    private fun grainPx() = (1f / fitScale).coerceIn(1f, 5f)
}
