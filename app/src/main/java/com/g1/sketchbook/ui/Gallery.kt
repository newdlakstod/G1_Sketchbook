package com.g1.sketchbook.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore

/** 갤러리 저장 결과. [message]는 그대로 Toast에 띄우는 사용자용 문구다. */
class GallerySave(val ok: Boolean, val message: String)

/** 저장하고 결과까지 알린다. [image]는 이 함수가 끝나면 버려도 된다. */
fun saveAndAnnounce(ctx: Context, photos: SavedPhotos?, image: Bitmap, name: String, date: String? = null) {
    val result = saveImage(ctx, image, name)
    announceSave(ctx, photos, result, if (result.ok) savedPhotoImage(image) else null, date)
}

/** PNG 한 장을 기기 갤러리(Pictures/G1Sketchbook)에 저장한다. 결과 문구와 성공했는지를 돌려준다. */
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
