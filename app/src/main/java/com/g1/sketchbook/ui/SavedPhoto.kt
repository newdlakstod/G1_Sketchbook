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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.ui.theme.Cavorting
import kotlin.math.min
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 저장이 끝나면 즉석 사진 한 장이 위에서 나와 서서히 선명해진 뒤 날아가고, 그다음 저장 문구가 뜬다.
 *  화면이 바뀌어도 이어지도록 앱 가장 바깥에 [SavedPhotoOverlay]를 둔다. */
class SavedPhotos {
    internal class Photo(val image: ImageBitmap, val date: String?, val message: String)

    internal var current by mutableStateOf<Photo?>(null)

    internal fun show(image: Bitmap, date: String?, message: String) {
        current = Photo(image.asImageBitmap(), date, message)
    }
}

/** 없으면(미리보기 등) 문구만 띄운다. */
val LocalSavedPhotos = staticCompositionLocalOf<SavedPhotos?> { null }

/** 저장한 그림을 사진에 쓸 크기로 줄인 복사본 — 원본은 바로 버려도 된다. */
fun savedPhotoImage(bmp: Bitmap): Bitmap? = runCatching {
    val small = previewSized(bmp, 640)
    if (small === bmp) bmp.copy(Bitmap.Config.ARGB_8888, false) else small
}.getOrNull()

/** 저장 결과를 알린다. 성공하면 사진이 나오고, 실패하면 바로 문구를 띄운다. */
fun announceSave(ctx: Context, photos: SavedPhotos?, result: GallerySave, image: Bitmap?, date: String? = null) {
    if (result.ok && photos != null && image != null) photos.show(image, date, result.message)
    else Toast.makeText(ctx, result.message, Toast.LENGTH_SHORT).show()
}

@Composable
fun SavedPhotoOverlay(photos: SavedPhotos) {
    val photo = photos.current ?: return
    key(photo) { FlyingPhoto(photo) { if (photos.current === photo) photos.current = null } }
}

@Composable
private fun FlyingPhoto(photo: SavedPhotos.Photo, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val drop = remember { Animatable(0f) }      // 0 = 화면 위에 숨음, 1 = 다 나옴
    val develop = remember { Animatable(0f) }   // 0 = 흐릿함, 1 = 선명함
    val fly = remember { Animatable(0f) }       // 1 = 갤러리로 들어감
    // 사진을 누르면 기다리지 않고 바로 날려 보낸다.
    var skipped by remember { mutableStateOf(false) }
    LaunchedEffect(skipped) {
        if (!skipped) coroutineScope {
            launch { drop.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 90f)) }
            launch { develop.animateTo(1f, tween(900, delayMillis = 350, easing = LinearEasing)) }
        }
        fly.animateTo(1f, tween(340, easing = FastOutLinearInEasing))
        Toast.makeText(ctx, photo.message, Toast.LENGTH_SHORT).show()
        onDone()
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val screenW = maxWidth
        val screenH = maxHeight
        // 그림 비율 그대로 담되, 낮은 화면(가로)에서도 다 보이게 줄인다.
        val scale = min(220f / photo.image.width, min(270f, screenH.value * 0.55f) / photo.image.height)
        val w = (photo.image.width * scale).dp
        val h = (photo.image.height * scale).dp
        Column(
            Modifier.graphicsLayer {
                val f = fly.value
                translationY = -(screenH.toPx() + size.height) / 2f * (1f - drop.value) + screenH.toPx() * 0.46f * f
                translationX = screenW.toPx() * 0.34f * f
                rotationZ = -5f * drop.value + 19f * f
                scaleX = 1f - 0.92f * f
                scaleY = scaleX
                alpha = 1f - 0.7f * f
            }
                .pointerInput(Unit) { detectTapGestures { skipped = true } }
                .shadow(14.dp).background(Color.White)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Box(Modifier.size(w, h).background(Color(0xFFF4F0E7))) {
                Image(
                    photo.image, null,
                    Modifier.matchParentSize().graphicsLayer {
                        val v = develop.value
                        alpha = v
                        // 흐림 효과는 Android 12부터 있고, 그 아래에서는 점점 진해지기만 한다.
                        val blur = (1f - v) * 9.dp.toPx()
                        renderEffect = if (blur > 0.5f && v > 0f) BlurEffect(blur, blur) else null
                        clip = true
                    },
                )
            }
            Box(Modifier.height(32.dp).width(w), contentAlignment = Alignment.CenterEnd) {
                photo.date?.let { Text(it.replace('-', '.'), fontFamily = Cavorting, fontSize = 20.sp, color = Color(0xFF858585)) }
            }
        }
    }
}
