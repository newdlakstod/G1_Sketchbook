package com.g1.sketchbook.diary.export

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val OutRatio = FrameSpec.WIDTH / FrameSpec.OUT_HEIGHT

/** 액자 고르기 화면. [bitmap]은 화면에 쓰는 일기 그림이고, 저장할 때는 [loadFull]로 원래 크기를 다시 읽는다. */
@Composable
internal fun FrameScreen(date: String, bitmap: Bitmap, loadFull: () -> Bitmap?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val typeface = remember(ctx) { handwriting(ctx) }
    var style by remember { mutableStateOf(FrameStyle.ANTIQUE) }
    var showDate by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    val thumbs = remember { mutableStateMapOf<FrameStyle, ImageBitmap>() }
    val exporter = rememberExporter(onClose)

    LaunchedEffect(style, showDate) {
        withContext(Dispatchers.IO) {
            runCatching {
                renderFrame(loadFrameImage(ctx, style, 2), style, bitmap, date.takeIf { showDate }, typeface).asImageBitmap()
            }.getOrNull()
        }?.let { preview = it }
    }
    LaunchedEffect(Unit) {
        for (s in FrameStyle.entries) {
            withContext(Dispatchers.IO) {
                runCatching { renderFrame(loadFrameImage(ctx, s, 8), s, bitmap, null, typeface).asImageBitmap() }.getOrNull()
            }?.let { thumbs[s] = it }
        }
    }

    ExportScaffold("액자", exporter.saving, canSave = true, onBack = onClose, onSave = {
        val picked = style
        val shownDate = date.takeIf { showDate }
        exporter.save("daymory_${date}_frame", date) {
            renderFrame(loadFrameImage(ctx, picked, 1), picked, loadFull() ?: bitmap, shownDate, typeface)
        }
    }) {
        ExportBody(
            preview = {
                Box(Modifier.aspectRatio(OutRatio).shadow(4.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))) {
                    preview?.let { Image(it, "저장될 모습", Modifier.matchParentSize()) }
                }
            },
            controls = {
                SwitchPill("날짜 넣기", showDate) { showDate = it }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FrameStyle.entries.forEach { s -> StyleTile(s, thumbs[s], s == style) { style = s } }
                }
            },
        )
    }
}

@Composable
private fun StyleTile(style: FrameStyle, thumb: ImageBitmap?, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    Column(
        Modifier.width(68.dp).clip(shape).selectable(selected, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.border(2.5.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                .padding(5.dp).clip(RoundedCornerShape(7.dp)).aspectRatio(OutRatio),
        ) { thumb?.let { Image(it, null, Modifier.matchParentSize()) } }
        Text(
            style.label, fontSize = 12.sp, maxLines = 1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
