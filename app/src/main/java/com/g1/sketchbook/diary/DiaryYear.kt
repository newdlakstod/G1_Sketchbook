package com.g1.sketchbook.diary

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.diary.export.handwriting
import com.g1.sketchbook.diary.export.rememberExporter
import com.g1.sketchbook.ui.theme.Cavorting
import com.g1.sketchbook.ui.theme.Dimens
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 연력. 한 해에 그린 그림을 배경 없이 작은 달 열두 개에 모아 본다. 그림 달력([DiaryMonthScreen])의 연월을 누르면 열린다.
 * 그림을 누르면 하루 보기, 그림이 없는 곳을 누르면 그달의 그림 달력이 열린다. 길게 누른 채 움직이면 그 자리의 그림이 크게 뜬다.
 */
@Composable
fun DiaryYearScreen(
    year: Int,
    onBack: () -> Unit,
    onYear: (Int) -> Unit,
    onOpenDay: (String) -> Unit,
    /** 그달의 그림 달력을 이 날이 골라진 채로 연다. */
    onOpenMonth: (String) -> Unit,
    previewPictures: Map<String, Bitmap>? = null,
    /** 계정 동기화가 끝날 때마다 바뀐다. */
    syncGeneration: Int = 0,
) {
    val ctx = LocalContext.current
    val repo = if (previewPictures == null) remember(ctx) { DiaryRepository(ctx) } else null
    val today = remember(repo) { repo?.today() ?: "2026-08-17" }
    val typeface = remember(ctx) { handwriting(ctx) }
    val painter = remember(typeface) { YearPainter(typeface) }
    var marked by remember(year) { mutableStateOf(previewPictures?.keys.orEmpty()) }
    val pictures = remember(year) { mutableStateMapOf<String, Bitmap>().apply { previewPictures?.let(::putAll) } }
    var ready by remember(year) { mutableStateOf(previewPictures != null) }
    var peek by remember(year) { mutableStateOf<String?>(null) }
    var peekLow by remember { mutableStateOf(false) }
    val exporter = rememberExporter {}
    BackHandler { onBack() }

    LaunchedEffect(repo, year, syncGeneration) {
        if (repo == null) return@LaunchedEffect
        ready = false
        val dates = withContext(Dispatchers.IO) { repo.listDates().filter { it.startsWith("$year-") }.sorted() }
        marked = dates.toSet()
        pictures.keys.retainAll(marked)
        val queue = ConcurrentLinkedQueue(dates)
        // 처음에는 원본을 읽어 줄이느라 걸리므로 몇 장씩 나란히 읽는다. 한 번 만든 것은 파일로 남아 다음부터 빠르다.
        coroutineScope {
            repeat(3) {
                launch(Dispatchers.IO) {
                    while (true) {
                        ensureActive()
                        val date = queue.poll() ?: break
                        val cut = runCatching { repo.loadCutout(date) }
                        withContext(Dispatchers.Main) {
                            val image = cut.getOrNull()
                            if (image != null) pictures[date] = image
                            else { pictures.remove(date); marked = marked - date }   // 다 지워진 일기는 그림이 없는 날로 보인다.
                        }
                    }
                }
            }
        }
        ready = true
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", modifier = Modifier.size(Dimens.Calendar.editIcon)) }
            Text("$year", fontFamily = Cavorting, fontSize = Dimens.Calendar.monthSp, color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1, modifier = Modifier.weight(1f))
            MonthArrow(pointLeft = true, unit = "해") { onYear(year - 1) }
            MonthArrow(pointLeft = false, unit = "해") { onYear(year + 1) }
            IconButton(
                onClick = { val m = marked; val p = pictures.toMap(); exporter.save("daymory_${year}_year") { renderYearPoster(typeface, year, m, p, today) } },
                enabled = ready && !exporter.saving && pictures.isNotEmpty(),
            ) {
                if (exporter.saving || (!ready && marked.isNotEmpty())) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.FileDownload, "연력을 이미지로 저장", modifier = Modifier.size(Dimens.Calendar.editIcon))
            }
        }
        // 어두운 테마에서도 그림의 어두운 선이 보이게 밝은 종이 위에 놓는다. 밝은 테마에서는 바탕과 같은 색이라 이어져 보인다.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(YearPainter.GROUND)).padding(horizontal = 4.dp, vertical = 8.dp)) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val layout = remember(year, w, h) { YearLayout(year, w, h, if (w > h) 6 else 3) }
            val off = Offset((w - layout.width) / 2f, (h - layout.height).coerceAtLeast(0f) / 2f)
            val haptics = LocalHapticFeedback.current
            val openDay by rememberUpdatedState(onOpenDay)
            val openMonth by rememberUpdatedState { month: Int -> onOpenMonth(dayToShow(marked, year, month, today)) }
            Canvas(
                Modifier.fillMaxSize()
                    .semantics {
                        contentDescription = "${year}년 연력, 그림 ${marked.size}일"
                        customActions = (0..11).map { m -> CustomAccessibilityAction("${m + 1}월 열기") { openMonth(m); true } }
                    }
                    .pointerInput(layout) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val long = awaitLongPressOrCancellation(down.id)
                            if (long == null) {
                                val last = currentEvent.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                if (!last.changedToUp() || (last.position - down.position).getDistance() > viewConfiguration.touchSlop * 2) return@awaitEachGesture
                                last.consume()
                                val p = last.position - off
                                val day = layout.nearest(p.x, p.y, marked)
                                if (day != null) openDay(day) else openMonth(layout.monthAt(p.x, p.y))
                                return@awaitEachGesture
                            }
                            fun look(at: Offset) {
                                val day = layout.nearest(at.x - off.x, at.y - off.y, marked, layout.cellWidth * 2f) ?: return
                                if (day != peek) { peek = day; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                peekLow = at.y < size.height / 2f
                            }
                            try {
                                look(long.position)
                                drag(long.id) { it.consume(); look(it.position) }
                            } finally { peek = null }
                        }
                    },
            ) {
                drawIntoCanvas {
                    val c = it.nativeCanvas
                    c.save(); c.translate(off.x, off.y)
                    painter.draw(c, layout, marked, pictures, today, today)
                    c.restore()
                }
            }
            Peek(repo, peek, pictures, Modifier.align(if (peekLow) Alignment.BottomCenter else Alignment.TopCenter))
        }
    }
}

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
