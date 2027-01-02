package com.g1.sketchbook.diary

import android.content.res.Configuration
import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.brush.IconDrawLine
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.theme.Cavorting
import com.g1.sketchbook.ui.theme.DaymoryTeal
import com.g1.sketchbook.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext


/** 달력에 놓는, 배경을 뺀 작은 그림. 다른 탭에 다녀와도 다시 읽지 않는다. 그림을 고치면 열쇠([DiaryRepository.stamp])가 바뀐다. */
private val DayThumbs = LruCache<String, ImageBitmap>(70)

internal fun dateOf(year: Int, month: Int, day: Int) = "%04d-%02d-%02d".format(java.util.Locale.US, year, month + 1, day)

/** 달을 넘겼을 때 고를 날. 이번 달이면 오늘, 아니면 그달의 마지막 그림, 그림이 없으면 1일. */
internal fun dayToShow(marked: Set<String>, year: Int, month: Int, today: String): String {
    val inMonth = dateOf(year, month, 1).take(7)
    return if (today.startsWith(inMonth)) today else marked.filter { it.startsWith(inMonth) }.maxOrNull() ?: dateOf(year, month, 1)
}

/**
 * 그림 달력. 일기 탭([DiaryCalendarScreen])에서 한 번 더 들어온 화면이다. 날짜 칸마다 그날의 그림이 들어 있는 달력과, 고른 날의 그림 한 장. 세로 화면은 달력 아래, 가로 화면은 달력 오른쪽에 그림이 뜬다.
 * 칸을 누르면 그날을 고르고, 큰 그림을 누르면 하루 보기([DiaryDayScreen])가 열린다.
 */
@Composable
fun DiaryMonthScreen(
    onBack: () -> Unit,
    /** 마지막으로 고른 날. null이면 오늘. */
    day: String? = null,
    onPickDay: (String) -> Unit = {},
    onOpenDay: (String) -> Unit = {},
    onOpenDiary: (String) -> Unit,
    /** 그달의 달력 포스터를 연다(월은 0부터). */
    onOpenPoster: (Int, Int) -> Unit,
    /** 그해의 연력([DiaryYearScreen])을 연다. */
    onOpenYear: (Int) -> Unit = {},
    previewMarkedDates: Set<String>? = null,
    previewPicture: Bitmap? = null,
    /** 계정 동기화가 끝날 때마다 바뀐다. 받아 온 일기가 달력에 바로 보이게 다시 읽는다. */
    syncGeneration: Int = 0,
) {
    val ctx = LocalContext.current
    val repo = if (previewMarkedDates == null) remember(ctx) { DiaryRepository(ctx) } else null
    val today = remember(repo) { repo?.today() ?: "2026-08-17" }
    var picked by remember { mutableStateOf(day ?: today) }
    var shown by remember { mutableIntStateOf(picked.split("-").let { it[0].toInt() * 12 + it[1].toInt() - 1 }) }
    val year = shown / 12
    val month = shown % 12
    fun pick(date: String) { picked = date; onPickDay(date) }

    fun marks(y: Int, m: Int) = repo?.let { datesWithDiary(it, y, m) } ?: previewMarkedDates.orEmpty().filter { it.startsWith(dateOf(y, m, 1).take(7)) }.toSet()
    var marked by remember { mutableStateOf(marks(year, month)) }
    fun moveMonth(delta: Int) {
        shown += delta
        marked = marks(shown / 12, shown % 12)
        pick(dayToShow(marked, shown / 12, shown % 12, today))
    }

    val drawDay = if (canDrawDiary(picked, today)) picked else today
    BackHandler { onBack() }
    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", modifier = Modifier.size(Dimens.Calendar.editIcon)) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Text("%d.%02d".format(java.util.Locale.US, year, month + 1), fontFamily = Cavorting, fontSize = Dimens.Calendar.monthSp,
                    color = MaterialTheme.colorScheme.onBackground, maxLines = 1, softWrap = false,
                    modifier = Modifier.bounceClick { onOpenYear(year) }.padding(vertical = 8.dp).semantics { contentDescription = "${year}년 ${month + 1}월, 누르면 연력 보기" })
            }
            MonthArrow(pointLeft = true) { moveMonth(-1) }
            MonthArrow(pointLeft = false) { moveMonth(1) }
            IconButton(onClick = { onOpenPoster(year, month) }) {
                Icon(Icons.Filled.FileDownload, "이 달을 달력 포스터로 저장", modifier = Modifier.size(Dimens.Calendar.editIcon))
            }
            IconButton(onClick = { onOpenDiary(drawDay) }) {
                Icon(IconDrawLine, if (drawDay == today) "오늘 일기 그리기" else "고른 날 일기 그리기",
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Dimens.Calendar.editIcon))
            }
        }
    }
    val grid: @Composable (Modifier, Dp) -> Unit = { modifier, maxHeight ->
        MonthGrid(repo, year, month, marked, picked, today, syncGeneration, maxHeight, previewPicture, { marked = it }, ::pick, modifier)
    }
    val picture: @Composable (Modifier) -> Unit = { modifier ->
        DayPicture(repo, picked, today, syncGeneration, previewPicture.takeIf { picked in marked }, { onOpenDay(picked) }, { onOpenDiary(picked) }, modifier)
    }

    val page = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        Row(page.padding(horizontal = 28.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(0.52f).fillMaxHeight()) {
                header()
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { grid(Modifier, maxHeight) }
            }
            picture(Modifier.weight(0.48f).fillMaxHeight().padding(vertical = 12.dp))
        }
    } else {
        Column(page.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            header()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val room = maxHeight
                Column(Modifier.fillMaxSize()) {
                    grid(Modifier, room * 0.62f)   // 작은 화면에서도 아래 그림 자리를 남긴다.
                    picture(Modifier.weight(1f).fillMaxWidth().padding(vertical = 18.dp))
                }
            }
        }
    }
}

/** 요일 줄과 날짜 칸. 칸은 세로로 조금 긴 모양이고, [maxHeight]를 넘으면 낮아진다. */
@Composable
private fun MonthGrid(
    repo: DiaryRepository?, year: Int, month: Int, marked: Set<String>, picked: String, today: String, syncGeneration: Int, maxHeight: Dp,
    previewPicture: Bitmap?, onMarked: (Set<String>) -> Unit, onPick: (String) -> Unit, modifier: Modifier,
) {
    val weeks = remember(year, month) { monthCells(year, month).chunked(7).filter { week -> week.any { it > 0 } } }
    // 그림에 종이가 없어서, 어두운 테마에서는 어두운 선이 묻히지 않게 밝은 종이 위에 놓는다.
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheet = if (dark) Modifier.clip(RoundedCornerShape(16.dp)).background(Color(YearPainter.GROUND)).padding(8.dp) else Modifier
    val ink = if (dark) Color(YearPainter.INK) else MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(modifier.fillMaxWidth().then(sheet)) {
        val cellW = (maxWidth - CellGap * 6) / 7
        val cellH = minOf(cellW * 3.7f / 3f, (maxHeight - (if (dark) 16.dp else 0.dp) - WeekdayHeight - CellGap * weeks.size) / weeks.size)
        val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
        LaunchedEffect(repo, year, month, syncGeneration) {
            if (repo == null) return@LaunchedEffect
            withContext(Dispatchers.IO) {
                val dates = datesWithDiary(repo, year, month)
                withContext(Dispatchers.Main) { onMarked(dates) }
                val blank = HashSet<String>()
                // 읽은 것부터 하나씩 보여 준다.
                for (date in dates.sortedDescending()) {
                    ensureActive()
                    val key = repo.stamp(date)
                    val thumb = DayThumbs.get(key) ?: run {
                        val cut = runCatching { repo.loadCutout(date, MONTH_CUTOUT_SIDE) }
                        cut.getOrNull()?.asImageBitmap()?.also { DayThumbs.put(key, it) }.also {
                            // 다 지워진 일기는 그림이 없는 날로 보인다.
                            if (cut.isSuccess && it == null) { blank += date; val left = dates - blank; withContext(Dispatchers.Main) { thumbs.remove(date); onMarked(left) } }
                        }
                    } ?: continue
                    withContext(Dispatchers.Main) { thumbs[date] = thumb }
                }
            }
        }
        val sample = remember(previewPicture) { previewPicture?.asImageBitmap() }
        Column(verticalArrangement = Arrangement.spacedBy(CellGap)) {
            Row(Modifier.fillMaxWidth().height(WeekdayHeight), horizontalArrangement = Arrangement.spacedBy(CellGap), verticalAlignment = Alignment.CenterVertically) {
                WeekHeaders.forEach {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(it, fontFamily = Cavorting, fontSize = 15.sp, maxLines = 1, softWrap = false, color = ink.copy(alpha = 0.6f))
                    }
                }
            }
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth().height(cellH), horizontalArrangement = Arrangement.spacedBy(CellGap)) {
                    week.forEach { d ->
                        if (d == 0) Spacer(Modifier.weight(1f)) else {
                            val date = dateOf(year, month, d)
                            DayCell(d, thumbs[date] ?: sample.takeIf { date in marked }, hasPicture = date in marked, picked = date == picked,
                                today = date == today, future = date > today, ink = ink, modifier = Modifier.weight(1f).fillMaxHeight()) { onPick(date) }
                        }
                    }
                }
            }
        }
    }
}

private val CellGap = 5.dp
private val WeekdayHeight = 24.dp

@Composable
private fun DayCell(
    day: Int, thumb: ImageBitmap?, hasPicture: Boolean, picked: Boolean, today: Boolean, future: Boolean, ink: Color, modifier: Modifier, onClick: () -> Unit,
) {
    val large = LocalConfiguration.current.smallestScreenWidthDp >= 600
    Box(
        modifier
            .semantics { selected = picked; contentDescription = "${day}일" + if (hasPicture) ", 그림 있음" else "" }
            .bounceClick(onClick = onClick)
            .drawBehind {
                if (!picked) return@drawBehind
                val line = 3.dp.toPx()
                drawRoundRect(DaymoryTeal, Offset(-line / 2, -line / 2), Size(size.width + line, size.height + line),
                    CornerRadius(7.5.dp.toPx()), Stroke(line))
            },
        contentAlignment = Alignment.Center,
    ) {
        if (thumb != null) Image(thumb, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(2.dp))
        // 그림이 있는 날은 그림만 보인다.
        if (!hasPicture) Text(
            "$day", fontFamily = Cavorting, fontSize = if (large) 19.sp else 15.sp, lineHeight = if (large) 22.sp else 17.sp,
            color = if (today) DaymoryTeal else ink.copy(alpha = if (future) 0.3f else 0.65f),
        )
    }
}

/** 고른 날의 그림 한 장. 잘리지 않게 통째로 보여 준다. 그림이 없는 날은 빈 종이. */
@Composable
private fun DayPicture(
    repo: DiaryRepository?, date: String, today: String, syncGeneration: Int, preview: Bitmap?, onOpen: () -> Unit, onDraw: () -> Unit, modifier: Modifier,
) {
    // 새 그림을 다 읽을 때까지 앞의 그림을 둔다.
    var shown by remember { mutableStateOf<Pair<String, ImageBitmap?>?>(null) }
    LaunchedEffect(repo, date, syncGeneration, preview) {
        shown = date to if (repo == null) preview?.asImageBitmap()
        else withContext(Dispatchers.IO) { runCatching { repo.loadDisplay(date, 1400) }.getOrNull()?.asImageBitmap() }
    }
    val label = date.split("-").let { "${it[1].toInt()}월 ${it[2].toInt()}일" }
    Crossfade(shown, modifier, animationSpec = tween(180), label = "day picture") { now ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val image = now?.second
            if (image != null) {
                Image(image, "$label 그림 크게 보기", contentScale = ContentScale.Fit,
                    modifier = Modifier.bounceClick(onClick = onOpen).aspectRatio(image.width.toFloat() / image.height).shadow(10.dp))
            } else if (now != null) {
                val canDraw = canDrawDiary(now.first, today)
                Box(
                    Modifier.let { if (canDraw) it.bounceClick(onClick = onDraw) else it }
                        .aspectRatio(0.707f).shadow(4.dp).background(MaterialTheme.colorScheme.surface).padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canDraw) Icon(IconDrawLine, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Text(
                            if (!canDraw) "그림이 없어요" else if (now.first == today) "오늘 일기 그리기" else "이 날 일기 그리기",
                            fontSize = 13.sp, color = if (canDraw) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
