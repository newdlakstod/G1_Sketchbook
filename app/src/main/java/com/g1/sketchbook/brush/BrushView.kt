package com.g1.sketchbook.brush

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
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
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.g1.sketchbook.ui.theme.Dimens
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import java.nio.ByteBuffer

enum class BrushType { PEN, PENCIL, CRAYON, WATER, LITHO_ROUGH, LITHO_WET, GOUACHE, OIL }

/** Action a gesture can trigger — mapped per-gesture in Settings, off (NONE) by default. */
enum class GestureAction { NONE, UNDO, REDO, EYEDROP, TOGGLE_TOOLBARS }

/**
 * Fixed-resolution canvas: strokes are drawn into bitmaps sized to the sketchbook's own pixel
 * dimensions (independent of screen). The content is then fit into the view (with an optional 90°
 * rotation) via a display matrix, and touches are mapped back through its inverse — so every visible
 * part of the paper is drawable, at any screen size, and saves come out at full resolution.
 *
 * One finger draws; two fingers pinch to zoom and pan. (Multi-finger undo/redo was removed.)
 */
class BrushView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var brush = BrushType.PEN
        set(value) {
            // 종이 결은 처음 한 번만 만든다 — 첫 선이 멈칫하지 않게 붓을 고를 때 뒤에서 미리 해 둔다.
            if (value != field && (value == BrushType.GOUACHE || value == BrushType.OIL)) kotlin.concurrent.thread { PaintNoise.prepare() }
            field = value
        }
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

    // Gesture shortcuts (configured in Settings; NONE = off, so behaviour is unchanged until opted in).
    var twoFingerTapAction = GestureAction.NONE
    var threeFingerTapAction = GestureAction.NONE
    var longPressAction = GestureAction.NONE
    /** Fires continuously while an armed eyedropper drag is in progress: sampled colour + screen pos,
     *  for a floating preview bubble the caller can render (no colour change until release). */
    var onEyedropPreview: ((Int, Float, Float) -> Unit)? = null
    /** Final colour pick on release. */
    var onEyedrop: ((Int) -> Unit)? = null
    /** Armed drag was released outside the canvas / cancelled — caller should hide its preview bubble. */
    var onEyedropCancel: (() -> Unit)? = null
    /** GestureAction.TOGGLE_TOOLBARS fired — caller toggles its own floating toolbars' collapsed
     *  state (BrushView has no notion of them, just relays the gesture). */
    var onToggleToolbars: (() -> Unit)? = null
    /** Fires once per three-finger horizontal swipe past the threshold: +1 = next page, -1 = previous.
     *  Purely a signal (no built-in animation) — the caller just calls goTo(page±dir) instantly. Two
     *  fingers still pinch-zoom/pan as before; a third finger switches that gesture to page-turning
     *  instead, so the two never fight over the same drag. */
    var onThreeFingerSwipe: ((Int) -> Unit)? = null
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
    private var contentBmp: Bitmap? = null
    private var content: Canvas? = null
    private var strokeBmp: Bitmap? = null
    private var strokeLayer: Canvas? = null
    private var base: Bitmap? = null
    private var pendingContent: Bitmap? = null

    /** [rect] is in canvas px, already clamped to the canvas bounds. Undo used to snapshot the
     *  *entire* canvas on every single stroke (via [pushUndo]) — on a large canvas (A3 200dpi caps
     *  at 3308×3308px, ~44MB/snapshot) that's a heavy synchronous bitmap copy on every stroke start,
     *  and with up to MAX_UNDO of them alive it's real GC pressure that gets worse the more you draw
     *  in one sitting ("선 많이 그으면 렉" report, 2026-09-09). A regular stroke only ever touches a
     *  small part of the canvas, so [commitStrokeUndo] now stores just that touched rect instead —
     *  see [dirtyRect]/[markDirty]. The rare whole-canvas ops (clear, lasso move/delete, flood fill)
     *  still use [pushUndo]'s full-canvas rect; they're infrequent enough that it doesn't matter. */
    private data class UndoEntry(val patch: Bitmap, val rect: Rect)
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
    private val MAX_UNDO = 19          // kept snapshots; +1 (the live state) = 20 undoable steps
    private val LONG_PRESS_MS = 500L
    private val TAP_WINDOW_MS = 300L

    private val userM = Matrix()              // view-space pinch zoom/pan on top of the fit
    private var userScale = 1f                // total user zoom (1 = fit, capped at 5)
    private var pinching = false
    private var prevDist = 0f
    private var prevMidX = 0f; private var prevMidY = 0f
    // When a finger lifts but 2+ remain (e.g. releasing the 3rd finger after a page-turn swipe),
    // Android reassigns pointer indices 0/1 to whichever fingers are left — spacing()/midX()/midY()
    // always read those indices, so prevDist/prevMidX/prevMidY (last computed against the *old*
    // index assignment) no longer describe the same two fingers. Left as-is, the next MOVE event
    // diffs against that stale point and applies a sudden, spurious pan/zoom jump. This flag tells
    // the next MOVE to just re-baseline instead of diffing.
    private var resyncPinchBaseline = false

    // Multi-finger tap detection (2/3-finger tap gestures) — tracked alongside the pinch above,
    // but harmless no-ops while both tap actions are GestureAction.NONE (the default).
    private val tapSlopPx = 24f * resources.displayMetrics.density
    private var multiDownTime = 0L
    private var multiDownCount = 0
    private var multiStartMidX = 0f; private var multiStartMidY = 0f
    private var multiStartDist = 0f
    private var multiMoved = false
    private var multiTapFired = false
    private var threeFingerSwipeFired = false
    private val pageSwipeThresholdPx = 72f * resources.displayMetrics.density

    // Long-press detection — a stroke always starts on ACTION_DOWN (so a plain tap still draws a
    // dot); if the finger sits still past LONG_PRESS_MS without lifting, we undo that tentative dot
    // and fire the mapped gesture instead. Also a no-op while longPressAction is NONE.
    private var longPressPending = false
    private var downX = 0f; private var downY = 0f
    private val longPressRunnable = Runnable {
        if (longPressPending && strokeStarted && !pinching) {
            longPressPending = false
            discardStroke()
            if (longPressAction == GestureAction.EYEDROP) {
                // Hand off to the same press-drag-release flow the toolbar eyedropper uses, instead
                // of firing blind — the finger is still down, so this shows the floating colour
                // preview immediately and only commits when the finger lifts.
                eyedropDragging = true
                pickColorAt(downX, downY)?.let { c -> onEyedropPreview?.invoke(c, downX, downY) }
            } else {
                runGesture(longPressAction, downX, downY)
            }
        }
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    // DST_OUT(CLEAR 아님)이라 paint.alpha가 실제로 "얼마나 지울지"에 반영됨(불투명도) — CLEAR는 항상
    // 완전히 지워서 알파값을 무시하기 때문에 바꿈. 블러(eraserBlur)는 stroke마다 maskFilter로 적용.
    private val eraseStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val eraseFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val compositeP = Paint()
    private val paperPaint = Paint(Paint.FILTER_BITMAP_FLAG)   // smooth, full-quality paper scaling
    private val paperM = Matrix()                              // places/rotates the paper texture to cover the page
    private val teacherOverlayPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 128 }
    private val pageEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1f * resources.displayMetrics.density; color = 0x2E000000
    }
    private val pageRect = RectF()
    private val path = Path()
    private val rnd = Random(7)

    // 리소 브러시(거친/젖은) 전용 질감 타일 — 인스턴스당 한 번만 만들어 재사용한다. 시드는
    // 세션마다 새로 뽑되(기기 간·재실행 간 동일함은 요구 안 됨), 한 번 뽑으면 이 BrushView가
    // 살아있는 동안 고정이라 캔버스 위 같은 자리를 두 번 칠하면 항상 같은 무늬가 겹쳐 보인다
    // ("리소그래피 판" 느낌, 2026-09-17).
    private val lithoRoughSeed = Random.nextLong()
    private val lithoWetSeed = Random.nextLong()
    private val LithoTileSize = 256
    private val LithoWetBlurRadius = 8

    /** 극단적 저메모리로 타일 생성(`Bitmap.createBitmap`)이 실패하면 null — 이 경우 스탬프
     *  함수가 셰이더 없는 단색 채우기로 대체한다. */
    private val lithoRoughTile: Bitmap? by lazy { runCatching { grainBitmap(lithoRoughSeed, 0) }.getOrNull() }
    private val lithoWetTile: Bitmap? by lazy { runCatching { grainBitmap(lithoWetSeed, LithoWetBlurRadius) }.getOrNull() }

    private fun grainBitmap(seed: Long, blurRadius: Int): Bitmap {
        val bytes = generateGrainTexture(LithoTileSize, seed, blurRadius)
        val bmp = Bitmap.createBitmap(LithoTileSize, LithoTileSize, Bitmap.Config.ALPHA_8)
        bmp.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        return bmp
    }

    // 현재 색으로 입힌 셰이더 Paint 캐시 — color가 바뀔 때만 다시 만든다(256x256 비트맵이라
    // 매번 새로 만들어도 가볍지만, 스탬프마다 다시 만들 이유는 없음).
    private var lithoRoughPaint: Paint? = null
    private var lithoRoughPaintColor = 0
    private var lithoWetPaint: Paint? = null
    private var lithoWetPaintColor = 0

    /** [tile](ALPHA_8, 흑백 질감)을 지금 [color]로 입힌 뒤 반복 타일링 셰이더를 건 Paint를
     *  새로 만든다 — ALPHA_8 비트맵을 그리면 Paint의 색이 RGB로, 비트맵의 알파가 마스크로
     *  쓰이는 표준 동작을 이용한다. */
    private fun shaderPaintFor(tile: Bitmap): Paint {
        val colored = Bitmap.createBitmap(tile.width, tile.height, Bitmap.Config.ARGB_8888)
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = this@BrushView.color or (0xFF shl 24) }
        Canvas(colored).drawBitmap(tile, 0f, 0f, tintPaint)
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = BitmapShader(colored, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
    }

    // 물감 붓(과슈, 유화)으로 긋고 있는 선. 선은 strokeBmp에 쌓고, 새로 칠한 범위([paintFresh])만 화면 그림에 합친다.
    private var paintStroke: PaintStroke? = null
    private val paintFresh = Rect()
    private val paintBoard = object : PixelBoard {
        override val width get() = cw
        override val height get() = ch
        override fun read(into: IntArray, left: Int, top: Int, w: Int, h: Int) { strokeBmp?.getPixels(into, 0, w, left, top, w, h) }
        override fun write(from: IntArray, left: Int, top: Int, w: Int, h: Int) { strokeBmp?.setPixels(from, 0, w, left, top, w, h) }
    }

    private var strokeStarted = false
    private var acc = 0f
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
        if (nw == cw && nh == ch && contentBmp != null) return
        cw = nw; ch = nh
        contentBmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        content = Canvas(contentBmp!!)
        pendingContent?.let { content!!.drawBitmap(it, null, RectF(0f, 0f, cw.toFloat(), ch.toFloat()), null); pendingContent = null }
        strokeBmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888); strokeLayer = Canvas(strokeBmp!!)
        undo.clear(); redo.clear()
        clearSelection()
        resetZoom(); computeDisplay(); invalidate()
    }

    private fun resetZoom() { userM.reset(); userScale = 1f; pinching = false; prevDist = 0f }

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

    override fun onDraw(c: Canvas) {
        val cb = contentBmp ?: return
        c.save(); c.concat(disp)
        // Cover-fit paper can overshoot the page rect on one axis; clip so it never spills onto the
        // surrounding zoomed-out workspace (only the canvas-sized area should ever show the texture).
        c.clipRect(0f, 0f, cw.toFloat(), ch.toFloat())
        drawPaper(c)
        c.drawBitmap(cb, 0f, 0f, null)
        teacherOverlay?.let { c.drawBitmap(it, null, RectF(0f, 0f, cw.toFloat(), ch.toFloat()), teacherOverlayPaint) }
        if (movingSelection) {
            selectionBmp?.let { sb ->
                // disp → selectionTransform(화면좌표 델타) → inv, 세 개를 이어붙여 원본 비트맵의
                // 캔버스좌표를 "지금 보이는 자리"의 캔버스좌표로 바꾼다(이 c는 이미 disp가 concat된
                // 상태라 drawBitmap(bitmap, matrix, ..)의 matrix는 그 위에 추가로 적용됨).
                val m = Matrix(disp); m.postConcat(selectionTransform); m.postConcat(inv)
                c.drawBitmap(sb, m, null)
            }
        }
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

    fun clearCanvas() { pushUndo(); redo.clear(); clearSelection(); content?.drawColor(0, PorterDuff.Mode.CLEAR); invalidate() }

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
        cropContent(e.rect)?.let { patch -> pushTo(redo, UndoEntry(patch, e.rect)) }
        restore(e); invalidate(); onStrokeEnd?.invoke()
    }
    fun redo() {
        val e = redo.removeLastOrNull() ?: return
        cropContent(e.rect)?.let { patch -> pushTo(undo, UndoEntry(patch, e.rect)) }
        restore(e); invalidate(); onStrokeEnd?.invoke()
    }
    /** Clears+redraws only [e]'s rect — a whole-canvas entry (rect = full canvas, from [pushUndo])
     *  still works, since clipping to the full canvas rect is a no-op. */
    private fun restore(e: UndoEntry) {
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
        val cb = contentBmp ?: return
        pushTo(undo, UndoEntry(cb.copy(Bitmap.Config.ARGB_8888, false), Rect(0, 0, cw, ch)))
    }
    /** Called once per committed stroke (from [endStroke], before [base] is cleared) — crops the
     *  pre-stroke pixels out of [base] within [dirtyRect] instead of snapshotting the whole canvas. */
    private fun commitStrokeUndo() {
        val b = base ?: return
        val dr = dirtyRect ?: return
        val r = Rect(floor(dr.left).toInt(), floor(dr.top).toInt(), ceil(dr.right).toInt(), ceil(dr.bottom).toInt())
        if (!r.intersect(0, 0, cw, ch) || r.width() <= 0 || r.height() <= 0) return
        pushTo(undo, UndoEntry(Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height()), r))
    }

    fun loadContent(saved: Bitmap?) {
        undo.clear(); redo.clear()
        clearSelection()
        val c = content
        if (c != null && cw > 0) {
            c.drawColor(0, PorterDuff.Mode.CLEAR)
            saved?.let { c.drawBitmap(it, null, RectF(0f, 0f, cw.toFloat(), ch.toFloat()), null) }
            invalidate()
        } else pendingContent = saved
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
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); drawPaper(c)
        val paperBlend = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Paint().apply { blendMode = BlendMode.MULTIPLY } else null
        contentBmp?.let { c.drawBitmap(it, 0f, 0f, paperBlend) }
        return out
    }

    /** Just the strokes (no paper) — the right thing to persist for a page you'll reload into the editor. */
    fun exportContent(): Bitmap? = contentBmp?.copy(Bitmap.Config.ARGB_8888, false)

    // ---- touch (one finger draws, two fingers pinch-zoom/pan) ----
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!drawEnabled) return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN) onTouchDown?.invoke()
        // 지금 어떤 모드(브러시/올가미/채우기/스포이드)든 상관없이 버튼 눌림/뗌 변화만 먼저 감지 —
        // 아래 모드별 분기와 완전히 독립적이라 어느 도구를 쓰던 중이었어도 정확히 반영된다.
        // BUTTON_SECONDARY도 같이 본다 — S펜 사이드 버튼이 기기/OS 버전에 따라 표준
        // BUTTON_STYLUS_PRIMARY가 아니라 마우스 우클릭과 같은 BUTTON_SECONDARY 비트로 들어오는
        // 경우가 실사용에서 흔해서("S펜 버튼 지우개 작동 안 함" 리포트, 2026-08-30), 둘 중 하나만
        // 켜져 있어도 눌린 것으로 인정한다.
        val stylusButtonNow = e.isButtonPressed(MotionEvent.BUTTON_STYLUS_PRIMARY) ||
            e.isButtonPressed(MotionEvent.BUTTON_SECONDARY)
        if (stylusButtonNow != stylusButtonDown) {
            stylusButtonDown = stylusButtonNow
            onStylusButtonChanged?.invoke(stylusButtonNow)
        }
        // SystemClock.uptimeMillis()를 쓴다 — MotionEvent.getEventTime()/getHistoricalEventTime()이
        // 이 시계 기준이라, 아래(스무딩 브러시) historical point 처리에서 실제 이벤트 시각과 맞아떨어지게
        // 하려면 여기 lt/now도 반드시 같은 시계여야 한다(System.currentTimeMillis()와 섞으면 dt가
        // 완전히 틀어짐).
        val now = SystemClock.uptimeMillis()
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
        if (lassoMode) {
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
                pinching = false
                val p = mapPoint(e.x, e.y); acc = 0f; lx = p[0]; ly = p[1]; lt = now; smoothedSpeed = 0f
                downX = e.x; downY = e.y
                beginStroke(lx, ly)
                if (longPressAction != GestureAction.NONE) {
                    longPressPending = true
                    postDelayed(longPressRunnable, LONG_PRESS_MS)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (longPressPending) { longPressPending = false; removeCallbacks(longPressRunnable) }
                if (e.pointerCount == 2) {
                    if (strokeStarted) discardStroke()   // don't leave a stray dot when zoom begins
                    pinching = true
                    prevDist = spacing(e); prevMidX = midX(e); prevMidY = midY(e)
                    multiStartDist = prevDist; multiStartMidX = prevMidX; multiStartMidY = prevMidY
                    multiDownTime = now; multiDownCount = 2; multiMoved = false; multiTapFired = false
                } else if (e.pointerCount == 3) {
                    // 3번째 손가락이 닿은 시점을 스와이프 기준점으로 다시 잡는다 — 2손가락 핀치 중
                    // 3번째가 얹히는 경우에도 페이지 넘기기 판정이 그 순간부터 새로 시작되도록.
                    multiStartMidX = midX(e); multiStartMidY = midY(e)
                    multiDownTime = now; multiDownCount = 3; multiMoved = false; multiTapFired = false
                    threeFingerSwipeFired = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (pinching) {
                    // Pinch/pan math always reads the first two pointers (spacing/midX/midY use
                    // index 0/1), regardless of whether a 3rd finger is also down.
                    val d = spacing(e); val mx = midX(e); val my = midY(e)
                    if (resyncPinchBaseline) {
                        resyncPinchBaseline = false
                        prevDist = d; prevMidX = mx; prevMidY = my
                        multiMoved = false
                    }
                    if (!multiMoved && (hypot(mx - multiStartMidX, my - multiStartMidY) > tapSlopPx ||
                            kotlin.math.abs(d - multiStartDist) > tapSlopPx)) multiMoved = true
                    if (e.pointerCount == 3) {
                        // 3손가락 스와이프 = 페이지 넘기기. 핀치/팬과는 완전히 분리된 제스처라, 3번째
                        // 손가락이 있는 동안은 확대/이동을 전혀 적용하지 않고 스와이프 판정만 한다
                        // (같은 드래그가 캔버스도 밀고 페이지도 넘기면 둘 다 어색해짐).
                        if (!threeFingerSwipeFired) {
                            val dx = mx - multiStartMidX; val dy = my - multiStartMidY
                            if (kotlin.math.abs(dx) > pageSwipeThresholdPx && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.5f) {
                                threeFingerSwipeFired = true
                                onThreeFingerSwipe?.invoke(if (dx < 0f) 1 else -1)
                            }
                        }
                    } else if (e.pointerCount == 2) {
                        // Only apply the pinch/pan transform once we're sure this isn't a tap (past
                        // slop) — otherwise the tiny natural hand tremor of placing/lifting fingers for
                        // a tap gesture (e.g. redo) nudges the canvas by a stray pixel or two every time.
                        if (multiMoved && prevDist > 0f) {
                            // 화면 잠금: 확대·축소는 막되 두 손가락 이동(팬)은 그대로 허용한다.
                            if (!locked) {
                                var ds = d / prevDist
                                val ns = (userScale * ds).coerceIn(MIN_SCALE, MAX_SCALE); ds = ns / userScale; userScale = ns
                                userM.postScale(ds, ds, mx, my)
                            }
                            userM.postTranslate(mx - prevMidX, my - prevMidY)
                            clampAndRefresh()
                        }
                    }
                    prevDist = d; prevMidX = mx; prevMidY = my
                } else if (strokeStarted && !pinching) {
                    // 화면 터치 샘플링 주파수(보통 120Hz+)가 프레임 콜백 주기(보통 60Hz)보다 높으면
                    // 한 ACTION_MOVE에 여러 실제 터치 샘플이 배치로 묶여 도착한다 — e.x/e.y만 읽으면
                    // 중간 샘플들이 통째로 버려져서, 한 스텝에 더 큰 거리를 "뭉텅이"로 이동한 것처럼
                    // 찍힌다. historical point를 먼저 다 처리하고 마지막에 최신 좌표를 처리하면 실제
                    // 손가락 궤적에 더 가깝게 찍힌다(2026-08-28).
                    for (i in 0 until e.historySize) {
                        processMovePoint(e.getHistoricalX(i), e.getHistoricalY(i), e.getHistoricalEventTime(i))
                    }
                    processMovePoint(e.x, e.y, now)
                    // PEN/WATER는 strokeMove 안에서 매번 composite()(전체 캔버스 clear + 비트맵 2장
                    // drawBitmap)를 불렀었는데, 태블릿/S펜처럼 historySize가 큰 기기에서는 ACTION_MOVE
                    // 한 번에 그 무거운 composite()가 historySize+1번 반복되어 워터브러시 렉의 주범이었다
                    // (2026-08-30, "태블릿에서 수채화 브러쉬 렉이 너무 심함" 리포트로 확인). 스탬프는
                    // strokeMove 안에서 그대로 다 찍되, 화면에 보여주는 composite()는 이 배치 전체가
                    // 끝난 뒤 딱 한 번만 부른다 — 최종적으로 그려지는 픽셀은 동일하고, 중간 프레임을
                    // 안 보여주는 것뿐이라 시각적 차이는 없다.
                    if (strokeStarted && (brush == BrushType.PEN || brush == BrushType.WATER) && !effectiveErasing) composite()
                    compositePaint()
                    invalidate()
                    if (longPressPending && hypot(e.x - downX, e.y - downY) > tapSlopPx) {
                        longPressPending = false; removeCallbacks(longPressRunnable)
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (!multiMoved && !multiTapFired && multiDownCount > 0 && multiDownCount == e.pointerCount &&
                    (now - multiDownTime) < TAP_WINDOW_MS) {
                    val action = when (multiDownCount) { 2 -> twoFingerTapAction; 3 -> threeFingerTapAction; else -> GestureAction.NONE }
                    if (action != GestureAction.NONE) { runGesture(action, multiStartMidX, multiStartMidY); multiTapFired = true }
                }
                // Dropping back to one finger ends the pinch; the leftover finger must not start
                // a stray stroke, so we just clear pinch state (a fresh DOWN will draw next).
                if (e.pointerCount <= 2) {
                    pinching = false; prevDist = 0f
                } else {
                    // Still 2+ fingers left (e.g. 3 -> 2 after a page-turn swipe) — the survivors'
                    // pointer indices are about to be reassigned, so force the next MOVE to
                    // re-baseline instead of jumping (see resyncPinchBaseline's doc comment).
                    resyncPinchBaseline = true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (longPressPending) { longPressPending = false; removeCallbacks(longPressRunnable) }
                if (strokeStarted) endStroke()
                pinching = false; prevDist = 0f; multiDownCount = 0
                if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
        }
        return true
    }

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
        if (fillMode) { strokeStarted = false; invalidate(); return }
        base?.let { b -> content?.let { it.drawColor(0, PorterDuff.Mode.CLEAR); it.drawBitmap(b, 0f, 0f, null) } }
        strokeStarted = false; base = null; dirtyRect = null; invalidate()
    }

    /** [dir] is only meaningful for PAGE_TURN (a tap gesture has no direction, so it defaults to
     *  advancing forward); other actions ignore it. */
    private fun runGesture(action: GestureAction, sx: Float, sy: Float) {
        when (action) {
            GestureAction.UNDO -> undo()
            GestureAction.REDO -> redo()
            GestureAction.EYEDROP -> pickColorAt(sx, sy)?.let { c -> color = c; onEyedrop?.invoke(c) }
            GestureAction.TOGGLE_TOOLBARS -> onToggleToolbars?.invoke()
            GestureAction.NONE -> {}
        }
    }

    /** Samples the colour actually shown at a screen point: strokes first, then the paper texture underneath. */
    private fun pickColorAt(sx: Float, sy: Float): Int? {
        val p = mapPoint(sx, sy)
        val x = p[0].toInt(); val y = p[1].toInt()
        if (x !in 0 until cw || y !in 0 until ch) return null
        contentBmp?.let { cb -> val px = cb.getPixel(x, y); if (((px ushr 24) and 0xFF) > 10) return px or (0xFF shl 24) }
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
        val px = pt[0].toInt().coerceIn(0, paperBmp.width - 1)
        val py = pt[1].toInt().coerceIn(0, paperBmp.height - 1)
        return paperBmp.getPixel(px, py) or (0xFF shl 24)
    }

    private val tmp = FloatArray(2)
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
        return out
    }

    /** 선택 경로 안쪽 픽셀만 복사해 새 비트맵으로 떼어내고, 원본 캔버스에서는 그 자리를 지운다
     *  (드래그 중엔 이 떼어낸 비트맵을 화면 오프셋만큼 옮겨 그리다가, 손을 떼면 실제 위치에 합성). */
    private fun liftSelection(path: Path): Bitmap {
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
        if (fillMode) { strokeStarted = true; return }
        strokePrep(); strokeStart(x, y); strokeStarted = true; invalidate()
    }
    private fun endStroke() {
        strokeStarted = false
        if (fillMode) { base = null; floodFillAt(downX, downY); return }   // floodFillAt이 자체적으로 pushUndo/redo.clear/invalidate/onStrokeEnd 처리
        paintStroke?.let { it.finish(); if (brush == BrushType.OIL) dropPaintShadow(); compositePaint(); paintStroke = null }
        commitStrokeUndo(); base = null
        redo.clear(); onStrokeEnd?.invoke(); invalidate()
    }
    private fun strokePrep() {
        strokeLayer?.drawColor(0, PorterDuff.Mode.CLEAR)
        base = contentBmp?.copy(Bitmap.Config.ARGB_8888, false)
        dirtyRect = null
        paintStroke = null; paintFresh.setEmpty()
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
            compositeP.blendMode = if (brush == BrushType.WATER) BlendMode.MULTIPLY else BlendMode.SRC_OVER
        }
        c.drawBitmap(sb, 0f, 0f, compositeP)
    }

    private fun startPaint(x: Float, y: Float) {
        val look = if (brush == BrushType.OIL) PaintLook.OIL else PaintLook.GOUACHE
        paintStroke = PaintStroke(look, strokeSize * scaleFor(), color, rnd.nextInt(), paintBoard) { l, t, r, b ->
            paintFresh.union(l, t, r, b)
            val area = dirtyRect
            if (area == null) dirtyRect = RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
            else area.union(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
        }.apply { moveTo(x, y) }
    }

    /** 방금 그은 유화 선 뒤에 그림자를 깐다. 긋는 동안이 아니라 손을 뗄 때 선이 지나간 범위에서만 한 번 한다. */
    private fun dropPaintShadow() {
        val sb = strokeBmp ?: return
        val layer = strokeLayer ?: return
        val area = dirtyRect ?: return
        val reach = PaintShadow.reach(strokeSize * scaleFor())
        area.right += reach + 1f; area.bottom += reach + 1f
        val r = Rect(floor(area.left).toInt(), floor(area.top).toInt(), ceil(area.right).toInt(), ceil(area.bottom).toInt())
        if (!r.intersect(0, 0, cw, ch)) return
        val shape = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ALPHA_8)
        Canvas(shape).drawBitmap(sb, -r.left.toFloat(), -r.top.toFloat(), null)
        PaintShadow.steps.forEach { (far, alpha) ->
            shadowP.color = (alpha shl 24) or PaintShadow.COLOR
            layer.drawBitmap(shape, r.left + reach * far, r.top + reach * far, shadowP)
        }
        shape.recycle()
        paintFresh.union(r)
    }
    private val shadowP = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER) }

    /** [composite]와 같지만 물감 붓이 새로 칠한 범위만 다시 합친다. */
    private fun compositePaint() {
        if (paintFresh.isEmpty) return
        content?.let { it.save(); it.clipRect(paintFresh); composite(); it.restore() }
        paintFresh.setEmpty()
    }

    private fun r0() = strokeSize / 2f   // base radius in canvas px — already canvas-px, no fitScale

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
    private fun processMovePoint(screenX: Float, screenY: Float, eventTimeMs: Long) {
        val p = mapPoint(screenX, screenY); val rawX = p[0]; val rawY = p[1]
        val dd = hypot(rawX - lx, rawY - ly); val vRaw = dd / max(1L, eventTimeMs - lt)
        // 지수이동평균(EMA) — 0.35는 반응성:부드러움 비율. 올리면 순간속도에 더 민감하게
        // (더 소세지스럽게), 내리면 더 뭉근하게(더 느리게 두께가 따라옴) 반응한다.
        smoothedSpeed += (vRaw - smoothedSpeed) * 0.05f
        strokeMove(lx, ly, rawX, rawY, smoothedSpeed); lx = rawX; ly = rawY; lt = eventTimeMs
    }

    /** 지우개가 실제로 지우는 반경(블러 여유 포함) — [markDirty]가 undo에 담을 영역을 계산할 때도 이
     *  값을 써서, eraserBlur로 부드러워진 가장자리까지 undo 패치에 확실히 포함되게 한다. */
    private fun eraserDirtyRadius() = max(1f, eraserDiameter() / 2f) + eraserBlur * 2f

    private fun strokeStart(x: Float, y: Float) {
        when {
            effectiveErasing -> {
                applyEraseStyle(eraseFill); content?.drawCircle(x, y, max(1f, eraserDiameter() / 2f), eraseFill)
                markDirty(x, y, eraserDirtyRadius())
            }
            brush == BrushType.PEN -> { penDot(x, y); composite() }
            brush == BrushType.WATER -> { stampWater(x, y, r0() * scaleFor()); composite() }
            brush == BrushType.GOUACHE || brush == BrushType.OIL -> startPaint(x, y)
            else -> stampDispatch(x, y, r0() * scaleFor())
        }
    }
    private fun strokeMove(x0: Float, y0: Float, x1: Float, y1: Float, speed: Float) {
        if (fillMode) return   // 페인트통은 드래그로 아무것도 안 그림 — 손을 뗄 때 endStroke에서 한 번만 채운다.
        when {
            effectiveErasing -> {
                eraseStroke.strokeWidth = max(1f, eraserDiameter())
                applyEraseStyle(eraseStroke)
                content?.drawLine(x0, y0, x1, y1, eraseStroke)
                markDirty(x1, y1, eraserDirtyRadius())
            }
            brush == BrushType.PEN -> penSeg(x0, y0, x1, y1, speed)
            brush == BrushType.WATER -> seg(x0, y0, x1, y1, speed)
            brush == BrushType.GOUACHE || brush == BrushType.OIL -> paintStroke?.lineTo(x1, y1)
            else -> seg(x0, y0, x1, y1, speed)
        }
    }

    private fun penDot(x: Float, y: Float) {
        val r = max(1f, r0())
        fill.color = color or (0xFF shl 24); strokeLayer?.drawCircle(x, y, r, fill)
        markDirty(x, y, r)
    }
    private fun penSeg(x0: Float, y0: Float, x1: Float, y1: Float, speed: Float) {
        // PEN 속도별 굵기 조절 — 0.65f: 최대 감소율(65%까지), 0.2f: speed(캔버스 px/ms) 민감도.
        val r = max(1f, r0() * (1 - minOf(0.65f, speed * 0.2f)))
        pen.color = color or (0xFF shl 24); pen.strokeWidth = r * 2; strokeLayer?.drawLine(x0, y0, x1, y1, pen)
        markDirty(x1, y1, r)
    }

    private fun scaleFor(): Float = when (brush) {
        BrushType.PEN -> 1f; BrushType.PENCIL -> 1f; BrushType.CRAYON -> 2f; BrushType.WATER -> 6f
        BrushType.LITHO_ROUGH -> 2f; BrushType.LITHO_WET -> 2f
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

    private fun seg(x0: Float, y0: Float, x1: Float, y1: Float, speed: Float) {
        var r = r0() * scaleFor()
        if (brush == BrushType.PENCIL) r *= (1 - minOf(0.45f, speed * 0.06f))
        r = max(1f, r)
        val spacing = when (brush) { BrushType.WATER -> r * 0.6f; BrushType.CRAYON -> r * 0.30f; else -> r * 0.20f }
        val dx = x1 - x0; val dy = y1 - y0; val d = hypot(dx, dy); if (d == 0f) return
        val nx = dx / d; val ny = dy / d
        var dist = spacing - acc; if (dist < 0) dist = 0f
        while (dist <= d) { stampDispatch(x0 + nx * dist, y0 + ny * dist, r); dist += spacing }
        acc = d - (dist - spacing)
    }

    private fun stampDispatch(x: Float, y: Float, r: Float) {
        when (brush) {
            BrushType.PENCIL -> stampPencil(x, y, r)
            BrushType.CRAYON -> stampCrayon(x, y, r)
            BrushType.WATER -> stampWater(x, y, r)
            BrushType.LITHO_ROUGH -> stampLithoRough(x, y, r)
            BrushType.LITHO_WET -> stampLithoWet(x, y, r)
            else -> {}
        }
    }
    /** Canvas px per screen px — grains scale by this so they stay visible when the canvas (e.g. A4)
     *  is much larger than the view it's shown in (like a small split pane). */
    private fun grainPx() = (1f / fitScale).coerceIn(1f, 5f)

    private fun stampPencil(x: Float, y: Float, r: Float) {
        val c = content ?: return
        fill.style = Paint.Style.FILL; fill.strokeWidth = 0f   // fill is shared with water/pen; keep it FILL
        val g = grainPx()
        val n = min(900, max(5f, r * r * 0.7f).toInt())
        for (i in 0 until n) {
            val a = rnd.nextFloat() * 6.2832f; val rr = Math.pow(rnd.nextDouble(), 0.7).toFloat() * r * 1.15f
            val sx = x + cos(a) * rr; val sy = y + sin(a) * rr
            val al = (0.06f + rnd.nextFloat() * 0.5f) * inkAlpha(); val ss = (if (rnd.nextFloat() < 0.2f) 1.6f else 1.0f) * g
            fill.color = withAlpha(color, al); c.drawRect(sx, sy, sx + ss, sy + ss, fill)
        }
        markDirty(x, y, r * 1.2f + g * 3f)
    }
    private fun stampCrayon(x: Float, y: Float, r: Float) {
        val c = content ?: return
        fill.style = Paint.Style.FILL; fill.strokeWidth = 0f
        val g = grainPx()
        val m = min(800, max(10f, r * r * 0.55f).toInt())
        for (j in 0 until m) {
            val a = rnd.nextFloat() * 6.2832f; val rr = rnd.nextFloat() * r * 1.15f; val edge = rr / (r * 1.15f)
            if (rnd.nextFloat() > (0.15f + 0.85f * edge)) continue
            val cxp = x + cos(a) * rr; val cyp = y + sin(a) * rr
            fill.color = withAlpha(color, (0.18f + rnd.nextFloat() * 0.6f) * inkAlpha())
            val s = (1.5f + rnd.nextFloat() * 3f) * g; c.drawRect(cxp, cyp, cxp + s, cyp + s, fill)
        }
        markDirty(x, y, r * 1.2f + g * 5f)
    }
    private fun stampLithoRough(x: Float, y: Float, r: Float) {
        val c = content ?: return
        val tile = lithoRoughTile
        if (tile == null) {
            fill.style = Paint.Style.FILL; fill.strokeWidth = 0f
            fill.color = withAlpha(color, inkAlpha())
            c.drawCircle(x, y, r, fill)
            markDirty(x, y, r)
            return
        }
        if (lithoRoughPaint == null || lithoRoughPaintColor != color) {
            lithoRoughPaint = shaderPaintFor(tile)
            lithoRoughPaintColor = color
        }
        val paint = lithoRoughPaint!!
        paint.alpha = (inkAlpha() * 255).toInt()
        c.drawCircle(x, y, r, paint)
        markDirty(x, y, r)
    }

    private fun stampLithoWet(x: Float, y: Float, r: Float) {
        val c = content ?: return
        val tile = lithoWetTile
        if (tile == null) {
            fill.style = Paint.Style.FILL; fill.strokeWidth = 0f
            fill.color = withAlpha(color, inkAlpha())
            c.drawCircle(x, y, r, fill)
            markDirty(x, y, r)
            return
        }
        if (lithoWetPaint == null || lithoWetPaintColor != color) {
            lithoWetPaint = shaderPaintFor(tile)
            lithoWetPaintColor = color
        }
        val paint = lithoWetPaint!!
        paint.alpha = (inkAlpha() * 255).toInt()
        c.drawCircle(x, y, r, paint)
        markDirty(x, y, r)
    }

    private fun stampWater(x: Float, y: Float, r: Float) {
        val c = strokeLayer ?: return
        val R = r * 1.3f; fill.style = Paint.Style.FILL
        for (L in 0 until 3) { buildBlob(x, y, R * (1 + L * 0.06f)); fill.color = withAlpha(color, 0.08f); c.drawPath(path, fill) }
        buildBlob(x, y, R); fill.style = Paint.Style.STROKE; fill.strokeWidth = 1.5f; fill.color = withAlpha(color, 0.16f); c.drawPath(path, fill)
        if (rnd.nextFloat() < 0.25f) {
            val a = rnd.nextFloat() * 6.2832f; val dd = R * (0.6f + rnd.nextFloat() * 0.7f)
            buildBlob(x + cos(a) * dd, y + sin(a) * dd, R * 0.5f); fill.style = Paint.Style.FILL; fill.color = withAlpha(color, 0.06f); c.drawPath(path, fill)
        }
        fill.style = Paint.Style.FILL
        // dd(위성 blob 중심 거리) 최대 1.3R + 그 blob 반경 0.5R = 1.8R가 이론상 최대 도달 거리 —
        // buildBlob의 무작위 jitter까지 감안해 2.2R로 여유 있게 잡는다(과대추정은 undo 패치가 조금
        // 커지는 정도라 무해하지만, 과소추정은 undo가 스트로크 일부를 못 되돌리는 버그가 됨).
        markDirty(x, y, R * 2.2f)
    }
    private fun buildBlob(cx: Float, cy: Float, r: Float) {
        var pts = ArrayList<FloatArray>(7)
        for (i in 0 until 7) { val a = i.toFloat() / 7 * 6.2832f; val rr = r * (0.8f + rnd.nextFloat() * 0.4f); pts.add(floatArrayOf(cx + cos(a) * rr, cy + sin(a) * rr)) }
        repeat(3) { d ->
            val out = ArrayList<FloatArray>(pts.size * 2); val v = r * 0.55f * Math.pow(0.55, d.toDouble()).toFloat()
            for (j in pts.indices) { val A = pts[j]; val B = pts[(j + 1) % pts.size]; out.add(A); out.add(floatArrayOf((A[0] + B[0]) / 2 + (rnd.nextFloat() - 0.5f) * v, (A[1] + B[1]) / 2 + (rnd.nextFloat() - 0.5f) * v)) }
            pts = out
        }
        path.reset(); path.moveTo(pts[0][0], pts[0][1]); for (i in 1 until pts.size) path.lineTo(pts[i][0], pts[i][1]); path.close()
    }

    private fun withAlpha(c: Int, a: Float): Int { val aa = (a.coerceIn(0f, 1f) * 255).toInt(); return (aa shl 24) or (c and 0x00FFFFFF) }
}
