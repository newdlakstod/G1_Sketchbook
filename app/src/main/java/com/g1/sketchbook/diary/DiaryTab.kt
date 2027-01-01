package com.g1.sketchbook.diary

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.theme.Cavorting
import com.g1.sketchbook.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 일기 탭의 첫 화면: 연월, 이전/다음 달, 숫자만 있는 시원한 달력. 날짜나 달력 버튼을 누르면 그림 달력([DiaryMonthScreen])이 열린다. */
@Composable
fun DiaryCalendarScreen(
    onOpenDiary: (String) -> Unit,
    /** 그림 달력을 이 날이 골라진 채로 연다. */
    onOpenMonth: (String) -> Unit,
    /** 그림 달력에서 마지막으로 고른 날. 돌아오면 그달을 보여 준다. */
    pickedDay: String? = null,
    previewMarkedDates: Set<String>? = null,
    /** 계정 동기화가 끝날 때마다 바뀐다. 받아 온 일기가 달력에 바로 보이게 다시 읽는다. */
    syncGeneration: Int = 0,
) {
    val ctx = LocalContext.current
    val repo = if (previewMarkedDates == null) remember(ctx) { DiaryRepository(ctx) } else null
    val today = remember(repo) { repo?.today() ?: "2026-08-17" }
    val start = remember { (pickedDay ?: today).split("-").map { it.toInt() } }
    var year by remember { mutableIntStateOf(start[0]) }
    var month by remember { mutableIntStateOf(start[1] - 1) } // 0-based
    var marked by remember(previewMarkedDates) { mutableStateOf(previewMarkedDates ?: emptySet()) }
    LaunchedEffect(year, month, repo, syncGeneration) {
        if (repo != null) marked = withContext(Dispatchers.IO) { datesWithDiary(repo, year, month) }
    }

    com.g1.sketchbook.ui.main.MainTabPage(
        title = "A piece of today",
        actions = {
            IconButton(onClick = { onOpenMonth(dayToShow(marked, year, month, today)) }) {
                Icon(Icons.Filled.CalendarMonth, "그림으로 한 달 보기", modifier = Modifier.size(Dimens.Calendar.editIcon))
            }
            IconButton(onClick = { onOpenDiary(today) }) {
                Icon(
                    com.g1.sketchbook.brush.IconDrawLine, "오늘 일기 그리기",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(Dimens.Calendar.editIcon),
                )
            }
        },
    ) {
        Box(Modifier.fillMaxWidth()) {
            Text(
                "$year.${(month + 1).toString().padStart(2, '0')}", fontFamily = Cavorting, fontSize = Dimens.Calendar.yearMonthSp,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.align(Alignment.Center),
            )
            // 화살표 크기(너비/높이)는 Dimens.Calendar.arrowIconW/arrowIconH에서 조절.
            // 화살표 획(선) 두께는 크기와 별개로 ChevronArrow 함수 안의 `w * 0.5f`에서 조절.
            Box(Modifier.align(Alignment.CenterStart).size(48.dp)
                .bounceClick { if (month == 0) { month = 11; year-- } else month-- }, contentAlignment = Alignment.Center) {
                ChevronArrow(pointLeft = true, modifier = Modifier.width(Dimens.Calendar.arrowIconW).height(Dimens.Calendar.arrowIconH))
            }
            Box(Modifier.align(Alignment.CenterEnd).size(48.dp)
                .bounceClick { if (month == 11) { month = 0; year++ } else month++ }, contentAlignment = Alignment.Center) {
                ChevronArrow(pointLeft = false, modifier = Modifier.width(Dimens.Calendar.arrowIconW).height(Dimens.Calendar.arrowIconH))
            }
        }
        Text(
            "이번 달 ${marked.size}일 기록", fontFamily = Cavorting, fontSize = Dimens.Calendar.summarySp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
        Spacer(Modifier.height(Dimens.Calendar.titleGap))
        AiryCalendar(year, month, marked, today, onDay = onOpenMonth, Modifier.weight(1f).fillMaxWidth())
    }
}

internal val TodayPink = Color(0xFFE3B7B7)
private val DiaryDot = Color(0xFF8FA07E)
private val DiaryDotToday = Color(0xFF4A6741) // 오늘 + 그림 있음 — 오늘 표시(분홍)를 대신하는 짙은 초록

/** Airy borderless month: today wears a pink disc, days with a diary get a dot below the number. */
@Composable
private fun AiryCalendar(year: Int, month: Int, marked: Set<String>, today: String, onDay: (String) -> Unit,
                         modifier: Modifier = Modifier) {
    val cells = remember(year, month) { monthCells(year, month) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            WeekHeaders.forEach { wd ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(wd, fontFamily = Cavorting, fontSize = Dimens.Calendar.weekdaySp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                week.forEach { day ->
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (day > 0) {
                            val date = "%04d-%02d-%02d".format(year, month + 1, day)
                            val isToday = date == today
                            val hasDiary = date in marked
                            // 화면이 작으면 숫자 아래 따로 그리던 작은 초록 점이 잘려서 안 보이는
                            // 문제가 있었다(2026-08-26) — 대신 "오늘" 표시와 같은 자리·같은 크기의
                            // 원 하나로 통일: 그림 있음=초록, 오늘=분홍, 오늘+그림 있음=짙은 초록.
                            val circleColor = when {
                                isToday && hasDiary -> DiaryDotToday
                                isToday -> TodayPink
                                hasDiary -> DiaryDot
                                else -> null
                            }
                            // 숫자뿐 아니라 칸 전체가 눌린다 — 휴대폰에서도 손가락으로 고르기 쉽게.
                            Box(Modifier.fillMaxSize().bounceClick { onDay(date) }, contentAlignment = Alignment.Center) {
                                circleColor?.let { Box(Modifier.size(Dimens.Calendar.todayDisc).shadow(4.dp, CircleShape).background(it)) }
                                Text("$day", fontFamily = Cavorting, fontSize = Dimens.Calendar.daySp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}
