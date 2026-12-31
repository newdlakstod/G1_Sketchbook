package com.g1.sketchbook.brush

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Opacity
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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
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

// 버튼바 서피스와 굵기/불투명도 그립 레인 사이 간격 — 둘이 맞닿는 쪽 여백만 이 값으로 좁힌다
// (화면 가장자리 쪽 여백은 그대로 10dp, 2026-08-29).
private val ToolbarGripGap = 2.dp

// 버튼바가 TOP에 펼쳐진 채 도킹되면 항상 우측 상단 고정인 ScreenControls(페이지/회전/잠금/전체화면
// 설정 버튼, 튠 아이콘)와 겹친다 — TOP일 때만 버튼바 오른쪽에 그 버튼이 들어갈 자리를 남겨 폭을
// 줄인다(2026-08-29). ScreenControls 쪽 자체 여백(10dp) + 원형 버튼 지름(6dp 패딩×2 + 30dp
// ButtonTapSize = 42dp) + 약간의 틈(8dp) = 60dp.
private val ScreenControlsClearance = 60.dp

/** 우측 상단에 원형 버튼이 [buttonCount]개 나란히 있을 때 TOP 버튼바가 비워둬야 할 폭 — 버튼 하나는
 *  좌우 여백까지 62dp(10+42+10)다. 공유 캔버스처럼 버튼이 2~3개인 화면에서 쓴다(2026-12-31). */
internal fun topButtonsClearance(buttonCount: Int): Dp =
    if (buttonCount <= 1) ScreenControlsClearance else 62.dp * buttonCount

// 즐겨찾기 그리드 — 카드 폭에 실제로 몇 칸이 들어가는지 계산해서 항상 3줄을 채운다("폭에 7개
// 들어가면 21개, 8개 들어가면 24개" 식, 2026-08-26). 카드 폭이 바뀌면 총 개수도 이 값들 그대로
// 다시 계산되므로, 지금 카드 폭 기준 결과(7×3=21)가 라이브러리 최대 개수(ActiveLibraryCount×
// LibraryColorCount=21, 2026-09-08)와 맞아떨어지게 맞춰뒀다.
private val FavoriteSwatchSize = 24.dp
private val FavoriteSwatchGap = 8.dp
private const val FavoriteGridRows = 3

/** [favorites]를 카드 폭에 맞는 칸 수 × [FavoriteGridRows]줄로 배치 — 칸 하나하나의 생김새/동작은
 *  호출부가 [cell]로 그린다(선택만 하는 미리보기용과, 다시 탭하면 편집 팝업이 뜨는 관리용이 서로
 *  다르게 그려야 해서 여기서는 배치만 책임진다). */
@Composable
private fun FavoritesGrid(favorites: List<Long>, modifier: Modifier = Modifier, cell: @Composable (index: Int, color: Long) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = ((maxWidth + FavoriteSwatchGap) / (FavoriteSwatchSize + FavoriteSwatchGap)).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(FavoriteSwatchGap)) {
            for (row in 0 until FavoriteGridRows) {
                Row(horizontalArrangement = Arrangement.spacedBy(FavoriteSwatchGap)) {
                    for (col in 0 until columns) {
                        val i = row * columns + col
                        cell(i, favorites.getOrElse(i) { BrushPalette[i % BrushPalette.size] })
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
    /** TOP에 펼쳐졌을 때 우측 상단 버튼들이 들어갈 폭 — 버튼이 여러 개면 [topButtonsClearance]로 넘긴다. */
    topEndClearance: Dp = ScreenControlsClearance,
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
    var confirmClear by remember { mutableStateOf(false) }
    // 지우개 전용 "경계 블러" 팝업 열림 상태 — 굵기/불투명도는 이제 항상 보이는 상단 바로 옮겨가서
    // 브러시별 팝업이 필요 없어졌고, 블러(지우개 전용)만 예전처럼 탭-토글 팝업으로 남았다.
    var openEraserPanel by remember { mutableStateOf(false) }
    var miniBrushPickerOpen by remember { mutableStateOf(false) }
    var collapsedSizePanelOpen by remember { mutableStateOf(false) } // 최소화 모드: 브러시 아이콘 길게 누르면 굵기/투명도 패널
    var brushCategoryExpanded by remember { mutableStateOf(true) } // 붓 종류(펜/연필/크레파스/수채화/지우개) 묶음 접기
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val screenEdgeMargin = with(LocalDensity.current) { 20.dp.roundToPx() }
    val vertical = dock == ToolbarDock.LEFT || dock == ToolbarDock.RIGHT
    val popupAnchor: PopupPositionProvider = when (dock) {
        ToolbarDock.BOTTOM -> AboveAnchor(gap)
        ToolbarDock.TOP -> BelowAnchor(gap)
        ToolbarDock.LEFT -> SideAnchor(gap, toRight = true)
        ToolbarDock.RIGHT -> SideAnchor(gap, toRight = false)
    }
    // 지우개 경계 블러 패널(BlurPanel) 전용 앵커 — 화면 가장자리에서 최소 20dp는 띄워서 뜨게 한다.
    val sizePopupAnchor: PopupPositionProvider = when (dock) {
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

    // 버튼바가 fillMaxWidth를 받는 조건(가로 도킹 + 펼침 상태)을 호출부의 barModifier와 동일하게
    // 복제 — modifier(정렬·드래그 오프셋 포함)는 이제 아래 Box 전체에 한 번만 걸리므로, 버튼바
    // Surface 자신의 너비 결정은 이 로컬 플래그로 따로 재현해야 예전과 같은 폭 동작이 유지된다.
    val fillToolbarWidth = !collapsed && !vertical
    val sizeRangeForGrip = if (erasing) EraserSizeRange else brushSizeRange(brush)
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
    // 그립 레인(굵기/불투명도 각각 절반씩)을 버튼바 Surface의 실제 렌더링 크기에 맞추기 위해
    // onGloballyPositioned로 실측 — 최소화·세로 도킹처럼 Surface가 내용물 크기로 줄어드는
    // 경우엔 이 실측값 없이는 레인 폭을 알 수 없다(고정폭 fillMaxWidth를 못 쓰는 경우).
    var toolbarSizePx by remember { mutableStateOf(IntSize.Zero) }

    // 버튼바 Surface와 그립 레인을 순서가 있는 Column/Row(아래)의 형제로 둔다 — 예전엔 Box 안에서
    // Surface와 그립을 각자 align()으로 겹쳐 배치했는데, Box는 넓은 쪽(Surface) 크기로만 자기 높이를
    // 잡아서 그립이 그 안쪽 가장자리에 얹히며 Surface와 겹쳐 보이는 문제가 있었다(TOP 도킹에서 특히
    // 두드러짐). Column/Row로 순서대로 쌓으면 두 요소가 서로의 자리를 침범할 수 없다.
    // 그립 레인과 맞닿는 쪽만 간격을 좁히고(ToolbarGripGap), 화면 가장자리 쪽은 기존 여백(10dp)을
    // 그대로 둔다 — 예전엔 사방 10dp로 균일해서 그립 레인 쪽에도 불필요하게 넓은 틈이 생겼었다.
    val toolbarPadding = when {
        !vertical && dock == ToolbarDock.BOTTOM -> PaddingValues(start = 10.dp, end = 10.dp, top = ToolbarGripGap, bottom = 10.dp)
        // TOP + 펼침 상태에서만 우측에 ScreenControls 자리를 남긴다 — 최소화 상태는 폭이 좁아
        // 애초에 안 겹치므로 그대로 10dp. 화면 위쪽 여백은 4dp로 더 좁힘(2026-08-29, 재요청).
        !vertical && dock == ToolbarDock.TOP -> PaddingValues(
            start = 10.dp, end = if (fillToolbarWidth) topEndClearance else 10.dp,
            top = 4.dp, bottom = ToolbarGripGap,
        )
        // RIGHT + 펼침 상태에서도 TOP과 같은 이유로 ScreenControls(우측 상단 고정)와 겹친다 — 펼친
        // 세로 버튼바는 내용이 길어서 화면 중앙 정렬만으론 위쪽까지 닿을 수 있다. 호출부(각 화면의
        // barModifier)에서 이때만 정렬을 TopEnd로 바꿔주는 것과 짝을 이뤄, 위쪽 여백을 그 자리만큼
        // 확보한다(2026-08-29).
        vertical && dock == ToolbarDock.RIGHT -> PaddingValues(
            start = ToolbarGripGap, end = 10.dp,
            top = if (!collapsed) ScreenControlsClearance else 10.dp, bottom = 10.dp,
        )
        vertical && dock == ToolbarDock.LEFT -> PaddingValues(start = 10.dp, end = ToolbarGripGap, top = 10.dp, bottom = 10.dp)
        else -> PaddingValues(10.dp)
    }
    val toolbarSurface: @Composable () -> Unit = {
        Surface(
            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp, tonalElevation = 2.dp,
            modifier = (if (fillToolbarWidth) Modifier.fillMaxWidth() else Modifier)
                .padding(toolbarPadding)
                .then(surfaceDragModifier)
                .onGloballyPositioned { toolbarSizePx = it.size; surfaceRootPos = it.positionInRoot() },
        ) {
        if (collapsed) {
            val collapsedContent: @Composable () -> Unit = {
                // 현재 브러시(또는 지우개) 아이콘 — 탭하면 4개(+지우개) 미니 팝업. 버튼바 이동이
                // 비활성인 호출부에서만 지우개 롱프레스로 경계 블러 패널을 연다 — 이동이 켜져 있으면
                // Surface 전체의 롱프레스가 버튼 위에서도 이동을 우선한다(2026-08-29).
                Box {
                    Box(
                        Modifier.size(ButtonTapSize).bounceClick(
                            onLongClick = if (surfaceDraggable) null else { { if (erasing) collapsedSizePanelOpen = true } },
                        ) { miniBrushPickerOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(painterResource(currentToolIcon(brush, erasing)), "현재 브러시 — 탭해서 변경, 지우개 선택 시 길게 눌러 경계 블러(스무딩 테스트는 강도) 조절",
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                    }
                    if (miniBrushPickerOpen) Popup(popupAnchor, { miniBrushPickerOpen = false }, PopupProperties(focusable = true)) {
                        MiniBrushPopup(brush, erasing,
                            onPick = { onBrush(it); miniBrushPickerOpen = false },
                            onEraser = { onToggleErase(); miniBrushPickerOpen = false })
                    }
                    if (collapsedSizePanelOpen) Popup(sizePopupAnchor, { collapsedSizePanelOpen = false }, PopupProperties(focusable = true)) {
                        BlurPanel(eraserBlur, onEraserBlur, onClear = { confirmClear = true })
                    }
                }
                // 현재 색상 — 탭하면 전체 툴바와 같은 색상휠이 뜬다.
                Box {
                    Box(
                        Modifier.size(ButtonTapSize).clickable(indication = null, interactionSource = remember { MutableInteractionSource() },
                            onClickLabel = "현재 색상 — 탭해서 변경") { colorWheelOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(color))
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    }
                    if (colorWheelOpen) Popup(popupAnchor, { colorWheelOpen = false }, PopupProperties(focusable = true)) {
                        ColorPickerCard(color, onColor = onColor,
                            onEyedrop = { colorWheelOpen = false; onToggleEyedrop() })
                    }
                }
                // 세로로 접힌 두 줄 화살표(UnfoldMore/Less)는 가로로 늘어선 버튼들 사이에서 위아래
                // 축소 모양처럼 보여 어색했다 — 흔히 쓰는 펼치기/접기 쉐브론(ExpandMore/Less, 아래쪽
                // 화살표=더 보기, 위쪽 화살표=접기)으로 교체(2026-08-29).
                onToggleCollapsed?.let { IconBtn(Icons.Filled.ExpandMore, "버튼바 펼치기", onClick = it) }
            }
            if (vertical) {
                Column(
                    Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) { collapsedContent() }
            } else {
                Row(
                    Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) { collapsedContent() }
            }
        } else {
        // 페이지/회전/잠금/전체화면은 별도 ScreenControls 서피스로 옮겼고, 뒤로가기 버튼도 뺐다
        // (2026-08-27) — 여기 남은 건 순수 그리기 도구뿐.

        // 버튼바를 구분선 기준 "그룹"으로 나눠서 그린다 — 그룹 안 버튼 간격(GroupButtonGap)과
        // 그룹-구분선 사이 간격(GroupDividerGap)을 서로 다른 Arrangement.spacedBy로 따로 조절하기
        // 위함(공유 spacedBy 하나만으로는 구분선 쪽만 더 좁게 만들 수 없어서 이렇게 나눔).
        val segments = buildList<@Composable () -> Unit> {
            add {
                // 붓 종류(펜/연필/크레파스/수채화/지우개) 묶음 — 접으면 지금 쓰는 도구 아이콘 하나만
                // 남고, 탭하면 다시 5개가 펼쳐진다(2026-08-26, 툴바 전체 최소화와 별개로 이 묶음만
                // 따로 접을 수 있게).
                if (brushCategoryExpanded) {
                    // Brush icons: tap to switch. 굵기/불투명도는 이제 브러시별 팝업이 아니라 항상
                    // 보이는 상단 바(ActiveToolSlidersBar)에서 조절하므로 여기선 그냥 단순 토글.
                    // 붓 종류가 늘어날수록(판화 질감 브러시 추가) 이 줄이 넘칠 수 있다. 가로 도킹
                    // (TOP/BOTTOM)일 때는 툴바 전체가 이미 가로 스크롤 중이라, 여기 안에 또 가로
                    // 스크롤을 넣으면(2026-09-17) 같은 축 제스처가 서로 부딪혀 스크롤이 절반만
                    // 먹힌다("붓이 하나만 뜬다" 리포트, 2026-09-18) — 그래서 가로 도킹일 땐 스크롤을
                    // 안 넣고 그냥 흘러넘치게 둬서 바깥 툴바 스와이프로 보이게 한다. 세로 도킹
                    // (LEFT/RIGHT)은 바깥이 세로 스크롤이라 축이 달라 부딪히지 않으므로, 좁은 세로
                    // 툴바 폭 안에 다 못 들어가는 이 줄만 따로 가로 스크롤 가능하게 유지한다.
                    Row(
                        if (vertical) Modifier.width(200.dp).horizontalScroll(rememberScrollState()) else Modifier,
                        horizontalArrangement = Arrangement.spacedBy(15.dp),
                    ) {
                        BrushBtn(!erasing && brush == BrushType.PEN, onClick = { onBrush(BrushType.PEN); openEraserPanel = false }) { t ->
                            Image(painterResource(R.drawable.brush_pen), "볼펜", colorFilter = ColorFilter.tint(t), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                        }
                        BrushBtn(!erasing && brush == BrushType.PENCIL, onClick = { onBrush(BrushType.PENCIL); openEraserPanel = false }) { t ->
                            Image(painterResource(R.drawable.brush_pencil), "연필", colorFilter = ColorFilter.tint(t), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                        }
                        BrushBtn(!erasing && brush == BrushType.CRAYON, onClick = { onBrush(BrushType.CRAYON); openEraserPanel = false }) { t ->
                            Image(painterResource(R.drawable.brush_crayon), "크레파스", colorFilter = ColorFilter.tint(t), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                        }
                        BrushBtn(!erasing && brush == BrushType.WATER, onClick = { onBrush(BrushType.WATER); openEraserPanel = false }) { t ->
                            Image(painterResource(R.drawable.brush_water), "수채화", colorFilter = ColorFilter.tint(t), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                        }
                        BrushBtn(!erasing && brush == BrushType.LITHO_ROUGH, onClick = { onBrush(BrushType.LITHO_ROUGH); openEraserPanel = false }) { t ->
                            Image(painterResource(R.drawable.brush_litho_rough), "리소 거친", colorFilter = ColorFilter.tint(t), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                        }
                        BrushBtn(!erasing && brush == BrushType.LITHO_WET, onClick = { onBrush(BrushType.LITHO_WET); openEraserPanel = false }) { t ->
                            Image(painterResource(R.drawable.brush_litho_wet), "리소 젖은", colorFilter = ColorFilter.tint(t), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                        }
                    }
                    // 지우개만 자기 자신의 "경계 블러" 팝업을 가진다(굵기/불투명도는 다른 브러시와
                    // 동일하게 상단 바에서) — 이미 선택된 지우개를 다시 탭하면 블러 패널이 뜬다.
                    EraserBtnWithBlurPanel(erasing, eraserBlur, onEraserBlur, sizePopupAnchor,
                        panelOpen = openEraserPanel,
                        setPanelOpen = { o -> openEraserPanel = o },
                        onClick = { onToggleErase(); openEraserPanel = false },
                        onClear = { confirmClear = true }) { t ->
                        Image(painterResource(R.drawable.brush_eraser), "지우개", colorFilter = ColorFilter.tint(t), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                    }
                    IconBtn(Icons.Filled.ExpandLess, "붓 종류 접기", onClick = { brushCategoryExpanded = false })
                } else {
                    // 접힌 상태에서도 툴바 전체 최소화 모드와 같은 조작: 탭하면 붓 종류 미니 팝업,
                    // 버튼바 이동이 비활성인 호출부에서만 지우개 롱프레스로 경계 블러 패널을 연다.
                    // 줄 자체를 다시 펼치려면 옆의 화살표 버튼.
                    Box {
                        Box(
                            Modifier.size(ButtonTapSize).bounceClick(
                                onLongClick = if (surfaceDraggable) null else { { if (erasing) collapsedSizePanelOpen = true } },
                            ) { miniBrushPickerOpen = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(painterResource(currentToolIcon(brush, erasing)), "현재 붓 — 탭해서 종류 고르기, 지우개 선택 시 길게 눌러 경계 블러(스무딩 테스트는 강도) 조절",
                                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface), modifier = Modifier.size(25.dp)) // 브러시 아이콘 크기
                        }
                        if (miniBrushPickerOpen) Popup(popupAnchor, { miniBrushPickerOpen = false }, PopupProperties(focusable = true)) {
                            MiniBrushPopup(brush, erasing,
                                onPick = { onBrush(it); miniBrushPickerOpen = false },
                                onEraser = { onToggleErase(); miniBrushPickerOpen = false })
                        }
                        if (collapsedSizePanelOpen) Popup(sizePopupAnchor, { collapsedSizePanelOpen = false }, PopupProperties(focusable = true)) {
                            BlurPanel(eraserBlur, onEraserBlur, onClear = { confirmClear = true })
                        }
                    }
                    IconBtn(Icons.Filled.ExpandMore, "붓 종류 펼치기", onClick = { brushCategoryExpanded = true })
                }
                // 올가미(선택)·페인트통(채우기) — 굵기/불투명도 패널이 필요 없는 단순 토글이라
                // 다른 브러시 버튼과 달리 팝업 없이 바로 켜고 끈다(스포이드 버튼과 같은 패턴).
                IconBtn(IconLassoLine, "올가미 선택",
                    tint = if (lassoActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    onClick = onToggleLasso)
                IconBtn(Icons.Filled.FormatColorFill, "페인트통",
                    tint = if (fillActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    onClick = onToggleFill)
            }
            add {
                // 즐겨찾기 5개(팔레트 21개와는 별개 — 아래 "즐겨찾기 전체" 그리드가 그 21개):
                // tap to pick; tap the already-selected one again to open a colour wheel for it.
                // Touch area is ButtonTapSize (visually bigger than the swatch), but the ripple itself is
                // scoped to the visible 28dp swatch (shared InteractionSource: outer box detects the tap
                // with no indication of its own, inner box — clipped to the swatch's own circle — draws it).
                quickFavorites.forEachIndexed { i, c ->
                    val on = !erasing && c == color
                    val interaction = remember { MutableInteractionSource() }
                    Box {
                        Box(
                            Modifier.size(ButtonTapSize)
                                .clickable(interactionSource = interaction, indication = null, onClickLabel = "즐겨찾기 색상 ${i + 1}") {
                                    if (on) editFavAt = i else onColor(c)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).indication(interaction, LocalIndication.current)
                                .background(Color(c))
                                .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color(0x33000000), CircleShape))
                        }
                        if (editFavAt == i) Popup(popupAnchor, { editFavAt = -1 }, PopupProperties(focusable = true)) {
                            ColorPickerCard(c,
                                onColor = { newColor -> onColor(newColor); onEditQuickFavorite(i, newColor) },
                                onEyedrop = { editFavAt = -1; onToggleEyedrop() })
                        }
                    }
                }
                // Color wheel: opens a hue/saturation/value picker for any custom colour.
                Box {
                    val wheelInteraction = remember { MutableInteractionSource() }
                    Box(
                        Modifier.size(ButtonTapSize)
                            .clickable(interactionSource = wheelInteraction, indication = null, onClickLabel = "사용자 지정 색상 고르기") {
                                colorWheelOpen = !colorWheelOpen
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(28.dp).clip(CircleShape).indication(wheelInteraction, LocalIndication.current)
                            .background(Brush.sweepGradient(HueWheel))
                            .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    }
                    if (colorWheelOpen) Popup(popupAnchor, { colorWheelOpen = false }, PopupProperties(focusable = true)) {
                        ColorPickerCard(color, onColor = onColor,
                            onEyedrop = { colorWheelOpen = false; onToggleEyedrop() })
                    }
                }
                // 팔레트 — 선택된 라이브러리(최대 3개)의 색을 이어붙인 목록에서 고른다. "관리"
                // 버튼으로 라이브러리 목록(체크박스로 최대 3개 선택)을 열고, 그 안에서 라이브러리
                // 하나를 탭하면 그 7색을 편집(색 바꾸기/이름 변경/삭제)할 수 있다.
                Box {
                    IconBtn(Icons.Filled.Palette, "팔레트",
                        tint = if (favoritesGridOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { favoritesGridOpen = !favoritesGridOpen })
                    if (favoritesGridOpen) Popup(popupAnchor, { favoritesGridOpen = false }, PopupProperties(focusable = true)) {
                        FavoritesGridPopup(palette, color, erasing, onColor,
                            onEyedrop = { favoritesGridOpen = false; onToggleEyedrop() },
                            onManage = { favoritesGridOpen = false; libraryManagerOpen = true })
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
                // Eyedropper: arm it, then the next tap on the canvas picks that colour instead of drawing.
                // 브러시 버튼과 같은 톤 — 비무장 시 흐린 회색, 무장 시 강조색으로 또렷하게 구분.
                IconBtn(Icons.Filled.Colorize, "스포이드",
                    tint = if (eyedropArmed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    onClick = onToggleEyedrop)
            }
            onToggleCollapsed?.let { toggle -> add { IconBtn(Icons.Filled.ExpandLess, "버튼바 최소화", onClick = toggle) } }
        }

        // 되돌리기/다시 실행은 스크롤 영역 밖 맨 앞에 고정한다 — 예전엔 붓·색상 뒤에 있어서 휴대폰
        // 폭에서는 옆으로 밀어야만 보였다(2026-12-31).
        val undoRedo: @Composable () -> Unit = {
            IconBtn(Icons.AutoMirrored.Filled.Undo, "되돌리기", onClick = onUndo)
            IconBtn(Icons.AutoMirrored.Filled.Redo, "다시 실행", onClick = onRedo)
        }

        // 별도 손잡이는 없다 — 위 Surface 전체에 롱프레스 드래그를 붙였으므로 버튼 사이의 빈 공간뿐
        // 아니라 버튼 위에서 시작해도 Surface 전체가 함께 움직인다(짧은 탭은 기존 버튼 동작 유지,
        // 2026-08-29).
        if (vertical) {
            Column(
                Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { undoRedo() }
                ToolbarDivider(vertical)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp), // 그룹-구분선 간격
                ) {
                    segments.forEachIndexed { i, seg ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp)) { seg() } // 버튼 간격(세로 도킹)
                        if (i < segments.lastIndex) ToolbarDivider(vertical)
                    }
                }
            }
        } else {
            Row(
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { undoRedo() }
                ToolbarDivider(vertical)
                Row(
                    Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp), // 그룹-구분선 간격
                ) {
                    segments.forEachIndexed { i, seg ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) { seg() } // 버튼 간격(가로 도킹, 기본)
                        if (i < segments.lastIndex) ToolbarDivider(vertical)
                    }
                }
            }
        }
        }
        }
    }

    // 굵기/불투명도 그립 — 평소엔 버튼바 테두리에 걸친 얇은 알약 선일 뿐이다가, 누르고 드래그
    // 하면 그립이 커지고 진하게 활성화되면서 값 툴팁이 뜬다(2026-08-28, 샘플 스크린샷 참고).
    // 버튼(브러시 아이콘 등)과는 완전히 분리된 레인 — 버튼바 실제 폭(세로 도킹이면 높이)을
    // 절반씩 나눠 굵기(앞쪽 절반)/불투명도(뒤쪽 절반) 전용 이동 구간으로 쓴다. 그립은 그 구간
    // 안에서 "지금 값" 위치로 옮겨가 있다가, 드래그하면 그 자리에서부터 실시간으로 이동한다.
    val tooltipSide = when (dock) {
        ToolbarDock.TOP -> TooltipSide.BELOW
        ToolbarDock.BOTTOM -> TooltipSide.ABOVE
        ToolbarDock.LEFT -> TooltipSide.END
        ToolbarDock.RIGHT -> TooltipSide.START
    }
    val laneCrossAxis = GripTouchThickness
    val gripLane: @Composable () -> Unit = {
        if (toolbarSizePx.width > 0 && toolbarSizePx.height > 0) {
            if (!vertical) {
                Row(
                    Modifier.width(with(density) { toolbarSizePx.width.toDp() })
                        .height(laneCrossAxis)
                        .padding(horizontal = 10.dp),
                ) {
                    EdgeGripSlider(sizeDp, sizeRangeForGrip, onSize, "굵기", { sizeLevel(it, sizeRangeForGrip).toString() },
                        tooltipSide, vertical = false, modifier = Modifier.weight(1f).fillMaxHeight())
                    EdgeGripSlider(opacity, 0f..100f, onOpacity, "불투명도", { it.toInt().toString() },
                        tooltipSide, vertical = false, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(
                    Modifier.height(with(density) { toolbarSizePx.height.toDp() })
                        .width(laneCrossAxis)
                        .padding(vertical = 10.dp),
                ) {
                    EdgeGripSlider(sizeDp, sizeRangeForGrip, onSize, "굵기", { sizeLevel(it, sizeRangeForGrip).toString() },
                        tooltipSide, vertical = true, modifier = Modifier.weight(1f).fillMaxWidth())
                    EdgeGripSlider(opacity, 0f..100f, onOpacity, "불투명도", { it.toInt().toString() },
                        tooltipSide, vertical = true, modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }

    // 도킹 방향에 따라 그립 레인이 버튼바의 "캔버스 쪽(반대쪽)" 변에 오도록 순서를 정한다 —
    // Column/Row는 나열 순서 그대로 쌓이므로 겹칠 일이 없다.
    if (!vertical) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            if (dock == ToolbarDock.BOTTOM) gripLane()
            toolbarSurface()
            if (dock == ToolbarDock.TOP) gripLane()
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            if (dock == ToolbarDock.RIGHT) gripLane()
            toolbarSurface()
            if (dock == ToolbarDock.LEFT) gripLane()
        }
    }
}

/** 페이지/읽기모드/회전/화면잠금/전체화면 — 그림 자체가 아니라 "화면"을 다루는 버튼들만 모은 작은
 *  확장 버튼 (2026-08-20, 예전엔 드래그로 옮기고 최소화할 수 있는 독립 바였는데, 화면 우측 상단 고정
 *  + 항상 닫힌 상태로 시작하는 팝업 방식으로 교체). 버튼을 탭하면 아래로 펼쳐지고, 기능을 하나 고르거나
 *  팝업 바깥을 탭하면 즉시 다시 닫힌다 — 펼침 상태 자체는 어디에도 남지 않는다. 버튼들 모두 nullable이라,
 *  해당 개념이 없는 화면(다이어리)은 필요한 콜백만 null로 넘기면 자동으로 빠진다. */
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
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val edgeMargin = with(LocalDensity.current) { 12.dp.roundToPx() }
    Box(modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
        // 캔버스 위에 항상 떠 있는 오버레이라 그림을 가리지 않도록 평소엔 반투명(50%)으로 — 탭하면
        // 펼쳐지는 팝업 내용물은 완전 불투명 그대로 둔다. 반투명은 Modifier.alpha()가 아니라
        // Surface color 자체에 알파를 줘서 낸다 — alpha()로 감싸면 그 레이어 크기에 맞춰 그림자까지
        // 잘려버렸다(2026-08-20).
        Surface(
            // shadowElevation을 주면 원형 Surface 뒤로 흰색 팔각형 그림자가 비쳐 보이는 문제가
            // 있어(안드로이드가 원형 아웃라인의 그림자를 다각형으로 근사해서 생기는 렌더링 artifact)
            // 뺐다 — tonalElevation만으로도 은은한 깊이감은 유지된다.
            shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
            tonalElevation = 2.dp,
        ) {
            Box(Modifier.padding(6.dp)) {
                IconBtn(Icons.Filled.Tune, "화면 설정 열기", onClick = { expanded = true })
            }
        }
        if (expanded) {
            Popup(BelowAnchor(gap, edgeMargin), { expanded = false }, PopupProperties(focusable = true)) {
                Surface(
                    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 10.dp, tonalElevation = 3.dp,
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(15.dp),
                    ) {
                        onOpenPages?.let { open -> IconBtn(IconLayersLine, "페이지") { open(); expanded = false } }
                        onReadMode?.let { read -> IconBtn(IconBookLine, "읽기모드") { read(); expanded = false } }
                        onRotate?.let { rotate ->
                            // Dimmed (not disabled) while locked — BrushView.rotate() itself no-ops, this just
                            // signals why tapping does nothing instead of silently failing.
                            IconBtn(IconRotateLine, "90° 회전",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (locked) 0.35f else 1f)) { rotate(); expanded = false }
                        }
                        onToggleLock?.let { toggle ->
                            IconBtn(if (locked) Icons.Filled.Lock else Icons.Filled.LockOpen, if (locked) "화면 잠금 해제" else "화면 잠금",
                                tint = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) { toggle(); expanded = false }
                        }
                        onToggleFullscreen?.let { toggle ->
                            IconBtn(if (fullscreen) Icons.Filled.FullscreenExit else IconFullscreenLine, if (fullscreen) "전체화면 종료" else "전체화면",
                                tint = if (fullscreen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) { toggle(); expanded = false }
                        }
                        onDownload?.let { download -> IconBtn(Icons.Filled.FileDownload, "이미지로 저장") { download(); expanded = false } }
                        onInvite?.let { invite -> IconBtn(Icons.Filled.PersonAddAlt1, "초대하기") { invite(); expanded = false } }
                        onExit?.let { exit ->
                            ToolbarDivider(vertical = false)
                            IconBtn(Icons.AutoMirrored.Filled.ExitToApp, "나가기") { expanded = false; exit() }
                        }
                    }
                }
            }
        }
    }
}

private fun currentToolIcon(brush: BrushType, erasing: Boolean): Int = when {
    erasing -> R.drawable.brush_eraser
    brush == BrushType.PEN -> R.drawable.brush_pen
    brush == BrushType.PENCIL -> R.drawable.brush_pencil
    brush == BrushType.CRAYON -> R.drawable.brush_crayon
    brush == BrushType.LITHO_ROUGH -> R.drawable.brush_litho_rough
    brush == BrushType.LITHO_WET -> R.drawable.brush_litho_wet
    else -> R.drawable.brush_water
}

/** 최소화 상태에서 브러시 아이콘을 탭하면 뜨는 4개(+지우개) 미니 픽커 — 종류만 빠르게 바꾼다.
 *  지우개가 선택된 상태에서 같은 아이콘을 길게 누르면 경계 블러 패널(BlurPanel)이 뜬다. */
@Composable
private fun MiniBrushPopup(current: BrushType, erasing: Boolean, onPick: (BrushType) -> Unit, onEraser: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            // 붓 종류가 늘어날수록(판화 질감 브러시 추가 예정) 고정 Row로는 넘칠 수 있어 이
            // 목록만 따로 가로 스크롤 가능한 고정 폭 컨테이너로 감쌌다(2026-09-17).
            Row(Modifier.width(200.dp).horizontalScroll(rememberScrollState())) {
                listOf(
                    BrushType.PEN to R.drawable.brush_pen, BrushType.PENCIL to R.drawable.brush_pencil,
                    BrushType.CRAYON to R.drawable.brush_crayon, BrushType.WATER to R.drawable.brush_water,
                    BrushType.LITHO_ROUGH to R.drawable.brush_litho_rough, BrushType.LITHO_WET to R.drawable.brush_litho_wet,
                ).forEach { (t, res) ->
                    val tint = if (!erasing && t == current) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    Box(Modifier.size(48.dp).bounceClick { onPick(t) }, contentAlignment = Alignment.Center) {
                        Image(painterResource(res), null, colorFilter = ColorFilter.tint(tint), modifier = Modifier.size(38.dp))
                    }
                }
            }
            val eraserTint = if (erasing) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            Box(Modifier.size(48.dp).bounceClick { onEraser() }, contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.brush_eraser), null, colorFilter = ColorFilter.tint(eraserTint), modifier = Modifier.size(38.dp))
            }
        }
    }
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

// 달력 오버레이 등 다른 화면의 그립/썸(RingSliderThumb 등)과는 독립된, 이 그립 전용 치수 —
// 2026-08-29: 활성화(드래그) 시에도 크기는 그대로 두고 색상만 바뀌도록 바뀌어서, 이제 idle/active
// 구분 없이 이 크기 하나만 쓴다.
private val GripIdleLength = 44.dp
private val GripIdleThickness = 6.dp
// 실제 보이는 그립은 6dp로 얇게 유지하되(모양 그대로), 손가락으로 잡는 영역(pointerInput)만 이만큼
// 두껍게 넓힌다 — "잘 안 잡힌다"는 피드백(2026-08-29). laneCrossAxis도 이 값 기준으로 맞춰서 그립
// 레인 자체가 이 터치 영역을 잘라내지 않게 한다.
private val GripTouchThickness = 28.dp

/** 값 툴팁이 그립 기준 어느 쪽으로 뜰지 — 버튼바가 도킹된 화면 가장자리 반대쪽(캔버스 쪽)으로
 *  띄워야 화면 밖으로 안 잘린다. */
private enum class TooltipSide { ABOVE, BELOW, START, END }

/** 굵기/불투명도 조절 그립(2026-08-28, 네 번째 시도). 평소엔 자기 레인(굵기/불투명도용으로 버튼바
 *  실측 폭·높이를 절반씩 나눈 구간) 안에서 "지금 값"에 해당하는 위치에 가 있는 얇고 흐린 알약
 *  선이다 — 버튼(브러시 아이콘 등)과는 자리 자체가 분리돼 있어 겹치지 않는다. 누른 채 드래그하면
 *  그 자리에서부터 (1) 그립이 커지고(길이+두께 모두) 강조색으로 진해지고, (2) 옆으로 "굵기: 12"
 *  같은 값 툴팁이 뜨고, (3) 레인 폭 전체가 드래그 감도(레인 끝까지 밀면 전체 범위)가 되어 손을
 *  따라 실시간으로 이동한다. 손을 떼면 다시 그 값 위치에서 얇은 선으로. [vertical]이면 세로
 *  도킹(레인이 위아래, 드래그도 위아래)용으로 축이 통째로 90도 돌아간다. */
@Composable
private fun EdgeGripSlider(
    value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit,
    label: String, valueText: (Float) -> String, tooltipSide: TooltipSide, vertical: Boolean, modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(value) }
    // pointerInput(range, laneLenPx, vertical) 코루틴은 그 세 키가 안 바뀌는 한 다시 시작되지 않는데,
    // value/onChange는 그 키에 없어서 굵기·불투명도 값이 바뀔 때마다 새로 안 잡힌다 — 그래서 이미
    // 한 번이라도 값이 바뀐 뒤에는 onDragStart의 "dragValue = value"가 옛날에 캡처된(stale) value로
    // 초기화돼, 새로 그립을 잡을 때마다 그 옛 위치로 원점이 튀어 보였다(2026-08-29).
    // rememberUpdatedState로 항상 최신 값/콜백을 참조하게 한다.
    val currentValue = rememberUpdatedState(value)
    val currentOnChange = rememberUpdatedState(onChange)
    val density = LocalDensity.current
    val span = range.endInclusive - range.start
    val accent = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val shownValue = if (dragging) dragValue else value
    // 그립은 레인의 "버튼바 쪽(가까운)" 가장자리에 붙어야 한다 — 길이 축 위치 계산(posPx, offset)은
    // 항상 Start(가로) / Top(세로) 기준이라 그 성분은 그대로 두고, 두께 축 성분만 도킹 방향에 맞게
    // 바꾼다. tooltipSide는 이미 "버튼바 반대쪽(캔버스 쪽)"으로 정의돼 있어서 그 반대가 정답이다.
    // 이전엔 항상 TopStart로 고정해뒀는데, 터치 영역을 두껍게 넓히면서(2026-08-29) BOTTOM/RIGHT
    // 도킹에서 그립이 버튼바 반대쪽으로 밀려 보이는 회귀가 생겨 다시 도킹별로 계산하게 됨.
    val gripAnchor = if (!vertical) {
        if (tooltipSide == TooltipSide.BELOW) Alignment.TopStart else Alignment.BottomStart
    } else {
        if (tooltipSide == TooltipSide.END) Alignment.TopStart else Alignment.TopEnd
    }

    BoxWithConstraints(modifier, contentAlignment = gripAnchor) {
        val laneLenPx = with(density) { (if (vertical) maxHeight else maxWidth).roundToPx() }
        // 그립 크기는 idle/dragging 상관없이 항상 고정(GripIdleLength) — 활성화되면 색상만
        // 강조색으로 바뀔 뿐 커지지 않는다(2026-08-29). 크기가 안 바뀌니 위치 계산도 fraction을
        // usable 구간에 곱한 값 그대로다.
        val gripLenPx = with(density) { GripIdleLength.roundToPx() }
        val usableLenPx = max(0, laneLenPx - gripLenPx)
        val fraction = if (span == 0f) 0f else ((shownValue - range.start) / span).coerceIn(0f, 1f)
        val posPx = (fraction * usableLenPx).roundToInt().coerceIn(0, usableLenPx)
        val centerPx = posPx + gripLenPx / 2
        // 값 툴팁은 레인 중앙이 아니라 지금 그립이 있는 자리 위(또는 옆)로 — 레인이 넓으면
        // 레인 중앙 기준 정렬만으론 그립을 안 따라간다.
        val gripCenterDeltaPx = centerPx - laneLenPx / 2
        val (popupAlignment, popupOffsetBase) = when (tooltipSide) {
            TooltipSide.ABOVE -> Alignment.TopCenter to IntOffset(0, with(density) { (-40).dp.roundToPx() })
            TooltipSide.BELOW -> Alignment.BottomCenter to IntOffset(0, with(density) { 40.dp.roundToPx() })
            TooltipSide.START -> Alignment.CenterStart to IntOffset(with(density) { (-72).dp.roundToPx() }, 0)
            TooltipSide.END -> Alignment.CenterEnd to IntOffset(with(density) { 72.dp.roundToPx() }, 0)
        }
        val popupOffset = if (tooltipSide == TooltipSide.ABOVE || tooltipSide == TooltipSide.BELOW) {
            IntOffset(popupOffsetBase.x + gripCenterDeltaPx, popupOffsetBase.y)
        } else {
            IntOffset(popupOffsetBase.x, popupOffsetBase.y + gripCenterDeltaPx)
        }

        // 보이는 그립(pill)은 기존과 똑같이 얇게 두고, 손가락으로 잡는 영역만 그보다 두껍게 넓힌다
        // ("잘 안 잡힌다"는 피드백, 2026-08-29) — 바깥 Box가 터치 영역(GripTouchThickness)이자 위치
        // 기준이고, 안쪽 Box는 순수 시각적 pill(GripIdleThickness)만 담당한다. 둘 다 같은 가장자리
        // (TopStart)에 붙여서, 얇은 pill이 두꺼운 터치 영역 안에서 렌더링 위치가 그대로 유지된다.
        Box(
            (if (vertical) {
                Modifier.height(GripIdleLength).width(GripTouchThickness)
            } else {
                Modifier.width(GripIdleLength).height(GripTouchThickness)
            })
                .offset { if (vertical) IntOffset(0, posPx) else IntOffset(posPx, 0) }
                .pointerInput(range, laneLenPx, vertical) {
                    if (vertical) {
                        detectVerticalDragGestures(
                            onDragStart = { dragging = true; dragValue = currentValue.value },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                dragValue = (dragValue + dragAmount * (span / laneLenPx)).coerceIn(range.start, range.endInclusive)
                                currentOnChange.value(dragValue)
                            },
                        )
                    } else {
                        detectHorizontalDragGestures(
                            onDragStart = { dragging = true; dragValue = currentValue.value },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragValue = (dragValue + dragAmount * (span / laneLenPx)).coerceIn(range.start, range.endInclusive)
                                currentOnChange.value(dragValue)
                            },
                        )
                    }
                },
            contentAlignment = gripAnchor,
        ) {
            Box(
                (if (vertical) {
                    Modifier.height(GripIdleLength).width(GripIdleThickness)
                } else {
                    Modifier.width(GripIdleLength).height(GripIdleThickness)
                })
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (dragging) accent else idle),
            )
        }
        if (dragging) {
            Popup(alignment = popupAlignment, offset = popupOffset) {
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, tonalElevation = 3.dp) {
                    Text("$label: ${valueText(dragValue)}", fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }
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
    BrushType.PEN -> Dimens.Brush.penMinWidth..Dimens.Brush.penMaxWidth
    BrushType.PENCIL -> Dimens.Brush.pencilMinWidth..Dimens.Brush.pencilMaxWidth
    BrushType.CRAYON -> Dimens.Brush.crayonMinWidth..Dimens.Brush.crayonMaxWidth
    BrushType.WATER -> Dimens.Brush.waterMinWidth..Dimens.Brush.waterMaxWidth
    BrushType.LITHO_ROUGH -> Dimens.Brush.lithoRoughMinWidth..Dimens.Brush.lithoRoughMaxWidth
    BrushType.LITHO_WET -> Dimens.Brush.lithoWetMinWidth..Dimens.Brush.lithoWetMaxWidth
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

/** 팔레트(활성 라이브러리 최대 3개를 이어붙인 색상)를 [ColorPickerCard]와 같은 폭(260dp)의
 *  그리드로 보여주는 팝업 — 탭하면 그 색을 고른다. 색상 자체를 편집하거나 어떤 라이브러리를
 *  쓸지 고르려면 위쪽 "관리" 버튼으로 [ColorLibraryManagerPopup]을 연다(2026-09-08, 예전엔 이
 *  팝업 안에서 칸을 다시 탭해 바로 편집했는데, 라이브러리 개념이 생기면서 편집은 그쪽으로 옮김). */
@Composable
internal fun FavoritesGridPopup(
    palette: List<Long>, color: Long, erasing: Boolean,
    onColor: (Long) -> Unit, onEyedrop: () -> Unit = {},
    /** null이면 "관리" 버튼을 숨긴다(색만 고르는 폴라로이드 꾸미기 화면). */
    onManage: (() -> Unit)?,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 3.dp) {
        Column(Modifier.width(260.dp).padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("팔레트", style = MaterialTheme.typography.labelLarge)
                if (onManage != null) IconBtn(Icons.Filled.Tune, "라이브러리 관리", onClick = onManage)
            }
            Spacer(Modifier.height(8.dp))
            if (palette.isEmpty()) {
                Text(if (onManage != null) "선택된 라이브러리가 없어요 — \"관리\"에서 최대 3개를 골라주세요." else "켜 둔 팔레트가 없어요", style = MaterialTheme.typography.bodySmall)
            } else {
                FavoritesGrid(palette) { i, c ->
                    val on = !erasing && c == color
                    Box(
                        Modifier.size(FavoriteSwatchSize).clip(CircleShape)
                            .background(Color(c))
                            .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color(0x33000000), CircleShape)
                            .clickable(onClickLabel = "팔레트 색상 ${i + 1}") { onColor(c) },
                    )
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

/** 펜/연필/크레파스/수채화 버튼 — 그냥 탭해서 전환. 굵기/불투명도는 항상 보이는 상단 바
 *  (ActiveToolSlidersBar)가 담당하므로 더 이상 자기만의 팝업이 없다. */
@Composable
private fun BrushBtn(selected: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val tint = if (selected) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    // Tap area is ButtonTapSize, matching the icon's own size exactly — no extra margin
    // between the tap zone and the visible icon (source art has no built-in padding either).
    Box(Modifier.size(ButtonTapSize).bounceClick { onClick() }, contentAlignment = Alignment.Center) { icon(tint) }
}

/** 지우개 버튼 — 탭해서 선택, 이미 선택된 상태에서 다시 탭하면 자기만의 "경계 블러" 팝업이 뜬다
 *  (굵기/불투명도는 다른 브러시와 마찬가지로 상단 바에서 조절하니 블러만 남았다). */
@Composable
private fun EraserBtnWithBlurPanel(
    selected: Boolean, blur: Float, onBlur: (Float) -> Unit, anchor: PopupPositionProvider,
    panelOpen: Boolean, setPanelOpen: (Boolean) -> Unit, onClick: () -> Unit, onClear: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val tint = if (selected) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Box {
        Box(Modifier.size(ButtonTapSize).bounceClick { if (selected) setPanelOpen(!panelOpen) else onClick() },
            contentAlignment = Alignment.Center) { icon(tint) }
        if (panelOpen) Popup(anchor, { setPanelOpen(false) }, PopupProperties(focusable = true)) {
            BlurPanel(blur, onBlur, onClear)
        }
    }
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
