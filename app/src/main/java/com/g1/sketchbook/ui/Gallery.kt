package com.g1.sketchbook.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 갤러리 저장 결과. [message]는 그대로 Toast에 띄우는 사용자용 문구다. */
class GallerySave(val ok: Boolean, val message: String)

/** PNG 한 장을 기기 갤러리(Pictures/G1Sketchbook)에 저장 — 다이어리 다운로드, 스케치북 올가미 선택
 *  영역 저장 등 여러 화면이 공유해서 쓴다. 반환값은 그대로 Toast에 띄우는 사용자용 결과 문구. */
fun saveToGallery(ctx: Context, bmp: Bitmap, name: String): String = saveImage(ctx, bmp, name).message

/** [saveToGallery]와 같지만 성공했는지도 알려 준다(실패하면 화면을 닫지 않아야 하는 내보내기 화면용). */
fun saveImage(ctx: Context, bmp: Bitmap, name: String): GallerySave = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/G1Sketchbook")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        val written = uri != null &&
            ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
        if (written) GallerySave(true, "갤러리에 저장했어요 ✨") else GallerySave(false, "저장 실패")
    } else {
        val dir = java.io.File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "G1Sketchbook").apply { mkdirs() }
        val f = java.io.File(dir, "$name.png")
        java.io.FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        GallerySave(true, "저장됨: ${f.absolutePath}")
    }
} catch (e: Exception) { GallerySave(false, "저장 실패: ${e.message}") }

/** 다운로드 선택 다이얼로그의 원형 아이콘 버튼 — 다이어리/스케치북 둘 다 쓰는 공용 스타일
 *  (2026-08-30, 스케치북용으로 옮기며 공용화). 텍스트 라벨 없이 아이콘만 보여주고 접근성 설명은
 *  semantics로만 붙인다. */
@Composable
fun DownloadChoiceIcon(contentDescription: String, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .bounceClick(onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        icon(MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
