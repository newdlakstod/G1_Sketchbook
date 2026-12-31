package com.g1.sketchbook.diary.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.core.content.res.ResourcesCompat
import com.g1.sketchbook.R
import kotlin.math.max
import kotlin.math.roundToInt

/** 저장 이미지를 만드는 함수들. 미리보기도 같은 함수를 써서 보이는 그대로 저장된다. 색은 다크 모드와 무관하게 고정. */
internal fun handwriting(ctx: Context): Typeface =
    ResourcesCompat.getFont(ctx, R.font.cavorting) ?: Typeface.DEFAULT

/** "2026-12-24" → "2026.12.24" */
internal fun dateText(date: String): String = date.replace('-', '.')

internal fun ExportRect.toRectF() = RectF(left, top, right, bottom)

internal fun textPaint(typeface: Typeface, size: Float, argb: Long, align: Paint.Align = Paint.Align.LEFT) =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface; textSize = size; color = argb.toInt(); textAlign = align
    }

/** 글자의 세로 중심을 [centerY]에 맞춰 쓴다. */
internal fun Canvas.drawTextCentered(text: String, x: Float, centerY: Float, paint: Paint) {
    val m = paint.fontMetrics
    drawText(text, x, centerY - (m.ascent + m.descent) / 2, paint)
}

/** 그림을 [dst]에 빈틈없이 채우는 셰이더(가운데 기준). */
private fun coverShader(bmp: Bitmap, dst: ExportRect): BitmapShader {
    val scale = max(dst.width / bmp.width, dst.height / bmp.height)
    return BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply {
            postScale(scale, scale)
            postTranslate(dst.left + (dst.width - bmp.width * scale) / 2, dst.top + (dst.height - bmp.height * scale) / 2)
        })
    }
}

internal fun coverPaint(bmp: Bitmap, dst: ExportRect) =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = coverShader(bmp, dst) }

// ---------------- 액자 ----------------

internal enum class FrameStyle(val label: String, @DrawableRes val image: Int, val oval: Boolean = false) {
    ANTIQUE("앤티크", R.drawable.frame_antique),
    OVAL("타원", R.drawable.frame_oval, oval = true),
    ROCOCO("로코코", R.drawable.frame_rococo),
    DEEP("깊은 액자", R.drawable.frame_deep),
    CANVAS("캔버스", R.drawable.frame_canvas),
    WOOD("우드", R.drawable.frame_wood),
}

/** 빈 액자 이미지. [sample]이 2면 가로세로 절반 크기로 읽는다. */
internal fun loadFrameImage(ctx: Context, style: FrameStyle, sample: Int): Bitmap =
    checkNotNull(BitmapFactory.decodeResource(ctx.resources, style.image, BitmapFactory.Options().apply {
        inSampleSize = sample
        inScaled = false
    })) { "frame image: ${style.name}" }

/** 액자에 일기를 넣은 3:4 이미지. 결과 크기는 [frame] 크기를 따른다. [date]가 null이면 날짜를 쓰지 않는다. */
internal fun renderFrame(frame: Bitmap, style: FrameStyle, diary: Bitmap, date: String?, typeface: Typeface): Bitmap {
    val scale = frame.width / FrameSpec.WIDTH
    val out = Bitmap.createBitmap(frame.width, (FrameSpec.OUT_HEIGHT * scale).roundToInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.scale(scale, scale)
    c.translate(0f, -FrameSpec.cropTop(date != null))
    c.drawBitmap(frame, null, RectF(0f, 0f, FrameSpec.WIDTH, FrameSpec.HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG))
    // 곱하기로 겹쳐서 액자가 그림에 드리우는 그림자와 캔버스 결이 그림 위에 남는다.
    val paint = coverPaint(diary, FrameSpec.picture).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
    val rect = FrameSpec.picture.toRectF()
    if (style.oval) c.drawOval(rect, paint) else c.drawRect(rect, paint)
    if (date != null) {
        c.drawTextCentered(dateText(date), FrameSpec.WIDTH / 2, FrameSpec.DATE_CENTER_Y,
            textPaint(typeface, FrameSpec.DATE_SIZE, 0xFF7C766B, Paint.Align.CENTER))
    }
    return out
}
