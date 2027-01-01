package com.g1.sketchbook.brush

import com.g1.sketchbook.data.paletteSlot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.g1.sketchbook.R
import com.g1.sketchbook.data.ColorLibrary
import com.g1.sketchbook.data.MaxLibraries
import com.g1.sketchbook.data.deriveLibraryPalette
import com.g1.sketchbook.sketchbook.decodeCoverBitmap
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.theme.Dimens
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 버튼바를 붙여둘 화면 가장자리 — 길게 눌러 드래그하면 놓은 위치에서 가장 가까운 쪽으로 붙는다. */
enum class ToolbarDock { TOP, BOTTOM, LEFT, RIGHT }

fun ToolbarDock.alignment(): Alignment = when (this) {
    ToolbarDock.TOP -> Alignment.TopCenter
    ToolbarDock.BOTTOM -> Alignment.BottomCenter
    ToolbarDock.LEFT -> Alignment.CenterStart
    ToolbarDock.RIGHT -> Alignment.CenterEnd
}

// 도킹 판정을 시작하기 전에 최소 이 거리(dp)는 움직여야 한다 — 롱프레스 직후 손을 떼거나 살짝
// 떨리는 정도로는 도킹이 안 바뀌게 하는 잡음 방지용. 실제 방향 판정 자체에는 관여하지 않는다.
val DockSwitchMinDrag = 12.dp

/** 손을 뗀 지점([posInContainer], 버튼바가 떠 있는 컨테이너의 왼쪽/위 모서리를 (0,0)으로 하는
 *  좌표)이 네 가장자리 중 어디에 가장 가까운지로 도킹을 정한다. [containerWidthPx]/
 *  [containerHeightPx]는 그 컨테이너의 크기(px) — 폭과 높이가 크게 다른 화면(가로로 넓은 태블릿
 *  등)에서 픽셀 거리를 그대로 비교하면 짧은 쪽 축이 유리해지므로, 각 축의 "절반 길이" 대비 비율로
 *  정규화해서 화면 비율과 무관하게 네 방향이 공평하게 겨루도록 한다.
 *
 *  이 함수로 오기까지 세 가지 접근을 거쳤다(2026-08-29):
 *  1. 순 드래그 "방향"(어느 축으로 더 많이 움직였는가)만 보는 방식 — 손잡이의 시작 위치와 무관해
 *     보이지만 실은 아니다: 예를 들어 TOP 도킹(화면 위쪽에서 시작)에서 LEFT 가장자리의 자연스러운
 *     정착 지점(세로 중앙 부근)으로 끌면, 그 경로 자체가 가로보다 세로로 훨씬 더 많이 움직이게
 *     되어(단순히 시작점과 도착점의 기하학적 위치 때문에) "아래로 더 크게 움직였다"고 오판해
 *     BOTTOM으로 도킹해버린다 — 사용자가 명백히 LEFT에 놓았는데도. 실기기에서 계속 재현된
 *     "가로모드에서 좌측 안 됨"의 진짜 원인이 이거였다.
 *  2. 절대 위치 기반이되 "지금 도킹의 거리"에 고정 마진을 더해 히스테리시스를 준 방식 — 손잡이가
 *     자기 도킹된 가장자리에서 불과 수십 px 떨어진 채 시작하다 보니, 그 마진이 반대쪽으로 건너갈
 *     문턱을 사실상 넘을 수 없는 수준으로 높여버렸다.
 *  결국 정답은 "손을 뗀 최종 절대 위치 → 순수하게 가장 가까운 가장자리"였다 — 현재 도킹이나 마진,
 *  방향 같은 부가 조건 없이 이 함수 하나로 결정한다. */
fun nearestDock(posInContainer: Offset, containerWidthPx: Float, containerHeightPx: Float): ToolbarDock {
    val halfW = containerWidthPx / 2f
    val halfH = containerHeightPx / 2f
    val distances = mapOf(
        ToolbarDock.LEFT to (posInContainer.x / halfW),
        ToolbarDock.RIGHT to ((containerWidthPx - posInContainer.x) / halfW),
        ToolbarDock.TOP to (posInContainer.y / halfH),
        ToolbarDock.BOTTOM to ((containerHeightPx - posInContainer.y) / halfH),
    )
    return distances.minBy { it.value }.key
}

/**
 * 버튼바 Surface 안의 버튼보다 먼저 포인터를 관찰하는 롱프레스 드래그 감지기 — 손잡이 아이콘 없이
 * Surface 어디를 길게 눌러도(버튼 위 포함) 이동이 시작되게 한다(2026-08-29, 손잡이를 없애고 서피스
 * 전체를 길게 눌러 옮기도록 요청받음).
 *
 * 표준 [androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress]는 자식(버튼)이
 * 이벤트를 먼저 소비하면 취소되므로 실제 버튼 위에서는 시작되지 않는다. [PointerEventPass.Initial]은
 * 자식이 처리하기 전에 부모가 먼저 같은 이벤트를 보는 패스라, 롱프레스가 성립하기 전까지는
 * 이벤트를 소비하지 않아(평소 탭/스크롤을 그대로 살림) 자식의 제스처 인식과 공존하다가, 롱프레스가
 * 성립한 뒤의 이동·손떼기만 소비해 Surface 이동이 버튼 동작보다 우선하게 한다.
 */
private suspend fun PointerInputScope.detectSurfaceDragAfterLongPress(
    onDragStart: (Offset) -> Unit,
    onDrag: (PointerInputChange, Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val pointerId = down.id
        val downPosition = down.position
        var cancelledBeforeLongPress = false

        try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial)
                        .changes
                        .firstOrNull { it.id == pointerId }
                    if (change == null || !change.pressed ||
                        (change.position - downPosition).getDistance() > viewConfiguration.touchSlop
                    ) {
                        cancelledBeforeLongPress = true
                        return@withTimeout
                    }
                }
            }
        } catch (_: PointerEventTimeoutCancellationException) {
            // 제한 시간이 끝날 때까지 손가락이 유지됐으면 롱프레스가 성립한 것이다.
        }

        if (cancelledBeforeLongPress) return@awaitEachGesture

        onDragStart(downPosition)
        var dragging = true
        while (dragging) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == pointerId }
            when {
                change == null -> {
                    onDragCancel()
                    dragging = false
                }
                !change.pressed -> {
                    change.consume()
                    onDragEnd()
                    dragging = false
                }
                else -> {
                    val dragAmount = change.position - change.previousPosition
                    change.consume()
                    if (dragAmount != Offset.Zero) onDrag(change, dragAmount)
                }
            }
        }
    }
}

val BrushPalette = listOf(
    0xFF1E2D4CL, 0xFF2B4C9BL, 0xFF4DABF7L, 0xFF4ECDC4L, 0xFF6E9646L,
    0xFFE0A53CL, 0xFFE05454L, 0xFFCE7A7AL, 0xFF9775FAL, 0xFFFFFFFFL,
)

private val HueWheel = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFF00FFFF),
    Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
)

// 버튼 탭 영역 크기 — 아이콘/스와치 자체보다 살짝 크게 잡아 손가락으로 누르기 편하게 하는 값.
// Arrangement.spacedBy로 버튼 간격을 더 좁히면(0 이하 포함) 이 탭 영역끼리 겹칠 수 있는데,
// 겹쳐도 터치는 정상 동작하도록 의도된 것 — 실제 보이는 간격은 이 값과 spacedBy 둘이 함께 정한다.
private val ButtonTapSize = 30.dp

// 가로로 붙은 버튼바의 최대 폭 — 태블릿처럼 넓은 화면에서 버튼 사이가 벌어지지 않게 한다.
private val ToolbarMaxWidth = 480.dp

/** 위에 붙은 버튼바가 차지하는 높이(위 여백 8 + 막대 46 + 굵기/불투명도 손잡이와 틈 12). 종이를 이 아래로 내릴 때 쓴다. */
val TopBarSpace = 66.dp

/** 종이가 비켜 줄 버튼바 자리(px). 버튼바가 위에 있을 때만 있고, 전체화면이면 카메라 구멍만큼 더 내려간다. */
@Composable
fun topBarInsetPx(dock: ToolbarDock, fullscreen: Boolean): Float {
    if (dock != ToolbarDock.TOP) return 0f
    val density = LocalDensity.current
    val cutout = if (fullscreen) WindowInsets.displayCutout.getTop(density) else 0
    return cutout + with(density) { TopBarSpace.toPx() }
}

/** 버튼바가 위에 있을 때 종이의 위쪽 위치. [free]는 종이 위아래로 남는 높이, [bar]는 버튼바 자리다.
 *  남는 높이가 적으면 종이를 맨 아래에 붙여 버튼바 자리를 만들고, 넉넉하면 버튼바 아래 가운데에 둔다. */
internal fun pageTop(free: Float, bar: Float): Float = when {
    bar <= 0f || free <= 0f -> free / 2f
    free < bar * 2f -> free
    else -> bar + (free - bar) / 2f
}

// 즐겨찾기 그리드 — 카드 폭에 실제로 몇 칸이 들어가는지 계산해서 항상 3줄을 채운다("폭에 7개
// 들어가면 21개, 8개 들어가면 24개" 식, 2026-08-26). 카드 폭이 바뀌면 총 개수도 이 값들 그대로
// 다시 계산되므로, 지금 카드 폭 기준 결과(7×3=21)가 라이브러리 최대 개수(ActiveLibraryCount×
// LibraryColorCount=21, 2026-09-08)와 맞아떨어지게 맞춰뒀다.
private val FavoriteSwatchSize = 24.dp
private const val FavoriteGridRows = 3

/** [favorites]를 [PaletteColumns]칸 × [FavoriteGridRows]줄로 배치 — 칸 하나하나의 생김새/동작은
 *  호출부가 [cell]로 그린다(선택만 하는 미리보기용과, 다시 탭하면 편집 팝업이 뜨는 관리용이 서로
 *  다르게 그려야 해서 여기서는 배치만 책임진다). */
@Composable
private fun FavoritesGrid(favorites: List<Long>, modifier: Modifier = Modifier, cell: @Composable (index: Int, color: Long, width: Dp) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = PaletteColumns
        val width = maxWidth / columns
        Column {
            for (row in 0 until FavoriteGridRows) {
                Row {
                    for (col in 0 until columns) {
                        val i = row * columns + col
                        cell(i, favorites.getOrElse(i) { BrushPalette[i % BrushPalette.size] }, width)
                    }
                }
            }
        }
    }
}

/** Single-row floating dock for brush/color/eraser tools. Page/rotate/lock/fullscreen live in the
 *  separate [ScreenControls] surface now — no back button here either (모든 화면이 시스템 뒤로가기/
 *  스와이프로 나가지, 일기 편집기도 더 이상 인라인 뒤로가기 버튼을 안 씀, 2026-08-27). */
@Composable
fun BrushControls(
    brush: BrushType, color: Long, sizeDp: Float, opacity: Float, erasing: Boolean,
    onBrush: (BrushType) -> Unit, onColor: (Long) -> Unit, onSize: (Float) -> Unit, onOpacity: (Float) -> Unit,
    onToggleErase: () -> Unit, onUndo: () -> Unit, onRedo: () -> Unit, onClear: () -> Unit,
    /** 지우개 전용 경계 블러(부드러움) 정도 — 브러시에는 없는 지우개만의 슬라이더. 0이면 또렷한 경계. */
    eraserBlur: Float = 0f,
    onEraserBlur: (Float) -> Unit = {},
    quickFavorites: List<Long> = BrushPalette.take(3),
    onEditQuickFavorite: (Int, Long) -> Unit = { _, _ -> },
    /** 팔레트를 구성하는 색상 라이브러리 전체 — [activeLibraryIds]가 가리키는 최대 3개를 이어붙인
     *  게 실제 팔레트다(2026-09-08, 21색 고정 리스트에서 라이브러리 여러 개 중 3개 선택 방식으로
     *  바뀜). */
    libraries: List<ColorLibrary> = emptyList(),
    activeLibraryIds: List<String> = emptyList(),
    onToggleActiveLibrary: (String) -> Unit = {},
    onCreateLibrary: (String) -> Unit = {},
    onRenameLibrary: (String, String) -> Unit = { _, _ -> },
    onDeleteLibrary: (String) -> Unit = {},
    onEditLibraryColor: (String, Int, Long) -> Unit = { _, _, _ -> },
    eyedropArmed: Boolean = false,
    onToggleEyedrop: () -> Unit = {},
    /** 올가미(라소) 선택 도구 — 켜져 있으면 손가락으로 영역을 그려 선택하고, 안쪽을 드래그해서
     *  옮길 수 있다. 선택을 지우는 버튼은 툴바가 아니라 [LassoDeleteButton]으로 선택 영역 바로
     *  위에 뜬다(호출부가 BrushView.onLassoSelectionChanged를 받아 직접 띄움). */
    lassoActive: Boolean = false,
    onToggleLasso: () -> Unit = {},
    /** 페인트통(채우기) 도구 — 켜져 있으면 탭한 지점과 이어진 같은 색 영역을 현재 색으로 단색 채운다. */
    fillActive: Boolean = false,
    onToggleFill: () -> Unit = {},
    /** 버튼바 최소화: 켜져 있으면 현재 브러시·색상 두 개만 보이는 작은 형태로 줄어든다(둘 다 탭하면
     *  그 자리에서 바로 바뀜). onToggleCollapsed가 null이면 최소화 버튼 자체가 나타나지 않는다. */
    collapsed: Boolean = false,
    onToggleCollapsed: (() -> Unit)? = null,
    /** 버튼바를 길게 눌러 드래그로 옮기기 — 별도 손잡이 없이 Surface 어디를 길게 눌러도(버튼 위
     *  포함) 이동이 시작된다(2026-08-29). 짧은 탭은 평소대로 그 버튼의 동작을 실행한다. onDragBar/
     *  onDragBarEnd 둘 다 null이면 이동 자체가 비활성화되고, 켜져 있으면 개별 버튼의 롱프레스
     *  동작(지우개 경계 블러 패널 등)은 Surface 이동에 자리를 내주고 사라진다. onDragBarEnd에는
     *  손을 뗀 절대 위치를 기준으로 확정된 도킹 방향이 전달된다 — 그 판정에 [containerRootPos]/
     *  [containerWidthPx]/[containerHeightPx]가 쓰이므로, 버튼바가 떠 있는 화면 영역(보통 화면
     *  전체를 채우는 바깥 BoxWithConstraints)의 루트 좌표와 크기(px)를 호출부가 그대로 넘겨야 한다. */
    onDragBar: ((Offset) -> Unit)? = null,
    onDragBarEnd: ((ToolbarDock) -> Unit)? = null,
    containerRootPos: Offset = Offset.Zero,
    containerWidthPx: Float = 0f,
    containerHeightPx: Float = 0f,
    /** 버튼바가 지금 어느 가장자리에 붙어있는지 — 좌/우면 세로로 눕고(내부 배치·스크롤 방향 전환),
     *  팝업(브러시 패널·색상휠·즐겨찾기 편집)도 화면 밖으로 안 나가는 쪽으로 열린다. */
    dock: ToolbarDock = ToolbarDock.TOP,
    /** 선택된 붓·지우개를 한 번 더 누르면 열리는 붓 종류(지우개는 경계 블러) 창. 열려 있는 동안 버튼바에 붙은 굵기/불투명도
     *  손잡이도 자세한 막대로 바뀐다. 그리기 시작하면 닫아야 하므로 호출부가 상태를 갖고 [BrushView.onTouchDown]에서 끈다. */
    panelOpen: Boolean = false,
    onPanelOpen: (Boolean) -> Unit = {},
    /** 버튼바 맨 끝에 들어가는 화면별 버튼(쪽 번호, [ScreenControls] 등). */
    trailing: @Composable () -> Unit = {},
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val palette = remember(libraries, activeLibraryIds) { deriveLibraryPalette(libraries, activeLibraryIds) }
    var libraryManagerOpen by remember { mutableStateOf(false) }
    var editingLibraryId by remember { mutableStateOf<String?>(null) }
    var editingColorAt by remember { mutableIntStateOf(-1) }
    val editingLibrary = libraries.firstOrNull { it.id == editingLibraryId }
    var colorWheelOpen by remember { mutableStateOf(false) }
    var editFavAt by remember { mutableIntStateOf(-1) } // -1 none, else favourites index being edited
    var favoritesGridOpen by remember { mutableStateOf(false) }
    // 팔레트에서 꾹 눌러 바꾸는 중인 칸(-1이면 없음)과, 그 칸이 지금 칠하던 색이었는지.
    var paletteEditAt by remember { mutableIntStateOf(-1) }
    var paletteEditInUse by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var colorMenuOpen by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val screenEdgeMargin = with(LocalDensity.current) { 20.dp.roundToPx() }
    val vertical = dock == ToolbarDock.LEFT || dock == ToolbarDock.RIGHT
    val popupAnchor: PopupPositionProvider = when (dock) {
        ToolbarDock.BOTTOM -> AboveAnchor(gap)
        ToolbarDock.TOP -> BelowAnchor(gap)
        ToolbarDock.LEFT -> SideAnchor(gap, toRight = true)
        ToolbarDock.RIGHT -> SideAnchor(gap, toRight = false)
    }
    // 붓 종류·지우개·색 창 전용 앵커 — 화면 가장자리에서 최소 20dp는 띄워서 뜨게 한다.
    val panelAnchor: PopupPositionProvider = when (dock) {
        ToolbarDock.BOTTOM -> AboveAnchor(gap, screenEdgeMargin)
        ToolbarDock.TOP -> BelowAnchor(gap, screenEdgeMargin)
        ToolbarDock.LEFT -> SideAnchor(gap, toRight = true, edgeMarginPx = screenEdgeMargin)
        ToolbarDock.RIGHT -> SideAnchor(gap, toRight = false, edgeMarginPx = screenEdgeMargin)
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("전체 지우기") },
            text = { Text("이 페이지의 그림을 모두 지울까요? 되돌리기로 복구할 수 있어요.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) {
                    Text("전체 지우기", color = Color(0xFFE85555))
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("취소") } },
        )
    }

    if (panelOpen) BackHandler { onPanelOpen(false) }
    val fillToolbarWidth = !collapsed && !vertical
    val sizeRange = if (erasing) EraserSizeRange else brushSizeRange(brush)
    val density = LocalDensity.current
    val surfaceDraggable = onDragBar != null && onDragBarEnd != null
    // Surface 전체 롱프레스 드래그에 필요한 상태 — 손잡이가 없으므로 이 Surface 자신의 화면(루트)
    // 위치를 실측해뒀다가, 롱프레스가 시작된 로컬 좌표와 더해 손가락의 절대 위치를 구한다.
    var surfaceRootPos by remember { mutableStateOf(Offset.Zero) }
    val currentOnDragBar = rememberUpdatedState(onDragBar)
    val currentOnDragBarEnd = rememberUpdatedState(onDragBarEnd)
    val currentDock = rememberUpdatedState(dock)
    val currentContainerRootPos = rememberUpdatedState(containerRootPos)
    val currentContainerWidthPx = rememberUpdatedState(containerWidthPx)
    val currentContainerHeightPx = rememberUpdatedState(containerHeightPx)
    val minDragPx = with(density) { DockSwitchMinDrag.toPx() }
    val surfaceDragModifier = if (surfaceDraggable) {
        Modifier.pointerInput(Unit) {
            var fingerStartRootPos = Offset.Zero
            var dragDelta = Offset.Zero
            // detectDragGesturesAfterLongPress가 onDragEnd 직후 곧바로 onDragCancel을 한 번 더
            // 보내는 경우가 실측으로 확인됐다(2026-08-29) — 그 두 번째 호출이 이미 반영된 새 dock을
            // 다시 읽어 덮어써버리는 걸 막기 위해, 제스처당 콜백은 정확히 한 번만 반영한다.
            var settled = false
            fun settle(target: ToolbarDock) {
                if (settled) return
                settled = true
                currentOnDragBarEnd.value?.invoke(target)
                dragDelta = Offset.Zero
            }
            fun resolve(): ToolbarDock {
                val cw = currentContainerWidthPx.value
                val ch = currentContainerHeightPx.value
                if (dragDelta.getDistance() < minDragPx || cw <= 0f || ch <= 0f) return currentDock.value
                val posInContainer = fingerStartRootPos + dragDelta - currentContainerRootPos.value
                return nearestDock(posInContainer, cw, ch)
            }
            detectSurfaceDragAfterLongPress(
                onDragStart = { downPosition ->
                    fingerStartRootPos = surfaceRootPos + downPosition
                    dragDelta = Offset.Zero
                    settled = false
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragDelta += dragAmount
                    currentOnDragBar.value?.invoke(dragAmount)
                },
                onDragEnd = { settle(resolve()) },
                onDragCancel = { settle(currentDock.value) },
            )
        }
    } else {
        Modifier
    }
    val toolSelected = !lassoActive && !fillActive
    // 붓·지우개: 다른 도구에서 누르면 그 도구를 고르고, 이미 고른 도구를 한 번 더 누르면 패널을 여닫는다.
    // 붓 창은 자세한 막대 건너편에 띄운다. 필통은 그림자 여백을 품고 있어 화면 끝까지 붙여도 버튼바와 폭이 맞는다.
    val beyondLane = with(density) { 52.dp.roundToPx() }
    fun toolAnchor(edge: Int): PopupPositionProvider = when (dock) {
        ToolbarDock.BOTTOM -> AboveAnchor(beyondLane, edge)
        ToolbarDock.TOP -> BelowAnchor(beyondLane, edge)
        ToolbarDock.LEFT -> SideAnchor(beyondLane, toRight = true, edgeMarginPx = edge)
        ToolbarDock.RIGHT -> SideAnchor(beyondLane, toRight = false, edgeMarginPx = edge)
    }
    val toolPanel: @Composable () -> Unit = {
        // 포커스를 갖지 않는 팝업이라 열어 둔 채로 캔버스에 바로 그릴 수 있다.
        val stay = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false)
        val blur = erasing && !collapsed
        if (blur) { if (panelOpen) Popup(toolAnchor(screenEdgeMargin), null, stay) { BlurPanel(eraserBlur, onEraserBlur, onClear = { confirmClear = true }) } }
        else {
            // 지우개로 바꾸면 이 자리가 통째로 사라지므로 상태도 여기 둬서 함께 버린다.
            val rollShown = remember { MutableTransitionState(false) }
            rollShown.targetState = panelOpen
            if (rollShown.currentState || rollShown.targetState) Popup(toolAnchor(0), null, stay) {
                val room = if (containerWidthPx <= 0f) 340.dp else with(density) { containerWidthPx.toDp() } - (if (vertical) 130.dp else 20.dp)
                BrushRoll(rollShown, brush, erasing, Color(color), room, onPick = onBrush,
                    onEraser = if (collapsed) { { if (!erasing) onToggleErase() } } else null)
            }
        }
    }
    val colorButton: @Composable () -> Unit = {
        Box {
            if (eyedropArmed) {
                IconBtn(Icons.Filled.Colorize, "스포이드 끄기", tint = MaterialTheme.colorScheme.primary, onClick = onToggleEyedrop)
            } else {
                Box(
                    Modifier.size(ButtonTapSize).clickable(indication = null, interactionSource = remember { MutableInteractionSource() },
                        onClickLabel = "현재 색상 — 탭해서 변경") { onPanelOpen(false); colorMenuOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(Color(color))
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                }
            }
            // 팝업 안에서 또 팝업을 띄우면 위치가 어긋나므로, 하나를 닫고 이 버튼에 붙여 다음 것을 연다.
            if (colorMenuOpen) Popup(panelAnchor, { colorMenuOpen = false }, PopupProperties(focusable = true)) {
                ColorMenu(quickFavorites, color, erasing,
                    onPick = { c -> onColor(c); colorMenuOpen = false },
                    onEdit = { i -> colorMenuOpen = false; editFavAt = i },
                    onWheel = { colorMenuOpen = false; colorWheelOpen = true },
                    onPalette = { colorMenuOpen = false; favoritesGridOpen = true },
                    onEyedrop = { colorMenuOpen = false; onToggleEyedrop() })
            }
            quickFavorites.getOrNull(editFavAt)?.let { c ->
                Popup(popupAnchor, { editFavAt = -1 }, PopupProperties(focusable = true)) {
                    ColorPickerCard(c,
                        onColor = { newColor -> onColor(newColor); onEditQuickFavorite(editFavAt, newColor) },
                        onEyedrop = { editFavAt = -1; onToggleEyedrop() })
                }
            }
            if (colorWheelOpen) Popup(popupAnchor, { colorWheelOpen = false }, PopupProperties(focusable = true)) {
                ColorPickerCard(color, onColor = onColor,
                    onEyedrop = { colorWheelOpen = false; onToggleEyedrop() })
            }
            if (favoritesGridOpen) Popup(popupAnchor, { favoritesGridOpen = false }, PopupProperties(focusable = true)) {
                FavoritesGridPopup(palette, color, erasing, onColor,
                    onEyedrop = { favoritesGridOpen = false; onToggleEyedrop() },
                    onManage = { favoritesGridOpen = false; libraryManagerOpen = true },
                    onEdit = { i -> paletteEditInUse = !erasing && palette.getOrNull(i) == color; paletteEditAt = i })
            }
            // 팔레트 위에 겹쳐 연다. 닫으면 바뀐 팔레트가 그대로 보인다.
            paletteSlot(libraries, activeLibraryIds, paletteEditAt)?.let { (id, at) ->
                val lib = libraries.first { it.id == id }
                Popup(popupAnchor, { paletteEditAt = -1 }, PopupProperties(focusable = true)) {
                    ColorPickerCard(lib.colors[at],
                        onColor = { c -> onEditLibraryColor(id, at, c); if (paletteEditInUse) onColor(c) },
                        onEyedrop = { paletteEditAt = -1; favoritesGridOpen = false; onToggleEyedrop() },
                        librarySwatch = LibrarySwatchContext(lib, at) { i, c ->
                            onEditLibraryColor(id, i, c); if (i == at && paletteEditInUse) onColor(c)
                        })
                }
            }
            if (libraryManagerOpen) Popup(popupAnchor, { libraryManagerOpen = false }, PopupProperties(focusable = true)) {
                ColorLibraryManagerPopup(libraries, activeLibraryIds,
                    onToggleActive = onToggleActiveLibrary,
                    onCreate = onCreateLibrary,
                    onOpenLibrary = { lib -> libraryManagerOpen = false; editingLibraryId = lib.id; editingColorAt = -1 })
            }
            editingLibrary?.let { lib ->
                Popup(popupAnchor, { editingLibraryId = null; editingColorAt = -1 }, PopupProperties(focusable = true)) {
                    ColorLibraryDetailPopup(lib,
                        onColorTap = { i -> editingColorAt = i },
                        onRename = { newName -> onRenameLibrary(lib.id, newName) },
                        onDelete = { onDeleteLibrary(lib.id); editingLibraryId = null; editingColorAt = -1 },
                        onClose = { editingLibraryId = null; editingColorAt = -1 })
                }
            }
            if (editingColorAt >= 0 && editingLibrary != null) {
                Popup(popupAnchor, { editingColorAt = -1 }, PopupProperties(focusable = true)) {
                    ColorPickerCard(editingLibrary.colors[editingColorAt],
                        onColor = { newColor -> onEditLibraryColor(editingLibrary.id, editingColorAt, newColor) },
                        onEyedrop = { editingColorAt = -1; onToggleEyedrop() },
                        librarySwatch = LibrarySwatchContext(editingLibrary, editingColorAt) { i, c ->
                            onEditLibraryColor(editingLibrary.id, i, c)
                        })
                }
            }
        }
    }
    val tools: @Composable () -> Unit = {
        val dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        if (collapsed) {
            Box {
                ToolBtn(currentToolIcon(brush, erasing), "현재 브러시", selected = toolSelected) { onPanelOpen(!panelOpen) }
                toolPanel()
            }
            colorButton()
            onToggleCollapsed?.let { IconBtn(Icons.Filled.ExpandMore, "버튼바 펼치기", onClick = it) }
        } else {
            IconBtn(Icons.AutoMirrored.Filled.Undo, "되돌리기", onClick = onUndo)
            IconBtn(Icons.AutoMirrored.Filled.Redo, "다시 실행", onClick = onRedo)
            ToolbarDivider(vertical)
            Box {
                ToolBtn(currentToolIcon(brush, false), "붓", selected = toolSelected && !erasing) {
                    if (toolSelected && !erasing) onPanelOpen(!panelOpen) else { onPanelOpen(false); onBrush(brush) }
                }
                if (!erasing) toolPanel()
            }
            Box {
                ToolBtn(R.drawable.brush_eraser, "지우개", selected = toolSelected && erasing) {
                    if (toolSelected && erasing) onPanelOpen(!panelOpen) else { onPanelOpen(false); onToggleErase() }
                }
                if (erasing) toolPanel()
            }
            IconBtn(IconLassoLine, "올가미 선택", tint = if (lassoActive) MaterialTheme.colorScheme.primary else dim) {
                onPanelOpen(false); onToggleLasso()
            }
            IconBtn(Icons.Filled.FormatColorFill, "페인트통", tint = if (fillActive) MaterialTheme.colorScheme.primary else dim) {
                onPanelOpen(false); onToggleFill()
            }
            colorButton()
            ToolbarDivider(vertical)
        }
        trailing()
    }

    // 굵기/불투명도는 붓이나 지우개를 쥐고 있는 동안 버튼바의 캔버스 쪽에 늘 붙어 있다(화면 옆은 뒤로 가기 제스처와 겹친다).
    // 평소에는 얇은 손잡이, 붓을 한 번 더 누르면 같은 자리에서 자세한 막대로 바뀐다. 버튼바를 접으면 화면을 비우려는
    // 것이라 함께 숨는다.
    val lane: @Composable () -> Unit = {
        if (toolSelected && !eyedropArmed && (!collapsed || panelOpen)) {
            val along = if (containerHeightPx <= 0f) 300.dp else (with(density) { containerHeightPx.toDp() } - 48.dp).coerceIn(160.dp, 340.dp)
            BrushSliders(
                sizeDp, sizeRange, opacity,
                tint = if (erasing) MaterialTheme.colorScheme.onSurfaceVariant else Color(color),
                onSize = onSize, onOpacity = onOpacity, compact = !panelOpen, dock = dock,
                modifier = if (vertical) Modifier.height(along)
                else Modifier.padding(horizontal = if (panelOpen) 10.dp else 30.dp).widthIn(max = ToolbarMaxWidth).fillMaxWidth(),
            )
        }
    }

    val toolbarPadding = PaddingValues(
        start = if (dock == ToolbarDock.RIGHT) LaneGap else 10.dp, end = if (dock == ToolbarDock.LEFT) LaneGap else 10.dp,
        top = when (dock) { ToolbarDock.TOP -> 8.dp; ToolbarDock.BOTTOM -> LaneGap; else -> 10.dp },
        bottom = if (dock == ToolbarDock.TOP) LaneGap else 10.dp,
    )
    val bar: @Composable () -> Unit = {
        Surface(
            shape = CircleShape, color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp, tonalElevation = 2.dp,
            // 카메라 구멍과 겹치지 않게 그만큼 안쪽에 둔다.
            modifier = Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(toolbarPadding)
                .then(if (fillToolbarWidth) Modifier.widthIn(max = ToolbarMaxWidth).fillMaxWidth() else Modifier)
                .then(surfaceDragModifier)
                .onGloballyPositioned { surfaceRootPos = it.positionInRoot() },
        ) {
            when {
                vertical -> Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { tools() }
                collapsed -> Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) { tools() }
                // 폭에 맞춰 고르게 벌리고, 아주 좁은 화면에서만 옆으로 밀린다.
                else -> BoxWithConstraints {
                    val width = maxWidth
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).widthIn(min = width).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) { tools() }
                }
            }
        }
    }

    if (vertical) Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (dock == ToolbarDock.RIGHT) lane()
        bar()
        if (dock == ToolbarDock.LEFT) lane()
    } else Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (dock == ToolbarDock.BOTTOM) lane()
        bar()
        if (dock == ToolbarDock.TOP) lane()
    }
}

/** 버튼바와 굵기/불투명도 손잡이 사이의 틈. */
private val LaneGap = 4.dp
private val LaneOpenThickness = 40.dp
private val GripLength = 44.dp
private val GripThickness = 6.dp
/** 보이는 손잡이보다 넓게 잡아야 손가락으로 잡기 쉽다. */
private val GripTouchThickness = 32.dp
private val SliderThumbPad = 18.dp

/** 버튼바에 붙는 굵기/불투명도 막대 한 쌍. 가로면 오른쪽, 세로면 위쪽으로 갈수록 커진다. [compact]면 바탕 없이 얇은
 *  손잡이만 보이고, 아니면 굵어지는 모양과 진해지는 색이 보이는 막대가 된다. 만지는 동안에만 값을 옆에 보여 준다. */
@Composable
private fun BrushSliders(
    sizeDp: Float, sizeRange: ClosedFloatingPointRange<Float>, opacity: Float, tint: Color,
    onSize: (Float) -> Unit, onOpacity: (Float) -> Unit, compact: Boolean, dock: ToolbarDock, modifier: Modifier,
) {
    val vertical = dock == ToolbarDock.LEFT || dock == ToolbarDock.RIGHT
    val span = sizeRange.endInclusive - sizeRange.start
    val sizeFraction = ((sizeDp - sizeRange.start) / span).coerceIn(0f, 1f)
    val opacityFraction = (opacity / 100f).coerceIn(0f, 1f)
    val idle = MaterialTheme.colorScheme.outlineVariant
    val edge = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val dot = @Composable {
        Box(Modifier.size(6.dp + 38.dp * sizeFraction).clip(CircleShape).background(tint.copy(alpha = opacityFraction)).border(1.dp, edge, CircleShape))
    }
    val size: @Composable (Modifier) -> Unit = { m ->
        BrushSlider(sizeFraction, "굵기", "굵기 ${sizeLevel(sizeDp, sizeRange)}", { onSize(sizeRange.start + it * span) }, compact, dock, dot, m) { at, from, to, thumb ->
            val thin = 1.5.dp.toPx(); val wide = 8.dp.toPx()
            val wedge = Path().apply {
                listOf(at(from, -thin), at(to, -wide), at(to, wide), at(from, thin)).forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
                close()
            }
            drawPath(wedge, idle)
            val now = at(thumb, 0f)
            if (vertical) clipRect(top = now.y) { drawPath(wedge, tint) } else clipRect(right = now.x) { drawPath(wedge, tint) }
            drawPath(wedge, edge, style = Stroke(1.dp.toPx()))
        }
    }
    val fade: @Composable (Modifier) -> Unit = { m ->
        BrushSlider(opacityFraction, "불투명도", "불투명도 ${opacity.toInt()}", { onOpacity(it * 100f) }, compact, dock, dot, m) { at, from, to, _ ->
            val half = 8.dp.toPx()
            val a = at(from, -half); val b = at(to, half)
            val corner = Offset(min(a.x, b.x), min(a.y, b.y)); val box = Size(abs(b.x - a.x), abs(b.y - a.y))
            drawRoundRect(Brush.linearGradient(listOf(tint.copy(alpha = 0.05f), tint), at(from, 0f), at(to, 0f)), corner, box, CornerRadius(half))
            drawRoundRect(edge, corner, box, CornerRadius(half), Stroke(1.dp.toPx()))
        }
    }
    // 가로는 굵기가 왼쪽, 세로는 위쪽.
    val pair: @Composable () -> Unit = {
        val thick = if (compact) GripTouchThickness else LaneOpenThickness
        val gap = Arrangement.spacedBy(if (compact) 16.dp else 0.dp)
        if (vertical) Column(Modifier.width(thick), verticalArrangement = gap, horizontalAlignment = Alignment.CenterHorizontally) {
            size(Modifier.weight(1f).fillMaxWidth()); if (!compact) ToolbarDivider(vertical = true); fade(Modifier.weight(1f).fillMaxWidth())
        } else Row(Modifier.height(thick), horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
            size(Modifier.weight(1f).fillMaxHeight()); if (!compact) ToolbarDivider(vertical = false); fade(Modifier.weight(1f).fillMaxHeight())
        }
    }
    if (compact) Box(modifier) { pair() }
    else Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))) { pair() }
}

/** [BrushSliders]의 한쪽. [track]은 막대 길이 방향 위치와 가운데에서 벗어난 정도를 화면 좌표로 바꿔 주는 `at`으로 그린다. */
@Composable
private fun BrushSlider(
    fraction: Float, label: String, valueText: String, onFraction: (Float) -> Unit, compact: Boolean, dock: ToolbarDock,
    dot: @Composable () -> Unit, modifier: Modifier,
    track: DrawScope.(at: (along: Float, across: Float) -> Offset, from: Float, to: Float, thumb: Float) -> Unit,
) {
    val vertical = dock == ToolbarDock.LEFT || dock == ToolbarDock.RIGHT
    val value by rememberUpdatedState(fraction)
    val change by rememberUpdatedState(onFraction)
    var held by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = Modifier.semantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
        setProgress { change(it.coerceIn(0f, 1f)); true }
    }
    // 손잡이는 버튼바에 가까운 쪽에 붙인다.
    val nearBar = when (dock) {
        ToolbarDock.TOP -> Alignment.TopStart
        ToolbarDock.BOTTOM -> Alignment.BottomStart
        ToolbarDock.LEFT -> Alignment.TopStart
        ToolbarDock.RIGHT -> Alignment.TopEnd
    }
    BoxWithConstraints(modifier, contentAlignment = nearBar) {
        if (compact) {
            val travel = with(LocalDensity.current) { ((if (vertical) maxHeight else maxWidth) - GripLength).toPx() }.coerceAtLeast(1f)
            val placed = remember { IntArray(1) } // 손잡이가 실제로 놓인 자리(px)
            Box((if (vertical) Modifier.padding(horizontal = 2.dp).width(2.dp).fillMaxHeight() else Modifier.padding(vertical = 2.dp).height(2.dp).fillMaxWidth())
                .background(idle.copy(alpha = 0.22f), CircleShape))
            Box(
                Modifier.offset {
                    val at = ((if (vertical) 1f - fraction else fraction) * travel).roundToInt()
                    placed[0] = at
                    if (vertical) IntOffset(0, at) else IntOffset(at, 0)
                }
                    .then(if (vertical) Modifier.size(GripTouchThickness, GripLength) else Modifier.size(GripLength, GripTouchThickness))
                    .then(spoken)
                    .pointerInput(travel, vertical) {
                        // 터치 좌표는 움직이는 손잡이 기준이라, 손잡이가 놓인 자리를 더해 제자리 기준으로 바꾼다.
                        fun where(p: Offset) = if (vertical) -(placed[0] + p.y) else placed[0] + p.x
                        var from = 0f
                        var start = 0f
                        holdAndDrag({ held = it }, onDown = { from = value; start = where(it) }) { change((from + (where(it) - start) / travel).coerceIn(0f, 1f)) }
                    },
                contentAlignment = nearBar,
            ) {
                Box((if (vertical) Modifier.size(GripThickness, GripLength) else Modifier.size(GripLength, GripThickness))
                    .background(if (held) accent else idle.copy(alpha = 0.7f), CircleShape))
            }
        } else Canvas(
            Modifier.fillMaxSize().then(spoken).pointerInput(vertical) {
                val pad = SliderThumbPad.toPx()
                fun move(p: Offset) {
                    val length = (if (vertical) size.height else size.width).toFloat()
                    change((((if (vertical) length - p.y else p.x) - pad) / (length - 2 * pad)).coerceIn(0f, 1f))
                }
                holdAndDrag({ held = it }, onDown = ::move, onDrag = ::move)
            },
        ) {
            val length = if (vertical) size.height else size.width
            val middle = (if (vertical) size.width else size.height) / 2
            val at = { along: Float, across: Float -> if (vertical) Offset(middle + across, length - along) else Offset(along, middle + across) }
            val pad = SliderThumbPad.toPx()
            val thumb = pad + fraction * (length - 2 * pad)
            track(at, pad, length - pad, thumb)
            drawCircle(Color.White, 11.dp.toPx(), at(thumb, 0f))
            drawCircle(accent, 9.5.dp.toPx(), at(thumb, 0f), style = Stroke(3.dp.toPx()))
        }
        if (held) {
            val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
            Popup(remember(fraction, dock) { ValueAnchor(dock, fraction, gap) }, null, PopupProperties(focusable = false)) {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, tonalElevation = 3.dp) {
                    Column(Modifier.size(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(54.dp), contentAlignment = Alignment.Center) { dot() }
                        Text(valueText, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** 닿는 순간부터 뗄 때까지의 손가락 위치를 알려 준다. */
private suspend fun PointerInputScope.holdAndDrag(onHeld: (Boolean) -> Unit, onDown: (Offset) -> Unit, onDrag: (Offset) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    onHeld(true)
    try {
        onDown(down.position)
        while (true) {
            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) break
            onDrag(c.position)
            c.consume()
        }
    } finally { onHeld(false) }
}

/** 값 표시를 손잡이 옆, 버튼바 반대쪽에 띄운다. */
private class ValueAnchor(private val dock: ToolbarDock, private val fraction: Float, private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = when (dock) {
            ToolbarDock.LEFT -> anchorBounds.right + gapPx
            ToolbarDock.RIGHT -> anchorBounds.left - popupContentSize.width - gapPx
            else -> anchorBounds.left + (anchorBounds.width * fraction).roundToInt() - popupContentSize.width / 2
        }
        val y = when (dock) {
            ToolbarDock.TOP -> anchorBounds.bottom + gapPx
            ToolbarDock.BOTTOM -> anchorBounds.top - popupContentSize.height - gapPx
            else -> anchorBounds.top + (anchorBounds.height * (1f - fraction)).roundToInt() - popupContentSize.height / 2
        }
        return IntOffset(
            x.coerceIn(gapPx, (windowSize.width - popupContentSize.width - gapPx).coerceAtLeast(gapPx)),
            y.coerceIn(gapPx, (windowSize.height - popupContentSize.height - gapPx).coerceAtLeast(gapPx)),
        )
    }
}

/** 색 버튼을 누르면 열리는 한 줄 — 즐겨찾기 색(고른 색을 다시 누르면 편집), 색상환, 팔레트, 스포이드. */
@Composable
private fun ColorMenu(
    favorites: List<Long>, color: Long, erasing: Boolean, onPick: (Long) -> Unit, onEdit: (Int) -> Unit,
    onWheel: () -> Unit, onPalette: () -> Unit, onEyedrop: () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            favorites.forEachIndexed { i, c ->
                val on = !erasing && c == color
                Box(Modifier.size(ButtonTapSize).clip(CircleShape).background(Color(c))
                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color(0x33000000), CircleShape)
                    .clickable(onClickLabel = "즐겨찾기 색상 ${i + 1}") { if (on) onEdit(i) else onPick(c) })
            }
            Box(Modifier.size(ButtonTapSize).clip(CircleShape).background(Brush.sweepGradient(HueWheel))
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                .clickable(onClickLabel = "사용자 지정 색상 고르기", onClick = onWheel))
            IconBtn(Icons.Filled.Palette, "팔레트", onClick = onPalette)
            IconBtn(Icons.Filled.Colorize, "스포이드", onClick = onEyedrop)
        }
    }
}

/** 화면 설정 버튼 — 버튼바 맨 끝에 들어가고, 누르면 이름이 적힌 목록이 열린다. 하나를 고르거나 바깥을
 *  누르면 닫힌다. 콜백이 null인 항목은 목록에서 빠진다. */
@Composable
fun ScreenControls(
    onOpenPages: (() -> Unit)? = null,
    onReadMode: (() -> Unit)? = null,
    onRotate: (() -> Unit)? = null,
    /** 화면 잠금: freezes pinch zoom/pan and the 90° rotate button so they can't be nudged by accident
     *  mid-drawing; drawing itself is unaffected. Icon reflects current state. */
    locked: Boolean = false,
    onToggleLock: (() -> Unit)? = null,
    /** 전체화면: hides the system status/nav bars for more drawing room. Icon reflects current state. */
    fullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    /** 지금 페이지를 이미지로 내보내기(스케치북 페이지 편집화면 전용, 2026-08-30 요청) — null이면
     *  이 메뉴에 항목 자체가 안 뜬다. */
    onDownload: (() -> Unit)? = null,
    /** 공유 스케치북 전용 — 초대 코드 창을 연다. */
    onInvite: (() -> Unit)? = null,
    /** 저장하고 캔버스에서 나가기 — 시스템 뒤로가기와 같은 일을 한다. 캔버스 위에 상시 버튼을 두지
     *  않기로 한 결정은 그대로 두고 이 메뉴 안에만 넣는다(2026-12-31). */
    onExit: (() -> Unit)? = null,
    /** 버튼바를 작게 접기. 이미 접혀 있으면 null로 넘긴다. */
    onCollapseBar: (() -> Unit)? = null,
    dock: ToolbarDock = ToolbarDock.TOP,
) {
    var expanded by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val edgeMargin = with(LocalDensity.current) { 12.dp.roundToPx() }
    val anchor = when (dock) {
        ToolbarDock.TOP -> BelowAnchor(gap, edgeMargin)
        ToolbarDock.BOTTOM -> AboveAnchor(gap, edgeMargin)
        ToolbarDock.LEFT -> SideAnchor(gap, toRight = true, edgeMarginPx = edgeMargin)
        ToolbarDock.RIGHT -> SideAnchor(gap, toRight = false, edgeMarginPx = edgeMargin)
    }
    Box {
        IconBtn(Icons.Filled.Tune, "화면 설정 열기", onClick = { expanded = true })
        if (expanded) {
            Popup(anchor, { expanded = false }, PopupProperties(focusable = true)) {
                Surface(
                    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 10.dp, tonalElevation = 3.dp,
                ) {
                    @Composable
                    fun item(icon: ImageVector, label: String, tint: Color = MaterialTheme.colorScheme.onSurface, action: () -> Unit) =
                        MenuRow(icon, label, tint) { expanded = false; action() }
                    Column(Modifier.width(204.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                        val on = MaterialTheme.colorScheme.primary
                        val normal = MaterialTheme.colorScheme.onSurface
                        onOpenPages?.let { item(IconLayersLine, "페이지", action = it) }
                        onReadMode?.let { item(IconBookLine, "읽기모드", action = it) }
                        // 잠긴 동안은 BrushView.rotate()가 아무 일도 하지 않으므로 흐리게 보여 준다.
                        onRotate?.let { item(IconRotateLine, "90° 회전", normal.copy(alpha = if (locked) 0.35f else 1f), it) }
                        onToggleLock?.let {
                            item(if (locked) Icons.Filled.Lock else Icons.Filled.LockOpen, if (locked) "화면 잠금 해제" else "화면 잠금", if (locked) on else normal, it)
                        }
                        onToggleFullscreen?.let {
                            item(if (fullscreen) Icons.Filled.FullscreenExit else IconFullscreenLine, if (fullscreen) "전체화면 종료" else "전체화면", action = it)
                        }
                        onDownload?.let { item(Icons.Filled.FileDownload, "이미지로 저장", action = it) }
                        onInvite?.let { item(Icons.Filled.PersonAddAlt1, "초대하기", action = it) }
                        onCollapseBar?.let { item(Icons.Filled.ExpandLess, "버튼바 최소화", action = it) }
                        onExit?.let {
                            Box(Modifier.padding(horizontal = 18.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            item(Icons.AutoMirrored.Filled.ExitToApp, "나가기", action = it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(46.dp).clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, color = tint, fontSize = 15.sp)
    }
}

private fun currentToolIcon(brush: BrushType, erasing: Boolean): Int = when {
    erasing -> R.drawable.brush_eraser
    brush == BrushType.BALL -> R.drawable.brush_pen
    brush == BrushType.PEN -> R.drawable.brush_fountain
    brush == BrushType.CRAYON -> R.drawable.brush_crayon
    brush == BrushType.GOUACHE -> R.drawable.brush_gouache
    brush == BrushType.WATER_DRY -> R.drawable.brush_water_dry
    brush == BrushType.INK -> R.drawable.brush_ink
    brush == BrushType.OIL -> R.drawable.brush_oil
    else -> R.drawable.brush_water_wet
}

/** Floating colour-preview bubble for the eyedropper — sits above the fingertip and follows it while
 *  armed/dragging on the canvas, so it's obvious a colour is being picked (and which one). [xPx]/[yPx]
 *  are raw screen px in the same coordinate space as the BrushView it's overlaid on. */
@Composable
fun EyedropFloatingPreview(colorArgb: Int, xPx: Float, yPx: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val sizePx = 52f * density
    val liftPx = 64f * density
    Box(
        modifier
            .offset { IntOffset((xPx - sizePx / 2f).roundToInt(), (yPx - liftPx - sizePx / 2f).roundToInt()) }
            .size(52.dp)
            .shadow(8.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(Color(colorArgb))
            .border(3.dp, Color.White, CircleShape),
    )
}

/** 라소 선택 영역 바로 위에 뜨는 삭제 버튼 — BrushView.onLassoSelectionChanged가 주는 화면 px
 *  좌표를 그대로 써서 [EyedropFloatingPreview]와 같은 방식으로 캔버스 위에 직접 띄운다(별도
 *  Popup이 아니라, BrushView를 담은 Box 안에 형제로 넣어 쓰는 오버레이). */
@Composable
fun LassoDeleteButton(xPx: Float, yPx: Float, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val sizePx = 40f * density
    val liftPx = 46f * density
    Box(
        modifier
            .offset { IntOffset((xPx - sizePx / 2f).roundToInt(), (yPx - liftPx).roundToInt()) }
            .size(40.dp)
            .shadow(6.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .bounceClick(onClick = onDelete),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Delete, "선택 영역 지우기", tint = Color(0xFFE85555))
    }
}

/** 라소 선택 영역 바로 위, [LassoDeleteButton] 왼쪽에 뜨는 "선택 영역 저장" 버튼 — 선택한 부분만
 *  bounding box 크기로 잘라 투명 배경 PNG로 갤러리에 저장한다(스케치북 페이지 편집화면 전용,
 *  2026-08-30 요청). 삭제 버튼과 짝을 맞춰 간격(48dp)만큼 왼쪽에 둔다. */
@Composable
fun LassoSaveButton(xPx: Float, yPx: Float, onSave: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val sizePx = 40f * density
    val liftPx = 46f * density
    val gapPx = 48f * density
    Box(
        modifier
            .offset { IntOffset((xPx - sizePx / 2f - gapPx).roundToInt(), (yPx - liftPx).roundToInt()) }
            .size(40.dp)
            .shadow(6.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .bounceClick(onClick = onSave),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.FileDownload, "선택 영역 저장", tint = MaterialTheme.colorScheme.primary)
    }
}

/** 실제 dp 값과 무관하게, 슬라이더 내 위치를 1~30 단계 번호로 환산 (표시는 모든 브러시 공통, 범위는 브러시별). */
private fun sizeLevel(sizeDp: Float, range: ClosedFloatingPointRange<Float>): Int {
    val fraction = ((sizeDp - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    return (fraction * (SliderStepCount + 1)).roundToInt() + 1
}

/** 지우개 전용 "경계 블러" 패널 — 굵기/불투명도는 이제 상단 바에서 항상 조절하니, 지우개만 갖는
 *  블러는 그대로 기존처럼(선택된 지우개를 다시 탭 — 또는 최소화 모드에선 길게 눌러) 여는 팝업으로
 *  남긴다. 전체 지우기 버튼은 원래 버튼바 상단(되돌리기/다시실행 옆)에 따로 있었는데, 이 슬라이더
 *  우측으로 옮겨왔다(2026-08-29, 기존 버튼은 삭제).*/
@Composable
private fun BlurPanel(blur: Float, onBlur: (Float) -> Unit, onClear: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Row(
            Modifier.width(288.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                IconSliderRow(Icons.Filled.BlurOn, "경계 블러", "${blur.toInt()}", blur, BlurRange, onBlur)
            }
            Spacer(Modifier.width(8.dp))
            IconBtn(Icons.Filled.Delete, "전체 지우기", tint = Color(0xFFE85555), onClick = onClear)
        }
    }
}

// 슬라이드 단계 수(30단계) = steps(양 끝 제외 중간값 개수) + 2
internal const val SliderStepCount = 28
// 캔버스 px 기준 굵기 범위 — strokeSize가 화면 밀도/fitScale 나누기 없이 캔버스에 그대로 찍히는
// 값으로 바뀌면서(2026-08-17), 예전 2~48(화면 dp 기준, 실제로는 밀도·fitScale로 몇 배 증폭되던 값)
// 그대로 두면 캔버스에서 거의 안 보일 만큼 얇아져서 2배로 올림. Dimens.Brush.* 기본값도 같이 올렸음.
// 최소/최대 굵기 — 굵기 슬라이더가 오갈 수 있는 양 끝값. 둘 다 여기서 직접 숫자를 바꾸면 된다.
internal const val MinBrushSize = 4f
internal const val MaxBrushSize = 96f
private val BlurRange = 0f..32f
private val SliderAccentColor = Color(0xFFE85555)
// RGB/HSL 슬라이더 전용 — 이 슬라이더가 조절하는 값 자체가 색상이라, 트랙까지 색이 있으면 어떤 색을
// 만들고 있는지 헷갈린다. 무채색으로 고정.
private val NeutralSliderAccentColor = Color(0xFF8A8A8A)
internal val SliderThumbSize = 30.dp
internal val SliderThumbTouchSize = 40.dp
internal val SliderTrackHeight = 6.dp

/** 브러시별 굵기 슬라이더 최소/최대값(Dimens.Brush 기준) — 펜처럼 가는 도구와 수채화처럼 굵은 도구가
 *  같은 범위를 쓰면 세밀한 조절이 어려워서 브러시 기본값 스케일에 맞춰 나눠뒀다. */
internal fun brushSizeRange(brush: BrushType): ClosedFloatingPointRange<Float> = when (brush) {
    BrushType.BALL, BrushType.PEN -> Dimens.Brush.penMinWidth..Dimens.Brush.penMaxWidth
    BrushType.CRAYON -> Dimens.Brush.crayonMinWidth..Dimens.Brush.crayonMaxWidth
    BrushType.WATER, BrushType.WATER_DRY -> Dimens.Brush.waterMinWidth..Dimens.Brush.waterMaxWidth
    BrushType.INK -> Dimens.Brush.inkMinWidth..Dimens.Brush.inkMaxWidth
    BrushType.GOUACHE -> Dimens.Brush.gouacheMinWidth..Dimens.Brush.gouacheMaxWidth
    BrushType.OIL -> Dimens.Brush.oilMinWidth..Dimens.Brush.oilMaxWidth
}
internal val EraserSizeRange = Dimens.Brush.eraserMinWidth..Dimens.Brush.eraserMaxWidth

/** 브러시 굵기/투명도 슬라이더와 동일한 트랙+썸 디자인 — 다른 화면(예: 일기 달력 오버레이 설정)에서도
 *  같은 룩을 쓰되 강조색만 바꾸고 싶을 때를 위해 `accentColor`를 파라미터로 열어둠(기본값은 기존 브러시 빨강).
 *  `onThumbClick`을 넘기면 썸을 탭했을 때(드래그가 아니라 탭) 호출된다 — 값을 직접 타이핑으로
 *  입력하는 UI(달력 오버레이 글자 크기)를 여는 용도. 기본은 null이라 기존 브러시 쪽엔 영향 없음. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IconSliderRow(icon: ImageVector, contentDescription: String, valueText: String, value: Float,
                          range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, accentColor: Color = SliderAccentColor,
                          onThumbClick: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = SliderStepCount,
            track = { state -> GradientSliderTrack(state, accentColor) },
            thumb = { RingSliderThumb(valueText, accentColor, onThumbClick) },
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GradientSliderTrack(state: SliderState, accentColor: Color = SliderAccentColor) {
    val span = state.valueRange.endInclusive - state.valueRange.start
    val fraction = if (span == 0f) 0f else ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
    val inactiveColor = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(SliderThumbTouchSize)
    ) {
        val strokeWidthPx = SliderTrackHeight.toPx()
        val y = size.height / 2f
        val thumbX = size.width * fraction
        drawLine(
            color = inactiveColor,
            start = Offset(thumbX, y),
            end = Offset(size.width, y),
            strokeWidth = strokeWidthPx,
            cap = StrokeCap.Round,
        )
        if (thumbX > 0f) {
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(accentColor, accentColor.copy(alpha = 0.55f)),
                    startX = 0f,
                    endX = thumbX,
                ),
                start = Offset(0f, y),
                end = Offset(thumbX, y),
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
internal fun RingSliderThumb(valueText: String, accentColor: Color = SliderAccentColor, onThumbClick: (() -> Unit)? = null) {
    Box(Modifier.size(SliderThumbTouchSize), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(SliderThumbSize)
                .shadow(3.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Color(0x1F000000), CircleShape)
                .let { m ->
                    if (onThumbClick != null) {
                        m.clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onThumbClick,
                        )
                    } else m
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(valueText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor)
        }
    }
}

/** macOS "색상휠" 탭과 같은 구성: 원형 색상+채도 휠, 그 아래 밝기 바, RGB/HSL 탭, 그리고
 *  (브러시 툴바에서 열 때만) 스포이드(2026-08-27, 불투명도 슬라이더는 브러시 자체 설정과
 *  중복이라 뺐음 — 즐겨찾기 미리보기도 같은 이유로 이미 뺀 상태). 표지색·달력 오버레이 색상
 *  등 브러시가 아닌 곳에서도 재사용하므로 [onEyedrop]은 선택 — null이면(기본값) 해당 구역을
 *  아예 그리지 않는다. */
@Composable
internal fun ColorPickerCard(
    color: Long, onColor: (Long) -> Unit,
    onEyedrop: (() -> Unit)? = null,
    librarySwatch: LibrarySwatchContext? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    // PickVisualMedia()는 equals()가 없어 매번 새 인스턴스를 넘기면 rememberLauncherForActivityResult가
    // "계약이 바뀌었다"고 보고 매 재구성마다 ActivityResultRegistry에 재등록한다 — 이 카드는 색상휠/
    // RGB/HSL 슬라이더를 드래그하는 매 프레임 재구성되므로(hue/sat/value를 직접 읽음) remember로
    // 인스턴스를 고정해 그 churn을 없앤다.
    val pickImage = rememberLauncherForActivityResult(remember { ActivityResultContracts.PickVisualMedia() }) { uri: Uri? ->
        if (uri != null) scope.launch {
            val decoded = withContext(Dispatchers.IO) { runCatching { decodeCoverBitmap(context, uri, 1200) }.getOrNull() }
            if (decoded != null) {
                pickedBitmap = decoded
            } else {
                Toast.makeText(context, "이미지를 불러오지 못했습니다. 다른 이미지를 선택해주세요.", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val init = remember { FloatArray(3).also { AndroidColor.colorToHSV((color and 0xFFFFFFFF).toInt(), it) } }
    var hue by remember { mutableFloatStateOf(init[0]) }
    var sat by remember { mutableFloatStateOf(init[1]) }
    var value by remember { mutableFloatStateOf(init[2]) }
    // 원형 휠/밝기 막대의 pointerInput(Unit)은 처음 구성될 때 딱 한 번만 코루틴을 띄우고 계속 재사용
    // 하므로(키가 상수라 재구성돼도 새로 안 뜸), 그 안에서 emit()이 부르는 값은 "호출 시점에 다시
    // 계산"해야 한다 — currentPacked를 val로 미리 굳혀두면 첫 구성 때의 색이 통째로 고정돼버려서
    // 휠 손잡이는 움직여도 실제 색은 안 바뀌는 버그가 났다(2026-08-27, bounceClick과 같은 스테일
    // 클로저 패턴). emit()은 함수 본문에서 매번 새로 읽어 계산하고, current는 렌더링 전용이라
    // val로 둬도 안전하다(재구성될 때마다 다시 계산됨).
    fun packedColor() = (AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)).toLong() and 0xFFFFFFFF) or 0xFF000000L
    fun emit() = onColor(packedColor())
    val currentPacked = packedColor()
    val current = Color(currentPacked)

    var tab by remember { mutableStateOf(PickerTab.WHEEL) }

    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Column(Modifier.width(260.dp).padding(16.dp)) {
            // 상단 탭: 휠 / RGB / HSL — 한 번에 하나만 보여서 카드가 셋 다 항상 펼쳐 보일 때보다
            // 훨씬 덜 길다(macOS 색상피커 탭 구성과 동일, 2026-08-26).
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerTabIcon(tab == PickerTab.WHEEL, "색상휠", { tab = PickerTab.WHEEL }) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(Brush.sweepGradient(HueWheel)))
                }
                PickerTabIcon(tab == PickerTab.RGB, "RGB 슬라이더", { tab = PickerTab.RGB }) {
                    Text("RGB", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                PickerTabIcon(tab == PickerTab.HSL, "HSL 슬라이더", { tab = PickerTab.HSL }) {
                    Text("HSL", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
            when (tab) {
                PickerTab.WHEEL -> {
                    // 원형 휠: 각도=색상, 중심에서의 거리=채도 (밝기는 아래 별도 막대) — sweepGradient(색상)
                    // 위에 중심이 불투명 흰색인 radialGradient를 정상 알파합성으로 겹쳐서, 중심에 가까울수록
                    // 흰색과 섞여 채도가 낮아지는 정확한 HSV(V=1 단면) 색을 얻는다.
                    Box(
                        Modifier.fillMaxWidth().height(220.dp)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        // S펜은 화면에 닿기 전에도(호버) 포인터 이벤트를 보낸다 — pressed
                                        // 체크 없이 위치만 읽으면 펜이 화면 위에 뜬 채로 지나가기만 해도
                                        // 색이 바뀌어버린다("화면보다 약간 위에서 인식", 2026-09-10).
                                        val change = awaitPointerEvent().changes.first()
                                        if (!change.pressed) continue
                                        val p = change.position
                                        val cx = size.width / 2f; val cy = size.height / 2f
                                        val radius = min(cx, cy)
                                        val dx = p.x - cx; val dy = p.y - cy
                                        val dist = sqrt(dx * dx + dy * dy).coerceAtMost(radius)
                                        var angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                                        if (angle < 0f) angle += 360f
                                        hue = angle
                                        sat = if (radius > 0f) dist / radius else 0f
                                        emit()
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val radius = min(size.width, size.height) / 2f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(brush = Brush.sweepGradient(HueWheel), radius = radius, center = center)
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center = center, radius = radius),
                                radius = radius, center = center,
                            )
                            val angleRad = Math.toRadians(hue.toDouble())
                            val pointR = sat * radius
                            val p = Offset(center.x + (cos(angleRad) * pointR).toFloat(), center.y + (sin(angleRad) * pointR).toFloat())
                            drawCircle(Color.White, 7.dp.toPx(), p, style = Stroke(2.5f.dp.toPx()))
                            drawCircle(Color.Black.copy(alpha = 0.5f), 7.dp.toPx(), p, style = Stroke(1.dp.toPx()))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    // 밝기(Value) 막대 — RGB/HSL 탭처럼 "여기로 옮기면 이 색"을 미리 볼 수 있게
                    // 지금 휠에서 고른 색상·채도를 반영한다(2026-09-09, 예전엔 색상과 무관하게 항상
                    // 흰색~검정만 보여줘서 흑백 막대처럼 보인다는 피드백). 오른쪽 끝(V=0)은 색상·채도가
                    // 뭐든 항상 검정이라 그대로 두고, 왼쪽 끝(V=1)만 지금 색상·채도의 가장 밝은 색으로.
                    val brightnessTrackColors = remember(hue, sat) {
                        listOf(Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, 1f))), Color.Black)
                    }
                    Box(
                        Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(11.dp))
                            .background(Brush.horizontalGradient(brightnessTrackColors))
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val change = awaitPointerEvent().changes.first()
                                        if (!change.pressed) continue   // 호버 무시 — 위 원형 휠과 같은 이유
                                        value = (1f - change.position.x / size.width).coerceIn(0f, 1f)
                                        emit()
                                    }
                                }
                            },
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val r = size.height / 2f
                            val x = ((1f - value) * size.width).coerceIn(r, size.width - r)
                            drawCircle(Color.White, r - 1.dp.toPx(), Offset(x, r), style = Stroke(2.5f.dp.toPx()))
                            drawCircle(Color.Black.copy(alpha = 0.5f), r - 1.dp.toPx(), Offset(x, r), style = Stroke(1.dp.toPx()))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("#%06X".format(0xFFFFFF and AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))),
                        fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                PickerTab.RGB -> RgbSliders(hue, sat, value) { h, s, v -> hue = h; sat = s; value = v; emit() }
                PickerTab.HSL -> HslSliders(hue, sat, value) { h, s, v -> hue = h; sat = s; value = v; emit() }
            }
            if (onEyedrop != null || librarySwatch != null) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(current)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    if (onEyedrop != null) IconBtn(Icons.Filled.Colorize, "스포이드", onClick = onEyedrop)
                    if (librarySwatch != null) IconBtn(Icons.Filled.AddPhotoAlternate, "이미지에서") {
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                }
            }
            librarySwatch?.let { ls -> pickedBitmap?.let { bmp -> ImageEyedropperOverlay(bmp, ls, onDone = { pickedBitmap = null }) } }
        }
    }
}

private enum class PickerTab { WHEEL, RGB, HSL }

/** 색상 카드 상단의 작은 탭 버튼 — 선택된 쪽만 옅게 배경이 들어온다. */
@Composable
private fun PickerTabIcon(selected: Boolean, desc: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** RGB(0~255) 슬라이더 — 타이핑 입력이 아니라 브러시 굵기·불투명도와 같은 드래그 슬라이더 방식
 *  (2026-08-26). 내부적으로는 항상 HSV(휠이 쓰는 표현)로 환산해 돌려준다. */
@Composable
private fun RgbSliders(hue: Float, sat: Float, value: Float, onHsv: (Float, Float, Float) -> Unit) {
    val argb = remember(hue, sat, value) { AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)) }
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF

    fun commit(nr: Int, ng: Int, nb: Int) {
        val out = FloatArray(3)
        AndroidColor.RGBToHSV(nr.coerceIn(0, 255), ng.coerceIn(0, 255), nb.coerceIn(0, 255), out)
        onHsv(out[0], out[1], out[2])
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LabeledSliderRow("R", "$r", r.toFloat(), 0f..255f, listOf(Color(0, g, b), Color(255, g, b))) { commit(it.roundToInt(), g, b) }
        LabeledSliderRow("G", "$g", g.toFloat(), 0f..255f, listOf(Color(r, 0, b), Color(r, 255, b))) { commit(r, it.roundToInt(), b) }
        LabeledSliderRow("B", "$b", b.toFloat(), 0f..255f, listOf(Color(r, g, 0), Color(r, g, 255))) { commit(r, g, it.roundToInt()) }
    }
}

/** HSL(H 0~360, S/L 0~100) 슬라이더 — [RgbSliders]와 같은 카드를 다른 축으로 조절하는 쌍둥이 탭. */
@Composable
private fun HslSliders(hue: Float, sat: Float, value: Float, onHsv: (Float, Float, Float) -> Unit) {
    val argb = remember(hue, sat, value) { AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)) }
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val hsl = remember(hue, sat, value) { rgbToHsl(r, g, b) }

    fun commit(nh: Float, ns: Float, nl: Float) {
        val (nr, ng, nb) = hslToRgb(nh.coerceIn(0f, 360f), ns.coerceIn(0f, 1f), nl.coerceIn(0f, 1f))
        val out = FloatArray(3)
        AndroidColor.RGBToHSV(nr.coerceIn(0, 255), ng.coerceIn(0, 255), nb.coerceIn(0, 255), out)
        onHsv(out[0], out[1], out[2])
    }

    // 채도 막대는 지금 색상·밝기는 고정한 채 채도 0%(회색)~100%(꽉 찬 색)만 보여준다 — 밝기 막대는
    // 순수 검정~흰색(어떤 색이든 밝기 축은 똑같이 보이도록, 이미지 시안과 동일).
    val satColors = remember(hue, hsl.third) {
        val (r0, g0, b0) = hslToRgb(hue, 0f, hsl.third)
        val (r1, g1, b1) = hslToRgb(hue, 1f, hsl.third)
        listOf(Color(r0, g0, b0), Color(r1, g1, b1))
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LabeledSliderRow("H", "${hsl.first.roundToInt()}", hsl.first, 0f..360f, HueWheel) { commit(it, hsl.second, hsl.third) }
        LabeledSliderRow("S", "${(hsl.second * 100).roundToInt()}", hsl.second * 100f, 0f..100f, satColors) { commit(hsl.first, it / 100f, hsl.third) }
        LabeledSliderRow("L", "${(hsl.third * 100).roundToInt()}", hsl.third * 100f, 0f..100f, listOf(Color.Black, Color.White)) { commit(hsl.first, hsl.second, it / 100f) }
    }
}

/** [IconSliderRow]와 비슷한 라벨+슬라이더 한 줄이지만, 아이콘 대신 짧은 글자 라벨(R/G/B/H/S/L)을
 *  쓰고 트랙은 그 축을 움직이면 실제로 어떤 색이 되는지 양 끝~중간까지 그라디언트로 보여준다
 *  (2026-08-26, 무채색 트랙 대신 — 값 자체가 색이라 트랙에서 미리 보는 쪽이 더 쓸모 있었음). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabeledSliderRow(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, trackColors: List<Color>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(16.dp))
        Spacer(Modifier.width(10.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            track = { ColorGradientTrack(trackColors) },
            thumb = { RingSliderThumb(valueText, NeutralSliderAccentColor) },
            modifier = Modifier.weight(1f),
        )
    }
}

/** 슬라이더가 조절하는 축 전체(양 끝값)를 그대로 보여주는 트랙 — 지금 값까지만 칠하는 일반
 *  진행바(GradientSliderTrack)와 달리, 위치 전체가 "여기로 옮기면 이 색"이라는 미리보기라 처음부터
 *  끝까지 다 칠한다. */
@Composable
private fun ColorGradientTrack(colors: List<Color>) {
    Canvas(Modifier.fillMaxWidth().height(SliderThumbTouchSize)) {
        val strokeWidthPx = SliderTrackHeight.toPx()
        val y = size.height / 2f
        drawLine(brush = Brush.horizontalGradient(colors), start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
    }
}

/** RGB(0~255 각각) → HSL(H 0~360, S/L 0~1) — Android Color 클래스엔 HSL 변환이 없어 직접 구현. */
private fun rgbToHsl(r: Int, g: Int, b: Int): Triple<Float, Float, Float> {
    val rf = r / 255f; val gf = g / 255f; val bf = b / 255f
    val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf)
    val l = (max + min) / 2f
    if (max == min) return Triple(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = 60f * when (max) {
        rf -> ((gf - bf) / d) + (if (gf < bf) 6f else 0f)
        gf -> ((bf - rf) / d) + 2f
        else -> ((rf - gf) / d) + 4f
    }
    return Triple(h, s, l)
}

/** HSL(H 0~360, S/L 0~1) → RGB(0~255 각각). */
private fun hslToRgb(h: Float, s: Float, l: Float): Triple<Int, Int, Int> {
    if (s == 0f) { val v = (l * 255).roundToInt().coerceIn(0, 255); return Triple(v, v, v) }
    fun hue2rgb(p: Float, q: Float, tIn: Float): Float {
        var t = tIn
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    val hh = h / 360f
    val r = (hue2rgb(p, q, hh + 1f / 3f) * 255).roundToInt().coerceIn(0, 255)
    val g = (hue2rgb(p, q, hh) * 255).roundToInt().coerceIn(0, 255)
    val b = (hue2rgb(p, q, hh - 1f / 3f) * 255).roundToInt().coerceIn(0, 255)
    return Triple(r, g, b)
}

/** 팔레트(활성 라이브러리 최대 3개를 이어붙인 색상)를 흰 칸막이 팔레트에 짜 놓은 물감으로
 *  보여주는 팝업 — 탭하면 그 색을 고르고, 꾹 누르면 [onEdit]으로 그 칸의 색을 바꾼다. 어떤 라이브러리를
 *  쓸지 고르려면 위쪽 "관리" 버튼으로 [ColorLibraryManagerPopup]을 연다. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FavoritesGridPopup(
    palette: List<Long>, color: Long, erasing: Boolean,
    onColor: (Long) -> Unit, onEyedrop: () -> Unit = {},
    /** null이면 "관리" 버튼을 숨긴다(색만 고르는 폴라로이드 꾸미기 화면). */
    onManage: (() -> Unit)?,
    onEdit: ((Int) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    PaletteBoard {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("팔레트", style = MaterialTheme.typography.labelLarge)
                if (onManage != null) IconBtn(IconPaintTubeLine, "라이브러리 관리", tint = PaletteInk, onClick = onManage)
            }
            if (palette.isEmpty()) {
                Text(if (onManage != null) "선택된 라이브러리가 없어요 — \"관리\"에서 최대 3개를 골라주세요." else "켜 둔 팔레트가 없어요", style = MaterialTheme.typography.bodySmall)
            } else {
                FavoritesGrid(palette) { i, c, width ->
                    PaintWell(Color(c), i, selected = !erasing && c == color,
                        Modifier.size(width, WellHeight.dp).combinedClickable(
                            onClickLabel = "팔레트 색상 ${i + 1}", onLongClickLabel = "색 바꾸기",
                            onLongClick = onEdit?.takeIf { i < palette.size }?.let { edit -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); edit(i) } },
                        ) { onColor(c) })
                }
            }
        }
    }
}

/** 색상 라이브러리 목록 — 체크박스로 최대 [com.g1.sketchbook.data.ActiveLibraryCount]개를 골라
 *  팔레트를 구성한다. 각 줄을 탭하면 그 라이브러리의 7색 편집 화면([ColorLibraryDetailPopup])이
 *  열린다. 맨 아래 "새 라이브러리" 버튼은 [MaxLibraries]에 도달하면 비활성화된다. */
@Composable
private fun ColorLibraryManagerPopup(
    libraries: List<ColorLibrary>, activeLibraryIds: List<String>,
    onToggleActive: (String) -> Unit, onCreate: (String) -> Unit, onOpenLibrary: (ColorLibrary) -> Unit,
) {
    var createOpen by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Column(Modifier.width(260.dp).padding(16.dp)) {
            Text("색상 라이브러리 (${activeLibraryIds.size}/3 선택됨)", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                libraries.forEach { lib ->
                    val active = lib.id in activeLibraryIds
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpenLibrary(lib) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = active, onCheckedChange = { onToggleActive(lib.id) })
                        Spacer(Modifier.width(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            lib.colors.forEach { c -> Box(Modifier.size(12.dp).clip(CircleShape).background(Color(c))) }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(lib.name, modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (createOpen) {
                TextField(value = nameDraft, onValueChange = { nameDraft = it }, singleLine = true, placeholder = { Text("라이브러리 이름") })
                Row {
                    TextButton(onClick = {
                        onCreate(nameDraft.ifBlank { "라이브러리 ${libraries.size + 1}" })
                        nameDraft = ""; createOpen = false
                    }) { Text("추가") }
                    TextButton(onClick = { createOpen = false; nameDraft = "" }) { Text("취소") }
                }
            } else {
                TextButton(onClick = { createOpen = true }, enabled = libraries.size < MaxLibraries) {
                    Text(if (libraries.size < MaxLibraries) "+ 새 라이브러리" else "최대 ${MaxLibraries}개까지 만들 수 있어요")
                }
            }
        }
    }
}

/** 라이브러리 하나의 7색 편집 화면 — 이름 변경(입력하는 즉시 반영), 색상 하나씩 탭해서 바꾸기,
 *  삭제. */
@Composable
private fun ColorLibraryDetailPopup(
    library: ColorLibrary, onColorTap: (Int) -> Unit, onRename: (String) -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
) {
    var nameDraft by remember(library.id) { mutableStateOf(library.name) }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Column(Modifier.width(260.dp).padding(16.dp)) {
            TextField(
                value = nameDraft, onValueChange = { nameDraft = it; onRename(it) }, singleLine = true,
                textStyle = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                library.colors.forEachIndexed { i, c ->
                    Box(
                        Modifier.size(FavoriteSwatchSize).clip(CircleShape).background(Color(c))
                            .border(1.dp, Color(0x33000000), CircleShape)
                            .clickable(onClickLabel = "${i + 1}번째 색") { onColorTap(i) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row {
                TextButton(onClick = onDelete) { Text("삭제", color = Color(0xFFE85555)) }
                TextButton(onClick = onClose) { Text("닫기") }
            }
        }
    }
}

internal class AboveAnchor(private val gapPx: Int, private val edgeMarginPx: Int = 0) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val minX = edgeMarginPx
        val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(minX)
        val x = (anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2).coerceIn(minX, maxX)
        val y = (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

/** 버튼바가 위쪽 가장자리에 붙어있을 때용 — 팝업이 위로 열리면 화면 밖으로 나가므로 아래로 연다. */
private class BelowAnchor(private val gapPx: Int, private val edgeMarginPx: Int = 0) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val minX = edgeMarginPx
        val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(minX)
        val x = (anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2).coerceIn(minX, maxX)
        val y = (anchorBounds.bottom + gapPx).coerceAtMost((windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}

/** 버튼바가 좌/우 가장자리에 세로로 붙어있을 때용 — 팝업을 화면 안쪽(왼쪽 도킹이면 오른쪽으로,
 *  오른쪽 도킹이면 왼쪽으로)으로 연다. */
private class SideAnchor(private val gapPx: Int, private val toRight: Boolean, private val edgeMarginPx: Int = 0) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = if (toRight) anchorBounds.right + gapPx else anchorBounds.left - popupContentSize.width - gapPx
        val minY = edgeMarginPx
        val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx).coerceAtLeast(minY)
        val y = (anchorBounds.top + anchorBounds.height / 2 - popupContentSize.height / 2).coerceIn(minY, maxY)
        val minX = edgeMarginPx
        val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(minX)
        return IntOffset(x.coerceIn(minX, maxX), y)
    }
}

/** 붓·지우개 버튼 — 고른 도구는 옅은 원 위에 또렷하게 보인다. */
@Composable
private fun ToolBtn(icon: Int, desc: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Box(
        Modifier.size(36.dp).bounceClick { onClick() }.clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) { Image(painterResource(icon), desc, colorFilter = ColorFilter.tint(tint), modifier = Modifier.size(25.dp)) }
}

@Composable
private fun IconBtn(icon: ImageVector, desc: String, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Box(Modifier.size(ButtonTapSize).bounceClick { onClick() }, contentAlignment = Alignment.Center) { Icon(icon, desc, tint = tint) }
}

@Composable
private fun ToolbarDivider(vertical: Boolean) {
    // 구분선-버튼 이격거리는 이 함수가 아니라 fullContent를 그리는 바깥 Row/Column의
    // Arrangement.spacedBy(8dp, "그룹-구분선 간격")에서 조절한다 — 그룹 내부 버튼 간격(15dp)과는
    // 별도 값이라 여기서 더 손댈 건 없음(선 자체의 두께·길이만 담당).
    if (vertical) {
        Box(Modifier.height(1.dp).width(24.dp).background(MaterialTheme.colorScheme.outlineVariant)) // 구분선 선 두께(height)·길이(width)
    } else {
        Box(Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant)) // 구분선 선 두께(width)·길이(height)
    }
}
