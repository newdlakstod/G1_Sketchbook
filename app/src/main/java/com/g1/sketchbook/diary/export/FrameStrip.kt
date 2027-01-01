package com.g1.sketchbook.diary.export

import android.graphics.Bitmap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val OutRatio = FrameSpec.WIDTH / FrameSpec.OUT_HEIGHT

/** 저장 창에서 액자를 고르는 한 줄 — 그날 일기를 넣은 작은 그림 여섯 개. 고른 것만 크게 보인다. */
@Composable
internal fun FrameStrip(bitmap: Bitmap, selected: FrameStyle, onPick: (FrameStyle) -> Unit) {
    val ctx = LocalContext.current
    val thumbs = remember(bitmap) { mutableStateMapOf<FrameStyle, ImageBitmap>() }
    LaunchedEffect(bitmap) {
        val typeface = handwriting(ctx)
        for (s in FrameStyle.entries) {
            withContext(Dispatchers.IO) {
                runCatching { renderFrame(loadFrameImage(ctx, s, 8), s, bitmap, null, typeface).asImageBitmap() }.getOrNull()
            }?.let { thumbs[s] = it }
        }
    }
    Row(Modifier.padding(horizontal = 12.dp).widthIn(max = 400.dp).fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        FrameStyle.entries.forEach { s ->
            val on = s == selected
            val width by animateDpAsState(if (on) 50.dp else 36.dp, label = "frameThumb")
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .selectable(on, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onPick(s) }
                    .semantics { contentDescription = s.label },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.width(width).border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                        .padding(if (on) 4.dp else 0.dp).clip(RoundedCornerShape(6.dp)).aspectRatio(OutRatio),
                ) { thumbs[s]?.let { Image(it, null, Modifier.matchParentSize()) } }
            }
        }
    }
}
