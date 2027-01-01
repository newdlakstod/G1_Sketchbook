package com.g1.sketchbook.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 저장 창에서 고를 수 있는 한 가지. [label]은 화면에 안 보이고 화면 읽기 기능(TalkBack)만 읽는다.
 *  [preview]는 큰 카드에 보여 줄 작은 결과 그림을 만든다(메인 스레드에서 불리니 무거운 일은 옮겨서 할 것).
 *  null이면 카드에 아이콘을 보여 준다. [onClick]은 "저장"을 눌렀을 때 — 다른 화면을 열지 말고 바로 저장한다. */
class SaveOption(
    val label: String, val icon: ImageVector,
    val preview: suspend () -> Bitmap? = { null },
    val onClick: () -> Unit,
    /** 미리보기에 영향을 주는 선택(액자 모양, 날짜). 바뀌면 [preview]를 다시 만든다. */
    val key: Any? = Unit,
    /** 카드 오른쪽 아래에 겹쳐 놓는 작은 버튼. */
    val corner: (@Composable () -> Unit)? = null,
    /** 카드 아래 한 줄 — 액자 고르기, 꾸미기 버튼. */
    val controls: (@Composable () -> Unit)? = null,
)

/** 저장 버튼을 누르면 아래에서 올라오는 창 — 일기와 스케치북이 같이 쓴다. 바깥을 누르거나 아래로 밀면 닫힌다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSheet(options: List<SaveOption>, onDismiss: () -> Unit, saving: Boolean = false) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) { SaveOptions(options, saving) }
}

/** 저장 창 내용 — 결과를 크게 보면서 아래 아이콘으로 종류를, 그 위 한 줄에서 모양을 고르고 바로 저장한다.
 *  Preview에서도 그대로 쓴다. */
@Composable
internal fun SaveOptions(options: List<SaveOption>, saving: Boolean = false) {
    val pager = rememberPagerState { options.size }
    val scope = rememberCoroutineScope()
    val images = remember { mutableStateMapOf<Int, ImageBitmap>() }
    options.forEachIndexed { i, option ->
        LaunchedEffect(i, option.key) {
            // 미리보기를 못 만들어도 저장은 할 수 있어야 하니 그 카드만 아이콘으로 둔다. 다시 만드는 동안에는 앞 그림을 둔다.
            try {
                option.preview()?.let { images[i] = it.asImageBitmap() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val hasControls = options.any { it.controls != null }
    val low = screenHeight < 480   // 가로로 든 휴대폰: 그림 옆에 조작 버튼을 둔다
    val cardHeight = (screenHeight - if (low) 120 else if (hasControls) 360 else 284).coerceIn(140, 360).dp
    val cardWidth = cardHeight * 0.75f

    val cards: @Composable (Modifier) -> Unit = { modifier ->
        BoxWithConstraints(modifier) {
            HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(cardWidth),
                contentPadding = PaddingValues(horizontal = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)),
                beyondViewportPageCount = 1, userScrollEnabled = !saving,
            ) { page ->
                Box(
                    Modifier.size(cardWidth, cardHeight).graphicsLayer {
                        val away = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f)
                        scaleX = 1f - 0.2f * away
                        scaleY = scaleX
                    }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SaveCard(images[page], options[page].icon, Modifier.bounceClick { scope.launch { pager.animateScrollToPage(page) } })
                    if (page == pager.currentPage) options[page].corner?.let { corner ->
                        Box(Modifier.align(Alignment.BottomEnd).padding(10.dp)) { corner() }
                    }
                }
            }
        }
    }
    val choices: @Composable () -> Unit = {
        // 종류마다 높이가 달라지면 창이 들썩이므로 자리는 늘 같게 둔다.
        if (hasControls) Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
            options[pager.currentPage].controls?.invoke()
        }
        SaveKinds(options, pager.currentPage, { pager.currentPage + pager.currentPageOffsetFraction }) { i ->
            if (!saving) scope.launch { pager.animateScrollToPage(i) }
        }
        SaveButton(saving) { options[pager.currentPage].onClick() }
    }
    if (low) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        cards(Modifier.weight(1f).clipToBounds())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) { choices() }
    } else Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        cards(Modifier.fillMaxWidth())
        choices()
    }
}

/** 저장 종류 아이콘 한 줄. 고른 자리를 표시하는 진한 동그라미가 카드를 넘기는 만큼 따라 미끄러진다([position]). */
@Composable
private fun SaveKinds(options: List<SaveOption>, selected: Int, position: () -> Float, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.onBackground
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).drawBehind {
            val cell = size.width / options.size
            drawCircle(dark, radius = 24.dp.toPx(), center = Offset(cell * (position() + 0.5f), size.height / 2))
        },
    ) {
        options.forEachIndexed { i, option ->
            val tint by animateColorAsState(if (i == selected) colors.background else dark, label = "saveKind")
            Box(
                Modifier.weight(1f).height(52.dp).semantics { this.selected = i == selected }.bounceClick { onPick(i) },
                contentAlignment = Alignment.Center,
            ) { Icon(option.icon, option.label, tint = tint, modifier = Modifier.size(28.dp)) }
        }
    }
}

@Composable
private fun SaveButton(saving: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(48.dp).clip(RoundedCornerShape(24.dp))
            .background(colors.primary).bounceClick(enabled = !saving, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (saving) CircularProgressIndicator(Modifier.size(20.dp), color = colors.onPrimary, strokeWidth = 2.dp)
        else Text("저장", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.onPrimary)
    }
}

/** 저장 창 안의 작은 알약 버튼. [checked]가 있으면 켜고 끄는 버튼으로, 켜져 있을 때 체크 표시가 붙는다. */
@Composable
internal fun SaveChip(label: String, checked: Boolean? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = colors.surface, contentColor = colors.onSurface, shadowElevation = 2.dp) {
        Row(
            Modifier.then(
                if (checked != null) Modifier.toggleable(checked, role = Role.Checkbox) { onClick() }
                else Modifier.clickable(role = Role.Button, onClick = onClick),
            ).height(36.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            (if (checked == true) Icons.Filled.Check else icon)?.let { Icon(it, null, Modifier.size(16.dp)) }
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = if (checked == false) colors.onSurfaceVariant else colors.onSurface)
        }
    }
}

@Composable
private fun SaveCard(image: ImageBitmap?, icon: ImageVector, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val ratio = if (image == null) 0.75f else image.width.toFloat() / image.height
    Box(modifier.aspectRatio(ratio).shadow(6.dp, shape).clip(shape).background(Color.White), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        else Icon(icon, null, tint = Color(0xFFB9BDC4), modifier = Modifier.size(56.dp))
    }
}

/** 미리보기 카드 크기에 맞게 줄인 복사본. */
fun previewSized(bmp: Bitmap, maxSide: Int = 800): Bitmap {
    val scale = maxSide.toFloat() / max(bmp.width, bmp.height)
    if (scale >= 1f) return bmp
    return Bitmap.createScaledBitmap(bmp, (bmp.width * scale).roundToInt().coerceAtLeast(1), (bmp.height * scale).roundToInt().coerceAtLeast(1), true)
}

/** 투명한 그림을 바둑판무늬 위에 얹은 미리보기(저장되는 파일에는 무늬가 없다). */
fun onCheckerboard(content: Bitmap): Bitmap {
    val small = previewSized(content)
    val out = Bitmap.createBitmap(small.width, small.height, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(android.graphics.Color.WHITE)
    val paint = Paint().apply { color = 0xFFDDE0E4.toInt() }
    val cell = max(small.width, small.height) / 16f
    for (row in 0..(small.height / cell).toInt()) for (col in 0..(small.width / cell).toInt()) {
        if ((row + col) % 2 == 1) c.drawRect(col * cell, row * cell, (col + 1) * cell, (row + 1) * cell, paint)
    }
    c.drawBitmap(small, 0f, 0f, null)
    return out
}
