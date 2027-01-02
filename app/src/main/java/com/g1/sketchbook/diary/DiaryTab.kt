package com.g1.sketchbook.diary

import android.content.res.Configuration
import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.diary.export.handwriting
import com.g1.sketchbook.diary.export.rememberExporter
import com.g1.sketchbook.ui.theme.Cavorting
import com.g1.sketchbook.ui.theme.Dimens
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 월 달력에 놓는, 배경을 뺀 그림. 다른 탭에 다녀와도 다시 읽지 않는다. 그림을 고치면 열쇠([DiaryRepository.stamp])가 바뀐다. */
private val DayThumbs = LruCache<String, Bitmap>(70)

/** 두 손가락 사이가 이 배수(자연로그)만큼 변하면 한 단계가 넘어간다. 실제 배율과 비슷해 그림이 손가락을 따라온다. */
private val DayZoom = ln(2.8f)
private val OverviewZoom = ln(1.9f)

/**
 * 일기 탭의 달력 한 장. 두 손가락을 오므리면 보던 달이 줄어들어 반년(여섯 달), 연(열두 달)의 제자리로 들어가고, 벌리면 그 자리의 달이나 날이 커진다.
 * 줌은 늘 한 단계씩 간다. 월에서 날을 누르면 하루 보기가 열리고, 연이나 반년에서 달을 누르면 그쪽으로 한 단계 들어간다.
 * 두 손가락으로 옆으로 밀면 앞뒤 달(반년, 해)로 넘어간다. 연이나 반년에서 길게 누르면 손가락 아래의 그림이 크게 뜬다.
 */
@Composable
fun DiaryCalendarScreen(
    onOpenDiary: (String) -> Unit,
    onOpenDay: (String) -> Unit,
    /** 그달의 달력 포스터를 연다(월은 0부터). */
    onOpenPoster: (Int, Int) -> Unit = { _, _ -> },
    /** 마지막으로 보던 날. 다른 화면에서 돌아오면 그달을 보여 준다. */
    pickedDay: String? = null,
    onPickDay: (String) -> Unit = {},
    /** 하루 보기에서 막 돌아왔으면 그날. 그 칸으로 줄어들며 나타나고, 끝나면 [onReturned]를 부른다. */
    returnedFrom: String? = null,
    onReturned: () -> Unit = {},
    previewMarkedDates: Set<String>? = null,
    previewPicture: Bitmap? = null,
    previewYear: Boolean = false,
    /** 계정 동기화가 끝날 때마다 바뀐다. 받아 온 일기가 달력에 바로 보이게 다시 읽는다. */
    syncGeneration: Int = 0,
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val repo = if (previewMarkedDates == null) remember(ctx) { DiaryRepository(ctx) } else null
    val today = remember(repo) { repo?.today() ?: "2026-08-17" }
    val start = remember { (returnedFrom ?: pickedDay ?: today).split("-").map { it.toInt() } }
    var year by remember { mutableIntStateOf(start[0]) }
    var month by remember { mutableIntStateOf(start[1] - 1) } // 0-based
    var focusDay by remember { mutableIntStateOf(start[2]) }

    // 줌. 손가락을 따라 움직이다가 손을 떼면 [level]로 간다.
    var level by remember { mutableIntStateOf(if (previewYear) YEAR_LEVEL else MONTH_LEVEL) }
    var zoom by remember { mutableFloatStateOf(if (returnedFrom != null) DAY_LEVEL.toFloat() else level.toFloat()) }
    var opening by remember { mutableStateOf(false) }
    val motion = remember { arrayOfNulls<Job>(1) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val openDay by rememberUpdatedState(onOpenDay)
    val pickDay by rememberUpdatedState(onPickDay)

    fun goTo(target: Int, speed: Float = 0f) {
        if (target != level) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        motion[0]?.cancel()
        if (target == DAY_LEVEL) opening = true else level = target
        motion[0] = scope.launch {
            // 살짝 되튀며 멎는다. 하루로 들어갈 때는 튕기지 않고 그대로 뚫고 들어간다.
            val spec = if (target == DAY_LEVEL) spring<Float>(1f, 420f, 0.01f) else spring(0.82f, 320f, 0.001f)
            val fromAbove = zoom > 0f
            // 월에서 멎을 때 지나치면 하루 쪽 줌이 되므로 그쪽으로는 넘지 않는다.
            animate(zoom, target.toFloat(), speed, spec) { v, _ -> zoom = if (target == MONTH_LEVEL && fromAbove) v.coerceAtLeast(0f) else v }
            if (target == DAY_LEVEL) openDay(dateOf(year, month, focusDay))
        }
    }
    LaunchedEffect(Unit) {
        if (returnedFrom == null) return@LaunchedEffect
        onReturned()
        motion[0] = scope.launch { animate(zoom, 0f, 0f, spring(1f, 300f, 0.002f)) { v, _ -> zoom = v } }
    }
    BackHandler(level > MONTH_LEVEL) { goTo(level - 1) }

    // 그림. 보는 달은 크게, 한 해 전체는 작게 읽어 둔다.
    var marked by remember(previewMarkedDates) { mutableStateOf(previewMarkedDates ?: emptySet()) }
    val small = remember { mutableStateMapOf<String, Bitmap>() }
    val sharp = remember { mutableStateMapOf<String, Bitmap>() }
    var ready by remember { mutableStateOf(repo == null) }
    LaunchedEffect(repo, year, syncGeneration) {
        if (repo == null) return@LaunchedEffect
        ready = false
        val dates = withContext(Dispatchers.IO) { repo.listDates().filter { it.startsWith("$year-") }.sortedDescending() }
        marked = dates.toSet()
        small.keys.retainAll(marked)
        delay(300)   // 보는 달의 그림을 먼저 읽는다.
        val queue = ConcurrentLinkedQueue(dates)
        coroutineScope {
            repeat(2) {
                launch(Dispatchers.IO) {
                    while (true) {
                        ensureActive()
                        val date = queue.poll() ?: break
                        val cut = runCatching { repo.loadCutout(date) }
                        withContext(Dispatchers.Main) {
                            val image = cut.getOrNull()
                            if (image != null) small[date] = image
                            else { small.remove(date); if (cut.isSuccess) marked = marked - date }   // 다 지워진 일기는 그림이 없는 날로 보인다.
                        }
                    }
                }
            }
        }
        ready = true
    }
    LaunchedEffect(repo, year, month, syncGeneration) {
        if (repo == null) return@LaunchedEffect
        sharp.keys.retainAll { it.startsWith(dateOf(year, month, 1).take(7)) }
        withContext(Dispatchers.IO) {
            for (date in datesWithDiary(repo, year, month).sortedDescending()) {
                ensureActive()
                val key = repo.stamp(date)
                val image = DayThumbs.get(key) ?: runCatching { repo.loadCutout(date, MONTH_CUTOUT_SIDE) }.getOrNull()?.also { DayThumbs.put(key, it) }
                withContext(Dispatchers.Main) { if (image != null) sharp[date] = image else sharp.remove(date) }
            }
        }
    }
    val picture: (String) -> Bitmap? = { sharp[it] ?: small[it] ?: previewPicture?.takeIf { _ -> it in marked } }

    // 자리. 월 달력은 탭의 본문 자리에, 연력은 제목까지 걷어 낸 화면 전체에 놓인다.
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val yearHeaderTop = if (landscape) Dimens.Landscape.topMargin else 28.dp
    val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var screen by remember { mutableStateOf(Size.Zero) }
    var monthBox by remember { mutableStateOf(Rect.Zero) }
    val space by remember(landscape, density) {
        derivedStateOf {
            if (screen.width <= 0f || monthBox.width <= 0f || monthBox.height <= 0f) return@derivedStateOf null
            with(density) {
                val side = 16.dp.toPx()
                val top = (yearHeaderTop + YearHeaderHeight + 8.dp).toPx()
                val room = screen.height - top - 12.dp.toPx()
                val wide = screen.width > room
                val whole = YearLayout(year, screen.width - side * 2, room, if (wide) 6 else 3)
                val half = YearLayout(year, screen.width - side * 2, room, if (wide) 3 else 2, first = month / 6 * 6, count = 6)
                fun down(l: YearLayout) = top + (room - l.height).coerceAtLeast(0f) / 2f
                CalendarSpace(whole, side, down(whole), half, side, down(half),
                    Box4(monthBox.left, monthBox.top, monthBox.width, monthBox.height), screen.width, screen.height)
            }
        }
    }
    /** 여러 달을 모아 보는 중(반년이나 연). */
    val overview by remember { derivedStateOf { zoom > 0.5f } }
    val wholeYear by remember { derivedStateOf { zoom > 1.5f } }
    var peek by remember { mutableStateOf<String?>(null) }
    var peekLow by remember { mutableStateOf(false) }

    fun openDayAt(day: Int) { focusDay = day; goTo(DAY_LEVEL) }
    fun moveMonth(delta: Int) {
        if (overview || opening) return
        val to = year * 12 + month + delta
        year = to / 12; month = to % 12; focusDay = 1
        pickDay(dateOf(year, month, 1))
    }
    /** 반년에서는 여섯 달, 연에서는 한 해를 넘긴다. */
    fun movePage(delta: Int) {
        if (!overview) return
        val to = year * 12 + month + delta * if (wholeYear) 12 else 6
        year = to / 12; month = to % 12; focusDay = 1
        pickDay(dateOf(year, month, 1))
    }
    // 두 손가락으로 옆으로 넘기기. 달력이 손가락을 따라 밀리고, 넘어가면 다음 장이 반대쪽에서 들어온다.
    var slide by remember { mutableFloatStateOf(0f) }
    var turning by remember { mutableStateOf(false) }
    val sliding = remember { arrayOfNulls<Job>(1) }
    /** [moved]는 이번에 민 거리, [speed]는 1초에 움직인 px. */
    fun letGo(moved: Float, speed: Float) {
        val far = screen.width
        val delta = swipeTurn(moved, speed, far, with(density) { 500.dp.toPx() })
        sliding[0]?.cancel()
        turning = delta != 0
        sliding[0] = scope.launch {
            if (delta != 0) {
                animate(slide, -delta * far * 0.7f, 0f, tween(110, easing = LinearEasing)) { v, _ -> slide = v }
                if (level == MONTH_LEVEL) moveMonth(delta) else movePage(delta)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                slide = delta * far * 0.5f
                turning = false
            }
            animate(slide, 0f, 0f, spring(0.9f, 380f, 0.5f)) { v, _ -> slide = v }
        }
    }
    fun look(at: Offset) {
        val s = space ?: return
        val date = s.nearest(level, at.x, at.y, marked) ?: return
        if (date != peek) { peek = date; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        peekLow = at.y < screen.height / 2f
    }
    fun zoomToMonthAt(at: Offset) { space?.let { month = it.monthAt(level, at.x, at.y); focusDay = 1; pickDay(dateOf(year, month, 1)) } }
    fun tap(at: Offset) {
        val s = space ?: return
        if (level > MONTH_LEVEL) {
            if (abs(zoom - level) > 0.1f || at.y < with(density) { (yearHeaderTop + YearHeaderHeight).toPx() }) return
            zoomToMonthAt(at)
            goTo(level - 1)
        } else if (zoom < 0.1f) s.dayAt(month, at.x, at.y)?.let(::openDayAt)
    }

    val gestures = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (opening || turning) return@awaitEachGesture
            var moved = false
            var held = false
            var last = down.uptimeMillis
            try {
                while (true) {
                    val event = if (level > MONTH_LEVEL && !moved && !held) {
                        withTimeoutOrNull((viewConfiguration.longPressTimeoutMillis - (last - down.uptimeMillis)).coerceAtLeast(1)) { awaitPointerEvent() }
                    } else awaitPointerEvent()
                    if (event == null) { held = true; look(down.position); continue }
                    last = event.changes.first().uptimeMillis
                    if (event.changes.count { it.pressed } >= 2) {
                        // 두 손가락: 줌인지 옆으로 밀기인지 먼저 정하고, 손을 뗄 때까지 그것만 한다.
                        peek = null
                        motion[0]?.cancel()
                        val from = level
                        val center = event.calculateCentroid(useCurrent = true)
                        var aim = from > MONTH_LEVEL && abs(zoom - from) < 0.05f   // 모아 보다가 벌리기 시작하면 그 자리의 달로 들어간다.
                        val day = if (from == MONTH_LEVEL) space?.dayAt(month, center.x, center.y) else null
                        if (day != null && abs(zoom) < 0.05f) focusDay = day
                        // 한 번에 한 단계만. 월에서는 날짜 위에서 벌렸을 때만 하루로 들어간다.
                        val least = if (from == MONTH_LEVEL && day == null) MONTH_LEVEL else from - 1
                        val most = (from + 1).coerceAtMost(YEAR_LEVEL)
                        var mode = if (abs(zoom - from) < 0.05f) null else TwoFingers.ZOOM
                        val size0 = event.calculateCentroidSize(useCurrent = true)
                        var drag = Offset.Zero
                        sliding[0]?.cancel()
                        val slide0 = slide
                        var raw = zoom
                        var speed = 0f
                        var settled = false
                        while (true) {
                            val e = awaitPointerEvent()
                            val fingers = e.changes.count { it.pressed }
                            if (fingers >= 2) {
                                val time = e.changes.first().uptimeMillis
                                val gap = (time - last).coerceAtLeast(1)
                                drag += e.calculatePan()
                                if (mode == null) {
                                    mode = twoFingerMove(drag.x, drag.y, e.calculateCentroidSize(useCurrent = true) - size0, viewConfiguration.touchSlop)
                                    if (mode == TwoFingers.ZOOM) slide = 0f
                                }
                                if (mode != TwoFingers.ZOOM) {
                                    if (mode == TwoFingers.SWIPE) {
                                        slide = slide0 + drag.x
                                        speed = speed * 0.6f + e.calculatePan().x * 1000f / gap * 0.4f
                                    }
                                    last = time
                                    e.changes.forEach { it.consume() }
                                    continue
                                }
                                val step = -ln(e.calculateZoom().coerceIn(0.5f, 2f)) / if (raw < 0f) DayZoom else OverviewZoom
                                raw += step
                                if (aim && raw < from) { aim = false; zoomToMonthAt(center) }
                                speed = speed * 0.6f + step * 1000f / gap * 0.4f
                                last = time
                                // 더 갈 곳이 없으면 고무줄처럼 조금만 따라온다.
                                zoom = if (raw > most) most + ((raw - most) * 0.2f).coerceAtMost(0.15f) else raw.coerceAtLeast(least.toFloat())
                            } else {
                                settled = true
                                if (mode == TwoFingers.ZOOM) goTo(settleLevel(from, zoom, speed).coerceAtLeast(least), speed.coerceIn(-6f, 6f))
                                else if (mode == TwoFingers.SWIPE) letGo(drag.x, speed) else letGo(0f, 0f)
                            }
                            e.changes.forEach { it.consume() }
                            if (fingers == 0) return@awaitEachGesture
                            if (settled) { while (awaitPointerEvent().changes.onEach { it.consume() }.any { it.pressed }) Unit; return@awaitEachGesture }
                        }
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (!moved && !held && !change.isConsumed) { change.consume(); tap(change.position) }
                        break
                    }
                    if (held) { look(change.position); change.consume() }
                    else if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                }
            } finally { peek = null }
        }
    }

    val typeface = remember(ctx) { handwriting(ctx) }
    val painter = remember(typeface) { YearPainter(typeface) }
    val exporter = rememberExporter {}
    // 그림에 종이가 없어서, 어두운 테마에서는 어두운 선이 묻히지 않게 밝은 종이 위에 놓는다.
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ink = if (dark) Color(YearPainter.INK) else MaterialTheme.colorScheme.onSurface

    Box(Modifier.fillMaxSize().clipToBounds().onPlaced { root[0] = it; screen = Size(it.size.width.toFloat(), it.size.height.toFloat()) }.then(gestures)) {
        if (dark) Canvas(Modifier.fillMaxSize()) {
            val s = space ?: return@Canvas
            val out = zoom.coerceIn(0f, 1f)
            val pad = 8.dp.toPx()
            fun mix(a: Float, b: Float) = a + (b - a) * out
            val top = mix(s.month.top - WeekdayHeight.toPx(), (yearHeaderTop + YearHeaderHeight).toPx())
            drawRoundRect(Color(YearPainter.GROUND), Offset(mix(s.month.left - pad, pad), top),
                Size(mix(s.month.width + pad * 2, size.width - pad * 2), mix(s.month.top + s.month.height, size.height - pad / 2) - top),
                CornerRadius(16.dp.toPx()), alpha = (1f + zoom).coerceIn(0f, 1f))
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            translationX = slide
            alpha = (1f - abs(slide) / (screen.width * 0.7f).coerceAtLeast(1f)).coerceIn(0f, 1f)
        }) {
            val s = space ?: return@Canvas
            drawIntoCanvas {
                // 월에서 반년까지는 반년 장을 줌한다. 반년과 연 사이에서는 보던 달이 그대로 이어지고 나머지 달이 서로 바뀐다.
                val turn = (zoom - HALF_LEVEL).coerceIn(0f, 1f)
                val main = if (turn > 0f) s.year else s.half
                if (turn > 0f && turn < 1f) painter.draw(it.nativeCanvas, s.half, marked, picture, today, today, s.place(s.half, month, focusDay, zoom), zoom, month,
                    others = (1f - 1.7f * turn).coerceIn(0f, 1f), withFocus = false)
                painter.draw(it.nativeCanvas, main, marked, picture, today, today, s.place(main, month, focusDay, zoom), zoom, month, focusDay,
                    others = (if (turn > 0f) 1.7f * turn - 0.7f else (zoom - 0.15f) * 3f).coerceIn(0f, 1f),
                    numberSize = Dimens.Calendar.daySp.toPx() / s.monthCellWidth, ringWidth = 2.5.dp.toPx(), ink = ink.toArgb())
            }
        }
        com.g1.sketchbook.ui.main.MainTabPage(
            title = "A piece of today",
            modifier = Modifier.graphicsLayer {
                // 줌을 시작하면 제목은 금방 비켜 준다.
                alpha = (1f - abs(zoom) * 5f).coerceIn(0f, 1f)   // 옮기지는 않는다. 안의 달력 자리를 재고 있다.
            },
            contentSidePadding = 20.dp,
            actions = {
                IconButton(onClick = { if (!overview && !opening) onOpenPoster(year, month) }) {
                    Icon(Icons.Filled.FileDownload, "이 달을 달력 포스터로 저장", modifier = Modifier.size(Dimens.Calendar.editIcon))
                }
                IconButton(onClick = { if (!overview && !opening) onOpenDiary(today) }) {
                    Icon(
                        com.g1.sketchbook.brush.IconDrawLine, "오늘 일기 그리기",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(Dimens.Calendar.editIcon),
                    )
                }
            },
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                Text("%d.%02d".format(java.util.Locale.US, year, month + 1), fontFamily = Cavorting, fontSize = Dimens.Calendar.yearMonthSp,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Box(Modifier.align(Alignment.CenterStart)) { MonthArrow(pointLeft = true) { moveMonth(-1) } }
                Box(Modifier.align(Alignment.CenterEnd)) { MonthArrow(pointLeft = false) { moveMonth(1) } }
            }
            val count = dateOf(year, month, 1).take(7).let { m -> marked.count { it.startsWith(m) } }
            Text(
                "이번 달 ${count}일 기록", fontFamily = Cavorting, fontSize = Dimens.Calendar.summarySp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Spacer(Modifier.height(Dimens.Calendar.titleGap))
            Row(Modifier.fillMaxWidth().height(WeekdayHeight)) {
                WeekHeaders.forEach { wd ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        Text(wd, fontFamily = Cavorting, fontSize = Dimens.Calendar.weekdaySp, color = ink.copy(alpha = 0.6f), maxLines = 1, softWrap = false)
                    }
                }
            }
            // 달력은 뒤의 캔버스가 그린다. 여기는 자리를 재고, 화면 읽기 기능에 날짜를 알려 준다.
            Column(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { c -> root[0]?.takeIf { it.isAttached }?.let { monthBox = it.localBoundingBoxOf(c, clipBounds = false) } }) {
                if (!overview) monthCells(year, month).chunked(7).filter { w -> w.any { it > 0 } }.forEach { week ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        week.forEach { d ->
                            Box(Modifier.weight(1f).fillMaxHeight().then(if (d == 0) Modifier else Modifier.semantics {
                                contentDescription = "${month + 1}월 ${d}일" + if (dateOf(year, month, d) in marked) ", 그림 있음" else ""
                                onClick("하루 보기") { openDayAt(d); true }
                                customActions = listOf(CustomAccessibilityAction("반년 보기") { goTo(HALF_LEVEL); true }, CustomAccessibilityAction("연력 보기") { goTo(YEAR_LEVEL); true })
                            }))
                        }
                    }
                }
            }
        }
        if (overview) {
            val shown = if (wholeYear) 0..11 else (month / 6 * 6).let { it..it + 5 }
            Box(
                Modifier.fillMaxWidth().padding(top = yearHeaderTop, start = 12.dp, end = 12.dp).height(YearHeaderHeight)
                    .graphicsLayer { alpha = (zoom * 5f - 4f).coerceIn(0f, 1f); translationY = 24.dp.toPx() * (1f - zoom).coerceIn(0f, 1f) }
                    .semantics {
                        contentDescription = (if (wholeYear) "${year}년 연력, 그림 ${marked.size}일" else "${year}년 ${shown.first + 1}월부터 ${shown.last + 1}월까지")
                        customActions = shown.map { m -> CustomAccessibilityAction("${m + 1}월 열기") { month = m; focusDay = 1; goTo(MONTH_LEVEL); true } }
                    },
            ) {
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    MonthArrow(pointLeft = true, unit = if (wholeYear) "해" else "여섯 달") { movePage(-1) }
                    Text(if (wholeYear) "$year" else "%d.%02d-%02d".format(java.util.Locale.US, year, shown.first + 1, shown.last + 1), fontFamily = Cavorting, fontSize = Dimens.Calendar.yearMonthSp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                        modifier = Modifier.padding(horizontal = 18.dp))
                    MonthArrow(pointLeft = false, unit = if (wholeYear) "해" else "여섯 달") { movePage(1) }
                }
                if (wholeYear) IconButton(
                    onClick = {
                        val y = year; val m = marked; val p = small.toMap()
                        exporter.save("daymory_${y}_year") { renderYearPoster(typeface, y, m, p, today) }
                    },
                    enabled = ready && !exporter.saving && small.isNotEmpty(), modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    if (exporter.saving || (!ready && marked.isNotEmpty())) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.FileDownload, "연력을 이미지로 저장", modifier = Modifier.size(Dimens.Calendar.editIcon))
                }
            }
        }
        Peek(repo, peek, small, Modifier.align(if (peekLow) Alignment.BottomCenter else Alignment.TopCenter))
    }
}

internal val TodayPink = Color(0xFFE3B7B7)
private val WeekdayHeight = 36.dp
private val YearHeaderHeight = 52.dp

/** 손가락 아래의 그림을 크게 보여 주는 카드. 손에 가리지 않게 화면의 반대쪽에 뜬다. */
@Composable
private fun Peek(repo: DiaryRepository?, date: String?, pictures: Map<String, Bitmap>, modifier: Modifier) {
    var last by remember { mutableStateOf("") }
    if (date != null) last = date
    var sharp by remember { mutableStateOf<Pair<String, Bitmap?>?>(null) }
    val side = with(LocalDensity.current) { 220.dp.roundToPx() }
    LaunchedEffect(date) {
        if (date == null || repo == null) return@LaunchedEffect
        sharp = date to withContext(Dispatchers.IO) { runCatching { repo.loadCutout(date, side) }.getOrNull() }
    }
    AnimatedVisibility(date != null, modifier, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
        Box(Modifier.padding(12.dp).shadow(10.dp, RoundedCornerShape(20.dp)).background(Color(0xFFFFFDF8), RoundedCornerShape(20.dp)).padding(14.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val image = sharp?.takeIf { it.first == last }?.second ?: pictures[last]
                Box(Modifier.size(220.dp)) { image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
                Text(last.drop(5).replace('-', '.'), fontFamily = Cavorting, fontSize = 20.sp, color = Color(YearPainter.INK), modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
