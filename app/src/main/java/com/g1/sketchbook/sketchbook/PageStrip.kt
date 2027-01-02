package com.g1.sketchbook.sketchbook

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.g1.sketchbook.ui.theme.DaymoryTeal
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SlotHeight = 104.dp
private val EdgeZone = 56.dp

/** 캔버스 아래에서 올라오는 페이지 필름줄(2027-01-02 사용자 선택). 누르면 그 쪽으로 가고, 길게 눌러 끌면 순서를 바꾼다.
 *  뒤의 캔버스가 큰 그림 노릇을 하므로 화면을 어둡게 덮지 않는다. 캔버스에 손을 대거나, 손잡이를 누르거나 내리거나, 뒤로 가면 닫힌다.
 *  움직임은 21st.dev의 Framer Moveable Thumbnails(고른 그림이 넓어지는 필름줄)와 Sortable List(집어 들면 나머지가 비켜 줌)를 참고했다.
 *  [thumb]와 [stamp]는 그 쪽의 작은 그림과 저장 시각으로, 화면 스레드 밖에서 부른다. */
@Composable
internal fun PageStrip(
    open: Boolean, currentPage: Int, pageCount: Int,
    thumb: (Int) -> Bitmap?, stamp: (Int) -> Long,
    onSelect: (Int) -> Unit,
    /** 새 순서 [newOrder]의 각 자리에는 그 자리로 올 예전 쪽 번호가 들어 있다. 부르는 즉시 파일 순서와 [currentPage]가 바뀌어야 한다. */
    /** 순서를 바꾸지 못했으면 false. 그러면 필름도 전의 순서로 돌아간다. */
    onReorder: (newOrder: List<Int>) -> Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** 버튼바가 아래에 붙어 있으면 그만큼 띄운다. */
    lift: Dp = 0.dp,
) {
    AnimatedVisibility(
        open, modifier,
        enter = slideInVertically(spring(0.82f, Spring.StiffnessMediumLow, IntOffset.VisibilityThreshold)) { it },
        exit = slideOutVertically(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium, IntOffset.VisibilityThreshold)) { it },
    ) {
        BackHandler(open) { onDismiss() }
        val shape = if (lift > 0.dp) RoundedCornerShape(20.dp) else RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        Column(
            Modifier.fillMaxWidth().padding(bottom = lift).shadow(12.dp, shape).background(MaterialTheme.colorScheme.surface, shape)
                // 빈 곳을 눌러도 뒤의 캔버스에 그려지지 않게 한다.
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val pull = with(LocalDensity.current) { 24.dp.toPx() }
            val dismiss by rememberUpdatedState(onDismiss)
            Box(
                Modifier.fillMaxWidth().height(28.dp)
                    .pointerInput(Unit) {
                        var moved = 0f
                        detectVerticalDragGestures(onDragStart = { moved = 0f }) { change, dy ->
                            change.consume(); val before = moved; moved += dy
                            if (before < pull && moved >= pull) dismiss()
                        }
                    }
                    .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "페이지 목록 닫기", role = Role.Button, onClick = onDismiss)
                    .semantics { contentDescription = "페이지 목록 손잡이" },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(36.dp, 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape)) }
            Film(currentPage, pageCount, thumb, stamp, onSelect, onReorder)
        }
    }
}

/** 필름줄에서 집어 든 그림. [x]는 줄의 왼쪽 끝에서 잰 그림의 자리. */
private class Held {
    var id by mutableIntStateOf(-1)
    var x by mutableFloatStateOf(0f)
    /** 손을 뗀 뒤 제자리로 돌아가는 그림과 남은 거리. */
    var landing by mutableIntStateOf(-1)
    val rest = Animatable(0f)
}

@Composable
private fun Film(currentPage: Int, pageCount: Int, thumb: (Int) -> Bitmap?, stamp: (Int) -> Long, onSelect: (Int) -> Unit, onReorder: (List<Int>) -> Boolean) {
    // 그림마다 변하지 않는 번호를 붙인다. saved는 파일의 순서, order는 끄는 동안 보이는 순서.
    var saved by remember(pageCount) { mutableStateOf((0 until pageCount).toList()) }
    var order by remember(pageCount) { mutableStateOf(saved) }
    val list = rememberLazyListState((currentPage - 2).coerceAtLeast(0))
    val held = remember(pageCount) { Held() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val edge = with(LocalDensity.current) { EdgeZone.toPx() }
    val now = saved.getOrElse(currentPage) { -1 }

    // 고른 쪽이 늘 가운데쯤 오게 부드럽게 따라간다.
    LaunchedEffect(currentPage) { if (held.id == -1) list.center(currentPage) }

    fun slot(id: Int) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
    /** 집어 든 그림의 한가운데가 옆 그림의 한가운데를 넘으면 자리를 바꾼다. */
    fun settleOrder() {
        val me = slot(held.id) ?: return
        val middle = held.x + me.size / 2f
        val target = list.layoutInfo.visibleItemsInfo.filter {
            val c = it.offset + it.size / 2f
            (it.index > me.index && middle > c) || (it.index < me.index && middle < c)
        }.let { over -> if (middle > me.offset + me.size / 2f) over.maxByOrNull { it.index } else over.minByOrNull { it.index } } ?: return
        val from = order.indexOf(held.id); val to = target.index
        if (from == -1 || from == to || to !in order.indices) return
        // 맨 앞에 보이던 그림이 자리를 옮기면 줄이 그 그림을 따라 움직이므로, 보던 자리를 붙잡는다.
        if (from == list.firstVisibleItemIndex || to == list.firstVisibleItemIndex) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        order = order.moved(from, to)
    }
    fun commit() {
        val moves = pageMoves(saved, order)
        if (moves == moves.indices.toList() || onReorder(moves)) saved = order else order = saved
    }
    fun drop() {
        val id = held.id
        val left = slot(id)?.let { held.x - it.offset } ?: 0f
        held.id = -1; held.landing = id
        // 멈추지 않고 바로 시작해야 한 프레임 튀지 않는다.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            held.rest.snapTo(left)
            held.rest.animateTo(0f, spring(0.7f, Spring.StiffnessMediumLow))
            if (held.landing == id) held.landing = -1
        }
        commit()
    }
    // 끝으로 끌고 가면 줄이 따라 흐른다. 가장자리에 가까울수록 빠르다.
    LaunchedEffect(held.id != -1) {
        while (held.id != -1) {
            withFrameNanos { }
            val me = slot(held.id) ?: continue
            val info = list.layoutInfo
            val over = held.x + me.size - (info.viewportEndOffset - edge)
            val under = (info.viewportStartOffset + edge) - held.x
            val step = when { over > 0 -> over; under > 0 -> -under; else -> 0f }
            if (step != 0f && list.scrollBy(step.coerceIn(-edge, edge) * 0.14f) != 0f) settleOrder()
        }
    }

    LazyRow(
        Modifier.fillMaxWidth().height(SlotHeight + 26.dp), list,
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Bottom,
    ) {
        itemsIndexed(order, key = { _, id -> id }) { at, id ->
            val page = saved.indexOf(id)
            val up = held.id == id
            val select by rememberUpdatedState { onSelect(saved.indexOf(id)) }
            val end by rememberUpdatedState(::drop)
            val follow by rememberUpdatedState(::settleOrder)
            FilmFrame(
                id, page, at + 1, chosen = id == now, held = held, list = list, thumb = thumb, stamp = stamp,
                modifier = Modifier.pointerInput(id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val long = awaitLongPressOrCancellation(down.id)
                        if (long == null) {
                            // 줄을 밀었으면 아무 일도 하지 않는다.
                            val last = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (last != null && last.changedToUp()) { last.consume(); select() }
                            return@awaitEachGesture
                        }
                        // 한 번에 하나만 집는다.
                        val start = slot(id)
                        if (held.id != -1 || start == null) return@awaitEachGesture
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        held.landing = -1; held.x = start.offset.toFloat(); held.id = id
                        try {
                            drag(long.id) { change -> held.x += change.positionChange().x; change.consume(); follow() }
                        } finally { if (held.id == id) end() }
                    }
                }.semantics(mergeDescendants = true) {
                    role = Role.Button; selected = id == now; contentDescription = "${at + 1}쪽"
                    onClick("이 쪽으로 가기") { select(); true }
                    customActions = listOfNotNull(
                        if (at > 0) CustomAccessibilityAction("앞으로 옮기기") { order = order.moved(at, at - 1); commit(); true } else null,
                        if (at < order.lastIndex) CustomAccessibilityAction("뒤로 옮기기") { order = order.moved(at, at + 1); commit(); true } else null,
                    )
                }.then(if (up) Modifier.zIndex(2f) else if (held.landing == id) Modifier.zIndex(1f) else Modifier),
            )
        }
    }
}

/** 필름 한 칸. 고른 쪽은 넓고 크게, 나머지는 좁게 잘려 보인다. */
@Composable
private fun LazyItemScope.FilmFrame(
    id: Int, page: Int, number: Int, chosen: Boolean, held: Held, list: LazyListState,
    thumb: (Int) -> Bitmap?, stamp: (Int) -> Long, modifier: Modifier,
) {
    var picture by remember(id) { mutableStateOf<Bitmap?>(null) }
    var seen by remember(id) { mutableLongStateOf(-1L) }
    // 줄이 열려 있는 동안 그림이 저장되면(되돌리기, 순서 바꾸기) 작은 그림도 따라 바뀐다.
    LaunchedEffect(id, page) {
        while (true) {
            val at = withContext(Dispatchers.IO) { stamp(page) }
            if (at != seen) { picture = withContext(Dispatchers.IO) { runCatching { thumb(page) }.getOrNull() }; seen = at }
            delay(700)
        }
    }
    val up = held.id == id
    val soft = spring<Dp>(0.72f, Spring.StiffnessMediumLow)
    val width by animateDpAsState(if (chosen) 72.dp else 50.dp, soft, label = "폭")
    val height by animateDpAsState(if (chosen) 96.dp else 78.dp, soft, label = "높이")
    val raised by animateFloatAsState(if (up) 1f else 0f, spring(0.6f, Spring.StiffnessMedium), label = "집어 들기")
    val shape = RoundedCornerShape(8.dp)
    Column(
        // 끌고 있는 그림은 손을 따라가고, 나머지는 비켜 준다.
        (if (up || held.landing == id) Modifier else Modifier.animateItem(placementSpec = spring(0.8f, Spring.StiffnessMediumLow, IntOffset.VisibilityThreshold)))
            .then(modifier)
            .graphicsLayer {
                translationX = when {
                    held.id == id -> list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }?.let { held.x - it.offset } ?: 0f
                    held.landing == id -> held.rest.value
                    else -> 0f
                }
                scaleX = 1f + 0.1f * raised; scaleY = scaleX; rotationZ = -3f * raised; translationY = -6.dp.toPx() * raised
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(SlotHeight), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.size(width, height).shadow((2f + 10f * raised).dp, shape).clip(shape).background(Color.White)
                    .border(if (chosen) 2.5.dp else 1.dp, if (chosen) DaymoryTeal else MaterialTheme.colorScheme.outlineVariant, shape),
            ) {
                // 누운 그림은 고른 쪽에서만 통째로 보인다.
                picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (chosen && it.width > it.height) ContentScale.Fit else ContentScale.Crop) }
            }
        }
        Text(
            "$number", Modifier.padding(top = 4.dp).height(22.dp), fontSize = 12.sp, maxLines = 1,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
            color = if (chosen) DaymoryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private suspend fun LazyListState.center(index: Int) {
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) { animateScrollToItem((index - 2).coerceAtLeast(0)) }
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val middle = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    animateScrollBy(item.offset + item.size / 2f - middle, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
}

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

/** 그림 번호로 적은 순서 [before]가 [after]로 바뀌었을 때, 새 자리마다 예전에 몇 번째 쪽이었는지. */
internal fun pageMoves(before: List<Int>, after: List<Int>): List<Int> = after.map(before::indexOf)
