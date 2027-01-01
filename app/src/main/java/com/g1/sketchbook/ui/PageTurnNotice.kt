package com.g1.sketchbook.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 세 손가락으로 페이지를 넘길 때마다([turns]가 늘 때마다) 아래쪽에 "3 / 20"을 잠깐 보여 준다.
 *  첫 쪽이나 끝 쪽이라 더 못 넘길 때도 보여서, 동작을 알아들었다는 것을 알 수 있다. 터치는 막지 않는다. */
@Composable
internal fun PageTurnNotice(turns: Int, page: Int, pageCount: Int) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(turns) {
        if (turns == 0) return@LaunchedEffect
        visible = true
        delay(1000)
        visible = false
    }
    Box(Modifier.fillMaxSize().padding(bottom = 28.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Text("${page + 1} / $pageCount", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(Color(0xB3202830), CircleShape).padding(horizontal = 18.dp, vertical = 8.dp))
        }
    }
}
