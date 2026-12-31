package com.g1.sketchbook.ui

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** 저장이 끝나면 저장한 이미지가 틀이나 날짜 없이 그대로 화면 위에서 천천히 출력된다. 다 나오면 가운데로
 *  떨어져 약간 비스듬히 놓였다가 날아가고, 그다음 저장 문구가 뜬다.
 *  화면이 바뀌어도 이어지도록 앱 가장 바깥에 [SavedPhotoOverlay]를 둔다. */
class SavedPhotos {
    internal class Photo(val image: ImageBitmap, val opaque: Boolean, val message: String)

    internal var current by mutableStateOf<Photo?>(null)

    internal fun show(image: Bitmap, message: String) {
        current = Photo(image.asImageBitmap(), hasSolidCorners(image), message)
    }
}

/** 배경이 투명한 그림에는 네모난 그림자를 넣지 않으려고 본다. */
private fun hasSolidCorners(bmp: Bitmap): Boolean {
    val x = bmp.width - 1
    val y = bmp.height - 1
    return listOf(0 to 0, x to 0, 0 to y, x to y).all { (px, py) -> bmp.getPixel(px, py) ushr 24 == 255 }
}

/** 없으면(미리보기 등) 문구만 띄운다. */
val LocalSavedPhotos = staticCompositionLocalOf<SavedPhotos?> { null }

/** 저장한 그림을 사진에 쓸 크기로 줄인 복사본 — 원본은 바로 버려도 된다. */
fun savedPhotoImage(bmp: Bitmap): Bitmap? = runCatching {
    val small = previewSized(bmp, 640)
    if (small === bmp) bmp.copy(Bitmap.Config.ARGB_8888, false) else small
}.getOrNull()

/** 저장 결과를 알린다. 성공하면 저장한 이미지가 나오고, 실패하면 바로 문구를 띄운다. */
fun announceSave(ctx: Context, photos: SavedPhotos?, result: GallerySave, image: Bitmap?) {
    if (result.ok && photos != null && image != null) photos.show(image, result.message)
    else Toast.makeText(ctx, result.message, Toast.LENGTH_SHORT).show()
}

@Composable
fun SavedPhotoOverlay(photos: SavedPhotos) {
    val photo = photos.current ?: return
    key(photo) { FlyingPhoto(photo) { if (photos.current === photo) photos.current = null } }
}

private const val PrintMillis = 1400
private const val RestTilt = -5f

@Composable
private fun FlyingPhoto(photo: SavedPhotos.Photo, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val print = remember { Animatable(0f) }     // 0 = 화면 위에 숨음, 1 = 위쪽 끝에서 다 출력됨
    val settle = remember { Animatable(0f) }    // 1 = 가운데로 떨어져 비스듬히 놓임
    val hold = remember { Animatable(0f) }      // 놓인 뒤 잠깐 보여 주는 시간
    val fly = remember { Animatable(0f) }       // 1 = 갤러리로 들어감
    // 사진을 누르면 기다리지 않고 바로 날려 보낸다.
    var skipped by remember { mutableStateOf(false) }
    LaunchedEffect(skipped) {
        if (!skipped) {
            print.animateTo(1f, tween(PrintMillis, easing = LinearEasing))
            settle.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 160f))
            hold.animateTo(1f, tween(450))
        }
        fly.animateTo(1f, tween(340, easing = FastOutLinearInEasing))
        Toast.makeText(ctx, photo.message, Toast.LENGTH_SHORT).show()
        onDone()
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val screenW = maxWidth
        val screenH = maxHeight
        // 그림 비율 그대로 담되, 낮은 화면(가로)에서도 다 보이게 줄인다.
        val scale = min(260f / photo.image.width, min(340f, screenH.value * 0.6f) / photo.image.height)
        val w = (photo.image.width * scale).dp
        val h = (photo.image.height * scale).dp
        Image(
            photo.image, null,
            Modifier.graphicsLayer {
                val f = fly.value
                val hidden = -(screenH.toPx() + size.height) / 2f
                translationY = (hidden + size.height * print.value) * (1f - settle.value) + screenH.toPx() * 0.46f * f
                translationX = screenW.toPx() * 0.34f * f
                rotationZ = RestTilt * settle.value + (14f - RestTilt) * f
                scaleX = 1f - 0.92f * f
                scaleY = scaleX
                alpha = 1f - 0.7f * f
            }
                .pointerInput(Unit) { detectTapGestures { skipped = true } }
                .then(if (photo.opaque) Modifier.shadow(14.dp) else Modifier)
                .size(w, h),
        )
    }
}
