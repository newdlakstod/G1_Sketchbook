package com.g1.sketchbook.brush

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.ui.theme.DaymoryTeal
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** 제스처로 띄우는 것들의 상태. */
@Stable
internal class GestureHud {
    var adjusting by mutableStateOf<GestureAction?>(null)
    var brushesOpen by mutableStateOf(false)
    var from = 0f
    /** 색조·채도·명도를 조절하는 색. 회색이나 검정까지 내려도 원래 색상을 잊지 않게 [Hsv]로 들고 있는다. */
    var tint by mutableStateOf(Hsv(null, 0f, 0f))

    /** 화면의 색이 마지막에 조절해 만든 색 그대로면 기억한 색상을 이어 쓴다. */
    fun take(color: Long) { if (tint.toColor() != color) tint = hsvOf(color) }
}

/** 색상(0~360, 처음부터 회색이면 null), 채도(0~1), 명도(0~1). 색 고르기 창과 같은 기준이다. */
internal data class Hsv(val hue: Float?, val sat: Float, val value: Float) {
    fun toColor(): Long = Color.hsv(hue ?: 0f, sat, value).toArgb().toLong() and 0xFFFFFFFFL

    /** 색조, 채도, 명도 가운데 하나를 [f]로 바꾼다. 색조는 한 바퀴 돌아 이어진다. 회색에는 바꿀 색상이 없으므로 색조와 채도를 그대로 둔다. */
    fun with(action: GestureAction, f: Float): Hsv = when {
        action == GestureAction.BRIGHTNESS -> copy(value = f.coerceIn(0f, 1f))
        gray -> this
        action == GestureAction.HUE -> copy(hue = f.mod(1f) * 360f)
        else -> copy(sat = f.coerceIn(0f, 1f))
    }

    /** 색상이 아예 없는 색. 채도를 0까지 내린 색은 색상을 기억하므로 아니다. */
    val gray: Boolean get() = hue == null
}

internal fun hsvOf(color: Long): Hsv {
    val r = (color shr 16 and 0xFF) / 255f
    val g = (color shr 8 and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    val high = maxOf(r, g, b)
    val span = high - minOf(r, g, b)
    if (span == 0f) return Hsv(null, 0f, high)
    val h = when (high) { r -> (g - b) / span; g -> (b - r) / span + 2f; else -> (r - g) / span + 4f } * 60f
    return Hsv(if (h < 0f) h + 360f else h, span / high, high)
}

/** 굵기는 가는 쪽이 세밀하게 바뀌도록 제곱으로 늘린다. */
internal fun sizeToFraction(size: Float, range: ClosedFloatingPointRange<Float>) =
    sqrt(((size - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f))

internal fun fractionToSize(f: Float, range: ClosedFloatingPointRange<Float>) =
    f.coerceIn(0f, 1f).let { range.start + (range.endInclusive - range.start) * it * it }

/** 캔버스의 제스처를 화면의 도구 상태에 잇는다. 굵기와 불투명도는 지우개를 쓰는 중이면 지우개 것이 바뀐다.
 *  색조, 채도, 명도는 색을 고를 때처럼 쓰던 붓으로 돌아온다. */
internal fun BrushView.connectGestures(
    hud: GestureHud, gesture: (Int, GestureMotion) -> GestureAction, brush: BrushType, erasing: Boolean, color: Long, size: Float, opacity: Float,
    onSize: (Float) -> Unit, onOpacity: (Float) -> Unit, onColor: (Long) -> Unit, onAction: (GestureAction) -> Unit,
) {
    gestureFor = gesture
    onGesture = { if (it == GestureAction.BRUSHES) hud.brushesOpen = true else onAction(it) }
    onAdjust = { action, moved, start ->
        val range = if (erasing) EraserSizeRange else brushSizeRange(brush)
        if (start) {
            hud.take(color)
            hud.from = when (action) {
                GestureAction.SIZE -> sizeToFraction(size, range)
                GestureAction.HUE -> (hud.tint.hue ?: 0f) / 360f
                GestureAction.SATURATION -> hud.tint.sat
                GestureAction.BRIGHTNESS -> hud.tint.value
                else -> opacity / 100f
            }
            hud.adjusting = action
        }
        when {
            action == GestureAction.SIZE -> onSize(fractionToSize(hud.from + moved, range))
            action.tints -> { hud.tint = hud.tint.with(action, hud.from + moved); onColor(hud.tint.toColor()) }
            else -> onOpacity(((hud.from + moved) * 100f).coerceIn(1f, 100f))
        }
    }
    onAdjustEnd = { hud.adjusting = null }
}

/** S펜이 떠 있는 동안에도 캔버스가 손바닥을 가려낼 수 있게 알려 준다. 터치는 가로채지 않는다. */
internal fun Modifier.watchPen(view: () -> BrushView?) = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.any { it.type == PointerType.Stylus || it.type == PointerType.Eraser }) view()?.penNear()
        }
    }
}

/** 제스처를 쓰는 동안만 잠깐 나타나는 굵기·투명도·색조·채도·명도 표시와 붓 캐러셀. 표시는 손에 가리지 않게 왼쪽 위에 뜬다.
 *  [top]은 버튼바를 피한 위쪽 자리. 버튼바가 왼쪽에 있으면([leftBar]) 표시를 그 옆에 둔다. */
@Composable
internal fun GestureOverlay(
    hud: GestureHud, brush: BrushType, ink: Color, erasing: Boolean, size: Float, opacity: Float, dotPx: (Float) -> Float, top: Dp, leftBar: Boolean,
    onEraser: () -> Unit, onBrush: (BrushType) -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        var shown by remember { mutableStateOf(GestureAction.SIZE) }
        hud.adjusting?.let { shown = it }
        AnimatedVisibility(hud.adjusting != null, Modifier.align(Alignment.TopStart).padding(start = if (leftBar) SideBarRoom + 12.dp else 16.dp, top = top), enter = fadeIn(), exit = fadeOut()) {
            if (shown.tints) TintBubble(shown, hud.tint)
            else AdjustBubble(shown, if (erasing) Color.White else ink, size, if (erasing) EraserSizeRange else brushSizeRange(brush), opacity, dotPx)
        }
        AnimatedVisibility(hud.brushesOpen, enter = fadeIn() + slideInVertically { -it / 8 }, exit = fadeOut() + slideOutVertically { -it / 8 }) {
            BrushCarousel(brush, erasing, ink, top, onBrush, onEraser) { hud.brushesOpen = false }
        }
    }
}

/** 가운데 점이 지금 굵기와 진하기를 그대로 보여 준다. */
@Composable
private fun AdjustBubble(action: GestureAction, ink: Color, size: Float, range: ClosedFloatingPointRange<Float>, opacity: Float, dotPx: (Float) -> Float) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 6.dp) {
        Column(Modifier.width(168.dp).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(120.dp)) {
                val r = (dotPx(size) / 2f).coerceIn(1f, this.size.minDimension / 2f)
                drawCircle(ink.copy(alpha = opacity / 100f), r)
                drawCircle(Color.Black.copy(alpha = 0.25f), r, style = Stroke(1.dp.toPx()))
            }
            Spacer(Modifier.height(12.dp))
            val thick = action == GestureAction.SIZE
            val fraction = if (thick) sizeToFraction(size, range) else opacity / 100f
            Text(if (thick) "굵기 ${(fraction * 100).toInt().coerceAtLeast(1)}" else "투명도 ${100 - opacity.toInt()}%", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(3.dp))) {
                Box(Modifier.fillMaxWidth(if (thick) fraction else 1f - fraction).height(5.dp).background(DaymoryTeal, RoundedCornerShape(3.dp)))
            }
        }
    }
}

private val Rainbow = (0..6).map { Color.hsv(it * 60f, 0.8f, 0.95f) }

/** 가운데 점이 지금 색을, 아래 막대가 그 색이 바뀌는 범위와 지금 자리를 보여 준다. 손을 미는 방향과 같게 명도는 왼쪽이 밝다. */
@Composable
private fun TintBubble(action: GestureAction, tint: Hsv) {
    val bright = action == GestureAction.BRIGHTNESS
    val fraction = when (action) { GestureAction.HUE -> (tint.hue ?: 0f) / 360f; GestureAction.SATURATION -> tint.sat; else -> tint.value }
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 6.dp) {
        Column(Modifier.width(168.dp).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(96.dp)) {
                drawCircle(Color(tint.toColor()))
                drawCircle(Color.Black.copy(alpha = 0.25f), style = Stroke(1.dp.toPx()))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    bright -> "명도 ${(fraction * 100).roundToInt()}%"
                    tint.gray -> "무채색이에요"
                    action == GestureAction.HUE -> "색조 ${(fraction * 360).roundToInt()}°"
                    else -> "채도 ${(fraction * 100).roundToInt()}%"
                },
                fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                val bar = 8.dp.toPx()
                val r = this.size.height / 2f
                val range = if (action == GestureAction.HUE) Rainbow
                    else listOf(Color(tint.with(action, 0f).toColor()), Color(tint.with(action, 1f).toColor())).let { if (bright) it.reversed() else it }
                drawRoundRect(Brush.horizontalGradient(range), Offset(0f, r - bar / 2f), Size(this.size.width, bar), CornerRadius(bar / 2f))
                val at = Offset(r + (this.size.width - 2 * r) * (if (bright) 1f - fraction else fraction), r)
                drawCircle(Color.White, r, at)
                drawCircle(Color(tint.toColor()), r - 2.dp.toPx(), at)
                drawCircle(Color.Black.copy(alpha = 0.25f), r - 0.5.dp.toPx(), at, style = Stroke(1.dp.toPx()))
            }
        }
    }
}

/** 옆으로 넘기며 붓과 지우개를 고르는 캐러셀. 맨 끝이 지우개다. 가운데 온 것이 바로 선택되고, 가운데나 바깥을 누르면 닫힌다. */
@Composable
private fun BrushCarousel(current: BrushType, erasing: Boolean, ink: Color, top: Dp, onBrush: (BrushType) -> Unit, onEraser: () -> Unit, onClose: () -> Unit) {
    val now = if (erasing) BrushArt.size else BrushArt.indexOfFirst { it.first == current }.coerceAtLeast(0)
    val pager = rememberPagerState(now) { BrushArt.size + 1 }
    val scope = rememberCoroutineScope()
    val pick by rememberUpdatedState { i: Int -> if (i == BrushArt.size) onEraser() else onBrush(BrushArt[i].first) }
    BackHandler(onBack = onClose)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { pick(it) } }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "닫기", onClick = onClose), contentAlignment = Alignment.TopCenter) {
        Surface(
            // 판의 빈 곳을 눌러도 닫히지 않게 한다.
            Modifier.padding(start = 16.dp, end = 16.dp, top = top).widthIn(max = 440.dp).fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null) {},
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp,
        ) {
            BoxWithConstraints(Modifier.height(164.dp), contentAlignment = Alignment.Center) {
                val item = 84.dp
                Box(Modifier.width(item).height(140.dp).background(DaymoryTeal.copy(alpha = 0.12f), RoundedCornerShape(20.dp)))
                HorizontalPager(
                    pager, Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = (maxWidth - item) / 2), pageSize = PageSize.Fixed(item),
                    beyondViewportPageCount = 2, flingBehavior = PagerDefaults.flingBehavior(pager, PagerSnapDistance.atMost(4)),
                ) { i ->
                    val art = BrushArt.getOrNull(i)?.second ?: EraserArt
                    val parts = remember(art) { art.paths() }
                    Box(
                        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                            if (i == pager.currentPage) { pick(i); onClose() } else scope.launch { pager.animateScrollToPage(i) }
                        }.semantics { contentDescription = art.name; selected = i == now },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.width(48.dp).height(120.dp).graphicsLayer {
                            val away = (pager.currentPage - i + pager.currentPageOffsetFraction).absoluteValue.coerceAtMost(2f)
                            scaleX = 1f - 0.18f * away; scaleY = scaleX
                            alpha = 1f - 0.3f * away
                        }) {
                            val scale = size.width / 44f
                            withTransform({ scale(scale, scale, Offset.Zero) }) { drawTool(parts, ink) }
                        }
                    }
                }
            }
        }
    }
}
