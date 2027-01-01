package com.g1.sketchbook.ui.main

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.ui.theme.BodoniMTBlack
import com.g1.sketchbook.ui.theme.Cavorting
import com.g1.sketchbook.ui.theme.DaymoryTeal
import com.g1.sketchbook.ui.theme.Dimens

internal val NavIcons = listOf(
    Icons.Filled.Home,
    Icons.Filled.Book,
    Icons.Filled.Share,
    Icons.Filled.CalendarMonth,
    Icons.Filled.Settings,
)
internal val NavDescs = listOf("홈", "스케치북", "공유", "일기", "설정")

@Composable
internal fun MainTabLayout(
    tab: Int,
    onTab: (Int) -> Unit,
    content: @Composable () -> Unit,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // 탭을 바꾸면 고른 메뉴가 있는 쪽에서 내용이 살짝 밀려 들어온다(앱을 처음 열 때는 안 움직인다). 메뉴가 늘어선 방향을 따른다.
    val previous = remember { intArrayOf(tab) }
    val from = remember(tab) { (tab - previous[0]).coerceIn(-1, 1).also { previous[0] = tab } }
    val enter = remember(tab) { Animatable(if (from == 0) 1f else 0f) }
    LaunchedEffect(enter) { enter.animateTo(1f, tween(300)) }
    val slideIn = Modifier.graphicsLayer {
        val away = 46.dp.toPx() * from * (1f - enter.value)
        if (landscape) translationY = away else translationX = away
        alpha = enter.value
    }
    if (landscape) {
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            LiquidNavBar(tab, onTab, vertical = true)
            // 홈 책장은 화면보다 넓게 깔린다. 여기서 자르지 않으면 안 보이는 부분이 왼쪽 메뉴를 덮어 메뉴가 눌리지 않는다.
            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                Box(Modifier.fillMaxSize().systemBarsPadding().padding(end = 4.dp).then(slideIn)) { content() }
            }
        }
    } else {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = { LiquidNavBar(tab, onTab) },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize().then(slideIn)) { content() }
        }
    }
}

@Composable
fun MainTabPage(
    title: String,
    modifier: Modifier = Modifier,
    contentSidePadding: Dp = Dimens.Screen.sideMargin,
    contentFillsRemaining: Boolean = true,
    /** 가로 화면에서 본문이 이보다 넓어지지 않고 가운데에 놓인다. */
    landscapeMaxWidth: Dp = Dp.Unspecified,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE) {
        MainTabPageBody(title, modifier, contentSidePadding, contentFillsRemaining, actions, content)
        return
    }
    // 가로 화면은 높이가 모자라므로 제목과 버튼을 한 줄에 둔다.
    val side = Dimens.Landscape.sideMargin
    Column(Modifier.fillMaxSize().then(modifier).padding(top = Dimens.Landscape.topMargin, bottom = Dimens.Landscape.bottomMargin)) {
        Row(Modifier.fillMaxWidth().height(Dimens.Landscape.titleHeight).padding(horizontal = side), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontFamily = Cavorting, fontSize = Dimens.Landscape.titleSp, color = DaymoryTeal, maxLines = 1, modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
        }
        Box(
            Modifier.fillMaxWidth().let { if (contentFillsRemaining) it.weight(1f) else it }.padding(horizontal = minOf(contentSidePadding, side)),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = landscapeMaxWidth).fillMaxWidth().let { if (contentFillsRemaining) it.fillMaxHeight() else it }, content = content)
        }
    }
}

@Composable
private fun MainTabPageBody(
    title: String,
    modifier: Modifier = Modifier,
    contentSidePadding: Dp = Dimens.Screen.sideMargin,
    contentFillsRemaining: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // 공통 위치 조절: 헤더·제목·본문 여백은 Dimens.Screen 값에서 바꾼다.
    Column(
        Modifier.fillMaxSize().then(modifier)
            .padding(top = Dimens.Screen.topMargin, bottom = Dimens.Screen.bottomMargin),
    ) {
        Column(Modifier.padding(horizontal = Dimens.Screen.sideMargin)) {
            // 시안의 25dp 브랜드 영역을 고정해 오른쪽 버튼 유무가 타이틀을 밀지 않게 한다.
            MainTabHeader(Modifier.height(Dimens.Screen.headerHeight))
            Spacer(Modifier.height(Dimens.Screen.titleGap))
            Box(
                Modifier.fillMaxWidth().height(Dimens.Screen.titleAreaHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title,
                    fontFamily = Cavorting,
                    fontSize = Dimens.Screen.titleSp,
                    color = DaymoryTeal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 화면별 액션은 모두 타이틀 아래 60dp 영역의 오른쪽 아래에 놓는다.
            Box(Modifier.fillMaxWidth().height(Dimens.Screen.actionAreaHeight)) {
                // 각 화면의 IconButton은 손대지 않고, 여기서 터치 영역 기본값(48dp)만
                // Dimens.Screen.actionButtonSize로 한 번에 덮어써서 버튼 크기를 통일한다.
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dimens.Screen.actionButtonSize) {
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        content = actions,
                    )
                }
            }
        }
        val bodyModifier = Modifier.fillMaxWidth().padding(horizontal = contentSidePadding)
        if (contentFillsRemaining) {
            Column(bodyModifier.weight(1f), content = content)
        } else {
            Column(bodyModifier, content = content)
        }
    }
}

@Composable
private fun MainTabHeader(
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth()) {
        Text(
            "Daymory",
            fontFamily = BodoniMTBlack,
            fontSize = 20.sp,
            color = Color.Black,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
