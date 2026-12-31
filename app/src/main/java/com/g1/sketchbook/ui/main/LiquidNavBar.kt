package com.g1.sketchbook.ui.main

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.g1.sketchbook.ui.bounceClick
import kotlin.math.abs

private val BarHeight = 54.dp
private val BeadRadius = 24.dp
/** 막대 끝에서 첫 메뉴와 마지막 메뉴 가운데까지의 거리. */
private val EdgeToCenter = 50.dp
private val ItemWidth = 60.dp

/** 세로 화면 하단 메뉴 — 고른 메뉴로 동그라미가 미끄러지고, 막대 윗변이 그 자리를 따라 파인다. */
@Composable
internal fun LiquidNavBar(tab: Int, onTab: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // 동그라미 위치(메뉴 번호 단위). 그리기 단계에서만 읽어서 움직이는 동안 화면을 다시 구성하지 않는다.
    val pos = remember { Animatable(tab.toFloat()) }
    LaunchedEffect(tab) { pos.animateTo(tab.toFloat(), spring(dampingRatio = 0.62f, stiffness = 260f)) }
    val path = remember { Path() }
    val barPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 9.dp).height(BarHeight)
            .drawBehind {
                val edge = EdgeToCenter.toPx()
                val step = (size.width - 2 * edge) / (NavIcons.size - 1)
                val x = (edge + pos.value * step).coerceIn(edge, size.width - edge)
                barPaint.color = colors.surface.toArgb()
                barPaint.setShadowLayer(12.dp.toPx(), 0f, 4.dp.toPx(), 0x26000000)
                path.notchedBar(size, x, 1.dp.toPx())
                drawIntoCanvas { it.nativeCanvas.drawPath(path.asAndroidPath(), barPaint) }
                // 빠르게 움직일수록 옆으로 늘어난다.
                val stretch = (abs(pos.velocity) * 0.018f).coerceAtMost(0.22f)
                val r = BeadRadius.toPx()
                drawOval(colors.primary, Offset(x - r * (1 + stretch), -r * (1 - stretch)), Size(2 * r * (1 + stretch), 2 * r * (1 - stretch)))
            }
            .padding(horizontal = EdgeToCenter - ItemWidth / 2),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        NavIcons.forEachIndexed { index, icon ->
            val lit by remember(index) { derivedStateOf { abs(pos.value - index) < 0.5f } }
            Box(
                Modifier.size(ItemWidth, BarHeight).bounceClick { onTab(index) }
                    .semantics { selected = index == tab; role = Role.Tab },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon, NavDescs[index], tint = if (lit) colors.onPrimary else colors.onSurface,
                    modifier = Modifier.size(24.dp).graphicsLayer {
                        // 동그라미가 가까이 오면 그 안으로 떠오른다.
                        translationY = -(BarHeight / 2).toPx() * (1f - abs(pos.value - index) / 0.65f).coerceIn(0f, 1f)
                    },
                )
            }
        }
    }
}

/** 둥근 막대의 윗변을 [x] 자리에서 동그라미가 들어갈 만큼 판 모양. [u]는 1dp의 픽셀 크기. */
private fun Path.notchedBar(size: Size, x: Float, u: Float) {
    val h = size.height
    val w = size.width
    val left = x - 44 * u
    val right = x + 44 * u
    val corner = 24 * u
    // 양 끝 메뉴에서는 파인 자리가 모서리에 닿으므로 그쪽 모서리만 작게 한다.
    val leftCorner = left.coerceIn(4 * u, corner)
    val rightCorner = (w - right).coerceIn(4 * u, corner)
    reset()
    moveTo(leftCorner, 0f)
    lineTo(left, 0f)
    cubicTo(x - 28 * u, 0f, x - 31 * u, 31 * u, x, 31 * u)
    cubicTo(x + 31 * u, 31 * u, x + 28 * u, 0f, right, 0f)
    lineTo(w - rightCorner, 0f)
    quadraticTo(w, 0f, w, rightCorner)
    lineTo(w, h - corner)
    quadraticTo(w, h, w - corner, h)
    lineTo(corner, h)
    quadraticTo(0f, h, 0f, h - corner)
    lineTo(0f, leftCorner)
    quadraticTo(0f, 0f, leftCorner, 0f)
    close()
}
