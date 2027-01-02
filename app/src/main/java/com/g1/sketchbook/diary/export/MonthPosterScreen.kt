package com.g1.sketchbook.diary.export

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.diary.MonthArrow
import com.g1.sketchbook.diary.YearPainter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** 달력 포스터 미리보기 화면. 큰 달력에서 보던 달로 시작하고, 여기서 달을 바꿔도 큰 달력은 그대로다. */
@Composable
internal fun MonthPosterScreen(year: Int, month: Int, today: String, loadDay: (String) -> Bitmap?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val typeface = remember(ctx) { handwriting(ctx) }
    var shown by remember { mutableIntStateOf(year * 12 + month) }
    val shownYear = shown / 12
    val shownMonth = shown % 12
    var poster by remember(shown) { mutableStateOf<MonthPoster?>(null) }
    var failed by remember(shown) { mutableStateOf(false) }
    val exporter = rememberExporter(onClose)

    // 만드는 데 드는 시간은 대부분 그림 읽기라서, 원래 크기로 한 번만 만들어 미리보기와 저장에 같이 쓴다.
    LaunchedEffect(shown) {
        val made = withContext(Dispatchers.IO) {
            try {
                renderMonthPoster(typeface, shownYear, shownMonth, today, loadDay) { ensureActive() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {   // 메모리 부족 포함
                android.util.Log.e("MonthPosterScreen", "poster failed", e)
                null
            }
        }
        poster = made
        failed = made == null
    }

    ExportScaffold("달력 포스터", exporter.saving, canSave = (poster?.days ?: 0) > 0, onBack = onClose, onSave = {
        poster?.let { p -> exporter.save("daymory_%04d-%02d_poster".format(java.util.Locale.US, shownYear, shownMonth + 1)) { p.bitmap } }
    }) {
        ExportBody(
            preview = {
                Box(
                    Modifier.aspectRatio(PosterSpec.WIDTH / PosterSpec.HEIGHT).shadow(4.dp).background(Color(YearPainter.GROUND)),
                    contentAlignment = Alignment.Center,
                ) {
                    val p = poster
                    when {
                        p != null -> {
                            Image(p.bitmap.asImageBitmap(), "저장될 모습", Modifier.matchParentSize())
                            if (p.days == 0) Notice("이 달에는 일기가 없어요")
                        }
                        failed -> Notice("달력을 만들지 못했어요")
                        else -> CircularProgressIndicator()
                    }
                }
            },
            controls = {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MonthArrow(pointLeft = true) { if (!exporter.saving) shown-- }
                        Text(
                            "${shownYear}년 ${shownMonth + 1}월", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 110.dp),
                        )
                        MonthArrow(pointLeft = false) { if (!exporter.saving) shown++ }
                    }
                }
            },
        )
    }
}

/** 포스터는 늘 밝은 바탕이라 글자색도 고정한다. */
@Composable
private fun Notice(text: String) {
    Text(text, fontSize = 14.sp, color = Color(0xFF5C6370),
        modifier = Modifier.background(Color.White, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp))
}
