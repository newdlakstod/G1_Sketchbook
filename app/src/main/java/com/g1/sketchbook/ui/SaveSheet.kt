package com.g1.sketchbook.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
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
 *  null이면 카드에 아이콘을 보여 준다. */
class SaveOption(
    val label: String, val icon: ImageVector,
    val preview: suspend () -> Bitmap? = { null },
    val onClick: () -> Unit,
)

/** 저장 버튼을 누르면 아래에서 올라오는 창 — 일기와 스케치북이 같이 쓴다. 바깥을 누르거나 아래로 밀면 닫힌다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSheet(options: List<SaveOption>, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) { SaveOptions(options) }
}

/** 저장 창 내용 — 결과를 옆으로 넘겨 크게 보고, 아래 아이콘으로 바로 옮겨 갈 수도 있다. "저장"을 눌러야 저장된다.
 *  Preview에서도 그대로 쓴다. */
@Composable
internal fun SaveOptions(options: List<SaveOption>) {
    val colors = MaterialTheme.colorScheme
    val pager = rememberPagerState { options.size }
    val scope = rememberCoroutineScope()
    val images = remember { mutableStateMapOf<Int, ImageBitmap>() }
    LaunchedEffect(Unit) {
        options.forEachIndexed { i, option ->
            // 미리보기를 못 만들어도 저장은 할 수 있어야 하니 그 카드만 아이콘으로 둔다.
            try {
                option.preview()?.let { images[i] = it.asImageBitmap() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
    // 가로 화면처럼 낮은 화면에서도 저장 버튼까지 보이도록 카드 높이를 줄인다.
    val cardHeight = (LocalConfiguration.current.screenHeightDp - 250).coerceIn(100, 260).dp
    val cardWidth = cardHeight * 0.75f
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(cardWidth),
                contentPadding = PaddingValues(horizontal = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)),
                beyondViewportPageCount = 1,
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
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            options.forEachIndexed { i, option ->
                val on = i == pager.currentPage
                Box(
                    Modifier.weight(1f).bounceClick { scope.launch { pager.animateScrollToPage(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(if (on) colors.onBackground else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(option.icon, option.label, tint = if (on) colors.background else colors.onBackground, modifier = Modifier.size(32.dp))
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(48.dp).clip(RoundedCornerShape(24.dp))
                .background(colors.primary).bounceClick { options[pager.currentPage].onClick() },
            contentAlignment = Alignment.Center,
        ) { Text("저장", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.onPrimary) }
    }
}

@Composable
private fun SaveCard(image: ImageBitmap?, icon: ImageVector, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val ratio = if (image == null) 0.75f else image.width.toFloat() / image.height
    Box(modifier.aspectRatio(ratio).shadow(6.dp, shape).background(Color.White), contentAlignment = Alignment.Center) {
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
